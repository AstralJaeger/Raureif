package io.github.astraljaeger.raureif.kern.platform;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.api.ClimateDevice;
import io.github.astraljaeger.raureif.kern.api.ClimateSource;
import io.github.astraljaeger.raureif.kern.api.DeviceState;
import io.github.astraljaeger.raureif.kern.api.RoomInfo;
import io.github.astraljaeger.raureif.kern.api.RoomState;
import io.github.astraljaeger.raureif.kern.api.Thermostat;
import io.github.astraljaeger.raureif.kern.example.AirConditionerExample;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Devices that warm or cool, and roofs of greenhouse glass. */
@GameTestHolder(KernMod.ID)
@PrefixGameTestTemplate(false)
public final class DeviceSourceGameTests {
    private static final String TEMPLATE = "empty";
    private static final String BATCH = "device_sources";

    private DeviceSourceGameTests() {}

    /** High above the test, where nothing is hot. On close, all its devices and blocks are gone. */
    private static final class Session implements AutoCloseable {
        private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

        final GameTestHelper helper;
        final ServerLevel level;
        final BlockPos pos;
        private final Deque<Runnable> restore = new ArrayDeque<>();

        Session(GameTestHelper helper) {
            this.helper = helper;
            level = helper.getLevel();
            pos = helper.absolutePos(BlockPos.ZERO).above(90);
            List<? extends String> ignored = KernConfig.IGNORED_MODS.get();
            restore.push(() -> KernConfig.IGNORED_MODS.set(ignored));
            KernConfig.IGNORED_MODS.set(List.of());
        }

        void device(BlockPos at, ClimateSource... sources) {
            restore.push(() -> ClimateApi.get().setSources(level, at));
            ClimateApi.get().setSources(level, at, sources);
        }

        void coolTo(Direction front) {
            device(
                    pos,
                    ClimateSource.cold(8).toward(front),
                    ClimateSource.warm(8).toward(front.getOpposite()));
        }

        void set(BlockPos at, Block block) {
            var before = level.getBlockState(at);
            restore.push(() -> level.setBlock(at, before, FLAGS));
            level.setBlock(at, block.defaultBlockState(), FLAGS);
        }

        void assertClimate(BlockPos at, boolean warm, boolean cold, String what) {
            helper.assertValueEqual(ClimateApi.get().isWarmed(level, at), warm, "warmed, " + what);
            helper.assertValueEqual(ClimateApi.get().isCooled(level, at), cold, "cooled, " + what);
        }

        @Override
        public void close() {
            restore.forEach(Runnable::run);
        }
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void eachDeviceHasItsOwnRange(GameTestHelper helper) {
        for (int range : new int[] {1, 8, 10, 16}) {
            for (boolean warm : new boolean[] {true, false}) {
                try (Session session = new Session(helper)) {
                    BlockPos pos = session.pos;
                    session.device(pos, warm ? ClimateSource.warm(range) : ClimateSource.cold(range));
                    session.assertClimate(pos, warm, !warm, "at the device");
                    for (Direction direction : Direction.values()) {
                        String what = range + " blocks " + direction;
                        session.assertClimate(pos.relative(direction, range), warm, !warm, what);
                        session.assertClimate(pos.relative(direction, range + 1), false, false, "one more than " + what);
                    }
                    session.assertClimate(pos.offset(range, 1, 0), false, false, "outside the sphere");
                }
            }
        }
        for (int range : new int[] {0, -1, 17}) {
            boolean rejected = false;
            try {
                ClimateSource.warm(range);
            } catch (IllegalArgumentException expected) {
                rejected = true;
            }
            helper.assertTrue(rejected, "range " + range + " must be rejected");
        }
        for (int length : new int[] {0, 9, 100}) {
            boolean rejected = false;
            try {
                ClimateSource.warm(8).length(length);
            } catch (IllegalArgumentException expected) {
                rejected = true;
            }
            helper.assertTrue(rejected, "length " + length + " must be rejected");
        }
        helper.succeed();
    }

    /** In a wall: cold on one side and warm on the other, and nothing in the wall itself. Turned around, it is a heater. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void anAirConditionerHasTwoSides(GameTestHelper helper) {
        for (Direction front : Direction.values()) {
            try (Session session = new Session(helper)) {
                BlockPos pos = session.pos;
                session.coolTo(front);
                for (Direction direction : Direction.values()) {
                    for (int distance : new int[] {1, 8, 9}) {
                        boolean near = distance <= 8;
                        session.assertClimate(
                                pos.relative(direction, distance),
                                near && direction == front.getOpposite(),
                                near && direction == front,
                                front + ", " + distance + " blocks " + direction);
                    }
                }
                session.assertClimate(pos, false, false, "the device itself");
                session.assertClimate(
                        pos.relative(front).relative(front.getAxis() == Direction.Axis.Y ? Direction.EAST : Direction.UP, 5),
                        false,
                        true,
                        "in front, and to the side");
                session.coolTo(front.getOpposite());
                session.assertClimate(pos.relative(front), true, false, "turned around");
                session.device(pos);
                session.assertClimate(pos.relative(front), false, false, "switched off");
            }
        }
        helper.succeed();
    }

    /** What is said last counts. One device does not know of another one. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void devicesChangeAndGo(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            BlockPos pos = session.pos;
            int before = KernMod.SOURCES.of(session.level).count();
            for (int i = 0; i < 3; i++) {
                session.device(pos, ClimateSource.warm(4));
            }
            helper.assertValueEqual(KernMod.SOURCES.of(session.level).count(), before + 1, "devices at one place");
            session.device(pos.east(), ClimateSource.warm(4));
            session.device(pos, ClimateSource.cold(4));
            session.assertClimate(pos, true, true, "both, which do not cancel each other out");
            session.device(pos.east());
            session.assertClimate(pos, false, true, "without the warm one");
            session.device(pos);
            session.device(pos);
            session.assertClimate(pos, false, false, "without both");
            helper.assertValueEqual(KernMod.SOURCES.of(session.level).count(), before, "nothing is left");

            session.device(pos, ClimateSource.warm(4));
            ServerLevel nether = session.level.getServer().getLevel(Level.NETHER);
            helper.assertFalse(ClimateApi.get().isWarmed(nether, pos.atY(200)), "another dimension");
        }
        helper.succeed();
    }

    /** The best one counts, and a campfire is always enough. Below 10 and above 30 degrees, it is not enough for crops. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void weakDevicesSayHowWarmItGets(GameTestHelper helper) {
        ClimateApi climate = ClimateApi.get();
        try (Session session = new Session(helper)) {
            BlockPos pos = session.pos;
            helper.assertValueEqual(climate.warmth(session.level, pos), Float.NEGATIVE_INFINITY, "nothing warm");
            helper.assertValueEqual(climate.coolness(session.level, pos), Float.POSITIVE_INFINITY, "nothing cold");
            session.device(pos, ClimateSource.warm(8).reaching(9.9f, 100), ClimateSource.cold(8).reaching(30.1f, 100));
            session.assertClimate(pos, false, false, "too weak");
            session.device(pos.east(), ClimateSource.warm(8).reaching(10, 100), ClimateSource.cold(8).reaching(30, 100));
            session.assertClimate(pos, true, true, "just enough");
            helper.assertValueEqual(climate.warmth(session.level, pos), 10f, "the warmer one");
            helper.assertValueEqual(climate.coolness(session.level, pos), 30f, "the colder one");
            helper.assertValueEqual(climate.warmth(session.level, pos.west(8)), 9.9f, "only one reaches this");
            session.device(pos.above(), ClimateSource.warm(8).reaching(30, 100).inactive());
            helper.assertValueEqual(climate.warmth(session.level, pos), 10f, "one that is off");
            session.set(pos.above(3), Blocks.MAGMA_BLOCK);
            helper.assertValueEqual(climate.warmth(session.level, pos), Float.POSITIVE_INFINITY, "magma");
        }
        helper.succeed();
    }

    /** Without devices, the answer is exactly the old one. And the old question is still only about blocks. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void blocksCountAsBefore(GameTestHelper helper) {
        ClimateApi climate = ClimateApi.get();
        try (Session session = new Session(helper)) {
            BlockPos pos = session.pos;
            session.set(pos, Blocks.MAGMA_BLOCK);
            for (BlockPos near : BlockPos.betweenClosed(pos.offset(-10, -10, -10), pos.offset(10, 10, 10))) {
                helper.assertValueEqual(
                        climate.isWarmed(session.level, near),
                        climate.hasHeatSourceNearby(session.level, near, 8),
                        "magma, seen from " + near.subtract(pos));
            }
            session.assertClimate(pos.east(8), true, false, "8 blocks from magma");
            session.set(pos, Blocks.AIR);
            session.device(pos, ClimateSource.warm(16));
            session.assertClimate(pos.east(8), true, false, "a device");
            helper.assertFalse(climate.hasHeatSourceNearby(session.level, pos.east(8), 16), "a device is no hot block");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void serversCanLeaveOutDevicesOfAMod(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            session.set(session.pos, Blocks.IRON_BLOCK);
            session.device(session.pos, ClimateSource.warm(4), ClimateSource.cold(4));
            KernConfig.IGNORED_MODS.set(List.of("create"));
            session.assertClimate(session.pos, true, true, "another mod is left out");
            KernConfig.IGNORED_MODS.set(List.of("create", "minecraft"));
            session.assertClimate(session.pos, false, false, "its own mod is left out");
            session.device(session.pos.east(), ClimateSource.warm(4));
            KernConfig.IGNORED_MODS.set(List.of());
            session.assertClimate(session.pos, true, true, "at once again");
        }
        helper.succeed();
    }

    /** A block entity that forgets to say that it is gone must not warm an empty place for ever. */
    @GameTest(template = TEMPLATE, batch = BATCH + "_chunk", timeoutTicks = 600)
    public static void devicesEndWithTheirChunk(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ClimateApi climate = ClimateApi.get();
        // Loads only this one chunk, and only for a moment.
        ChunkPos chunk = new ChunkPos(helper.absolutePos(BlockPos.ZERO).offset(25_000, 0, 25_000));
        BlockPos pos = chunk.getBlockAt(0, 200, 0);
        helper.assertFalse(level.hasChunk(chunk.x, chunk.z), "the test needs a chunk that is not loaded");
        climate.setSources(level, pos, ClimateSource.warm(16));
        helper.assertFalse(climate.isWarmed(level, pos), "a device in a chunk that is not loaded");
        helper.assertFalse(level.hasChunk(chunk.x, chunk.z), "no chunk is loaded for it");
        level.getChunk(chunk.x, chunk.z);
        climate.setSources(level, pos, ClimateSource.warm(16));
        helper.assertTrue(climate.isWarmed(level, pos.west(16)), "also beyond the edge of its chunk");
        helper.succeedWhen(() -> {
            helper.assertFalse(level.hasChunk(chunk.x, chunk.z), "the chunk is still loaded");
            helper.assertFalse(climate.isWarmed(level, pos), "the device is still there");
        });
    }

    /**
     * Two units inside and two outside that belong to one system, which is far away from them. Kern does not have to know that: the
     * system tells it about each unit. How well it works depends on the temperature outside, here by its range.
     */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void aSystemCanHaveManyUnits(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            List<BlockPos> inside = List.of(session.pos, session.pos.east(3));
            List<BlockPos> outside = List.of(session.pos.west(40), session.pos.west(42));
            outside.forEach(session.level::getChunk); // a device needs its chunk
            Map<Integer, Integer> ranges = new LinkedHashMap<>(Map.of(30, 12, 45, 6));
            for (Map.Entry<Integer, Integer> range : ranges.entrySet()) {
                inside.forEach(unit -> session.device(unit, ClimateSource.cold(range.getValue())));
                outside.forEach(unit -> session.device(unit, ClimateSource.warm(4)));
                String when = " at " + range.getKey() + " °C";
                session.assertClimate(session.pos.above(6), false, true, "near a unit inside" + when);
                session.assertClimate(session.pos.above(10), false, range.getValue() == 12, "further away" + when);
                session.assertClimate(session.pos.west(41), true, false, "outside" + when);
            }
            inside.forEach(session::device);
            outside.forEach(session::device);
            session.assertClimate(session.pos, false, false, "inside, when the system is off");
            session.assertClimate(session.pos.west(41), false, false, "outside, when the system is off");
        }
        helper.succeed();
    }

    // Rooms

    /** Of stone, with so much air in it, and the position of the device in the middle of the floor. */
    private static void house(Session session, int half, int height) {
        for (BlockPos each : BlockPos.betweenClosed(
                session.pos.offset(-half - 1, -1, -half - 1), session.pos.offset(half + 1, height, half + 1))) {
            BlockPos offset = each.subtract(session.pos);
            boolean wall = Math.abs(offset.getX()) > half
                    || Math.abs(offset.getZ()) > half
                    || offset.getY() < 0
                    || offset.getY() == height;
            session.set(each.immutable(), wall ? Blocks.STONE : Blocks.AIR);
        }
    }

    private static RoomInfo room(Session session, BlockPos device) {
        return ClimateApi.get().room(session.level, device);
    }

    /** Walls keep it in. After a change, the old answer counts for about a second. */
    @GameTest(template = TEMPLATE, batch = BATCH + "_walls", skyAccess = true)
    public static void heatStopsAtWalls(GameTestHelper helper) {
        Session session = new Session(helper);
        BlockPos pos = session.pos;
        house(session, 3, 4);
        session.device(pos, ClimateSource.warm(10));
        session.assertClimate(pos.east(6), true, false, "before the room is known, it goes by distance");
        helper.startSequence()
                .thenExecuteAfter(25, () -> {
                    helper.assertTrue(room(session, pos).isCovered(), "a closed house");
                    helper.assertValueEqual(room(session, pos).size(), 7 * 7 * 4, "blocks of air");
                    session.assertClimate(pos.offset(3, 3, -3), true, false, "in a corner");
                    session.assertClimate(pos.east(4), true, false, "the wall itself, which could be a hive");
                    session.assertClimate(pos.east(5), false, false, "behind the wall");
                    session.assertClimate(pos.above(5), false, false, "on the roof");
                    session.level.setBlockAndUpdate(pos.offset(4, 0, 0), Blocks.AIR.defaultBlockState());
                    session.assertClimate(pos.east(5), false, false, "right after a hole was made");
                })
                .thenExecuteAfter(25, () -> {
                    helper.assertFalse(room(session, pos).isCovered(), "a hole in the wall");
                    helper.assertValueEqual(room(session, pos).opening(), pos.east(5), "where it is open");
                    session.assertClimate(pos.east(5), true, false, "through the hole");
                    session.assertClimate(pos.west(5), true, false, "and by distance again everywhere");
                    BlockState door = Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.OPEN, true);
                    session.level.setBlock(pos.east(4), door, Block.UPDATE_ALL | Block.UPDATE_KNOWN_SHAPE);
                })
                .thenExecuteAfter(25, () -> {
                    helper.assertTrue(room(session, pos).isCovered(), "an open door is a wall");
                    session.assertClimate(pos.west(5), false, false, "behind the other wall");
                    // Torches, crops and water are no walls, and a chest in the middle of the room is not the end of it.
                    session.level.setBlockAndUpdate(pos.west(1), Blocks.CHEST.defaultBlockState());
                    session.level.setBlockAndUpdate(pos.west(2), Blocks.TORCH.defaultBlockState());
                })
                .thenExecuteAfter(25, () -> {
                    session.assertClimate(pos.west(1), true, false, "at the chest");
                    session.assertClimate(pos.west(3), true, false, "behind the chest");
                    helper.assertValueEqual(room(session, pos).size(), 7 * 7 * 4 - 1, "air without the chest");
                    session.close();
                })
                .thenSucceed();
    }

    /** The hole is four blocks above the place where the search has seen the sky. */
    @GameTest(template = TEMPLATE, batch = BATCH + "_roof", skyAccess = true)
    public static void aBlockInTheRoofClosesTheRoom(GameTestHelper helper) {
        Session session = new Session(helper);
        BlockPos pos = session.pos;
        house(session, 2, 6);
        session.level.setBlockAndUpdate(pos.offset(1, 6, 1), Blocks.AIR.defaultBlockState());
        session.device(pos, ClimateSource.warm(10));
        // A clock in the room must not stop the search.
        helper.onEachTick(() -> {
            if (helper.getTick() < 90) {
                session.level.updateNeighborsAt(pos.offset(1, 0, 0), Blocks.AIR);
            }
        });
        helper.startSequence()
                .thenExecuteAfter(25, () -> {
                    helper.assertFalse(room(session, pos).isCovered(), "a hole in the roof");
                    helper.assertTrue(room(session, pos).opening().getY() < pos.getY() + 6, "seen from below");
                    session.level.setBlockAndUpdate(pos.offset(1, 6, 1), Blocks.GLASS.defaultBlockState());
                })
                .thenExecuteAfter(25, () -> {
                    helper.assertTrue(room(session, pos).isCovered(), "closed with a block far above");
                    session.device(pos, ClimateSource.warm(10).inactive());
                    session.assertClimate(pos.east(), false, false, "nothing comes out");
                    helper.assertTrue(room(session, pos).isCovered(), "but the room is still known");
                    session.close();
                })
                .thenSucceed();
    }

    /** Two of the same kind, back to back in a wall. Each has its own side, and one of two blocks is not its own wall. */
    @GameTest(template = TEMPLATE, batch = BATCH + "_neighbours", skyAccess = true)
    public static void aNeighbourIsAWall(GameTestHelper helper) {
        Session session = new Session(helper);
        BlockPos pos = session.pos;
        house(session, 3, 4);
        BlockPos inWall = pos.east(4);
        BlockPos inside = pos.east(3);
        session.set(inWall, Blocks.IRON_BLOCK);
        session.set(inside, Blocks.IRON_BLOCK);
        session.device(inside, ClimateSource.warm(10));
        session.device(inWall, ClimateSource.warm(10).toward(Direction.WEST).length(2));
        helper.startSequence()
                .thenExecuteAfter(25, () -> {
                    helper.assertTrue(room(session, inside).isCovered(), "the other device is a wall");
                    helper.assertTrue(room(session, inWall).isCovered(), "through both of its blocks");
                    session.assertClimate(inWall.east(2), false, false, "outdoors");
                    session.close();
                })
                .thenSucceed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH + "_shared", skyAccess = true)
    public static void devicesShareARoom(GameTestHelper helper) {
        Session session = new Session(helper);
        BlockPos pos = session.pos;
        int before = KernMod.SOURCES.of(session.level).countRooms();
        house(session, 3, 4);
        List<BlockPos> devices = List.of(pos, pos.offset(3, 2, 3), pos.offset(-3, 0, 1));
        devices.forEach(device -> session.device(device, ClimateSource.warm(4)));
        // In the wall, with a side in the room and a side outdoors.
        BlockPos cooler = pos.west(4);
        session.device(cooler, ClimateSource.cold(8).toward(Direction.EAST), ClimateSource.warm(8).toward(Direction.WEST));
        helper.startSequence()
                .thenExecuteAfter(25, () -> {
                    helper.assertValueEqual(KernMod.SOURCES.of(session.level).countRooms(), before + 2, "one room, and outdoors");
                    devices.forEach(device -> helper.assertTrue(room(session, device) == room(session, pos), "the same room"));
                    session.assertClimate(pos.offset(0, 1, 2), true, true, "warm and cold inside");
                    session.assertClimate(pos.west(6), true, false, "only warm outdoors");
                    session.assertClimate(pos.offset(-8, 5, 0), true, false, "above the roof, on the hot side");
                    devices.forEach(session::device);
                    session.device(cooler);
                    helper.assertValueEqual(KernMod.SOURCES.of(session.level).countRooms(), before, "nobody is left");
                    session.close();
                })
                .thenSucceed();
    }

    /** The whole machine, as in the example for other mods. */
    @GameTest(template = TEMPLATE, batch = BATCH + "_machine", skyAccess = true, timeoutTicks = 1_800)
    public static void anAirConditionerUsesWhatItNeeds(GameTestHelper helper) {
        Session session = new Session(helper);
        BlockPos pos = session.pos;
        AirConditionerExample machine = new AirConditionerExample();
        house(session, 3, 4);
        session.restore.push(machine::remove);
        session.restore.push(TestConditions.WARM::reset);
        TestConditions.WARM.start(60);
        machine.energy.receiveEnergy(machine.energy.getMaxEnergyStored(), false);
        int[] energy = {0};
        machine.load(session.level, pos, Direction.NORTH);
        helper.startSequence()
                .thenExecuteAfter(230, () -> {
                    helper.assertValueEqual(machine.device.state(), DeviceState.RUNNING, "in the heat");
                    helper.assertTrue(room(session, pos).isCovered(), "in a house");
                    session.assertClimate(pos.north(2), false, true, "in front");
                    session.assertClimate(pos.south(2), true, false, "behind it");
                    energy[0] = machine.energy.getEnergyStored();
                })
                .thenExecuteAfter(200, () -> {
                    helper.assertValueEqual(energy[0] - machine.energy.getEnergyStored(), 200 * 30, "energy for 10 seconds");
                    KernConfig.IGNORED_MODS.set(List.of("minecraft")); // there is no block of a mod here
                    machine.device.lookNow();
                    helper.assertValueEqual(machine.device.state(), DeviceState.DISABLED, "left out by the setting");
                    KernConfig.IGNORED_MODS.set(List.of());
                    machine.device.lookNow();
                    helper.assertValueEqual(machine.device.state(), DeviceState.RUNNING, "as before");
                    session.level.setBlockAndUpdate(pos.above(4), Blocks.AIR.defaultBlockState());
                })
                .thenExecuteAfter(230, () -> energy[0] = machine.energy.getEnergyStored())
                .thenExecuteAfter(200, () -> {
                    helper.assertValueEqual(energy[0] - machine.energy.getEnergyStored(), 3 * 200 * 30, "three times as much");
                    TestConditions.WARM.reset();
                })
                .thenExecuteAfter(201, () -> {
                    helper.assertValueEqual(machine.device.state(), DeviceState.IDLE, "in mild weather");
                    session.assertClimate(pos.north(2), false, true, "it still counts");
                    session.assertClimate(pos.south(2), false, false, "but nothing comes for free out of its back");
                    machine.onRedstone(true);
                })
                .thenExecuteAfter(2, () -> {
                    helper.assertValueEqual(machine.device.state(), DeviceState.OFF, "with redstone");
                    session.assertClimate(pos.north(2), false, false, "switched off");
                    session.close();
                })
                .thenSucceed();
    }

    /** What a player has set stays in the world. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void thermostatIsSaved(GameTestHelper helper) {
        ClimateDevice device = new ClimateDevice(Thermostat.Job.HEAT, 8, 8, 1);
        device.setThermostat(Thermostat.usual(Thermostat.Job.COOL).withTarget(37));
        CompoundTag tag = new CompoundTag();
        device.save(tag);
        ClimateDevice loaded = new ClimateDevice(Thermostat.Job.HEAT, 8, 8, 1);
        loaded.load(tag);
        helper.assertValueEqual(loaded.thermostat().job(), Thermostat.Job.COOL, "job");
        helper.assertValueEqual(loaded.thermostat().target(), 37f, "target");
        loaded.load(new CompoundTag());
        helper.assertValueEqual(loaded.thermostat().target(), 37f, "nothing saved changes nothing");
        helper.succeed();
    }

    /** Everything that Kern says for devices, in both languages. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void textsAreComplete(GameTestHelper helper) throws IOException {
        List<String> needed = List.of(
                "room.raureif_kern.covered", "room.raureif_kern.open", "room.raureif_kern.too_large", "room.raureif_kern.unknown");
        for (String language : List.of("en_us", "de_de")) {
            try (InputStreamReader reader = new InputStreamReader(
                    KernMod.class.getResourceAsStream("/assets/raureif_kern/lang/" + language + ".json"), StandardCharsets.UTF_8)) {
                JsonObject texts = JsonParser.parseReader(reader).getAsJsonObject();
                needed.forEach(key -> helper.assertTrue(texts.has(key), key + " in " + language));
            }
        }
        helper.succeed();
    }

    /** What the screens of all devices show. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void screensAreComplete(GameTestHelper helper) throws IOException {
        List<String> states = List.of("idle", "off", "enough", "disabled");
        List<String> sprites = new ArrayList<>(List.of("inside", "outside", "too_little_power", "too_weak"));
        List<String> texts = new ArrayList<>(
                List.of("degrees", "lower", "higher", "inside", "outside", "show_room", "room_open", "room_too_large"));
        sprites.addAll(states);
        states.forEach(state -> texts.add("state." + state));
        for (RoomState room : RoomState.values()) {
            sprites.add("room_" + room.name().toLowerCase(Locale.ROOT));
        }
        for (String sprite : sprites) {
            String path = "/assets/raureif_kern/textures/gui/sprites/device/" + sprite + ".png";
            helper.assertTrue(KernMod.class.getResource(path) != null, path);
        }
        for (String language : List.of("en_us", "de_de")) {
            try (InputStreamReader reader = new InputStreamReader(
                    KernMod.class.getResourceAsStream("/assets/raureif_kern/lang/" + language + ".json"), StandardCharsets.UTF_8)) {
                JsonObject all = JsonParser.parseReader(reader).getAsJsonObject();
                texts.forEach(key -> helper.assertTrue(all.has("screen.raureif_kern." + key), key + " in " + language));
            }
        }
        helper.succeed();
    }

    /** In the tests, yellow glass is greenhouse glass. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void onlyTheHighestBlockIsTheRoof(GameTestHelper helper) {
        ClimateApi climate = ClimateApi.get();
        try (Session session = new Session(helper)) {
            BlockPos pos = session.pos;
            helper.assertFalse(climate.hasGreenhouseRoof(session.level, pos), "open sky");
            session.set(pos, Blocks.YELLOW_STAINED_GLASS);
            helper.assertFalse(climate.hasGreenhouseRoof(session.level, pos), "the block at the position itself");
            session.set(pos.above(4), Blocks.GLASS);
            helper.assertFalse(climate.hasGreenhouseRoof(session.level, pos), "ordinary glass");
            session.set(pos.above(4), Blocks.YELLOW_STAINED_GLASS);
            helper.assertTrue(climate.hasGreenhouseRoof(session.level, pos), "greenhouse glass");
            helper.assertTrue(climate.isSheltered(session.level, pos), "it is a roof too");
            session.set(pos.above(5), Blocks.WHITE_CARPET);
            helper.assertTrue(climate.hasGreenhouseRoof(session.level, pos), "a carpet on top of it");
            session.set(pos.above(8), Blocks.OAK_LEAVES);
            helper.assertFalse(climate.hasGreenhouseRoof(session.level, pos), "below a tree");
            helper.assertFalse(climate.hasGreenhouseRoof(session.level, pos.offset(100_000, 0, 0)), "a chunk that is not loaded");
        }
        helper.succeed();
    }
}
