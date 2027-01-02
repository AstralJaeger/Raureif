package io.github.astraljaeger.raureif.together;

import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.VanillaGameEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The weather belongs to Wetter and the heaters to Glut and Strom, and the station knows none of them. */
@GameTestHolder(TogetherMod.ID)
@PrefixGameTestTemplate(false)
public final class StationGameTests {
    private StationGameTests() {}

    private static BlockState block(String id) {
        return BuiltInRegistries.BLOCK.get(ResourceLocation.parse(id)).defaultBlockState();
    }

    private static void run(ServerLevel level, String command) {
        level.getServer()
                .getCommands()
                .performPrefixedCommand(level.getServer().createCommandSourceStack().withSuppressedOutput(), command);
    }

    private static String value(BlockState state, String property) {
        return state.getValues().entrySet().stream()
                .filter(each -> each.getKey().getName().equals(property))
                .map(each -> each.getValue().toString().toLowerCase(Locale.ROOT))
                .findFirst()
                .orElse("none");
    }

    /** A real frost rings a real bell, and the heaters that touch the station go out until it is over. */
    @GameTest(template = "empty", batch = "station", skyAccess = true, timeoutTicks = 3_000)
    public static void aFrostRingsTheBellAndStopsTheHeaters(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos origin = helper.absolutePos(BlockPos.ZERO);
        CatAndHeaterGameTests.setDay(level, 0); // heaters stay off in summer, and a late frost only comes in spring
        BlockPos station = new ChunkPos(origin).getMiddleBlockPosition(origin.getY() + 20);
        BlockPos bell = station.north();
        BlockPos brick = station.east();
        BlockPos electric = station.west();
        level.setBlockAndUpdate(station, block("raureif_warte:weather_station"));
        level.setBlockAndUpdate(bell, Blocks.BELL.defaultBlockState());
        BlockState heater = block("raureif_glut:heater");
        var part = heater.getBlock().getStateDefinition().getProperty("part");
        level.setBlock(brick, heater, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        level.setBlock(brick.above(), CatAndHeaterGameTests.with(heater, part, "second"), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        level.setBlockAndUpdate(electric, block("raureif_strom:electric_heater"));
        level.getCapability(Capabilities.ItemHandler.BLOCK, brick, null).insertItem(0, new ItemStack(Items.COAL, 64), false);
        int[] strokes = new int[1];
        Consumer<VanillaGameEvent> count = event -> {
            if (event.getVanillaEvent().value() == GameEvent.BLOCK_CHANGE.value()
                    && BlockPos.containing(event.getEventPosition()).equals(bell)) {
                strokes[0]++;
            }
        };
        NeoForge.EVENT_BUS.addListener(VanillaGameEvent.class, count);
        helper.startSequence()
                .thenWaitUntil(() -> {
                    charge(level, electric);
                    helper.assertValueEqual(lit(level, brick) + " " + lit(level, electric), "true true", "heaters before the frost");
                    helper.assertValueEqual(strokes[0], 0, "strokes before the frost");
                })
                .thenExecute(() -> run(level, "raureif event start late_frost"))
                .thenWaitUntil(() -> {
                    charge(level, electric);
                    helper.assertValueEqual(value(level.getBlockState(station), "sign"), "danger", "sign");
                    helper.assertValueEqual(lit(level, brick) + " " + lit(level, electric), "false false", "heaters in the frost");
                })
                .thenExecuteAfter(500, () -> {
                    helper.assertValueEqual(strokes[0], 1, "strokes in the frost");
                    run(level, "raureif event stop");
                })
                .thenWaitUntil(() -> {
                    charge(level, electric);
                    helper.assertTrue(!value(level.getBlockState(station), "sign").equals("danger"), "the danger is over");
                    helper.assertValueEqual(lit(level, brick) + " " + lit(level, electric), "true true", "heaters after the frost");
                })
                .thenExecute(() -> {
                    NeoForge.EVENT_BUS.unregister(count);
                    CatAndHeaterGameTests.setDay(level, TestWorld.day());
                    for (BlockPos pos : List.of(bell, brick.above(), brick, electric, station)) {
                        level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                    }
                    level.getEntitiesOfClass(ItemEntity.class, new AABB(station).inflate(8)).forEach(ItemEntity::discard); // its coal
                })
                .thenSucceed();
    }

    private static boolean lit(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos).getValue(BlockStateProperties.LIT);
    }

    private static void charge(ServerLevel level, BlockPos pos) {
        level.getCapability(Capabilities.EnergyStorage.BLOCK, pos, null).receiveEnergy(Integer.MAX_VALUE, false);
    }
}
