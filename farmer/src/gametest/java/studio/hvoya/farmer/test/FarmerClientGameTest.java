package studio.hvoya.farmer.test;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.KeyMapping;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.AttachedStemBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import studio.hvoya.farmer.FarmerClient;

/** Строит маленькую ферму в настоящем мире, жмёт клавиши мода и проверяет блоки на сервере. */
public class FarmerClientGameTest implements FabricClientGameTest {
    /** Блок, в котором стоит игрок. Всё остальное задаётся смещением от него. */
    private static final BlockPos O = new BlockPos(0, 100, 0);

    private final List<String> failures = new ArrayList<>();
    private TestSingleplayerContext world;

    @Override
    public void runTest(ClientGameTestContext context) {
        context.runOnClient(client -> {
            for (KeyMapping mine : List.of(FarmerClient.TOGGLE, FarmerClient.BONE_MEAL)) {
                for (KeyMapping other : client.options.keyMappings) {
                    // Отладочные клавиши работают только вместе с F3 и не мешают.
                    if (other != mine && !other.getName().startsWith("key.debug.")
                            && other.saveString().equals(mine.saveString())) {
                        failures.add("клавиша " + mine.saveString() + " уже занята: " + other.getName());
                    }
                }
            }
        });

        try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
            world = singleplayer;
            singleplayer.getClientWorld().waitForChunksRender();
            command("gamerule random_tick_speed 0");
            command("time set noon");
            command("tp @a 0.5 100 0.5 0 55");
            build();
            command("gamemode survival @a");
            command("clear @a");
            // Семена пшеницы лежат не в хотбаре: мод должен достать их сам.
            command("item replace entity @a inventory.0 with wheat_seeds 32");
            command("item replace entity @a hotbar.1 with carrot 32");
            command("item replace entity @a hotbar.2 with potato 32");
            command("item replace entity @a hotbar.3 with beetroot_seeds 32");
            command("item replace entity @a hotbar.4 with nether_wart 32");
            context.waitTicks(40);
            context.takeScreenshot("farm-1-before");

            // 1. Без костной муки: собрать спелое и посадить то же самое.
            context.getInput().pressKey(FarmerClient.BONE_MEAL);
            context.getInput().pressKey(FarmerClient.TOGGLE);
            context.waitTicks(300);
            context.takeScreenshot("farm-2-replanted");

            expectCrop("пшеница пересажена семенами из инвентаря", 1, 0, Blocks.WHEAT, 0);
            expectCrop("морковь пересажена", -1, 0, Blocks.CARROTS, 0);
            expectCrop("картофель пересажен", 0, 1, Blocks.POTATOES, 0);
            expectCrop("свёкла пересажена", 0, -1, Blocks.BEETROOTS, 0);
            expectCrop("незрелая пшеница не тронута", 1, 1, Blocks.WHEAT, 2);
            expectCrop("пустая грядка засажена первым семенем из хотбара", -1, 1, Blocks.CARROTS, 0);
            check("адский нарост пересажен",
                    state(1, 0, -1).is(Blocks.NETHER_WART) && state(1, 0, -1).getValue(NetherWartBlock.AGE) == 0);
            check("нижний тростник остался", state(-2, 0, -1).is(Blocks.SUGAR_CANE));
            check("верх тростника срезан", state(-2, 1, -1).isAir() && state(-2, 2, -1).isAir());
            check("арбуз на стебле сломан", state(3, 0, 0).isAir());
            check("тыква без стебля не тронута", state(-3, 0, 0).is(Blocks.PUMPKIN));
            check("клетка рядом со стеблем свободна", state(2, 0, 1).isAir());

            // 2. С костной мукой: культуры дорастают и собираются снова.
            int wheatBefore = count(Items.WHEAT);
            command("item replace entity @a hotbar.5 with bone_meal 64");
            context.getInput().pressKey(FarmerClient.BONE_MEAL);
            context.waitTicks(200);
            context.takeScreenshot("farm-3-bone-meal");
            check("костная мука тратится", count(Items.BONE_MEAL) < 64);
            check("удобренная пшеница выросла и собрана", count(Items.WHEAT) > wheatBefore);

            // 3. Выключенный мод ничего не делает.
            context.getInput().pressKey(FarmerClient.TOGGLE);
            context.waitTicks(10);
            set(1, 0, 0, ((CropBlock) Blocks.WHEAT).getStateForAge(7));
            context.waitTicks(60);
            expectCrop("выключенный мод не собирает", 1, 0, Blocks.WHEAT, 7);
        }

        if (!failures.isEmpty()) throw new AssertionError("Провалено: " + String.join("; ", failures));
        System.out.println("[FARMER TEST] все проверки пройдены");
    }

    private void build() {
        world.getServer().runOnServer(server -> {
            ServerLevel level = server.overworld();
            for (int x = -5; x <= 5; x++) {
                for (int z = -5; z <= 5; z++) {
                    level.setBlockAndUpdate(O.offset(x, -2, z), Blocks.STONE.defaultBlockState());
                    level.setBlockAndUpdate(O.offset(x, -1, z), Blocks.STONE.defaultBlockState());
                }
            }
        });
        set(0, -1, -2, Blocks.WATER.defaultBlockState());
        crop(1, 0, Blocks.WHEAT, 7);
        crop(-1, 0, Blocks.CARROTS, 7);
        crop(0, 1, Blocks.POTATOES, 7);
        crop(0, -1, Blocks.BEETROOTS, 3);
        crop(1, 1, Blocks.WHEAT, 2);
        set(-1, -1, 1, Blocks.FARMLAND.defaultBlockState());
        set(1, -1, -1, Blocks.SOUL_SAND.defaultBlockState());
        set(1, 0, -1, Blocks.NETHER_WART.defaultBlockState().setValue(NetherWartBlock.AGE, 3));
        set(-2, -1, -1, Blocks.DIRT.defaultBlockState());
        set(-3, -1, -1, Blocks.WATER.defaultBlockState());
        for (int y = 0; y < 3; y++) set(-2, y, -1, Blocks.SUGAR_CANE.defaultBlockState());
        set(2, -1, 0, Blocks.FARMLAND.defaultBlockState());
        set(2, -1, 1, Blocks.FARMLAND.defaultBlockState());
        set(3, -1, 0, Blocks.DIRT.defaultBlockState());
        set(3, 0, 0, Blocks.MELON.defaultBlockState());
        set(2, 0, 0, Blocks.ATTACHED_MELON_STEM.defaultBlockState().setValue(AttachedStemBlock.FACING, Direction.EAST));
        set(-3, 0, 0, Blocks.PUMPKIN.defaultBlockState());
    }

    private void crop(int x, int z, Block block, int age) {
        set(x, -1, z, Blocks.FARMLAND.defaultBlockState());
        set(x, 0, z, ((CropBlock) block).getStateForAge(age));
    }

    private void set(int x, int y, int z, BlockState state) {
        world.getServer().runOnServer(server -> server.overworld().setBlockAndUpdate(O.offset(x, y, z), state));
    }

    private BlockState state(int x, int y, int z) {
        return world.getServer().computeOnServer(server -> server.overworld().getBlockState(O.offset(x, y, z)));
    }

    /** Сколько предмета у игрока и на земле вокруг. */
    private int count(Item item) {
        return world.getServer().computeOnServer(server -> {
            ServerPlayer player = server.getPlayerList().getPlayers().get(0);
            int total = 0;
            for (ItemStack stack : player.getInventory()) if (stack.is(item)) total += stack.getCount();
            for (ItemEntity entity : server.overworld().getEntitiesOfClass(ItemEntity.class, new AABB(O).inflate(8))) {
                if (entity.getItem().is(item)) total += entity.getItem().getCount();
            }
            return total;
        });
    }

    private void command(String command) {
        world.getServer().runCommand(command);
    }

    private void expectCrop(String what, int x, int z, Block block, int age) {
        BlockState state = state(x, 0, z);
        check(what + " (сейчас " + state + ")",
                state.is(block) && ((CropBlock) block).getAge(state) == age);
    }

    private void check(String what, boolean ok) {
        System.out.println("[FARMER TEST] " + (ok ? "OK   " : "FAIL ") + what);
        if (!ok) failures.add(what);
    }
}
