package studio.hvoya.farmer;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** Что может стоять в клетке схемы. Буква code — то, как клетка записана в настройках. */
public enum Plant {
    EMPTY('.', Items.WATER_BUCKET, null),
    WHEAT('w', Items.WHEAT_SEEDS, Blocks.WHEAT),
    CARROT('c', Items.CARROT, Blocks.CARROTS),
    POTATO('p', Items.POTATO, Blocks.POTATOES),
    BEETROOT('b', Items.BEETROOT_SEEDS, Blocks.BEETROOTS),
    PUMPKIN('u', Compat.PUMPKIN_SEEDS, Compat.PUMPKIN_STEM),
    MELON('m', Compat.MELON_SEEDS, Compat.MELON_STEM),
    CANE('s', Items.SUGAR_CANE, Blocks.SUGAR_CANE),
    WART('n', Items.NETHER_WART, Blocks.NETHER_WART);

    public final char code;
    public final Item item;
    public final Block block;

    Plant(char code, Item item, Block block) {
        this.code = code;
        this.item = item;
        this.block = block;
    }

    public Component title() {
        return Component.translatable("plant.hvoya_farmer." + name().toLowerCase(java.util.Locale.ROOT));
    }

    public static Plant of(char code) {
        for (Plant plant : values()) {
            if (plant.code == code) return plant;
        }
        return EMPTY;
    }
}
