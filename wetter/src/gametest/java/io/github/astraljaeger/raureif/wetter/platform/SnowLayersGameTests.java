package io.github.astraljaeger.raureif.wetter.platform;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.wetter.domain.ChangeBudget;
import io.github.astraljaeger.raureif.wetter.platform.GroundMixinPlugin.Part;
import io.netty.channel.embedded.EmbeddedChannel;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Predicate;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.commands.FillBiomeCommand;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ThreadedLevelLightEngine;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.SpreadingSnowyDirtBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;

/** Each test runs within one tick and undoes its changes through {@link Session}. The random numbers are fixed. */
@GameTestHolder(WetterMod.ID)
@PrefixGameTestTemplate(false)
public final class SnowLayersGameTests {
    private static final String TEMPLATE = "empty";
    private static final String BATCH = "snow_layers";

    /** Enough turns for four layers in every column of a test. */
    private static final int MANY = 80;

    private SnowLayersGameTests() {}

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void buildsUpToTheLimitAndMelts(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            session.floor(Blocks.GRASS_BLOCK.defaultBlockState());
            for (int limit : new int[] {4, 1, 7}) {
                session.override(WetterConfig.MAX_LAYERS, limit);
                session.setTemperature(-3);
                session.turns(1);
                for (BlockPos pos : session.places()) {
                    session.assertLayers(pos, 1, "after one turn");
                    session.assertSnowy(pos.below(), true);
                }
                session.turns(MANY);
                for (BlockPos pos : session.places()) {
                    session.assertLayers(pos, limit, "after many turns with limit " + limit);
                }
                session.setTemperature(0);
                session.level.setRainLevel(0f);
                session.turns(MANY);
                for (BlockPos pos : session.places()) {
                    session.assertLayers(pos, limit, "in dry frost");
                }
                session.setTemperature(5);
                session.turns(1);
                int melted = session.places().stream()
                        .mapToInt(pos -> limit - session.layers(pos))
                        .sum();
                // 75% of 169 columns, with four standard errors
                helper.assertTrue(melted >= 104 && melted <= 150, "layers melted in one turn at 5 degrees: " + melted);
                session.turns(MANY);
                for (BlockPos pos : session.places()) {
                    session.assertLayers(pos, 0, "after the thaw");
                    session.assertSnowy(pos.below(), false);
                }
                session.level.setRainLevel(1f);
                session.turns(MANY);
                session.assertLayers(session.pos, 0, "in warm rain");
            }
        }
        helper.succeed();
    }

    /** Asks the game itself, which must neither place more than Wetter nor ignore it. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void theGameUsesTheRule(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            for (Part part : Part.values()) {
                helper.assertTrue(GroundMixinPlugin.isInPlace(part), "mixin for " + part);
            }
            session.floor(Blocks.STONE.defaultBlockState());
            session.setTemperature(-3);
            session.vanillaTurns(300);
            session.assertLayers(session.pos, 4, "plains in the cold");
            session.setBiome(Biomes.SNOWY_PLAINS);
            session.vanillaTurns(300);
            session.assertLayers(session.pos, 4, "snowy plains in the cold");
            session.setTemperature(20);
            session.vanillaTurns(300);
            session.assertLayers(session.pos, 0, "snowy plains in summer");

            session.override(WetterConfig.SNOW, false);
            session.vanillaTurns(300);
            session.assertLayers(session.pos, 1, "snowy plains, switched off");
            session.setBiome(Biomes.PLAINS);
            session.setTemperature(-20);
            session.vanillaTurns(300);
            session.assertLayers(session.pos, 1, "plains, switched off");
            session.override(WetterConfig.SNOW, true);
            session.level.getGameRules().getRule(GameRules.RULE_SNOW_ACCUMULATION_HEIGHT).set(0, session.server);
            session.vanillaTurns(300);
            session.assertLayers(session.pos, 1, "with the game rule at 0");
            session.setTemperature(20);
            session.vanillaTurns(300);
            session.assertLayers(session.pos, 0, "it still melts with the game rule at 0");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void nothingHappensWhereItMustNot(GameTestHelper helper) {
        ClimateApi switchedOff = (ClimateApi) Proxy.newProxyInstance(
                ClimateApi.class.getClassLoader(), new Class<?>[] {ClimateApi.class}, (proxy, method, arguments) -> {
                    if (method.getName().equals("isActive")) {
                        return false;
                    }
                    throw new AssertionError("must not be called while Raureif is off: " + method);
                });
        try (Session session = new Session(helper)) {
            session.floor(Blocks.STONE.defaultBlockState());
            session.setTemperature(-10);
            session.snow = new SnowLayers(switchedOff, new Snowfall(switchedOff), part -> true);
            session.turns(MANY);
            session.assertLayers(session.pos, 0, "while Raureif is off");
            session.snow = SnowLayers.INSTANCE;
            session.setBiome(Biomes.DESERT);
            session.turns(MANY);
            session.assertLayers(session.pos, 0, "in a desert");
            session.setLayers(session.pos, 2);
            session.setTemperature(40);
            session.turns(MANY);
            session.assertLayers(session.pos, 2, "from a player in a desert");
            for (ResourceKey<Level> dimension : List.of(Level.NETHER, Level.END)) {
                helper.assertFalse(
                        SnowLayers.INSTANCE.isOn(session.server.getLevel(dimension)), "on in " + dimension.location());
                helper.assertTrue(
                        SnowLayers.placesSnowItself(session.server.getLevel(dimension), true),
                        "vanilla in " + dimension.location());
            }
            // Far away, where nothing is loaded.
            BlockPos far = session.pos.offset(100_000, 0, 100_000);
            session.snow.turn(session.level, far.getX(), far.getZ(), session.random, new ChangeBudget(64));
            helper.assertFalse(session.level.hasChunkAt(far), "a turn must not load a chunk");
        }
        helper.succeed();
    }

    /** What happens if another mod has changed the same place. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void missingMixinsDoNoHarm(GameTestHelper helper) throws IOException {
        Predicate<Part> noSnow = part -> part != Part.SNOW;
        Predicate<Part> noGrass = part -> part != Part.GRASS;
        try (Session session = new Session(helper)) {
            session.floor(Blocks.GRASS_BLOCK.defaultBlockState());
            session.setTemperature(-10);
            session.snow = new SnowLayers(ClimateApi.get(), Snowfall.INSTANCE, noSnow);
            helper.assertFalse(session.snow.isOn(session.level), "must be off without its mixin");
            session.turns(MANY);
            session.assertLayers(session.pos, 0, "without the mixin for snow");
            session.snow = new SnowLayers(ClimateApi.get(), Snowfall.INSTANCE, noGrass);
            session.turns(MANY);
            session.assertLayers(session.pos, 1, "without the mixin for grass");
            // Snow from before must not stay for ever.
            session.setLayers(session.pos, 4);
            session.setTemperature(10);
            session.turns(MANY);
            session.assertLayers(session.pos, 0, "deep snow without the mixin for grass");
        }
        helper.assertValueEqual(GroundMixinPlugin.warnings(EnumSet.allOf(Part.class)), List.of(), "warnings");
        helper.assertValueEqual(GroundMixinPlugin.warnings(Set.of()).size(), 3, "warnings without any mixin");
        helper.assertValueEqual(GroundMixinPlugin.warnings(Set.of(Part.SNOW)).size(), 4, "warnings with one mixin");
        // The unchanged classes of the game must not look as if the mixins were there.
        for (Class<?> target : List.of(
                ServerLevel.class, SpreadingSnowyDirtBlock.class, NaturalSpawner.class, LevelChunk.class)) {
            ClassNode node = new ClassNode();
            String file = target.getName().replace('.', '/') + ".class";
            try (InputStream in = target.getClassLoader().getResourceAsStream(file)) {
                new ClassReader(in).accept(node, 0);
            }
            for (Part part : Part.values()) {
                helper.assertFalse(part.isIn(node), part + " in the original " + target.getSimpleName());
            }
        }
        helper.succeed();
    }

    /** Every block of the game, once as the ground and once where snow would lie. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true, timeoutTicks = 400)
    public static void noBlockIsHarmed(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            session.setTemperature(-10);
            BlockPos pos = session.pos;
            for (Block block : BuiltInRegistries.BLOCK) {
                BlockState state = block.defaultBlockState();
                if (state.isAir() || state.is(Blocks.SNOW)) {
                    continue;
                }
                String name = BuiltInRegistries.BLOCK.getKey(block).toString();
                // As the ground. Below it is stone, so nothing hangs in the air.
                session.set(pos.below(2), Blocks.STONE.defaultBlockState());
                session.set(pos.below(), state);
                session.set(pos, Blocks.AIR.defaultBlockState());
                state = session.level.getBlockState(pos.below());
                if (state.isAir()) {
                    continue; // fire goes out at once
                }
                CompoundTag data = session.data(pos.below());
                session.turnsAt(pos, 30);
                boolean snow = session.layers(pos) > 0;
                BlockState after = session.level.getBlockState(pos.below());
                helper.assertTrue(
                        after.is(state.getBlock())
                                && (after == state || after.hasProperty(BlockStateProperties.SNOWY))
                                && Objects.equals(data, session.data(pos.below())),
                        name + " was changed below snow");
                if (snow) {
                    helper.assertTrue(
                            !state.hasBlockEntity() && (state.canOcclude() || state.is(BlockTags.LEAVES)),
                            "snow lies on " + name);
                }
                // Where the snow would lie, on grass.
                session.set(pos, Blocks.AIR.defaultBlockState());
                session.set(pos.below(), Blocks.GRASS_BLOCK.defaultBlockState());
                session.set(pos, state);
                state = session.level.getBlockState(pos);
                if (state.isAir()) {
                    continue;
                }
                data = session.data(pos);
                session.turnsAt(pos, 30);
                after = session.level.getBlockState(pos);
                helper.assertTrue(
                        after == state || after.is(block) && state.hasProperty(BlockStateProperties.SNOWY),
                        name + " was replaced");
                helper.assertTrue(Objects.equals(data, session.data(pos)), "data of " + name);
                session.set(pos.above(), Blocks.AIR.defaultBlockState());
                session.set(pos, Blocks.AIR.defaultBlockState());
            }
            // Some of these blocks shine, and their light is calculated on another thread. It must be gone, also for the
            // tests beside this one.
            session.clear();
            session.updateLight();
            for (Block block : List.of(
                    Blocks.GRASS_BLOCK, Blocks.STONE, Blocks.OAK_PLANKS, Blocks.OAK_LEAVES, Blocks.SNOW_BLOCK, Blocks.SAND)) {
                session.assertCarries(block.defaultBlockState(), true);
            }
            for (Block block : List.of(
                    Blocks.GLASS,
                    Blocks.TINTED_GLASS,
                    Blocks.COPPER_GRATE,
                    Blocks.FURNACE,
                    Blocks.BARREL,
                    Blocks.CHEST,
                    Blocks.PISTON,
                    Blocks.OBSERVER,
                    Blocks.REDSTONE_LAMP,
                    Blocks.FARMLAND,
                    Blocks.DIRT_PATH,
                    Blocks.OAK_SLAB,
                    Blocks.RAIL,
                    Blocks.WATER,
                    Blocks.ICE)) {
                session.assertCarries(block.defaultBlockState(), false);
            }
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void specialPlaces(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            session.setTemperature(-10);
            session.assertCarries(Blocks.OAK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP), true);
            session.assertCarries(Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true), false);

            // Light keeps snow away, as in vanilla.
            session.floor(Blocks.STONE.defaultBlockState());
            session.set(session.pos.east(), Blocks.GLOWSTONE.defaultBlockState());
            session.updateLight();
            session.turns(MANY);
            session.assertLayers(session.pos, 0, "next to a light");
            session.assertLayers(session.pos.west(6), 4, "far from the light");
            session.set(session.pos.east(), Blocks.AIR.defaultBlockState());
            session.updateLight();

            // Packs can let snow replace plants.
            session.clear();
            session.floor(Blocks.GRASS_BLOCK.defaultBlockState());
            session.set(session.pos, Blocks.SHORT_GRASS.defaultBlockState());
            session.turns(MANY);
            session.assertBlock(session.pos, Blocks.SHORT_GRASS, "without the tag");
            session.tagged(Blocks.SHORT_GRASS, SnowLayers.REPLACEABLE);
            session.tagged(Blocks.TALL_GRASS, SnowLayers.REPLACEABLE);
            session.tagged(Blocks.SKELETON_SKULL, SnowLayers.REPLACEABLE);
            BlockPos tall = session.pos.west(2);
            session.set(tall, Blocks.TALL_GRASS.defaultBlockState());
            session.set(
                    tall.above(),
                    Blocks.TALL_GRASS
                            .defaultBlockState()
                            .setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER));
            session.set(session.pos.west(4), Blocks.SKELETON_SKULL.defaultBlockState());
            session.turns(MANY);
            session.assertLayers(session.pos, 4, "with the tag");
            session.assertLayers(tall, 4, "with the tag, on tall grass");
            session.assertBlock(tall.above(), Blocks.AIR, "the upper half of tall grass");
            session.assertBlock(session.pos.west(4), Blocks.SKELETON_SKULL, "a block entity in the tag");

            session.tagged(Blocks.GRASS_BLOCK, SnowLayers.NO_SNOW);
            session.clear();
            session.floor(Blocks.GRASS_BLOCK.defaultBlockState());
            session.turns(MANY);
            session.assertLayers(session.pos, 0, "on a block in the tag");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void onlyNaturalSnowMelts(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            session.floor(Blocks.STONE.defaultBlockState());
            session.setTemperature(15);
            session.level.setRainLevel(0f);
            BlockPos open = session.pos;
            BlockPos glass = open.west(2);
            BlockPos carpet = open.west(4);
            BlockPos snowBlock = open.west(6);
            BlockPos deep = open.east(2);
            BlockPos leaves = open.east(4);
            for (BlockPos pos : List.of(open, glass, carpet, snowBlock, leaves)) {
                session.setLayers(pos, 3);
            }
            session.setLayers(deep, 5);
            session.set(glass.above(3), Blocks.GLASS.defaultBlockState());
            session.set(carpet.above(), Blocks.RED_CARPET.defaultBlockState());
            session.set(snowBlock.below(), Blocks.SNOW_BLOCK.defaultBlockState());
            session.set(leaves.above(3), Blocks.OAK_LEAVES.defaultBlockState());
            session.setLayers(leaves.above(4), 2);
            session.turns(MANY);
            session.assertLayers(open, 0, "under the open sky");
            session.assertLayers(glass, 3, "below glass");
            session.assertLayers(carpet, 3, "below a carpet");
            session.assertBlock(carpet.above(), Blocks.RED_CARPET, "carpet");
            session.assertLayers(snowBlock, 3, "on a snow block");
            session.assertBlock(snowBlock.below(), Blocks.SNOW_BLOCK, "snow block");
            session.assertLayers(deep, 5, "deeper than the limit");
            session.assertLayers(leaves, 0, "below a tree");
            session.assertLayers(leaves.above(4), 0, "on a tree");
        }
        helper.succeed();
    }

    /** No observer or piston notices the snow, and nothing breaks that only stays while it is not touched. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void blocksAroundAreNotUpdated(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            session.floor(Blocks.STONE.defaultBlockState());
            BlockPos pos = session.pos;
            BlockPos rail = pos.north().above();
            BlockPos crop = pos.west();
            BlockPos observer = pos.east();
            Map<BlockPos, BlockState> around = new LinkedHashMap<>();
            around.put(rail, Blocks.RAIL.defaultBlockState()); // has no ground
            around.put(rail.below(), Blocks.AIR.defaultBlockState());
            around.put(crop, Blocks.WHEAT.defaultBlockState()); // on stone
            around.put(
                    observer, Blocks.OBSERVER.defaultBlockState().setValue(BlockStateProperties.FACING, Direction.WEST));
            around.forEach(session::set);
            session.setTemperature(-10);
            session.turnsAt(pos, MANY);
            session.assertLayers(pos, 4, "between them");
            session.setTemperature(20);
            session.turnsAt(pos, MANY);
            session.assertLayers(pos, 0, "after the thaw");
            around.forEach((place, state) -> {
                helper.assertTrue(session.level.getBlockState(place) == state, "changed: " + state);
                helper.assertFalse(
                        session.level.getBlockTicks().hasScheduledTick(place, state.getBlock()), "woken up: " + state);
            });
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void grassSurvivesBelowDeepSnow(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            BlockPos grass = session.pos.below();
            for (Block block : List.of(Blocks.GRASS_BLOCK, Blocks.MYCELIUM)) {
                for (int layers = 1; layers <= 8; layers++) {
                    session.set(grass, block.defaultBlockState().setValue(BlockStateProperties.SNOWY, true));
                    session.setLayers(session.pos, layers);
                    for (int i = 0; i < 20; i++) {
                        session.level.getBlockState(grass).randomTick(session.level, grass, session.random);
                    }
                    session.assertBlock(grass, layers < 8 ? block : Blocks.DIRT, "below " + layers + " layers");
                }
            }
            // Also if someone switches snow off in the middle of winter.
            session.override(WetterConfig.SNOW, false);
            session.set(grass, Blocks.GRASS_BLOCK.defaultBlockState());
            session.setLayers(session.pos, 4);
            session.level.getBlockState(grass).randomTick(session.level, grass, session.random);
            session.assertBlock(grass, Blocks.GRASS_BLOCK, "switched off");
            session.set(session.pos, Blocks.STONE.defaultBlockState());
            session.level.getBlockState(grass).randomTick(session.level, grass, session.random);
            session.assertBlock(grass, Blocks.DIRT, "below stone");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void whoeverStandsInTheSnowIsLifted(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            session.floor(Blocks.STONE.defaultBlockState());
            Pig pig = EntityType.PIG.create(session.level);
            pig.moveTo(Vec3.atBottomCenterOf(session.pos));
            pig.setNoAi(true);
            session.level.addFreshEntity(pig);
            session.restore.push(pig::discard);
            session.setTemperature(-10);
            session.turns(MANY);
            helper.assertTrue(session.level.noCollision(pig), "the pig must not be stuck");
            helper.assertTrue(
                    Math.abs(pig.getY() - session.pos.getY() - 0.375) < 1e-3, "height: " + (pig.getY() - session.pos.getY()));
        }
        helper.succeed();
    }

    /** As many as on bare ground, by the same rules, and none inside of the snow. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true, timeoutTicks = 400)
    public static void mobsSpawnOnDeepSnowAsOnGrass(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            session.floor(Blocks.GRASS_BLOCK.defaultBlockState());
            session.updateLight();
            session.join(session.pos.east(60));
            session.setTemperature(-10);
            int bare = session.spawn(MobCategory.CREATURE, 0);
            helper.assertTrue(bare > 100, "animals on grass: " + bare);
            session.layEverywhere(1);
            helper.assertValueEqual(session.spawn(MobCategory.CREATURE, 0), bare, "animals on one layer");
            session.layEverywhere(4);
            helper.assertValueEqual(session.spawn(MobCategory.CREATURE, 0.375), bare, "animals on four layers");
            helper.assertValueEqual(session.spawn(MobCategory.MONSTER, 0.375), 0, "monsters in daylight");
            session.layEverywhere(5);
            helper.assertValueEqual(session.spawn(MobCategory.CREATURE, 0), 0, "animals on snow from a player");
            session.layEverywhere(4);
            session.override(WetterConfig.SNOW, false);
            helper.assertValueEqual(session.spawn(MobCategory.CREATURE, 0), 0, "animals while switched off");
            session.override(WetterConfig.SNOW, true);
            for (BlockPos pos : session.places()) {
                session.set(pos.above(5), Blocks.GLASS.defaultBlockState());
            }
            helper.assertValueEqual(session.spawn(MobCategory.CREATURE, 0), 0, "animals below a roof");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void changesPerTickAreLimited(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            session.floor(Blocks.GRASS_BLOCK.defaultBlockState());
            session.setTemperature(-10);
            session.vanillaTurns(20);
            int white = (int) session.places().stream()
                    .filter(pos -> session.layers(pos) > 0)
                    .count();
            int layers = session.places().stream().mapToInt(session::layers).sum();
            // Two for the first layer on grass, one for each of the others. Other tests may run in the same tick.
            helper.assertTrue(white + layers > 0, "something must change");
            helper.assertTrue(white + layers <= 64, "changes: " + (white + layers));
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void textsAndTagsExist(GameTestHelper helper) throws IOException {
        helper.assertValueEqual(WetterConfig.MAX_LAYERS.getDefault(), 4, "layers by default");
        String setting = "raureif_wetter.configuration.maxLayers";
        for (String language : List.of("en_us", "de_de")) {
            try (InputStreamReader reader = new InputStreamReader(
                    WetterMod.class.getResourceAsStream("/assets/raureif_wetter/lang/" + language + ".json"),
                    StandardCharsets.UTF_8)) {
                JsonObject texts = JsonParser.parseReader(reader).getAsJsonObject();
                helper.assertTrue(texts.has(setting) && texts.has(setting + ".tooltip"), "text in " + language);
            }
        }
        helper.assertTrue(Blocks.PISTON.defaultBlockState().is(SnowLayers.NO_SNOW), "pistons must be in the tag");
        helper.assertTrue(
                BuiltInRegistries.BLOCK.getTag(SnowLayers.REPLACEABLE).isPresent(), "the tag for packs must exist");
        helper.succeed();
    }

    /**
     * A whole year in one tick, with the real temperatures of plains. A farm with a bit of everything must look the same
     * afterwards, down to the content of each chest. In winter, only the free ground may be white.
     */
    @GameTest(template = TEMPLATE, batch = "snow_year", skyAccess = true, timeoutTicks = 2_000)
    public static void farmSurvivesAWholeYear(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            session.override(KernCalendar.setting("calendar.seasonLengthDays"), 36);
            session.override(KernCalendar.setting("climate.altitudeCooling"), false);
            session.unfixTemperature();
            session.floor(Blocks.GRASS_BLOCK.defaultBlockState());
            session.buildFarm();
            session.updateLight();
            Map<BlockPos, BlockState> before = session.blocks();
            Map<BlockPos, CompoundTag> data = session.allData();
            helper.assertTrue(data.size() >= 12, "block entities: " + data.size());

            int whitest = 0;
            int mostIce = 0;
            for (int day = 0; day < 144; day++) {
                // From the middle of summer to the next one.
                int date = (day + 54) % 144;
                session.setDate(List.of("spring", "summer", "fall", "winter").get(date / 36), date % 36 + 1);
                for (int turn = 0; turn < 6; turn++) {
                    session.level.setDayTime(turn * 4_096L);
                    session.level.setRainLevel((day + turn) % 5 == 0 ? 1f : 0f);
                    session.turns(1);
                    for (BlockPos pos : session.places()) {
                        WaterIce.INSTANCE.turn(
                                session.level, pos.getX(), pos.getZ(), session.random, new ChangeBudget(64));
                    }
                }
                for (BlockPos pos : session.places()) {
                    BlockState ground = session.level.getBlockState(pos.below());
                    if (ground.is(Blocks.GRASS_BLOCK) && before.get(pos).isAir()) {
                        ground.randomTick(session.level, pos.below(), session.random);
                    }
                }
                Map<BlockPos, BlockState> now = session.blocks();
                int white = 0;
                int ice = 0;
                for (BlockPos pos : now.keySet()) {
                    BlockState then = before.get(pos);
                    BlockState today = now.get(pos);
                    boolean snowedOn = then.isAir() && today.is(Blocks.SNOW);
                    boolean frozen = then.is(Blocks.WATER) && today.is(Blocks.ICE);
                    white += snowedOn ? 1 : 0;
                    ice += frozen ? 1 : 0;
                    helper.assertTrue(
                            today == then || snowedOn || frozen || then.hasProperty(BlockStateProperties.SNOWY) && today.is(then.getBlock()),
                            "day " + day + ": " + then + " became " + today);
                }
                whitest = Math.max(whitest, white);
                mostIce = Math.max(mostIce, ice);
            }
            helper.assertTrue(whitest >= 50, "the winter must be white, but only had " + whitest + " places with snow");
            // One of the other sources is open at the side, and two are below glass.
            helper.assertValueEqual(mostIce, 1, "frozen sources in the field");
            session.blocks().forEach((pos, state) ->
                    helper.assertTrue(state == before.get(pos), "after a year: " + before.get(pos) + " became " + state));
            helper.assertValueEqual(session.allData(), data, "data of block entities");
        }
        helper.succeed();
    }

    /** A place high under the open sky, in plains, in the rain. All of it is empty before and afterwards. */
    private static final class Session implements AutoCloseable {
        private static final int RADIUS = 6;
        private static final int QUIETLY = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

        private final GameTestHelper helper;
        private final MinecraftServer server;
        private final ServerLevel level;
        private final BlockPos pos;
        private final RandomSource random = RandomSource.create(42);
        private final Deque<Runnable> restore = new ArrayDeque<>();
        private SnowLayers snow = SnowLayers.INSTANCE;

        Session(GameTestHelper helper) {
            this.helper = helper;
            level = helper.getLevel();
            server = level.getServer();
            pos = helper.absolutePos(BlockPos.ZERO).atY(150);
            float rain = level.getRainLevel(1f);
            long dayTime = level.getDayTime();
            boolean frozen = server.tickRateManager().isFrozen();
            GameRules.IntegerValue rule = level.getGameRules().getRule(GameRules.RULE_SNOW_ACCUMULATION_HEIGHT);
            int height = rule.get();
            restore.push(KernCalendar.rememberDay(level));
            restore.push(() -> {
                TestClimate.fix(null);
                level.setRainLevel(rain);
                level.setDayTime(dayTime);
                rule.set(height, server);
                clear();
                freeze(frozen);
            });
            override(WetterConfig.SNOW, true);
            override(WetterConfig.MAX_LAYERS, 4);
            override(WetterConfig.ICE_DISTANCE, 0);
            rule.set(1, server);
            level.setRainLevel(1f);
            level.setDayTime(6_000);
            freeze(true); // the calendar must not run on
            setBiome(Biomes.PLAINS);
            clear();
        }

        private void freeze(boolean frozen) {
            server.tickRateManager().setFrozen(frozen);
            server.tickRateManager().tick(); // applies it
        }

        <T> void override(ModConfigSpec.ConfigValue<T> setting, T value) {
            T previous = setting.get();
            restore.push(() -> setting.set(previous));
            setting.set(value); // in memory only
        }

        void setTemperature(float celsius) {
            TestClimate.fix(celsius);
        }

        void unfixTemperature() {
            TestClimate.fix(null);
        }

        void setDate(String season, int day) {
            server.getCommands()
                    .performPrefixedCommand(
                            server.createCommandSourceStack().withSuppressedOutput(),
                            "raureif season set " + season + " " + day);
        }

        void setBiome(ResourceKey<Biome> biome) {
            ResourceKey<Biome> before = level.getBiome(pos).unwrapKey().orElseThrow();
            restore.push(() -> fillBiome(before));
            fillBiome(biome);
            helper.assertTrue(level.getBiome(pos).is(biome), "biome must be " + biome.location());
        }

        private void fillBiome(ResourceKey<Biome> biome) {
            FillBiomeCommand.fill(
                            level,
                            pos.offset(-RADIUS - 4, -8, -RADIUS - 4),
                            pos.offset(RADIUS + 4, 8, RADIUS + 4),
                            level.registryAccess()
                                    .registryOrThrow(Registries.BIOME)
                                    .getHolderOrThrow(biome))
                    .orThrow();
        }

        /** Where snow can lie, in 13 x 13 columns. */
        List<BlockPos> places() {
            List<BlockPos> places = new ArrayList<>();
            for (BlockPos place : BlockPos.betweenClosed(pos.offset(-RADIUS, 0, -RADIUS), pos.offset(RADIUS, 0, RADIUS))) {
                places.add(place.immutable());
            }
            return places;
        }

        private Iterable<BlockPos> box() {
            return BlockPos.betweenClosed(pos.offset(-RADIUS, -3, -RADIUS), pos.offset(RADIUS, 7, RADIUS));
        }

        void clear() {
            for (BlockPos place : box()) {
                set(place, Blocks.AIR.defaultBlockState());
            }
        }

        void floor(BlockState state) {
            places().forEach(place -> {
                set(place.below(2), Blocks.STONE.defaultBlockState());
                set(place.below(), state);
            });
        }

        /** Nothing around it is updated. */
        void set(BlockPos place, BlockState state) {
            if (level.getBlockEntity(place) != null) {
                level.removeBlockEntity(place); // so that nothing drops
            }
            level.setBlock(place, state, QUIETLY);
        }

        void setLayers(BlockPos place, int layers) {
            set(place, Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, layers));
        }

        void layEverywhere(int layers) {
            places().forEach(place -> setLayers(place, layers));
        }

        int layers(BlockPos place) {
            BlockState state = level.getBlockState(place);
            return state.is(Blocks.SNOW) ? state.getValue(SnowLayerBlock.LAYERS) : 0;
        }

        /** Turns for each column, without a limit for changes. */
        void turns(int count) {
            ChangeBudget budget = new ChangeBudget(Integer.MAX_VALUE);
            for (BlockPos place : places()) {
                for (int i = 0; i < count; i++) {
                    snow.turn(level, place.getX(), place.getZ(), random, budget);
                }
            }
        }

        void turnsAt(BlockPos place, int count) {
            ChangeBudget budget = new ChangeBudget(Integer.MAX_VALUE);
            for (int i = 0; i < count; i++) {
                snow.turn(level, place.getX(), place.getZ(), random, budget);
            }
        }

        /** Through the game, with its limit. The clock of the limit must go on, so this moves the time of the game. */
        void vanillaTurns(int count) {
            for (int i = 0; i < count; i++) {
                for (BlockPos place : count == 300 ? List.of(pos) : places()) {
                    level.tickPrecipitation(place);
                }
                if (count == 300) {
                    advanceBudget();
                }
            }
        }

        private void advanceBudget() {
            try {
                var budgets = SnowLayers.class.getDeclaredField("budgets");
                budgets.setAccessible(true);
                ((Map<?, ?>) budgets.get(SnowLayers.INSTANCE)).clear();
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        }

        void assertLayers(BlockPos place, int expected, String when) {
            helper.assertValueEqual(layers(place), expected, "layers " + when);
        }

        void assertSnowy(BlockPos ground, boolean expected) {
            helper.assertValueEqual(
                    level.getBlockState(ground).getValue(BlockStateProperties.SNOWY), expected, "snowy grass");
        }

        void assertBlock(BlockPos place, Block expected, String what) {
            helper.assertTrue(level.getBlockState(place).is(expected), what + ": " + level.getBlockState(place));
        }

        void assertCarries(BlockState ground, boolean expected) {
            set(pos.below(), ground);
            set(pos, Blocks.AIR.defaultBlockState());
            turnsAt(pos, MANY);
            helper.assertValueEqual(layers(pos) > 0, expected, "snow on " + ground);
            set(pos, Blocks.AIR.defaultBlockState());
        }

        /** Adds a block to a tag until the end of the test. */
        void tagged(Block block, TagKey<Block> tag) {
            Holder.Reference<Block> holder = block.builtInRegistryHolder();
            List<TagKey<Block>> before = holder.tags().toList();
            restore.push(() -> bind(holder, before));
            bind(holder, Stream.concat(before.stream(), Stream.of(tag)).toList());
        }

        private static void bind(Holder.Reference<Block> holder, List<TagKey<Block>> tags) {
            try {
                Method bind = Holder.Reference.class.getDeclaredMethod("bindTags", Collection.class);
                bind.setAccessible(true);
                bind.invoke(holder, tags);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        }

        /** The light is calculated on another thread. */
        void updateLight() {
            ThreadedLevelLightEngine light = level.getChunkSource().getLightEngine();
            for (int x = pos.getX() - RADIUS >> 4; x <= pos.getX() + RADIUS >> 4; x++) {
                for (int z = pos.getZ() - RADIUS >> 4; z <= pos.getZ() + RADIUS >> 4; z++) {
                    CompletableFuture<?> done = light.waitForPendingTasks(x, z);
                    server.managedBlock(() -> {
                        light.tryScheduleUpdate(); // the task may only arrive now
                        return done.isDone();
                    });
                }
            }
        }

        CompoundTag data(BlockPos place) {
            BlockEntity entity = level.getBlockEntity(place);
            return entity == null ? null : entity.saveWithFullMetadata(level.registryAccess());
        }

        Map<BlockPos, CompoundTag> allData() {
            Map<BlockPos, CompoundTag> data = new HashMap<>();
            for (BlockPos place : box()) {
                CompoundTag tag = data(place);
                if (tag != null) {
                    data.put(place.immutable(), tag);
                }
            }
            return data;
        }

        Map<BlockPos, BlockState> blocks() {
            Map<BlockPos, BlockState> blocks = new LinkedHashMap<>();
            for (BlockPos place : box()) {
                blocks.put(place.immutable(), level.getBlockState(place));
            }
            return blocks;
        }

        /** One row for each kind of thing, with free ground between them. */
        void buildFarm() {
            BlockPos corner = pos.offset(-RADIUS, 0, -RADIUS);
            List<Block> machines = List.of(
                    Blocks.CHEST,
                    Blocks.BARREL,
                    Blocks.FURNACE,
                    Blocks.HOPPER,
                    Blocks.DISPENSER,
                    Blocks.BREWING_STAND,
                    Blocks.BEEHIVE,
                    Blocks.CRAFTER,
                    Blocks.JUKEBOX,
                    Blocks.OAK_SIGN,
                    Blocks.DAYLIGHT_DETECTOR,
                    Blocks.BELL,
                    Blocks.DECORATED_POT);
            List<Block> redstone = List.of(
                    Blocks.REDSTONE_WIRE,
                    Blocks.REPEATER,
                    Blocks.LEVER,
                    Blocks.PISTON,
                    Blocks.OBSERVER,
                    Blocks.REDSTONE_LAMP,
                    Blocks.STONE_PRESSURE_PLATE,
                    Blocks.TRIPWIRE,
                    Blocks.TARGET,
                    Blocks.STONE_BUTTON,
                    Blocks.TNT,
                    Blocks.NOTE_BLOCK,
                    Blocks.SLIME_BLOCK);
            List<Block> rails = List.of(Blocks.RAIL, Blocks.POWERED_RAIL, Blocks.DETECTOR_RAIL, Blocks.ACTIVATOR_RAIL);
            List<Block> plants = List.of(
                    Blocks.OAK_SAPLING,
                    Blocks.POPPY,
                    Blocks.DANDELION,
                    Blocks.SHORT_GRASS,
                    Blocks.FERN,
                    Blocks.BROWN_MUSHROOM,
                    Blocks.SWEET_BERRY_BUSH,
                    Blocks.PINK_PETALS,
                    Blocks.WHITE_CARPET,
                    Blocks.OAK_FENCE,
                    Blocks.OAK_SLAB,
                    Blocks.OAK_STAIRS,
                    Blocks.OAK_TRAPDOOR);
            for (int x = 0; x < 13; x++) {
                set(corner.offset(x, 0, 0), machines.get(x).defaultBlockState());
                set(corner.offset(x, 0, 2), redstone.get(x).defaultBlockState());
                set(corner.offset(x, 0, 4), rails.get(x % 4).defaultBlockState());
                set(corner.offset(x, 0, 6), plants.get(x).defaultBlockState());
                // Crops with water, half of them below glass.
                boolean water = x % 4 == 0;
                set(corner.offset(x, -1, 8), (water ? Blocks.WATER : Blocks.FARMLAND).defaultBlockState());
                if (!water) {
                    Block crop = List.of(Blocks.WHEAT, Blocks.CARROTS, Blocks.POTATOES).get(x % 4 - 1);
                    set(corner.offset(x, 0, 8), crop.defaultBlockState());
                }
                if (x >= 6) {
                    for (int z = 7; z <= 9; z++) {
                        set(corner.offset(x, 3, z), Blocks.GLASS.defaultBlockState());
                    }
                }
                set(corner.offset(x, -1, 11), (x < 6 ? Blocks.DIRT_PATH : Blocks.STONE).defaultBlockState());
            }
            ((ChestBlockEntity) level.getBlockEntity(corner)).setItem(3, new ItemStack(Items.DIAMOND, 17));
        }

        void join(BlockPos place) {
            String name = "snow-spawns";
            GameProfile profile = new GameProfile(UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8)), name);
            restore.push(() -> remove(profile.getId()));
            Connection network = new Connection(PacketFlow.SERVERBOUND);
            new EmbeddedChannel(network);
            CommonListenerCookie cookie = CommonListenerCookie.createInitial(profile, false);
            ServerPlayer player = new ServerPlayer(server, level, profile, cookie.clientInformation());
            server.getPlayerList().placeNewPlayer(network, player, cookie);
            player.setPos(Vec3.atBottomCenterOf(place));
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

        /** Lets the game try to spawn mobs, always with the same random numbers, and counts them. */
        int spawn(MobCategory category, double height) {
            int[] spawned = new int[1];
            level.random.setSeed(7);
            for (int i = 0; i < 400; i++) {
                NaturalSpawner.spawnCategoryForPosition(
                        category,
                        level,
                        level.getChunkAt(pos),
                        pos,
                        (type, place, chunk) -> true,
                        (mob, chunk) -> {
                            spawned[0]++;
                            helper.assertTrue(
                                    Math.abs(mob.getY() - pos.getY() - height) < 1e-6, "height of a mob: " + mob.getY());
                            helper.assertTrue(level.noCollision(mob), "a mob is stuck in the snow");
                            mob.discard();
                        });
            }
            return spawned[0];
        }

        @Override
        public void close() {
            while (!restore.isEmpty()) {
                restore.pop().run();
            }
        }
    }
}
