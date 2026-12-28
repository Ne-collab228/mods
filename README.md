<p align="center">
  <img src="screenshots/studio.png" width="96" alt="Hvoya Studio">
</p>

<h1 align="center">Моды Hvoya Studio</h1>

<p align="center">
  Моды для Minecraft от нашей студии. Ставятся в один клик из Hvoya Launcher или вручную.
</p>

<p align="center">
  <a href="https://github.com/Ne-collab228/HvoyaLauncher/releases/latest"><img src="https://img.shields.io/badge/%D0%A1%D0%BA%D0%B0%D1%87%D0%B0%D1%82%D1%8C-Hvoya%20Launcher-3ddc84?style=for-the-badge&logo=windows&logoColor=white" alt="Скачать Hvoya Launcher"></a>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Minecraft-1.21.11%20%7C%201.21.1-3ddc84" alt="Minecraft 1.21.11 и 1.21.1">
  <img src="https://img.shields.io/badge/%D0%B7%D0%B0%D0%B3%D1%80%D1%83%D0%B7%D1%87%D0%B8%D0%BA-Fabric%20%7C%20NeoForge-555" alt="Загрузчики Fabric и NeoForge">
  <a href="LICENSE"><img src="https://img.shields.io/badge/%D0%BB%D0%B8%D1%86%D0%B5%D0%BD%D0%B7%D0%B8%D1%8F-MIT-555" alt="Лицензия MIT"></a>
</p>

| | |
| :---: | :---: |
| 🖱️ **Установка в один клик**<br>Fabric API лаунчер ставит сам | 🔄 **Обновления**<br>Новая версия мода ставится той же кнопкой |
| 🖥️ **Только клиент**<br>На сервер ничего ставить не нужно | 📖 **Открытый код**<br>Любую строку можно проверить прямо здесь |

<p align="center">
  <img src="screenshots/launcher-mods.png" alt="Окно «Моды Hvoya» в лаунчере">
</p>

## Моды

| Мод | Что делает | Версия | Minecraft | Скачать |
| --- | --- | :---: | :---: | :---: |
| <img src="farmer/src/main/resources/assets/hvoya_farmer/icon.png" width="24" alt=""> **[Hvoya Farmer](#hvoya-farmer)** | Собирает урожай, сажает заново и удобряет | 1.0.0<br>1.1.1-beta | 1.21.11 (Fabric) | [jar](https://github.com/Ne-collab228/mods/raw/main/jars/hvoya-farmer-1.0.0%2B1.21.11.jar)<br>[beta](https://github.com/Ne-collab228/mods/raw/main/jars/hvoya-farmer-1.1.1-beta%2B1.21.11.jar) |
| ↳ **[для NeoForge](#neoforge-1211)** | То же, что 1.1.1-beta | 1.1.1-beta | 1.21.1 (NeoForge) | [beta](https://github.com/Ne-collab228/mods/raw/main/jars/hvoya-farmer-1.1.1-beta%2B1.21.1-neoforge.jar) |

## Hvoya Farmer

Клиентский мод: пока вы стоите или идёте по ферме, он обслуживает всё в пределах досягаемости руки.

| Клавиша | Действие |
| --- | --- |
| **V** | включить или выключить |
| **.** (точка, в русской раскладке **Ю**) | использовать костную муку или нет (по умолчанию да). В 1.0.0 и 1.1.0-beta это **B** |

Клавиши меняются в настройках управления.

- **Собирает:** спелые пшеницу, морковь, картофель, свёклу, адский нарост, верх тростника, тыквы и арбузы на стебле.
- **Сажает:** ту же культуру, что росла на этом месте. Пустую новую грядку засевает первым семенем из инвентаря (сначала смотрится хотбар). Грядки рядом со стеблем оставляет пустыми.
- **Удобряет:** костной мукой из инвентаря. Ускорить рост как-то иначе клиентский мод не может.
- **Ставит на паузу,** пока открыто меню, вы едите или держите кнопку мыши.

Чего не делает стабильная 1.0.0: не ходит сам и не подбирает вещи издалека. Чтобы собрать весь урожай, пройдитесь по полю. Грядки мотыгой тоже не вспахивает.

> [!WARNING]
> На многих серверах автоматизация запрещена и за неё банят. Проверьте правила сервера.

## Hvoya Farmer 1.1.1-beta

> [!IMPORTANT]
> Это **бета-версия**: она может ошибаться. Перед игрой в нужном мире сделайте его копию. Hvoya Launcher ставит именно её; стабильную 1.0.0 можно [скачать](https://github.com/Ne-collab228/mods/raw/main/jars/hvoya-farmer-1.0.0%2B1.21.11.jar) и положить в папку `mods` вручную.

**Что нового в 1.1.1-beta:** костная мука больше не на **B**: ту же клавишу занимают метки карт Xaero. При обновлении клавиша сменится сама; если вы назначали свою, назначьте её заново.

| Клавиша | Действие |
| --- | --- |
| **H** | меню настроек (то же открывается из Mod Menu) |
| **N** | отметить угол зоны: сначала один угол поля, потом противоположный |

- **Настройки:** сбор, посадка, костная мука, работа только в зонах, границы зон, ходьба.
- **Зоны:** участок поля, которому назначена схема посадки. Узор повторяется на всю зону, его можно повернуть.
- **Готовые схемы:** квадрат 9×9 с водой в центре, четыре культуры, ряды, шахматка, тыквы и арбузы через ряд, тростник вдоль воды, адский нарост.
- **Свои схемы:** рисуются по клеткам размером до 9×9 и сохраняются под своим названием.
- **Ходить по зонам** (по умолчанию выключено): мод сам обходит поле, огибает воду и подбирает урожай, пока в инвентаре есть место.

| Настройки и зоны | Своя схема |
| :---: | :---: |
| <img src="screenshots/farmer-settings.png" alt="Меню настроек Hvoya Farmer"> | <img src="screenshots/farmer-editor.png" alt="Редактор своей схемы"> |

**Зависимости:** Minecraft 1.21.11, Fabric Loader 0.18.0 или новее, [Fabric API](https://modrinth.com/mod/fabric-api). По желанию [Mod Menu](https://modrinth.com/mod/modmenu).

### NeoForge 1.21.1

Та же 1.1.1-beta, собранная под NeoForge: те же клавиши, меню, зоны и схемы. Fabric API и Mod Menu не нужны, настройки открываются клавишей **H** или из списка модов.

**Зависимости:** Minecraft 1.21.1, NeoForge 21.1 или новее (проверено на 21.1.269). Ставится из окна «Моды Hvoya» (карточка «Hvoya Farmer для NeoForge») или вручную: [скачайте jar](https://github.com/Ne-collab228/mods/raw/main/jars/hvoya-farmer-1.1.1-beta%2B1.21.1-neoforge.jar) и положите в папку `mods`.

## Установка

<details>
<summary><b>Через Hvoya Launcher</b></summary>

1. Откройте [Hvoya Launcher](https://github.com/Ne-collab228/HvoyaLauncher) версии 2.4 или новее.
2. Нажмите **«Моды Hvoya»** на верхней панели.
3. Выберите, куда ставить: в свою сборку или в новую под мод.
4. Нажмите кнопку установки и запустите игру.
</details>

<details>
<summary><b>Вручную</b>: в любом лаунчере</summary>

**Fabric 1.21.11**

1. Установите [Fabric Loader](https://fabricmc.net/use/) для Minecraft 1.21.11.
2. Положите в папку `mods` jar мода из [`jars/`](jars/) и [Fabric API](https://modrinth.com/mod/fabric-api).
3. Запустите игру с профилем Fabric.

**NeoForge 1.21.1**

1. Установите [NeoForge](https://neoforged.net/) 21.1 для Minecraft 1.21.1.
2. Положите в папку `mods` jar с `neoforge` в названии из [`jars/`](jars/).
3. Запустите игру с профилем NeoForge.
</details>

## Для разработчиков

Java + [Fabric](https://fabricmc.net/) (папка `farmer`) и [NeoForge](https://neoforged.net/) (папка `farmer-neoforge`). Нужен JDK 21. Лицензия: [MIT](LICENSE).

```sh
cd farmer
./gradlew build                # jar в build/libs/
./gradlew runClientGameTest    # запускает настоящую игру и проверяет мод на тестовой ферме

cd ../farmer-neoforge
./gradlew build
./gradlew runTestFarm runTestWalk    # то же для NeoForge
```

<details>
<summary><b>Как выпустить новую версию</b></summary>

1. Поднять `mod_version` в `farmer/gradle.properties`, собрать и проверить.
2. Положить jar в `jars/`.
3. Добавить версию **первой** в списке `versions` в `catalog.json`: `version`, `minecraft`, `loader`, `file`, `sha1`.
4. Обновить таблицу модов в этом README.

Лаунчер читает `catalog.json` из ветки `main`. Репозиторий должен оставаться публичным.
</details>

<sub>Hvoya Studio не связана с Mojang AB или Microsoft. Minecraft — торговая марка Mojang AB.</sub>
