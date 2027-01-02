#!/usr/bin/env python3
"""Гоняет selftest по списку (версия, загрузчик, сценарий), по две-три игры сразу, и пишет одну таблицу.

    python selftest/matrix.py --out <новая папка> --versions 1.20.1,1.21.11
    python selftest/matrix.py --out <папка> --releases                      # все выпуски из targets.json
    python selftest/matrix.py --out <папка> --list runs.txt                  # строки «версия загрузчик сценарий»

Проверено пока только 1.20.1 и 1.21.11 (Fabric и NeoForge) и 1.21.1 NeoForge. Отложенные версии:
  1. Собрать всё под нужные цели. Цель 1.20.1 «neoforge» в Gradle называется 1.20.1-forge:
       ./gradlew -Ptarget=1.20.4-fabric,1.20.4-neoforge,... sorter hud finder farmer selftest
  2. Остальные основные цели 1.x: --versions 1.20.4,1.20.6,1.21.1,1.21.3,1.21.4,1.21.5,1.21.8,1.21.10
  3. Выпуски с общим jar (только together): --versions 1.20.2,1.20.3,1.20.5,1.21,1.21.2,1.21.6,1.21.7,1.21.9
     --scenarios together
  4. 26.x: selftest перенесён до 26.3 (sorter, lyra, menu); сценариев HUD, Finder, Farmer и together там нет,
     26.4 selftest не собирается (maxMinecraft в mod.json).
Переход с выпущенной Farmer 1.1.1-beta проверяет selftest/upgrade.py.

Jar берутся из build/jars и сразу копируются в <out>/jars: пересборка во время прогона не мешает.
Уже законченные прогоны с теми же jar не повторяются. Итог — <out>/results.md.
"""
import argparse
import hashlib
import json
import os
import shutil
import subprocess
import sys
from concurrent.futures import ThreadPoolExecutor

SUITE = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
PYTHON = sys.executable
SCENARIOS = {
    "sorter-twice": ["sorter"],
    "sorter": ["sorter"], "hud": ["hud", "farmer"], "finder": ["finder"], "farmer": ["farmer"],
    "farmer-more": ["farmer"], "farmer-fields": ["farmer"], "farmer-long": ["farmer"], "together": ["sorter", "hud", "finder", "farmer"],
    "lyra": ["lyra"],
}


def targets():
    with open(f"{SUITE}/targets.json", encoding="utf-8") as f:
        return json.load(f)


def jar(mod, release, loader):
    """Jar мода для выпуска игры: собран под основную версию своей группы."""
    base = next(t["mc"] for t in targets() if release in t["minecraft"])
    folder = f"{SUITE}/build/jars/{mod}"
    end = f"+{base}-{loader}.jar"
    found = [n for n in os.listdir(folder) if n.endswith(end)] if os.path.isdir(folder) else []
    if len(found) != 1:
        raise FileNotFoundError(f"нет jar {mod} для {base} {loader}: {found}")
    return f"{folder}/{found[0]}"


def sha1(path):
    with open(path, "rb") as f:
        return hashlib.sha1(f.read()).hexdigest()


def copy(path, out):
    """Копия под своим хешем: имя jar в игре остаётся прежним."""
    folder = f"{out}/jars/{sha1(path)[:8]}"
    os.makedirs(folder, exist_ok=True)
    target = f"{folder}/{os.path.basename(path)}"
    if not os.path.exists(target):
        shutil.copy(path, target)
    return target


def run(job):
    release, loader, scenario, jars, out, timeout = job
    game = f"{out}/{release}-{loader}-{scenario}"
    shas = {os.path.basename(j).split("-")[1]: sha1(j)[:8] for j in jars}
    done = f"{game}.json"
    if os.path.exists(done):
        with open(done, encoding="utf-8") as f:
            row = json.load(f)
        if row["jars"] == shas:
            return row
    os.makedirs(game, exist_ok=True)
    env = dict(os.environ, HVOYA_TEST_TIMEOUT=str(timeout - 30))
    if scenario == "lyra":
        # Мод ищет Lyra в своей папке, сценарий сам запускает там поддельную.
        env["JAVA_TOOL_OPTIONS"] = (env.get("JAVA_TOOL_OPTIONS", "")
                                    + f" -Dhvoya.lyra.dir={game}/lyra -Dhvoya.lyra.fake={SUITE}/lyra/test/fake_lyra.py")
        shutil.rmtree(f"{game}/lyra", ignore_errors=True)
    with open(f"{game}.log", "w") as log:
        code = subprocess.run([PYTHON, f"{SUITE}/tools/play.py", release, loader, "--mods", *jars, "--dir", game,
                               "--test", scenario, "--timeout", str(timeout)], stdout=log, stderr=log, env=env).returncode
    fails = []
    try:
        with open(f"{game}/selftest.txt", encoding="utf-8") as f:
            fails = [line.strip()[:200] for line in f if line.startswith("FAIL ")]
    except OSError:
        pass
    result = {0: "OK", 1: "FAIL", 3: "не установилась", 4: "упала", 5: "время вышло"}.get(code, f"код {code}")
    row = {"version": release, "loader": loader, "scenario": scenario, "jars": shas, "result": result,
           "fails": fails, "screenshots": f"{game}/screenshots"}
    with open(done, "w", encoding="utf-8") as f:
        json.dump(row, f, ensure_ascii=False)
    return row


def table(rows, out):
    lines = ["| Версия | Загрузчик | Сценарий | jar (sha1) | Итог | Снимки | Первая неудача |",
             "|---|---|---|---|---|---|---|"]
    for r in rows:
        jars = ", ".join(f"{mod} {sha}" for mod, sha in r["jars"].items())
        first = r["fails"][0].replace("|", "/") if r["fails"] else ""
        lines.append(f"| {r['version']} | {r['loader']} | {r['scenario']} | {jars} | {r['result']} "
                     f"| {r['screenshots']} | {first} |")
    with open(f"{out}/results.md", "w", encoding="utf-8") as f:
        f.write("\n".join(lines) + "\n")


def main():
    p = argparse.ArgumentParser()
    p.add_argument("--out", required=True)
    p.add_argument("--versions", help="через запятую")
    p.add_argument("--releases", action="store_true", help="все выпуски из targets.json")
    p.add_argument("--list", help="файл со строками «версия загрузчик сценарий»")
    p.add_argument("--loaders", default="fabric,neoforge")
    p.add_argument("--scenarios", default=",".join(SCENARIOS))
    p.add_argument("--timeout", type=int, default=600)
    p.add_argument("--parallel", type=int, default=2, choices=[1, 2, 3])
    a = p.parse_args()
    out = os.path.abspath(a.out)
    if a.list:
        with open(a.list, encoding="utf-8") as f:
            runs = [line.split() for line in f if line.strip() and not line.startswith("#")]
    else:
        # На 26.x перенесены не все сценарии, в --releases эти версии не входят.
        versions = a.versions.split(",") if a.versions else [
            v for t in targets() if t["mc"].startswith("1.") for v in t["minecraft"]] if a.releases else []
        if not versions:
            p.error("нужно --versions, --releases или --list")
        runs = [(v, l, s) for v in versions for l in a.loaders.split(",") for s in a.scenarios.split(",")]

    jobs, rows = [], []
    for release, loader, scenario in runs:
        try:
            sources = [jar(mod, release, loader) for mod in SCENARIOS[scenario] + ["selftest"]]
        except (FileNotFoundError, StopIteration) as e:
            rows.append({"version": release, "loader": loader, "scenario": scenario, "jars": {},
                         "result": "нет jar", "fails": [str(e)], "screenshots": ""})
            continue
        # Копируем все jar до первого запуска.
        jobs.append((release, loader, scenario, [copy(s, out) for s in sources], out, a.timeout))
    os.makedirs(out, exist_ok=True)
    with ThreadPoolExecutor(a.parallel) as pool:
        for row in pool.map(run, jobs):
            rows.append(row)
            table(rows, out)
            print(row["version"], row["loader"], row["scenario"], row["result"], flush=True)
    table(rows, out)
    return 0 if all(r["result"] == "OK" for r in rows) else 1


if __name__ == "__main__":
    sys.exit(main())
