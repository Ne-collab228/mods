package studio.hvoya.farmer.test;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.tutorial.TutorialSteps;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.AttachedStemBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;
import studio.hvoya.farmer.FarmerClient;
import studio.hvoya.farmer.FarmerConfig;
import studio.hvoya.farmer.Plant;
import studio.hvoya.farmer.Scheme;
import studio.hvoya.farmer.Zone;
import studio.hvoya.farmer.screen.SchemeEditorScreen;
import studio.hvoya.farmer.screen.SchemeListScreen;
import studio.hvoya.farmer.screen.SettingsScreen;

/** Строит маленькую ферму в настоящем мире, жмёт клавиши мода и проверяет блоки на сервере. */
@Mod(value = "hvoya_farmer_test", dist = Dist.CLIENT)
public class FarmerClientGameTest {
    /** Блок, в котором стоит игрок. Всё остальное задаётся смещением от него. */
    private static final BlockPos O = new BlockPos(0, 100, 0);
    /** Имя второй игры в сетевом тесте, задано в build.gradle. */
    private static final String GUEST = "Guest";

    private final List<String> failures = new ArrayList<>();
    private Game world;

    public FarmerClientGameTest() {
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> {
            Minecraft client = Minecraft.getInstance();
            if (world == null) {
                // Ждём конца загрузки: первый экран может быть любым (меню, предупреждение, спец. возможности).
                if (client.getOverlay() != null || client.screen == null) return;
                world = new Game();
                Thread thread = new Thread(this::run, "farmer-test");
                thread.setDaemon(true);
                thread.start();
            }
            world.onTick();
        });
    }

    private void run() {
        int code = 1;
        try {
            world.start();
            runTest(world);
            code = 0;
        } catch (Throwable e) {
            e.printStackTrace();
        }
        System.out.println("[FARMER TEST] итог: " + (code == 0 ? "успех" : "ПРОВАЛ"));
        System.out.flush();
        if (code != 0) Runtime.getRuntime().halt(code);
        world.finish();
    }

    private void runTest(Game context) {
        context.runOnClient(client -> {
            System.out.println("[FARMER TEST] первый экран: " + client.screen);
            // Окно прячем: так мышь и клавиатура хозяина ПК не попадут в тест.
            GLFW.glfwHideWindow(client.getWindow().getWindow());
            client.options.pauseOnLostFocus = false;
            client.options.onboardAccessibility = false;
            client.options.renderDistance().set(4);
            client.options.getSoundSourceOptionInstance(SoundSource.MASTER).set(0.0);
            client.getTutorial().setStep(TutorialSteps.NONE);
            client.setScreen(new TitleScreen());
            for (KeyMapping mine : List.of(FarmerClient.TOGGLE, FarmerClient.BONE_MEAL,
                    FarmerClient.SETTINGS, FarmerClient.CORNER)) {
                for (KeyMapping other : client.options.keyMappings) {
                    // Отладочные клавиши работают только вместе с F3 и не мешают.
                    if (other != mine && !other.getName().startsWith("key.debug.")
                            && other.saveString().equals(mine.saveString())) {
                        String busy = "клавиша " + mine.saveString() + " уже занята: " + other.getName();
                        System.out.println("[FARMER TEST] " + busy);
                        // Чужие моды могут занять что угодно; ошибка только совпадение с самой игрой.
                        if (List.of("minecraft", "neoforge", "hvoya_farmer", "hvoya_farmer_test").containsAll(
                                ModList.get().getMods().stream().map(mod -> mod.getModId()).toList())) {
                            failures.add(busy);
                        }
                    }
                }
            }
            check("костная мука не на B, даже если так сохранила прошлая версия",
                    FarmerClient.BONE_MEAL.saveString().equals("key.keyboard.period"));
            // Настройки от прошлого запуска не должны влиять на проверку.
            FarmerConfig config = FarmerClient.FARMER.config();
            config.zones.clear();
            config.schemes.clear();
            config.harvest = config.plant = config.boneMeal = config.showZones = true;
            config.onlyZones = false;
            config.walk = false;
            // Скриншоты по-русски: так видно, что подписи помещаются.
            client.options.languageCode = "ru_ru";
            client.getLanguageManager().setSelected("ru_ru");
            client.reloadResourcePacks();
        });
        context.waitFor(client -> client.getOverlay() == null, 1200);
        modList(context);

        String part = System.getProperty("hvoya.test.part", "farm");
        System.out.println("[FARMER TEST] часть: " + part);
        if (part.equals("join")) {
            join(context);
            leave(context);
        } else {
            openWorld(context);
            switch (part) {
                case "walk" -> walking(context);
                case "host" -> host(context);
                default -> {
                    farm(context);
                    zones(context);
                    screens(context);
                }
            }
            leave(context);
        }

        if (!failures.isEmpty()) throw new AssertionError("Провалено: " + String.join("; ", failures));
        System.out.println("[FARMER TEST] все проверки пройдены");
    }

    private void openWorld(Game context) {
        context.runOnClient(client -> client.createWorldOpenFlows().createFreshLevel(
                "farm-" + System.currentTimeMillis(),
                new LevelSettings("farm", GameType.CREATIVE, false, Difficulty.PEACEFUL, true, new GameRules(),
                        WorldDataConfiguration.DEFAULT),
                new WorldOptions(1, false, false),
                registries -> registries.registryOrThrow(Registries.WORLD_PRESET)
                        .getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),
                client.screen));
        context.waitFor(client -> client.player != null && client.screen == null, 1200);
        command("gamerule randomTickSpeed 0");
        command("gamerule doDaylightCycle false");
        command("time set noon");
        build();
        command("tp @a 0.5 100 0.5 0 55");
        command("gamemode survival @a");
        context.waitTicks(40);
    }

    /** Выход из мира выключает мод: в следующем мире он не должен начать работать сам. */
    private void leave(Game context) {
        context.runOnClient(client -> FarmerClient.FARMER.setEnabled(client, true));
        context.waitTicks(5);
        context.runOnClient(client -> {
            client.level.disconnect();
            client.disconnect(new TitleScreen());
            check("выход из мира выключает мод", !FarmerClient.FARMER.isEnabled());
        });
    }

    private void farm(Game context) {
        command("clear @a");
        // Семена пшеницы лежат не в хотбаре: мод должен достать их сам.
        command("item replace entity @a inventory.0 with wheat_seeds 32");
        // Первый слот занят не семенем: иначе подобранные семена пшеницы лягут в него раньше моркови.
        command("item replace entity @a hotbar.0 with stick");
        command("item replace entity @a hotbar.1 with carrot 32");
        command("item replace entity @a hotbar.2 with potato 32");
        command("item replace entity @a hotbar.3 with beetroot_seeds 32");
        command("item replace entity @a hotbar.4 with nether_wart 32");
        context.waitTicks(20);
        context.takeScreenshot("farm-1-before");

        // 1. Без костной муки: собрать спелое и посадить то же самое.
        context.pressKey(FarmerClient.BONE_MEAL);
        context.pressKey(FarmerClient.TOGGLE);
        context.waitTicks(300);
        context.takeScreenshot("farm-2-replanted");

        expectCrop("пшеница пересажена семенами из инвентаря", 1, 0, Blocks.WHEAT, 0);
        expectCrop("морковь пересажена", -1, 0, Blocks.CARROTS, 0);
        expectCrop("картофель пересажен", 0, 1, Blocks.POTATOES, 0);
        expectCrop("свёкла пересажена", 0, -1, Blocks.BEETROOTS, 0);
        expectCrop("незрелая пшеница не тронута", 1, 1, Blocks.WHEAT, 2);
        expectCrop("пустая грядка засажена первым семенем из хотбара", -1, 1, Blocks.CARROTS, 0);
        check("адский нарост пересажен",
                state(1, 0, -1).is(Blocks.NETHER_WART) && state(1, 0, -1).getValue(NetherWartBlock.AGE) == 0);
        check("нижний тростник остался", state(-2, 0, -1).is(Blocks.SUGAR_CANE));
        check("верх тростника срезан", state(-2, 1, -1).isAir() && state(-2, 2, -1).isAir());
        check("арбуз на стебле сломан", state(3, 0, 0).isAir());
        check("тыква без стебля не тронута", state(-3, 0, 0).is(Blocks.PUMPKIN));
        check("клетка рядом со стеблем свободна", state(2, 0, 1).isAir());

        // 2. С костной мукой: культуры дорастают и собираются снова.
        int wheatBefore = count(Items.WHEAT);
        command("item replace entity @a hotbar.5 with bone_meal 64");
        context.pressKey(FarmerClient.BONE_MEAL);
        context.waitTicks(200);
        context.takeScreenshot("farm-3-bone-meal");
        check("костная мука тратится", count(Items.BONE_MEAL) < 64);
        check("удобренная пшеница выросла и собрана", count(Items.WHEAT) > wheatBefore);

        // 3. Выключенный мод ничего не делает.
        context.pressKey(FarmerClient.TOGGLE);
        context.waitTicks(10);
        set(1, 0, 0, ((CropBlock) Blocks.WHEAT).getStateForAge(7));
        context.waitTicks(60);
        expectCrop("выключенный мод не собирает", 1, 0, Blocks.WHEAT, 7);
    }

    /** Тот же экран открывается из списка модов и возвращает обратно в него. */
    private void modList(Game context) {
        context.runOnClient(client -> {
            Screen list = client.screen;
            var mod = ModList.get().getModContainerById("hvoya_farmer").orElseThrow();
            Screen settings = IConfigScreenFactory.getForMod(mod.getModInfo())
                    .map(factory -> factory.createScreen(mod, list)).orElse(null);
            check("список модов видит меню настроек", settings instanceof SettingsScreen);
            if (settings == null) return;
            client.setScreen(settings);
            settings.onClose();
            check("закрытие возвращает туда, откуда открыли", client.screen == list);
        });
    }

    /** Зона, отмеченная клавишей на двух углах, засаживается по схеме, а не тем, что под рукой. */
    private void zones(Game context) {
        clearField();
        for (int x = -2; x <= 2; x++) {
            for (int z = -2; z <= 1; z++) set(x, -1, z, Blocks.FARMLAND.defaultBlockState());
        }
        command("clear @a");
        command("item replace entity @a hotbar.0 with wheat_seeds 32");
        command("item replace entity @a hotbar.1 with carrot 32");
        command("item replace entity @a hotbar.2 with potato 32");
        command("item replace entity @a inventory.0 with beetroot_seeds 32");

        // Прицел на верх грядки (-2, -2), потом (1, 1).
        command("tp @a 0.5 100 0.5 135 31");
        context.waitTicks(20);
        context.pressKey(FarmerClient.CORNER);
        context.waitTicks(5);
        command("tp @a 0.5 100 0.5 -45 50");
        context.waitTicks(20);
        context.pressKey(FarmerClient.CORNER);
        context.waitForScreen(SchemeListScreen.class);
        context.takeScreenshot("zone-1-pick");
        context.clickScreenButton("screen.hvoya_farmer.pick");
        context.waitForScreen(null);

        FarmerConfig config = FarmerClient.FARMER.config();
        context.runOnClient(client -> {
            check("зона создана по двум углам", config.zones.size() == 1
                    && config.zones.get(0).x1() == -2 && config.zones.get(0).x2() == 1
                    && config.zones.get(0).z1() == -2 && config.zones.get(0).z2() == 1);
            config.zones.set(0, config.zones.get(0).withScheme("preset:rows"));
            config.onlyZones = true;
            config.boneMeal = false;
        });
        context.waitTicks(10);
        context.takeScreenshot("zone-2-borders");
        context.pressKey(FarmerClient.TOGGLE);
        context.waitTicks(400);
        context.takeScreenshot("zone-3-planted");

        Block[] rows = {Blocks.WHEAT, Blocks.CARROTS, Blocks.POTATOES, Blocks.BEETROOTS};
        for (int z = -2; z <= 1; z++) {
            boolean whole = true;
            for (int x = -2; x <= 1; x++) whole &= state(x, 0, z).is(rows[z + 2]);
            check("ряд " + (z + 3) + " засажен по схеме: " + rows[z + 2], whole);
        }
        check("грядка вне зоны не тронута в режиме «только в зонах»", state(2, 0, 0).isAir());

        // Тыквенные стебли через ряд: второй ряд остаётся под тыквы.
        for (int x = -2; x <= 1; x++) {
            for (int z = -2; z <= 1; z++) set(x, 0, z, Blocks.AIR.defaultBlockState());
        }
        command("item replace entity @a hotbar.3 with pumpkin_seeds 32");
        context.runOnClient(client -> config.zones.set(0, config.zones.get(0).withScheme("preset:pumpkin")));
        context.waitTicks(250);
        check("стебли тыквы через ряд", state(-1, 0, -2).is(Blocks.PUMPKIN_STEM) && state(-1, 0, 0).is(Blocks.PUMPKIN_STEM));
        check("ряды под тыквы пустые", state(-1, 0, -1).isAir() && state(-1, 0, 1).isAir());

        // Тростник сажается только у воды.
        context.runOnClient(client -> config.zones.set(0, config.zones.get(0).withScheme("preset:cane")));
        clearField();
        for (int x = -2; x <= 1; x++) {
            set(x, -1, -2, Blocks.DIRT.defaultBlockState());
            set(x, -1, -1, Blocks.WATER.defaultBlockState());
            set(x, -1, 0, Blocks.DIRT.defaultBlockState());
            set(x, -1, 1, Blocks.DIRT.defaultBlockState());
        }
        command("item replace entity @a hotbar.4 with sugar_cane 32");
        context.waitTicks(250);
        check("тростник посажен вдоль воды", state(-1, 0, -2).is(Blocks.SUGAR_CANE) && state(-1, 0, 0).is(Blocks.SUGAR_CANE));
        check("тростник без воды не посажен", state(-1, 0, 1).isAir());
        context.pressKey(FarmerClient.TOGGLE);
    }

    /** Окна настроек: рисуем свою схему мышью, сохраняем и читаем файл настроек заново. */
    private void screens(Game context) {
        context.pressKey(FarmerClient.SETTINGS);
        context.waitForScreen(SettingsScreen.class);
        context.takeScreenshot("ui-1-settings");
        context.clickScreenButton("screen.hvoya_farmer.schemes");
        context.waitForScreen(SchemeListScreen.class);
        context.takeScreenshot("ui-2-schemes");
        context.clickScreenButton("screen.hvoya_farmer.new_scheme");
        context.waitForScreen(SchemeEditorScreen.class);

        // Кисть «морковь» (третья кнопка палитры), затем левая верхняя клетка.
        click(context, -154 + 176 + 2 * 24 + 11, 35);
        click(context, -154 + 9, 33);
        context.runOnClient(client -> {
            for (var child : client.screen.children()) {
                if (child instanceof EditBox box) box.setValue("Мой огород");
            }
        });
        context.waitTicks(5);
        context.takeScreenshot("ui-3-editor");
        context.clickScreenButton("screen.hvoya_farmer.save");
        context.waitForScreen(SchemeListScreen.class);
        context.takeScreenshot("ui-4-saved");

        context.runOnClient(client -> {
            Scheme saved = FarmerConfig.load().scheme("Мой огород");
            check("своя схема сохранена в файл", saved != null && saved.width() == 5 && saved.height() == 5);
            check("щелчок мышью закрасил клетку морковью",
                    saved != null && saved.at(0, 0) == Plant.CARROT && saved.at(1, 0) == Plant.WHEAT);
            check("зона тоже сохранена", FarmerConfig.load().zones.size() == 1);
            client.setScreen(null);
        });
    }

    /** Длинное поле с ямой воды посередине: мод обходит его сам, собирает, сажает и подбирает урожай. */
    private void walking(Game context) {
        walkField();
        command("clear @a");
        command("item replace entity @a hotbar.0 with wheat_seeds 64");
        command("tp @a 0.5 100 0.5 0 40");
        context.waitTicks(30);
        startWalking(context, false);
        strayDrops();
        context.waitTicks(20);
        watchWalk(context);
        checkField();
    }

    /** Держит мир для второй игры, которая подключается через сеть с задержкой (часть join). */
    private void host(Game context) {
        walkField();
        // Свой игрок здесь лишний: не должен подбирать урожай.
        command("gamemode spectator @a");
        context.runOnClient(client -> {
            client.getSingleplayerServer().setUsesAuthentication(false);
            check("мир открыт для сети",
                    client.getSingleplayerServer().publishServer(GameType.SURVIVAL, false, SlowLink.TARGET));
        });
        SlowLink.open();
        waitPlayers(context, 2, 3000);
        context.waitTicks(40);
        command("gamemode survival " + GUEST);
        command("tp " + GUEST + " 0.5 100 0.5 0 40");
        strayDrops();
        command("item replace entity " + GUEST + " hotbar.1 with bone_meal 16");
        // Семена не в хотбаре: их надо достать через сеть. Они же знак второй игре, что всё готово.
        command("item replace entity " + GUEST + " inventory.0 with wheat_seeds 64");
        waitPlayers(context, 1, 2400);
        checkField();
    }

    private void waitPlayers(Game context, int count, int limit) {
        for (int i = 0; i < limit; i += 10) {
            if (context.computeOnServer(server -> server.getPlayerList().getPlayerCount()) == count) return;
            context.waitTicks(10);
        }
        throw new AssertionError("не дождались игроков: " + count);
    }

    private void join(Game context) {
        for (int i = 0; !SlowLink.isOpen(); i++) {
            if (i > 120) throw new AssertionError("вторая игра не открыла мир");
            context.waitTicks(20);
        }
        String address = "127.0.0.1:" + SlowLink.PORT;
        context.runOnClient(client -> ConnectScreen.startConnecting(client.screen, client,
                ServerAddress.parseString(address), new ServerData("farm", address, ServerData.Type.OTHER), false, null));
        context.waitFor(client -> client.player != null && client.screen == null
                && client.player.getInventory().countItem(Items.WHEAT_SEEDS) > 0, 1200);
        context.waitTicks(20);
        startWalking(context, true);
        watchWalk(context);
        context.runOnClient(client -> check("костная мука потрачена (осталось "
                + client.player.getInventory().countItem(Items.BONE_MEAL) + ")",
                client.player.getInventory().countItem(Items.BONE_MEAL) == 0));
    }

    private void walkField() {
        clearField();
        for (int x = -4; x <= 4; x++) {
            for (int z = 5; z <= 16; z++) {
                set(x, 0, z, Blocks.AIR.defaultBlockState());
                set(x, -2, z, Blocks.STONE.defaultBlockState());
                set(x, -1, z, Blocks.STONE.defaultBlockState());
            }
        }
        for (int x = -2; x <= 2; x++) {
            for (int z = -1; z <= 14; z++) crop(x, z, Blocks.WHEAT, 7);
        }
        set(0, 0, 6, Blocks.AIR.defaultBlockState());
        set(0, -1, 6, Blocks.WATER.defaultBlockState());
        command("kill @e[type=item]");
    }

    /** Урожай за краем зоны и в яме с водой тоже должен оказаться в инвентаре. */
    private void strayDrops() {
        command("summon item -2.5 100 3.5 {Item:{id:\"minecraft:carrot\",count:1}}");
        command("summon item 3.6 100 9.5 {Item:{id:\"minecraft:potato\",count:1}}");
        command("summon item 0.5 100 6.5 {Item:{id:\"minecraft:beetroot\",count:1}}");
    }

    private void startWalking(Game context, boolean boneMeal) {
        FarmerConfig config = FarmerClient.FARMER.config();
        context.runOnClient(client -> {
            config.zones.clear();
            config.schemes.clear();
            config.schemes.add(new Scheme("test_wheat", List.of("w")));
            config.zones.add(Zone.of(FarmerConfig.worldId(client), O.offset(-2, -1, -1), O.offset(2, -1, 14), "test_wheat"));
            config.onlyZones = true;
            config.boneMeal = boneMeal;
            config.walk = true;
        });
    }

    /** Включает мод, следит за ходьбой до конца обхода и выключает. */
    private void watchWalk(Game context) {
        context.pressKey(FarmerClient.TOGGLE);
        boolean wet = false;
        float yaw = context.computeOnClient(client -> client.player.getYRot());
        float sharpest = 0;
        int starts = 0;
        boolean moving = false;
        int lastMove = 0;
        for (int i = 1; i <= 1800; i++) {
            context.waitTick();
            float now = context.computeOnClient(client -> client.player.getYRot());
            sharpest = Math.max(sharpest, Math.abs(Mth.wrapDegrees(now - yaw)));
            yaw = now;
            boolean forward = context.computeOnClient(client -> client.options.keyUp.isDown());
            if (forward && !moving) starts++;
            if (forward) lastMove = i;
            moving = forward;
            wet |= context.computeOnClient(client -> client.player.isInWater());
            if (i == 90) context.takeScreenshot("walk-1-on-the-way");
            // 10 секунд без единого шага: обход закончен.
            if (i - lastMove > 200) break;
        }
        System.out.println("[FARMER TEST] переходов " + starts + ", последний шаг на тике " + lastMove
                + ", самый резкий поворот " + sharpest);
        check("поворачивает плавно (" + sharpest + " град. за тик)", sharpest <= 18.5f);
        check("идёт большими переходами, а не топчется (" + starts + ")", starts <= 40);
        context.takeScreenshot("walk-2-done");

        check("в воду не заходил", !wet);

        context.pressKey(FarmerClient.TOGGLE);
        context.waitTicks(10);
        context.runOnClient(client -> check("после выключения клавиша «вперёд» отпущена", !client.options.keyUp.isDown()));
    }

    private void checkField() {
        int ripe = 0;
        int empty = 0;
        for (int x = -2; x <= 2; x++) {
            for (int z = -1; z <= 14; z++) {
                if (x == 0 && z == 6) continue;
                BlockState state = state(x, 0, z);
                if (!state.is(Blocks.WHEAT)) empty++;
                else if (state.getValue(CropBlock.AGE) == 7) ripe++;
            }
        }
        check("с ходьбой убрано всё поле (спелых " + ripe + ")", ripe == 0);
        check("всё поле засажено заново (пустых " + empty + ")", empty == 0);
        int lying = world.computeOnServer(server -> server.overworld()
                .getEntitiesOfClass(ItemEntity.class, new AABB(O).inflate(20)).stream()
                .peek(drop -> System.out.println("[FARMER TEST] лежит " + drop.getItem() + " в " + drop.position()))
                .toList().size());
        check("весь урожай подобран (осталось куч: " + lying + ")", lying == 0);
    }

    /** x задаётся от середины экрана, в единицах интерфейса. */
    private void click(Game context, int x, int y) {
        context.click(context.computeOnClient(client -> client.getWindow().getGuiScaledWidth()) / 2 + x, y);
    }

    private void clearField() {
        for (int x = -4; x <= 4; x++) {
            for (int z = -4; z <= 4; z++) {
                // Сначала растения, потом землю под ними.
                for (int y = 2; y >= 0; y--) set(x, y, z, Blocks.AIR.defaultBlockState());
                set(x, -1, z, Blocks.STONE.defaultBlockState());
            }
        }
    }

    private void build() {
        world.computeOnServer(server -> {
            ServerLevel level = server.overworld();
            for (int x = -5; x <= 5; x++) {
                for (int z = -5; z <= 5; z++) {
                    level.setBlockAndUpdate(O.offset(x, -2, z), Blocks.STONE.defaultBlockState());
                    level.setBlockAndUpdate(O.offset(x, -1, z), Blocks.STONE.defaultBlockState());
                }
            }
            return null;
        });
        set(0, -1, -2, Blocks.WATER.defaultBlockState());
        crop(1, 0, Blocks.WHEAT, 7);
        crop(-1, 0, Blocks.CARROTS, 7);
        crop(0, 1, Blocks.POTATOES, 7);
        crop(0, -1, Blocks.BEETROOTS, 3);
        crop(1, 1, Blocks.WHEAT, 2);
        set(-1, -1, 1, Blocks.FARMLAND.defaultBlockState());
        set(1, -1, -1, Blocks.SOUL_SAND.defaultBlockState());
        set(1, 0, -1, Blocks.NETHER_WART.defaultBlockState().setValue(NetherWartBlock.AGE, 3));
        set(-2, -1, -1, Blocks.DIRT.defaultBlockState());
        set(-3, -1, -1, Blocks.WATER.defaultBlockState());
        for (int y = 0; y < 3; y++) set(-2, y, -1, Blocks.SUGAR_CANE.defaultBlockState());
        set(2, -1, 0, Blocks.FARMLAND.defaultBlockState());
        set(2, -1, 1, Blocks.FARMLAND.defaultBlockState());
        set(3, -1, 0, Blocks.DIRT.defaultBlockState());
        set(3, 0, 0, Blocks.MELON.defaultBlockState());
        set(2, 0, 0, Blocks.ATTACHED_MELON_STEM.defaultBlockState().setValue(AttachedStemBlock.FACING, Direction.EAST));
        set(-3, 0, 0, Blocks.PUMPKIN.defaultBlockState());
    }

    private void crop(int x, int z, Block block, int age) {
        set(x, -1, z, Blocks.FARMLAND.defaultBlockState());
        set(x, 0, z, ((CropBlock) block).getStateForAge(age));
    }

    private void set(int x, int y, int z, BlockState state) {
        world.computeOnServer(server -> server.overworld().setBlockAndUpdate(O.offset(x, y, z), state));
    }

    private BlockState state(int x, int y, int z) {
        return world.computeOnServer(server -> server.overworld().getBlockState(O.offset(x, y, z)));
    }

    /** Сколько предмета у игрока и на земле вокруг. */
    private int count(Item item) {
        return world.computeOnServer(server -> {
            ServerPlayer player = server.getPlayerList().getPlayers().get(0);
            int total = 0;
            for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
                ItemStack stack = player.getInventory().getItem(slot);
                if (stack.is(item)) total += stack.getCount();
            }
            for (ItemEntity entity : server.overworld().getEntitiesOfClass(ItemEntity.class, new AABB(O).inflate(8))) {
                if (entity.getItem().is(item)) total += entity.getItem().getCount();
            }
            return total;
        });
    }

    private void command(String command) {
        world.command(command);
    }

    private void expectCrop(String what, int x, int z, Block block, int age) {
        BlockState state = state(x, 0, z);
        check(what + " (сейчас " + state + ")",
                state.is(block) && ((CropBlock) block).getAge(state) == age);
    }

    private void check(String what, boolean ok) {
        System.out.println("[FARMER TEST] " + (ok ? "OK   " : "FAIL ") + what);
        if (!ok) failures.add(what);
    }
}
