package studio.hvoya.core;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;

/** Мелочи про предметы, которые в разных версиях пишутся по-разному. */
public final class ItemHelper {
    private ItemHelper() {
    }

    /** Тот же предмет с теми же компонентами (до 1.20.5 — с тем же NBT). */
    public static boolean same(ItemStack a, ItemStack b) {
        //? if >=1.20.5
        return ItemStack.isSameItemSameComponents(a, b);
        //? else
        return ItemStack.isSameItemSameTags(a, b);
        //? end
    }

    /** «minecraft:wheat». */
    public static String id(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
    }

    /** 0 — вещь не изнашивается. */
    public static int maxDurability(ItemStack stack) {
        return stack.isDamageableItem() ? stack.getMaxDamage() : 0;
    }

    /** Сколько прочности осталось; 0 у вещей, которые не изнашиваются. */
    public static int durability(ItemStack stack) {
        return stack.isDamageableItem() ? stack.getMaxDamage() - stack.getDamageValue() : 0;
    }
}
