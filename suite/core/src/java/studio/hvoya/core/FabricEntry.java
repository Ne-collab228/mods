//? if fabric
package studio.hvoya.core;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
//? if >=26.1
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
//? else
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
//? end
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
//? if >=1.21.6
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
//? end

public class FabricEntry implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        HvoyaMod mod = new __MOD_MAIN__();
        mod.init();
        //? if >=26.1
        mod.keys().forEach(KeyMappingHelper::registerKeyMapping);
        //? else
        mod.keys().forEach(KeyBindingHelper::registerKeyBinding);
        //? end
        ClientTickEvents.END_CLIENT_TICK.register(mod::runTick);
        // Событие приходит из сетевого потока.
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(mod::disconnect));
        // До 1.21.6 HUD вызывает BossBarMixin.
        //? if >=1.21.6
        HudElementRegistry.attachElementBefore(VanillaHudElements.BOSS_BAR,
                //? if >=1.21.11
                net.minecraft.resources.Identifier.fromNamespaceAndPath("__MOD_ID__", "hud"),
                //? else
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("__MOD_ID__", "hud"),
                //? end
                //? if >=26.4
                graphics -> HudHook.draw(graphics));
                //? else
                (graphics, delta) -> HudHook.draw(graphics));
                //? end
        //? end
    }
}
//? end
