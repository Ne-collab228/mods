//? if forge
package studio.hvoya.core;

import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.fml.IExtensionPoint;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.network.NetworkConstants;

/** NeoForge 1.20.1 (он же Forge). */
@Mod("__MOD_ID__")
public class ForgeEntry {
    public ForgeEntry() {
        // Серверу этот мод не нужен.
        ModLoadingContext.get().registerExtensionPoint(IExtensionPoint.DisplayTest.class,
                () -> new IExtensionPoint.DisplayTest(() -> NetworkConstants.IGNORESERVERONLY, (a, b) -> true));
        if (FMLEnvironment.dist != Dist.CLIENT) return;
        HvoyaMod mod = new __MOD_MAIN__();
        // Моды создаются параллельно, а списки клавиш у игры общие: init ждёт этого события.
        FMLJavaModLoadingContext.get().getModEventBus().addListener((RegisterKeyMappingsEvent event) -> {
            mod.init();
            mod.keys().forEach(event::register);
        });
        ModLoadingContext.get().registerExtensionPoint(ConfigScreenHandler.ConfigScreenFactory.class,
                () -> new ConfigScreenHandler.ConfigScreenFactory((client, parent) -> mod.settingsScreen(parent)));
        MinecraftForge.EVENT_BUS.addListener((TickEvent.ClientTickEvent event) -> {
            if (event.phase == TickEvent.Phase.END) mod.runTick(Minecraft.getInstance());
        });
        MinecraftForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> mod.disconnect());
        // Пространство имён к «hud» добавляет Forge: это id мода.
        FMLJavaModLoadingContext.get().getModEventBus()
                .addListener((RegisterGuiOverlaysEvent event) -> event.registerBelow(
                        VanillaGuiOverlay.BOSS_EVENT_PROGRESS.id(), "hud",
                        (gui, graphics, delta, width, height) -> HudHook.draw(graphics)));
    }
}
//? end
