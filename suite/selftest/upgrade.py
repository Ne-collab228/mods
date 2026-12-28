#!/usr/bin/env python3
"""Проверка перехода с выпущенного Farmer 1.1.1-beta (NeoForge 1.21.1) на новый, в одной папке игры.

    python selftest/upgrade.py <новая папка> <новый jar farmer> <jar selftest>

Второй запуск сохраняет options.txt и мир первого: play.py сам их заменяет.
"""
import os
import shutil
import sys

SUITE = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
sys.path.insert(0, f"{SUITE}/tools")
import play  # noqa: E402

OLD = f"{SUITE}/../jars/hvoya-farmer-1.1.1-beta+1.21.1-neoforge.jar"


def main():
    game, new, selftest = map(os.path.abspath, sys.argv[1:4])
    prepare = play.prepare

    def keeping(folder, mc, loader, mods):
        keep = f"{folder}/.keep"
        shutil.rmtree(keep, ignore_errors=True)
        os.makedirs(keep)
        for name in ("options.txt", "saves"):
            if os.path.exists(f"{folder}/{name}"):
                os.rename(f"{folder}/{name}", f"{keep}/{name}")
        prepare(folder, mc, loader, mods)
        for name in os.listdir(keep):
            if name == "saves":
                shutil.rmtree(f"{folder}/saves", ignore_errors=True)
            os.replace(f"{keep}/{name}", f"{folder}/{name}")

    for number, (jar, scenario) in enumerate([(OLD, "upgrade-old"), (new, "upgrade-new")]):
        if number:
            play.prepare = keeping
        sys.argv = ["play.py", "1.21.1", "neoforge", "--mods", jar, selftest, "--dir", game, "--test", scenario,
                    "--timeout", "500"]
        status = play.main()
        shutil.copy(f"{game}/selftest.txt", f"{game}/{scenario}.txt")
        if status:
            return status
    return 0


if __name__ == "__main__":
    sys.exit(main())
