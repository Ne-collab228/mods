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

    private Farmer() {
    }

    static void run(Game game) {
        if (!Scenarios.loaded(game, "key.hvoya_farmer.toggle")) return;
        game.createWorld();
        Scenarios.stage(game);
        game.part("сбор и посадка на месте", () -> near(game));
        game.part("зона и обход", () -> zone(game));
        game.part("возврат через деревянную дверь", () -> wooden(game));
        game.part("железная дверь", () -> iron(game));
        game.part("лавовый котёл и воронка на пути", () -> hazards(game));
        game.part("точка на нижней плите", () -> slab(game));
        game.part("дроп на поле перед уходом домой", () -> drops(game));
        game.part("клавиша движения возвращает управление", () -> interrupt(game, "клавиша «назад»",
                () -> game.tap(83)));
        game.part("урон по дороге", () -> interrupt(game, "урон", () -> game.command("damage @p 2")));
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
        return door.getBlock() instanceof DoorBlock && door.getValue(DoorBlock.OPEN);
    }

    private static boolean atPoint(Game game) {
        return game.client(c -> Math.abs(c.player.getX() - 0.5) < 1.5 && Math.abs(c.player.getZ() + 5.5) < 1.5);
    }

    private static void wooden(Game game) {
        wall(game, "oak_door");
        // Точка возврата — за стеной.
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

        field(game, -2, 2, 1, 5);
        Scenarios.stand(game, 0.5, 0.5, 0.5, 100, 4);
        toggle(game);
        boolean done = untilDone(game, -2, 2, 1, 5, 60);
        game.check(done, "поле перед стеной убрано");
        boolean opened = false;
        boolean back = false;
        long end = System.nanoTime() + 45_000_000_000L;
        while (System.nanoTime() < end && !back) {
            game.waitTick();
            opened |= doorOpen(game);
            back = atPoint(game);
        }
        game.waitTicks(40);
        game.screenshot("farmer-7-returned");
        game.check(back, "вернулся в отмеченную точку (сейчас " + position(game) + ")");
        game.check(opened, "деревянную дверь открывал");
        game.check(!doorOpen(game), "дверь за собой закрыл");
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

    /** Мод идёт домой; игрок вмешивается — мод отпускает управление и сам больше не идёт. */
    private static void interrupt(Game game, String what, Runnable how) {
        trip(game, 100);
        // Далеко от поля, чтобы дорога была долгой.
        game.command("tp @a 0.5 100 -11.5 0 0");
        game.waitTicks(10);
        game.press("key.hvoya_farmer.mark_point");
        start(game);
        game.check(untilDone(game, -2, 2, 1, 5, 60), "поле убрано");
        boolean going = game.await(c -> c.options.keyUp.isDown() && c.player.getZ() < 0, 30);
        game.check(going, "мод пошёл домой");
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
