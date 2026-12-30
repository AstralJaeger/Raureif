package io.github.astraljaeger.raureif.weite.platform;

import io.github.astraljaeger.raureif.weite.domain.Factors;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Real land of a larger world next to all other mods. This test only runs in the project {@code together}, and reaches them only
 * by commands.
 */
@GameTestHolder("raureif_together")
@PrefixGameTestTemplate(false)
public final class TogetherGameTests {
    private static final int TICKS = 60;

    private TogetherGameTests() {}

    private static List<String> answers(ServerLevel level, BlockPos pos, String command) {
        List<String> answers = new ArrayList<>();
        CommandSourceStack source = level.getServer()
                .createCommandSourceStack()
                .withLevel(level)
                .withPosition(Vec3.atBottomCenterOf(pos))
                .withSource(new CommandSource() {
                    @Override
                    public void sendSystemMessage(Component message) {
                        answers.add(message.getContents() instanceof TranslatableContents text
                                ? text.getKey() + " " + message.getString()
                                : message.getString());
                    }

                    @Override
                    public boolean acceptsSuccess() {
                        return true;
                    }

                    @Override
                    public boolean acceptsFailure() {
                        return true;
                    }

                    @Override
                    public boolean shouldInformAdmins() {
                        return false;
                    }
                });
        level.getServer().getCommands().performPrefixedCommand(source, command);
        return answers;
    }

    private static void assertAnswers(GameTestHelper helper, ServerLevel level, BlockPos pos, String command, String start) {
        List<String> answers = answers(level, pos, command);
        helper.assertTrue(
                !answers.isEmpty() && answers.stream().allMatch(answer -> answer.startsWith(start)),
                command + " says: " + answers);
    }

    /** A few chunks are made, all mods see them for some seconds, and then the dimension is gone again. */
    @GameTest(template = "empty", batch = "larger_world", timeoutTicks = TICKS + 200)
    public static void allModsWorkInALargerWorld(GameTestHelper helper) {
        TestLevels levels = new TestLevels(helper).seed(42);
        ServerLevel level;
        BlockPos place;
        try {
            ResourceKey<Level> dimension = TestLevels.next();
            WorldFactors world = levels.world(new Factors(3, 3, 1), List.of(dimension));
            level = levels.level(dimension, levels.overworld());
            levels.later(() -> {
                levels.server.forgeGetWorldMap().remove(dimension);
                levels.server.markWorldsDirty();
                NeoForge.EVENT_BUS.post(new LevelEvent.Unload(level));
            });
            levels.server.forgeGetWorldMap().put(dimension, level);
            levels.server.markWorldsDirty();
            NeoForge.EVENT_BUS.post(new LevelEvent.Load(level));
            helper.assertTrue(world.isLarger(dimension) && !world.hasProblem(), "not larger next to all mods");
            BlockPos start = level.getChunkSource().randomState().sampler().findSpawnPosition();
            int x = SectionPos.blockToSectionCoord(start.getX());
            int z = SectionPos.blockToSectionCoord(start.getZ());
            for (int i = -1; i <= 1; i++) {
                for (int j = -1; j <= 1; j++) {
                    level.setChunkForced(x + i, z + j, true);
                    level.getChunk(x + i, z + j);
                }
            }
            place = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, start);
        } catch (RuntimeException | Error e) {
            levels.close();
            throw e;
        }
        helper.runAfterDelay(TICKS, () -> {
            try (levels) {
                assertAnswers(helper, level, place, "raureif climate", "commands.raureif_kern.");
                assertAnswers(helper, level, place, "raureif growth", "commands.raureif_wetter.");
                List<String> water = answers(level, place, "raureif water");
                helper.assertTrue(water.stream().anyMatch(answer -> answer.contains("raureif_wasser")), "Wasser says: " + water);
                helper.assertTrue(water.stream().anyMatch(answer -> answer.contains("raureif_wetter")), "Wetter says: " + water);
                assertAnswers(helper, level, place, "raureif air", "commands.raureif_dunst.");
                assertAnswers(helper, level, place, "raureif aging finish 32", "commands.raureif_zeit.");
                String biome = level.getBiome(place).getRegisteredName();
                float expected = 20 * level.getBiome(place).value().getBaseTemperature() - 5;
                List<String> climate = answers(level, place, "raureif climate");
                helper.assertTrue(
                        climate.toString().contains(String.format(Locale.ROOT, "%.1f", expected)),
                        "yearly average " + expected + " of " + biome + " in: " + climate);
            }
            helper.succeed();
        });
    }
}
