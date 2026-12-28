package studio.hvoya.farmer;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;
import studio.hvoya.farmer.screen.SchemeListScreen;
import studio.hvoya.farmer.screen.SettingsScreen;

@Mod(value = "hvoya_farmer", dist = Dist.CLIENT)
public class FarmerClient {
    public static final Farmer FARMER = new Farmer(FarmerConfig.load());

    private static final String CATEGORY = "key.category.hvoya_farmer.main";

    public static final KeyMapping TOGGLE = key("toggle", GLFW.GLFW_KEY_V);
    // До 1.1.1 была на B, как метка в картах Xaero. Новое имя нужно, чтобы игра не подставила сохранённую B.
    public static final KeyMapping BONE_MEAL = key("toggle_bone_meal", GLFW.GLFW_KEY_PERIOD);
    public static final KeyMapping SETTINGS = key("settings", GLFW.GLFW_KEY_H);
    public static final KeyMapping CORNER = key("corner", GLFW.GLFW_KEY_N);

    private BlockPos firstCorner;
    private String firstWorld;
    private long ticks;

    private static KeyMapping key(String name, int code) {
        return new KeyMapping("key.hvoya_farmer." + name, InputConstants.Type.KEYSYM, code, CATEGORY);
    }

    public FarmerClient(IEventBus modBus, ModContainer container) {
        modBus.addListener((RegisterKeyMappingsEvent event) -> {
            for (KeyMapping mapping : new KeyMapping[] {TOGGLE, BONE_MEAL, SETTINGS, CORNER}) event.register(mapping);
        });
        // Кнопка настроек в списке модов.
        container.registerExtensionPoint(IConfigScreenFactory.class,
                (mod, parent) -> new SettingsScreen(FARMER.config(), parent));
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> tick(Minecraft.getInstance()));
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> {
            FARMER.reset();
            firstCorner = null;
        });
    }

    private void tick(Minecraft client) {
        FarmerConfig config = FARMER.config();
        while (TOGGLE.consumeClick()) {
            FARMER.setEnabled(client, !FARMER.isEnabled());
            say(client, FARMER.isEnabled() ? "message.hvoya_farmer.on" : "message.hvoya_farmer.off");
        }
        while (BONE_MEAL.consumeClick()) {
            config.boneMeal = !config.boneMeal;
            config.save();
            say(client, config.boneMeal
                    ? "message.hvoya_farmer.bone_meal_on" : "message.hvoya_farmer.bone_meal_off");
        }
        while (SETTINGS.consumeClick()) {
            client.setScreen(new SettingsScreen(config, null));
        }
        while (CORNER.consumeClick()) {
            markCorner(client, config);
        }
        if (++ticks % 10 == 0 && config.showZones) showBorders(client, config);
        FARMER.tick(client);
    }

    /** Первое нажатие запоминает угол поля, второе — спрашивает схему и создаёт зону. */
    private void markCorner(Minecraft client, FarmerConfig config) {
        if (client.level == null || !(client.hitResult instanceof BlockHitResult hit)
                || hit.getType() != HitResult.Type.BLOCK) {
            say(client, "message.hvoya_farmer.corner_no_block");
            return;
        }
        BlockPos ground = hit.getBlockPos();
        // Навели на растение, а не на землю под ним: берём землю.
        while (isPlant(client.level.getBlockState(ground))) ground = ground.below();

        String world = FarmerConfig.worldId(client);
        if (firstCorner == null || !world.equals(firstWorld)) {
            firstCorner = ground;
            firstWorld = world;
            say(client, "message.hvoya_farmer.corner_first");
            return;
        }
        BlockPos a = firstCorner;
        BlockPos b = ground;
        firstCorner = null;
        client.setScreen(new SchemeListScreen(null, config, scheme -> {
            config.zones.add(Zone.of(world, a, b, scheme.id()));
            config.save();
            say(client, "message.hvoya_farmer.zone_added");
        }));
    }

    private static boolean isPlant(BlockState state) {
        return state.getBlock() instanceof CropBlock || state.getBlock() instanceof StemBlock
                || state.getBlock() instanceof NetherWartBlock || state.is(Blocks.SUGAR_CANE);
    }

    /** Подсвечивает края зон искрами, чтобы было видно, где они. Только рядом с игроком. */
    private void showBorders(Minecraft client, FarmerConfig config) {
        if (client.level == null || client.player == null || client.screen != null) return;
        String world = FarmerConfig.worldId(client);
        for (Zone zone : config.zones) {
            if (!zone.world().equals(world)) continue;
            for (int x = zone.x1(); x <= zone.x2() + 1; x++) {
                spark(client, x, zone.y2() + 1.1, zone.z1());
                spark(client, x, zone.y2() + 1.1, zone.z2() + 1);
            }
            for (int z = zone.z1() + 1; z <= zone.z2(); z++) {
                spark(client, zone.x1(), zone.y2() + 1.1, z);
                spark(client, zone.x2() + 1, zone.y2() + 1.1, z);
            }
        }
    }

    private static void spark(Minecraft client, double x, double y, double z) {
        if (client.player.distanceToSqr(x, y, z) < 24 * 24) {
            client.level.addParticle(ParticleTypes.WAX_ON, x, y, z, 0, 0, 0);
        }
    }

    private static void say(Minecraft client, String key) {
        if (client.player != null) client.player.displayClientMessage(Component.translatable(key), true);
    }
}
