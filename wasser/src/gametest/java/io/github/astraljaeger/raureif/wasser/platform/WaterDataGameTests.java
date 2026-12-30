package io.github.astraljaeger.raureif.wasser.platform;

import static io.github.astraljaeger.raureif.wasser.platform.WaterSession.MINUTE;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.serialization.JsonOps;
import io.github.astraljaeger.raureif.wasser.domain.Supply;
import io.github.astraljaeger.raureif.wasser.domain.WaterClock;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.storage.DimensionDataStorage;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.common.IOUtilities;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** What Wasser saves and reads. Worlds with the format of today exist, so the texts in here must never change. */
@GameTestHolder(WasserMod.ID)
@PrefixGameTestTemplate(false)
public final class WaterDataGameTests {
    private static final String TEMPLATE = "empty";

    /** 150 used, and two holes: at 6 149 6 and one block west of the chunk. */
    private static final String CHUNK_1 =
            "{version:1,used:150.5d,era:-77,dry:24000L,rain:1200L,waiting:[I;2249992,2249985]}";

    private static final String CLOCK_1 =
            "{format:1,era:-77,dry:36000L,rain:2400L,since_rain:4800L,last:100000L,drought:1b,called_off:0b}";

    private WaterDataGameTests() {}

    @GameTest(template = TEMPLATE)
    public static void readsTheFirstFormat(GameTestHelper helper) throws CommandSyntaxException, IOException {
        try (WaterSession session = new WaterSession(helper)) {
            WaterClockData clock = load(session, CLOCK_1);
            helper.assertValueEqual(
                    clock.clock().save(),
                    new WaterClock.Saved(-77, 36_000, 2_400, 4_800, 100_000, true, false),
                    "clock");
            helper.assertValueEqual(
                    clock.save(new CompoundTag(), session.level.registryAccess()), TagParser.parseTag(CLOCK_1), "saved clock");
            session.level.getDataStorage().set(WaterClockData.FILE, clock);

            LevelChunk chunk = session.chunkAt(session.at(0, 0, 0));
            ChunkWater water = read(session, chunk, CHUNK_1);
            helper.assertValueEqual(session.saved(chunk), TagParser.parseTag(CHUNK_1), "saved chunk");
            // 10 minutes without rain, and one with rain
            helper.assertTrue(Math.abs(session.left() - (200 - 150.5 + 10 + 10)) < 0.01, "left: " + session.left());
            helper.assertValueEqual(
                    water.takeFirst(chunk.getPos()), chunk.getPos().getBlockAt(6, 149, 6), "first hole");
            helper.assertValueEqual(
                    water.takeFirst(chunk.getPos()), chunk.getPos().getBlockAt(0, 149, 6).west(), "second hole");
        }
        helper.succeed();
    }

    private static ChunkWater read(WaterSession session, LevelChunk chunk, String data) throws CommandSyntaxException {
        CompoundTag tag = new CompoundTag();
        tag.put(WasserMod.ID + ":" + ChunkWater.NAME, TagParser.parseTag(data));
        chunk.readAttachmentsFromNBT(session.level.registryAccess(), tag);
        return chunk.getData(ChunkWater.TYPE);
    }

    /** As when the world is loaded, in a folder of its own. */
    private static WaterClockData load(WaterSession session, String data) throws CommandSyntaxException, IOException {
        Path folder = session.server.getWorldPath(LevelResource.ROOT).resolve("raureif_wasser_gametest");
        Path file = folder.resolve(WaterClockData.FILE + ".dat");
        Files.createDirectories(folder);
        try {
            CompoundTag root = new CompoundTag();
            root.put("data", TagParser.parseTag(data));
            NbtIo.writeCompressed(root, file);
            return WaterClockData.of(new DimensionDataStorage(
                    folder.toFile(), session.server.getFixerUpper(), session.level.registryAccess()));
        } finally {
            IOUtilities.waitUntilIOWorkerComplete(); // it still looks into the folder
            Files.deleteIfExists(file);
            Files.delete(folder);
        }
    }

    /** Damaged data and those of a later version count as a full chunk, and never stop the game. */
    @GameTest(template = TEMPLATE)
    public static void unknownDataCountAsFull(GameTestHelper helper) throws CommandSyntaxException, IOException {
        try (WaterSession session = new WaterSession(helper)) {
            LevelChunk chunk = session.chunkAt(session.at(0, 0, 0));
            for (String data : List.of(
                    "{}",
                    "{version:2,used:150d,era:1}",
                    "{version:1,used:\"many\",waiting:3}",
                    "{version:1,used:-5d,waiting:[I;-1,2147483647,20]}",
                    "{version:1,used:200d,era:12345,dry:9L,rain:9L}")) {
                ChunkWater water = read(session, chunk, data);
                helper.assertValueEqual(session.left(), 200.0, "left with " + data);
                helper.assertFalse(water.isWaiting(), "holes with " + data);
            }
            // With the right clock, so that only the version can be the reason.
            String same = "used:150d,era:" + session.clock().era() + ",dry:0L,rain:0L,waiting:[I;2249992]}";
            helper.assertTrue(read(session, chunk, "{version:1," + same).isWaiting(), "the test needs data that count");
            helper.assertTrue(session.left() < 200, "the test needs data that count");
            helper.assertFalse(read(session, chunk, "{version:2," + same).isWaiting(), "holes of a later version");
            helper.assertValueEqual(session.left(), 200.0, "left with a later version");
            for (String data : List.of("{}", "{format:2,last:5L,dry:100L,drought:1b}", "{format:1,last:5L,dry:-1L}")) {
                WaterClockData clock = load(session, data);
                helper.assertFalse(clock.clock().isDrought(), "a new clock for " + data);
                helper.assertValueEqual(clock.clock().dryTicks(), 0L, "a new clock for " + data);
            }
        }
        helper.succeed();
    }

    /** All holes that fit, at every height and also in the chunks around. */
    @GameTest(template = TEMPLATE)
    public static void largestDataSurviveARestart(GameTestHelper helper) throws CommandSyntaxException, IOException {
        try (WaterSession session = new WaterSession(helper)) {
            LevelChunk chunk = session.chunkAt(session.at(0, 0, 0));
            session.use(200);
            ChunkWater water = chunk.getData(ChunkWater.TYPE);
            BlockPos start = new BlockPos(chunk.getPos().getMinBlockX() - 2, -64, chunk.getPos().getMinBlockZ() - 2);
            for (int i = 0; i < 100; i++) {
                water.await(chunk.getPos(), start.offset(i % 20, i * 3 + 80 * (i & 1), 19 - i % 20));
            }
            helper.assertValueEqual(water.waiting(), ChunkWater.MOST_WAITING, "holes");
            CompoundTag saved = session.saved(chunk);
            ChunkWater again = read(session, chunk, saved.toString());
            helper.assertValueEqual(session.saved(chunk), saved, "saved again");
            for (int i = 0; i < ChunkWater.MOST_WAITING; i++) {
                helper.assertValueEqual(
                        again.takeFirst(chunk.getPos()), start.offset(i % 20, i * 3 + 80 * (i & 1), 19 - i % 20), "hole " + i);
            }
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            NbtIo.write(saved, new DataOutputStream(bytes));
            helper.assertTrue(bytes.size() < 400, "bytes for a chunk: " + bytes.size());
        }
        helper.succeed();
    }

    /** A chunk that was not loaded has filled up in the same time, and its holes go on waiting. */
    @GameTest(template = TEMPLATE)
    public static void unloadedChunksFillUp(GameTestHelper helper) throws CommandSyntaxException {
        try (WaterSession session = new WaterSession(helper)) {
            BlockPos corner = session.at(6, -1, 6);
            session.pool(corner, corner.offset(1, 0, 1));
            session.use(200);
            session.take(corner);
            session.flow();
            LevelChunk chunk = session.chunkAt(corner);
            String saved = session.saved(chunk).toString();
            chunk.removeData(ChunkWater.TYPE);
            session.level.removeData(WaitingWater.TYPE);
            session.pass(30 * MINUTE, false);
            helper.assertFalse(session.isSource(corner), "nobody knows of it");
            read(session, chunk, saved);
            helper.assertTrue(Math.abs(session.left() - 30) < 0.01, "left after 30 minutes: " + session.left());
            WaitingWater.onLoad(new ChunkEvent.Load(chunk, false));
            session.step(Droughts.INTERVAL);
            session.flow();
            helper.assertTrue(session.isSource(corner), "after loading");
        }
        helper.succeed();
    }

    // Biomes

    @GameTest(template = TEMPLATE)
    public static void biomesDiffer(GameTestHelper helper) {
        Map<ResourceKey<Biome>, Supply> expected = Map.of(
                Biomes.PLAINS, Supply.perMinute(200, 1, 10),
                Biomes.SNOWY_PLAINS, Supply.perMinute(200, 1, 10),
                Biomes.THE_VOID, Supply.perMinute(200, 1, 0),
                Biomes.DESERT, Supply.perMinute(50, 0.25f, 0),
                Biomes.SAVANNA, Supply.perMinute(50, 0.25f, 0),
                Biomes.BADLANDS, Supply.perMinute(50, 0.25f, 0),
                Biomes.SWAMP, Supply.perMinute(400, 2, 10),
                Biomes.JUNGLE, Supply.perMinute(400, 2, 10));
        expected.forEach((biome, supply) -> {
            try (WaterSession session = new WaterSession(helper)) {
                session.setBiome(biome);
                helper.assertValueEqual(
                        BiomeWater.supply(session.chunkAt(session.at(0, 0, 0))), supply, biome.location().toString());
            }
        });
        helper.succeed();
    }

    /** Stand-ins with the numbers and tags of Terralith 2.5.8. Without entries of their own, all of them would have another supply. */
    @GameTest(template = TEMPLATE)
    public static void oddBiomesAreCorrected(GameTestHelper helper) {
        assertTerralith(helper);
        helper.succeed();
    }

    static void assertTerralith(GameTestHelper helper) {
        Supply dry = Supply.perMinute(50, 0.25f, 0);
        Supply oasis = Supply.perMinute(400, 2, 0);
        Supply fromSnow = Supply.perMinute(200, 3, 0);
        Map<String, Supply> expected = Map.of(
                "brushland", dry,
                "shrubland", dry,
                "warped_mesa", dry,
                "painted_mountains", Supply.perMinute(50, 0.25f, 10),
                "desert_oasis", oasis,
                "red_oasis", oasis,
                "rocky_mountains", fromSnow,
                "siberian_taiga", fromSnow,
                "snowy_badlands", Supply.perMinute(200, 1, 10));
        expected.forEach((name, supply) -> {
            try (WaterSession session = new WaterSession(helper)) {
                session.setBiome(ResourceKey.create(
                        Registries.BIOME, ResourceLocation.fromNamespaceAndPath("terralith", name)));
                helper.assertValueEqual(BiomeWater.supply(session.chunkAt(session.at(0, 0, 0))), supply, name);
            }
        });
    }

    @GameTest(template = TEMPLATE)
    public static void mistakesInADatapackAreRejected(GameTestHelper helper) {
        Map<String, Boolean> entries = Map.of(
                "{}", true,
                "{\"reserve\": 0.5, \"refill\": 0, \"rain\": 3}", true,
                "{\"endless\": true}", true,
                "{\"reserves\": 0.5}", false,
                "{\"reserve\": -1}", false,
                "{\"endless\": 1}", false);
        entries.forEach((json, valid) -> {
            JsonObject entry = JsonParser.parseString(json).getAsJsonObject();
            helper.assertValueEqual(
                    BiomeWater.CODEC.parse(JsonOps.INSTANCE, entry).isSuccess(), valid, json);
        });
        helper.succeed();
    }
}
