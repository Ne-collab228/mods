//? if <26.1
package studio.hvoya.selftest.scenario;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import studio.hvoya.selftest.Game;

/** Память об открытых сундуках, поиск по названию и id, подсветка сквозь стену. */
final class Finder {
    /** Цвет подсветки по умолчанию. */
    private static final int GLOW = 0x4FB36A;

    private Finder() {
    }

    static void run(Game game) {
        if (!Scenarios.loaded(game, "key.hvoya_finder.search")) return;
        game.createWorld();
        Scenarios.stage(game);
        game.part("клавиши", () -> keys(game));
        game.part("запоминание", () -> remember(game));
        game.part("поиск и подсветка", () -> highlight(game));
        game.part("после перезахода", () -> again(game));
        game.part("сломанный сундук", () -> broken(game));
        game.part("половина двойного сундука", () -> half(game));
        game.part("имена, книги, зелья", () -> variants(game));
        game.part("дальний сундук", () -> far(game));
        game.part("замурованный сундук после перезахода", () -> sealed(game));
        game.part("придавленный сундук, потом три обычных", () -> notOpening(game, "придавленный сундук", 4,
                new net.minecraft.world.item.Item[] {net.minecraft.world.item.Items.OAK_LOG,
                        net.minecraft.world.item.Items.SPRUCE_LOG, net.minecraft.world.item.Items.BIRCH_LOG,
                        net.minecraft.world.item.Items.JUNGLE_LOG}));
        game.part("шалкер без места, потом три обычных", () -> notOpening(game, "шалкер без места", 7,
                new net.minecraft.world.item.Item[] {net.minecraft.world.item.Items.WHITE_WOOL,
                        net.minecraft.world.item.Items.RED_WOOL, net.minecraft.world.item.Items.BLUE_WOOL,
                        net.minecraft.world.item.Items.LIME_WOOL}));
        game.part("запертый сундук, потом три обычных", () -> notOpening(game, "запертый сундук", 10,
                new net.minecraft.world.item.Item[] {net.minecraft.world.item.Items.BRICKS,
                        net.minecraft.world.item.Items.SANDSTONE, net.minecraft.world.item.Items.GRANITE,
                        net.minecraft.world.item.Items.DIORITE}));
        game.part("выход сразу после закрытия сундука", () -> quickLeave(game));
        game.part("поиск сразу после входа", () -> atOnce(game));
    }

    private static String memory(Game game) {
        Path folder = game.client(c -> c.gameDirectory.toPath().resolve("config/hvoya_finder"));
        if (!Files.isDirectory(folder)) return "";
        try (Stream<Path> files = Files.list(folder)) {
            StringBuilder all = new StringBuilder();
            for (Path file : files.filter(f -> f.toString().endsWith(".json")).toList()) {
                all.append(Files.readString(file, StandardCharsets.UTF_8));
            }
            return all.toString();
        } catch (IOException e) {
            return "не прочитать: " + e;
        }
    }

    private static void chest(Game game, int x, int z, double fromX, double fromZ, net.minecraft.world.item.Item item,
            int count) {
        game.command("setblock " + x + " 100 " + z + " chest[facing=north]");
        game.waitTicks(3);
        Items.put(game, new BlockPos(x, 100, z), 4, item, count);
        Scenarios.stand(game, fromX, fromZ, x + 0.5, 100.5, z + 0.5);
        game.use();
        game.waitContainer();
        game.closeScreen();
        game.waitTicks(10);
    }

    private static void keys(Game game) {
        for (String[] key : new String[][] {{"search", "o"}, {"clear", "end"}}) {
            String bound = game.client(c -> {
                for (var mapping : c.options.keyMappings) {
                    if (mapping.getName().equals("key.hvoya_finder." + key[0])) return mapping.saveString();
                }
                return "нет";
            });
            game.check(bound.equals("key.keyboard." + key[1]), "клавиша " + key[0] + " — " + key[1] + ": " + bound);
        }
    }

    /** Что запомнено в клетке: «вид×число» или null, если записи нет. */
    private static String stored(Game game, int x, int z) {
        for (String json : memory(game).split("(?<=\\})(?=\\{\")")) {
            if (json.isBlank()) continue;
            var chests = com.google.gson.JsonParser.parseString(json).getAsJsonObject().getAsJsonArray("chests");
            for (var element : chests) {
                var chest = element.getAsJsonObject();
                if (chest.get("x").getAsInt() != x || chest.get("z").getAsInt() != z) continue;
                StringBuilder items = new StringBuilder();
                for (var item : chest.getAsJsonArray("items")) {
                    items.append(item.getAsJsonObject().get("id").getAsString().replace("minecraft:", "")).append('×')
                            .append(item.getAsJsonObject().get("count").getAsInt()).append(' ');
                }
                return items.toString().trim();
            }
        }
        return null;
    }

    private static String id(net.minecraft.world.item.Item item) {
        return net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item).getPath();
    }

    private static void look(Game game, int x, int z) {
        Scenarios.stand(game, x + 0.5, z - 1.5, x + 0.5, 100.5, z + 0.5);
    }

    /** Щелчок по тому, что не откроется, и сразу три обычных сундука: ничьё содержимое не уехало к соседу. */
    private static void notOpening(Game game, String what, int z, net.minecraft.world.item.Item[] items) {
        game.command("gamemode survival @a");
        game.command("clear @a");
        int[] at = {-7, -3, 1, 5};
        String first = what.startsWith("шалкер") ? "shulker_box" : "chest[facing=north]";
        game.command("setblock " + at[0] + " 100 " + z + " " + first);
        for (int i = 1; i < 4; i++) game.command("setblock " + at[i] + " 100 " + z + " chest[facing=north]");
        game.waitTicks(5);
        for (int i = 0; i < 4; i++) Items.put(game, new BlockPos(at[i], 100, z), 4, items[i], 11 + i);
        if (what.startsWith("запертый")) {
            game.command("data merge block " + at[0] + " 100 " + z + " " + Game.lock());
        } else {
            game.command("setblock " + at[0] + " 101 " + z + " stone");
        }
        game.waitTicks(10);
        look(game, at[0], z);
        long started = System.nanoTime();
        game.use();
        game.waitTicks(5);
        game.check(game.client(c -> c.screen == null), what + ": не открылся");
        for (int i = 1; i < 4; i++) {
            look(game, at[i], z);
            game.use();
            game.waitContainer();
            game.closeScreen();
        }
        double seconds = (System.nanoTime() - started) / 1e9;
        game.check(seconds < 10, what + ": три сундука открыты за " + Math.round(seconds * 10) / 10.0 + " с");
        game.waitTicks(40);
        for (int i = 1; i < 4; i++) {
            String wanted = id(items[i]) + "×" + (11 + i);
            String kept = stored(game, at[i], z);
            game.check(wanted.equals(kept), what + ": сундук " + i + " запомнен со своим содержимым (" + wanted
                    + "), в памяти: " + kept);
        }
        String blocked = stored(game, at[0], z);
        game.check(blocked == null, what + ": то, что не открылось, в память не попало: " + blocked);
        game.command("setblock " + at[0] + " 101 " + z + " air");
    }

    private static void quickLeave(Game game) {
        game.command("gamemode survival @a");
        game.command("clear @a");
        game.command("setblock 9 100 2 chest[facing=north]");
        game.waitTicks(5);
        Items.put(game, new BlockPos(9, 100, 2), 4, net.minecraft.world.item.Items.AMETHYST_SHARD, 7);
        look(game, 9, 2);
        game.use();
        game.waitContainer();
        game.closeScreen();
        game.leaveWorld();
        game.enterWorld();
        game.check("amethyst_shard×7".equals(stored(game, 9, 2)),
                "вышли сразу после закрытия: содержимое на месте: " + stored(game, 9, 2));
        search(game, "amethyst_shard", "finder-14-quick-leave");
        game.check(game.drawn().stream().noneMatch(t -> Game.isKey(t, "screen.hvoya_finder.nothing")
                || Game.isKey(t, "screen.hvoya_finder.empty")), "и находится поиском");
        game.closeScreen();
    }

    private static void atOnce(Game game) {
        game.leaveWorld();
        game.enterWorldNow();
        game.press("key.hvoya_finder.search");
        game.check(game.client(c -> Scenarios.screenIs(c, "SearchScreen")), "поиск открылся сразу после входа");
        long longest = 0;
        long last = System.nanoTime();
        for (int i = 0; i < 40; i++) {
            game.waitTick();
            long now = System.nanoTime();
            longest = Math.max(longest, now - last);
            last = now;
        }
        game.check(longest < 3_000_000_000L, "игра не замирает: самый долгий тик " + longest / 1_000_000 + " мс");
        var texts = game.drawn();
        game.screenshot("finder-15-at-once");
        game.check(texts.stream().anyMatch(t -> Game.isKey(t, "screen.hvoya_finder.loading")
                || Game.isKey(t, "screen.hvoya_finder.chests") || Game.isKey(t, "screen.hvoya_finder.nearest")
                || t.getString().equals("Аметистовый осколок")),
                "в окне идёт загрузка или уже есть результаты");
        game.closeScreen();
    }

    private static void remember(Game game) {
        chest(game, 0, 3, 0.5, 1.5, net.minecraft.world.item.Items.DIAMOND, 12);
        chest(game, 4, 0, 2.5, 0.5, net.minecraft.world.item.Items.IRON_INGOT, 30);
        String memory = memory(game);
        game.check(memory.contains("minecraft:diamond") && memory.contains("minecraft:iron_ingot"),
                "оба открытых сундука записаны в память: " + memory);
    }

    /** Открывает поиск, печатает запрос, снимает окно. */
    private static void search(Game game, String query, String screenshot) {
        game.press("key.hvoya_finder.search");
        game.waitFor("окно поиска", c -> Scenarios.screenIs(c, "SearchScreen"), 15);
        game.onClient(c -> Game.widgets(c).stream().filter(w -> w instanceof EditBox).map(EditBox.class::cast)
                .findFirst().orElseThrow().insertText(query));
        game.waitTicks(10);
        if (screenshot != null) game.screenshot(screenshot);
    }

    private static boolean shown(Game game, String text) {
        return game.drawn().stream().anyMatch(t -> t.getString().equals(text));
    }

    /** Щелчок по первой строке результатов. */
    private static void pickFirst(Game game) {
        game.click(game.client(c -> c.getWindow().getGuiScaledWidth()) / 2.0, 59);
        game.waitTicks(10);
    }

    static int glowing(Game game) {
        return game.client(c -> {
            int count = 0;
            for (Entity entity : c.level.entitiesForRendering()) {
                if (entity instanceof Display.BlockDisplay && entity.isCurrentlyGlowing()) count++;
            }
            return count;
        });
    }

    private static boolean status(Game game) {
        return game.drawn().stream().anyMatch(t -> Game.isKey(t, "hud.hvoya_finder.status"));
    }

    private static void highlight(Game game) {
        game.command("fill -3 100 1 3 103 1 black_concrete");
        Scenarios.stand(game, 0.5, -4.5, 0.5, 101, 3.5);
        File before = game.screenshot("finder-1-wall");
        search(game, "алмаз", "finder-2-search");
        game.check(shown(game, "Алмаз"), "по русскому названию найден алмаз");
        pickFirst(game);
        game.check(game.client(c -> c.screen == null), "щелчок по результату закрыл окно");
        game.check(glowing(game) == 1, "в мире одна светящаяся метка: " + glowing(game));
        game.check(status(game), "строка состояния на экране");
        File after = game.screenshot("finder-3-highlight");
        int plain = game.countColor(before, GLOW);
        int lit = game.countColor(after, GLOW);
        game.check(lit > plain + 30, "контур виден сквозь стену: точек цвета подсветки было " + plain + ", стало " + lit);
        game.press("key.hvoya_finder.clear");
        game.waitTicks(10);
        game.check(glowing(game) == 0 && !status(game), "End выключает подсветку");

        search(game, "iron_ingot", "finder-4-by-id");
        game.pressCode(257); // Enter
        game.waitTicks(10);
        game.check(glowing(game) == 1 && status(game), "поиск по id и Enter подсветили сундук");
        game.press("key.hvoya_finder.clear");
        game.command("fill -3 100 1 3 103 1 air");
    }

    private static void again(Game game) {
        game.leaveWorld();
        game.enterWorld();
        search(game, "алмаз", "finder-5-after-rejoin");
        game.check(shown(game, "Алмаз"), "после перезахода алмаз по-прежнему находится");
        pickFirst(game);
        game.check(glowing(game) == 1, "и подсвечивается");
        game.press("key.hvoya_finder.clear");
        game.closeScreen();
    }

    private static void broken(Game game) {
        game.command("gamemode creative @a");
        game.command("clear @a");
        Scenarios.stand(game, 2.5, 0.5, 4.5, 100.5, 0.5);
        game.attack();
        game.waitTicks(10);
        game.check(game.server(s -> Game.overworld(s).getBlockState(new BlockPos(4, 100, 0)).isAir()), "сундук сломан");
        // Мод верит пропаже не сразу: ждёт, что блока нет дольше десяти секунд.
        for (int i = 0; i < 600 && memory(game).contains("minecraft:iron_ingot"); i += 10) game.waitTicks(10);
        game.check(!memory(game).contains("minecraft:iron_ingot"), "сломанный сундук убран из памяти");
        search(game, "iron_ingot", "finder-6-broken");
        game.check(game.drawn().stream().anyMatch(t -> Game.isKey(t, "screen.hvoya_finder.nothing")),
                "в поиске его нет");
        game.closeScreen();
    }

    private static void half(Game game) {
        game.command("gamemode survival @a");
        game.command("clear @a");
        game.command("setblock -5 100 0 chest[facing=north,type=left]");
        game.command("setblock -4 100 0 chest[facing=north,type=right]");
        game.waitTicks(3);
        Items.put(game, new BlockPos(-5, 100, 0), 1, net.minecraft.world.item.Items.GOLD_INGOT, 5);
        Items.put(game, new BlockPos(-4, 100, 0), 1, net.minecraft.world.item.Items.EMERALD, 6);
        Scenarios.stand(game, -3.5, -1.5, -3.5, 100.5, 0.5);
        game.use();
        game.waitContainer();
        game.closeScreen();
        game.waitTicks(10);
        game.check(memory(game).contains("\"x2\""), "двойной сундук записан одной записью из двух половин");
        game.command("gamemode creative @a");
        game.command("clear @a");
        game.waitTicks(5);
        Scenarios.stand(game, -4.5, -1.5, -4.5, 100.5, 0.5);
        game.attack();
        game.waitTicks(10);
        game.check(game.server(s -> Game.overworld(s).getBlockState(new BlockPos(-5, 100, 0)).isAir()), "половина сломана");
        for (int i = 0; i < 600 && memory(game).contains("\"x2\""); i += 10) game.waitTicks(10);
        String memory = memory(game);
        game.check(!memory.contains("\"x2\"") && memory.contains("\"x\":-4,\"y\":100,\"z\":0"),
                "запись стала одиночным сундуком на уцелевшей половине: " + memory);
        game.command("kill @e[type=item]");
    }

    private static void command(Game game, int x, int z, int slot, String item) {
        game.command("item replace block " + x + " 100 " + z + " container." + slot + " with " + item);
    }

    /** Обведена ли ячейка хранилища цветом подсветки: смотрим на снимке. */
    private static boolean outlined(Game game, File shot, int index) {
        double[] at = game.client(c -> {
            var view = Game.view();
            var slot = ((net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>) c.screen).getMenu()
                    .slots.get(index);
            double scale = (double) c.getWindow().getScreenWidth() / c.getWindow().getGuiScaledWidth();
            return new double[] {(view.left() + slot.x - 1) * scale + 1, (view.top() + slot.y + 8) * scale + 1};
        });
        return game.near(shot, (int) at[0], (int) at[1], GLOW);
    }

    private static void pickAndOpen(Game game, String query, int x, int z, String screenshot, int wanted, int other) {
        search(game, query, screenshot);
        boolean found = game.drawn().stream().anyMatch(t -> t.getString().toLowerCase(java.util.Locale.ROOT)
                .contains(query.toLowerCase(java.util.Locale.ROOT)));
        game.check(found, "«" + query + "» находится по своему названию");
        pickFirst(game);
        game.check(game.client(c -> c.screen == null), "«" + query + "»: щелчок по результату закрыл окно");
        Scenarios.stand(game, x + 0.5, z - 1.5, x + 0.5, 100.5, z + 0.5);
        game.use();
        game.waitContainer();
        File shot = game.screenshot(screenshot + "-slots");
        game.check(outlined(game, shot, wanted) && !outlined(game, shot, other),
                "«" + query + "»: обведена только нужная ячейка " + wanted + ", а не " + other);
        game.closeScreen();
        game.press("key.hvoya_finder.clear");
        game.waitTicks(5);
    }

    private static void variants(Game game) {
        game.command("gamemode survival @a");
        game.command("clear @a");
        game.command("setblock 6 100 6 chest[facing=north]");
        game.waitTicks(3);
        command(game, 6, 6, 0, "diamond_sword");
        command(game, 6, 6, 1, Game.renamed("diamond_sword", "Клинок"));
        command(game, 6, 6, 2, Game.book("sharpness", 5));
        command(game, 6, 6, 3, Game.book("mending", 1));
        command(game, 6, 6, 4, Game.potion("healing"));
        command(game, 6, 6, 5, Game.potion("swiftness"));
        Scenarios.stand(game, 6.5, 4.5, 6.5, 100.5, 6.5);
        game.use();
        game.waitContainer();
        // Как зелье называется по-русски, спрашиваем у игры: перевод от версии к версии меняется.
        String healing = game.client(c -> ((net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>) c.screen)
                .getMenu().slots.get(4).getItem().getHoverName().getString());
        game.closeScreen();
        game.waitTicks(10);
        pickAndOpen(game, "Клинок", 6, 6, "finder-7-renamed", 1, 0);
        pickAndOpen(game, "Острота", 6, 6, "finder-8-book", 2, 3);
        pickAndOpen(game, healing, 6, 6, "finder-9-potion", 4, 5);
    }

    /** Строка состояния подсветки или пустая. */
    private static String line(Game game) {
        return game.drawn().stream().filter(t -> Game.isKey(t, "hud.hvoya_finder.status"))
                .map(net.minecraft.network.chat.Component::getString).findFirst().orElse("");
    }

    private static void away(Game game, int z) {
        game.command("gamemode spectator @a");
        game.command("tp @a 0.5 100 " + z + " 0 0");
        game.waitTicks(220);
    }

    /** Сундук за пределом прорисовки и в выгруженном чанке. */
    private static void far(Game game) {
        game.command("gamemode survival @a");
        Scenarios.stand(game, 0.5, 0.5, 0.5, 101.6, 5);
        chest(game, 0, 8, 0.5, 6.5, net.minecraft.world.item.Items.EMERALD_BLOCK, 3);
        away(game, -400);
        game.check(memory(game).contains("minecraft:emerald_block"), "пока чанк выгружен, сундук в памяти");
        search(game, "emerald_block", "finder-10-far-search");
        pickFirst(game);
        String status = line(game);
        File shot = game.screenshot("finder-11-far");
        int points = game.countColor(shot, GLOW);
        game.note("за 400 блоков: точек контура " + points + ", строка «" + status + "»");
        game.check(status.matches(".*[↑↗→↘↓↙←↖].*[0-9]+ м.*"),
                "за пределом прорисовки строка показывает, куда и сколько идти: «" + status + "»");
        game.press("key.hvoya_finder.clear");
        game.leaveWorld();
        game.enterWorld();
        game.waitTicks(220);
        game.check(memory(game).contains("minecraft:emerald_block"), "перезашли вдали от сундука: он в памяти");
        game.command("tp @a 0.5 100 0.5 0 0");
        game.waitTicks(220);
        game.command("gamemode survival @a");
        search(game, "emerald_block", null);
        game.check(game.drawn().stream().noneMatch(t -> Game.isKey(t, "screen.hvoya_finder.nothing")),
                "вернулись: сундук находится");
        game.closeScreen();
    }

    private static void sealed(Game game) {
        game.command("gamemode survival @a");
        chest(game, -8, -8, -7.5, -9.5, net.minecraft.world.item.Items.LAPIS_BLOCK, 2);
        game.command("fill -9 100 -9 -7 101 -7 stone keep");
        game.leaveWorld();
        game.enterWorld();
        Scenarios.stand(game, 0.5, 0.5, -7.5, 101, -7.5);
        File before = game.screenshot("finder-12-sealed-before");
        search(game, "lapis_block", null);
        pickFirst(game);
        String status = line(game);
        File after = game.screenshot("finder-13-sealed");
        int lit = game.countColor(after, GLOW) - game.countColor(before, GLOW);
        game.note("замурованный сундук: точек контура " + lit + ", строка «" + status + "»");
        game.check(lit > 20 || status.matches(".*[↑↗→↘↓↙←↖].*[0-9]+ м.*"),
                "замурованный сундук: виден контур или строка с направлением");
        game.press("key.hvoya_finder.clear");
    }
}
//? end
