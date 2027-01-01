package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.wetter.api.HailDamageCropEvent;
import io.github.astraljaeger.raureif.wetter.domain.PlannedEvent;
import io.github.astraljaeger.raureif.wetter.domain.WeatherEvent;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.AttachedStemBlock;
import net.minecraft.world.level.block.BeetrootBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.ObserverBlock;
import net.minecraft.world.level.block.PitcherCropBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.TorchflowerCropBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** What hail does to crops, and the ice it leaves. {@link EventSession} undoes everything. */
@GameTestHolder(WetterMod.ID)
@PrefixGameTestTemplate(false)
public final class HailGameTests {
    private static final String TEMPLATE = "empty";
    private static final String BATCH = "hail";

    /** Shorter than a real one, so that the tests are fast. Each column still gets its turn. */
    private static final int STORM = 300;

    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private static final BlockState STONE = Blocks.STONE.defaultBlockState();
    private static final BlockState FARMLAND = Blocks.FARMLAND.defaultBlockState();
    private static final BlockState RIPE = Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 7);
    private static final BlockState HIT = RIPE.setValue(CropBlock.AGE, 6);

    private HailGameTests() {}

    /** All plants of the game at every age, next to each other. Everything else in the chunk stays exactly as it is. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void eachCropLosesOneStage(GameTestHelper helper) {
        try (EventSession session = new EventSession(helper)) {
            Map<BlockPos, BlockState> after = new LinkedHashMap<>();
            session.floor(-1, FARMLAND);
            Field field = new Field(session, after);
            for (Block crop : List.of(Blocks.WHEAT, Blocks.CARROTS, Blocks.POTATOES, TestPlants.CROP.get())) {
                field.addAges(crop, CropBlock.AGE, 0, 7);
            }
            field.addAges(Blocks.BEETROOTS, BeetrootBlock.AGE, 0, 3);
            field.addAges(Blocks.TORCHFLOWER_CROP, TorchflowerCropBlock.AGE, 0, 1);
            field.addAges(Blocks.MELON_STEM, StemBlock.AGE, 0, 7);
            field.addAges(Blocks.PUMPKIN_STEM, StemBlock.AGE, 0, 7);
            field.addAges(Blocks.SWEET_BERRY_BUSH, SweetBerryBushBlock.AGE, 0, 3);
            // Hangs on a log, with another one below it.
            for (int age = 0; age <= 2; age++) {
                BlockState cocoa = Blocks.COCOA
                        .defaultBlockState()
                        .setValue(CocoaBlock.AGE, age)
                        .setValue(CocoaBlock.FACING, Direction.EAST);
                BlockPos pos = field.next();
                field.next(); // the log
                for (int y = 0; y < 2; y++) {
                    session.set(pos.east().above(y), Blocks.JUNGLE_LOG.defaultBlockState());
                    field.add(pos.above(y), cocoa, cocoa.setValue(CocoaBlock.AGE, Math.max(0, age - 1)));
                }
            }
            for (int age = 0; age <= 4; age++) {
                BlockState lower = Blocks.PITCHER_CROP.defaultBlockState().setValue(PitcherCropBlock.AGE, age);
                BlockState upper = lower.setValue(PitcherCropBlock.HALF, DoubleBlockHalf.UPPER);
                int then = Math.max(0, age - 1);
                BlockPos pos = field.next();
                field.add(pos, lower, lower.setValue(PitcherCropBlock.AGE, then));
                if (age >= 3) {
                    field.add(pos.above(), upper, then >= 3 ? upper.setValue(PitcherCropBlock.AGE, then) : AIR);
                }
            }
            // A stem with its fruit, and plants without stages of their own.
            BlockPos stem = field.next();
            session.set(stem, Blocks.ATTACHED_MELON_STEM
                    .defaultBlockState()
                    .setValue(AttachedStemBlock.FACING, Direction.EAST));
            session.set(field.next(), Blocks.MELON.defaultBlockState());
            helper.assertValueEqual(session.level.getBlockState(stem.east()).getBlock(), Blocks.MELON, "fruit");
            for (BlockState other : List.of(
                    Blocks.SUGAR_CANE.defaultBlockState().setValue(BlockStateProperties.AGE_15, 9),
                    Blocks.NETHER_WART.defaultBlockState().setValue(BlockStateProperties.AGE_3, 3),
                    Blocks.CACTUS.defaultBlockState().setValue(BlockStateProperties.AGE_15, 9),
                    Blocks.OAK_SAPLING.defaultBlockState().setValue(BlockStateProperties.STAGE, 1),
                    Blocks.BAMBOO.defaultBlockState().setValue(BlockStateProperties.AGE_1, 1),
                    Blocks.TORCHFLOWER.defaultBlockState(),
                    Blocks.CAVE_VINES.defaultBlockState().setValue(BlockStateProperties.AGE_25, 20),
                    Blocks.DANDELION.defaultBlockState(),
                    Blocks.GLASS.defaultBlockState(),
                    TestPlants.GLASS.get().defaultBlockState())) {
                session.set(field.next(), other);
            }

            session.join(session.at(8, 0, 8));
            session.rule(GameRules.RULE_DOMOBLOOT, false); // no ice, to see all other items
            List<HailDamageCropEvent> events = new ArrayList<>();
            session.listen(HailDamageCropEvent.class, events::add);
            Map<BlockPos, BlockState> before = snapshot(session);
            session.hail(STORM);
            before.forEach((pos, state) -> helper.assertValueEqual(
                    session.level.getBlockState(pos), after.getOrDefault(pos, state), "was " + state + " at " + pos));
            helper.assertValueEqual(session.items(), List.of(), "dropped items");
            // The other half has no event of its own.
            long changed = after.entrySet().stream()
                    .filter(each -> before.get(each.getKey()) != each.getValue()
                            && !isUpperHalf(before.get(each.getKey())))
                    .count();
            helper.assertTrue(changed > 50, "crops in this test: " + changed);
            helper.assertValueEqual((long) events.size(), changed, "events");
            for (HailDamageCropEvent event : events) {
                helper.assertTrue(
                        event.getLevel() == session.level
                                && event.getState() == before.get(event.getPos())
                                && event.getNewState() == after.get(event.getPos()),
                        "event of " + event.getState());
            }

            // Down to the first stage, and never further.
            for (int storm = 0; storm < 9; storm++) {
                session.hail(STORM);
            }
            after.forEach((pos, state) -> {
                BlockState last = session.level.getBlockState(pos);
                helper.assertTrue(
                        last.isAir() == isUpperHalf(before.get(pos)) && CropStages.earlier(last) == null,
                        "after many storms: " + last);
            });
            events.clear();
            session.hail(STORM);
            helper.assertValueEqual(events.size(), 0, "crops in their first stage are not even asked about");
            helper.assertValueEqual(session.items(), List.of(), "dropped items after many storms");
        }
        helper.succeed();
    }

    private static boolean isUpperHalf(BlockState state) {
        return state.is(Blocks.PITCHER_CROP) && state.getValue(PitcherCropBlock.HALF) == DoubleBlockHalf.UPPER;
    }

    /** Places plants one after the other in every other row. */
    private static final class Field {
        private final EventSession session;
        private final Map<BlockPos, BlockState> after;
        private int number;

        Field(EventSession session, Map<BlockPos, BlockState> after) {
            this.session = session;
            this.after = after;
        }

        BlockPos next() {
            BlockPos pos = session.at(number % 16, 0, number / 16);
            session.helper.assertTrue(number < 256, "too many plants");
            number++;
            return pos;
        }

        void add(BlockPos pos, BlockState state, BlockState expected) {
            session.set(pos, state);
            after.put(pos, expected);
        }

        void addAges(Block crop, IntegerProperty property, int first, int last) {
            for (int age = first; age <= last; age++) {
                BlockState state = crop.defaultBlockState().setValue(property, age);
                add(next(), state, state.setValue(property, Math.max(first, age - 1)));
            }
        }
    }

    private static Map<BlockPos, BlockState> snapshot(EventSession session) {
        Map<BlockPos, BlockState> blocks = new LinkedHashMap<>();
        for (BlockPos pos : BlockPos.betweenClosed(session.at(0, -5, 0), session.at(15, 12, 15))) {
            blocks.put(pos.immutable(), session.level.getBlockState(pos));
        }
        return blocks;
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void cropsOfOtherModsCountInTheirOwnWay(GameTestHelper helper) {
        BlockState sparse = TestPlants.SPARSE_CROP.get().defaultBlockState().setValue(TestPlants.SparseCrop.RED, true);
        assertStages(
                helper,
                sparse.setValue(TestPlants.SparseCrop.GROWTH, 7),
                sparse.setValue(TestPlants.SparseCrop.GROWTH, 3),
                sparse.setValue(TestPlants.SparseCrop.GROWTH, 0));
        BlockState offset = TestPlants.OFFSET_PLANT.get().defaultBlockState();
        assertStages(
                helper,
                offset.setValue(TestPlants.OffsetPlant.AGE, 5),
                offset.setValue(TestPlants.OffsetPlant.AGE, 4),
                offset.setValue(TestPlants.OffsetPlant.AGE, 3),
                offset.setValue(TestPlants.OffsetPlant.AGE, 2));
        BlockState gappy = TestPlants.GAPPY_PLANT.get().defaultBlockState();
        assertStages(
                helper,
                gappy.setValue(TestPlants.GappyPlant.AGE, 9),
                gappy.setValue(TestPlants.GappyPlant.AGE, 4),
                gappy.setValue(TestPlants.GappyPlant.AGE, 1));

        // If in doubt, nothing.
        assertStages(
                helper, TestPlants.BACKWARDS_CROP.get().defaultBlockState().setValue(CropBlock.AGE, 5));
        for (DoubleBlockHalf half : DoubleBlockHalf.values()) {
            assertStages(
                    helper,
                    TestPlants.TALL_PLANT
                            .get()
                            .defaultBlockState()
                            .setValue(TestPlants.TallPlant.AGE, 3)
                            .setValue(TestPlants.TallPlant.HALF, half));
        }
        // In the tag for crops, but also in the one that protects them.
        BlockState vines = Blocks.CAVE_VINES.defaultBlockState().setValue(BlockStateProperties.AGE_25, 9);
        helper.assertTrue(vines.is(BoneMealListener.CROPS) && vines.is(CropStages.HAIL_PROOF), "tags");
        assertStages(helper, vines);
        // In the tag, but without an age.
        assertStages(helper, Blocks.FERN.defaultBlockState());
        helper.succeed();
    }

    /** Such an error must not stop the server, and is only logged once. */
    @GameTest(template = TEMPLATE)
    public static void aCropWithAnErrorIsLeftAlone(GameTestHelper helper) {
        TestPlants.BrokenCrop crop = TestPlants.BROKEN_CROP.get();
        BlockState ripe = crop.defaultBlockState().setValue(CropBlock.AGE, 7);
        assertStages(helper, ripe);
        helper.assertValueEqual(crop.asked, 1, "times it was asked");
        helper.succeed();
    }

    /** From the last to the first. */
    private static void assertStages(GameTestHelper helper, BlockState... stages) {
        for (int i = 0; i < stages.length; i++) {
            BlockState expected = i + 1 < stages.length ? stages[i + 1] : null;
            helper.assertTrue(
                    CropStages.earlier(stages[i]) == expected,
                    stages[i] + " becomes " + CropStages.earlier(stages[i]) + " and not " + expected);
        }
    }

    /** The same places as for Kern, which asks the height map that the game uses for rain. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void whatCountsAsRoof(GameTestHelper helper) {
        BlockState slab = Blocks.STONE_SLAB.defaultBlockState();
        BlockState trapdoor = Blocks.OAK_TRAPDOOR.defaultBlockState();
        Map<BlockState, Boolean> roofs = new LinkedHashMap<>();
        roofs.put(Blocks.GLASS.defaultBlockState(), true);
        roofs.put(TestPlants.GLASS.get().defaultBlockState(), true);
        roofs.put(Blocks.TINTED_GLASS.defaultBlockState(), true);
        roofs.put(Blocks.GLASS_PANE.defaultBlockState(), true);
        roofs.put(Blocks.IRON_BARS.defaultBlockState(), true);
        roofs.put(Blocks.OAK_LEAVES.defaultBlockState(), true);
        roofs.put(Blocks.WATER.defaultBlockState(), true);
        roofs.put(slab, true);
        roofs.put(slab.setValue(SlabBlock.TYPE, SlabType.TOP), true);
        roofs.put(trapdoor, true);
        roofs.put(trapdoor.setValue(TrapDoorBlock.OPEN, true), true);
        roofs.put(Blocks.WHITE_CARPET.defaultBlockState(), false);
        roofs.put(Blocks.SNOW.defaultBlockState(), false);
        roofs.put(Blocks.TORCH.defaultBlockState(), false);
        roofs.put(Blocks.RAIL.defaultBlockState(), false);
        roofs.put(Blocks.COBWEB.defaultBlockState(), false);
        roofs.put(Blocks.TRIPWIRE.defaultBlockState(), false);
        roofs.put(AIR, false);
        try (EventSession session = new EventSession(helper)) {
            session.floor(-1, FARMLAND);
            session.join(session.at(8, 0, 8));
            int x = 0;
            for (BlockState roof : roofs.keySet()) {
                for (int height : new int[] {1, 9}) {
                    BlockPos pos = session.at(x % 16, 0, x / 16 * 2 + height / 9);
                    session.set(pos, RIPE);
                    session.set(pos.above(height), roof);
                }
                x++;
            }
            session.hail(STORM);
            x = 0;
            for (Map.Entry<BlockState, Boolean> roof : roofs.entrySet()) {
                for (int height : new int[] {1, 9}) {
                    BlockPos pos = session.at(x % 16, 0, x / 16 * 2 + height / 9);
                    String name = roof.getKey() + " " + height + " above";
                    helper.assertValueEqual(
                            ClimateApi.get().isSheltered(session.level, pos), roof.getValue(), "roof for Kern: " + name);
                    helper.assertValueEqual(
                            session.level.getBlockState(pos), roof.getValue() ? RIPE : HIT, "wheat below " + name);
                    helper.assertValueEqual(
                            session.level.getBlockState(pos.above(height)), roof.getKey(), "the roof itself: " + name);
                }
                x++;
            }
        }
        helper.succeed();
    }

    /** Where it would snow, or never rains, there is no hail either. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void hailFallsWhereRainWould(GameTestHelper helper) {
        try (EventSession session = new EventSession(helper)) {
            session.floor(-1, FARMLAND);
            session.join(session.at(8, 0, 8));
            BlockPos pos = session.at(3, 0, 3);
            session.set(pos, RIPE);
            TestClimate.fix(0f);
            session.hail(STORM);
            helper.assertValueEqual(session.level.getBlockState(pos), RIPE, "at 0 degrees");
            helper.assertValueEqual(session.items().size(), 0, "ice at 0 degrees");
            TestClimate.fix(5f);
            KernCalendar.setDayTime(session.level, 14_000);
            session.hail(STORM);
            helper.assertValueEqual(session.level.getBlockState(pos), RIPE, "at 5 degrees by day, at night");
            TestClimate.fix(15f);
            session.setBiome(Biomes.DESERT);
            session.hail(STORM);
            helper.assertValueEqual(session.level.getBlockState(pos), RIPE, "in a desert");
            session.setBiome(Biomes.PLAINS);
            session.override(WetterConfig.RAIN, false);
            session.hail(STORM);
            helper.assertFalse(session.level.getLevelData().isRaining(), "rain while it is switched off");
            helper.assertValueEqual(session.level.getBlockState(pos), HIT, "without the rain of Wetter");
        }
        helper.succeed();
    }

    /** WEA-4 counts on it. Also with a restart, a pause, two players and a real storm. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void eachColumnIsHitOncePerStorm(GameTestHelper helper) {
        for (int duration : new int[] {STORM, 3_601}) {
            try (EventSession session = new EventSession(helper)) {
                session.floor(-1, FARMLAND);
                session.floor(0, RIPE);
                session.join(session.at(1, 0, 1));
                session.join(session.at(14, 0, 14));
                session.begin(WeatherEvent.HAIL, duration);
                session.step(duration / 3);
                int hit = count(session, HIT);
                helper.assertTrue(Math.abs(hit - 256 / 3) <= 2, "hit after a third: " + hit);
                session.freeze(true);
                session.step(100);
                helper.assertValueEqual(count(session, HIT), hit, "hit while the calendar stands still");
                session.freeze(false);
                session.restart();
                helper.assertTrue(session.level.isRaining(), "it must rain");
                session.step(duration - duration / 3 - 1);
                helper.assertValueEqual(count(session, HIT), 256, "hit once");
                session.step(1);
                helper.assertTrue(session.schedule().current(session.time()).isEmpty(), "must be over");
                session.step(500);
                helper.assertValueEqual(count(session, HIT), 256, "after the storm");
            }
        }
        helper.succeed();
    }

    private static int count(EventSession session, BlockState state) {
        int count = 0;
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                count += session.level.getBlockState(session.at(x, 0, z)) == state ? 1 : 0;
            }
        }
        return count;
    }

    /** Nobody loses anything while away, and nothing is made up for later. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void onlyNearPlayers(GameTestHelper helper) {
        try (EventSession session = new EventSession(helper)) {
            session.floor(-1, FARMLAND);
            session.floor(0, RIPE);
            session.hail(STORM);
            helper.assertValueEqual(count(session, RIPE), 256, "without players");
            ServerPlayer player = session.join(session.at(8, 0, 8).east(128));
            session.hail(STORM);
            helper.assertValueEqual(count(session, RIPE), 256, "128 blocks away");
            BlockPos near = session.at(8, 0, 8);
            player.moveTo(near.getX(), near.getY(), near.getZ());
            player.setGameMode(GameType.SPECTATOR);
            session.hail(STORM);
            helper.assertValueEqual(count(session, RIPE), 256, "with a spectator");
            player.setGameMode(GameType.SURVIVAL);

            // Comes back for the last third.
            player.moveTo(near.getX() + 500, near.getY(), near.getZ());
            session.begin(WeatherEvent.HAIL, STORM);
            session.step(STORM * 2 / 3);
            player.moveTo(near.getX() + 127, near.getY(), near.getZ());
            session.step(STORM);
            int hit = count(session, HIT);
            helper.assertTrue(Math.abs(hit - 256 / 3) <= 2, "hit in the last third: " + hit);
            session.step(STORM);
            helper.assertValueEqual(count(session, HIT), hit, "after the storm");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void neverMoreColumnsThanTheLimit(GameTestHelper helper) {
        try (EventSession session = new EventSession(helper)) {
            session.floor(-1, FARMLAND);
            session.floor(0, RIPE);
            session.join(session.at(8, 0, 8));
            // 32 columns are due in each of 8 ticks, and as many in every other chunk that ticks.
            HailStorm limited = new HailStorm(Snowfall.INSTANCE, 25);
            PlannedEvent storm = new PlannedEvent(WeatherEvent.HAIL, 0, 1_000, 1_008, true);
            int before = 0;
            for (int time = 1_000; time < 1_008; time++) {
                limited.tick(session.level, storm, time);
                int hit = count(session, HIT);
                helper.assertTrue(hit - before <= 25, "columns in one tick: " + (hit - before));
                before = hit;
            }
            helper.assertTrue(before > 0 && before < 200, "columns in all ticks: " + before);
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void otherModsCanProtectCrops(GameTestHelper helper) {
        try (EventSession session = new EventSession(helper)) {
            session.floor(-1, FARMLAND);
            session.join(session.at(8, 0, 8));
            BlockPos saved = session.at(2, 0, 2);
            BlockPos replaced = session.at(4, 0, 2);
            BlockPos hit = session.at(6, 0, 2);
            BlockPos tall = session.at(8, 0, 2);
            BlockState pitcher = Blocks.PITCHER_CROP.defaultBlockState().setValue(PitcherCropBlock.AGE, 3);
            BlockState upper = pitcher.setValue(PitcherCropBlock.HALF, DoubleBlockHalf.UPPER);
            for (BlockPos pos : List.of(saved, replaced, hit)) {
                session.set(pos, RIPE);
            }
            session.set(tall, pitcher);
            session.set(tall.above(), upper);
            List<BlockPos> asked = new ArrayList<>();
            session.listen(HailDamageCropEvent.class, event -> {
                asked.add(event.getPos());
                if (event.getPos().equals(saved) || event.getPos().equals(tall)) {
                    event.setCanceled(true);
                } else if (event.getPos().equals(replaced)) {
                    event.getLevel().setBlock(replaced, Blocks.DEAD_BUSH.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
            });
            session.hail(STORM);
            helper.assertValueEqual(session.level.getBlockState(saved), RIPE, "cancelled");
            helper.assertValueEqual(session.level.getBlockState(tall), pitcher, "cancelled, lower half");
            helper.assertValueEqual(session.level.getBlockState(tall.above()), upper, "cancelled, upper half");
            helper.assertTrue(
                    session.level.getBlockState(replaced).is(Blocks.DEAD_BUSH), "what the other mod has done must stay");
            helper.assertValueEqual(session.level.getBlockState(hit), HIT, "not cancelled");
            helper.assertValueEqual(asked.size(), 4, "asked once for each crop");
        }
        helper.succeed();
    }

    /** A listener may do anything, also to the players around whom it hails. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void listenersCanRemovePlayers(GameTestHelper helper) {
        try (EventSession session = new EventSession(helper)) {
            session.floor(-1, FARMLAND);
            session.floor(0, RIPE);
            List<ServerPlayer> there = new ArrayList<>(List.of(session.join(session.at(8, 0, 8)), session.join(session.at(4, 0, 4))));
            session.listen(HailDamageCropEvent.class, event -> {
                if (there.size() == 2) {
                    session.server.getPlayerList().remove(there.removeFirst());
                } else if (there.size() == 1) {
                    there.removeFirst().teleportTo(session.server.getLevel(Level.NETHER), 0, 100, 0, 0, 0);
                }
            });
            session.hail(STORM);
            helper.assertValueEqual(there.size(), 0, "players who are still there");
            helper.assertTrue(session.level.players().isEmpty(), "players in the Overworld");
        }
        helper.succeed();
    }

    /** Nothing next to a crop notices the change, and no block entity is touched. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void nothingElseNoticesTheChange(GameTestHelper helper) {
        try (EventSession session = new EventSession(helper)) {
            session.floor(-1, FARMLAND);
            session.floor(0, RIPE);
            session.join(session.at(8, 0, 8));
            List<BlockPos> observers = new ArrayList<>();
            List<BlockPos> machines = new ArrayList<>();
            List<Block> blocks = List.of(
                    Blocks.CHEST, Blocks.HOPPER, Blocks.FURNACE, Blocks.CAMPFIRE, Blocks.BEEHIVE, Blocks.OAK_SIGN,
                    Blocks.DAYLIGHT_DETECTOR, Blocks.SPAWNER);
            for (int i = 0; i < blocks.size(); i++) {
                BlockPos observer = session.at(2 * i, 0, 4);
                session.set(
                        observer,
                        Blocks.OBSERVER.defaultBlockState().setValue(ObserverBlock.FACING, Direction.SOUTH));
                observers.add(observer);
                BlockPos machine = session.at(2 * i, 0, 8);
                session.set(machine, blocks.get(i).defaultBlockState());
                machines.add(machine);
            }
            List<CompoundTag> before = machines.stream().map(pos -> save(session, pos)).toList();
            Map<BlockPos, BlockState> world = snapshot(session);
            session.hail(STORM);
            helper.assertValueEqual(count(session, HIT), 256 - 2 * blocks.size(), "wheat that was hit");
            world.forEach((pos, state) -> helper.assertTrue(
                    state == RIPE || session.level.getBlockState(pos) == state, "changed: " + state));
            for (BlockPos observer : observers) {
                helper.assertFalse(
                        session.level.getBlockTicks().hasScheduledTick(observer, Blocks.OBSERVER), "observer noticed it");
            }
            for (int i = 0; i < machines.size(); i++) {
                helper.assertValueEqual(save(session, machines.get(i)), before.get(i), "data of " + blocks.get(i));
            }
        }
        helper.succeed();
    }

    private static CompoundTag save(EventSession session, BlockPos pos) {
        BlockEntity entity = session.level.getBlockEntity(pos);
        return entity.saveWithFullMetadata(session.level.registryAccess());
    }

    /** It is rain for the game, which is why a storm ends when the players have slept. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void hailComesWithRain(GameTestHelper helper) {
        try (EventSession session = new EventSession(helper)) {
            session.floor(-1, FARMLAND);
            session.floor(0, RIPE);
            session.join(session.at(8, 0, 8));
            session.install(session.event(WeatherEvent.HAIL, 1, 3_000));
            session.step(EventSession.WARNING);
            helper.assertFalse(session.level.getLevelData().isRaining(), "rain during the warning");
            session.step(1);
            helper.assertTrue(session.level.getLevelData().isRaining(), "rain at the start");
            helper.assertFalse(session.level.getLevelData().isThundering(), "thunder");
            session.step(1_000);
            int hit = count(session, HIT);
            helper.assertTrue(hit > 60 && hit < 110, "hit before sleeping: " + hit);
            session.level.resetWeatherCycle(); // as the game does after sleeping
            session.step(1);
            helper.assertTrue(session.schedule().current(session.time()).isEmpty(), "over after sleeping");
            session.step(2_500);
            helper.assertTrue(count(session, HIT) - hit <= 1, "hit after sleeping");
            helper.assertFalse(session.level.getLevelData().isRaining(), "rain after sleeping");

            session.begin(WeatherEvent.HAIL, 3_000);
            session.step(100);
            hit = count(session, RIPE);
            session.run("raureif event stop");
            session.step(500);
            helper.assertValueEqual(count(session, RIPE), hit, "after a stop by command");
            helper.assertFalse(session.level.getLevelData().isRaining(), "rain after a stop by command");
        }
        helper.succeed();
    }

    /** Free blocks with firm ground only, and little enough for any server. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void iceLiesWhereItDoesNoHarm(GameTestHelper helper) {
        try (EventSession session = new EventSession(helper)) {
            session.floor(-1, STONE);
            Map<BlockState, Boolean> grounds = new LinkedHashMap<>();
            grounds.put(STONE, true);
            grounds.put(Blocks.GRASS_BLOCK.defaultBlockState(), true);
            grounds.put(Blocks.GLASS.defaultBlockState(), true);
            grounds.put(Blocks.WATER.defaultBlockState(), false);
            grounds.put(FARMLAND, false);
            grounds.put(Blocks.OAK_LEAVES.defaultBlockState(), false);
            for (Block machine : List.of(Blocks.HOPPER, Blocks.CHEST, Blocks.FURNACE, Blocks.CRAFTER, Blocks.BARREL)) {
                grounds.put(machine.defaultBlockState(), false);
            }
            BlockPos pos = session.at(3, 0, 3);
            grounds.forEach((ground, takes) -> {
                session.set(pos.below(), ground);
                helper.assertValueEqual(HailStorm.INSTANCE.takesIce(session.level, pos), takes, "ice on " + ground);
            });
            session.set(pos.below(), STONE);
            for (Block inTheWay : List.of(Blocks.RAIL, Blocks.WHEAT, Blocks.WHITE_CARPET, Blocks.STONE_PRESSURE_PLATE)) {
                session.set(pos, inTheWay.defaultBlockState());
                helper.assertFalse(HailStorm.INSTANCE.takesIce(session.level, pos), "ice in " + inTheWay);
            }
            session.set(pos, AIR);

            // One player, a storm of 3 minutes, and good ground wherever ice can fall, so chance only decides where it lies.
            wideFloor(session, STONE);
            session.join(session.at(8, 0, 8));
            int chunks = session.level.getChunkSource().getLoadedChunksCount();
            session.hail(3_600);
            List<ItemEntity> ice = session.items();
            helper.assertValueEqual(ice.size(), 3_600 / HailStorm.ICE_INTERVAL, "pieces of ice");
            for (ItemEntity item : ice) {
                helper.assertTrue(
                        item.getItem().is(Items.ICE) && item.getItem().getCount() == 1, "item " + item.getItem());
                helper.assertTrue(
                        session.level.noCollision(item)
                                && HailStorm.INSTANCE.takesIce(session.level, item.blockPosition())
                                && item.getY() == item.getBlockY(),
                        "position " + item.position() + " on "
                                + session.level.getBlockState(item.blockPosition().below()));
                helper.assertTrue(item.hasPickUpDelay(), "vanilla's delay for picking it up");
            }
            helper.assertValueEqual(
                    session.level.getChunkSource().getLoadedChunksCount(), chunks, "loaded chunks after the storm");

            // Many players in one place do not get more than a few.
            for (int i = 0; i < 20; i++) {
                session.join(session.at(8, 0, 8));
            }
            session.hail(3_600);
            helper.assertValueEqual(session.items().size(), HailStorm.MOST_ICE, "pieces around 21 players");

            session.items().forEach(ItemEntity::discard);
            wideFloor(session, FARMLAND);
            session.hail(1_000);
            helper.assertValueEqual(session.items().size(), 0, "on fields");
            wideFloor(session, STONE);
            session.rule(GameRules.RULE_DOMOBLOOT, false);
            session.hail(1_000);
            helper.assertValueEqual(session.items().size(), 0, "without doMobLoot");
            session.rule(GameRules.RULE_DOMOBLOOT, true);
            for (ServerPlayer player : session.level.players()) {
                player.moveTo(player.getX(), player.getY() - 30, player.getZ());
            }
            session.hail(1_000);
            helper.assertValueEqual(session.items().size(), 0, "for players deep below the ground");
        }
        helper.succeed();
    }

    /** As far as ice falls around the middle of the chunk. The chunks beside it tick too. */
    private static void wideFloor(EventSession session, BlockState state) {
        for (BlockPos pos : BlockPos.betweenClosed(
                session.at(8, -1, 8).offset(-HailStorm.ICE_RANGE, 0, -HailStorm.ICE_RANGE),
                session.at(8, -1, 8).offset(HailStorm.ICE_RANGE, 0, HailStorm.ICE_RANGE))) {
            session.set(pos.immutable(), state);
        }
    }

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void nothingHappensWithoutWeatherOrWhileRaureifIsOff(GameTestHelper helper) {
        ClimateApi switchedOff = (ClimateApi) Proxy.newProxyInstance(
                ClimateApi.class.getClassLoader(), new Class<?>[] {ClimateApi.class}, (proxy, method, arguments) -> {
                    if (method.getName().equals("isActive")) {
                        return false;
                    }
                    throw new AssertionError("must not be called while Raureif is off: " + method);
                });
        try (EventSession session = new EventSession(helper)) {
            session.floor(-1, FARMLAND);
            session.floor(0, RIPE);
            session.join(session.at(8, 0, 8));
            session.begin(WeatherEvent.HAIL, STORM);
            int hit = count(session, HIT);
            WeatherSchedules off = new WeatherSchedules(switchedOff);
            for (int i = 0; i < STORM; i++) {
                off.onServerTick(new ServerTickEvent.Post(() -> true, session.server));
            }
            helper.assertValueEqual(count(session, HIT), hit, "while off");
            session.override(WetterConfig.MAXIMUM.get(WeatherEvent.HAIL), 0);
            session.step(STORM);
            helper.assertValueEqual(count(session, HIT), hit, "after it is switched off in the settings");

            var nether = session.server.getLevel(Level.NETHER);
            helper.assertTrue(WeatherSchedules.INSTANCE.visibleEvent(nether) == null, "event in the Nether");
        }
        helper.succeed();
    }
}
