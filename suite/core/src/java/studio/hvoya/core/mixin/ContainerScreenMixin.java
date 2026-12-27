package studio.hvoya.core.mixin;

import net.minecraft.client.gui.__GRAPHICS__;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import studio.hvoya.core.Containers;
//? if >=1.21.9
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
//? end

@Mixin(AbstractContainerScreen.class)
public abstract class ContainerScreenMixin extends Screen {
    @Unique
    private Containers.View __MOD_ID__$view;

    private ContainerScreenMixin(Component title) {
        super(title);
    }

    // Вызов из наследника Screen, а не @Invoker: его имя переводится вместе с остальным кодом.
    @Unique
    private void __MOD_ID__$add(AbstractWidget widget) {
        addRenderableWidget(widget);
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void __MOD_ID__$opened(CallbackInfo ci) {
        __MOD_ID__$view = Containers.opened((AbstractContainerScreen<?>) (Object) this, __MOD_ID__$view,
                this::__MOD_ID__$add);
    }

    @Inject(method = "removed", at = @At("HEAD"))
    private void __MOD_ID__$closed(CallbackInfo ci) {
        Containers.closed(__MOD_ID__$view);
        __MOD_ID__$view = null;
    }

    //? if >=1.21.9
    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void __MOD_ID__$key(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
        if (Containers.pressed(__MOD_ID__$view, mapping -> mapping.matches(event))) cir.setReturnValue(true);
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void __MOD_ID__$click(MouseButtonEvent event, boolean doubled, CallbackInfoReturnable<Boolean> cir) {
        if (Containers.pressed(__MOD_ID__$view, mapping -> mapping.matchesMouse(event))) cir.setReturnValue(true);
    }
    //? else
    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void __MOD_ID__$key(int key, int scancode, int modifiers, CallbackInfoReturnable<Boolean> cir) {
        if (Containers.pressed(__MOD_ID__$view, mapping -> mapping.matches(key, scancode))) cir.setReturnValue(true);
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void __MOD_ID__$click(double x, double y, int button, CallbackInfoReturnable<Boolean> cir) {
        if (Containers.pressed(__MOD_ID__$view, mapping -> mapping.matchesMouse(button))) cir.setReturnValue(true);
    }
    //? end

    //? if >=26.4
    @Inject(method = "extractContents", at = @At("TAIL"))
    private void __MOD_ID__$drawn(__GRAPHICS__ graphics, CallbackInfo ci) {
        Containers.drawn(__MOD_ID__$view, graphics, graphics.mouseX(), graphics.mouseY());
    }
    //? else
    // С 1.21.6 окна с книгой рецептов рисуют содержимое в обход render.
    //? if >=26.1
    @Inject(method = "extractContents", at = @At("TAIL"))
    //? elif >=1.21.6
    @Inject(method = "renderContents", at = @At("TAIL"))
    //? else
    @Inject(method = "render", at = @At("TAIL"))
    //? end
    private void __MOD_ID__$drawn(__GRAPHICS__ graphics, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        Containers.drawn(__MOD_ID__$view, graphics, mouseX, mouseY);
    }
    //? end
}
