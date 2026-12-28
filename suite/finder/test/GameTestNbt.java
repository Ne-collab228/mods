import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Предметы с NBT: до 1.20.4 включительно. */
public class GameTestNbt {
    static ItemStack potion(ItemStack stack, String id) {
        stack.getOrCreateTag().putString("Potion", id);
        return stack;
    }

    static ItemStack book(String id, int level) {
        ItemStack stack = new ItemStack(Items.ENCHANTED_BOOK);
        CompoundTag enchant = new CompoundTag();
        enchant.putString("id", id);
        enchant.putShort("lvl", (short) level);
        ListTag list = new ListTag();
        list.add(enchant);
        stack.getOrCreateTag().put("StoredEnchantments", list);
        return stack;
    }

    public static void main(String[] args) {
        net.minecraft.SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        ItemStack renamed = new ItemStack(Items.DIAMOND).setHoverName(GameCheck.text("Алмаз"));
        // Без «minecraft:» — так пишет команда /give.
        GameCheck.all(new ItemStack(Items.DIAMOND), renamed,
                potion(new ItemStack(Items.POTION), "minecraft:healing"),
                potion(new ItemStack(Items.POTION), "strong_healing"),
                potion(new ItemStack(Items.TIPPED_ARROW), "minecraft:healing"),
                book("sharpness", 5), book("minecraft:mending", 1),
                book("minecraft:sharpness", 5).setHoverName(GameCheck.text("Моя книга")));
    }
}
