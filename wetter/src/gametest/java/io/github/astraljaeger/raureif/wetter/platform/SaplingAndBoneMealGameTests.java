package io.github.astraljaeger.raureif.wetter.platform;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.api.ClimateSource;
import io.github.astraljaeger.raureif.kern.api.SeasonInfo;
import io.github.astraljaeger.raureif.wetter.domain.CropGrowth.Remedy;
import java.io.IOException;
import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BoneMealItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.entity.player.BonemealEvent;
import net.neoforged.neoforge.event.level.BlockGrowFeatureEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.slf4j.Logger;

/**
 * Each test runs within one tick and undoes its changes through {@link Session}. The random numbers of the level start
 * from a fixed seed, so a test gives the same result every time.
 */
@GameTestHolder(WetterMod.ID)
@PrefixGameTestTemplate(false)
public final class SaplingAndBoneMealGameTests {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String TEMPLATE = "empty";
    private static final long SEED = 20261227L;

    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private static final BlockState DIRT = Blocks.DIRT.defaultBlockState();
    private static final BlockState GLASS = Blocks.GLASS.defaultBlockState();
    private static final BlockState WHEAT = Blocks.WHEAT.defaultBlockState();

    /** Chance of the last stage of a sapling, at the default slowdown of 3. */
    private static final double SPRING = 0.4 / 1.6;

    private static final double SUMMER = 1.0 / 5;
    private static final double FALL = 0.8 / 5.2;

    /** The slowest a sapling ever gets, in cold and in heat. */
    private static final double WINTER = 0.25 / 5.75;

    /** Chance that bone meal has an effect on a sapling in vanilla. */
    private static final double BONE_MEAL = 0.45;

    private SaplingAndBoneMealGameTests() {}

    @GameTest(template = TEMPLATE, skyAccess = true)
    public static void saplingsFollowTheTemperature(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            Runnable oak = session.naturalAttempt(session.level, session.pos, Blocks.OAK_SAPLING);
            session.setClimate("spring", 24);
            session.assertTrees(oak, SPRING, "spring");
            session.setClimate("summer", 24);
            session.assertTrees(oak, SUMMER, "summer");
            session.setClimate("fall", 24);
            session.assertTrees(oak, FALL, "fall");
            session.setClimate("summer", 12);
            session.assertTrees(oak, 0.5 / 1.5, "best temperature");
            session.setClimate("summer", 48);
            session.assertTrees(oak, WINTER, "desert in summer");
            session.setClimate("winter", -30);
            session.assertTrees(oak, WINTER, "winter");
            session.set(session.pos.above(8), GLASS);
            session.set(session.pos.east(2), Blocks.CAMPFIRE.defaultBlockState());
            session.assertTrees(oak, WINTER, "winter with a roof and heat");
        }
        helper.succeed();
    }

    /** At 8 degrees by day, the nights are at 2, which would be too cold. */
    @GameTest(template = TEMPLATE, skyAccess = true)
    public static void nightMakesNoDifference(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            session.setClimate("summer", 8);
            Runnable oak = session.naturalAttempt(session.level, session.pos, Blocks.OAK_SAPLING);
            for (int time : new int[] {6_000, 18_000}) {
                KernCalendar.setDayTime(session.level, time);
                session.set(session.pos, lastStage(Blocks.OAK_SAPLING));
                session.assertTrees(oak, 0.25 / 1.75, "sapling, time of day " + time); // speed 0.75
                helper.assertFalse(session.refuses(session.level, Blocks.WHEAT), "bone meal, time of day " + time);
            }
        }
        helper.succeed();
    }

    /** Most of these fire an event for a large tree first, also when they stand alone. */
    @GameTest(template = TEMPLATE, skyAccess = true)
    public static void allSaplingsAreSlowedOnce(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            session.setClimate("summer", 24);
            for (Block sapling : List.of(
                    Blocks.OAK_SAPLING,
                    Blocks.SPRUCE_SAPLING,
                    Blocks.BIRCH_SAPLING,
                    Blocks.JUNGLE_SAPLING,
                    Blocks.ACACIA_SAPLING,
                    Blocks.CHERRY_SAPLING,
                    Blocks.MANGROVE_PROPAGULE)) {
                session.assertTrees(
                        session.naturalAttempt(session.level, session.pos, sapling), SUMMER, "single " + sapling);
            }
            for (Block sapling : List.of(Blocks.SPRUCE_SAPLING, Blocks.JUNGLE_SAPLING, Blocks.DARK_OAK_SAPLING)) {
                for (BlockPos pos : fourAt(session.pos)) {
                    session.set(pos, lastStage(sapling));
                }
                // From each corner, because the game looks for the others in all directions.
                for (BlockPos pos : fourAt(session.pos)) {
                    session.assertTrees(session.naturalAttempt(session.level, pos, sapling), SUMMER, "four " + sapling);
                }
            }
        }
        helper.succeed();
    }

    /** The entry for the flowering azalea is in this source set. It never grows without bone meal, and has no stages. */
    @GameTest(template = TEMPLATE, skyAccess = true)
    public static void saplingsWithoutStagesAndDataMap(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            Runnable azalea = session.event(Blocks.FLOWERING_AZALEA);
            session.setClimate("summer", 24);
            session.assertTrees(azalea, 2.0 / 3, "own speed at 24 degrees");
            session.setClimate("winter", -30);
            session.assertTrees(azalea, 0.5 / 3, "own speed in winter");
            session.assertTrees(session.event(Blocks.AZALEA), 0.25 / 3, "no entry");
            session.assertTrees(session.event(Blocks.RED_MUSHROOM), 1, "mushroom, which is no sapling");
            session.assertTrees(session.event(Blocks.OAK_SAPLING), 0.25 / 3, "grows in its first stage");
        }
        helper.succeed();
    }

    /** It is in no tag, and grows naturally through the method for bone meal. */
    @GameTest(template = TEMPLATE, skyAccess = true)
    public static void saplingOfAnotherModFollowsTheTemperature(GameTestHelper helper) {
        SaplingBlock sapling = TestPlants.SAPLING.get();
        try (Session session = new Session(helper)) {
            ServerLevel level = session.level;
            BlockPos pos = session.pos;
            session.setClimate("winter", -30);
            Runnable natural = session.naturalAttempt(level, pos, sapling);
            helper.assertFalse(level.getBlockState(pos).is(BlockTags.SAPLINGS), "must not be in the tag");
            session.assertTrees(natural, WINTER, "natural attempt");
            session.assertTrees(
                    () -> level.getBlockState(pos).randomTick(level, pos, level.random), WINTER, "own random tick");
            session.assertTrees(
                    () -> BoneMealItem.applyBonemeal(new ItemStack(Items.BONE_MEAL), level, pos, null),
                    BONE_MEAL,
                    "bone meal");
            session.set(pos.above(3), TestPlants.MACHINE.get().defaultBlockState());
            session.assertTrees(
                    () -> level.getBlockState(pos.above(3)).randomTick(level, pos.above(3), level.random),
                    1,
                    "machine that fertilises in its random tick");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, skyAccess = true)
    public static void saplingsFollowSettingsAndDimension(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            Runnable oak = session.naturalAttempt(session.level, session.pos, Blocks.OAK_SAPLING);
            session.setClimate("winter", -30);
            ServerLevel nether = session.level.getServer().getLevel(Level.NETHER);
            session.assertTrees(
                    session.naturalAttempt(nether, session.pos, Blocks.OAK_SAPLING), SUMMER, "winter in the Nether");
            WetterConfig.SLOWDOWN.set(1.0);
            session.assertTrees(oak, 0.25 / 1.75, "slowdown 1 in winter");
            session.setClimate("summer", 24);
            session.assertTrees(oak, 1, "slowdown 1 in summer");
            session.setClimate("winter", -30);
            WetterConfig.SLOWDOWN.set(3.0);
            WetterConfig.GROWTH.set(false);
            session.assertTrees(oak, 1, "switched off in winter");
        }
        helper.succeed();
    }

    /** All in one tick and at one position, where a remembered bone meal would let the natural attempts through. */
    @GameTest(template = TEMPLATE, skyAccess = true)
    public static void boneMealAndNaturalGrowthAreKeptApart(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            ServerLevel level = session.level;
            BlockPos pos = session.pos;
            session.setClimate("winter", -30);
            Runnable natural = session.naturalAttempt(level, pos, Blocks.JUNGLE_SAPLING);
            Runnable boneMeal = () -> BoneMealItem.applyBonemeal(new ItemStack(Items.BONE_MEAL), level, pos, null);
            session.assertTrees(boneMeal, BONE_MEAL, "bone meal in winter");
            session.assertTrees(natural, boneMeal, WINTER, "natural attempts, each after bone meal");
            session.assertTrees(boneMeal, natural, BONE_MEAL, "bone meal, each after a natural attempt");

            Runnable neighbour = session.naturalAttempt(level, pos.east(3), Blocks.OAK_SAPLING);
            session.assertTrees(neighbour, boneMeal, WINTER, "natural attempts next to bone meal");
            ServerLevel nether = level.getServer().getLevel(Level.NETHER);
            Runnable otherDimension = session.naturalAttempt(nether, pos, Blocks.OAK_SAPLING);
            session.assertTrees(otherDimension, boneMeal, SUMMER, "same position in another dimension");

            // Machines of other mods often skip the item and its event.
            SaplingBlock sapling = (SaplingBlock) Blocks.JUNGLE_SAPLING;
            session.assertTrees(
                    () -> ((BonemealableBlock) sapling).performBonemeal(level, level.random, pos, level.getBlockState(pos)),
                    1,
                    "bone meal without its event");

            Consumer<BonemealEvent> otherMod = event -> event.setCanceled(true);
            NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, BonemealEvent.class, otherMod);
            try {
                session.assertTrees(boneMeal, 0, "cancelled bone meal");
                session.assertTrees(natural, boneMeal, WINTER, "natural attempts, each after cancelled bone meal");
            } finally {
                NeoForge.EVENT_BUS.unregister(otherMod);
            }
        }
        helper.succeed();
    }

    /** A second world in the same game cannot be opened here, but without any memory it cannot matter either. */
    @GameTest(template = TEMPLATE)
    public static void listenersRememberNothing(GameTestHelper helper) {
        List<Class<?>> unchangeable =
                List.of(ClimateApi.class, StackWalker.class, TagKey.class, String.class, long.class, float.class);
        for (Class<?> type : List.of(
                CropGrowthListener.class,
                SaplingListener.class,
                BoneMealListener.class,
                OutdoorGrowth.class,
                GrowthCommand.class)) {
            for (Field field : type.getDeclaredFields()) {
                String name = type.getSimpleName() + "." + field.getName();
                helper.assertTrue(Modifier.isFinal(field.getModifiers()), name + " can change");
                helper.assertTrue(unchangeable.contains(field.getType()), name + " could keep something of a world");
            }
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, skyAccess = true)
    public static void realTreeGrows(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            ServerLevel level = session.level;
            BlockPos pos = session.pos;
            // Remembers all places the tree can reach, so that it is removed afterwards.
            for (BlockPos near : BlockPos.betweenClosed(pos.offset(-4, 0, -4), pos.offset(4, 14, 4))) {
                session.set(near.immutable(), AIR);
            }
            session.set(pos.below(), DIRT);
            session.set(pos, Blocks.BIRCH_SAPLING.defaultBlockState());
            session.setClimate("summer", 24);
            int ticks = 0;
            while (level.getBlockState(pos).is(Blocks.BIRCH_SAPLING) && ticks < 2_000) {
                level.getBlockState(pos).randomTick(level, pos, level.random);
                ticks++;
            }
            helper.assertTrue(level.getBlockState(pos).is(Blocks.BIRCH_LOG), "no tree after " + ticks + " random ticks");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, skyAccess = true)
    public static void playerKeepsBoneMealInColdAndHeat(GameTestHelper helper) {
        BlockState ripe = ((CropBlock) Blocks.WHEAT).getStateForAge(CropBlock.MAX_AGE);
        try (Session session = new Session(helper)) {
            BlockState campfire = Blocks.CAMPFIRE.defaultBlockState();
            session.setClimate("winter", -13);
            List<Component> needsHeat = List.of(BoneMealListener.message(Remedy.HEATED_ROOF));
            session.click(WHEAT, false, needsHeat, "exposed at -13");
            session.click(ripe, false, List.of(), "ripe and exposed at -13");
            session.click(Blocks.OAK_SAPLING.defaultBlockState(), true, List.of(), "sapling at -13");
            session.click(Blocks.GRASS_BLOCK.defaultBlockState(), true, List.of(), "grass block at -13");
            // Is in the tag and loves the cold, both through files in this source set.
            session.click(Blocks.FERN.defaultBlockState(), true, List.of(), "crop that grows at -13");
            session.set(session.pos.east(3), campfire);
            session.click(WHEAT, false, needsHeat, "campfire without a roof at -13");
            session.set(session.pos.above(5), GLASS);
            session.click(WHEAT, true, List.of(), "greenhouse with heat at -13");
            session.set(session.pos.east(3), AIR);
            session.click(WHEAT, false, needsHeat, "greenhouse without heat at -13");

            session.setClimate("winter", 0);
            session.click(WHEAT, true, List.of(), "below glass at 0");
            session.click(ripe, false, List.of(), "ripe below glass at 0");
            session.set(session.pos.above(5), AIR);
            session.click(WHEAT, false, List.of(BoneMealListener.message(Remedy.ROOF)), "exposed at 0");

            session.setClimate("summer", 48);
            session.click(WHEAT, false, List.of(BoneMealListener.message(Remedy.SHADE)), "exposed at 48");
            session.set(session.pos.above(5), GLASS);
            session.click(WHEAT, true, List.of(), "shade at 48");
            session.setClimate("summer", 80);
            List<Component> hopeless = List.of(BoneMealListener.message(Remedy.HOPELESS));
            session.click(WHEAT, false, hopeless, "shade at 80");
            session.device(session.pos.east(12), ClimateSource.warm(12));
            session.click(WHEAT, false, hopeless, "shade and something warm at 80");
            session.device(session.pos.east(12), ClimateSource.cold(12));
            session.click(WHEAT, true, List.of(), "shade and something cold at 80");
            session.set(session.pos.above(5), AIR);
            session.click(WHEAT, false, hopeless, "something cold without a roof at 80");
            session.device(session.pos.east(12));

            for (String season : List.of("spring", "summer", "fall", "winter")) {
                session.setClimate(season, 24);
                session.click(WHEAT, true, List.of(), "exposed at 24 in " + season);
            }
            session.setClimate("winter", -13);
            WetterConfig.GROWTH.set(false);
            session.click(WHEAT, true, List.of(), "switched off at -13");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, skyAccess = true)
    public static void dispenserKeepsBoneMealInTheCold(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            BlockPos crop = session.pos.east();
            session.set(crop.below(), Blocks.FARMLAND.defaultBlockState());
            session.set(
                    session.pos,
                    Blocks.DISPENSER.defaultBlockState().setValue(DispenserBlock.FACING, Direction.EAST));
            DispenserBlockEntity dispenser = (DispenserBlockEntity) session.level.getBlockEntity(session.pos);
            session.restore.push(dispenser::clearContent); // or it drops its items when it is removed
            dispenser.setItem(0, new ItemStack(Items.BONE_MEAL, 3));
            session.setClimate("winter", 0);
            session.dispense(dispenser, crop, 3, false, "exposed in the cold");
            session.set(crop.above(4), GLASS);
            session.dispense(dispenser, crop, 2, true, "below glass in the cold");
            session.set(crop.above(4), AIR);
            session.setClimate("summer", 24);
            session.dispense(dispenser, crop, 1, true, "exposed in summer");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, skyAccess = true)
    public static void onlyCropsRefuseBoneMeal(GameTestHelper helper) {
        List<Block> crops = List.of(
                Blocks.WHEAT,
                Blocks.CARROTS,
                Blocks.POTATOES,
                Blocks.BEETROOTS,
                Blocks.TORCHFLOWER_CROP,
                Blocks.PITCHER_CROP,
                Blocks.MELON_STEM,
                Blocks.PUMPKIN_STEM,
                Blocks.SWEET_BERRY_BUSH,
                Blocks.CAVE_VINES,
                Blocks.COCOA,
                TestPlants.CROP.get());
        List<Block> others = List.of(
                Blocks.OAK_SAPLING,
                Blocks.AZALEA,
                Blocks.MOSS_BLOCK,
                Blocks.SUNFLOWER,
                Blocks.BAMBOO,
                Blocks.TWISTING_VINES,
                Blocks.RED_MUSHROOM);
        try (Session session = new Session(helper)) {
            session.set(session.pos.below(), Blocks.FARMLAND.defaultBlockState());
            session.setClimate("winter", -30);
            for (Block crop : crops) {
                helper.assertTrue(session.refuses(session.level, crop), "must refuse bone meal: " + crop);
            }
            session.set(session.pos.above(), Blocks.WATER.defaultBlockState()); // kelp needs it to grow
            helper.assertFalse(session.refuses(session.level, Blocks.KELP), "kelp under water");
            session.set(session.pos.above(), AIR);
            for (Block other : others) {
                helper.assertFalse(session.refuses(session.level, other), "must accept bone meal: " + other);
            }
            ServerLevel nether = session.level.getServer().getLevel(Level.NETHER);
            helper.assertFalse(session.refuses(nether, Blocks.WHEAT), "must accept bone meal in the Nether");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, skyAccess = true)
    public static void nothingChangesWhileRaureifIsOff(GameTestHelper helper) {
        ClimateApi switchedOff = (ClimateApi) Proxy.newProxyInstance(
                ClimateApi.class.getClassLoader(), new Class<?>[] {ClimateApi.class}, (proxy, method, arguments) -> {
                    if (method.getName().equals("isActive")) {
                        return false;
                    }
                    throw new AssertionError("must not be called while Raureif is off: " + method);
                });
        try (Session session = new Session(helper)) {
            session.setClimate("winter", -30);
            session.set(session.pos, lastStage(Blocks.OAK_SAPLING));
            BlockGrowFeatureEvent tree =
                    new BlockGrowFeatureEvent(session.level, session.level.random, session.pos, null);
            for (int i = 0; i < 1000; i++) {
                new SaplingListener(switchedOff).onGrow(tree);
            }
            helper.assertFalse(tree.isCanceled(), "tree while off");
            BonemealEvent boneMeal = session.boneMealEvent(session.level, WHEAT);
            new BoneMealListener(switchedOff).onBoneMeal(boneMeal);
            helper.assertFalse(boneMeal.isCanceled(), "bone meal while off");

            // The same events with the real climate, to prove that the checks above can fail.
            new BoneMealListener(ClimateApi.get()).onBoneMeal(boneMeal);
            helper.assertTrue(boneMeal.isCanceled(), "bone meal while on");
            session.set(session.pos, lastStage(Blocks.OAK_SAPLING));
            for (int i = 0; i < 1000; i++) {
                new SaplingListener(ClimateApi.get()).onGrow(tree);
            }
            helper.assertTrue(tree.isCanceled(), "tree while on");
        }
        helper.succeed();
    }

    /** Players without this mod get the texts from the server, so they must not differ from the language file. */
    @GameTest(template = TEMPLATE)
    public static void messagesMatchLanguageFile(GameTestHelper helper) throws IOException {
        try (InputStreamReader reader = new InputStreamReader(
                WetterMod.class.getResourceAsStream("/assets/raureif_wetter/lang/en_us.json"), StandardCharsets.UTF_8)) {
            JsonObject texts = JsonParser.parseReader(reader).getAsJsonObject();
            for (Remedy remedy : Remedy.values()) {
                if (remedy != Remedy.NONE) {
                    TranslatableContents message =
                            (TranslatableContents) BoneMealListener.message(remedy).getContents();
                    helper.assertValueEqual(
                            message.getFallback(), texts.get(message.getKey()).getAsString(), "message for " + remedy);
                }
            }
        }
        helper.succeed();
    }

    /**
     * Lets the game run the random ticks of one chunk, without waiting in between. A sapling passes two stages with a
     * chance of 1 in 7 per random tick, which comes every 4096 / 3 game ticks: 15.9 minutes in vanilla. The limits are
     * at least three standard errors, and the fixed seed makes the result the same every time.
     */
    @GameTest(template = TEMPLATE, skyAccess = true)
    public static void saplingsTakeThreeTimesAsLongInSummer(GameTestHelper helper) {
        double vanilla = 14 * 4096 / 3.0 / 20 / 60;
        try (Session session = new Session(helper)) {
            session.setClimate("summer", 24);
            WetterConfig.GROWTH.set(false);
            assertMinutes(helper, new TreeFarm(session, false).averageMinutes(16), vanilla, 0.05, "vanilla");
            WetterConfig.GROWTH.set(true);
            assertMinutes(helper, new TreeFarm(session, false).averageMinutes(16), vanilla * 3, 0.05, "24 degrees");
            session.setClimate("winter", -30);
            assertMinutes(helper, new TreeFarm(session, false).averageMinutes(4), vanilla * 12, 0.1, "winter");
            // Whichever of four saplings is first grows the tree. The average time of the first of four is the
            // integral of P(one sapling takes longer than t)^4, which gives these numbers.
            session.setClimate("summer", 24);
            assertMinutes(helper, new TreeFarm(session, true).averageMinutes(80), 16.3, 0.1, "summer, 2x2");
            WetterConfig.GROWTH.set(false);
            assertMinutes(helper, new TreeFarm(session, true).averageMinutes(80), 6.4, 0.1, "vanilla, 2x2");
        }
        helper.succeed();
    }

    private static void assertMinutes(
            GameTestHelper helper, double actual, double expected, double limit, String name) {
        helper.assertTrue(
                Math.abs(actual - expected) <= limit * expected,
                name + ": expected " + expected + " minutes, was " + actual);
    }

    private static BlockState lastStage(Block sapling) {
        return sapling.defaultBlockState().setValue(SaplingBlock.STAGE, 1);
    }

    private static List<BlockPos> fourAt(BlockPos corner) {
        return List.of(corner, corner.east(), corner.south(), corner.east().south());
    }

    /** A chunk full of saplings, high above the ground. Trees are counted, but not built. */
    private static final class TreeFarm {
        private static final int RANDOM_TICK_SPEED = 3;
        private static final int TICKS_PER_MINUTE = 20 * 60;

        private final ServerLevel level;
        private final LevelChunk chunk;
        private final Block sapling;
        private final List<Tree> trees = new ArrayList<>();
        private final Map<BlockPos, Tree> treeAt = new HashMap<>();

        /** The saplings of one tree, the number of times it has grown, and the tick it was last planted. */
        private static final class Tree {
            private final List<BlockPos> saplings;
            private int grown;
            private long planted;

            Tree(List<BlockPos> saplings) {
                this.saplings = saplings;
            }
        }

        /** @param large 2x2 dark oaks with a gap between them, instead of single oaks */
        TreeFarm(Session session, boolean large) {
            level = session.level;
            sapling = large ? Blocks.DARK_OAK_SAPLING : Blocks.OAK_SAPLING;
            ChunkPos center = new ChunkPos(session.pos.offset(120_000, 0, 0));
            // Saplings do not grow next to chunks that are not loaded.
            for (int x = -1; x <= 1; x++) {
                for (int z = -1; z <= 1; z++) {
                    level.getChunk(center.x + x, center.z + z);
                }
            }
            chunk = level.getChunk(center.x, center.z);
            int distance = large ? 3 : 1;
            for (int x = 0; x < 16; x++) {
                for (int z = 0; z < 16; z++) {
                    BlockPos pos = center.getBlockAt(x, 193, z);
                    session.set(pos.below(), DIRT);
                    session.set(pos, AIR);
                }
            }
            for (int x = 0; x + distance <= 16; x += distance) {
                for (int z = 0; z + distance <= 16; z += distance) {
                    BlockPos corner = center.getBlockAt(x, 193, z);
                    Tree tree = new Tree(large ? fourAt(corner) : List.of(corner));
                    trees.add(tree);
                    tree.saplings.forEach(pos -> treeAt.put(pos, tree));
                    plant(tree);
                }
            }
            session.seedRandom();
        }

        private void plant(Tree tree) {
            for (BlockPos pos : tree.saplings) {
                level.setBlock(pos, sapling.defaultBlockState(), Session.FLAGS);
            }
        }

        /** Grows every tree the same number of times, so that slow ones are not left out of the average. */
        double averageMinutes(int timesPerTree) {
            long started = System.nanoTime();
            long[] tick = {0};
            int[] unfinished = {trees.size()};
            // Sum of all growing times, and of their squares.
            double[] sums = new double[2];
            Consumer<BlockGrowFeatureEvent> onGrow = event -> {
                Tree tree = treeAt.get(event.getPos());
                if (tree == null) {
                    return;
                }
                event.setCanceled(true);
                if (tree.grown < timesPerTree) {
                    double minutes = (tick[0] - tree.planted) / (double) TICKS_PER_MINUTE;
                    sums[0] += minutes;
                    sums[1] += minutes * minutes;
                    if (++tree.grown == timesPerTree) {
                        unfinished[0]--;
                    }
                }
                tree.planted = tick[0];
                plant(tree);
            };
            // Last, so it only sees what this mod lets through.
            NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, BlockGrowFeatureEvent.class, onGrow);
            try {
                while (unfinished[0] > 0) {
                    tick[0]++;
                    level.tickChunk(chunk, RANDOM_TICK_SPEED);
                    if (tick[0] > 20_000_000) {
                        throw new IllegalStateException("The saplings do not grow");
                    }
                }
            } finally {
                NeoForge.EVENT_BUS.unregister(onGrow);
            }
            int count = trees.size() * timesPerTree;
            double average = sums[0] / count;
            double error = Math.sqrt((sums[1] / count - average * average) / count);
            LOGGER.info(String.format(
                    Locale.ROOT,
                    "Trees took %.2f minutes on average, standard error %.2f, %d trees, %d game ticks in %d ms",
                    average,
                    error,
                    count,
                    tick[0],
                    (System.nanoTime() - started) / 1_000_000));
            return average;
        }
    }

    /**
     * A place under the open sky at noon, with the default settings whatever the config file says. On close, also after
     * a failure, all changes are undone.
     */
    private static final class Session implements AutoCloseable {
        /** Nothing around it is updated, so nothing flows, falls or breaks. */
        private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

        private static final int ATTEMPTS = 10_000;

        private final GameTestHelper helper;
        private final ServerLevel level;
        private final BlockPos pos;
        private final Deque<Runnable> restore = new ArrayDeque<>();

        Session(GameTestHelper helper) {
            this.helper = helper;
            level = helper.getLevel();
            pos = helper.absolutePos(BlockPos.ZERO).atY(150);
            TestChunks.settle(helper, pos.offset(-8, 0, -8), pos.offset(8, 0, 8));
            boolean growth = WetterConfig.GROWTH.getAsBoolean();
            double slowdown = WetterConfig.SLOWDOWN.getAsDouble();
            long dayTime = level.getDayTime();
            restore.push(KernCalendar.rememberDay(level));
            restore.push(() -> {
                TestClimate.fix(null);
                WetterConfig.GROWTH.set(growth);
                WetterConfig.SLOWDOWN.set(slowdown);
                KernCalendar.setDayTime(level, dayTime);
                level.getServer().getAllLevels().forEach(each -> each.random.setSeed(
                        RandomSource.create().nextLong()));
            });
            override(KernCalendar.setting("calendar.seasonLengthDays"), 36);
            WetterConfig.GROWTH.set(WetterConfig.GROWTH.getDefault());
            WetterConfig.SLOWDOWN.set(WetterConfig.SLOWDOWN.getDefault());
            // Saplings need light.
            KernCalendar.setDayTime(level, 6_000);
            seedRandom();
        }

        /** Fixes the chance of growth as well as the places the game picks for random ticks. */
        void seedRandom() {
            level.getServer().getAllLevels().forEach(each -> each.random.setSeed(SEED));
            ObfuscationReflectionHelper.setPrivateValue(Level.class, level, (int) SEED, "randValue");
        }

        /**
         * The middle of a season, and an exact temperature by day everywhere. In the middle of summer and winter, the
         * date changes nothing else. In spring it adds a fifth, and in fall it takes a fifth away.
         */
        void setClimate(String season, float celsius) {
            setDate(season, 19);
            TestClimate.fix(celsius);
        }

        void setDate(String season, int day) {
            level.getServer()
                    .getCommands()
                    .performPrefixedCommand(
                            level.getServer().createCommandSourceStack().withSuppressedOutput(),
                            "raureif season set " + season + " " + day);
            SeasonInfo date = ClimateApi.get().season(level);
            helper.assertValueEqual(
                    date.season().name().toLowerCase(Locale.ROOT) + " " + date.dayOfSeason(), season + " " + day, "date");
        }

        <T> void override(ModConfigSpec.ConfigValue<T> setting, T value) {
            T previous = setting.get();
            restore.push(() -> setting.set(previous));
            setting.set(value); // in memory only
        }

        void device(BlockPos at, ClimateSource... sources) {
            restore.push(() -> ClimateApi.get().setSources(level, at));
            ClimateApi.get().setSources(level, at, sources);
        }

        void set(BlockPos target, BlockState state) {
            set(level, target, state);
        }

        void set(ServerLevel where, BlockPos target, BlockState state) {
            BlockState previous = where.getBlockState(target);
            restore.push(() -> where.setBlock(target, previous, FLAGS));
            where.setBlock(target, state, FLAGS);
        }

        /** Places a sapling in its last stage. Each run is what the game does when a random tick makes it grow. */
        Runnable naturalAttempt(ServerLevel where, BlockPos target, Block sapling) {
            BlockState state = lastStage(sapling);
            set(where, target, state);
            return () -> ((SaplingBlock) sapling).advanceTree(where, target, state, where.random);
        }

        /** Places a plant. Each run fires the event for it, as other mods do for their plants. */
        Runnable event(Block plant) {
            return () -> {
                level.setBlock(pos, plant.defaultBlockState(), FLAGS);
                EventHooks.fireBlockGrowFeature(level, level.random, pos, null);
            };
        }

        void assertTrees(Runnable attempt, double expected, String name) {
            assertTrees(attempt, () -> {}, expected, name);
        }

        /**
         * Checks which share of attempts would grow a tree. The limit is four standard errors, and every other speed of
         * the table is further away.
         *
         * @param before runs before each attempt, and is not counted
         */
        void assertTrees(Runnable attempt, Runnable before, double expected, String name) {
            set(pos, level.getBlockState(pos)); // puts it back if a plant is changed
            seedRandom();
            int[] trees = {0};
            boolean[] counting = {false};
            // Last, so it only sees what this mod lets through. An event that cannot grow a tree is not counted.
            Consumer<BlockGrowFeatureEvent> counter = event -> {
                if (!isLargeTreeWithoutSaplings(event)) {
                    event.setCanceled(true);
                    trees[0] += counting[0] ? 1 : 0;
                }
            };
            NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, BlockGrowFeatureEvent.class, counter);
            try {
                for (int i = 0; i < ATTEMPTS; i++) {
                    counting[0] = false;
                    before.run();
                    counting[0] = true;
                    attempt.run();
                }
            } finally {
                NeoForge.EVENT_BUS.unregister(counter);
            }
            double actual = trees[0] / (double) ATTEMPTS;
            double limit = 4 * Math.sqrt(expected * (1 - expected) / ATTEMPTS);
            helper.assertTrue(
                    Math.abs(actual - expected) <= limit, name + ": expected a share of " + expected + ", was " + actual);
        }

        private static boolean isLargeTreeWithoutSaplings(BlockGrowFeatureEvent event) {
            if (event.getFeature() == null) {
                return false;
            }
            String tree = event.getFeature().unwrapKey().orElseThrow().location().getPath();
            boolean large = tree.startsWith("mega_") || tree.equals("dark_oak");
            Block sapling = event.getLevel().getBlockState(event.getPos()).getBlock();
            // The tests either place one sapling or four of them.
            return large
                    && Direction.Plane.HORIZONTAL.stream()
                            .noneMatch(side -> event.getLevel()
                                    .getBlockState(event.getPos().relative(side))
                                    .is(sapling));
        }

        /** Uses bone meal on a plant like a player who clicks on it. */
        void click(BlockState plant, boolean used, List<Component> messages, String name) {
            // Remembers the place above, because some plants grow into it.
            set(pos.above(), AIR);
            set(pos.below(), plant.is(BlockTags.CROPS) ? Blocks.FARMLAND.defaultBlockState() : DIRT);
            set(pos, plant);
            List<Component> received = new ArrayList<>();
            Player player = new Player(level, pos, 0f, new GameProfile(new UUID(0, 1), "bone-meal-test")) {
                @Override
                public boolean isSpectator() {
                    return false;
                }

                @Override
                public boolean isCreative() {
                    return false;
                }

                @Override
                public void displayClientMessage(Component message, boolean actionBar) {
                    helper.assertTrue(actionBar, "the message must not go to the chat");
                    received.add(message);
                }
            };
            ItemStack boneMeal = new ItemStack(Items.BONE_MEAL, 5);
            player.setItemInHand(InteractionHand.MAIN_HAND, boneMeal);
            InteractionResult result = boneMeal.useOn(new UseOnContext(
                    player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false)));
            helper.assertValueEqual(boneMeal.getCount(), used ? 4 : 5, "bone meal left, " + name);
            helper.assertValueEqual(result.consumesAction(), used, "used, " + name);
            helper.assertValueEqual(received, messages, "messages, " + name);
            if (plant.is(BlockTags.CROPS)) {
                helper.assertValueEqual(level.getBlockState(pos) != plant, used, "has grown, " + name);
            }
        }

        void dispense(DispenserBlockEntity dispenser, BlockPos crop, int left, boolean grows, String name) {
            set(crop, WHEAT);
            level.getBlockState(pos).tick(level, pos, level.random);
            helper.assertValueEqual(dispenser.getItem(0).getCount(), left, "bone meal left, " + name);
            helper.assertValueEqual(level.getBlockState(crop) != WHEAT, grows, "has grown, " + name);
        }

        boolean refuses(ServerLevel where, Block plant) {
            BonemealEvent event = NeoForge.EVENT_BUS.post(boneMealEvent(where, plant.defaultBlockState()));
            // Otherwise the game refuses it anyway, and the test proves nothing.
            helper.assertTrue(event.isValidBonemealTarget(), "the test must place this so that it can grow: " + plant);
            return event.isCanceled();
        }

        BonemealEvent boneMealEvent(ServerLevel where, BlockState plant) {
            set(where, pos, plant);
            return new BonemealEvent(null, where, pos, plant, new ItemStack(Items.BONE_MEAL));
        }

        @Override
        public void close() {
            TestChunks.removeLamps(helper, pos.offset(-8, -8, -8), pos.offset(8, 8, 8));
            while (!restore.isEmpty()) {
                restore.pop().run();
            }
        }
    }
}
