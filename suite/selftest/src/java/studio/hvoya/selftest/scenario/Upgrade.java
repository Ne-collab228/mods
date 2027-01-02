//? if <26.1
package studio.hvoya.selftest.scenario;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import studio.hvoya.selftest.Game;

/**
 * Переход с выпущенного Farmer 1.1.1-beta (NeoForge 1.21.1) на новый. Два запуска в одной папке, их ведёт
 * upgrade.py: в первом стоит выпущенный jar — он сам пишет настройки и options.txt, во втором — новый.
 */
final class Upgrade {
    private Upgrade() {
    }

    private static String read(Game game, String file) {
        return game.client(c -> {
            try {
                return Files.readString(c.gameDirectory.toPath().resolve(file), StandardCharsets.UTF_8);
            } catch (IOException e) {
                return "нет файла " + file;
            }
        });
    }

    private static String bound(Game game, String name) {
        return game.client(c -> {
            for (var key : c.options.keyMappings) {
                if (key.getName().equals("key.hvoya_farmer." + name)) return key.saveString();
            }
            return "нет";
        });
    }

    private static void bind(Game game, String name, String key) {
        game.onClient(c -> {
            for (var mapping : c.options.keyMappings) {
                if (mapping.getName().equals("key.hvoya_farmer." + name)) {
                    mapping.setKey(com.mojang.blaze3d.platform.InputConstants.getKey("key.keyboard." + key));
                }
            }
            net.minecraft.client.KeyMapping.resetMapping();
            c.options.save();
        });
    }

    private static void zone(Game game, int x1, int z1, int x2, int z2) {
        game.command("fill " + x1 + " 99 " + z1 + " " + x2 + " 99 " + z2 + " farmland[moisture=7]");
        Farmer.corner(game, x1, z1);
        game.waitTicks(10);
        Farmer.corner(game, x2, z2);
        game.waitFor("выбор схемы", c -> Scenarios.screenIs(c, "SchemeListScreen"), 15);
        game.clickButton("screen.hvoya_farmer.pick");
        game.waitNoScreen();
    }

    static void old(Game game) {
        if (!Scenarios.loaded(game, "key.hvoya_farmer.corner")) return;
        game.check(!game.hasKey("key.hvoya_farmer.mark_point"), "стоит выпущенная 1.1.1-beta: клавиши точки ещё нет");
        game.createWorld();
        Scenarios.stage(game);
        game.part("зоны", () -> {
            zone(game, -2, 2, 1, 3);
            zone(game, 4, 2, 6, 3);
        });
        game.part("своя схема", () -> game.onClient(c -> {
            try {
                Object farmer = Class.forName("studio.hvoya.farmer.FarmerClient").getField("FARMER").get(null);
                Object config = farmer.getClass().getMethod("config").invoke(farmer);
                Class<?> scheme = Class.forName("studio.hvoya.farmer.Scheme");
                Object mine = scheme.getConstructor(String.class, List.class)
                        .newInstance("Моя грядка", List.of("cp", "pc"));
                config.getClass().getMethod("putScheme", scheme, String.class).invoke(config, mine, null);
                @SuppressWarnings("unchecked")
                List<Object> zones = (List<Object>) config.getClass().getField("zones").get(config);
                Object second = zones.get(1);
                zones.set(1, second.getClass().getMethod("withScheme", String.class).invoke(second, "Моя грядка"));
                config.getClass().getMethod("save").invoke(config);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        }));
        game.part("переназначенные клавиши", () -> {
            bind(game, "corner", "j");
            bind(game, "settings", "u");
            game.check(read(game, "options.txt").contains("key_key.hvoya_farmer.corner:key.keyboard.j"),
                    "клавиша угла записана в options.txt");
        });
        String config = read(game, "config/hvoya_farmer.json");
        game.check(config.contains("Моя грядка") && config.contains("preset:"), "старая версия записала настройки: "
                + config.replaceAll("\\s+", " "));
        game.onClient(c -> {
            try {
                Files.writeString(c.gameDirectory.toPath().resolve("config-before.json"), config);
            } catch (IOException e) {
                throw new AssertionError(e);
            }
        });
    }

    static void fresh(Game game) {
        if (!Scenarios.loaded(game, "key.hvoya_farmer.mark_point")) return;
        String before = read(game, "config-before.json");
        game.check(bound(game, "corner").equals("key.keyboard.j") && bound(game, "settings").equals("key.keyboard.u"),
                "переназначенные клавиши остались: угол " + bound(game, "corner") + ", настройки "
                        + bound(game, "settings"));
        game.check(bound(game, "toggle").equals("key.keyboard.v")
                && bound(game, "toggle_bone_meal").equals("key.keyboard.period"),
                "остальные на местах: " + bound(game, "toggle") + " " + bound(game, "toggle_bone_meal"));
        game.enterWorld();
        game.press("key.hvoya_farmer.settings");
        game.waitFor("настройки", c -> Scenarios.screenIs(c, "SettingsScreen"), 15);
        game.screenshot("upgrade-settings");
        // Любое сохранение переписывает файл новой версией: зоны и схема должны в нём остаться.
        game.set("option.hvoya_farmer.bone_meal", false);
        game.clickButton("gui.done");
        game.waitNoScreen();
        String after = read(game, "config/hvoya_farmer.json");
        var old = com.google.gson.JsonParser.parseString(before).getAsJsonObject();
        var now = com.google.gson.JsonParser.parseString(after).getAsJsonObject();
        game.check(now.get("zones").equals(old.get("zones")) && old.getAsJsonArray("zones").size() == 2,
                "зоны те же: " + now.get("zones"));
        game.check(now.get("schemes").equals(old.get("schemes")) && old.getAsJsonArray("schemes").size() == 1,
                "своя схема та же: " + now.get("schemes"));
        game.check(now.get("returnWhenDone").getAsString().equals("false")
                && now.get("closeDoors").getAsString().equals("true") && now.get("returnAfter").getAsInt() == 8,
                "новые настройки — по умолчанию");
        // Мод и правда работает по старой зоне со своей схемой.
        game.command("gamemode survival @a");
        game.command("fill 4 100 2 6 100 3 air");
        Items.give(game, 0, net.minecraft.world.item.Items.CARROT, 16);
        Items.give(game, 1, net.minecraft.world.item.Items.POTATO, 16);
        Scenarios.stand(game, 5.5, 0.5, 5.5, 100, 2.5);
        game.press("key.hvoya_farmer.toggle");
        game.waitTicks(200);
        game.press("key.hvoya_farmer.toggle");
        String planted = game.server(s -> {
            StringBuilder all = new StringBuilder();
            for (int z = 2; z <= 3; z++) {
                for (int x = 4; x <= 6; x++) {
                    var state = Game.overworld(s).getBlockState(new BlockPos(x, 100, z));
                    all.append(state.is(Blocks.CARROTS) ? 'c' : state.is(Blocks.POTATOES) ? 'p' : '.');
                }
                all.append(' ');
            }
            return all.toString().trim();
        });
        game.check(planted.equals("cpc pcp"), "посажено по своей схеме: " + planted);
        game.screenshot("upgrade-planted");
    }
}
//? end
