#!/usr/bin/env python3
"""Ставит настоящую игру с загрузчиком в общий кэш и запускает её с готовыми jar, как у игрока.

    python tools/play.py 1.21.1 fabric --mods a.jar b.jar --dir /tmp/run1 --test sorter
    python tools/play.py 1.21.1 neoforge --dir /tmp/run2 --smoke      # только дойти до главного меню
    python tools/play.py 26.2 neoforge --install-only

Нужны: minecraft-launcher-lib 8.0 и requests; JDK 17, 21 и 25; Xvfb и Mesa (ImageMagick `import` для --smoke);
для 26.x ещё EGL: apt-get install libegl1 libegl-mesa0.
Свой Xvfb поднимается сам, xvfb-run не нужен (но не мешает). У каждого запуска должен быть свой --dir.
Общий кэш игры: $HVOYA_MC (по умолчанию /opt/mc).

С --test мод selftest получает -Dhvoya.test=<имя>, сам создаёт мир, гоняет проверки, пишет <dir>/selftest.txt
(первая строка OK или FAIL) и закрывает игру.

Коды выхода:
    0  OK (selftest OK, либо --smoke дошёл до меню, либо --install-only поставил)
    1  selftest написал FAIL
    2  неверные аргументы
    3  установка не удалась или такой версии/загрузчика нет
    4  игра упала, не загрузила моды или закрылась без результата
    5  время вышло
  130  прервано сигналом
"""
import argparse
import ctypes
import fcntl
import glob
import json
import os
import re
import select
import shutil
import signal
import socket
import subprocess
import sys
import time
import zipfile

import minecraft_launcher_lib as mll
import requests

SHARED = os.path.abspath(os.environ.get("HVOYA_MC", "/opt/mc"))
JDKS = {17: "/opt/jdks/jdk17", 21: "/usr/lib/jvm/java-21-openjdk-amd64", 25: "/opt/jdks/jdk25"}
FABRIC_LOADER = "0.20.1"
MAVEN = "https://maven.neoforged.net/releases/net/neoforged/"
FABRIC_MAVEN = "https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/"
TARGETS = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "targets.json")

OK, FAILED, NO_INSTALL, CRASHED, TIMEOUT, INTERRUPTED = 0, 1, 3, 4, 5, 130

# Строки лога: ресурсы загружены (дальше главное меню) и моды не загрузились.
MENU = re.compile(r"Sound engine started|Error starting SoundSystem")
BROKEN = re.compile(r"Incompatible mods? (?:found|set)|Mod [Ll]oading has failed|LoadingFailedException|"
                    r"Error during pre-loading phase|Failed to complete lifecycle event|Failed to create backend OpenGL|"
                    r"Missing or unsupported mandatory dependencies")

# Игре нужны только наши JDK: не качаем Java от Mojang (200+ МБ на каждый вид).
mll.install.install_jvm_runtime = lambda *a, **k: None


class InstallError(Exception):
    pass


_versions = {}


def maven_versions(url):
    if url not in _versions:
        r = requests.get(url + "maven-metadata.xml", timeout=60)
        r.raise_for_status()
        _versions[url] = re.findall(r"<version>([^<]+)", r.text)
    return _versions[url]


def target_for(mc):
    """Запись из targets.json, в которую входит версия игры (или пустая)."""
    try:
        with open(TARGETS, encoding="utf-8") as f:
            return next((t for t in json.load(f) if mc in t["minecraft"]), {})
    except OSError:
        return {}


def java_for(mc):
    if not mc.startswith("1."):
        return 25
    return 21 if tuple(map(int, mc.split("."))) >= (1, 20, 5) else 17


def java_bin(mc):
    return JDKS[java_for(mc)] + "/bin/java"


def fetch(url, path):
    if not os.path.exists(path):
        os.makedirs(os.path.dirname(path), exist_ok=True)
        r = requests.get(url, timeout=120)
        r.raise_for_status()
        part = f"{path}.part{os.getpid()}"
        with open(part, "wb") as f:
            f.write(r.content)
        os.replace(part, path)
    return path


def fabric_api(mc):
    """Версия из targets.json для основной версии, иначе новейшая под эту игру, иначе общая на группу."""
    target = target_for(mc)
    v = target.get("fabricApi") if target.get("mc") == mc else None
    if not v:
        cached = sorted(glob.glob(f"{SHARED}/fabric-api/fabric-api-*+{mc}.jar"), key=os.path.getmtime)
        if cached:
            return cached[-1]
        found = [x for x in maven_versions(FABRIC_MAVEN) if x.endswith("+" + mc)]
        v = found[-1] if found else target.get("fabricApi")
    if not v:
        raise InstallError(f"нет Fabric API для {mc}")
    return fetch(f"{FABRIC_MAVEN}{v}/fabric-api-{v}.jar", f"{SHARED}/fabric-api/fabric-api-{v}.jar")


def neoforge_version(mc):
    """(артефакт, версия): закреплённая в targets.json, иначе новейшая обычная, иначе новейшая beta."""
    target = target_for(mc)
    if mc == "1.20.1":
        pinned = target.get("forge")
        if pinned:
            return "forge", pinned
        return "forge", [v for v in maven_versions(MAVEN + "forge/") if v.startswith("1.20.1-47.1")][-1]
    if target.get("mc") == mc and target.get("neoforge"):
        return "neoforge", target["neoforge"]
    parts = mc.split(".")
    patch = parts[2] if len(parts) > 2 else "0"
    prefix = f"{parts[1]}.{patch}." if parts[0] == "1" else f"{parts[0]}.{parts[1]}.{patch}."
    found = [v for v in maven_versions(MAVEN + "neoforge/") if v.startswith(prefix) and "+" not in v]
    if not found:
        raise InstallError(f"нет NeoForge для {mc}")
    stable = [v for v in found if "-" not in v]
    return "neoforge", (stable or found)[-1]


def read_marker(marker):
    try:
        with open(marker) as f:
            vid = f.read().strip()
    except OSError:
        return None
    return vid if vid and os.path.exists(f"{SHARED}/versions/{vid}/{vid}.json") else None


def retry(what, action, attempts=4):
    for attempt in range(1, attempts + 1):
        try:
            return action()
        except mll.exceptions.VersionNotFound as e:
            raise InstallError(f"{what}: нет такой версии ({e})")
        except mll.exceptions.UnsupportedVersion as e:
            raise InstallError(f"{what}: загрузчик не поддерживает версию ({e})")
        except Exception as e:  # noqa: BLE001 — сеть, пробуем ещё
            print(f"{what}, попытка {attempt}: {type(e).__name__}: {e}", flush=True)
            if attempt == attempts:
                raise InstallError(f"{what}: {type(e).__name__}: {e}")
            time.sleep(5 * attempt)


def install(mc, loader):
    """Возвращает id установленной версии. Установки идут строго по одной, готовое не ждёт."""
    marker = f"{SHARED}/ready/{mc}-{loader}"
    vid = read_marker(marker)
    if vid:
        return vid
    os.makedirs(f"{SHARED}/installers", exist_ok=True)
    os.makedirs(f"{SHARED}/ready", exist_ok=True)
    with open(f"{SHARED}/install.lock", "w") as lock:
        fcntl.flock(lock, fcntl.LOCK_EX)
        vid = read_marker(marker)
        if vid:
            return vid
        socket.setdefaulttimeout(120)
        # Сначала узнаём версию загрузчика, чтобы не качать игру впустую.
        neo = neoforge_version(mc) if loader == "neoforge" else None
        retry("игра", lambda: mll.install.install_minecraft_version(mc, SHARED))
        java = java_bin(mc)
        if loader == "fabric":
            retry("Fabric", lambda: mll.fabric.install_fabric(mc, SHARED, loader_version=FABRIC_LOADER, java=java))
            vid = f"fabric-loader-{FABRIC_LOADER}-{mc}"
        else:
            artifact, v = neo
            jar = retry("установщик", lambda: fetch(f"{MAVEN}{artifact}/{v}/{artifact}-{v}-installer.jar",
                                                    f"{SHARED}/installers/{artifact}-{v}.jar"))
            profiles = f"{SHARED}/launcher_profiles.json"
            if not os.path.exists(profiles):
                with open(profiles, "w") as f:
                    json.dump({"profiles": {}}, f)
            with zipfile.ZipFile(jar) as z:
                vid = json.loads(z.read("version.json"))["id"]

            def run_installer():
                r = subprocess.run([java, "-jar", jar, "--installClient", SHARED], cwd=f"{SHARED}/installers",
                                   capture_output=True, text=True, timeout=900, preexec_fn=die_with_parent)
                if r.returncode:
                    raise RuntimeError("код %d\n%s" % (r.returncode, (r.stdout + r.stderr)[-3000:]))

            retry("установщик " + v, run_installer, 3)
        if not os.path.exists(f"{SHARED}/versions/{vid}/{vid}.json"):
            raise InstallError(f"после установки нет versions/{vid}")
        with open(marker, "w") as f:
            f.write(vid)
        return vid


def ensure_version_jar(vid):
    """Как официальный лаунчер: у версии загрузчика должна лежать копия jar игры под её именем."""
    folder = f"{SHARED}/versions/{vid}"
    with open(f"{folder}/{vid}.json", encoding="utf-8") as f:
        parent = json.load(f).get("inheritsFrom")
    target = f"{folder}/{vid}.jar"
    if parent and not os.path.exists(target):
        part = f"{target}.part{os.getpid()}"
        shutil.copyfile(f"{SHARED}/versions/{parent}/{parent}.jar", part)
        os.replace(part, target)


def die_with_parent():
    """Если play.py убьют даже через SIGKILL, дочерний процесс умрёт вместе с ним."""
    ctypes.CDLL(None).prctl(1, signal.SIGKILL)  # PR_SET_PDEATHSIG


def stop(process):
    if process is None:
        return
    for sig, wait in ((signal.SIGTERM, 10), (signal.SIGKILL, 10)):
        try:
            os.killpg(process.pid, sig)
        except ProcessLookupError:
            break
        try:
            process.wait(wait)
        except subprocess.TimeoutExpired:
            continue
    process.wait()


def start_xvfb(log):
    read, write = os.pipe()
    server = subprocess.Popen(["Xvfb", "-displayfd", str(write), "-screen", "0", "1280x720x24", "-nolisten", "tcp"],
                              pass_fds=[write], stdout=log, stderr=log, start_new_session=True,
                              preexec_fn=die_with_parent)
    os.close(write)
    number = b""
    deadline = time.time() + 30
    while not number.endswith(b"\n") and time.time() < deadline:
        if select.select([read], [], [], 1)[0]:
            chunk = os.read(read, 16)
            if not chunk:
                break
            number += chunk
    os.close(read)
    if not number.strip():
        stop(server)
        raise InstallError("Xvfb не запустился")
    return server, ":" + number.decode().strip()


def peak_mb(pid):
    try:
        with open(f"/proc/{pid}/status") as f:
            return next((int(line.split()[1]) // 1024 for line in f if line.startswith("VmHWM:")), 0)
    except OSError:
        return 0


def read_text(path):
    try:
        with open(path, encoding="utf-8", errors="replace") as f:
            return f.read()
    except OSError:
        return ""


def prepare(game, mc, loader, mods):
    for old in ("mods", "saves", "screenshots", "crash-reports", "logs"):
        shutil.rmtree(f"{game}/{old}", ignore_errors=True)
    for old in ["selftest.txt", "screen.png", "output.log"] + glob.glob("hs_err_pid*.log", root_dir=game):
        if os.path.exists(f"{game}/{old}"):
            os.remove(f"{game}/{old}")
    os.makedirs(f"{game}/mods")
    for jar in mods:
        shutil.copy(jar, f"{game}/mods/")
    if loader == "fabric":
        shutil.copy(retry("Fabric API", lambda: fabric_api(mc)), f"{game}/mods/")
    with open(f"{game}/options.txt", "w") as f:
        f.write("renderDistance:2\nsimulationDistance:5\nlang:ru_ru\nguiScale:2\nmaxFps:30\nonboardAccessibility:false\n"
                "skipMultiplayerWarning:true\npauseOnLostFocus:false\ntutorialStep:none\nsoundCategory_master:0.0\n"
                "graphicsMode:0\nenableVsync:false\nnarrator:0\njoinedFirstServer:true\n")


def launch(a, vid, game):
    options = {
        "username": "Hvoya", "uuid": "00000000-0000-3000-8000-000000000001", "token": "0",
        "gameDirectory": game, "executablePath": java_bin(a.mc),
        "jvmArguments": [f"-Xmx{a.memory}", f"-Dhvoya.test={a.test}"],
        "customResolution": True, "resolutionWidth": "1280", "resolutionHeight": "720",
    }
    command = mll.command.get_minecraft_command(vid, SHARED, options)
    server = process = None
    started = time.time()
    peak = 0
    reason = None  # почему остановили игру сами
    menu_at = None
    try:
        with open(f"{game}/output.log", "w") as log:
            server, display = start_xvfb(subprocess.DEVNULL)
            # 26.x открывает окно через SDL3: его GLX не находит визуал в Xvfb, через EGL окно создаётся.
            env = dict(os.environ, DISPLAY=display, LIBGL_ALWAYS_SOFTWARE="1", SDL_VIDEO_FORCE_EGL="1")
            env.pop("WAYLAND_DISPLAY", None)
            process = subprocess.Popen(command, cwd=game, env=env, stdout=log, stderr=subprocess.STDOUT,
                                       start_new_session=True, preexec_fn=die_with_parent)
            while process.poll() is None:
                time.sleep(1)
                peak = max(peak, peak_mb(process.pid))
                if time.time() - started > a.timeout:
                    reason = "timeout"
                    break
                text = read_text(f"{game}/output.log")
                if BROKEN.search(text):  # на экране ошибки игра сама не закроется
                    reason = "broken"
                    break
                if not a.smoke:
                    continue
                if menu_at is None and MENU.search(text):
                    menu_at = time.time()
                if menu_at and time.time() - menu_at >= a.settle:
                    subprocess.run(["import", "-window", "root", f"{game}/screen.png"], env=env, timeout=60)
                    reason = "menu"
                    break
    finally:
        stop(process)
        stop(server)
    stats = f"время {time.time() - started:.0f} с" + (f" (меню через {menu_at - started:.0f} с)" if menu_at else "")
    return reason, process.returncode, f"{stats}, пик памяти игры {peak} МБ"


def verdict(a, game, reason, code):
    """(код выхода, объяснение)."""
    reports = glob.glob(f"{game}/crash-reports/*.txt") + glob.glob(f"{game}/hs_err_pid*.log")
    result = read_text(f"{game}/selftest.txt")
    broken = BROKEN.search(read_text(f"{game}/output.log"))
    if reports:
        return CRASHED, "игра упала"
    if a.smoke:
        if reason == "menu" and not broken:
            return OK, f"главное меню, снимок {game}/screen.png"
    elif result:
        first = result.splitlines()[0].strip()
        note = " (игра не закрылась сама)" if reason == "timeout" else ""
        if first == "OK" and (reason == "timeout" or code == 0):
            return OK, "selftest OK" + note
        if first == "OK":
            return CRASHED, f"selftest OK, но игра вышла с кодом {code}"
        return FAILED, "selftest FAIL" + note
    if broken:
        return CRASHED, f"игра или моды не загрузились: {broken.group(0)}"
    if reason == "timeout":
        return TIMEOUT, f"время вышло ({a.timeout} с)"
    return CRASHED, f"игра закрылась с кодом {code} без результата"


def report(game, status):
    result = read_text(f"{game}/selftest.txt")
    if result:
        print(result.rstrip())
    if status in (OK, FAILED):
        return
    reports = glob.glob(f"{game}/crash-reports/*.txt") + glob.glob(f"{game}/hs_err_pid*.log")
    for path in reports:
        print(f"--- {path}\n{read_text(path)[:4000]}")
    lines = read_text(f"{game}/output.log").splitlines()
    errors = [i for i, line in enumerate(lines) if re.search(r"/(?:ERROR|FATAL)\]|Exception|^Caused by", line)]
    if errors and not reports:
        print(f"--- первые ошибки из {game}/output.log")
        print("\n".join(lines[errors[0]:errors[0] + 30]))
    print(f"--- конец {game}/output.log")
    print("\n".join(lines[-30:]))


def main():
    p = argparse.ArgumentParser(description="Запуск настоящей игры с готовыми jar.")
    p.add_argument("mc")
    p.add_argument("loader", choices=["fabric", "neoforge"])
    p.add_argument("--mods", nargs="*", default=[])
    p.add_argument("--dir", help="папка игры, своя у каждого запуска")
    p.add_argument("--test", default="", help="имя проверки для selftest")
    p.add_argument("--smoke", action="store_true", help="без selftest: дойти до меню, снять screen.png, закрыть")
    p.add_argument("--settle", type=int, default=15, help="--smoke: секунд ждать после загрузки ресурсов")
    p.add_argument("--timeout", type=int, default=420, help="секунд на саму игру (без установки)")
    p.add_argument("--install-only", action="store_true")
    p.add_argument("--memory", default="1536M")
    a = p.parse_args()
    if not a.install_only:
        if not a.dir:
            p.error("нужен --dir")
        missing = [m for m in a.mods if not os.path.isfile(m)]
        if missing:
            p.error("нет файлов: " + ", ".join(missing))
        if os.path.commonpath([SHARED, os.path.abspath(a.dir)]) == SHARED:
            p.error("--dir не должен лежать внутри общего кэша игры")

    def interrupted(*_):
        raise KeyboardInterrupt

    signal.signal(signal.SIGTERM, interrupted)
    signal.signal(signal.SIGHUP, interrupted)
    title = f"== {a.mc} {a.loader} {a.test or ('smoke' if a.smoke else '')}".rstrip()
    try:
        vid = install(a.mc, a.loader)
        if a.install_only:
            if a.loader == "fabric":
                print(os.path.basename(retry("Fabric API", lambda: fabric_api(a.mc))))
            ensure_version_jar(vid)
            print(vid)
            return OK
        ensure_version_jar(vid)
        game = os.path.abspath(a.dir)
        os.makedirs(game, exist_ok=True)
        with open(f"{game}/.play.lock", "w") as lock:
            try:
                fcntl.flock(lock, fcntl.LOCK_EX | fcntl.LOCK_NB)
            except BlockingIOError:
                p.error(f"{game} занята другим запуском")
            prepare(game, a.mc, a.loader, a.mods)
            reason, code, stats = launch(a, vid, game)
            status, why = verdict(a, game, reason, code)
            print(f"{title}: {why}; код выхода {status}; {stats}")
            report(game, status)
            return status
    except InstallError as e:
        print(f"{title}: {e}; код выхода {NO_INSTALL}")
        return NO_INSTALL
    except KeyboardInterrupt:
        print(f"{title}: прервано")
        return INTERRUPTED


if __name__ == "__main__":
    sys.exit(main())
