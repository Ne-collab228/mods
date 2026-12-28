//? if neoforge
package studio.hvoya.core;

import net.minecraft.client.Minecraft;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
//? if >=26.4
import net.neoforged.neoforge.client.event.RegisterHudLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaHudLayers;
//? elif >=1.20.5
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
//? else
import net.neoforged.neoforge.client.event.RegisterGuiOverlaysEvent;
import net.neoforged.neoforge.client.gui.overlay.VanillaGuiOverlay;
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
        // Моды создаются параллельно, а списки клавиш у игры общие: init ждёт этого события.
        modBus.addListener((RegisterKeyMappingsEvent event) -> {
            mod.init();
            //? if >=1.21.9
            event.registerCategory(HvoyaMod.category());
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
        modBus.addListener((RegisterHudLayersEvent event) -> event.registerBelow(VanillaHudLayers.BOSS_OVERLAY,
                net.minecraft.resources.Identifier.fromNamespaceAndPath("__MOD_ID__", "hud"),
                graphics -> HudHook.draw(graphics)));
        //? elif >=1.20.5
        modBus.addListener((RegisterGuiLayersEvent event) -> event.registerBelow(VanillaGuiLayers.BOSS_OVERLAY,
                //? if >=1.21.11
                net.minecraft.resources.Identifier.fromNamespaceAndPath("__MOD_ID__", "hud"),
                //? elif >=1.21
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("__MOD_ID__", "hud"),
                //? else
                new net.minecraft.resources.ResourceLocation("__MOD_ID__", "hud"),
                //? end
                (graphics, delta) -> HudHook.draw(graphics)));
        //? else
        modBus.addListener((RegisterGuiOverlaysEvent event) -> event.registerBelow(
                VanillaGuiOverlay.BOSS_EVENT_PROGRESS.id(),
                // Строкой, а не ResourceLocation: второй вариант появился только в середине 20.2.
                // Пространство имён добавляет загрузчик — это id мода.
                "hud",
                (gui, graphics, delta, width, height) -> HudHook.draw(graphics)));
        //? end
    }
}
//? end
