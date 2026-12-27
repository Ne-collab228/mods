package studio.hvoya.hud;

import java.util.Locale;
import net.minecraft.network.chat.Component;

/** Блоки HUD. Порядок — это порядок в стопке одного угла. */
public enum Widget {
    COORDS, DAWN, HARVEST, DURABILITY;

    public Component title() {
        return Component.translatable("widget.hvoya_hud." + name().toLowerCase(Locale.ROOT));
    }
}
