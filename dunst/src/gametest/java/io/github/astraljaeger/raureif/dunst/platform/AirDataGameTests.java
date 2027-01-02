package io.github.astraljaeger.raureif.dunst.platform;


import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import io.github.astraljaeger.raureif.dunst.domain.Air;
import io.github.astraljaeger.raureif.dunst.domain.AirClock;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.stream.Stream;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.TagParser;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.util.profiling.InactiveProfiler;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.storage.DimensionDataStorage;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.IOUtilities;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.registries.DataMapLoader;
import net.neoforged.neoforge.registries.datamaps.DataMapsUpdatedEvent;

/** What Dunst saves and reads. Worlds with the format of today exist, so the texts in here must never change. */
@GameTestHolder(DunstMod.ID)
@PrefixGameTestTemplate(false)
public final class AirDataGameTests {
    private static final String TEMPLATE = "empty";

    private static final String CHUNK_1 = "{version:1,smoke:400.0d,era:-77,dry:24000L,rain:1200L,heavy:1b}";

    private static final String CLOCK_1 = "{format:1,era:-77,dry:36000L,rain:2400L,raining_for:800L}";

    private AirDataGameTests() {}

    @GameTest(template = TEMPLATE, batch = AirSession.BATCH)
    public static void readsTheFirstFormat(GameTestHelper helper) throws CommandSyntaxException, IOException {
        try (AirSession session = new AirSession(helper)) {
            AirClockData data = load(session, CLOCK_1);
            helper.assertValueEqual(
                    data.save(new CompoundTag(), session.level.registryAccess()), TagParser.parseTag(CLOCK_1), "saved clock");
            session.level.getDataStorage().set(AirClockData.FILE, data);
            helper.assertValueEqual(session.clock().save(), new AirClock.Saved(-77, 36_000, 2_400, 800), "clock");

            LevelChunk chunk = session.chunk();
            ChunkAir air = read(session, chunk, CHUNK_1);
            helper.assertTrue(air.wasHeavy, "it was heavy smog");
            helper.assertValueEqual(session.saved(chunk), TagParser.parseTag(CHUNK_1), "saved chunk");
            // 10 minutes without rain, and one with rain
            SmokeGameTests.assertClose(
                    helper, session.smoke(), 400 * Math.pow(0.99, 10) * 0.92, 0.001, "smoke after loading");
        }
        helper.succeed();
    }

    static ChunkAir read(AirSession session, LevelChunk chunk, String data) throws CommandSyntaxException {
        CompoundTag tag = new CompoundTag();
        tag.put(DunstMod.ID + ":" + ChunkAir.NAME, TagParser.parseTag(data));
        chunk.readAttachmentsFromNBT(session.level.registryAccess(), tag);
        return chunk.getExistingDataOrNull(ChunkAir.TYPE);
    }

    /** As when the world is loaded, in a folder of its own. */
    private static AirClockData load(AirSession session, String data) throws CommandSyntaxException, IOException {
        Path folder = session.server.getWorldPath(LevelResource.ROOT).resolve("raureif_dunst_gametest");
        Path file = folder.resolve(AirClockData.FILE + ".dat");
        Files.createDirectories(folder);
        try {
            CompoundTag root = new CompoundTag();
            root.put("data", TagParser.parseTag(data));
            NbtIo.writeCompressed(root, file);
            return AirClockData.of(new DimensionDataStorage(
                    folder.toFile(), session.server.getFixerUpper(), session.level.registryAccess()));
        } finally {
            IOUtilities.waitUntilIOWorkerComplete(); // it still looks into the folder
            Files.deleteIfExists(file);
            Files.delete(folder);
        }
    }

    /** Damaged data and those of a later version count as clean air, and never stop the game. */
    @GameTest(template = TEMPLATE, batch = AirSession.BATCH)
    public static void unknownDataCountAsClean(GameTestHelper helper) throws CommandSyntaxException, IOException {
        try (AirSession session = new AirSession(helper)) {
            LevelChunk chunk = session.chunk();
            int era = session.clock().era();
            for (String data : List.of(
                    "{}",
                    "{version:2,smoke:150d,era:" + era + "}",
                    "{version:1,smoke:\"much\",era:" + era + "}",
                    "{version:1,smoke:-5d,era:" + era + "}",
                    "{version:1,smoke:NaNd,era:" + era + "}",
                    "{version:1,smoke:200d,era:" + (era + 1) + ",dry:0L,rain:0L}")) {
                read(session, chunk, data);
                helper.assertValueEqual(session.smoke(), 0.0, "smoke with " + data);
                session.minutes(1);
                helper.assertFalse(chunk.hasData(ChunkAir.TYPE), "forgotten after a minute: " + data);
            }
            read(session, chunk, "{version:1,smoke:150d,era:" + era + ",dry:0L,rain:0L}");
            helper.assertTrue(session.smoke() > 100, "the test needs data that count");
            for (String data : List.of("{}", "{format:2,dry:100L}", "{format:1,dry:-1L}")) {
                helper.assertValueEqual(load(session, data).save(new CompoundTag(), session.level.registryAccess()).getLong("dry"), 0L, "a new clock for " + data);
            }
        }
        helper.succeed();
    }

    /** A chunk that was not loaded has cleared in the same time, and says so when it comes back. */
    @GameTest(template = TEMPLATE, batch = AirSession.BATCH)
    public static void unloadedChunksClear(GameTestHelper helper) throws CommandSyntaxException, IOException {
        try (AirSession session = new AirSession(helper)) {
            LevelChunk chunk = session.chunk();
            session.setSmoke(500);
            chunk.setUnsaved(false);
            session.later(() -> LoadedChunks.onLoad(new ChunkEvent.Load(chunk, false)));
            LoadedChunks.onUnload(new ChunkEvent.Unload(chunk));
            helper.assertTrue(chunk.isUnsaved(), "the game saves it");
            helper.assertFalse(LoadedChunks.all(session.level).contains(chunk), "it has no turns any more");
            CompoundTag saved = session.saved(chunk);
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            NbtIo.write(saved, new DataOutputStream(bytes));
            helper.assertTrue(bytes.size() < 150, "bytes for a chunk: " + bytes.size());
            chunk.removeData(ChunkAir.TYPE);

            session.pass(60 * AirSession.MINUTE);
            session.setRain(true);
            session.pass(10 * AirSession.MINUTE);
            session.setRain(false);
            read(session, chunk, saved.toString());
            LoadedChunks.onLoad(new ChunkEvent.Load(chunk, false));
            LoadedChunks.onLoad(new ChunkEvent.Load(chunk, false));
            helper.assertValueEqual(
                    LoadedChunks.all(session.level).stream().filter(chunk::equals).count(), 1L, "turns after loading");
            SmokeGameTests.assertClose(
                    helper, session.smoke(), 500 * Math.pow(0.99, 60) * Math.pow(0.92, 10), 0.01, "after 70 minutes");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = AirSession.BATCH)
    public static void mostSmokeSurvivesARestart(GameTestHelper helper) throws CommandSyntaxException {
        try (AirSession session = new AirSession(helper)) {
            session.setSmoke(Air.MOST);
            CompoundTag saved = session.saved(session.chunk());
            read(session, session.chunk(), saved.toString());
            helper.assertValueEqual(session.saved(session.chunk()), saved, "saved again");
            helper.assertValueEqual(session.smoke(), Air.MOST, "smoke");
        }
        helper.succeed();
    }

    // Datapacks

    @GameTest(template = TEMPLATE, batch = AirSession.BATCH)
    public static void mistakesInADatapackAreRejected(GameTestHelper helper) {
        Map<String, Boolean> entries = new HashMap<>(Map.of(
                "{\"smoke\": 0}", true,
                "{\"smoke\": 2.5, \"state\": {\"lit\": \"true\", \"facing\": \"north\"}}", true,
                "{}", false,
                "{\"smok\": 1}", false,
                "{\"smoke\": -1}", false,
                "{\"smoke\": 1001}", false,
                "{\"smoke\": 1, \"lit\": \"true\"}", false,
                "{\"smoke\": 1, \"state\": {\"lit\": true}}", false,
                "{\"smoke\": \"1\"}", false));
        entries.put("{\"smoke\": 1, \"state\": {\"blaze\": [\"fading\", \"kindled\"]}, \"data\": {\"burning\": true}}", true);
        entries.put("{\"smoke\": 1, \"data\": {\"Items[{Slot:1b}].id\": \"minecraft:coal\", \"fuel.left\": false}}", true);
        entries.put("{\"cases\": [{\"smoke\": 0}, {\"smoke\": 1, \"state\": {\"lit\": \"true\"}}]}", true);
        entries.put("{\"smoke\": 1, \"state\": {\"blaze\": []}}", false);
        entries.put("{\"smoke\": 1, \"data\": {\"burning\": 1}}", false);
        entries.put("{\"smoke\": 1, \"data\": {\"burning\": [true]}}", false);
        entries.put("{\"smoke\": 1, \"data\": {\"\": true}}", false);
        entries.put("{\"smoke\": 1, \"data\": {\"two words\": true}}", false);
        entries.put("{\"smoke\": 1, \"data\": {\"Items[\": true}}", false);
        entries.put("{\"smoke\": 1, \"data\": {\"" + "{a:".repeat(100_000) + "\": true}}", false);
        entries.put("{\"cases\": []}", false);
        entries.put("{\"cases\": [{\"state\": {\"lit\": \"true\"}}]}", false);
        entries.put("{\"cases\": [{\"smoke\": 1, \"stat\": {}}]}", false);
        entries.put("{\"cases\": [{\"smoke\": 1}], \"smoke\": 2}", false);
        entries.put("{\"cases\": {\"smoke\": 1}}", false);
        entries.forEach((json, valid) -> {
            JsonObject entry = JsonParser.parseString(json).getAsJsonObject();
            DataResult<Emission> read = Emission.CODEC.parse(JsonOps.INSTANCE, entry);
            helper.assertValueEqual(read.isSuccess(), valid, json);
            read.ifSuccess(emission -> helper.assertValueEqual(
                    Emission.CODEC
                            .encodeStart(JsonOps.INSTANCE, emission)
                            .flatMap(written -> Emission.CODEC.parse(JsonOps.INSTANCE, written))
                            .getOrThrow()
                            .cases()
                            .size(),
                    emission.cases().size(),
                    json + ", written and read again"));
        });
        helper.succeed();
    }

    /** Also those for mods that are not here, which the game skips. */
    @GameTest(template = TEMPLATE, batch = AirSession.BATCH)
    public static void ownEntriesAreRight(GameTestHelper helper) throws IOException {
        try (InputStreamReader file = new InputStreamReader(
                AirDataGameTests.class.getResourceAsStream("/data/raureif_dunst/data_maps/block/emissions.json"),
                StandardCharsets.UTF_8)) {
            JsonObject values = JsonParser.parseReader(file).getAsJsonObject().getAsJsonObject("values");
            helper.assertTrue(values.size() >= 6, "entries: " + values.keySet());
            values.asMap().forEach((block, entry) -> {
                JsonObject emission = entry.getAsJsonObject();
                JsonElement condition = emission.remove("neoforge:conditions");
                String mod = block.split(":")[0];
                helper.assertValueEqual(
                        String.valueOf(condition),
                        mod.equals("minecraft") ? "null" : "[{\"type\":\"neoforge:mod_loaded\",\"modid\":\"" + mod + "\"}]",
                        "condition of " + block);
                helper.assertTrue(Emission.CODEC.parse(JsonOps.INSTANCE, emission).isSuccess(), block + ": " + emission);
            });
        }
        helper.succeed();
    }

    /** The log names the block and what is wrong with it. */
    @GameTest(template = TEMPLATE, batch = AirSession.BATCH)
    public static void wrongStatesAreLogged(GameTestHelper helper) {
        try (SmokeGameTests.Log log = new SmokeGameTests.Log(Burning.class)) {
            Burning.compile(Blocks.FURNACE, SmokeGameTests.emission(1, Map.of("lit", "true")));
            helper.assertValueEqual(log.lines, List.of(), "a right one");
            Burning.compile(Blocks.FURNACE, SmokeGameTests.emission(1, Map.of("active", "true")));
            Burning.compile(Blocks.FURNACE, SmokeGameTests.emission(1, Map.of("lit", "yes")));
            helper.assertValueEqual(log.lines.size(), 2, "messages");
            helper.assertTrue(log.lines.get(0).contains("minecraft:furnace") && log.lines.get(0).contains("active=true"), log.lines.get(0));
            helper.assertTrue(log.lines.get(1).contains("lit=yes"), log.lines.get(1));
        }
        helper.succeed();
    }

    /** Dunst has entries for mods that are not installed here. */
    @GameTest(template = TEMPLATE, batch = AirSession.BATCH)
    @SuppressWarnings("removal") // There is no other way to read the data maps once more.
    public static void missingModsLogNothing(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        int[] loaded = {0};
        Consumer<DataMapsUpdatedEvent> listener = event -> loaded[0] += event.getRegistryKey() == Registries.BLOCK ? 1 : 0;
        NeoForge.EVENT_BUS.addListener(DataMapsUpdatedEvent.class, listener);
        try (MultiPackResourceManager resources =
                        new MultiPackResourceManager(PackType.SERVER_DATA, server.getPackRepository().openAllSelected());
                SmokeGameTests.Log log = new SmokeGameTests.Log(DataMapLoader.class)) {
            DataMapLoader loader = new DataMapLoader(ICondition.IContext.EMPTY, server.registryAccess());
            loader.injectContext(ICondition.IContext.EMPTY, server.registryAccess());
            loader.reload(
                            CompletableFuture::completedFuture,
                            resources,
                            InactiveProfiler.INSTANCE,
                            InactiveProfiler.INSTANCE,
                            Runnable::run,
                            Runnable::run)
                    .join();
            loader.apply();
            List<String> ours = log.lines.stream()
                    .filter(line -> line.contains(DunstMod.ID)
                            || Stream.of("ae2", "create", "enderio", "immersiveengineering", "ironfurnaces", "mekanism", "powah")
                                    .anyMatch(line::contains))
                    .toList();
            helper.assertValueEqual(ours, List.of(), "messages");
        } finally {
            NeoForge.EVENT_BUS.unregister(listener);
        }
        helper.assertValueEqual(loaded[0], 1, "times that the test has read the entries for blocks");
        // Five of the game, and two of Glut in the run with all mods.
        int expected = ModList.get().isLoaded("raureif_glut") ? 7 : 5;
        helper.assertValueEqual(
                BuiltInRegistries.BLOCK.getDataMap(Emission.DATA_MAP).size(), expected, "entries for blocks that exist");
        helper.assertValueEqual(Burning.rules.size(), expected, "rules");
        helper.succeed();
    }
}
