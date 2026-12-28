package studio.hvoya.sorter;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundChatCommandPacket;
import net.minecraft.network.protocol.game.ServerboundChatPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.ContainerEntity;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.EnderChestBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import studio.hvoya.sorter.plan.OriginGate;

/** Следит за действиями игрока (из миксинов), чтобы отличить сундук от меню сервера. */
public final class Origin {
    public static final OriginGate GATE = new OriginGate();

    private static boolean ours;
    private static int playerClicks;
    private static long clickedAt = Long.MIN_VALUE / 2;
    private static boolean sneaked;

    private Origin() {
    }

    public static long now() {
        return System.nanoTime() / 1_000_000;
    }

    /** Щелчок, отправленный этим вызовом, — наш. */
    static void click(Runnable action) {
        ours = true;
        try {
            action.run();
        } finally {
            ours = false;
        }
    }

    static int playerClicks() {
        return playerClicks;
    }

    /** Щёлкал ли игрок только что: ответ сервера на это ещё может положить вещь ему на курсор. */
    static boolean clickedWithin(long millis) {
        return now() - clickedAt < millis;
    }

    /** Каждый тик: присел — значит, следующее окно может быть меню по Shift. */
    static void tick(Minecraft client) {
        boolean sneaking = client.player != null && client.player.isShiftKeyDown();
        if (sneaking && !sneaked) GATE.other();
        sneaked = sneaking;
    }

    /** Ключ названия окна этой вагонетки или лодки; null, если ей дали своё имя. */
    private static String title(Entity entity) {
        return !entity.hasCustomName() && entity.getDisplayName().getContents() instanceof TranslatableContents text
                ? text.getKey() : null;
    }

    /** Всё, что игра шлёт серверу: щелчки по ячейкам, команды, выброс и смена рук, инвентарь в лодке. */
    public static void sent(Packet<?> packet) {
        if (packet instanceof ServerboundContainerClickPacket) {
            if (!ours) {
                playerClicks++;
                clickedAt = now();
                // Игрок щёлкнул сам: следующее окно может быть меню, открытое этим щелчком.
                GATE.other();
            }
        } else if (packet instanceof ServerboundContainerClosePacket || packet instanceof ServerboundChatPacket
                || packet instanceof ServerboundChatCommandPacket) {
            GATE.other();
        //? if >=1.20.5
        } else if (packet instanceof net.minecraft.network.protocol.game.ServerboundChatCommandSignedPacket) {
            GATE.other();
        //? end
        //? if >=1.21.6
        } else if (packet instanceof net.minecraft.network.protocol.common.ServerboundCustomClickActionPacket) {
            GATE.other();
        //? end
        } else if (packet instanceof ServerboundPlayerActionPacket action) {
            switch (action.getAction()) {
                case DROP_ITEM, DROP_ALL_ITEMS, SWAP_ITEM_WITH_OFFHAND -> GATE.other();
                default -> {
                }
            }
        } else if (packet instanceof ServerboundPlayerCommandPacket command
                && command.getAction() == ServerboundPlayerCommandPacket.Action.OPEN_INVENTORY) {
            LocalPlayer player = Minecraft.getInstance().player;
            if (player != null && player.getVehicle() instanceof ContainerEntity) {
                GATE.storage(OriginGate.Source.VEHICLE, 27, title(player.getVehicle()), now());
            } else {
                GATE.other();
            }
        }
    }

    public static void block(LocalPlayer player, InteractionHand hand, BlockHitResult hit) {
        // Присев с вещью в руке, сундук не открывают: применяют вещь, а она может открыть меню сервера.
        if (player.isSecondaryUseActive()
                && !(player.getMainHandItem().isEmpty() && player.getOffhandItem().isEmpty())) {
            GATE.other();
            return;
        }
        BlockState state = player.level().getBlockState(hit.getBlockPos());
        int call = OriginGate.step(hand == InteractionHand.OFF_HAND, false);
        if (state.getBlock() instanceof ChestBlock) {
            GATE.storage(OriginGate.Source.CHEST,
                    state.getValue(ChestBlock.TYPE) == ChestType.SINGLE ? 27 : 54, call, now());
        } else if (state.getBlock() instanceof BarrelBlock) {
            GATE.storage(OriginGate.Source.BARREL, 27, call, now());
        } else if (state.getBlock() instanceof EnderChestBlock) {
            GATE.storage(OriginGate.Source.ENDER_CHEST, 27, call, now());
        } else if (state.getBlock() instanceof ShulkerBoxBlock) {
            GATE.storage(OriginGate.Source.SHULKER_BOX, 27, call, now());
        } else {
            GATE.other();
        }
    }

    /** @param at вызван interactAt, а не interact */
    public static void entity(InteractionHand hand, boolean at) {
        Entity target = Minecraft.getInstance().hitResult instanceof EntityHitResult hit ? hit.getEntity() : null;
        if (target instanceof ContainerEntity) {
            GATE.storage(OriginGate.Source.ENTITY, 27, title(target),
                    OriginGate.step(hand == InteractionHand.OFF_HAND, at), now());
        }
        else GATE.other();
    }
}
