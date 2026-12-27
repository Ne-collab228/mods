package studio.hvoya.finder.mixin;

import com.mojang.math.Transformation;
import net.minecraft.world.entity.Display;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Display.class)
public interface DisplayAccessor {
    @Invoker("setGlowColorOverride")
    void hvoya$setGlowColor(int color);

    @Invoker("setTransformation")
    void hvoya$setTransformation(Transformation transformation);

    @Invoker("setViewRange")
    void hvoya$setViewRange(float range);

    @Invoker("setBillboardConstraints")
    void hvoya$setBillboard(Display.BillboardConstraints billboard);
}
