package io.github.astraljaeger.raureif.dunst.platform;


import io.github.astraljaeger.raureif.dunst.api.AirApi;
import io.github.astraljaeger.raureif.dunst.api.AirQuality;
import io.github.astraljaeger.raureif.dunst.api.AirQualityChangedEvent;
import io.github.astraljaeger.raureif.dunst.domain.Air;
import io.github.astraljaeger.raureif.dunst.domain.AirClock;
import io.github.astraljaeger.raureif.dunst.domain.Clearing;
import io.github.astraljaeger.raureif.dunst.domain.Stages;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.TreeSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.level.block.CropGrowEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;

/** Where smoke comes from, where it goes, and what it must never do. */
@GameTestHolder(DunstMod.ID)
@PrefixGameTestTemplate(false)
public final class SmokeGameTests {
    private static final String TEMPLATE = "empty";
    private static final double EXACT = 1e-6;

    private SmokeGameTests() {}

    /** An entry with states alone. */
    static Emission emission(float smoke, Map<String, String> state) {
        Map<String, List<String>> values = new TreeMap<>();
        state.forEach((name, value) -> values.put(name, List.of(value)));
        return new Emission(List.of(new Emission.Case(smoke, new BlockStates(values), List.of())));
    }

    /** One round of the server itself, and not of the helper. */
    private static void round(AirSession session) {
        session.step(LoadedChunks.TICKS_PER_ROUND);
    }

    @GameTest(template = TEMPLATE, batch = AirSession.BATCH)
    public static void burningBlocksGiveOffSmoke(GameTestHelper helper) {
        Map<Block, Double> expected = Map.of(
                Blocks.FURNACE, 1.0,
                Blocks.BLAST_FURNACE, 2.0,
                Blocks.SMOKER, 2.0,
                Blocks.CAMPFIRE, 0.2,
                Blocks.SOUL_CAMPFIRE, 0.2);
        expected.forEach((block, smoke) -> {
            try (AirSession session = new AirSession(helper)) {
                BlockState off = block.defaultBlockState().setValue(BlockStateProperties.LIT, false);
                session.set(session.at(3, 0, 3), off);
                helper.assertTrue(Burning.sources(session.chunk()).isEmpty(), block + " is not lit");
                session.set(session.at(3, 0, 3), AirSession.lit(block));
                List<Burning.Source> found = Burning.sources(session.chunk());
                helper.assertValueEqual(found.size(), 1, "burning " + block);
                helper.assertTrue(Math.abs(found.get(0).smoke() - smoke) < EXACT, block + ": " + found);
                helper.assertValueEqual(found.get(0).pos(), session.at(3, 0, 3), "place of " + block);
            }
        });
        // Not fuel: lava, fire, candles, lamps, and machines that only look busy.
        try (AirSession session = new AirSession(helper)) {
            int x = 0;
            for (BlockState state : List.of(
                    Blocks.FIRE.defaultBlockState(),
                    AirSession.lit(Blocks.CANDLE),
                    AirSession.lit(Blocks.REDSTONE_LAMP),
                    Blocks.TNT.defaultBlockState(),
                    Blocks.TORCH.defaultBlockState(),
                    Blocks.BEACON.defaultBlockState(),
                    Blocks.CRAFTER.defaultBlockState(),
                    Blocks.MAGMA_BLOCK.defaultBlockState())) {
                session.set(session.at(x++, 0, 3), state);
            }
            helper.assertTrue(Burning.sources(session.chunk()).isEmpty(), "nothing here burns fuel");
        }
        helper.succeed();
    }

    /** Machines of other mods that extend the furnace of the game, and all others by the data map only. */
    @GameTest(template = TEMPLATE, batch = AirSession.BATCH)
    public static void machinesOfOtherMods(GameTestHelper helper) {
        try (AirSession session = new AirSession(helper)) {
            BlockPos pos = session.at(3, 0, 3);
            session.set(pos, AirSession.lit(Blocks.BLAST_FURNACE));
            Map<Block, Burning.Rule> rules = Burning.rules;
            session.later(() -> Burning.rules = rules);
            Burning.rules = Map.of();
            helper.assertValueEqual(Burning.sources(session.chunk()).get(0).smoke(), 1f, "like a furnace");
            Burning.rules = Map.of(Blocks.BLAST_FURNACE, Burning.compile(Blocks.BLAST_FURNACE, emission(0, Map.of())));
            helper.assertTrue(Burning.sources(session.chunk()).isEmpty(), "an electric one with an entry");
            session.set(session.at(4, 0, 3), Blocks.CRAFTER.defaultBlockState().setValue(BlockStateProperties.CRAFTING, true));
            helper.assertTrue(Burning.sources(session.chunk()).isEmpty(), "without an entry");
            Burning.rules = Map.of(
                    Blocks.CRAFTER, Burning.compile(Blocks.CRAFTER, emission(7, Map.of("crafting", "true", "triggered", "false"))));
            helper.assertValueEqual(
                    Burning.sources(session.chunk()).stream().mapToDouble(Burning.Source::smoke).sum(), 8.0, "with an entry");
            // An entry that does not fit gives nothing, also not by accident.
            Burning.rules = Map.of(
                    Blocks.CRAFTER, Burning.compile(Blocks.CRAFTER, emission(7, Map.of("lit", "true"))),
                    Blocks.BLAST_FURNACE, Burning.compile(Blocks.BLAST_FURNACE, emission(7, Map.of("lit", "maybe"))));
            helper.assertTrue(Burning.sources(session.chunk()).isEmpty(), "with a wrong entry");
        }
        helper.succeed();
    }

    /** One broken machine of another mod is logged once and skipped, and all others go on. No code of it is ever called. */
    @GameTest(template = TEMPLATE, batch = AirSession.BATCH)
    public static void brokenMachinesAreSkipped(GameTestHelper helper) {
        for (Throwable error : List.of(
                new IllegalStateException("on purpose, for a test"), new NullPointerException(), new NoSuchMethodError("on purpose"))) {
            try (AirSession session = new AirSession(helper);
                    Log log = new Log(Burning.class)) {
                session.furnaces(session.at(0, 0, 0), 2);
                session.set(session.at(0, 0, 5), AirSession.lit(Blocks.SMOKER));
                session.set(session.at(1, 0, 5), AirSession.lit(Blocks.SMOKER));
                int[] asked = {0};
                Burning.reader = (chunk, pos) -> {
                    BlockState state = chunk.getBlockState(pos);
                    if (state.is(Blocks.SMOKER)) {
                        asked[0]++;
                        throw SmokeGameTests.<RuntimeException>sneaky(error);
                    }
                    return state;
                };
                for (int i = 0; i < 5; i++) {
                    helper.assertValueEqual(Burning.sources(session.chunk()).size(), 2, "the furnaces");
                }
                helper.assertValueEqual(asked[0], 1, "only once, because nobody knows more than the class");
                helper.assertValueEqual(log.lines.size(), 1, "messages: " + log.lines);
                helper.assertTrue(log.lines.get(0).contains("SmokerBlockEntity"), "names it: " + log.lines);
            }
        }
        try (AirSession session = new AirSession(helper)) {
            Map<BlockPos, BlockEntity> machines = session.chunk().getBlockEntities();
            BlockPos pos = session.at(5, 0, 5);
            session.set(pos, Blocks.CHEST.defaultBlockState());
            BlockEntity chest = machines.get(pos);
            session.later(() -> machines.put(pos, chest));
            boolean[] isReady = {false}; // its constructor calls some of these itself
            machines.put(pos, new ChestBlockEntity(pos, chest.getBlockState()) {
                @Override
                public BlockState getBlockState() {
                    if (isReady[0]) {
                        throw new IllegalStateException("must not be called");
                    }
                    return super.getBlockState();
                }

                @Override
                public BlockEntityType<?> getType() {
                    if (isReady[0]) {
                        throw new IllegalStateException("must not be called");
                    }
                    return super.getType();
                }

                @Override
                public BlockPos getBlockPos() {
                    if (isReady[0]) {
                        throw new IllegalStateException("must not be called");
                    }
                    return super.getBlockPos();
                }

                @Override
                public Level getLevel() {
                    if (isReady[0]) {
                        throw new IllegalStateException("must not be called");
                    }
                    return super.getLevel();
                }
            });
            isReady[0] = true;
            session.furnaces(session.at(0, 0, 0), 1);
            helper.assertValueEqual(Burning.sources(session.chunk()).size(), 1, "the furnace");
            helper.assertTrue(Burning.unknown(session.chunk()).isEmpty(), "nor by the command");
        }
        helper.succeed();
    }

    @SuppressWarnings("unchecked")
    static <T extends Throwable> T sneaky(Throwable error) throws T {
        throw (T) error;
    }

    /** What the server does by itself in a minute, with players or forced chunks and without. */
    @GameTest(template = TEMPLATE, batch = AirSession.BATCH)
    public static void everyChunkHasOneTurnPerMinute(GameTestHelper helper) {
        try (AirSession session = new AirSession(helper)) {
            session.override(DunstConfig.SPREAD, 0.0);
            session.override(DunstConfig.DRY, 0.1);
            session.override(DunstConfig.FOREST, 1.0);
            List<LevelChunk> chunks = List.of(session.chunk(), session.chunk(1, 0), session.chunk(-2, 2));
            chunks.forEach(chunk -> session.furnaces(
                    chunk.getPos().getBlockAt(0, session.at(0, 0, 0).getY(), 0), 5));
            round(session);
            chunks.forEach(chunk -> assertClose(helper, session.smoke(chunk), 5, 0.01, "after a minute in " + chunk.getPos()));
            session.step(LoadedChunks.TICKS_PER_ROUND * 2);
            chunks.forEach(chunk -> assertClose(helper, session.smoke(chunk), 15, 0.05, "after 3 minutes in " + chunk.getPos()));
            session.override(DunstConfig.AMOUNT, 2.0);
            round(session);
            assertClose(helper, session.smoke(), 25, 0.1, "twice as much");

            // A chunk at the border of what is loaded: its furnaces look lit, but stand still.
            LevelChunk still = LoadedChunks.all(session.level).stream()
                    .filter(chunk -> !session.level.shouldTickBlocksAt(chunk.getPos().toLong()))
                    .findFirst()
                    .orElseThrow();
            BlockPos pos = still.getPos().getBlockAt(8, session.at(0, 0, 0).getY(), 8);
            session.set(pos, AirSession.lit(Blocks.BLAST_FURNACE));
            helper.assertValueEqual(Burning.sources(still).size(), 1, "it looks lit");
            round(session);
            helper.assertValueEqual(session.smoke(still), 0.0, "smoke of machines that stand still");
        }
        helper.succeed();
    }

    /** While the game is frozen, nothing burns and nothing clears. */
    @GameTest(template = TEMPLATE, batch = AirSession.BATCH)
    public static void nothingHappensWhileFrozen(GameTestHelper helper) {
        try (AirSession session = new AirSession(helper)) {
            session.furnaces(session.at(0, 0, 0), 10);
            session.setSmoke(100);
            session.later(() -> {
                session.server.tickRateManager().setFrozen(false);
                session.server.tickRateManager().tick();
            });
            session.server.tickRateManager().setFrozen(true);
            session.server.tickRateManager().tick();
            round(session);
            helper.assertValueEqual(session.smoke(), 100.0, "while frozen");
        }
        helper.succeed();
    }

    // Spreading

    private static void fillAtRandom(AirSession session, Random random, double least) {
        for (LevelChunk chunk : LoadedChunks.all(session.level)) {
            session.setSmoke(chunk, least + random.nextInt(3) * random.nextDouble() * 900);
        }
    }

    /**
     * No turn ever leaves more smoke than before, whatever the order, the time since the last turn, and the neighbours that are
     * not loaded. What one chunk loses, the others get.
     */
    @GameTest(template = TEMPLATE, batch = AirSession.BATCH)
    public static void spreadingNeverCreatesSmoke(GameTestHelper helper) {
        for (long seed = 1; seed <= 3; seed++) {
            Random random = new Random(seed);
            try (AirSession session = new AirSession(helper)) {
                List<LevelChunk> chunks = LoadedChunks.all(session.level);
                long border = chunks.stream()
                        .filter(chunk -> Direction.Plane.HORIZONTAL.stream()
                                .anyMatch(side -> AirRules.chunk(
                                                session.level,
                                                chunk.getPos().x + side.getStepX(),
                                                chunk.getPos().z + side.getStepZ())
                                        == null))
                        .count();
                helper.assertTrue(border > 10, "the test needs chunks at an unloaded border: " + border);

                // Without time, only spreading is left, so the sum stays exactly the same.
                session.override(DunstConfig.SPREAD, seed == 1 ? 20.0 : 10.0);
                fillAtRandom(session, random, 20);
                double before = session.sum();
                for (int i = 0; i < 3_000; i++) {
                    AirRules.INSTANCE.turn(session.level, chunks.get(random.nextInt(chunks.size())), false);
                    for (LevelChunk chunk : random.nextInt(100) == 0 ? chunks : List.<LevelChunk>of()) {
                        double smoke = AirSession.raw(chunk);
                        helper.assertTrue(smoke >= 0 && smoke <= Air.MOST, "smoke in a chunk: " + smoke);
                    }
                }
                helper.assertTrue(Math.abs(session.sum() - before) < EXACT * before, "before " + before + ", now " + session.sum());

                // With clean chunks, rain and time, it only ever gets less.
                for (LevelChunk chunk : chunks) {
                    session.setSmoke(chunk, random.nextInt(4) == 0 ? random.nextDouble() * 1_500 : 0);
                }
                double last = session.sum();
                for (int i = 0; i < 6_000; i++) {
                    if (random.nextInt(10) == 0) {
                        session.setRain(random.nextInt(4) == 0);
                        session.pass(1 + random.nextInt(400));
                    }
                    AirRules.INSTANCE.turn(session.level, chunks.get(random.nextInt(chunks.size())), false);
                    double now = session.sum();
                    helper.assertTrue(now <= last + EXACT, "turn " + i + ": " + last + " became " + now);
                    last = now;
                }
            }
        }
        helper.succeed();
    }

    /** A chunk that comes back with old smoke clears first, before any of it moves on. */
    @GameTest(template = TEMPLATE, batch = AirSession.BATCH)
    public static void oldSmokeClearsBeforeItSpreads(GameTestHelper helper) {
        try (AirSession session = new AirSession(helper)) {
            session.setSmoke(session.chunk(1, 0), 1_000);
            session.setSmoke(50);
            session.pass(10 * 60 * AirSession.MINUTE); // almost all is gone after 10 hours
            AirRules.INSTANCE.turn(session.level, session.chunk(), false);
            helper.assertTrue(session.sum() < 5, "left: " + session.sum());
        }
        helper.succeed();
    }

    /** Never more than 100 times what is given off in a minute, however long a server runs. */
    @GameTest(template = TEMPLATE, batch = AirSession.BATCH)
    public static void smokeStaysBounded(GameTestHelper helper) {
        try (AirSession session = new AirSession(helper)) {
            session.override(DunstConfig.FOREST, 1.0);
            session.furnaces(session.at(0, 0, 0), 60);
            session.minutes(1_000);
            double highest = averageSmoke(session);
            double after = session.sum();
            helper.assertTrue(after > 1_000 && after < 6_000, "sum: " + after);
            session.minutes(1_400);
            helper.assertTrue(Math.abs(session.sum() - after) < after / 100, "later " + session.sum() + ", before " + after);
            assertClose(helper, averageSmoke(session), highest, highest / 50, "where it burns");
            // With far too much, a chunk is full at some point.
            session.override(DunstConfig.AMOUNT, 100.0);
            session.minutes(100);
            helper.assertTrue(session.smoke() > Air.MOST / 2, "nearly full where it burns: " + session.smoke());
            helper.assertTrue(
                    LoadedChunks.all(session.level).stream().allMatch(chunk -> AirSession.raw(chunk) <= Air.MOST), "the most");
        }
        helper.succeed();
    }

    /** Over 100 minutes, because each single one depends on the order of the turns. */
    private static double averageSmoke(AirSession session) {
        double sum = 0;
        for (int i = 0; i < 100; i++) {
            session.minutes(1);
            sum += session.smoke();
        }
        return sum / 100;
    }

    /** What the wiki says about usual bases and large factories. */
    @GameTest(template = TEMPLATE, batch = AirSession.BATCH)
    public static void usualBasesStayClear(GameTestHelper helper) {
        try (AirSession session = new AirSession(helper)) {
            session.override(DunstConfig.FOREST, 1.0);
            session.furnaces(session.at(0, 0, 0), 1);
            session.minutes(300);
            helper.assertTrue(session.smoke() < 5, "a single furnace: " + session.smoke());
            // As much as ten furnaces that burn half of the time
            session.furnaces(session.at(0, 0, 0), 5);
            session.minutes(300);
            helper.assertValueEqual(session.stage(), Stages.CLEAR, "a usual base: " + session.smoke());
            session.furnaces(session.at(0, 0, 0), 10);
            session.minutes(300);
            helper.assertTrue(session.smoke() > 25 && session.smoke() < 45, "ten that never stop: " + session.smoke());
            session.furnaces(session.at(0, 0, 0), 100);
            session.minutes(60);
            helper.assertTrue(session.stage() >= Stages.SMOG, "a hundred: " + session.smoke());
        }
        // The coal plant of the table: 25 furnaces in each of 4 chunks give off as much as 50 boilers with 2 each.
        try (AirSession session = new AirSession(helper)) {
            session.override(DunstConfig.FOREST, 1.0);
            for (LevelChunk chunk : List.of(session.chunk(0, 0), session.chunk(1, 0), session.chunk(0, 1), session.chunk(1, 1))) {
                session.furnaces(chunk.getPos().getBlockAt(0, 150, 0), 25);
            }
            session.minutes(20);
            assertClose(helper, session.smoke(), 160, 25, "after 20 minutes");
            session.minutes(40);
            assertClose(helper, session.smoke(), 215, 30, "after an hour");
        }
        helper.succeed();
    }

    /** Neither turns, nor players at the edge of the world that is loaded, nor questions of other mods load a chunk. */
    @GameTest(template = TEMPLATE, batch = AirSession.BATCH)
    public static void noChunkIsEverLoaded(GameTestHelper helper) {
        try (AirSession session = new AirSession(helper)) {
            LevelChunk edge = LoadedChunks.all(session.level).stream()
                    .min((a, b) -> Integer.compare(a.getPos().x, b.getPos().x))
                    .orElseThrow();
            ChunkPos outside = new ChunkPos(edge.getPos().x - 1, edge.getPos().z);
            BlockPos far = outside.getBlockAt(8, 150, 8);
            int loaded = session.level.getChunkSource().getLoadedChunksCount();
            for (LevelChunk chunk : LoadedChunks.all(session.level)) {
                session.setSmoke(chunk, 900);
            }
            TestConditions.frost = -8;
            session.step(1);
            session.setRain(true);
            session.minutes(3);
            session.pass(AcidRain.WARNING);
            AirSync.blended(session.level, edge, edge.getPos().getMinBlockX(), edge.getPos().getMinBlockZ());
            for (BlockPos pos : List.of(edge.getPos().getBlockAt(0, 150, 0), far)) {
                AcidRain.INSTANCE.onCropGrow(new CropGrowEvent.Pre(session.level, pos, Blocks.WHEAT.defaultBlockState()));
            }
            helper.assertTrue(AirApi.get().quality(session.level, outside) == null, "nobody knows the air there");
            helper.assertTrue(Float.isNaN(AirApi.get().smoke(session.level, outside)), "nor how much");
            helper.assertFalse(AirApi.get().emit(session.level, far, 5), "nothing can be added");
            helper.assertFalse(AirApi.get().isInAcidRain(session.level, far), "no acid rain");
            helper.assertValueEqual(FrostWarmth.INSTANCE.offset(session.level, far), 0f, "no warmth");
            helper.assertValueEqual(session.level.getChunkSource().getLoadedChunksCount(), loaded, "loaded chunks");
            helper.assertTrue(AirRules.chunk(session.level, outside.x, outside.z) == null, "still not loaded");
        }
        helper.succeed();
    }

    // Clearing

    @GameTest(template = TEMPLATE, batch = AirSession.BATCH)
    public static void weatherAndTreesClearTheAir(GameTestHelper helper) {
        try (AirSession session = new AirSession(helper)) {
            assertClearing(session, 0.01, 0.08, "in summer");
            session.setRain(true);
            assertClearing(session, 0.01, 0.08, "in the rain");
            session.fill(session.at(0, 3, 0), session.at(15, 3, 15), Blocks.OAK_LEAVES.defaultBlockState());
            assertClearing(session, 0.03, 0.24, "below trees");
            session.fill(session.at(0, 3, 0), session.at(15, 3, 15), Blocks.GLASS.defaultBlockState());
            assertClearing(session, 0.01, 0.08, "below glass");
            session.setRain(false);
            session.command("raureif season set winter 19");
            assertClearing(session, 0.005, 0.08, "in the cold");
        }
        try (AirSession session = new AirSession(helper)) {
            session.setBiome(Biomes.SNOWY_PLAINS); // where it also snows without Wetter
            session.command("raureif season set winter 19");
            session.setRain(true);
            assertClearing(session, 0.005, 0.04, "in the snow");
        }
        try (AirSession session = new AirSession(helper)) {
            session.setBiome(Biomes.DESERT);
            session.setRain(true);
            assertClearing(session, 0.01, 0.01, "in a desert, while it rains elsewhere");
        }
        helper.succeed();
    }

    private static void assertClearing(AirSession session, double dry, double rain, String when) {
        Clearing clearing = AirRules.INSTANCE.measure(session.level, session.chunk());
        session.helper.assertTrue(
                Math.abs(clearing.dry() - dry) < EXACT && Math.abs(clearing.rain() - rain) < EXACT, when + ": " + clearing);
    }

    // What must never happen

    /** Smog, acid rain and a frost for hours: only crops grow slower, and nothing else is any different. */
    @GameTest(template = TEMPLATE, batch = AirSession.BATCH)
    public static void nothingAndNobodyIsHarmed(GameTestHelper helper) {
        try (AirSession session = new AirSession(helper)) {
            session.furnaces(session.at(0, 0, 0), 4);
            session.set(session.at(2, 0, 4), Blocks.CHEST.defaultBlockState());
            session.set(session.at(3, 0, 4), Blocks.BEEHIVE.defaultBlockState());
            session.set(session.at(4, 0, 4), Blocks.COPPER_BLOCK.defaultBlockState());
            session.set(session.at(5, 0, 4), Blocks.WHEAT.defaultBlockState());
            ChestBlockEntity chest = (ChestBlockEntity) session.level.getBlockEntity(session.at(2, 0, 4));
            chest.setItem(3, new ItemStack(Items.WHEAT, 7));
            session.later(chest::clearContent); // or it would drop them
            ServerPlayer player = session.join(session.at(8, 0, 8));
            List<LivingEntity> living = new ArrayList<>(List.of(player));
            for (EntityType<? extends Mob> type : List.of(EntityType.COW, EntityType.VILLAGER, EntityType.BEE, EntityType.ZOMBIE)) {
                Mob mob = type.create(session.level);
                mob.moveTo(session.at(10, 0, 8).getCenter());
                session.level.addFreshEntity(mob);
                session.later(mob::discard);
                living.add(mob);
            }
            Map<String, String> before = describe(session, living);
            session.setSmoke(Air.MOST);
            TestConditions.frost = -8;
            session.acidRain();
            session.step(3 * AirSession.MINUTE);
            helper.assertValueEqual(session.stage(), Stages.HEAVY, "stage");
            helper.assertTrue(AcidRain.INSTANCE.falls(session.level, session.chunk(), session.at(8, 1, 8)), "the test needs acid rain");
            Map<String, String> after = describe(session, living);
            before.forEach((name, value) -> helper.assertValueEqual(after.get(name), value, name));
        }
        helper.succeed();
    }

    private static Map<String, String> describe(AirSession session, List<LivingEntity> living) {
        Map<String, String> all = new TreeMap<>();
        for (BlockPos pos : BlockPos.betweenClosed(session.at(0, -1, 0), session.at(15, 3, 15))) {
            all.put("block at " + pos.toShortString(), session.level.getBlockState(pos).toString());
        }
        session.chunk().getBlockEntities().forEach((pos, machine) -> all.put(
                "machine at " + pos.toShortString(),
                machine.saveWithFullMetadata(session.level.registryAccess()).toString()));
        for (LivingEntity entity : living) {
            all.put(entity.getType() + "", entity.getHealth() + " " + entity.getActiveEffects() + " " + entity.isAlive());
        }
        return all;
    }

    /** Switched off, next to another mod or another season mod: no effect at all, and saved data stay as they are. */
    @GameTest(template = TEMPLATE, batch = AirSession.BATCH)
    public static void switchedOff(GameTestHelper helper) {
        for (String reason : List.of("setting", "pollution mod", "season mod")) {
            try (AirSession session = new AirSession(helper)) {
                session.furnaces(session.at(0, 0, 0), 10);
                session.setSmoke(500);
                TestConditions.frost = -8;
                session.acidRain();
                CompoundTag saved = session.saved(session.chunk());
                AirClock.Saved clock = session.clock().save();
                BlockPos pos = session.at(8, 0, 8);
                switchOff(session, reason);
                session.chunk().setUnsaved(false);
                round(session);
                helper.assertValueEqual(session.saved(session.chunk()), saved, "saved data with " + reason);
                helper.assertFalse(session.chunk().isUnsaved(), "nothing to save with " + reason);
                // Otherwise it only forgets for how long it has rained, or rain could be acid at once afterwards.
                AirClock.Saved now = session.clock().save();
                helper.assertValueEqual(
                        now,
                        reason.equals("season mod")
                                ? clock
                                : new AirClock.Saved(clock.era(), clock.dryTicks(), clock.rainTicks(), 0),
                        "clock with " + reason);
                helper.assertFalse(AirApi.get().isActive(), "active with " + reason);
                helper.assertValueEqual(AirApi.get().quality(session.level, session.chunk), AirQuality.CLEAR, "air with " + reason);
                helper.assertValueEqual(AirApi.get().smoke(session.level, session.chunk), 0f, "smoke with " + reason);
                helper.assertFalse(AirApi.get().emit(session.level, pos, 5), "emitting with " + reason);
                helper.assertFalse(AirApi.get().isInAcidRain(session.level, pos.above()), "acid rain with " + reason);
                helper.assertValueEqual(FrostWarmth.INSTANCE.offset(session.level, pos), 0f, "warmth with " + reason);
            }
        }
        helper.succeed();
    }

    private static void switchOff(AirSession session, String reason) {
        switch (reason) {
            case "setting" -> session.override(DunstConfig.SMOKE, false);
            case "pollution mod" -> AirRules.setOtherMod(true);
            default -> {
                setSeasonMods(List.of("sereneseasons"));
                session.later(() -> setSeasonMods(List.of()));
            }
        }
    }

    private static void setSeasonMods(List<String> ids) {
        try {
            Method method = Class.forName("io.github.astraljaeger.raureif.kern.platform.OtherSeasonMods")
                    .getDeclaredMethod("setInstalled", List.class);
            method.setAccessible(true);
            method.invoke(null, ids);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    @GameTest(template = TEMPLATE, batch = AirSession.BATCH)
    public static void noSmokeWithoutASky(GameTestHelper helper) {
        for (var dimension : List.of(Level.NETHER, Level.END)) {
            var level = helper.getLevel().getServer().getLevel(dimension);
            helper.assertFalse(AirRules.hasAir(level), dimension.location() + " has no smoke");
        }
        helper.assertTrue(AirRules.hasAir(helper.getLevel()), "the overworld has");
        helper.succeed();
    }

    // Other mods

    @GameTest(template = TEMPLATE, batch = AirSession.BATCH)
    public static void otherModsAddAndFilter(GameTestHelper helper) {
        try (AirSession session = new AirSession(helper);
                Log log = new Log(Filters.class)) {
            BlockPos pos = session.at(3, 0, 3);
            helper.assertTrue(AirApi.get().emit(session.level, pos, 50), "added");
            helper.assertValueEqual(AirApi.get().smoke(session.level, session.chunk), 50f, "smoke");
            helper.assertValueEqual(AirApi.get().quality(session.level, session.chunk), AirQuality.HAZE, "air");
            for (float wrong : new float[] {-1, Float.NaN, Float.POSITIVE_INFINITY}) {
                try {
                    AirApi.get().emit(session.level, pos, wrong);
                    helper.fail("accepted " + wrong);
                } catch (IllegalArgumentException expected) {
                    helper.assertValueEqual(session.smoke(), 50.0, "unchanged");
                }
            }
            session.furnaces(session.at(0, 0, 0), 10);
            Map<Float, Double> expected = Map.of(0.5f, 5.0, 0f, 0.0, -3f, 0.0, 4f, 10.0, Float.NaN, 0.0);
            expected.forEach((filter, smoke) -> {
                TestConditions.filter = filter;
                assertClose(helper, Burning.smoke(session.level, session.chunk(), AirRules.INSTANCE.filters), smoke, EXACT, "filter " + filter);
            });
            TestConditions.filter = 0;
            helper.assertFalse(AirApi.get().emit(session.level, pos, 5), "nothing gets through");
            // A broken one is ignored.
            TestConditions.filter = 1;
            TestConditions.filterFails = true;
            TestConditions.asked = 0;
            for (int i = 0; i < 3; i++) {
                assertClose(helper, Burning.smoke(session.level, session.chunk(), AirRules.INSTANCE.filters), 10, EXACT, "with a broken filter");
            }
            helper.assertValueEqual(TestConditions.asked, 1, "asked once");
            helper.assertValueEqual(log.lines.size(), 1, "messages");
        }
        // Small amounts count together. What is too little at the end of a minute disappears.
        try (AirSession session = new AirSession(helper)) {
            for (int i = 0; i < 20; i++) {
                helper.assertTrue(AirApi.get().emit(session.level, session.at(3, 0, 3), 0.1f), "added");
            }
            assertClose(helper, session.smoke(), 2, 0.001, "smoke of a small machine");
            session.minutes(1);
            helper.assertTrue(session.smoke() > 1, "after a minute: " + session.smoke());
            session.minutes(10);
            helper.assertValueEqual(session.smoke(), 0.0, "gone at some point");
            // Also if a neighbour has its turn in between.
            AirApi.get().emit(session.level, session.at(3, 0, 3), 0.3f);
            session.setSmoke(session.chunk(1, 0), 2);
            AirRules.INSTANCE.turn(session.level, session.chunk(1, 0), false);
            helper.assertTrue(session.smoke() >= 0.3, "after the turn of a neighbour: " + session.smoke());
        }
        helper.succeed();
    }

    /** Players must not be able to wear out a filter by asking. */
    @GameTest(template = TEMPLATE, batch = AirSession.BATCH)
    public static void theCommandDoesNotAskFilters(GameTestHelper helper) {
        try (AirSession session = new AirSession(helper)) {
            session.furnaces(session.at(0, 0, 0), 10);
            TestConditions.filter = 0.5f;
            session.minutes(1);
            int counted = TestConditions.counted;
            helper.assertTrue(counted > 0, "the test needs a filter that is asked");
            helper.assertTrue(session.report(session.at(8, 0, 8)).contains("burning.unfiltered[10, 10]"), "with filters");
            helper.assertValueEqual(TestConditions.counted, counted, "questions to filters");
            Filters filters = AirRules.INSTANCE.filters;
            session.later(() -> AirRules.INSTANCE.filters = filters);
            AirRules.INSTANCE.filters = new Filters();
            helper.assertTrue(session.report(session.at(8, 0, 8)).contains("burning[10, 10]"), "without filters");
        }
        helper.succeed();
    }

    /** Without the mod, nothing in a world would be missing: there are no blocks, items, entities or anything else of it. */
    @GameTest(template = TEMPLATE, batch = AirSession.BATCH)
    public static void leavesAnOrdinaryWorld(GameTestHelper helper) {
        TreeSet<String> ours = new TreeSet<>();
        BuiltInRegistries.REGISTRY.forEach(registry -> registry.keySet().stream()
                .filter(id -> id.getNamespace().equals(DunstMod.ID))
                .forEach(id -> ours.add(registry.key().location().getPath() + " " + id.getPath())));
        helper.assertValueEqual(
                ours,
                new TreeSet<>(List.of(
                        "attachment_types air", "attachment_types loaded_chunks", "trigger_type acid_rain", "trigger_type air_cleared")),
                "in all registries");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = AirSession.BATCH)
    public static void eventsTellOfNewStages(GameTestHelper helper) {
        try (AirSession session = new AirSession(helper)) {
            List<String> events = new ArrayList<>();
            session.listen(AirQualityChangedEvent.class, event -> {
                if (event.getChunk().equals(session.chunk) && event.getLevel() == session.level) {
                    events.add(event.getBefore() + " " + event.getNow());
                }
            });
            session.setSmoke(39);
            session.setSmoke(41);
            session.setSmoke(38); // too close to the limit for a change
            session.setSmoke(41);
            session.setSmoke(400);
            session.setSmoke(130);
            session.setSmoke(0);
            helper.assertValueEqual(
                    events,
                    List.of("CLEAR HAZE", "HAZE HEAVY_SMOG", "HEAVY_SMOG SMOG", "SMOG CLEAR"),
                    "events");
            helper.assertFalse(session.chunk().hasData(ChunkAir.TYPE), "clean air needs no data");
        }
        helper.succeed();
    }

    /** The game writes a chunk that has changed. A plant that always gives off the same must not cause that each minute. */
    @GameTest(template = TEMPLATE, batch = AirSession.BATCH)
    public static void steadySmokeIsNotSavedEachMinute(GameTestHelper helper) {
        try (AirSession session = new AirSession(helper)) {
            session.override(DunstConfig.FOREST, 1.0);
            session.furnaces(session.at(0, 0, 0), 60);
            session.minutes(500);
            // From here on in the order of the server, which is the same in each minute.
            for (int i = 0; i < 40; i++) {
                round(session);
            }
            int saved = 0;
            for (int i = 0; i < 30; i++) {
                session.chunk().setUnsaved(false);
                round(session);
                saved += session.chunk().isUnsaved() ? 1 : 0;
            }
            helper.assertTrue(saved >= 2 && saved <= 4, "times in 30 minutes: " + saved);
            // But always when it is unloaded, or the time since then would be counted twice.
            session.chunk().setUnsaved(false);
            LoadedChunks.onStopping(new ServerStoppingEvent(session.server));
            helper.assertTrue(session.chunk().isUnsaved(), "when the server stops");
        }
        try (AirSession session = new AirSession(helper)) {
            session.set(session.at(3, 0, 3), AirSession.lit(Blocks.CAMPFIRE));
            session.chunk().setUnsaved(false);
            session.minutes(5);
            helper.assertFalse(session.chunk().isUnsaved(), "a campfire is not worth any data");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = AirSession.BATCH)
    public static void turnsAreSpreadOverTheMinute(GameTestHelper helper) {
        int[] turns = new int[LoadedChunks.TICKS_PER_ROUND];
        for (ChunkPos pos : ChunkPos.rangeClosed(new ChunkPos(-500, 900), 60).toList()) {
            turns[LoadedChunks.turnOf(pos)]++;
        }
        int most = Arrays.stream(turns).max().orElseThrow();
        helper.assertTrue(most < 40, "chunks in one tick, with 12 on average: " + most);
        helper.succeed();
    }

    static void assertClose(GameTestHelper helper, double value, double expected, double most, String what) {
        helper.assertTrue(Math.abs(value - expected) <= most, what + ": expected " + expected + ", but was " + value);
    }

    /** What a class logs. */
    static final class Log extends AbstractAppender implements AutoCloseable {
        final List<String> lines = new ArrayList<>();
        private final Logger logger;

        Log(Class<?> source) {
            this(source.getName());
        }

        Log(String name) {
            super("raureif-dunst-test", null, null, true, Property.EMPTY_ARRAY);
            logger = (Logger) LogManager.getLogger(name);
            start();
            logger.addAppender(this);
        }

        @Override
        public void append(LogEvent event) {
            lines.add(event.getMessage().getFormattedMessage());
        }

        @Override
        public void close() {
            logger.removeAppender(this);
            stop();
        }
    }
}
