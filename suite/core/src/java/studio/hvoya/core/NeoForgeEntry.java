//? if neoforge
package studio.hvoya.core;

import net.minecraft.client.Minecraft;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
//? if >=26.4
import net.neoforged.neoforge.client.event.RenderHudEvent;
//? else
import net.neoforged.neoforge.client.event.RenderGuiEvent;
//? end
import net.neoforged.neoforge.common.NeoForge;
//? if >=1.20.5
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
//? else
import net.neoforged.fml.ModLoadingContext;
import net.neoforged.neoforge.client.ConfigScreenHandler;
import net.neoforged.neoforge.event.TickEvent;
//? end

//? if >=1.21
@Mod(value = "__MOD_ID__", dist = net.neoforged.api.distmarker.Dist.CLIENT)
//? else
@Mod("__MOD_ID__")
//? end
public class NeoForgeEntry {
    public NeoForgeEntry(IEventBus modBus, ModContainer container) {
        //? if <1.21
        if (!net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) return;
        //? end
        HvoyaMod mod = new __MOD_MAIN__();
        mod.init();
        modBus.addListener((RegisterKeyMappingsEvent event) -> {
            //? if >=1.21.9
            event.registerCategory(HvoyaMod.CATEGORY);
            //? end
            mod.keys().forEach(event::register);
        });
        //? if >=1.20.5
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> mod.runTick(Minecraft.getInstance()));
        container.registerExtensionPoint(IConfigScreenFactory.class, (a, parent) -> mod.settingsScreen(parent));
        //? else
        NeoForge.EVENT_BUS.addListener((TickEvent.ClientTickEvent event) -> {
            if (event.phase == TickEvent.Phase.END) mod.runTick(Minecraft.getInstance());
        });
        ModLoadingContext.get().registerExtensionPoint(ConfigScreenHandler.ConfigScreenFactory.class,
                () -> new ConfigScreenHandler.ConfigScreenFactory((client, parent) -> mod.settingsScreen(parent)));
        //? end
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> mod.disconnect());
        //? if >=26.4
        NeoForge.EVENT_BUS.addListener((RenderHudEvent.Post event) -> {
        //? else
        NeoForge.EVENT_BUS.addListener((RenderGuiEvent.Post event) -> {
        //? end
            if (!HvoyaMod.hudHidden()) mod.hud(new Draw(event.getGuiGraphics()));
        });
    }
}
//? end
