//? if <26.1
package studio.hvoya.selftest.scenario;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import studio.hvoya.selftest.Game;

/**
 * Сбор и посадка, обход зоны, возврат в точку, двери. Поле — южнее стены (z ≥ 2), точка возврата — за стеной
 * (z = -6). Стена идёт через всю площадку, пройти можно только в дверь.
 */
final class Farmer {
    private static final int WALL = -3;
    /** Середина отмеченной точки по z: от неё считается «пришёл». */
    private static double pointZ = -5.5;
    private static double pointX = 0.5;

    private Farmer() {
    }

    static void run(Game game) {
        if (!Scenarios.loaded(game, "key.hvoya_farmer.toggle")) return;
        game.createWorld();
        Scenarios.stage(game);
        game.part("сбор и посадка на месте", () -> near(game));
        game.part("зона и обход", () -> zone(game));
        game.part("возврат через деревянную дверь", () -> wooden(game));
        game.part("калитка", () -> gate(game));
        game.part("железная дверь", () -> iron(game));
        game.part("лавовый котёл и воронка на пути", () -> hazards(game));
        game.part("точка на нижней плите", () -> slab(game));
        game.part("дроп на поле перед уходом домой", () -> drops(game));
        game.part("клавиша движения возвращает управление", () -> interrupt(game, "клавиша «назад»",
                () -> game.tap(83)));
        game.part("урон по дороге", () -> damage(game));
        game.part("вода на пути во время ходьбы", () -> water(game));
    }

    /** Вторая половина проверок: отдельный запуск, чтобы уложиться в ограничение по времени. */
    static void more(Game game) {
        if (!Scenarios.loaded(game, "key.hvoya_farmer.toggle")) return;
        game.createWorld();
        Scenarios.stage(game);
        game.part("настройка ходьбы и возврата", () -> setup(game));
        game.part("смерть и возрождение у точки", () -> death(game, false));
        game.part("мгновенное возрождение", () -> death(game, true));
    }

    /** Несколько полей и длинная дорога: тоже отдельным запуском. */
    static void fieldsScenario(Game game) {
        if (!Scenarios.loaded(game, "key.hvoya_farmer.toggle")) return;
        game.createWorld();
        Scenarios.stage(game);
        game.part("настройка ходьбы и возврата", () -> setup(game));
        game.part("два поля по сторонам водного канала", () -> fields(game, "канал", new int[][] {
                {-7, 2, -2, 5}, {0, 2, 5, 5}}, true));
        game.part("два поля далеко друг от друга", () -> fields(game, "далёкие поля", new int[][] {
                {-12, 2, -10, 5}, {10, 2, 12, 5}}, false));
    }

    private static BlockState state(Game game, int x, int y, int z) {
        return game.server(s -> Game.overworld(s).getBlockState(new BlockPos(x, y, z)));
    }

    private static void field(Game game, int x1, int z1, int x2, int z2) {
        game.command("fill " + x1 + " 99 " + z1 + " " + x2 + " 99 " + z2 + " farmland[moisture=7]");
        game.command("fill " + x1 + " 100 " + z1 + " " + x2 + " 100 " + z2 + " wheat[age=7]");
    }

    /** Сколько клеток поля ещё спелые и сколько пустые. */
    private static int[] count(Game game, int x1, int z1, int x2, int z2) {
        return game.server(s -> {
            int ripe = 0, empty = 0;
            for (int x = x1; x <= x2; x++) {
                for (int z = z1; z <= z2; z++) {
                    BlockState crop = Game.overworld(s).getBlockState(new BlockPos(x, 100, z));
                    if (!crop.is(Blocks.WHEAT)) empty++;
                    else if (((CropBlock) Blocks.WHEAT).isMaxAge(crop)) ripe++;
                }
            }
            return new int[] {ripe, empty};
        });
    }

    private static String position(Game game) {
        return game.client(c -> String.format(java.util.Locale.ROOT, "%.1f %.1f %.1f", c.player.getX(),
                c.player.getY(), c.player.getZ()));
    }

    private static void toggle(Game game) {
        game.press("key.hvoya_farmer.toggle");
    }

    /** Шесть раз подряд: убрал поле — пошёл домой. Для разбора случая, когда не идёт. */
    static void homeAgain(Game game) {
        if (!Scenarios.loaded(game, "key.hvoya_farmer.toggle")) return;
        game.createWorld();
        Scenarios.stage(game);
        game.part("настройка ходьбы и возврата", () -> setup(game));
        game.part("зона", () -> addZone(game, -2, 2, 1, 11));
        for (int i = 1; i <= 6; i++) {
            game.part("дорога домой " + i, () -> {
                goingHome(game);
                toggle(game);
            });
        }
    }

    private static void near(Game game) {
        game.command("clear @a");
        Items.give(game, 0, net.minecraft.world.item.Items.WHEAT_SEEDS, 64);
        // Без костной муки: иначе поле тут же дорастает снова.
        field(game, -1, 1, 1, 2);
        Scenarios.stand(game, 0.5, 0.5, 0.5, 100, 2);
        game.screenshot("farmer-1-ripe");
        toggle(game);
        game.waitTicks(200);
        toggle(game);
        game.screenshot("farmer-2-replanted");
        int[] left = count(game, -1, 1, 1, 2);
        game.check(left[0] == 0 && left[1] == 0,
                "спелое собрано и посажено заново (спелых " + left[0] + ", пустых " + left[1] + ")");
    }

    /** Угол зоны отмечают, глядя на грядку вблизи. */
    static void corner(Game game, int x, int z) {
        Scenarios.stand(game, x + 0.5, z - 1.0, x + 0.5, 100.0, z + 0.5);
        game.press("key.hvoya_farmer.corner");
    }

    private static void zone(Game game) {
        game.command("clear @a");
        game.command("kill @e[type=item]");
        game.command("fill -12 99 -12 12 99 12 stone");
        game.command("fill -12 100 -12 12 100 12 air");
        Items.give(game, 0, net.minecraft.world.item.Items.WHEAT_SEEDS, 64);
        // Пустые грядки, чтобы углы указывали на землю.
        game.command("fill -2 99 2 1 99 11 farmland[moisture=7]");
        corner(game, -2, 2);
        game.waitTicks(10);
        corner(game, 1, 11);
        game.waitFor("выбор схемы", c -> Scenarios.screenIs(c, "SchemeListScreen"), 15);
        game.screenshot("farmer-3-schemes");
        game.clickButton("screen.hvoya_farmer.pick");
        game.waitNoScreen();

        game.press("key.hvoya_farmer.settings");
        game.waitFor("настройки", c -> Scenarios.screenIs(c, "SettingsScreen"), 15);
        game.set("option.hvoya_farmer.walk", true);
        game.set("option.hvoya_farmer.only_zones", true);
        game.set("option.hvoya_farmer.bone_meal", false);
        game.screenshot("farmer-4-settings");
        game.clickButton("gui.done");
        game.waitNoScreen();

        field(game, -2, 2, 1, 11);
        Scenarios.stand(game, 0.5, 0.5, 0.5, 100, 4);
        toggle(game);
        boolean done = untilDone(game, -2, 2, 1, 11, 120);
        toggle(game);
        int[] left = count(game, -2, 2, 1, 11);
        game.check(done, "с ходьбой убрана и засажена вся зона (спелых " + left[0] + ", пустых " + left[1] + ")");
        game.screenshot("farmer-5-zone-done");
    }

    /** Ждёт, пока на поле не останется ни спелых, ни пустых клеток. */
    private static boolean untilDone(Game game, int x1, int z1, int x2, int z2, int seconds) {
        long end = System.nanoTime() + seconds * 1_000_000_000L;
        while (System.nanoTime() < end) {
            game.waitTicks(20);
            int[] left = count(game, x1, z1, x2, z2);
            if (left[0] == 0 && left[1] == 0) return true;
        }
        return false;
    }

    private static void wall(Game game, String door) {
        game.command("fill -12 100 " + WALL + " 12 102 " + WALL + " stone_bricks");
        game.command("setblock 0 100 " + WALL + " air");
        game.command("setblock 0 101 " + WALL + " air");
        game.command("setblock 0 100 " + WALL + " " + door + "[half=lower,facing=south]");
        game.command("setblock 0 101 " + WALL + " " + door + "[half=upper,facing=south]");
    }

    private static boolean doorOpen(Game game) {
        BlockState door = state(game, 0, 100, WALL);
        return door.hasProperty(DoorBlock.OPEN) && door.getValue(DoorBlock.OPEN);
    }

    private static boolean atPoint(Game game) {
        return game.client(c -> Math.abs(c.player.getX() - pointX) < 1.5 && Math.abs(c.player.getZ() - pointZ) < 1.5);
    }

    private static void wooden(Game game) {
        wall(game, "oak_door");
        // Точка возврата — за стеной.
        pointZ = -5.5;
        Scenarios.stand(game, 0.5, -5.5, 0.5, 101.6, 0);
        game.press("key.hvoya_farmer.mark_point");
        game.press("key.hvoya_farmer.settings");
        game.waitFor("настройки", c -> Scenarios.screenIs(c, "SettingsScreen"), 15);
        game.clickButton("screen.hvoya_farmer.walking");
        game.waitTicks(10);
        game.set("option.hvoya_farmer.return_when_done", true);
        game.set("option.hvoya_farmer.close_doors", true);
        game.screenshot("farmer-6-return-settings");
        game.clickButton("gui.done");
        game.waitTicks(5);
        game.closeScreen();

        pass(game, "деревянная дверь", "farmer-7-returned");
    }

    private static void gate(Game game) {
        game.command("fill -12 100 2 12 100 12 air");
        game.command("fill -12 100 " + WALL + " 12 102 " + WALL + " air");
        game.command("fill -12 100 " + WALL + " 12 100 " + WALL + " oak_fence");
        game.command("setblock 0 100 " + WALL + " oak_fence_gate[facing=south]");
        pass(game, "калитка", "farmer-7b-gate");
    }

    /** Убирает поле перед стеной и идёт домой, считая по тикам, сколько раз открылась и закрылась дверь. */
    private static void pass(Game game, String what, String shot) {
        field(game, -2, 2, 1, 5);
        Scenarios.stand(game, 0.5, 0.5, 0.5, 100, 4);
        toggle(game);
        boolean done = untilDone(game, -2, 2, 1, 5, 60);
        game.check(done, what + ": поле перед стеной убрано");
        int opened = 0;
        int closed = 0;
        boolean was = doorOpen(game);
        boolean back = false;
        int after = 0;
        long end = System.nanoTime() + 45_000_000_000L;
        while (System.nanoTime() < end && after < 100) {
            game.waitTick();
            boolean open = doorOpen(game);
            if (open && !was) opened++;
            if (!open && was) closed++;
            was = open;
            back |= atPoint(game);
            if (back) after++;
        }
        game.screenshot(shot);
        game.check(back, what + ": вернулся в отмеченную точку (сейчас " + position(game) + ")");
        game.check(opened == 1 && closed == 1, what + ": открыл и закрыл ровно по разу (открытий " + opened
                + ", закрытий " + closed + ")");
        game.check(!doorOpen(game), what + ": за собой закрыто");
        toggle(game);
    }

    private static void iron(Game game) {
        game.command("fill -12 100 2 12 100 12 air");
        wall(game, "iron_door");
        field(game, -2, 2, 1, 5);
        Scenarios.stand(game, 0.5, 0.5, 0.5, 100, 4);
        toggle(game);
        boolean done = untilDone(game, -2, 2, 1, 5, 60);
        game.check(done, "поле перед железной дверью убрано");
        double nearest = Double.MAX_VALUE;
        for (int i = 0; i < 300; i++) {
            game.waitTick();
            nearest = Math.min(nearest, game.client(c -> c.player.getZ()));
        }
        game.screenshot("farmer-8-iron-door");
        game.check(nearest > WALL, "через железную дверь не прошёл (самое дальнее z = " + nearest + ")");
        game.check(!doorOpen(game), "железная дверь закрыта");
        toggle(game);
    }

    /** Площадка без стен и поле; точка возврата на z = -6 (на высоте y). */
    private static void trip(Game game, double y) {
        game.closeScreen();
        game.command("kill @e[type=item]");
        game.command("fill -12 99 -12 12 99 12 stone");
        game.command("fill -12 100 -12 12 103 12 air");
        game.command("clear @a");
        Items.give(game, 0, net.minecraft.world.item.Items.WHEAT_SEEDS, 64);
        if (y > 100) game.command("setblock 0 100 -6 smooth_stone_slab[type=bottom]");
        pointZ = -5.5;
        game.command("tp @a 0.5 " + y + " -5.5 0 0");
        game.waitTicks(15);
        game.press("key.hvoya_farmer.mark_point");
        game.waitTicks(5);
    }

    private static void start(Game game) {
        field(game, -2, 2, 1, 5);
        Scenarios.stand(game, 0.5, 0.5, 0.5, 100, 4);
        toggle(game);
    }

    private static float health(Game game) {
        return game.server(s -> Game.player(s).getHealth());
    }

    /** Ждёт прихода в точку; возвращает наименьшее здоровье за дорогу. */
    private static float home(Game game, int seconds) {
        float lowest = health(game);
        long end = System.nanoTime() + seconds * 1_000_000_000L;
        while (System.nanoTime() < end && !atPoint(game)) {
            game.waitTicks(2);
            lowest = Math.min(lowest, health(game));
        }
        return lowest;
    }

    private static void hazards(Game game) {
        trip(game, 100);
        game.command("setblock 0 100 -1 lava_cauldron");
        game.command("setblock 0 100 -3 hopper");
        float full = health(game);
        start(game);
        game.check(untilDone(game, -2, 2, 1, 5, 60), "поле убрано");
        float lowest = home(game, 60);
        game.screenshot("farmer-9-hazards");
        game.check(atPoint(game), "обошёл котёл и воронку и пришёл в точку (сейчас " + position(game) + ")");
        game.check(lowest >= full, "урона по дороге нет: было " + full + ", наименьшее " + lowest);
        toggle(game);
    }

    private static void slab(Game game) {
        trip(game, 100.5);
        start(game);
        game.check(untilDone(game, -2, 2, 1, 5, 60), "поле убрано");
        home(game, 60);
        game.waitTicks(40);
        String at = position(game);
        game.check(atPoint(game) && game.client(c -> Math.abs(c.player.getY() - 100.5) < 0.1),
                "пришёл на плиту (сейчас " + at + ")");
        toggle(game);
    }

    private static int lying(Game game) {
        return game.server(s -> Game.overworld(s).getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                new net.minecraft.world.phys.AABB(new BlockPos(0, 100, 0)).inflate(20)).size());
    }

    private static void drops(Game game) {
        trip(game, 100);
        game.onServer(server -> {
            var level = Game.overworld(server);
            for (double[] at : new double[][] {{-3.5, 4.5}, {3.5, 3.5}, {0.5, 9.5}}) {
                var drop = new net.minecraft.world.entity.item.ItemEntity(level, at[0], 100.2, at[1],
                        new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.CARROT));
                drop.setDeltaMovement(0, 0, 0);
                level.addFreshEntity(drop);
            }
        });
        start(game);
        game.check(untilDone(game, -2, 2, 1, 5, 60), "поле убрано");
        home(game, 90);
        game.waitTicks(40);
        game.check(atPoint(game), "пришёл в точку (сейчас " + position(game) + ")");
        int left = lying(game);
        game.check(left == 0, "перед уходом всё подобрано (на земле осталось куч: " + left + ")");
        toggle(game);
    }

    /** Убирает поле и ждёт, пока мод не пойдёт домой к дальней точке. */
    private static void goingHome(Game game) {
        goingHome(game, -11.5);
    }

    private static void goingHome(Game game, double z) {
        trip(game, 100);
        game.command("tp @a 0.5 100 " + z + " 0 0");
        game.waitTicks(10);
        game.press("key.hvoya_farmer.mark_point");
        pointZ = z;
        start(game);
        game.check(untilDone(game, -2, 2, 1, 5, 60), "поле убрано");
        // Каждый тик записываем, что делает переход: пригодится, если домой так и не пойдёт.
        java.util.List<String> trace = new java.util.ArrayList<>();
        boolean going = false;
        long end = System.nanoTime() + 30_000_000_000L;
        while (System.nanoTime() < end && !going) {
            game.waitTick();
            going = game.client(c -> c.options.keyUp.isDown() && c.player.getZ() < 0);
            String now = game.client(c -> trip(c));
            if (now != null && (trace.isEmpty() || !trace.get(trace.size() - 1).equals(now))) trace.add(now);
        }
        game.check(going, "мод пошёл домой");
        if (!going) {
            trace.stream().limit(90).forEach(game::note);
            diagnose(game);
        }
    }

    /** Что мод думает, когда не идёт: для разбора, чья ошибка. */
    private static void diagnose(Game game) {
        game.screenshot("farmer-stuck");
        game.note("стоит " + position(game) + ", поле " + java.util.Arrays.toString(count(game, -2, 2, 1, 5))
                + ", зоны " + game.client(c -> {
                    try {
                        Object farmer = Class.forName("studio.hvoya.farmer.FarmerMod").getMethod("farmer").invoke(null);
                        return String.valueOf(get(get(farmer, "config"), "zones"));
                    } catch (ReflectiveOperationException e) {
                        return e.toString();
                    }
                })
                + ", на земле " + game.server(s -> Game.overworld(s).getEntitiesOfClass(
                        net.minecraft.world.entity.item.ItemEntity.class,
                        new net.minecraft.world.phys.AABB(new BlockPos(0, 100, 0)).inflate(20)).stream()
                        .map(e -> e.getItem() + " " + e.blockPosition().toShortString()).toList()));
        for (int i = 0; i < 3; i++) {
            game.note(game.client(c -> {
                try {
                    Object farmer = Class.forName("studio.hvoya.farmer.FarmerMod").getMethod("farmer").invoke(null);
                    return "farmer " + fields(farmer, "ticks", "enabled", "idleSince", "nextAction", "breaking")
                            + "; homing " + fields(get(farmer, "homing"), "armed", "outing", "stranded", "dead",
                                    "holdUntil", "hurtUntil", "retryAt", "quietSince")
                            + "; walker " + fields(get(farmer, "walker"), "goal", "stuck")
                            + "; trip " + (get(get(farmer, "trip"), "goal") != null);
                } catch (ReflectiveOperationException e) {
                    return "не прочитать: " + e;
                }
            }));
            game.waitTicks(40);
        }
    }

    private static String decision(net.minecraft.client.Minecraft c) {
        try {
            Object farmer = Class.forName("studio.hvoya.farmer.FarmerMod").getMethod("farmer").invoke(null);
            Object trip = get(farmer, "trip");
            return fields(get(farmer, "homing"), "armed", "outing", "stranded", "home")
                    + "переход " + (get(trip, "goal") != null) + ", обход " + (get(get(farmer, "walker"), "goal") != null);
        } catch (ReflectiveOperationException e) {
            return "не прочитать: " + e;
        }
    }

    /** Состояние перехода или null, если мод никуда не идёт. */
    private static String trip(net.minecraft.client.Minecraft c) {
        try {
            Object farmer = Class.forName("studio.hvoya.farmer.FarmerMod").getMethod("farmer").invoke(null);
            Object trip = get(farmer, "trip");
            if (get(trip, "goal") == null) return null;
            Object follower = get(trip, "follower");
            String way = "дороги нет";
            if (follower != null) {
                var path = (java.util.List<?>) get(follower, "path");
                way = fields(follower, "next", "aim") + "путь " + path.size() + ", идём к "
                        + path.get(Math.min((int) get(follower, "aim"), path.size() - 1));
            }
            return String.format(java.util.Locale.ROOT, "%.2f %.3f %.2f yaw %.0f земля %b ", c.player.getX(),
                    c.player.getY(), c.player.getZ(), c.player.getYRot(), c.player.onGround())
                    + fields(trip, "replans") + way;
        } catch (ReflectiveOperationException e) {
            return "не прочитать: " + e;
        }
    }

    private static Object get(Object from, String name) throws ReflectiveOperationException {
        var field = from.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(from);
    }

    private static String fields(Object from, String... names) throws ReflectiveOperationException {
        StringBuilder all = new StringBuilder();
        for (String name : names) all.append(name).append('=').append(get(from, name)).append(' ');
        return all.toString();
    }

    /** От урона мод останавливается на 10 секунд, потом продолжает дорогу. */
    private static void damage(Game game) {
        goingHome(game);
        game.command("damage @p 2");
        game.waitTicks(10);
        String stopped = position(game);
        boolean walked = false;
        for (int i = 0; i < 150; i++) {
            game.waitTick();
            walked |= game.client(c -> c.options.keyUp.isDown());
        }
        game.check(!walked && position(game).equals(stopped),
                "урон: стоит и ждёт (было " + stopped + ", стало " + position(game) + ")");
        home(game, 60);
        game.check(atPoint(game), "урон: после паузы дошёл до точки (сейчас " + position(game) + ")");
        toggle(game);
    }

    private static void water(Game game) {
        goingHome(game);
        game.command("fill -4 99 -6 4 99 -6 water");
        boolean wet = false;
        float full = health(game);
        long end = System.nanoTime() + 60_000_000_000L;
        while (System.nanoTime() < end && !atPoint(game)) {
            game.waitTick();
            wet |= game.client(c -> c.player.isInWater());
        }
        game.screenshot("farmer-10-water");
        game.check(!wet, "в воду на пути не заходил");
        game.check(atPoint(game), "обошёл воду и пришёл в точку (сейчас " + position(game) + ")");
        game.check(health(game) >= full, "урона нет");
        toggle(game);
        game.command("fill -4 99 -6 4 99 -6 stone");
    }

    /** Убирает все зоны кнопками «✕» в настройках. */
    private static void clearZones(Game game) {
        game.press("key.hvoya_farmer.settings");
        game.waitFor("настройки", c -> Scenarios.screenIs(c, "SettingsScreen"), 15);
        for (int i = 0; i < 10 && !game.literal("✕").isEmpty(); i++) {
            game.click(game.literal("✕").get(0));
        }
        game.clickButton("gui.done");
        game.waitNoScreen();
    }

    private static void addZone(Game game, int x1, int z1, int x2, int z2) {
        game.command("fill " + x1 + " 99 " + z1 + " " + x2 + " 99 " + z2 + " farmland[moisture=7]");
        corner(game, x1, z1);
        game.waitTicks(10);
        corner(game, x2, z2);
        game.waitFor("выбор схемы", c -> Scenarios.screenIs(c, "SchemeListScreen"), 15);
        game.clickButton("screen.hvoya_farmer.pick");
        game.waitNoScreen();
    }

    private static void setup(Game game) {
        game.press("key.hvoya_farmer.settings");
        game.waitFor("настройки", c -> Scenarios.screenIs(c, "SettingsScreen"), 15);
        game.set("option.hvoya_farmer.walk", true);
        game.set("option.hvoya_farmer.only_zones", true);
        game.set("option.hvoya_farmer.bone_meal", false);
        game.clickButton("screen.hvoya_farmer.walking");
        game.waitTicks(10);
        game.set("option.hvoya_farmer.return_when_done", true);
        game.clickButton("gui.done");
        game.waitTicks(5);
        game.closeScreen();
        game.command("gamerule " + Game.rule("keepInventory", "keep_inventory") + " true");
    }

    /** Умер по дороге, возродился в трёх блоках от точки: сам никуда не идёт, пока игрок не нажмёт клавишу. */
    private static void death(Game game, boolean immediate) {
        game.closeScreen();
        game.command("gamerule " + Game.rule("doImmediateRespawn", "immediate_respawn") + " " + immediate);
        clearZones(game);
        game.command("fill -12 99 -12 12 99 12 stone");
        game.command("fill -12 100 -12 12 103 12 air");
        addZone(game, -2, 2, 1, 11);
        game.command("spawnpoint @p 0 100 -8");
        goingHome(game);
        game.command("kill @p");
        if (!immediate) {
            game.waitFor("экран смерти", c -> c.screen instanceof net.minecraft.client.gui.screens.DeathScreen, 15);
            game.waitTicks(40);
            game.clickButton("deathScreen.respawn");
        }
        game.waitFor("возрождение", c -> c.screen == null && c.player != null && c.player.isAlive()
                && Math.abs(c.player.getZ() + 7.5) < 1.5, 30);
        game.waitTicks(20);
        // Работа на поле есть: без смерти мод пошёл бы за ней.
        field(game, -2, 2, 1, 11);
        String start = position(game);
        boolean walked = false;
        for (int i = 0; i < 600; i++) {
            game.waitTick();
            walked |= game.client(c -> c.options.keyUp.isDown());
        }
        game.check(!walked && position(game).equals(start), "после возрождения сам не идёт (было " + start
                + ", стало " + position(game) + ")");
        game.screenshot(immediate ? "farmer-12-immediate-respawn" : "farmer-11-respawn");
        // Игрок сам подходит к полю и нажимает «вперёд»: мод снова ходит.
        game.command("tp @a 0.5 100 0.5 0 0");
        game.waitTicks(10);
        String before = "стоит " + position(game) + ", " + game.client(c -> decision(c)) + ", спелых и пустых "
                + java.util.Arrays.toString(count(game, -2, 2, 1, 11));
        game.tap(87);
        // Каждый тик: мод мог уже и пройти, и встать между двумя проверками.
        java.util.List<String> trace = new java.util.ArrayList<>();
        boolean goes = false;
        long end = System.nanoTime() + 20_000_000_000L;
        while (System.nanoTime() < end && !goes) {
            game.waitTick();
            goes = game.client(c -> c.options.keyUp.isDown());
            String now = game.client(c -> decision(c));
            if (trace.isEmpty() || !trace.get(trace.size() - 1).endsWith(now)) trace.add(position(game) + " " + now);
        }
        game.check(goes, "после нажатия игрока мод снова ходит по зоне");
        if (!goes) {
            game.note("до нажатия " + before);
            trace.stream().limit(40).forEach(game::note);
            game.note("поле после " + java.util.Arrays.toString(count(game, -2, 2, 1, 11)));
            diagnose(game);
        }
        toggle(game);
    }

    /** Переходы длиннее 16 блоков (gametests.txt, M10): домой спиной к точке, по диагонали, с дверью, на поле. */
    static void longScenario(Game game) {
        // Дальность перехода у мода — 64 блока, а после работы игрок может стоять на 4 блока дальше 8,5:
        // поэтому самая дальняя точка — 59 блоков.
        longScenario(game, new int[][] {{0, -9}, {0, -9}, {0, -12}, {0, -22}, {0, -42}, {0, -50}, {-35, -27}, {0, -50}, {0, -47}}, true);
    }

    static void longScenario(Game game, int[][] points, boolean extras) {
        if (!Scenarios.loaded(game, "key.hvoya_farmer.toggle")) return;
        game.createWorld();
        Scenarios.stage(game);
        // Дальние клетки должны быть у клиента: при прорисовке в два чанка их там нет.
        // Оба числа клиента сразу: иначе встроенный сервер тут же вернёт свои два чанка.
        game.onClient(c -> {
            c.options.renderDistance().set(8);
            c.options.setServerRenderDistance(8);
            // Сервер шлёт чанки по тому, что игрок сам о себе сообщил.
            c.options.broadcastOptions();
        });
        // Одной настройки клиента мало: сервер уже прислал свои два чанка, и клиент берёт меньшее.
        game.onServer(server -> server.getPlayerList().setViewDistance(8));
        game.waitTicks(100);
        game.check(game.client(c -> c.level.getChunkSource().hasChunk(0, -4)), "чанк с дальней точкой у клиента есть (прорисовка "
                + game.client(c -> c.options.getEffectiveRenderDistance()) + ", сервер "
                + game.server(server -> server.getPlayerList().getViewDistance()) + ")");
        game.part("настройка ходьбы и возврата", () -> setup(game));
        game.command("fill -40 99 -56 12 99 12 stone");
        game.command("fill -40 100 -56 12 103 12 air");
        game.part("зона", () -> addZone(game, -1, 9, 1, 11));
        for (int i = 0; i < points.length; i++) {
            int[] point = points[i];
            int number = i + 1;
            game.part("дорога домой " + number, () -> longWay(game, "дорога домой " + number, point[0], point[1]));
        }
        if (!extras) return;
        game.part("длинная дорога через дверь", () -> {
            game.command("fill -40 100 -10 12 102 -10 stone_bricks");
            game.command("setblock 0 100 -10 oak_door[half=lower,facing=south]");
            game.command("setblock 0 101 -10 oak_door[half=upper,facing=south]");
            longWay(game, "через дверь", 0, -30);
            game.check(!state(game, 0, 100, -10).getValue(DoorBlock.OPEN), "дверь на длинной дороге закрыта");
            game.command("fill -40 100 -10 12 102 -10 air");
        });
        game.part("дальнее поле в сорока блоках", () -> farTrip(game));
    }

    private static void mark(Game game, int x, int z) {
        game.command("tp @a " + (x + 0.5) + " 100 " + (z + 0.5) + " 0 0");
        game.waitTicks(20);
        game.press("key.hvoya_farmer.mark_point");
        pointX = x + 0.5;
        pointZ = z + 0.5;
    }

    private static int noWay(Game game) {
        return game.client(c -> {
            try {
                Object farmer = Class.forName("studio.hvoya.farmer.FarmerMod").getMethod("farmer").invoke(null);
                return (Integer) farmer.getClass().getMethod("noWayCount").invoke(farmer);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
    }

    private static void longWay(Game game, String what, int x, int z) {
        game.closeScreen();
        game.command("kill @e[type=item]");
        game.command("clear @a");
        Items.give(game, 0, net.minecraft.world.item.Items.WHEAT_SEEDS, 64);
        mark(game, x, z);
        game.command("fill -1 99 9 1 99 11 farmland[moisture=7]");
        game.command("fill -1 100 9 1 100 11 wheat[age=7]");
        // Спиной к точке: взгляд на юг, точка на севере.
        Scenarios.stand(game, 0.5, 8.5, 0.5, 100, 10.5);
        int before = noWay(game);
        double length = Math.hypot(pointX - 0.5, pointZ - 8.5);
        toggle(game);
        game.check(untilDone(game, -1, 9, 1, 11, 60), what + ": поле убрано");
        game.note(what + ": стоит " + position(game) + ", взгляд " + game.client(c -> (int) c.player.getYRot())
                + ", до точки " + Math.round(length));
        java.util.List<String> trace = new java.util.ArrayList<>();
        String last = "";
        long end = System.nanoTime() + 45_000_000_000L;
        while (System.nanoTime() < end && !atPoint(game) && noWay(game) == before) {
            game.waitTick();
            String now = game.client(c -> trip(c));
            // Пишем перемены: новая клетка пути, новый поиск.
            if (now == null) continue;
            String key = now.substring(Math.max(0, now.indexOf("replans=")));
            if (!key.equals(last)) trace.add(now);
            last = key;
        }
        if (!atPoint(game)) {
            trace.stream().limit(40).forEach(game::note);
            game.note("... всего записей " + trace.size());
            trace.stream().skip(Math.max(40, trace.size() - 30)).forEach(game::note);
            game.note("точки " + game.client(c -> {
                try {
                    Object farmer = Class.forName("studio.hvoya.farmer.FarmerMod").getMethod("farmer").invoke(null);
                    return String.valueOf(get(get(farmer, "config"), "returnPoints"));
                } catch (ReflectiveOperationException e) {
                    return e.toString();
                }
            }));
        }
        game.check(atPoint(game) && noWay(game) == before, what + ": " + Math.round(length)
                + " блоков, пришёл в точку без «нет дороги» (сейчас " + position(game) + ")");
        if (!atPoint(game)) diagnose(game);
        toggle(game);
    }

    /** Убрал ближнее поле — пошёл прямо на дальнее, потом домой. */
    private static void farTrip(Game game) {
        game.closeScreen();
        game.command("kill @e[type=item]");
        game.command("clear @a");
        Items.give(game, 0, net.minecraft.world.item.Items.WHEAT_SEEDS, 64);
        addZone(game, -1, -34, 1, -32);
        mark(game, 0, -9);
        game.command("fill -1 100 9 1 100 11 wheat[age=7]");
        game.command("fill -1 100 -34 1 100 -32 wheat[age=7]");
        Scenarios.stand(game, 0.5, 8.5, 0.5, 100, 10.5);
        int before = noWay(game);
        toggle(game);
        game.check(untilDone(game, -1, 9, 1, 11, 60), "ближнее поле убрано");
        game.check(untilDone(game, -1, -34, 1, -32, 90), "дальнее поле убрано");
        home(game, 45);
        game.screenshot("farmer-15-far-field");
        game.check(atPoint(game) && noWay(game) == before,
                "после дальнего поля пришёл в точку без «нет дороги» (сейчас " + position(game) + ")");
        if (!atPoint(game)) diagnose(game);
        toggle(game);
    }

    /** Клетки поля, что остались спелыми или пустыми. */
    private static String left(Game game, int[] z) {
        return game.server(s -> {
            StringBuilder all = new StringBuilder();
            for (int x = z[0]; x <= z[2]; x++) {
                for (int at = z[1]; at <= z[3]; at++) {
                    BlockState crop = Game.overworld(s).getBlockState(new BlockPos(x, 100, at));
                    if (!crop.is(Blocks.WHEAT)) {
                        all.append(" пусто ").append(x).append(',').append(at).append(" (под ним ")
                                .append(Game.overworld(s).getBlockState(new BlockPos(x, 99, at)).getBlock()).append(')');
                    }
                    else if (((CropBlock) Blocks.WHEAT).isMaxAge(crop)) all.append(" спелое ").append(x).append(',').append(at);
                }
            }
            return all.toString();
        });
    }

    /** Две зоны: обе должны быть убраны без захода на точку между переходами, потом — домой. */
    private static void fields(Game game, String what, int[][] zones, boolean channel) {
        game.closeScreen();
        clearZones(game);
        game.command("kill @e[type=item]");
        game.command("fill -12 99 -12 12 99 12 stone");
        game.command("fill -12 100 -12 12 103 12 air");
        game.command("clear @a");
        Items.give(game, 0, net.minecraft.world.item.Items.WHEAT_SEEDS, 64);
        for (int[] z : zones) addZone(game, z[0], z[1], z[2], z[3]);
        // Канал от первого ряда поля до края площадки: обойти можно только с севера.
        if (channel) game.command("fill -1 99 2 -1 99 12 water");
        game.command("tp @a 0.5 100 -8.5 0 0");
        game.waitTicks(10);
        game.press("key.hvoya_farmer.mark_point");
        pointZ = -8.5;
        for (int[] z : zones) {
            game.command("fill " + z[0] + " 100 " + z[1] + " " + z[2] + " 100 " + z[3] + " wheat[age=7]");
        }
        int[] first = zones[0];
        Scenarios.stand(game, (first[0] + first[2]) / 2.0 + 0.5, 0.5, (first[0] + first[2]) / 2.0 + 0.5, 100, 3.5);
        float full = health(game);
        toggle(game);
        boolean done = false;
        boolean home = false;
        boolean wet = false;
        int tick = 0;
        String left = "";
        java.util.List<String> trace = new java.util.ArrayList<>();
        String last = "";
        long end = System.nanoTime() + 150_000_000_000L;
        while (System.nanoTime() < end && !done) {
            game.waitTick();
            boolean at = atPoint(game);
            // Перемены в том, что мод решил, и где он при этом стоял.
            String now = game.client(c -> decision(c));
            if (!now.equals(last) || at && !home) {
                trace.add("тик " + tick + " " + position(game) + (at ? " НА ТОЧКЕ " : " ") + now);
                last = now;
            }
            home |= at;
            wet |= game.client(c -> c.player.isInWater());
            if (++tick % 20 != 0) continue;
            done = true;
            StringBuilder state = new StringBuilder();
            for (int[] z : zones) {
                int[] cells = count(game, z[0], z[1], z[2], z[3]);
                done &= cells[0] == 0 && cells[1] == 0;
                state.append(" [спелых ").append(cells[0]).append(", пустых ").append(cells[1]).append(']');
            }
            left = state.toString();
        }
        game.screenshot("farmer-13-" + (channel ? "channel" : "far"));
        if (!done) {
            for (int[] z : zones) game.note("осталось:" + left(game, z));
            diagnose(game);
        }
        if (!done || home) {
            trace.stream().limit(150).forEach(game::note);
        }
        game.check(done, what + ": убраны и засажены оба поля" + left + ", стоит " + position(game));
        game.check(!home, what + ": между полями на точку не заходил");
        game.check(!wet, what + ": в воду не заходил");
        home(game, 60);
        game.check(atPoint(game), what + ": когда всё убрано, пришёл в точку (сейчас " + position(game) + ")");
        game.check(health(game) >= full, what + ": урона нет");
        toggle(game);
    }

    /** Мод идёт домой; игрок вмешивается — мод отпускает управление и сам больше не идёт. */
    private static void interrupt(Game game, String what, Runnable how) {
        // Далеко от поля, чтобы дорога была долгой.
        goingHome(game);
        how.run();
        game.waitTicks(10);
        String stopped = position(game);
        boolean released = game.client(c -> !c.options.keyUp.isDown());
        game.waitTicks(200);
        game.check(released && position(game).equals(stopped),
                what + ": управление отдано и мод не идёт (было " + stopped + ", стало " + position(game) + ")");
        toggle(game);
    }
}
//? end
