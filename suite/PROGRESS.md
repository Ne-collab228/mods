# Моды Hvoya: состояние (28.12.2026)

**Выпущены 28.12.2026:** Sorter, HUD, Finder 1.0.0 и Farmer 1.2.0-beta для 1.20.1 и 1.21.11 (Fabric и NeoForge) и 1.21.1 (NeoForge).

Остальные версии отложены по решению владельца. Jar для NeoForge 1.20.1 подходит и обычному Forge: проверено в игре на 47.4.32.

| Мод | Версии в сборке |
|---|---|
| Sorter 1.0.0, Finder 1.0.0 | 1.20.1–1.21.11, 26.1–26.4.1 |
| HUD 1.0.0, Farmer 1.2.0-beta | 1.20.1–1.21.11 |

## Что осталось

1. Готово: итоговый прогон в игре, 5 сочетаний по 8 сценариев и переход с Farmer 1.1.1-beta (`selftest/matrix.py`, `selftest/upgrade.py`), всё прошло.
   Без объяснения один сбой из пяти прогонов `farmer-more` на 1.21.11 Fabric: после мгновенного возрождения и нажатия «вперёд» мод за 20 с не пошёл.
   Игра по сети с задержкой не проверялась.
2. Выпуск: готово. Новые версии выпускаются только с согласия владельца.
3. Отложено: собрать заново и проверить в игре остальные выпуски из `targets.json`, затем 26.x (сначала перенести `selftest`). Jar этих версий у Sorter собраны до правки двойного щелчка: перед проверкой пересобрать.

Известный предел Farmer: если точка возврата дальше 64 блоков по x или z или вне прогруженных чанков, мод говорит «нет дороги».

Известный предел Sorter: если закрыть сундук до ответа сервера при полном инвентаре, предмет может выпасть.

## Hvoya Lyra 1.0.0-beta (1.21.1 и 1.21.11, Fabric и NeoForge)

Пульт к Lyra для Windows: плеер на F8 и мини-плеер. Договор с Lyra — `lyra/PROTOCOL.md`, проверки — `lyra/test/run.sh`.
**Выпущен 28.12.2026.** Ревью и проверка в игре пройдены на всех четырёх сочетаниях. Нужна Lyra 0.1.8 beta или новее (ветка `minecraft-remote` репозитория `lyra`).
Известный предел: слева сверху и справа снизу мини-плеер ложится на блоки Hvoya HUD.
Не проверено: Windows, настоящий аккаунт, ввод русских букв в поиске.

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
