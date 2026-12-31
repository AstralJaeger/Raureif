package io.github.astraljaeger.raureif.wetter.platform;

import com.mojang.authlib.GameProfile;
import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.netty.channel.embedded.EmbeddedChannel;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.commands.FillBiomeCommand;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ThreadedLevelLightEngine;
import net.minecraft.server.level.TicketType;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.PlayerChunkSender;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.ChatVisiblity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ChunkDataEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.ChunkWatchEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;

/**
 * Loads, saves and sends real chunks, over many ticks. Each test has a batch of its own, because it changes the date for
 * all of them, and uses chunks far away from everything else.
 */
@GameTestHolder(WetterMod.ID)
@PrefixGameTestTemplate(false)
public final class ChunkSendingGameTests {
    private static final String TEMPLATE = "empty";
    private static final long DAY = 24_000;

    /** With 36 days per season, counted from 0. The middle of winter in the second year, and of the summer after it. */
    private static final int WINTER = 144 + 126;

    private static final int SUMMER = 2 * 144 + 54;

    /**
     * Milliseconds. The test server does not wait between its ticks, but other threads need real time to load chunks and
     * to calculate light.
     */
    private static final long SHORTEST_TICK = 3;

    /**
     * As on a real server. A step that takes longer than two seconds goes on like this, so the limit of the framework, which
     * counts ticks, is more than ten minutes. {@link Session} ends a test much earlier if nothing moves on any more.
     */
    private static final long USUAL_TICK = 50;

    private ChunkSendingGameTests() {}

    /**
     * The acceptance test of the spec, with real files: a chunk that was unloaded in winter and is loaded in summer has no
     * snow left. The player gets it like that.
     */
    @GameTest(template = TEMPLATE, batch = "chunks_1", timeoutTicks = 20_000)
    public static void unloadedInWinterAndLoadedInSummer(GameTestHelper helper) {
        Session session = new Session(helper, 1);
        ChunkPos center = session.center;
        BlockPos ground = new BlockPos(center.getMinBlockX(), 0, center.getMinBlockZ());
        BlockPos[] chest = new BlockPos[1];
        BlockPos[] pond = new BlockPos[1];
        CompoundTag[] content = new CompoundTag[1];
        session.setDay(WINTER);
        session.load(session.center);
        session.then("chunks are loaded", () -> session.isLoaded(session.center))
                .run(() -> {
                    session.setBiome(Biomes.PLAINS);
                    int y = session.level.getHeight(Heightmap.Types.MOTION_BLOCKING, ground.getX(), ground.getZ());
                    chest[0] = ground.offset(5, y, 5);
                    pond[0] = ground.offset(9, y - 1, 9);
                    session.set(chest[0], Blocks.CHEST.defaultBlockState());
                    ((ChestBlockEntity) session.level.getBlockEntity(chest[0]))
                            .setItem(7, new ItemStack(Items.DIAMOND, 11));
                    session.set(pond[0], Blocks.WATER.defaultBlockState());
                    content[0] = session.data(chest[0]);
                    // As if the game had given it a turn.
                    session.forgetTime(center);
                    GroundTurn.onTurn(session.level, ground);
                })
                .then("winter has come", () -> !session.isWaiting(center))
                .run(() -> {
                    int white = session.count(center, Blocks.SNOW);
                    helper.assertTrue(white >= 230, "white columns in winter: " + white);
                    session.assertBlock(pond[0], Blocks.ICE);
                    session.unload(center);
                })
                .then("chunks are unloaded and saved", () -> session.isGone(center))
                .run(() -> {
                    session.read.clear();
                    session.setDay(SUMMER);
                    // As on a real server. Otherwise the 40 ticks are over before the files are read.
                    session.tickLength = USUAL_TICK;
                    session.join(center);
                })
                .then("the player has it", () -> session.sent.containsKey(center.toLong()))
                .run(() -> {
                    helper.assertTrue(session.read.contains(center), "must come from the file");
                    session.tickLength = SHORTEST_TICK;
                    helper.assertValueEqual(session.sent.get(center.toLong()), 0, "snow and ice when it was sent");
                    helper.assertValueEqual(session.count(center, Blocks.SNOW), 0, "snow");
                    helper.assertValueEqual(session.count(center, Blocks.ICE), 0, "ice");
                    session.assertBlock(pond[0], Blocks.WATER);
                    helper.assertValueEqual(session.data(chest[0]), content[0], "chest");
                    helper.assertFalse(
                            session.level.getChunk(center.x, center.z).hasData(FrozenWater.TYPE), "nothing is frozen");
                    session.set(chest[0], Blocks.AIR.defaultBlockState());
                    session.set(pond[0], Blocks.GRASS_BLOCK.defaultBlockState());
                })
                .start();
    }

    /** Whatever players do, they get every chunk around them, and none that is out of date. */
    @GameTest(template = TEMPLATE, batch = "chunks_2", timeoutTicks = 20_000)
    public static void everyPlayerGetsEveryChunk(GameTestHelper helper) {
        Session session = new Session(helper, 2);
        ChunkPos center = session.center;
        int[] viewDistance = new int[1];
        session.setDay(WINTER);
        // The test server never comes to an end if chunks are unloaded that are still being generated. So these stay.
        ChunkPos near = new ChunkPos(center.x + 40, center.z);
        session.load(center);
        session.load(near);
        session.then("chunks are loaded", () -> session.isLoaded(center) && session.isLoaded(near))
                .run(() -> session.join(center))
                .then("chunks after joining", session::hasEverything)
                .run(() -> session.teleport(near))
                .then("chunks after teleporting", session::hasEverything)
                .run(() -> {
                    // Away and back before it has got anything.
                    session.teleport(near);
                    session.teleport(new ChunkPos(center.x + 2, center.z));
                })
                .then("chunks after going back and forth", session::hasEverything)
                .run(session::respawn)
                .then("chunks after respawning", session::hasEverything)
                .run(() -> session.travel(Level.END, center))
                .then("chunks in the End", session::hasEverything)
                .run(() -> session.travel(Level.OVERWORLD, near))
                .then("chunks after coming back", session::hasEverything)
                .run(() -> {
                    session.load(near, 9);
                    viewDistance[0] = session.server.getPlayerList().getViewDistance();
                    session.restore.push(() -> session.level.getChunkSource().setViewDistance(viewDistance[0]));
                    session.level.getChunkSource().setViewDistance(5);
                    session.requestViewDistance(5);
                })
                .then("chunks with a larger view distance", () -> session.hasEverything() && session.viewSize() > 100)
                .run(() -> session.requestViewDistance(2))
                .then("chunks with a smaller view distance", () -> session.hasEverything() && session.viewSize() < 100)
                .run(() -> {
                    // Leaves while its chunks wait, and somebody else comes to the same place.
                    session.teleport(center);
                    session.leave();
                    session.join(center);
                })
                .then("chunks of the next player", session::hasEverything)
                .run(() -> helper.assertValueEqual(session.sentTooEarly, 0, "chunks that were sent too early"))
                .start();
    }

    /** Whatever goes wrong, a chunk only waits for a limited time. Then it is sent as it is. */
    @GameTest(template = TEMPLATE, batch = "chunks_3", timeoutTicks = 20_000)
    public static void waitingHasALimit(GameTestHelper helper) {
        Session session = new Session(helper, 3);
        AtomicLong clock = new AtomicLong();
        // These never do any work, because nobody calls their tick.
        CatchUp byTicks =
                new CatchUp(ClimateApi.get(), SnowLayers.INSTANCE, WaterIce.INSTANCE, () -> 0);
        CatchUp byTime = new CatchUp(ClimateApi.get(), SnowLayers.INSTANCE, WaterIce.INSTANCE, clock::get);
        int[] start = new int[1];
        session.load(session.center);
        session.then("chunks are loaded", () -> session.isLoaded(session.center))
                .run(() -> {
                    LevelChunk chunk = session.level.getChunk(session.center.x, session.center.z);
                    helper.assertFalse(byTicks.holdsBack(chunk), "nobody has asked for it yet");
                    session.forgetTime(session.center);
                    ChunkWatchEvent.Watch event = new ChunkWatchEvent.Watch(null, chunk, session.level);
                    byTicks.onWatch(event);
                    byTime.onWatch(event);
                    start[0] = session.server.getTickCount();
                    helper.assertTrue(byTicks.holdsBack(chunk) && byTime.holdsBack(chunk), "must wait at first");
                    clock.set(CatchUp.LONGEST_WAIT_NANOS - 1);
                    helper.assertTrue(byTime.holdsBack(chunk), "must wait just before the limit");
                    clock.set(CatchUp.LONGEST_WAIT_NANOS);
                    helper.assertFalse(byTime.holdsBack(chunk), "must not wait after two seconds");
                    byTicks.onWatch(event);
                    session.override(WetterConfig.SNOW, false);
                    helper.assertFalse(byTicks.holdsBack(chunk), "must not wait while switched off");
                    session.override(WetterConfig.SNOW, true);
                })
                .then("40 ticks are over", () -> {
                    LevelChunk chunk = session.level.getChunk(session.center.x, session.center.z);
                    int waited = session.server.getTickCount() - start[0];
                    // Asking again must not start the time anew.
                    byTicks.onWatch(new ChunkWatchEvent.Watch(null, chunk, session.level));
                    helper.assertValueEqual(
                            byTicks.holdsBack(chunk), waited < CatchUp.LONGEST_WAIT, "waits after " + waited + " ticks");
                    return waited > CatchUp.LONGEST_WAIT + 2;
                })
                .start();
    }

    /** The game itself must ask for a chunk again that had to wait. */
    @GameTest(template = TEMPLATE, batch = "chunks_4", timeoutTicks = 20_000)
    public static void chunkThatWaitsIsNotLost(GameTestHelper helper) {
        Session session = new Session(helper, 4);
        session.setDay(WINTER);
        session.load(session.center);
        session.then("chunks are loaded", () -> session.isLoaded(session.center))
                .run(() -> {
                    helper.assertTrue(SendingMixinPlugin.isApplied(), "the mixin must be in place");
                    session.forgetTime(session.center);
                    LevelChunk chunk = session.level.getChunk(session.center.x, session.center.z);
                    CatchUp.INSTANCE.onWatch(new ChunkWatchEvent.Watch(null, chunk, session.level));
                    session.join(session.center);
                    PlayerChunkSender sender = new PlayerChunkSender(true);
                    sender.markChunkPendingToSend(chunk);
                    int before = session.sentCount;
                    sender.sendNextChunks(session.connection.player);
                    helper.assertValueEqual(session.sentCount, before, "chunks sent while it waits");
                    helper.assertTrue(sender.isPending(session.center.toLong()), "must still be on the list");
                    session.override(WetterConfig.SNOW, false);
                    sender.sendNextChunks(session.connection.player);
                    helper.assertValueEqual(session.sentCount, before + 1, "chunks sent when nothing has to wait");
                    helper.assertFalse(sender.isPending(session.center.toLong()), "must be off the list");
                    session.override(WetterConfig.SNOW, true);
                })
                .start();
    }

    /** Also chunks that are loaded all the time follow a command that changes the date. */
    @GameTest(template = TEMPLATE, batch = "chunks_5", timeoutTicks = 20_000)
    public static void newDateChangesLoadedChunks(GameTestHelper helper) {
        Session session = new Session(helper, 5);
        ChunkPos center = session.center;
        session.setDay(SUMMER);
        session.join(center);
        session.then("chunks in summer", session::hasEverything)
                .run(() -> {
                    helper.assertValueEqual(session.count(center, Blocks.SNOW), 0, "snow in summer");
                    session.setDay(WINTER); // back in time
                })
                .then("winter after the command", () -> session.count(center, Blocks.SNOW) > 230)
                .run(() -> session.setDay(SUMMER))
                .then("summer after the command", () -> session.count(center, Blocks.SNOW) == 0)
                .start();
    }

    /** Players see chunks that are too far away to get turns. */
    @GameTest(template = TEMPLATE, batch = "chunks_6", timeoutTicks = 20_000)
    public static void distantChunksFollowSlowly(GameTestHelper helper) {
        Session session = new Session(helper, 6);
        CatchUp own = new CatchUp(ClimateApi.get(), SnowLayers.INSTANCE, WaterIce.INSTANCE, System::nanoTime);
        LevelChunk[] chunk = new LevelChunk[1];
        int[] ticks = new int[1];
        int[] updates = new int[1];
        // The chunk also gets turns, so its time is set back before each look.
        Function<Integer, BooleanSupplier> lookAround = age -> () -> {
            GroundTime time = chunk[0].getData(GroundTime.TYPE);
            long old = ClimateApi.get().calendarTime(session.level) - age;
            time.ground = old;
            time.streams = old;
            own.tick(session.level, true);
            updates[0] += time.ground == old ? 0 : 1;
            return ++ticks[0] % 25 == 0;
        };
        session.setDay(WINTER);
        session.join(session.center);
        session.then("chunks", session::hasEverything)
                .run(() -> chunk[0] = session.level.getChunk(session.center.x, session.center.z))
                .then("a look around", lookAround.apply(CatchUp.DISTANT))
                .run(() -> helper.assertValueEqual(updates[0], 0, "updates before five minutes"))
                .then("another look around", lookAround.apply(CatchUp.DISTANT + 300))
                .run(() -> helper.assertTrue(
                        updates[0] >= 1 && updates[0] <= 2, "updates after five minutes in 25 ticks: " + updates[0]))
                .run(() -> {
                    // If its snow has just changed, players rightly wait for its light. That is not what this is about.
                    BlockPos middle = session.center.getMiddleBlockPosition(0);
                    TestChunks.waitForLight(helper, middle, middle);
                    helper.assertFalse(own.holdsBack(chunk[0]), "nothing must be left of the look around");
                    // Only a stream still waits, as after a restart. It is looked at as soon as somebody comes.
                    GroundTime time = chunk[0].getData(GroundTime.TYPE);
                    time.live(ClimateApi.get().calendarTime(session.level));
                    time.streamsWait = true;
                    own.onWatch(new ChunkWatchEvent.Watch(session.connection.player, chunk[0], session.level));
                    helper.assertFalse(own.holdsBack(chunk[0]), "nobody has to wait for a stream");
                    own.tick(session.level, true);
                    helper.assertFalse(time.streamsWait, "there is no stream any more");
                })
                .start();
    }

    /** A chunk with a waiting stream is asked by its neighbour first, before anybody has looked at its snow. */
    @GameTest(template = TEMPLATE, batch = "chunks_10", timeoutTicks = 20_000)
    public static void neighbourDoesNotHideOldSnow(GameTestHelper helper) {
        Session session = new Session(helper, 10);
        ChunkPos center = session.center;
        CatchUp own = new CatchUp(ClimateApi.get(), SnowLayers.INSTANCE, WaterIce.INSTANCE, () -> 0);
        session.setDay(SUMMER);
        session.join(center);
        session.then("chunks", session::hasEverything)
                .then("no look around", () -> !session.isLookAround())
                .run(() -> {
                    own.tick(session.level, true);
                    LevelChunk chunk = session.level.getChunk(center.x, center.z);
                    for (int x = 0; x < 16; x++) {
                        for (int z = 0; z < 16; z++) {
                            int top = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
                            session.set(center.getBlockAt(x, top + 1, z), Blocks.SNOW.defaultBlockState());
                        }
                    }
                    helper.assertValueEqual(session.count(center, Blocks.SNOW), 256, "snow before");
                    GroundTime time = chunk.getData(GroundTime.TYPE);
                    time.ground -= 72 * DAY;
                    time.streams = time.ground;
                    time.streamsWait = true;
                    session.forgetTime(new ChunkPos(center.x + 1, center.z));
                    own.onWatch(new ChunkWatchEvent.Watch(
                            session.connection.player,
                            session.level.getChunk(center.x + 1, center.z),
                            session.level));
                    CountDownLatch end = session.stopLight();
                    try {
                        own.tick(session.level, true);
                        helper.assertValueEqual(session.count(center, Blocks.SNOW), 0, "snow afterwards");
                        helper.assertFalse(time.streamsWait, "there is no stream");
                        helper.assertTrue(own.holdsBack(chunk), "must wait for its light");
                    } finally {
                        end.countDown();
                    }
                })
                .start();
    }

    /** A chunk still waits for its light if its stream goes on after its snow has changed. */
    @GameTest(template = TEMPLATE, batch = "chunks_11", timeoutTicks = 20_000)
    public static void streamDoesNotEndTheWaitForLight(GameTestHelper helper) {
        Session session = new Session(helper, 11);
        ChunkPos center = session.center;
        ChunkPos east = new ChunkPos(center.x + 1, center.z);
        CatchUp own = new CatchUp(ClimateApi.get(), SnowLayers.INSTANCE, WaterIce.INSTANCE, () -> 0);
        session.setDay(WINTER);
        session.load(center);
        session.then("chunks are loaded", () -> session.isLoaded(center))
                .run(() -> {
                    session.setBiome(Biomes.SNOWY_PLAINS);
                    session.join(center);
                })
                .then("chunks", session::hasEverything)
                .run(() -> {
                    // The spring is in the east. The center comes first, because the player is there.
                    // The world stays for the next run, so the height is that of a corner, and nothing is left behind.
                    int y = session.level.getHeight(
                            Heightmap.Types.MOTION_BLOCKING, center.getMinBlockX(), center.getMinBlockZ());
                    BlockPos border = center.getBlockAt(15, y, 8);
                    Runnable clear = () -> BlockPos.betweenClosed(border.offset(-5, 0, -4), border.offset(5, 15, 4))
                            .forEach(pos -> session.set(pos, Blocks.AIR.defaultBlockState()));
                    session.restore.push(clear);
                    clear.run();
                    BlockState water = Blocks.WATER.defaultBlockState();
                    session.set(border.east(), water);
                    session.set(border, water.setValue(LiquidBlock.LEVEL, 1));
                    session.set(border.west(), water.setValue(LiquidBlock.LEVEL, 2));
                    for (ChunkPos pos : List.of(center, east)) {
                        session.forgetTime(pos);
                        own.onWatch(new ChunkWatchEvent.Watch(
                                session.connection.player, session.level.getChunk(pos.x, pos.z), session.level));
                    }
                    CountDownLatch end = session.stopLight();
                    try {
                        own.tick(session.level, true);
                        session.assertBlock(border.east(), Blocks.ICE);
                        session.assertBlock(border, Blocks.PACKED_ICE);
                        session.assertBlock(border.west(), Blocks.PACKED_ICE);
                        helper.assertTrue(
                                own.holdsBack(session.level.getChunk(center.x, center.z)), "must wait for its light");
                    } finally {
                        end.countDown();
                    }
                })
                .then("light is done", () -> !own.holdsBack(session.level.getChunk(center.x, center.z)))
                .start();
    }

    /** The beginning of a stream comes last, two chunks away from its end. Nobody has looked at that chunk before. */
    @GameTest(template = TEMPLATE, batch = "chunks_12", timeoutTicks = 20_000)
    public static void streamWaitsForItsBeginningFarAway(GameTestHelper helper) {
        Session session = new Session(helper, 12);
        ChunkPos center = session.center;
        ChunkPos east = new ChunkPos(center.x + 1, center.z);
        ChunkPos corner = new ChunkPos(center.x + 1, center.z + 1);
        CatchUp own = new CatchUp(ClimateApi.get(), SnowLayers.INSTANCE, WaterIce.INSTANCE, () -> 0);
        session.setDay(WINTER);
        session.load(center);
        session.then("chunks are loaded", () -> session.isLoaded(center))
                .run(() -> {
                    session.setBiome(Biomes.SNOWY_PLAINS);
                    session.join(center);
                })
                .then("chunks", session::hasEverything)
                .then("no look around", () -> !session.isLookAround())
                .run(() -> {
                    int y = session.level.getHeight(
                            Heightmap.Types.MOTION_BLOCKING, center.getMinBlockX(), center.getMinBlockZ());
                    BlockPos last = center.getBlockAt(15, y, 15);
                    BlockPos middle = last.east();
                    BlockPos spring = middle.south();
                    Runnable clear = () -> BlockPos.betweenClosed(last.offset(-4, 0, -4), last.offset(5, 15, 5))
                            .forEach(pos -> session.set(pos, Blocks.AIR.defaultBlockState()));
                    session.restore.push(clear);
                    clear.run();
                    BlockState water = Blocks.WATER.defaultBlockState();
                    session.set(spring, water);
                    session.set(middle, water.setValue(LiquidBlock.LEVEL, 1));
                    session.set(last, water.setValue(LiquidBlock.LEVEL, 2));
                    for (ChunkPos pos : List.of(center, east, corner)) {
                        session.forgetTime(pos);
                    }
                    for (ChunkPos pos : List.of(center, east)) {
                        own.onWatch(session.watch(pos));
                    }
                    own.tick(session.level, true);
                    for (BlockPos pos : List.of(last, middle, spring)) {
                        session.assertBlock(pos, Blocks.WATER);
                    }
                    for (ChunkPos pos : List.of(center, east)) {
                        GroundTime time = session.level.getChunk(pos.x, pos.z).getData(GroundTime.TYPE);
                        helper.assertTrue(time.streamsWait, "stream must wait in " + pos);
                        helper.assertTrue(time.rest == null, "nothing to remember in " + pos);
                    }
                    own.onWatch(session.watch(corner));
                    own.tick(session.level, true);
                    session.assertBlock(spring, Blocks.ICE);
                    session.assertBlock(middle, Blocks.PACKED_ICE);
                    session.assertBlock(last, Blocks.PACKED_ICE);
                })
                .start();
    }

    /** The nearest chunks first, and only as many as there is time for. */
    @GameTest(template = TEMPLATE, batch = "chunks_7", timeoutTicks = 20_000)
    public static void nearestChunksComeFirst(GameTestHelper helper) {
        Session session = new Session(helper, 7);
        AtomicLong clock = new AtomicLong();
        // Every look at the clock takes a tenth of a millisecond.
        CatchUp slow = new CatchUp(
                ClimateApi.get(), SnowLayers.INSTANCE, WaterIce.INSTANCE, () -> clock.addAndGet(100_000));
        List<ChunkPos> view = new ArrayList<>();
        session.setDay(WINTER);
        session.join(session.center);
        session.then("chunks", session::hasEverything)
                .run(() -> {
                    session.connection.player.getChunkTrackingView().forEach(view::add);
                    view.forEach(session::forgetTime);
                    for (ChunkPos pos : view) {
                        slow.onWatch(new ChunkWatchEvent.Watch(
                                session.connection.player, session.level.getChunk(pos.x, pos.z), session.level));
                    }
                    slow.tick(session.level, false);
                    List<ChunkPos> done = view.stream()
                            .filter(pos -> session.level.getChunk(pos.x, pos.z).hasData(GroundTime.TYPE))
                            .toList();
                    helper.assertTrue(
                            !done.isEmpty() && done.size() <= 20 && done.size() < view.size(),
                            "chunks in 2 milliseconds: " + done.size() + " of " + view.size());
                    int furthest = done.stream()
                            .mapToInt(session.center::distanceSquared)
                            .max()
                            .orElseThrow();
                    int nearest = view.stream()
                            .filter(pos -> !done.contains(pos))
                            .mapToInt(session.center::distanceSquared)
                            .min()
                            .orElseThrow();
                    helper.assertTrue(furthest <= nearest, "a far chunk was first: " + furthest + ", " + nearest);
                })
                .then("the rest", () -> {
                    slow.tick(session.level, false);
                    return view.stream()
                            .allMatch(pos -> session.level.getChunk(pos.x, pos.z).hasData(GroundTime.TYPE));
                })
                .start();
    }

    /**
     * If a chunk takes much longer than there is time for, the next ticks do nothing. But it always goes on, even if other
     * dimensions use up everything in each tick.
     */
    @GameTest(template = TEMPLATE, batch = "chunks_13", timeoutTicks = 20_000)
    public static void slowChunksAreSpreadOverManyTicks(GameTestHelper helper) {
        Session session = new Session(helper, 13);
        session.setDay(WINTER);
        session.join(session.center);
        session.then("chunks", session::hasEverything)
                .run(() -> {
                    List<Integer> done = chunksInSlowTicks(session, false, false);
                    helper.assertValueEqual(done.get(0), 1, "chunks in the first tick");
                    for (int i = 1; i < done.size(); i++) {
                        helper.assertTrue(done.get(i) - done.get(i - 1) <= 1, "chunks in a single tick: " + done);
                    }
                    // It takes 5 to 20 ticks to save what a chunk has taken too long, depending on how slow the server is.
                    helper.assertTrue(done.getLast() >= 5 && done.getLast() <= 21, "chunks in 100 ticks: " + done);

                    List<Integer> withoutTime = chunksInSlowTicks(session, true, false);
                    helper.assertValueEqual(
                            withoutTime.getLast(), 100 / CatchUp.LONGEST_REST, "chunks without any time: " + withoutTime);

                    List<Integer> withPlayer = chunksInSlowTicks(session, true, true);
                    for (int i = 0; i < 20; i++) {
                        helper.assertValueEqual(withPlayer.get(i), i + 1, "chunks that a player waits for: " + withPlayer);
                    }
                })
                .start();
    }

    /** Also if all chunks in view are too old at the same time, again and again, and nobody moves. */
    @GameTest(template = TEMPLATE, batch = "chunks_15", timeoutTicks = 20_000)
    public static void everyChangeOfTheDateReachesDistantChunks(GameTestHelper helper) {
        Session session = new Session(helper, 15);
        CatchUp own = new CatchUp(ClimateApi.get(), SnowLayers.INSTANCE, WaterIce.INSTANCE, () -> 0);
        session.setDay(WINTER);
        session.join(session.center);
        session.then("chunks", session::hasEverything)
                .run(() -> {
                    List<ChunkPos> view = new ArrayList<>();
                    session.connection.player.getChunkTrackingView().forEach(view::add);
                    view.forEach(session::forgetTime);
                    assertUpToDate(session, own, view, "without any time");
                    for (int day : new int[] {WINTER + 1, WINTER + 2, WINTER, SUMMER, SUMMER + 1}) {
                        session.setDay(day);
                        assertUpToDate(session, own, view, "on day " + day);
                    }
                    // One comes into view that is not too old yet, but will be long before all others.
                    ChunkPos late = view.getFirst();
                    GroundTime time = session.level.getChunk(late.x, late.z).getData(GroundTime.TYPE);
                    time.ground -= CatchUp.SHORTEST / 2;
                    own.onWatch(session.watch(late));
                    time.ground -= CatchUp.DISTANT;
                    assertUpToDate(session, own, view, "after another one has come into view");
                })
                .start();
    }

    private static void assertUpToDate(Session session, CatchUp catchUp, List<ChunkPos> view, String when) {
        List<Integer> old = oldInTicks(session, catchUp, view, 2 * CatchUp.LOOK_AROUND);
        session.helper.assertValueEqual(old.getLast(), 0, "old chunks of " + view.size() + " " + when);
    }

    /**
     * How many chunks are too old at first and after each tick. All in one tick of the game, so that only looks find them,
     * and neither turns nor the game itself.
     */
    private static List<Integer> oldInTicks(Session session, CatchUp catchUp, List<ChunkPos> view, int ticks) {
        List<Integer> old = new ArrayList<>();
        old.add(countOld(session, view));
        int now = session.server.getTickCount();
        String times = "aggregatedTickTimesNanos";
        long time = ObfuscationReflectionHelper.getPrivateValue(MinecraftServer.class, session.server, times);
        try {
            // Or a slow computer would have less time for this.
            ObfuscationReflectionHelper.setPrivateValue(MinecraftServer.class, session.server, 0L, times);
            for (int i = 0; i < ticks; i++) {
                ObfuscationReflectionHelper.setPrivateValue(MinecraftServer.class, session.server, now + i, "tickCount");
                catchUp.tick(session.level, true);
                old.add(countOld(session, view));
            }
        } finally {
            ObfuscationReflectionHelper.setPrivateValue(MinecraftServer.class, session.server, time, times);
            ObfuscationReflectionHelper.setPrivateValue(MinecraftServer.class, session.server, now, "tickCount");
        }
        return old;
    }

    private static int countOld(Session session, List<ChunkPos> view) {
        long today = ClimateApi.get().calendarTime(session.level);
        int era = WeatherLogData.of(session.level.getDataStorage()).log().era();
        return (int) view.stream()
                .map(pos -> session.level.getChunk(pos.x, pos.z).getExistingDataOrNull(GroundTime.TYPE))
                .filter(ground -> ground == null || ground.isStale(today, era, CatchUp.SHORTEST))
                .count();
    }

    /** What nobody waits for must not make a tick long. Everything after a new date still comes as fast as possible. */
    @GameTest(template = TEMPLATE, batch = "chunks_16", timeoutTicks = 20_000)
    public static void routineWorkIsSpreadOverMoreTicks(GameTestHelper helper) {
        Session session = new Session(helper, 16);
        AtomicLong clock = new AtomicLong();
        CatchUp own = new CatchUp(
                ClimateApi.get(), SnowLayers.INSTANCE, WaterIce.INSTANCE, () -> clock.addAndGet(CatchUp.ROUTINE));
        session.setDay(WINTER);
        session.join(session.center);
        session.then("chunks", session::hasEverything)
                .run(() -> {
                    List<ChunkPos> view = new ArrayList<>();
                    session.connection.player.getChunkTrackingView().forEach(view::add);
                    view.forEach(session::forgetTime);
                    int most = mostAtOnce(session, own, view);
                    helper.assertTrue(most > 4, "chunks in a tick without any time: " + most);

                    // It would not look again before their time is up, so it has to hear of another chunk first.
                    own.onWatch(session.watch(view.getLast()));
                    makeOlder(session, view, CatchUp.DISTANT + 400);
                    most = mostAtOnce(session, own, view);
                    helper.assertValueEqual(most, 1, "chunks in a tick when only their time is up");

                    // Somebody comes who sees one of them, after a look has found them all.
                    own.onWatch(session.watch(view.getLast()));
                    makeOlder(session, view, CatchUp.DISTANT + 400);
                    oldInTicks(session, own, view, CatchUp.LOOK_AROUND);
                    ChunkPos corner = view.getLast();
                    helper.assertValueEqual(
                            oldInTicks(session, own, List.of(corner), 1).getLast(), 1, "the farthest chunk must still wait");
                    own.onWatch(session.watch(corner));
                    helper.assertValueEqual(
                            oldInTicks(session, own, List.of(corner), 1).getLast(), 0, "but not if it comes into view");
                    helper.assertValueEqual(mostAtOnce(session, own, view), 1, "chunks in a tick after that");

                    own.onWatch(session.watch(view.getLast()));
                    makeOlder(session, view, 3 * CatchUp.DISTANT);
                    most = mostAtOnce(session, own, view);
                    helper.assertTrue(most > 4, "chunks in a tick after a new date: " + most);
                })
                .start();
    }

    private static void makeOlder(Session session, List<ChunkPos> view, int ticks) {
        for (ChunkPos pos : view) {
            GroundTime time = session.level.getChunk(pos.x, pos.z).getData(GroundTime.TYPE);
            time.ground -= ticks;
            time.streams = time.ground;
        }
    }

    /** The most chunks that are done in a single tick. After 100 of them, none may be left. */
    private static int mostAtOnce(Session session, CatchUp catchUp, List<ChunkPos> view) {
        List<Integer> old = oldInTicks(session, catchUp, view, 100);
        session.helper.assertValueEqual(old.getLast(), 0, "chunks that are still old, after " + old);
        int most = 0;
        int before = old.getFirst();
        for (int now : old) {
            most = Math.max(most, before - now);
            before = now;
        }
        return most;
    }

    /** Chunks that have to wait for a neighbour must not use up the only turn of a dimension that has no time left. */
    @GameTest(template = TEMPLATE, batch = "chunks_14", timeoutTicks = 20_000)
    public static void chunksThatAreNotReadyKeepNoOtherWaiting(GameTestHelper helper) {
        Session session = new Session(helper, 14);
        AtomicLong clock = new AtomicLong();
        CatchUp slow = new CatchUp(
                ClimateApi.get(), SnowLayers.INSTANCE, WaterIce.INSTANCE, () -> clock.addAndGet(10_000));
        session.setDay(WINTER);
        session.load(session.center);
        session.then("chunks are loaded", () -> session.isLoaded(session.center))
                .run(() -> {
                    List<ChunkPos> edge = ChunkPos.rangeClosed(session.center, Session.SEEN)
                            .filter(pos -> Math.abs(pos.x - session.center.x) == Session.SEEN
                                    || Math.abs(pos.z - session.center.z) == Session.SEEN)
                            .toList();
                    helper.assertTrue(
                            session.level.getChunkSource().getChunkNow(session.center.x + Session.SEEN + 1, session.center.z) == null,
                            "the test needs a neighbour that is not loaded");
                    session.forgetTime(session.center);
                    edge.forEach(session::forgetTime);
                    edge.forEach(pos -> slow.turn(session.level, session.level.getChunk(pos.x, pos.z)));
                    slow.turn(session.level, session.level.getChunk(session.center.x, session.center.z));
                    int now = session.server.getTickCount();
                    slow.timePerTick.share(now, 0, false, 1);
                    slow.timePerTick.use(60_000_000);
                    slow.tick(session.level, false);
                    helper.assertTrue(
                            session.level.getChunk(session.center.x, session.center.z).hasData(GroundTime.TYPE),
                            "the only chunk that is ready must have its turn");
                    helper.assertTrue(
                            edge.stream().noneMatch(pos -> session.level.getChunk(pos.x, pos.z).hasData(GroundTime.TYPE)),
                            "chunks at the edge must wait");
                })
                .start();
    }

    /**
     * How many chunks are up to date after each of 100 ticks. All at once, because the game itself brings the same chunks up
     * to date in its next tick.
     */
    private static List<Integer> chunksInSlowTicks(Session session, boolean othersUseAllTime, boolean playerWaits) {
        AtomicLong clock = new AtomicLong();
        // Every look at the clock takes 6 milliseconds, and there are 2 for each tick.
        CatchUp slow = new CatchUp(
                ClimateApi.get(), SnowLayers.INSTANCE, WaterIce.INSTANCE, () -> clock.addAndGet(6_000_000));
        List<ChunkPos> view = new ArrayList<>();
        session.connection.player.getChunkTrackingView().forEach(view::add);
        view.forEach(session::forgetTime);
        view.forEach(pos -> slow.onWatch(session.watch(pos)));
        List<Integer> done = new ArrayList<>();
        int now = session.server.getTickCount();
        try {
            for (int i = 0; i < 100; i++) {
                ObfuscationReflectionHelper.setPrivateValue(MinecraftServer.class, session.server, now + i, "tickCount");
                if (othersUseAllTime) {
                    slow.timePerTick.share(now + i, 0, false, 1);
                    slow.timePerTick.use(60_000_000);
                }
                if (playerWaits) {
                    view.forEach(pos -> slow.holdsBack(session.level.getChunk(pos.x, pos.z)));
                }
                slow.tick(session.level, false);
                done.add((int) view.stream()
                        .filter(pos -> session.level.getChunk(pos.x, pos.z).hasData(GroundTime.TYPE))
                        .count());
            }
        } finally {
            ObfuscationReflectionHelper.setPrivateValue(MinecraftServer.class, session.server, now, "tickCount");
        }
        return done;
    }

    @GameTest(template = TEMPLATE, batch = "chunks_8", timeoutTicks = 20_000)
    public static void switchedOffMeansNoWork(GameTestHelper helper) {
        Session session = new Session(helper, 8);
        session.setDay(WINTER);
        session.load(session.center);
        session.then("chunks are loaded", () -> session.isLoaded(session.center))
                .run(() -> {
                    LevelChunk chunk = session.level.getChunk(session.center.x, session.center.z);
                    session.override(WetterConfig.SNOW, false);
                    session.forgetTime(session.center);
                    int snow = session.count(session.center, Blocks.SNOW);
                    GroundTurn.onTurn(session.level, session.center.getMiddleBlockPosition(0));
                    CatchUp.INSTANCE.onWatch(new ChunkWatchEvent.Watch(null, chunk, session.level));
                    CatchUp.INSTANCE.tick(session.level, true);
                    helper.assertFalse(chunk.hasData(GroundTime.TYPE), "nothing must be stored");
                    helper.assertValueEqual(session.count(session.center, Blocks.SNOW), snow, "snow");
                    GroundTime time = new GroundTime();
                    time.live(5);
                    chunk.setData(GroundTime.TYPE, time);
                    GroundTurn.onTurn(session.level, session.center.getMiddleBlockPosition(0));
                    helper.assertValueEqual(chunk.getData(GroundTime.TYPE).ground, 5L, "stored time");
                    long recent = ClimateApi.get().calendarTime(session.level) - 10;
                    time.enter(recent, WeatherLogData.of(session.level.getDataStorage()).log().era());
                    time.live(recent);
                    GroundTurn.onTurn(session.level, session.center.getMiddleBlockPosition(0));
                    helper.assertValueEqual(time.ground, recent, "stored time that is still good");
                    session.override(WetterConfig.SNOW, true);

                    // Dimensions without seasons, and chunks that are not loaded.
                    ServerLevel nether = session.server.getLevel(Level.NETHER);
                    CatchUp.INSTANCE.tick(nether, true);
                    LevelChunk other = nether.getChunk(0, 0);
                    CatchUp.INSTANCE.onWatch(new ChunkWatchEvent.Watch(null, other, nether));
                    helper.assertFalse(CatchUp.INSTANCE.holdsBack(other), "in the Nether");
                    helper.assertFalse(other.hasData(GroundTime.TYPE), "stored in the Nether");
                    BlockPos far = session.center.getMiddleBlockPosition(0).offset(100_000, 0, 0);
                    GroundTurn.onTurn(session.level, far);
                    helper.assertTrue(
                            session.level.getChunkSource().getChunkNow(far.getX() >> 4, far.getZ() >> 4) == null,
                            "a turn must not load a chunk");
                })
                .start();
    }

    /** The class of the game without the mixin must not look as if it were there. */
    @GameTest(template = TEMPLATE, batch = "chunks_9")
    public static void missingMixinIsNoticed(GameTestHelper helper) throws IOException {
        ClassNode node = new ClassNode();
        try (InputStream file = PlayerChunkSender.class
                .getClassLoader()
                .getResourceAsStream(PlayerChunkSender.class.getName().replace('.', '/') + ".class")) {
            new ClassReader(file).accept(node, 0);
        }
        helper.assertFalse(SendingMixinPlugin.isIn(node), "in the original class");
        helper.assertTrue(SendingMixinPlugin.isApplied(), "in the running game");
        helper.succeed();
    }

    /** Waits for conditions and does things in between. Undoes everything at the end, also after a failure. */
    private static final class Session {
        private static final TicketType<ChunkPos> TICKET =
                TicketType.create("raureif_wetter_gametest", Comparator.comparingLong(ChunkPos::toLong));
        /** Chunks around a player with a view distance of 2, and those that must be loaded for them. */
        private static final int SEEN = 4;

        private static final int LENGTH = 36;
        private static final int LONGEST_SEASON = 1_000;
        private static final int QUIETLY = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

        private record Step(String name, BooleanSupplier condition, Runnable action) {}

        private final GameTestHelper helper;
        private final MinecraftServer server;
        private final ServerLevel level;
        private final ChunkPos center;
        private final Deque<Runnable> restore = new ArrayDeque<>();
        private final Deque<Step> steps = new ArrayDeque<>();
        private final Consumer<ChunkWatchEvent.Sent> listener = this::onSent;

        /** Snow and ice in each chunk at the moment when it was sent. Cleared when the player leaves the chunk. */
        private final Map<Long, Integer> sent = new HashMap<>();

        private final Set<ChunkPos> unloaded = new HashSet<>();

        /** Read from files, on other threads. */
        private final Set<ChunkPos> read = ConcurrentHashMap.newKeySet();

        private final Consumer<ChunkEvent.Unload> unloadListener =
                event -> unloaded.add(event.getChunk().getPos());
        private final Consumer<ChunkDataEvent.Load> readListener =
                event -> read.add(event.getChunk().getPos());

        private long tickLength = SHORTEST_TICK;
        private int sentCount;
        private int sentTooEarly;
        private String waitingFor;
        private TestChunks.Patience patience = new TestChunks.Patience();
        private long stepStart = System.nanoTime();
        private ServerGamePacketListenerImpl connection;
        private EmbeddedChannel channel;

        Session(GameTestHelper helper, int number) {
            this.helper = helper;
            level = helper.getLevel();
            server = level.getServer();
            center = new ChunkPos(20_000 + number * 400, 20_000);
            restore.push(KernCalendar.rememberDay(level));
            override(KernCalendar.setting("calendar.seasonLengthDays"), LENGTH);
            override(WetterConfig.SNOW, true);
            override(WetterConfig.MAX_LAYERS, 4);
            override(WetterConfig.ICE_DISTANCE, 0);
            // The test server has turned off the second one.
            rule(GameRules.RULE_SNOW_ACCUMULATION_HEIGHT, 1);
            rule(GameRules.RULE_RANDOMTICKING, 3);
            NeoForge.EVENT_BUS.addListener(ChunkWatchEvent.Sent.class, listener);
            NeoForge.EVENT_BUS.addListener(ChunkEvent.Unload.class, unloadListener);
            NeoForge.EVENT_BUS.addListener(ChunkDataEvent.Load.class, readListener);
            restore.push(() -> {
                NeoForge.EVENT_BUS.unregister(listener);
                NeoForge.EVENT_BUS.unregister(unloadListener);
                NeoForge.EVENT_BUS.unregister(readListener);
            });
        }

        // The course of a test

        Session then(String name, BooleanSupplier condition) {
            waitingFor = name;
            steps.add(new Step(name, condition, () -> {}));
            return this;
        }

        Session run(Runnable action) {
            steps.add(new Step(waitingFor, () -> true, action));
            return this;
        }

        void start() {
            helper.onEachTick(this::tick);
        }

        private void tick() {
            if (steps.isEmpty()) {
                return;
            }
            try {
                boolean isSlow = System.nanoTime() - stepStart > 2_000_000_000L;
                Thread.sleep(isSlow ? USUAL_TICK : tickLength);
                acknowledge();
                while (!steps.isEmpty() && steps.peek().condition().getAsBoolean()) {
                    steps.poll().action().run();
                    patience = new TestChunks.Patience();
                    stepStart = System.nanoTime();
                }
                if (steps.isEmpty()) {
                    close();
                    helper.succeed();
                } else if (patience.isOver(List.of(sent.size(), level.getChunkSource().getLoadedChunksCount()))) {
                    helper.fail("still waiting for: " + steps.peek().name() + missing());
                }
            } catch (RuntimeException | Error e) {
                steps.clear();
                close();
                throw e;
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
        }

        private void close() {
            while (!restore.isEmpty()) {
                restore.pop().run();
            }
        }

        // The world

        <T> void override(ModConfigSpec.ConfigValue<T> setting, T value) {
            T previous = setting.get();
            restore.push(() -> setting.set(previous));
            setting.set(value); // in memory only
        }

        private void rule(GameRules.Key<GameRules.IntegerValue> key, int value) {
            GameRules.IntegerValue rule = level.getGameRules().getRule(key);
            int previous = rule.get();
            restore.push(() -> rule.set(previous, server));
            rule.set(value, server);
        }

        /** To the start of any day since the first spring. The command itself stays within a year. */
        void setDay(int day) {
            ModConfigSpec.ConfigValue<Integer> length = KernCalendar.setting("calendar.seasonLengthDays");
            length.set(LONGEST_SEASON);
            server.getCommands()
                    .performPrefixedCommand(
                            server.createCommandSourceStack().withSuppressedOutput(),
                            "raureif season set "
                                    + List.of("spring", "summer", "fall", "winter").get(day / LONGEST_SEASON) + " "
                                    + (day % LONGEST_SEASON + 1));
            length.set(LENGTH);
            helper.assertValueEqual(ClimateApi.get().calendarTime(level), day * DAY, "calendar time");
        }

        /** Keeps everything loaded that a player there would see. */
        void load(ChunkPos pos) {
            load(pos, SEEN);
        }

        void load(ChunkPos pos, int radius) {
            level.getChunkSource().addRegionTicket(TICKET, pos, radius, pos);
            restore.push(() -> level.getChunkSource().removeRegionTicket(TICKET, pos, radius, pos));
        }

        void unload(ChunkPos pos) {
            level.getChunkSource().removeRegionTicket(TICKET, pos, SEEN, pos);
        }

        boolean isLoaded(ChunkPos pos) {
            for (int x = -SEEN; x <= SEEN; x++) {
                for (int z = -SEEN; z <= SEEN; z++) {
                    if (level.getChunkSource().getChunkNow(pos.x + x, pos.z + z) == null
                            || !level.areEntitiesLoaded(ChunkPos.asLong(pos.x + x, pos.z + z))) {
                        return false;
                    }
                }
            }
            return true;
        }

        /** Also saved, which the game does right after this event. */
        boolean isGone(ChunkPos pos) {
            return unloaded.contains(pos) && !level.getChunkSource().hasChunk(pos.x, pos.z);
        }

        /** Whether chunks are searched around the player in this tick. */
        boolean isLookAround() {
            return (server.getTickCount() + connection.player.getId()) % CatchUp.LOOK_AROUND == 0;
        }

        /** No light is calculated until the result is counted down. */
        CountDownLatch stopLight() {
            CountDownLatch stopped = new CountDownLatch(1);
            CountDownLatch end = new CountDownLatch(1);
            ThreadedLevelLightEngine light = level.getChunkSource().getLightEngine();
            try {
                TestChunks.Patience patience = new TestChunks.Patience();
                while (!patience.isOver("")) {
                    light.waitForPendingTasks(center.x, center.z).thenRun(() -> {
                        if (!server.isSameThread()) {
                            stopped.countDown();
                            awaitQuietly(end);
                        }
                    });
                    light.tryScheduleUpdate();
                    if (stopped.await(10, TimeUnit.MILLISECONDS)) {
                        return end;
                    }
                }
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
            end.countDown();
            throw new IllegalStateException("light does not stop");
        }

        private static void awaitQuietly(CountDownLatch latch) {
            try {
                latch.await(10, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }

        ChunkWatchEvent.Watch watch(ChunkPos pos) {
            return new ChunkWatchEvent.Watch(connection.player, level.getChunk(pos.x, pos.z), level);
        }

        void forgetTime(ChunkPos pos) {
            level.getChunk(pos.x, pos.z).removeData(GroundTime.TYPE);
        }

        boolean isWaiting(ChunkPos pos) {
            GroundTime time = level.getChunk(pos.x, pos.z).getExistingDataOrNull(GroundTime.TYPE);
            return time == null || time.ground == GroundTime.UNKNOWN;
        }

        void setBiome(ResourceKey<Biome> biome) {
            BlockPos corner = new BlockPos(center.getMinBlockX(), level.getMinBuildHeight(), center.getMinBlockZ());
            FillBiomeCommand.fill(
                            level,
                            corner.offset(-4, 0, -4),
                            corner.offset(19, 40, 19),
                            level.registryAccess()
                                    .registryOrThrow(Registries.BIOME)
                                    .getHolderOrThrow(biome))
                    .orThrow();
        }

        void set(BlockPos pos, BlockState state) {
            if (level.getBlockEntity(pos) != null) {
                level.removeBlockEntity(pos); // so that nothing drops
            }
            level.setBlock(pos, state, QUIETLY);
        }

        CompoundTag data(BlockPos pos) {
            return level.getBlockEntity(pos).saveWithFullMetadata(level.registryAccess());
        }

        void assertBlock(BlockPos pos, Block expected) {
            helper.assertTrue(level.getBlockState(pos).is(expected), "must be " + expected + ": " + level.getBlockState(pos));
        }

        int count(ChunkPos pos, Block block) {
            return count(level.getChunk(pos.x, pos.z), block);
        }

        private static int count(LevelChunk chunk, Block block) {
            int count = 0;
            for (int x = 0; x < 16; x++) {
                for (int z = 0; z < 16; z++) {
                    int top = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
                    for (int y = top; y <= top + 1; y++) {
                        count += chunk.getBlockState(chunk.getPos().getBlockAt(x, y, z)).is(block) ? 1 : 0;
                    }
                }
            }
            return count;
        }

        // The player

        void join(ChunkPos pos) {
            String name = "chunk-test";
            GameProfile profile = new GameProfile(UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8)), name);
            restore.push(() -> remove(profile.getId()));
            Connection network = new Connection(PacketFlow.SERVERBOUND);
            channel = new EmbeddedChannel(network);
            CommonListenerCookie cookie = CommonListenerCookie.createInitial(profile, false);
            ServerPlayer player = new ServerPlayer(server, level, profile, cookie.clientInformation());
            server.getPlayerList().placeNewPlayer(network, player, cookie);
            connection = player.connection;
            player.setGameMode(GameType.CREATIVE);
            sent.clear();
            teleport(pos);
        }

        void leave() {
            server.getPlayerList().remove(connection.player);
            connection = null;
            sent.clear();
        }

        /** Does what a client does: it takes the packets, and says that it has got its chunks. */
        private void acknowledge() {
            if (connection != null) {
                channel.outboundMessages().clear();
                connection.chunkSender.onChunkBatchReceivedByClient(64f);
            }
        }

        void teleport(ChunkPos pos) {
            BlockPos place = pos.getMiddleBlockPosition(100);
            connection.player.teleportTo(
                    connection.player.serverLevel(), place.getX(), place.getY(), place.getZ(), 0, 0);
            connection.player.serverLevel().getChunkSource().move(connection.player);
        }

        /** Where the player is. At the spawn of the world, it would snow on chunks that other tests can use. */
        void respawn() {
            ServerPlayer before = connection.player;
            before.setRespawnPosition(level.dimension(), before.blockPosition(), 0f, true, false);
            connection.player = server.getPlayerList().respawn(before, false, Entity.RemovalReason.KILLED);
            helper.assertTrue(connection.player != before, "respawn must create a new player");
            sent.clear();
        }

        void travel(ResourceKey<Level> dimension, ChunkPos pos) {
            sent.clear();
            connection.player.changeDimension(new DimensionTransition(
                    server.getLevel(dimension),
                    Vec3.atBottomCenterOf(pos.getMiddleBlockPosition(100)),
                    Vec3.ZERO,
                    0f,
                    0f,
                    DimensionTransition.DO_NOTHING));
        }

        void requestViewDistance(int chunks) {
            connection.player.updateOptions(
                    new ClientInformation("en_us", chunks, ChatVisiblity.FULL, true, 0, HumanoidArm.RIGHT, false, false));
        }

        int viewSize() {
            int[] size = new int[1];
            connection.player.getChunkTrackingView().forEach(pos -> size[0]++);
            return size[0];
        }

        private void onSent(ChunkWatchEvent.Sent event) {
            sentCount++;
            if (connection == null || event.getPlayer() != connection.player) {
                return;
            }
            LevelChunk chunk = event.getChunk();
            sent.put(chunk.getPos().toLong(), count(chunk, Blocks.SNOW) + count(chunk, Blocks.ICE));
            if (event.getLevel() == level) {
                GroundTime time = chunk.getExistingDataOrNull(GroundTime.TYPE);
                long now = ClimateApi.get().calendarTime(level);
                boolean outOfDate = time == null || time.ground == GroundTime.UNKNOWN || now - time.ground > 2_000;
                // The test server is so fast that 40 ticks are over long before the work is done. But the nearest chunks
                // come first, and no other may be sent before its time.
                boolean near = event.getPlayer().chunkPosition().distanceSquared(chunk.getPos()) <= 2;
                sentTooEarly += outOfDate && near || CatchUp.INSTANCE.holdsBack(chunk) ? 1 : 0;
            }
        }

        /** Every chunk that the player should see has been sent since it came into view. */
        boolean hasEverything() {
            return viewSize() > 20 && missing().isEmpty();
        }

        private String missing() {
            if (connection == null) {
                return "";
            }
            StringBuilder missing = new StringBuilder();
            connection.player.getChunkTrackingView().forEach(pos -> {
                if (!sent.containsKey(pos.toLong()) || connection.chunkSender.isPending(pos.toLong())) {
                    missing.append(' ').append(pos);
                }
            });
            return missing.toString();
        }

        /** The server saves a player on removal, so the files are deleted afterwards. */
        private void remove(UUID id) {
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player != null) {
                server.getPlayerList().remove(player);
            }
            try {
                Files.deleteIfExists(server.getWorldPath(LevelResource.PLAYER_DATA_DIR).resolve(id + ".dat"));
                Files.deleteIfExists(server.getWorldPath(LevelResource.PLAYER_DATA_DIR).resolve(id + ".dat_old"));
                Files.deleteIfExists(server.getWorldPath(LevelResource.PLAYER_STATS_DIR).resolve(id + ".json"));
                Files.deleteIfExists(server.getWorldPath(LevelResource.PLAYER_ADVANCEMENTS_DIR).resolve(id + ".json"));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
    }
}
