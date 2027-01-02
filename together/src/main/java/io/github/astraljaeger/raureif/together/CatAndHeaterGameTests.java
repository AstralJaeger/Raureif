package io.github.astraljaeger.raureif.together;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cat;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.storage.ServerLevelData;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.config.ModConfigs;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Cats belong to Wetter and the heater to Glut, and neither knows the other. */
@GameTestHolder(TogetherMod.ID)
@PrefixGameTestTemplate(false)
public final class CatAndHeaterGameTests {
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    private CatAndHeaterGameTests() {}

    private static void run(ServerLevel level, String command) {
        level.getServer()
                .getCommands()
                .performPrefixedCommand(level.getServer().createCommandSourceStack().withSuppressedOutput(), command);
    }

    static <T extends Comparable<T>> BlockState with(BlockState state, Property<T> property, String value) {
        return state.setValue(property, property.getValue(value).orElseThrow());
    }

    private static ModConfigSpec.ConfigValue<Boolean> pauseWhenEmpty() {
        ModConfig config = ModConfigs.getFileMap().get("raureif_kern-server.toml");
        return ((ModConfigSpec) config.getSpec()).getValues().get("calendar.pauseWhenEmpty");
    }

    /** Floor, walls and roof of glass. The cat must not leave its chunk, because nothing moves in the ones around it. */
    private static List<BlockPos> house(BlockPos heater) {
        return BlockPos.betweenClosedStream(heater.offset(-6, -1, -6), heater.offset(6, 4, 6))
                .filter(each -> each.getY() == heater.getY() - 1
                        || each.getY() == heater.getY() + 4
                        || Math.abs(each.getX() - heater.getX()) == 6
                        || Math.abs(each.getZ() - heater.getZ()) == 6)
                .map(BlockPos::immutable)
                .toList();
    }

    /** @param day since the first spring. The command stays within the year, so this only works for another day of the same one. */
    static void setDay(ServerLevel level, long day) {
        run(level, "raureif season set " + List.of("spring", "summer", "fall", "winter").get((int) (day / 36 % 4)) + " " + (day % 36 + 1));
    }

    /** In winter, so the heater burns as soon as it has fuel. In summer it would stay off, also in a blizzard. */
    @GameTest(template = "empty", batch = "cat_and_heater", skyAccess = true, timeoutTicks = 1_500)
    public static void aCatLiesDownAtABrickHeater(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos origin = helper.absolutePos(BlockPos.ZERO);
        BlockPos pos = new ChunkPos(origin).getMiddleBlockPosition(origin.getY() + 20);
        Block heater = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("raureif_glut:heater"));
        var part = heater.getStateDefinition().getProperty("part");
        level.setBlock(pos, heater.defaultBlockState(), FLAGS);
        level.setBlock(pos.above(), with(heater.defaultBlockState(), part, "second"), FLAGS);
        house(pos).forEach(each -> level.setBlock(each, Blocks.GLASS.defaultBlockState(), FLAGS));
        Cat cat = EntityType.CAT.create(level);
        cat.moveTo(pos.offset(5, 0, 4).getBottomCenter());
        level.addFreshEntity(cat);
        // As in a world with players. The server for tests lets neither the weather nor the calendar go on.
        var cycle = level.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE);
        cycle.set(true, level.getServer());
        setDay(level, 3 * 36 + 17);
        // It also holds clear weather, as an operator could, and then there is no blizzard.
        ServerLevelData weather = (ServerLevelData) level.getLevelData();
        int clear = weather.getClearWeatherTime();
        int rain = weather.getRainTime();
        int thunder = weather.getThunderTime();
        level.setWeatherParameters(0, 0, false, false);
        ModConfigSpec.ConfigValue<Boolean> pause = pauseWhenEmpty();
        pause.set(false);
        helper.startSequence()
                // Wetter has to see first that nobody holds the sky any more, or it calls the blizzard off.
                .thenExecuteAfter(5, () -> run(level, "raureif event start blizzard"))
                .thenIdle(400)
                .thenExecute(() -> {
                    helper.assertTrue(level.isRaining(), "the test needs a blizzard");
                    helper.assertFalse(cat.isLying(), "a heater without fuel is not warm");
                    level.getCapability(Capabilities.ItemHandler.BLOCK, pos, null)
                            .insertItem(0, new ItemStack(Items.COAL), false);
                })
                .thenWaitUntil(() -> helper.assertTrue(
                        cat.isLying() && cat.distanceToSqr(pos.getBottomCenter()) < 16, "the cat does not lie at the heater"))
                .thenExecute(() -> {
                    run(level, "raureif event stop");
                    setDay(level, TestWorld.day());
                    level.setWeatherParameters(clear, rain, false, false);
                    weather.setThunderTime(thunder);
                    level.setRainLevel(0);
                    level.setThunderLevel(0);
                    cycle.set(false, level.getServer());
                    pause.set(true);
                    cat.discard();
                    level.setBlock(pos, Blocks.AIR.defaultBlockState(), FLAGS);
                    level.setBlock(pos.above(), Blocks.AIR.defaultBlockState(), FLAGS);
                    house(pos).forEach(each -> level.setBlock(each, Blocks.AIR.defaultBlockState(), FLAGS));
                })
                .thenSucceed();
    }
}
