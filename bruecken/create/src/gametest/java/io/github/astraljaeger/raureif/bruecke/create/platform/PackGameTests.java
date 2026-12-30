package io.github.astraljaeger.raureif.bruecke.create.platform;

import com.mojang.logging.LogUtils;
import com.simibubi.create.content.contraptions.AbstractContraptionEntity;
import com.simibubi.create.content.contraptions.ControlledContraptionEntity;
import com.simibubi.create.content.contraptions.actors.seat.SeatBlock;
import com.simibubi.create.content.contraptions.actors.seat.SeatEntity;
import com.simibubi.create.content.contraptions.bearing.MechanicalBearingBlockEntity;
import com.simibubi.create.content.contraptions.glue.SuperGlueEntity;
import com.simibubi.create.content.trains.entity.CarriageContraptionEntity;
import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.station.StationBlockEntity;
import io.github.astraljaeger.raureif.hitze.api.ExposureApi;
import io.github.astraljaeger.raureif.hitze.api.SurroundingsEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Real contraptions of Create that Create itself assembles: a train on tracks, and a platform on a bearing. In the run with
 * the other real mods.
 */
@GameTestHolder("raureif_packtest_machines")
@PrefixGameTestTemplate(false)
public final class PackGameTests {
    /** Well above the other tests, which build close to the ground, and above y = 40, where a roof is like a cellar. */
    private static final int HEIGHT = 120;

    private PackGameTests() {}

    static BlockState state(String id, String... states) {
        Block block = BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse(id)).orElseThrow();
        BlockState state = block.defaultBlockState();
        for (String part : states) {
            state = with(state, block.getStateDefinition().getProperty(part.split("=")[0]), part.split("=")[1]);
        }
        return state;
    }

    private static <T extends Comparable<T>> BlockState with(BlockState state, Property<T> property, String value) {
        return state.setValue(property, property.getValue(value).orElseThrow());
    }

    /** Places in the chunk of the test, which is the one where entities move. */
    private record Site(GameTestHelper helper, ServerLevel level, BlockPos corner) {
        static Site of(GameTestHelper helper) {
            BlockPos test = helper.absolutePos(BlockPos.ZERO);
            return new Site(helper, helper.getLevel(), new ChunkPos(test).getBlockAt(0, test.getY() + HEIGHT, 0));
        }

        void set(int x, int y, int z, BlockState state) {
            level.setBlock(corner.offset(x, y, z), state, Block.UPDATE_ALL);
        }

        void fill(int fromX, int y, int fromZ, int toX, int toZ, BlockState state) {
            for (int x = fromX; x <= toX; x++) {
                for (int z = fromZ; z <= toZ; z++) {
                    set(x, y, z, state);
                }
            }
        }

        void glue(int fromX, int fromY, int fromZ, int toX, int toY, int toZ) {
            level.addFreshEntity(new SuperGlueEntity(
                    level, new AABB(Vec3.atLowerCornerOf(corner.offset(fromX, fromY, fromZ)), Vec3.atLowerCornerOf(corner.offset(toX + 1, toY + 1, toZ + 1)))));
        }

        Vec3 at(double x, double y, double z) {
            return Vec3.atLowerCornerOf(corner).add(x, y, z);
        }

        <T extends Entity> T only(Class<T> type) {
            List<T> found = level.getEntitiesOfClass(type, new AABB(corner).inflate(40));
            helper.assertValueEqual(found.size(), 1, type.getSimpleName() + " near " + corner);
            return found.getFirst();
        }

        /** Create stops a train with a player in it as long as entities stand still 16 blocks ahead. */
        void keepChunksAround(boolean forced) {
            ChunkPos chunk = new ChunkPos(corner);
            for (int x = -2; x <= 2; x++) {
                if (x != 0) { // the game keeps that of the test
                    level.setChunkForced(chunk.x + x, chunk.z, forced);
                }
            }
        }

        boolean isTickingAround() {
            return level.isPositionEntityTicking(corner.west(16)) && level.isPositionEntityTicking(corner.east(16));
        }

        /** Runs a part of a test. If it fails, nothing of it stays. */
        void run(Consumer<Site> part) {
            try {
                part.accept(this);
            } catch (GameTestAssertException e) {
                clear();
                throw e;
            } catch (RuntimeException | LinkageError e) {
                clear();
                LogUtils.getLogger().error("A part of a test does not work", e);
                throw new GameTestAssertException(e.toString()); // the server would stop at any other one
            }
        }

        void clear() {
            TestCold.fixed = null;
            BrueckeCreateConfig.SHELTER.set(true);
            keepChunksAround(false);
            for (Entity entity : level.getEntitiesOfClass(Entity.class, new AABB(corner).inflate(40), entity ->
                    entity instanceof AbstractContraptionEntity || entity instanceof SuperGlueEntity || entity instanceof SeatEntity)) {
                if (entity instanceof CarriageContraptionEntity wagon && wagon.getCarriage() != null) {
                    wagon.getCarriage().train.invalid = true; // Create forgets it in its next tick
                }
                entity.discard();
            }
            for (BlockPos pos : BlockPos.betweenClosed(corner.offset(0, -2, 0), corner.offset(15, 12, 15))) {
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            }
        }
    }

    private static void replace(AbstractContraptionEntity contraption, BlockPos local, BlockState state) {
        contraption.setBlock(local, new StructureBlockInfo(local, state, null));
    }

    private static BlockPos find(AbstractContraptionEntity contraption, String block) {
        return contraption.getContraption().getBlocks().values().stream()
                .filter(each -> BuiltInRegistries.BLOCK.getKey(each.state().getBlock()).toString().equals(block))
                .map(StructureBlockInfo::pos)
                .findFirst()
                .orElseThrow();
    }

    /**
     * A wagon with two bogeys: seats at x = 5 below glass and at x = 8 under the open sky, and a Blaze Burner at x = 3. Built
     * on tracks beside a station, which then makes a train of it, as for a player who presses the button.
     */
    @GameTest(template = "empty", batch = "bruecke_create_train", skyAccess = true, timeoutTicks = 400)
    public static void aRealTrain(GameTestHelper helper) {
        Site site = Site.of(helper);
        site.keepChunksAround(true);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(site.isTickingAround(), "the chunks around still stand still"))
                .thenExecute(() -> site.run(PackGameTests::buildTracks))
                .thenExecuteAfter(10, () -> site.run(PackGameTests::aimStation))
                .thenExecuteAfter(10, () -> site.run(PackGameTests::buildWagon))
                .thenExecuteAfter(5, () -> site.run(PackGameTests::assemble))
                .thenExecuteAfter(15, () -> site.run(PackGameTests::ride))
                .thenExecute(site::clear)
                .thenSucceed();
    }

    private static void buildTracks(Site site) {
        site.fill(0, -1, 4, 15, 6, Blocks.STONE.defaultBlockState());
        site.fill(0, 0, 5, 15, 5, state("create:track", "shape=xo"));
        site.set(2, 0, 8, state("create:track_station"));
    }

    private static void aimStation(Site site) {
        StationBlockEntity station = (StationBlockEntity) site.level.getBlockEntity(site.corner.offset(2, 0, 8));
        CompoundTag data = station.saveCustomOnly(site.level.registryAccess());
        data.put("TargetTrack", NbtUtils.writeBlockPos(new BlockPos(0, 0, -3)));
        data.putBoolean("TargetDirection", true);
        station.loadCustomOnly(data, site.level.registryAccess());
    }

    private static void buildWagon(Site site) {
        site.set(3, 1, 5, state("create:small_bogey", "axis=x"));
        site.set(9, 1, 5, state("create:small_bogey", "axis=x"));
        site.fill(2, 2, 4, 10, 6, state("create:railway_casing"));
        site.set(10, 3, 5, state("create:controls", "facing=east"));
        site.set(5, 3, 5, state("create:white_seat"));
        site.set(8, 3, 5, state("create:white_seat"));
        site.set(3, 3, 4, state("create:blaze_burner", "blaze=smouldering"));
        for (int y = 3; y <= 5; y++) {
            site.set(2, y, 6, Blocks.GLASS.defaultBlockState());
        }
        site.fill(2, 6, 4, 6, 6, Blocks.GLASS.defaultBlockState());
        site.glue(2, 1, 4, 10, 6, 6);
    }

    private static void assemble(Site site) {
        GameTestHelper helper = site.helper;
        StationBlockEntity station = (StationBlockEntity) site.level.getBlockEntity(site.corner.offset(2, 0, 8));
        helper.assertTrue(station.enterAssemblyMode(null), "the station does not find its track: " + station.saveCustomOnly(site.level.registryAccess()));
        station.assemble(new UUID(1, 2));
    }

    private static void ride(Site site) {
        GameTestHelper helper = site.helper;
        CarriageContraptionEntity wagon = site.only(CarriageContraptionEntity.class);
        Train train = wagon.getCarriage().train;
        TestCold.fixed = -10f;
        BlockPos burner = find(wagon, "create:blaze_burner");
        try (Passenger passenger = new Passenger(helper, 1)) {
            standing(site, wagon, passenger, burner);
            seated(wagon, passenger, burner);
            animals(site);
            // Under way, while Create moves it.
            wagon.addSittingPassenger(passenger.player, 0);
            Vec3 before = wagon.position();
            train.leaveStation();
            for (int tick = 0; tick < 10; tick++) {
                train.speed = 0.1;
                train.targetSpeed = 0.1;
                train.tick(site.level);
                wagon.tick();
                passenger.player.rideTick();
                passenger.assertAboard(true, false, "under way, tick " + tick);
            }
            helper.assertTrue(wagon.position().distanceTo(before) > 0.5, "the train must move: " + before + " to " + wagon.position());
            onASlope(helper, wagon, passenger);
            // As fast as trains go without fuel: exact in the seat, and in favour of somebody who stands.
            passenger.player.stopRiding();
            wagon.addSittingPassenger(passenger.player, 1);
            wagon.setServerSidePrevPosition();
            wagon.setPos(wagon.position().subtract(1.4, 0, 0));
            wagon.positionRider(passenger.player);
            passenger.assertAboard(false, false, "in the open seat of a fast train");
            passenger.player.stopRiding();
            passenger.player.moveTo(wagon.toGlobalVector(new Vec3(5.5, 2, -0.5), 1));
            passenger.assertAboard(true, false, "standing in the same place");
            wagon.setServerSidePrevPosition();
            passenger.assertAboard(false, false, "when the train has stopped");
            // The setting counts at once, also for a contraption that is already there.
            passenger.player.moveTo(wagon.toGlobalVector(new Vec3(1.5, 2, 0.5), 1));
            passenger.assertAboard(true, false, "standing again");
            BrueckeCreateConfig.SHELTER.set(false);
            passenger.assertAboard(false, false, "with the setting off");
            BrueckeCreateConfig.SHELTER.set(true);
            passenger.assertAboard(true, false, "with the setting on");
            train.invalid = true;
            wagon.discard();
            passenger.assertAboard(false, false, "without the train");
        }
        helper.assertTrue(Shelter.GUARD.isOn(), "an error, see the log");
    }

    /** With and without a roof, with a blaze in the burner and with an empty one. */
    private static void standing(Site site, CarriageContraptionEntity wagon, Passenger passenger, BlockPos burner) {
        GameTestHelper helper = site.helper;
        for (String blaze : List.of("smouldering", "kindled", "none")) {
            boolean hot = !blaze.equals("none");
            replace(wagon, burner, state("create:blaze_burner", "blaze=" + blaze));
            passenger.player.moveTo(site.at(5.5, 3, 4.5));
            passenger.assertAboard(true, hot, "standing below the roof, burner " + blaze);
            helper.assertValueEqual(passenger.warmth(), "good 3", "what the command says below the roof, burner " + blaze);
            passenger.player.moveTo(site.at(8.5, 3, 4.5));
            passenger.assertAboard(false, hot, "standing in the open, burner " + blaze);
            helper.assertValueEqual(passenger.warmth(), hot ? "heated 15" : "roof -10", "what the command says in the open, burner " + blaze);
            passenger.player.moveTo(site.at(5.5, 3, 7.5));
            passenger.assertAboard(false, false, "in the air beside the wagon, burner " + blaze);
        }
        // As the game does it: once per second, and the exposure only rises without shelter.
        passenger.player.moveTo(site.at(5.5, 3, 4.5));
        helper.assertValueEqual(exposure(passenger, 30 * 60), 0f, "exposure below the roof after half an hour");
        passenger.player.moveTo(site.at(8.5, 3, 4.5));
        helper.assertTrue(exposure(passenger, 60) < -5, "exposure in the open after a minute");
        passenger.player.moveTo(site.at(5.5, 3, 4.5));
        helper.assertValueEqual(exposure(passenger, 60), 0f, "exposure below the roof a minute later");
    }

    /** Hitze protects new players for some minutes, so those have to pass first. */
    private static float exposure(Passenger passenger, int seconds) {
        for (int i = 0; i < 20 * seconds; i++) {
            passenger.player.tickCount++;
            EventHooks.firePlayerTickPost(passenger.player);
        }
        return ExposureApi.get().exposure(passenger.player);
    }

    /** What is straight up in the world changes when the wagon goes up or down. */
    private static void onASlope(GameTestHelper helper, CarriageContraptionEntity wagon, Passenger passenger) {
        List<String> below = new ArrayList<>();
        for (int seat = 0; seat < 2; seat++) {
            passenger.player.stopRiding();
            wagon.addSittingPassenger(passenger.player, seat);
            for (float pitch : new float[] {-45, 45}) {
                wagon.pitch = pitch;
                wagon.prevPitch = pitch;
                wagon.positionRider(passenger.player);
                AABB box = Contraptions.box(wagon);
                for (BlockPos block : wagon.getContraption().getBlocks().keySet()) {
                    helper.assertTrue(box.contains(wagon.toGlobalVector(Vec3.atCenterOf(block), 1)), block + " is outside of " + box);
                }
                if (passenger.aboard().roof()) {
                    below.add("seat " + seat + " at " + pitch);
                }
            }
        }
        wagon.pitch = 0;
        wagon.prevPitch = 0;
        // On flat land, only seat 0 is below the glass. The glass leans over both seats in one direction, and over none in the other.
        helper.assertValueEqual(below, List.of("seat 0 at -45.0", "seat 1 at -45.0"), "below the glass on a slope");
    }

    private static void seated(CarriageContraptionEntity wagon, Passenger passenger, BlockPos burner) {
        for (int seat = 0; seat < 2; seat++) {
            wagon.addSittingPassenger(passenger.player, seat);
            wagon.positionRider(passenger.player);
            boolean roof = wagon.getContraption().getSeatOf(passenger.player.getUUID()).getX() < 4;
            for (String blaze : List.of("seething", "none")) {
                replace(wagon, burner, state("create:blaze_burner", "blaze=" + blaze));
                passenger.assertAboard(roof, blaze.equals("seething"), "in seat " + seat + ", burner " + blaze);
            }
            passenger.player.stopRiding();
        }
    }

    /** Also without a train: whoever sits in a seat has no roof, except if there is one. */
    @GameTest(template = "empty", batch = "bruecke_create_seat", skyAccess = true)
    public static void aSeatIsNoRoof(GameTestHelper helper) {
        Site here = Site.of(helper);
        here.run(site -> {
            site.set(8, 2, 8, Blocks.STONE.defaultBlockState());
            site.set(8, 3, 8, state("create:white_seat"));
            TestCold.fixed = -10f;
            try (Passenger passenger = new Passenger(helper, 3)) {
                SeatBlock.sitDown(site.level, site.corner.offset(8, 3, 8), passenger.player);
                passenger.player.rideTick();
                helper.assertTrue(passenger.player.isPassenger(), "the test needs somebody who sits");
                helper.assertValueEqual(passenger.warmth(), "roof -10", "in a seat under the open sky, at " + passenger.player.position());
                site.set(8, 6, 8, Blocks.GLASS.defaultBlockState());
                helper.assertValueEqual(passenger.warmth(), "good 3", "in a seat below glass");
            }
        });
        here.clear();
        helper.succeed();
    }

    private static void animals(Site site) {
        Cow cow = EntityType.COW.create(site.level);
        cow.moveTo(site.at(5.5, 3, 4.5));
        SurroundingsEvent event = NeoForge.EVENT_BUS.post(new SurroundingsEvent(cow));
        site.helper.assertTrue(event.hasRoof() && !event.hasHeatSource(), "a cow in the wagon");
    }

    /** A platform with a roof over one half. When it turns, the roof goes with it, and the player stays. */
    @GameTest(template = "empty", batch = "bruecke_create_bearing", skyAccess = true, timeoutTicks = 400)
    public static void aRealBearing(GameTestHelper helper) {
        Site site = Site.of(helper);
        site.run(PackGameTests::buildPlatform);
        helper.runAfterDelay(10, () -> {
            site.run(PackGameTests::turn);
            site.clear();
            helper.assertTrue(Shelter.GUARD.isOn(), "an error, see the log");
            helper.succeed();
        });
    }

    private static void buildPlatform(Site site) {
        site.set(8, 0, 8, state("create:mechanical_bearing", "facing=up"));
        site.fill(5, 1, 5, 11, 11, state("create:andesite_casing"));
        for (int y = 2; y <= 4; y++) {
            site.set(5, y, 5, Blocks.OAK_FENCE.defaultBlockState());
        }
        site.fill(5, 5, 5, 7, 11, Blocks.OAK_SLAB.defaultBlockState());
        site.glue(5, 1, 5, 11, 5, 11);
    }

    /** Without a drive, the bearing would let go in the next tick, so all of this takes place in one. */
    private static void turn(Site site) {
        BrueckeCreateConfig.SHELTER.set(false); // a contraption from that time must still be known later
        ((MechanicalBearingBlockEntity) site.level.getBlockEntity(site.corner.offset(8, 0, 8))).assemble();
        ControlledContraptionEntity platform = site.only(ControlledContraptionEntity.class);
        BrueckeCreateConfig.SHELTER.set(true);
        try (Passenger passenger = new Passenger(site.helper, 2)) {
            passenger.player.moveTo(site.at(6.5, 2, 8.5));
            passenger.assertAboard(true, false, "below the roof");
            passenger.player.moveTo(site.at(10.5, 2, 8.5));
            passenger.assertAboard(false, false, "in the open half");
            platform.setAngle(180);
            platform.tick(); // so that it does not turn any more
            passenger.assertAboard(true, false, "in the same place after half a turn");
            passenger.player.moveTo(site.at(6.5, 2, 8.5));
            passenger.assertAboard(false, false, "where the roof was before");
        }
    }
}
