# Моды Hvoya: состояние (28.12.2026)

В `main`, `jars/` и `catalog.json` новых модов ещё нет. Код всех четырёх написан, ревью мода и общего кода пройдены, найденное исправлено.

Сейчас доводим по решению владельца: **1.20.1 и 1.21.11 (Fabric и NeoForge), 1.21.1 (NeoForge)**. Остальное отложено.

| Мод | Версии в сборке |
|---|---|
| Sorter 1.0.0, Finder 1.0.0 | 1.20.1–1.21.11, 26.1–26.4.1 |
| HUD 1.0.0, Farmer 1.2.0-beta | 1.20.1–1.21.11 |

## Что осталось

1. Итоговый прогон в игре пяти сочетаний на одних и тех же jar (`selftest/matrix.py`).
2. Выпуск, только с согласия владельца: jar в `jars/`, записи в `catalog.json` (для NeoForge отдельные, как у Farmer: `requires` общий на мод), README.
3. Отложено: собрать заново и проверить в игре остальные выпуски из `targets.json`, затем 26.x (сначала перенести `selftest`). Jar этих версий у Sorter собраны до правки двойного щелчка: перед проверкой пересобрать.

Известный предел Farmer: если точка возврата дальше прогруженных чанков, мод говорит «нет дороги».

Известный предел Sorter: если закрыть сундук до ответа сервера при полном инвентаре, предмет может выпасть.

## Клавиши

Sorter ; ' , F10. HUD F7, F9. Finder O, End. Farmer V, точка, H, N, Home.

Выбраны так, чтобы не пересекаться с картами Xaero, JourneyMap, JEI, REI, EMI и Iris.

## Как собрать и проверить

```sh
cd suite
JAVA_HOME=<JDK 25> ./gradlew -q --continue -Ptarget=1.21.1-fabric,1.21.1-neoforge sorter hud finder farmer selftest
python tools/play.py 1.21.1 fabric --mods <мод.jar> <selftest.jar> --dir <новая папка> --test menu|sorter|hud|finder|farmer|together --timeout 500
```

- Jar появляются в `build/jars/`. Нужны JDK 17, 21 и 25: пути в `gradle.properties` и `tools/play.py`.
- `play.py`: `pip install minecraft-launcher-lib requests`, Xvfb, Mesa; для 26.x ещё `libegl1 libegl-mesa0`.
- Если Maven Central отвечает 429, помогает зеркало `https://maven-central.storage-download.googleapis.com/maven2/` в `~/.gradle/init.d`.
- Одна сборка Gradle за раз, до двух игр одновременно на 4 ядрах.
- Тесты логики без игры: папки `test` у модов. Их скрипты писались под временные папки, пути может понадобиться поправить. Игровые случаи Farmer: `farmer/gametests.txt`.
- Устройство: `core` копируется в каждый мод под его пакет, различия версий — в блоках `//? if` (`buildSrc/…/Preprocess.java`).
