//? if <26.1
package studio.hvoya.selftest.scenario;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import studio.hvoya.selftest.Game;
import studio.hvoya.selftest.TextSpy;

/** Все четыре мода в одной игре. */
final class Together {
    private static final BlockPos CHEST = new BlockPos(5, 100, 0);
    private static final String[] MODS = {"sorter", "hud", "finder", "farmer"};

    private Together() {
    }

    /**
     * Один запуск на версию: все моды вместе и по короткой проверке каждого. На 26.x модов два —
     * Sorter и Finder.
     */
    static void run(Game game) {
        boolean four = Game.allFourMods();
        boolean all = Scenarios.loaded(game, "key.hvoya_sorter.sort");
        all &= Scenarios.loaded(game, "key.hvoya_finder.search");
        if (four) {
            all &= Scenarios.loaded(game, "key.hvoya_hud.toggle");
            all &= Scenarios.loaded(game, "key.hvoya_farmer.toggle");
        }
        if (!all) return;
        game.createWorld();
        Menu.keyConflicts(game);
        Scenarios.stage(game);
        for (String mod : four ? MODS : new String[] {"sorter", "finder"}) {
            game.part("настройки " + mod, () -> Menu.settings(game, mod));
        }
        game.part("Finder помнит отсортированное", () -> sortedMemory(game));
        if (four) {
            game.part("HUD считает урожай Farmer", () -> harvest(game));
            game.part("HUD и подсветка Finder на одном экране", () -> screen(game));
            game.part("открытый сундук останавливает ходьбу", () -> walk(game));
        } else {
            game.part("поиск и подсветка", () -> find(game));
        }
        game.part("поиск в книге рецептов", () -> Sorter.recipeBook(game));
    }

    /** Ждёт, пока в окне поиска не нарисуются результаты: раньше этого игроку нечего выбирать. */
    private static void results(Game game) {
        boolean shown = false;
        for (int i = 0; i < 10 && !shown; i++) {
            shown = game.drawn().stream().anyMatch(t -> Game.isKey(t, "screen.hvoya_finder.nearest"));
        }
        game.check(shown, "в окне поиска есть результаты");
    }

    /** Найти первый запомненный предмет и увидеть одну светящуюся метку. */
    private static void find(Game game) {
        Scenarios.stand(game, 0.5, -4.5, 5.5, 101, 0.5);
        game.press("key.hvoya_finder.search");
        game.waitFor("окно поиска", c -> Scenarios.screenIs(c, "SearchScreen"), 15);
        results(game);
        game.pressCode(257); // Enter: первый результат
        game.waitTicks(20);
        game.check(Finder.glowing(game) == 1, "сундук подсвечен");
        game.check(game.drawn().stream().anyMatch(t -> Game.isKey(t, "hud.hvoya_finder.status")), "строка Finder на экране");
        game.screenshot("together-1-highlight");
        game.press("key.hvoya_finder.clear");
    }

    private static String memory(Game game) {
        Path folder = game.client(c -> c.gameDirectory.toPath().resolve("config/hvoya_finder"));
        try (Stream<Path> files = Files.list(folder)) {
            StringBuilder all = new StringBuilder();
            for (Path file : files.filter(f -> f.toString().endsWith(".json")).toList()) {
                all.append(Files.readString(file, StandardCharsets.UTF_8));
            }
            return all.toString();
        } catch (IOException e) {
            return "";
        }
    }

    private static void sortedMemory(Game game) {
        game.command("setblock 5 100 0 chest[facing=north]");
        game.waitTicks(3);
        Items.put(game, CHEST, 3, net.minecraft.world.item.Items.DIAMOND, 5);
        Items.put(game, CHEST, 9, net.minecraft.world.item.Items.COBBLESTONE, 10);
        Items.put(game, CHEST, 17, net.minecraft.world.item.Items.DIAMOND, 4);
        Items.put(game, CHEST, 22, net.minecraft.world.item.Items.OAK_PLANKS, 7);
        Scenarios.stand(game, 5.5, -1.5, 5.5, 100.5, 0.5);
        game.use();
        game.waitContainer();
        game.container().hover(false, 0);
        game.press("key.hvoya_sorter.sort");
        List<Items.Stack> sorted = game.settle(() -> Items.opened(game), 20, 400);
        game.check(Items.disorder(sorted, Items.range(0, 27)).isEmpty(), "сундук отсортирован: " + sorted);
        game.closeScreen();
        game.waitTicks(10);
        List<String> expected = new ArrayList<>();
        for (Items.Stack stack : sorted) {
            if (!stack.empty()) expected.add(BuiltInRegistries.ITEM.getKey(stack.item()).toString() + ":" + stack.count());
        }
        List<String> remembered = new ArrayList<>();
        var found = Pattern.compile("\"id\":\"([^\"]+)\"[^}]*?\"count\":([0-9]+)").matcher(memory(game));
        while (found.find()) remembered.add(found.group(1) + ":" + found.group(2));
        game.check(remembered.equals(expected), "Finder запомнил отсортированное: в сундуке " + expected
                + ", в памяти " + remembered);
    }

    private static int[] field(Game game) {
        return game.server(s -> {
            int ripe = 0, empty = 0;
            for (int x = -1; x <= 1; x++) {
                for (int z = 1; z <= 2; z++) {
                    var state = Game.overworld(s).getBlockState(new BlockPos(x, 100, z));
                    if (!state.is(Blocks.WHEAT)) empty++;
                    else if (((CropBlock) Blocks.WHEAT).isMaxAge(state)) ripe++;
                }
            }
            return new int[] {ripe, empty};
        });
    }

    private static void sow(Game game) {
        game.command("fill -1 99 1 1 99 2 farmland[moisture=7]");
        game.command("fill -1 100 1 1 100 2 wheat[age=7]");
    }

    private static void harvest(Game game) {
        game.command("clear @a");
        Items.give(game, 0, net.minecraft.world.item.Items.WHEAT_SEEDS, 64);
        game.press("key.hvoya_farmer.settings");
        game.set("option.hvoya_farmer.bone_meal", false);
        game.clickButton("gui.done");
        game.waitNoScreen();
        sow(game);
        Scenarios.stand(game, 0.5, 0.5, 0.5, 100, 2);
        game.press("key.hvoya_farmer.toggle");
        game.waitTicks(200);
        game.press("key.hvoya_farmer.toggle");
        int[] left = field(game);
        game.check(left[0] == 0 && left[1] == 0, "Farmer убрал и засадил шесть клеток");
        game.waitTicks(10);
        String counter = game.drawn().stream()
                .filter(t -> t.getContents() instanceof TranslatableContents c && c.getKey().equals("hud.hvoya_hud.harvest"))
                .map(t -> java.util.Arrays.toString(((TranslatableContents) t.getContents()).getArgs()))
                .findFirst().orElse("нет строки");
        game.check(counter.equals("[6, 6]"), "HUD посчитал урожай Farmer: " + counter);
    }

    private static void screen(Game game) {
        Hud.cycle(game, true);
        game.waitTicks(60);
        game.command("time set night");
        game.onServer(server -> {
            var pickaxe = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_PICKAXE);
            pickaxe.setDamageValue(100);
            // В левой руке: прочность показывают только у надетого и взятого.
            Game.player(server).getInventory().setItem(40, pickaxe);
        });
        Scenarios.stand(game, 0.5, -4.5, 5.5, 101, 0.5);
        game.press("key.hvoya_finder.search");
        game.waitFor("окно поиска", c -> Scenarios.screenIs(c, "SearchScreen"), 15);
        results(game);
        game.pressCode(257); // Enter: первый результат
        game.waitTicks(20);
        List<TextSpy.Line> lines = game.drawnAt();
        List<TextSpy.Line> status = lines.stream().filter(l -> Game.isKey(l.text(), "hud.hvoya_finder.status")).toList();
        List<TextSpy.Line> hud = lines.stream().filter(l -> Hud.ours(l.text())).toList();
        game.check(!status.isEmpty() && !hud.isEmpty(), "на экране и HUD, и строка Finder");
        List<String> shown = lines.stream().map(l -> l.text().getString()).toList();
        game.check(shown.contains("XYZ 0 100 -5"), "HUD: координаты");
        game.check(shown.stream().anyMatch(t -> t.matches(".*(9:(10|0[0-9])).*")), "HUD: до рассвета около 9:10 (не раньше 9:00)");
        game.check(shown.contains("150"), "HUD: прочность кирки 150");
        game.check(Finder.glowing(game) == 1, "сундук подсвечен");
        List<String> clashes = new ArrayList<>();
        for (TextSpy.Line line : status) {
            for (TextSpy.Line other : hud) {
                if (line.overlaps(other)) clashes.add(line + " и " + other);
            }
        }
        game.check(clashes.isEmpty(), "строка Finder не лежит на блоках HUD: " + clashes.stream().distinct().toList());
        game.screenshot("together-1-hud-and-highlight");
        game.press("key.hvoya_finder.clear");
        Hud.cycle(game, false);
        game.command("time set noon");
    }

    private static void walk(Game game) {
        game.command("kill @e[type=item]");
        game.press("key.hvoya_farmer.settings");
        game.set("option.hvoya_farmer.walk", true);
        game.clickButton("gui.done");
        game.waitNoScreen();
        game.command("fill -1 99 4 1 99 11 farmland[moisture=7]");
        // Ходит мод только по отмеченным зонам.
        Farmer.corner(game, -1, 4);
        game.waitTicks(10);
        Farmer.corner(game, 1, 11);
        game.waitFor("выбор схемы", c -> Scenarios.screenIs(c, "SchemeListScreen"), 15);
        game.clickButton("screen.hvoya_farmer.pick");
        game.waitNoScreen();
        game.command("fill -1 100 4 1 100 11 wheat[age=7]");
        // Ходить мод начинает, только когда игрок стоит у самой зоны.
        Scenarios.stand(game, 0.5, 3.5, 0.5, 100, 6);
        game.press("key.hvoya_farmer.toggle");
        game.check(game.await(c -> c.options.keyUp.isDown(), 30), "Farmer пошёл по полю");
        game.onServer(server -> Game.player(server)
                .openMenu((MenuProvider) Game.overworld(server).getBlockEntity(CHEST)));
        game.waitContainer();
        String stopped = game.client(c -> c.player.blockPosition().toString());
        game.waitTicks(100);
        boolean down = game.client(c -> c.options.keyUp.isDown());
        String now = game.client(c -> c.player.blockPosition().toString());
        game.check(!down && now.equals(stopped), "пока сундук открыт, Farmer стоит (было " + stopped + ", стало " + now + ")");
        game.screenshot("together-2-chest-while-walking");
        game.closeScreen();
        game.press("key.hvoya_farmer.toggle");
    }
}
//? end
