import studio.hvoya.sorter.plan.OriginGate;
import studio.hvoya.sorter.plan.OriginGate.Source;

public class GateTest {
    static int n;
    static void check(boolean got, boolean want) { n++; if (got != want) throw new AssertionError("case " + n); }
    static boolean open(OriginGate g, boolean shulker, int size, String title, long now) {
        Object m = new Object(); g.open(m, shulker, size, title, false, false, now); return g.trusts(m);
    }
    public static void main(String[] a) {
        OriginGate g = new OriginGate();
        check(open(g, false, 27, "container.chest", 0), false);                 // ничего не щёлкали
        g.storage(Source.CHEST, 27, 1000);
        check(open(g, false, 27, "container.chest", 1100), true);
        check(open(g, false, 27, "container.chest", 1200), false);              // сразу после закрытого сундука
        g.storage(Source.CHEST, 54, 0);
        check(open(g, false, 54, "container.chestDouble", OriginGate.WINDOW), true);
        g.storage(Source.CHEST, 27, 0);
        check(open(g, false, 27, "container.chest", OriginGate.WINDOW + 1), false); // устаревший щелчок
        g.storage(Source.CHEST, 27, 0); g.other();
        check(open(g, false, 27, "container.chest", 1), false);                 // потом команда или предмет
        g.storage(Source.CHEST, 27, 0);
        check(open(g, false, 54, "container.chest", 1), false);                 // не тот размер
        g.storage(Source.CHEST, 27, 0);
        check(open(g, false, 27, null, 1), false);                              // меню с текстовым заголовком
        g.storage(Source.CHEST, 27, 0);
        check(open(g, false, 27, "menu.shop", 1), false);
        g.storage(Source.CHEST, 27, 0);
        check(open(g, true, 27, "container.chest", 1), false);
        g.storage(Source.SHULKER_BOX, 27, 0);
        check(open(g, true, 27, "container.shulkerBox", 1), true);
        g.storage(Source.BARREL, 27, 0);
        check(open(g, false, 27, "container.barrel", 1), true);
        g.storage(Source.ENDER_CHEST, 27, 0);
        check(open(g, false, 27, "container.enderchest", 1), true);
        g.storage(Source.CHEST, 27, 0);
        check(open(g, false, 27, "block.minecraft.waxed_copper_chest", 1), true);
        g.storage(Source.ENTITY, 27, "item.minecraft.oak_chest_boat", 0);
        check(open(g, false, 27, "item.minecraft.oak_chest_boat", 1), true);
        g.storage(Source.ENTITY, 27, "entity.minecraft.chest_minecart", 0);
        Object m = new Object();
        g.open(m, false, 27, "entity.minecraft.chest_minecart", true, false, 1);
        check(g.trusts(m), false);                                              // сел в лодку
        g.storage(Source.CHEST, 27, 0);
        g.open(m = new Object(), false, 27, null, false, true, 1);
        check(g.trusts(m), true);                                               // разрешены свои названия
        g.open(m, false, 27, null, false, false, 99999);
        check(g.trusts(m), true);                                               // то же окно: изменение размера
        g.clear();
        g.storage(Source.CHEST, 27, 0); g.storage(Source.CHEST, 27, 200);       // двойной щелчок при задержке
        check(open(g, false, 27, "container.chest", 300), true);
        check(open(g, false, 27, "container.chest", 500), true);
        check(open(g, false, 27, "container.chest", 600), false);
        int main = OriginGate.step(false, false), off = OriginGate.step(true, false);
        g.storage(Source.CHEST, 27, main, 0); g.storage(Source.CHEST, 27, off, 1); // две руки, один щелчок
        check(open(g, false, 27, "container.chest", 100), true);
        check(open(g, false, 27, "container.chest", 200), false);
        for (long gap : new long[] {0, 1, 9}) {                                  // два щелчка после заминки
            g.clear();
            g.storage(Source.CHEST, 27, main, 1000); g.storage(Source.CHEST, 27, main, 1000 + gap);
            check(open(g, false, 27, "container.chest", 1100), true);
            check(open(g, false, 27, "container.chest", 1100), true);            // то окно, что видит игрок
            check(open(g, false, 27, "container.chest", 1100), false);
        }
        g.clear();                                                               // обе руки дважды, в один тик
        g.storage(Source.CHEST, 27, main, 0); g.storage(Source.CHEST, 27, off, 0);
        g.storage(Source.CHEST, 27, main, 0); g.storage(Source.CHEST, 27, off, 0);
        check(open(g, false, 27, "container.chest", 100), true);
        check(open(g, false, 27, "container.chest", 100), true);
        check(open(g, false, 27, "container.chest", 100), false);
        g.clear();                                                               // не больше трёх окон
        for (int i = 0; i < 6; i++) g.storage(Source.CHEST, 27, main, 0);
        for (int i = 0; i < 3; i++) check(open(g, false, 27, "container.chest", 100), true);
        check(open(g, false, 27, "container.chest", 100), false);
        for (String plugin : new String[] {null, "menu.shop"}) {                 // меню сразу после двойного щелчка
            g.storage(Source.CHEST, 27, main, 0); g.storage(Source.CHEST, 27, main, 0);
            check(open(g, false, 27, plugin, 100), false);
            check(open(g, false, 27, "container.chest", 100), false);
        }
        g.storage(Source.CHEST, 27, main, 0); g.storage(Source.CHEST, 27, main, 0); g.other(); // команда
        g.storage(Source.CHEST, 27, off, 0);                                     // вторая рука после другого действия
        check(open(g, false, 27, "container.chest", 100), true);
        check(open(g, false, 27, "container.chest", 100), false);
        // вагонетка: interactAt и interact обеими руками — один щелчок, следующий interactAt — уже второй
        for (int click = 0; click < 2; click++) {
            for (boolean offhand : new boolean[] {false, true}) {
                for (boolean at : new boolean[] {true, false}) {
                    g.storage(Source.ENTITY, 27, "entity.minecraft.chest_minecart", OriginGate.step(offhand, at), 0);
                }
            }
        }
        check(open(g, false, 27, "entity.minecraft.chest_minecart", 1), true);
        check(open(g, false, 27, "entity.minecraft.chest_minecart", 1), true);
        check(open(g, false, 27, "entity.minecraft.chest_minecart", 1), false);
        g.clear();
        g.storage(Source.CHEST, 27, 0); g.storage(Source.CHEST, 27, 200);
        check(open(g, false, 27, "container.chest", 300), true); g.other();     // игрок закрыл сундук
        check(open(g, false, 27, "container.chest", 500), false);
        g.storage(Source.CHEST, 27, 0); g.storage(Source.CHEST, 27, 200);
        check(open(g, false, 27, null, 300), false);                            // меню плагина гасит всё
        check(open(g, false, 27, "container.chest", 500), false);
        g.storage(Source.VEHICLE, 27, "entity.minecraft.oak_chest_boat", 0);
        g.open(m = new Object(), false, 27, "entity.minecraft.oak_chest_boat", true, false, 1);
        check(g.trusts(m), true);                                               // сидит в лодке, нажал E
        g.storage(Source.VEHICLE, 27, "entity.minecraft.oak_chest_boat", 0);
        check(open(g, false, 27, "entity.minecraft.oak_chest_boat", 1), false);
        check(g.trusts(m), false);
        // ключи названий из файлов игры: лодка открывает только окно со своим ключом
        java.util.List<String> lines;
        try { lines = java.nio.file.Files.readAllLines(java.nio.file.Path.of(a.length > 0 ? a[0] : "keys.txt")); }
        catch (java.io.IOException e) { throw new AssertionError(e); }
        for (String line : lines) {
            String[] parts = line.split(" ");
            for (Source source : new Source[] {Source.ENTITY, Source.VEHICLE}) {
                for (int own = 1; own < parts.length; own++) {
                    for (int title = 1; title < parts.length; title++) {
                        g.storage(source, 27, parts[own], 0);
                        Object o = new Object();
                        g.open(o, false, 27, parts[title], source == Source.VEHICLE, false, 1);
                        check(g.trusts(o), own == title);
                    }
                    g.storage(source, 27, parts[own], 0);
                    Object o = new Object();
                    g.open(o, false, 27, "item.minecraft.compass", source == Source.VEHICLE, true, 1);
                    check(g.trusts(o), false);
                }
                g.storage(source, 27, null, 0);          // сущности дали своё имя
                Object o = new Object();
                g.open(o, false, 27, "item.minecraft.oak_chest_boat", source == Source.VEHICLE, true, 1);
                check(g.trusts(o), false);
                g.storage(source, 27, null, 0);
                g.open(o = new Object(), false, 27, null, source == Source.VEHICLE, true, 1);
                check(g.trusts(o), true);
            }
        }
        System.out.println("GateTest OK, " + n);
    }
}
