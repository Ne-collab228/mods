package studio.hvoya.selftest.mixin;

import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Мышь: положение курсора и нажатие кнопки, как от окна игры. */
@Mixin(MouseHandler.class)
public interface MouseInvoker {
    @Accessor("xpos")
    void hvoyaSelftest$x(double x);

    @Accessor("ypos")
    void hvoyaSelftest$y(double y);

    //? if >=1.21.9
    @Invoker("onButton")
    void hvoyaSelftest$button(long window, net.minecraft.client.input.MouseButtonInfo button, int action);
    //? else
    @Invoker("onPress")
    void hvoyaSelftest$button(long window, int button, int action, int modifiers);
    //? end
}
