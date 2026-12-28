import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;

/** Предметы с компонентами: 1.21 и новее. */
public class GameTestComponents {
    /** Метод называется по-разному: createLookup, а с 26.4 — createWorldLookup. */
    static HolderLookup.Provider registries() {
        for (String name : new String[] {"createLookup", "createWorldLookup"}) {
            try {
                return (HolderLookup.Provider) VanillaRegistries.class.getMethod(name).invoke(null);
            } catch (NoSuchMethodException ignored) {
                // другая версия
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        }
        throw new AssertionError("нет реестров");
    }

    /** С 26.1 компоненты предметов привязываются вместе с данными мира; без мира делаем это сами. */
    static void bindComponents() throws Exception {
        Object initializers;
        try {
            initializers = BuiltInRegistries.class.getField("DATA_COMPONENT_INITIALIZERS").get(null);
        } catch (NoSuchFieldException e) {
            return;
        }
        var build = initializers.getClass().getMethod("build", HolderLookup.Provider.class);
        var apply = Class.forName("net.minecraft.core.component.DataComponentInitializers$PendingComponents")
                .getMethod("apply");
        for (Object pending : (java.util.List<?>) build.invoke(initializers, registries())) apply.invoke(pending);
    }

    static ItemStack book(ResourceKey<Enchantment> enchant, int level) {
        var holder = registries().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(enchant);
        ItemEnchantments.Mutable stored = new ItemEnchantments.Mutable(ItemEnchantments.EMPTY);
        stored.set(holder, level);
        ItemStack stack = new ItemStack(Items.ENCHANTED_BOOK);
        stack.set(DataComponents.STORED_ENCHANTMENTS, stored.toImmutable());
        return stack;
    }

    static ItemStack potion(ItemStack stack, PotionContents contents) {
        stack.set(DataComponents.POTION_CONTENTS, contents);
        return stack;
    }

    static ItemStack named(ItemStack stack, String name) {
        stack.set(DataComponents.CUSTOM_NAME, GameCheck.text(name));
        return stack;
    }

    public static void main(String[] args) throws Exception {
        net.minecraft.SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        bindComponents();
        GameCheck.all(new ItemStack(Items.DIAMOND), named(new ItemStack(Items.DIAMOND), "Алмаз"),
                potion(new ItemStack(Items.POTION), new PotionContents(Potions.HEALING)),
                potion(new ItemStack(Items.POTION), new PotionContents(Potions.STRONG_HEALING)),
                potion(new ItemStack(Items.TIPPED_ARROW), new PotionContents(Potions.HEALING)),
                book(Enchantments.SHARPNESS, 5), book(Enchantments.MENDING, 1),
                named(book(Enchantments.SHARPNESS, 5), "Моя книга"));
    }
}
