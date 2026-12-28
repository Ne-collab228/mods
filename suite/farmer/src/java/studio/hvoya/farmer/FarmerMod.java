package studio.hvoya.farmer;

import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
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
import studio.hvoya.core.HvoyaMod;
import studio.hvoya.farmer.screen.SchemeListScreen;
import studio.hvoya.farmer.screen.SettingsScreen;

/** Hvoya Farmer: клавиши, отметка зон и точки возврата, подсветка границ. */
public class FarmerMod extends HvoyaMod {
    // Клавиши по умолчанию, коды GLFW. Все заданы только здесь.
    private static final int TOGGLE_KEY = 86; // V
    private static final int BONE_MEAL_KEY = 46; // точка (Ю): на B у многих метки карт Xaero
    private static final int SETTINGS_KEY = 72; // H
    private static final int CORNER_KEY = 78; // N
    private static final int POINT_KEY = 268; // Home: M занята картой Xaero, Litematica и голосовым чатом

    private static Farmer farmer;

    private FarmerConfig config;
    private PointCheck pointCheck;
    private ClientLevel pointLevel;
    private BlockPos firstCorner;
    private String firstWorld;
    private long ticks;

    public static Farmer farmer() {
        return farmer;
    }

    @Override
    protected void init() {
        config = FarmerConfig.load();
        farmer = new Farmer(config);
        key("toggle", TOGGLE_KEY, client -> {
            farmer.setEnabled(client, !farmer.isEnabled());
            say(Component.translatable(farmer.isEnabled() ? "message.hvoya_farmer.on" : "message.hvoya_farmer.off"));
        });
        key("toggle_bone_meal", BONE_MEAL_KEY, client -> {
            config.boneMeal = !config.boneMeal;
            config.save();
            say(Component.translatable(config.boneMeal
                    ? "message.hvoya_farmer.bone_meal_on" : "message.hvoya_farmer.bone_meal_off"));
        });
        key("settings", SETTINGS_KEY, client -> open(settingsScreen(null)));
        key("corner", CORNER_KEY, this::markCorner);
        key("mark_point", POINT_KEY, this::markPoint);
    }

    @Override
    protected void tick(Minecraft client) {
        if (++ticks % 10 == 0 && config.showZones) showBorders(client, config);
        farmer.tick(client);
        checkPoint(client);
    }

    private void checkPoint(Minecraft client) {
        if (pointCheck == null) return;
        if (client.level != pointLevel) {
            pointCheck = null;
            return;
        }
        Boolean reachable = pointCheck.step(256);
        if (reachable == null) return;
        pointCheck = null;
        if (!reachable) say(Component.translatable("message.hvoya_farmer.point_unreachable"));
    }

    @Override
    protected void disconnect() {
        farmer.reset();
        firstCorner = null;
        pointCheck = null;
    }

    @Override
    protected Screen settingsScreen(Screen parent) {
        return new SettingsScreen(config, parent);
    }

    /** Запоминает клетку, где стоит игрок: одна точка на мир и измерение. */
    private void markPoint(Minecraft client) {
        if (client.level == null || client.player == null) return;
        Route.Cell feet = Trip.cell(client.player);
        // Точку, где по правилам поиска не встать, до конца не дойти: говорим сразу, прежнюю не трогаем.
        LevelGrid grid = new LevelGrid(client.level, Set.of());
        // На нижней половине ступени целимся в её верх: туда поиск и ведёт.
        Route.Cell above = new Route.Cell(feet.x(), feet.y() + 1, feet.z());
        if (!grid.stand(feet) && grid.height(above) - client.player.getY() <= 0.6) feet = above;
        if (!grid.stand(feet)) {
            say(Component.translatable("message.hvoya_farmer.point_bad"));
            return;
        }
        config.returnPoints.put(worldId(client), new FarmerConfig.Point(feet.x(), feet.y(), feet.z()));
        config.save();
        farmer.pointChanged();
        say(Component.translatable("message.hvoya_farmer.point_set", feet.x(), feet.y(), feet.z()));
        // Точку оставляем в любом случае: дорогу ещё могут достроить.
        String world = worldId(client);
        pointLevel = client.level;
        pointCheck = PointCheck.of(grid, feet,
                config.zones.stream().filter(z -> z.world().equals(world)).map(Walker::rect).toList());
    }

    /** Первое нажатие запоминает угол поля, второе — спрашивает схему и создаёт зону. */
    private void markCorner(Minecraft client) {
        if (client.level == null || !(client.hitResult instanceof BlockHitResult hit)
                || hit.getType() != HitResult.Type.BLOCK) {
            say(Component.translatable("message.hvoya_farmer.corner_no_block"));
            return;
        }
        BlockPos ground = hit.getBlockPos();
        // Навели на растение, а не на землю под ним: берём землю.
        while (isPlant(client.level.getBlockState(ground))) ground = ground.below();

        String world = worldId(client);
        if (firstCorner == null || !world.equals(firstWorld)) {
            firstCorner = ground;
            firstWorld = world;
            say(Component.translatable("message.hvoya_farmer.corner_first"));
            return;
        }
        BlockPos a = firstCorner;
        BlockPos b = ground;
        firstCorner = null;
        open(new SchemeListScreen(null, config, scheme -> {
            config.zones.add(Zone.of(world, a, b, scheme.id()));
            config.save();
            say(Component.translatable("message.hvoya_farmer.zone_added"));
        }));
    }

    private static boolean isPlant(BlockState state) {
        return state.getBlock() instanceof CropBlock || state.getBlock() instanceof StemBlock
                || state.getBlock() instanceof NetherWartBlock || state.is(Blocks.SUGAR_CANE);
    }

    /** Подсвечивает края зон искрами, чтобы было видно, где они. Только рядом с игроком. */
    private void showBorders(Minecraft client, FarmerConfig config) {
        if (client.level == null || client.player == null || client.screen != null) return;
        String world = worldId(client);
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
}
