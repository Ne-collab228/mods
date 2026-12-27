package studio.hvoya.selftest.mixin;

import net.minecraft.client.KeyboardHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Нажатие идёт тем же путём, что и с настоящей клавиатуры. */
@Mixin(KeyboardHandler.class)
public interface KeyboardInvoker {
    //? if >=1.21.9
    @Invoker("keyPress")
    void hvoyaSelftest$key(long window, int action, net.minecraft.client.input.KeyEvent event);
    @Invoker("charTyped")
    void hvoyaSelftest$char(long window, net.minecraft.client.input.CharacterEvent event);
    //? else
    @Invoker("charTyped")
    void hvoyaSelftest$char(long window, int codepoint, int modifiers);

    @Invoker("keyPress")
    void hvoyaSelftest$key(long window, int key, int scancode, int action, int modifiers);
    //? end
}
