import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import studio.hvoya.finder.logic.Names;
import studio.hvoya.finder.logic.Stored;

/** Общая часть проверок на классах игры; язык здесь английский, другой язык проверяет LogicTest. */
class GameCheck {
    static int n;

    static void check(boolean ok, String what) {
        n++;
        if (!ok) throw new AssertionError(what);
    }

    static Stored stored(ItemStack stack) {
        return studio.hvoya.finder.Items.stored(stack);
    }

    static String shown(Stored item) {
        return Names.shown(item, studio.hvoya.finder.Items.name(item.id), studio.hvoya.finder.Items::translate);
    }

    /** Стопки собраны по-своему для каждого вида версий, а ждём от них одного и того же. */
    static void all(ItemStack diamond, ItemStack renamed, ItemStack healing, ItemStack strong, ItemStack arrow,
                    ItemStack sharp, ItemStack mending, ItemStack renamedBook) {
        Stored plain = stored(diamond), named = stored(renamed);
        check(plain.plain() && plain.name == null && plain.id.equals("minecraft:diamond"), "plain");
        check("Алмаз".equals(named.name), "renamed keeps its name");
        check(!plain.identity().equals(named.identity()) && !plain.matches(named, "Алмаз") && !named.matches(plain, "Diamond"),
                "renamed and plain are different kinds");

        Stored potion = stored(healing), better = stored(strong), tipped = stored(arrow);
        check(potion.name == null && "item.minecraft.potion.effect.healing".equals(potion.key), "potion key " + potion.key);
        check("minecraft:healing".equals(potion.potion) && "minecraft:strong_healing".equals(better.potion), "potion id");
        check(shown(potion).equals("Potion of Healing"), shown(potion));
        check(shown(better).startsWith("Potion of Healing (") && !potion.identity().equals(better.identity()), shown(better));
        check(tipped.name == null && tipped.key != null && shown(tipped).contains("Arrow of Healing"), "tipped arrow " + shown(tipped));

        Stored first = stored(sharp), second = stored(mending);
        check(first.enchants != null && first.enchants.equals(java.util.List.of("minecraft:sharpness=5")), "book " + first.enchants);
        check(shown(first).equals("Enchanted Book (Sharpness V)"), shown(first));
        check(shown(second).equals("Enchanted Book (Mending)"), shown(second));
        check(!first.identity().equals(second.identity()), "different books");

        Stored custom = stored(renamedBook);
        check("Моя книга".equals(custom.name) && custom.enchants != null, "renamed book");
        check(!custom.identity().equals(first.identity()) && !first.matches(custom, "Моя книга"), "renamed book is separate");

        check(studio.hvoya.finder.Items.icon("minecraft:diamond").getItem() == Items.DIAMOND, "icon");
        check(studio.hvoya.finder.Items.icon("gone:thing").isEmpty() && studio.hvoya.finder.Items.name("gone:thing") == null,
                "missing mod item");
        System.out.println("OK, checks: " + n);
    }

    static Component text(String text) {
        return Component.literal(text);
    }
}
