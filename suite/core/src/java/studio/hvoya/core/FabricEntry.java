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
//? else
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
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
        //? if >=1.21.11
        HudElementRegistry.addLast(net.minecraft.resources.Identifier.fromNamespaceAndPath("__MOD_ID__", "hud"),
        //? elif >=1.21.6
        HudElementRegistry.addLast(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("__MOD_ID__", "hud"),
        //? else
        HudRenderCallback.EVENT.register(
        //? end
                //? if >=26.4
                graphics -> {
                //? else
                (graphics, delta) -> {
                //? end
                    if (!HvoyaMod.hudHidden()) mod.hud(new Draw(graphics));
                });
    }
}
//? end
