package studio.hvoya.core.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
//? if >=26.4
import net.minecraft.client.gui.components.inventory.SlotWidget;
import org.spongepowered.asm.mixin.gen.Invoker;
//? else
import net.minecraft.world.inventory.Slot;
//? end
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

// Имена с id мода: такие же интерфейсы есть в каждом нашем моде.
@Mixin(AbstractContainerScreen.class)
public interface ContainerScreenAccessor {
    @Accessor("leftPos")
    int __MOD_ID__$left();

    @Accessor("topPos")
    int __MOD_ID__$top();

    @Accessor("imageWidth")
    int __MOD_ID__$width();

    //? if >=26.4
    @Invoker("getHoveredSlot")
    SlotWidget __MOD_ID__$hovered();
    //? else
    @Accessor("hoveredSlot")
    Slot __MOD_ID__$hovered();
    //? end
}
