package studio.hvoya.hud;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import studio.hvoya.hud.logic.HarvestWindow;
import studio.hvoya.hud.logic.PendingBreaks;

/** Счётчик урожая. Миксин сообщает о каждом блоке, который ломает клиент, — руками или модом. */
public final class Harvest {
    public static final HarvestWindow WINDOW = new HarvestWindow();
    /** Поставленное игроком забываем, если блока нет на месте столько миллисекунд. */
    private static final long FORGET_PLACED = 5000;

    private static final PendingBreaks<BlockPos> PENDING = new PendingBreaks<>();
    /** Что за растение было в ждущем месте. */
    private static final Map<BlockPos, Block> BROKEN = new HashMap<>();
    /** Тыквы, арбузы и цветы, поставленные за этот сеанс: место и когда блок пропал (0 — стоит). */
    private static final Map<Placed, Long> PLACED = new HashMap<>();
    /** Что засчитать, если блок действительно сломается. */
    private static List<BlockPos> breaking = List.of();
    private static Block block;
    private static Level level;

    private record Placed(String dimension, BlockPos pos) {
    }

    private Harvest() {
    }

    public static void beforeBreak(BlockPos pos) {
        Minecraft client = Minecraft.getInstance();
        breaking = List.of();
        // В творческом ломают постройки, а не собирают урожай.
        if (client.level == null || client.player == null || client.player.isCreative()
                || PLACED.containsKey(spot(client.level, pos))) {
            return;
        }
        block = client.level.getBlockState(pos).getBlock();
        breaking = Crops.harvested(client.level::getBlockState, pos, client.level.getBlockState(pos));
    }

    public static void afterBreak(boolean broken) {
        Minecraft client = Minecraft.getInstance();
        if (broken && client.level != null) {
            changeLevel(client.level);
            long now = now();
            long delay = PendingBreaks.delay(ping(client));
            for (BlockPos pos : breaking) {
                BROKEN.put(pos, block);
                count(PENDING.broke(pos, now, delay), now);
            }
        }
        breaking = List.of();
    }

    public static void placed(Level world, BlockPos pos) {
        if (Crops.placeable(world.getBlockState(pos))) PLACED.put(spot(world, pos), 0L);
    }

    public static void tick(Minecraft client) {
        if (client.level == null) return;
        changeLevel(client.level);
        long now = now();
        count(PENDING.tick(now, pos -> Crops.look(client.level::getBlockState, pos, BROKEN.get(pos))), now);
        String dimension = dimension(client.level);
        for (Iterator<Map.Entry<Placed, Long>> it = PLACED.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Placed, Long> entry = it.next();
            BlockPos pos = entry.getKey().pos();
            if (!entry.getKey().dimension().equals(dimension)
                    || !client.level.getChunkSource().hasChunk(pos.getX() >> 4, pos.getZ() >> 4)) {
                continue;
            }
            if (Crops.placeable(client.level.getBlockState(pos))) entry.setValue(0L);
            else if (entry.getValue() == 0) entry.setValue(now);
            else if (now - entry.getValue() >= FORGET_PLACED) it.remove();
        }
    }

    /** Выход из мира. */
    public static void reset() {
        WINDOW.reset();
        PENDING.clear();
        BROKEN.clear();
        PLACED.clear();
        level = null;
    }

    private static void changeLevel(Level current) {
        if (level != null && level != current) count(PENDING.acceptAll(), now());
        level = current;
    }

    private static void count(int blocks, long now) {
        for (int i = 0; i < blocks; i++) WINDOW.add(now);
    }

    private static int ping(Minecraft client) {
        if (client.getConnection() == null || client.player == null) return 0;
        PlayerInfo info = client.getConnection().getPlayerInfo(client.player.getUUID());
        return info == null ? 0 : info.getLatency();
    }

    private static Placed spot(Level world, BlockPos pos) {
        return new Placed(dimension(world), pos.immutable());
    }

    private static String dimension(Level world) {
        return world.dimension().toString();
    }

    /** Монотонные часы: перевод времени на компьютере не должен портить окно. */
    public static long now() {
        return System.nanoTime() / 1_000_000;
    }
}
