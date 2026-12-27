package studio.hvoya.finder.mixin;

import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** На клиенте свечение — это флаг сущности, а не setGlowingTag. */
@Mixin(Entity.class)
public interface EntityAccessor {
    @Invoker("setSharedFlag")
    void hvoya$setSharedFlag(int flag, boolean value);
}
