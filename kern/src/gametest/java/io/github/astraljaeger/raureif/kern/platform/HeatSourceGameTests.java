package io.github.astraljaeger.raureif.kern.platform;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;

/** Heat sources that a datapack describes by their state. The tag has tests of its own. */
@GameTestHolder(KernMod.ID)
@PrefixGameTestTemplate(false)
public final class HeatSourceGameTests {
    private static final String TEMPLATE = "empty";
    private static final String BATCH = "heat_sources";

    private HeatSourceGameTests() {}

    private static HeatSource read(String json) {
        return HeatSource.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).getOrThrow();
    }

    /** One block high above the test with these entries. On close, everything is as before. */
    private static final class Session implements AutoCloseable {
        private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

        final GameTestHelper helper;
        final BlockPos pos;
        private final HeatSources.Entries usual = HeatSources.entries;
        private final List<? extends String> ignored = KernConfig.IGNORED_MODS.get();
        private final BlockState before;

        Session(GameTestHelper helper, Map<Block, HeatSource> entries) {
            this.helper = helper;
            pos = helper.absolutePos(BlockPos.ZERO).above(60);
            before = helper.getLevel().getBlockState(pos);
            HeatSources.entries = HeatSources.compile(entries);
            KernConfig.IGNORED_MODS.set(List.of());
        }

        void assertHeat(BlockState state, boolean expected, String what) {
            helper.getLevel().setBlock(pos, state, FLAGS);
            helper.assertValueEqual(
                    ClimateApi.get().hasHeatSourceNearby(helper.getLevel(), pos.east(2), 3), expected, "heat of " + what);
            helper.assertValueEqual(ClimateApi.get().isHeatSource(state), expected, "heat of " + what + ", without a place");
        }

        @Override
        public void close() {
            helper.getLevel().setBlock(pos, before, FLAGS);
            HeatSources.entries = usual;
            KernConfig.IGNORED_MODS.set(ignored);
        }
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void onlyTheNamedStatesGiveHeat(GameTestHelper helper) {
        BlockState anchor = Blocks.RESPAWN_ANCHOR.defaultBlockState();
        try (Session session = new Session(
                helper, Map.of(Blocks.RESPAWN_ANCHOR, read("{\"state\": {\"charges\": [\"1\", \"3\"]}}")))) {
            for (int charge = 0; charge <= 4; charge++) {
                session.assertHeat(
                        anchor.setValue(RespawnAnchorBlock.CHARGE, charge), charge == 1 || charge == 3, "an anchor with " + charge);
            }
            session.assertHeat(Blocks.STONE.defaultBlockState(), false, "a block without an entry");
        }
        BlockState repeater = Blocks.REPEATER.defaultBlockState();
        try (Session session = new Session(
                helper, Map.of(Blocks.REPEATER, read("{\"state\": {\"powered\": \"true\", \"delay\": [\"2\"]}}")))) {
            session.assertHeat(repeater.setValue(BlockStateProperties.POWERED, true), false, "one of two states");
            session.assertHeat(repeater.setValue(BlockStateProperties.DELAY, 2), false, "the other one");
            session.assertHeat(
                    repeater.setValue(BlockStateProperties.DELAY, 2).setValue(BlockStateProperties.POWERED, true), true, "both states");
        }
        try (Session session = new Session(helper, Map.of(Blocks.REPEATER, read("{}")))) {
            session.assertHeat(repeater, true, "an entry without states");
        }
        helper.succeed();
    }

    /** The old form still works, and an entry for the same block is more exact. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void entriesReplaceTheTag(GameTestHelper helper) {
        BlockState lit = Blocks.FURNACE.defaultBlockState().setValue(BlockStateProperties.LIT, true);
        BlockState off = Blocks.FURNACE.defaultBlockState();
        try (Session session = new Session(helper, Map.of())) {
            session.assertHeat(lit, true, "a lit furnace by the tag");
            session.assertHeat(off, false, "a furnace that is off");
            session.assertHeat(Blocks.MAGMA_BLOCK.defaultBlockState(), true, "magma, which has no state");
        }
        try (Session session = new Session(helper, Map.of(Blocks.FURNACE, read("{\"state\": {\"lit\": \"false\"}}")))) {
            session.assertHeat(lit, false, "a lit furnace with an entry that says the opposite");
            session.assertHeat(off, true, "a furnace that is off, with that entry");
            session.assertHeat(Blocks.MAGMA_BLOCK.defaultBlockState(), true, "magma without an entry");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void ignoredModsGiveNoHeat(GameTestHelper helper) {
        try (Session session = new Session(helper, Map.of(Blocks.RESPAWN_ANCHOR, read("{}")))) {
            KernConfig.IGNORED_MODS.set(List.of("create"));
            session.assertHeat(Blocks.RESPAWN_ANCHOR.defaultBlockState(), true, "a block of another mod");
            KernConfig.IGNORED_MODS.set(List.of("create", "minecraft"));
            session.assertHeat(Blocks.RESPAWN_ANCHOR.defaultBlockState(), false, "an ignored block with an entry");
            session.assertHeat(Blocks.MAGMA_BLOCK.defaultBlockState(), false, "an ignored block in the tag");
            KernConfig.IGNORED_MODS.set(List.of());
            session.assertHeat(Blocks.MAGMA_BLOCK.defaultBlockState(), true, "at once again");
        }
        helper.succeed();
    }

    /** As if a mod had renamed its state. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void wrongStatesGiveNoHeatAndAreLogged(GameTestHelper helper) {
        List<String> lines = new ArrayList<>();
        AbstractAppender log = new AbstractAppender("raureif-kern-test", null, null, true, Property.EMPTY_ARRAY) {
            @Override
            public void append(LogEvent event) {
                lines.add(event.getMessage().getFormattedMessage());
            }
        };
        Logger logger = (Logger) LogManager.getLogger(HeatSources.class.getName());
        log.start();
        logger.addAppender(log);
        Map<Block, HeatSource> entries = new LinkedHashMap<>();
        entries.put(Blocks.FURNACE, read("{\"state\": {\"blaze\": \"kindled\"}}"));
        entries.put(Blocks.SMOKER, read("{\"state\": {\"lit\": [\"true\", \"maybe\"]}}"));
        try (Session session = new Session(helper, entries)) {
            for (int i = 0; i < 3; i++) {
                for (Block block : entries.keySet()) {
                    session.assertHeat(
                            block.defaultBlockState().setValue(BlockStateProperties.LIT, true), false, block + " with a wrong entry");
                }
            }
            helper.assertValueEqual(lines.size(), 2, "messages: " + lines);
            helper.assertTrue(
                    lines.stream().anyMatch(line -> line.contains("minecraft:furnace") && line.contains("blaze=kindled")), "" + lines);
            helper.assertTrue(
                    lines.stream().anyMatch(line -> line.contains("minecraft:smoker") && line.contains("lit=maybe")), "" + lines);
        } finally {
            logger.removeAppender(log);
            log.stop();
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void mistakesInADatapackAreRejected(GameTestHelper helper) {
        Map.of(
                        "{}", true,
                        "{\"state\": {}}", true,
                        "{\"state\": {\"lit\": \"true\", \"blaze\": [\"fading\", \"kindled\"]}}", true,
                        "{\"states\": {\"lit\": \"true\"}}", false,
                        "{\"state\": {\"lit\": true}}", false,
                        "{\"state\": {\"lit\": []}}", false,
                        "{\"state\": \"lit\"}", false,
                        "{\"lit\": \"true\"}", false,
                        "true", false)
                .forEach((json, valid) -> helper.assertValueEqual(
                        HeatSource.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).isSuccess(), valid, json));
        helper.succeed();
    }

    /** Those for mods that are not here. The run with the real mods shows whether the names are right. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void ownEntriesAreRight(GameTestHelper helper) throws IOException {
        try (InputStreamReader file = new InputStreamReader(
                KernMod.class.getResourceAsStream("/data/raureif_kern/data_maps/block/heat_sources.json"), StandardCharsets.UTF_8)) {
            JsonObject values = JsonParser.parseReader(file).getAsJsonObject().getAsJsonObject("values");
            helper.assertTrue(values.size() > 20, "entries: " + values.keySet());
            values.asMap().forEach((block, entry) -> {
                JsonObject source = entry.getAsJsonObject();
                helper.assertValueEqual(
                        source.remove("neoforge:conditions").toString(),
                        "[{\"type\":\"neoforge:mod_loaded\",\"modid\":\"" + block.split(":")[0] + "\"}]",
                        "condition of " + block);
                helper.assertTrue(HeatSource.CODEC.parse(JsonOps.INSTANCE, source).isSuccess(), block + ": " + source);
            });
        }
        helper.succeed();
    }
}
