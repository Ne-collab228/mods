package studio.hvoya.finder;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import studio.hvoya.core.ItemHelper;
import studio.hvoya.finder.logic.Stored;
//? if >=1.20.5
import net.minecraft.core.component.DataComponents;
//? end

/** Переход от стопок игры к записям памяти и обратно. */
public final class Items {
    private static Map<String, Item> byId;

    private Items() {
    }

    /** Запись без языка: названия, которые можно перевести заново, заменяются ключами. */
    public static Stored stored(ItemStack stack) {
        Component hover = stack.getHoverName();
        String name = null;
        String key = null;
        //? if >=1.20.5
        boolean renamed = stack.has(DataComponents.CUSTOM_NAME);
        //? else
        boolean renamed = stack.hasCustomHoverName();
        //? end
        if (!renamed && hover.getContents() instanceof TranslatableContents text && text.getArgs().length == 0) {
            Component usual = new ItemStack(stack.getItem()).getHoverName();
            if (!hover.getString().equals(usual.getString())) key = text.getKey();
        } else {
            name = hover.getString();
        }
        return new Stored(ItemHelper.id(stack), name, key, potion(stack), enchants(stack), stack.getCount());
    }

    /** Id зелья у зелий и стрел. */
    private static String potion(ItemStack stack) {
        //? if >=1.20.5
        var contents = stack.get(DataComponents.POTION_CONTENTS);
        return contents == null ? null : contents.potion().map(holder -> holder.getRegisteredName()).orElse(null);
        //? else
        var tag = stack.getTag();
        return tag == null || !tag.contains("Potion") ? null : full(tag.getString("Potion"));
        //? end
    }

    //? if <1.20.5
    /** В NBT, заданном командой, id бывает без пространства имён. */
    private static String full(String id) {
        return id.indexOf(':') < 0 ? "minecraft:" + id : id;
    }
    //? end

    /** Зачарования, лежащие в книге. */
    private static List<String> enchants(ItemStack stack) {
        List<String> list = new ArrayList<>();
        //? if >=1.20.5
        var stored = stack.get(DataComponents.STORED_ENCHANTMENTS);
        if (stored != null) {
            for (var entry : stored.entrySet()) list.add(entry.getKey().getRegisteredName() + "=" + entry.getIntValue());
        }
        //? else
        var tag = stack.getTag();
        if (tag != null) {
            var stored = tag.getList("StoredEnchantments", 10);
            for (int i = 0; i < stored.size(); i++) {
                var one = stored.getCompound(i);
                list.add(full(one.getString("id")) + "=" + one.getInt("lvl"));
            }
        }
        //? end
        return list;
    }

    /** Перевод по ключу или null. */
    public static String translate(String key) {
        Language language = Language.getInstance();
        return language.has(key) ? language.getOrDefault(key) : null;
    }

    /** Пустая стопка, если такого предмета в игре больше нет. */
    public static ItemStack icon(String id) {
        if (byId == null) {
            byId = new HashMap<>();
            for (Item item : BuiltInRegistries.ITEM) byId.put(BuiltInRegistries.ITEM.getKey(item).toString(), item);
        }
        Item item = byId.get(id);
        return item == null ? ItemStack.EMPTY : new ItemStack(item);
    }

    public static String name(String id) {
        ItemStack stack = icon(id);
        return stack.isEmpty() ? null : stack.getHoverName().getString();
    }
}
