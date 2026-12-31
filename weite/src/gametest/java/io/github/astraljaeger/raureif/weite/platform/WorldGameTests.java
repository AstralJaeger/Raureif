package io.github.astraljaeger.raureif.weite.platform;

import io.github.astraljaeger.raureif.weite.domain.Factors;
import io.github.astraljaeger.raureif.weite.domain.Part;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.apache.commons.io.FileUtils;

/** What a world keeps, whatever happens to it. Each test plays several starts of a server with the folder of a world. */
@GameTestHolder(WeiteMod.ID)
@PrefixGameTestTemplate(false)
public final class WorldGameTests {
    private static final String TEMPLATE = "empty";
    private static final Factors C = new Factors(3, 2, 2);
    private static final Factors OTHER = new Factors(1.5, 1, 4);
    private static final List<ResourceKey<Level>> OVERWORLD = List.of(Level.OVERWORLD);
    private static final Set<Part> ALL = EnumSet.allOf(Part.class);

    private WorldGameTests() {}

    private static Path file(Path world) {
        return world.resolve("data").resolve(WorldFactors.FILE);
    }

    /** One start of a server in which everything works, and its end. */
    private static Factors start(Path world, boolean isStarted, Factors settings, List<ResourceKey<Level>> dimensions) {
        WorldFactors factors = WorldFactors.open(world, isStarted, settings, dimensions);
        factors.created(Level.OVERWORLD, ALL, Set.of());
        return factors.factors(Level.OVERWORLD);
    }

    @GameTest(template = TEMPLATE)
    public static void theSettingsOnlyCountOnce(GameTestHelper helper) throws IOException {
        try (TestLevels levels = new TestLevels(helper)) {
            Path world = levels.folder();
            helper.assertValueEqual(start(world, false, C, OVERWORLD), C, "a new world");
            byte[] written = Files.readAllBytes(file(world));
            helper.assertValueEqual(start(world, true, OTHER, OVERWORLD), C, "with other settings");
            helper.assertValueEqual(start(world, true, Factors.USUAL, OVERWORLD), C, "with usual settings");
            helper.assertValueEqual(start(world, true, C, List.of(Level.NETHER)), C, "with other dimensions");
            helper.assertValueEqual(
                    WorldFactors.open(world, true, OTHER, List.of(Level.NETHER)).sizes().keySet(),
                    Set.of(Level.OVERWORLD),
                    "dimensions");
            // The game takes it for a new one if somebody deletes level.dat.
            helper.assertValueEqual(start(world, false, OTHER, OVERWORLD), C, "without level.dat");
            helper.assertTrue(Arrays.equals(Files.readAllBytes(file(world)), written), "the file has changed");
            Path usual = levels.folder();
            helper.assertValueEqual(start(usual, false, Factors.USUAL, OVERWORLD), Factors.USUAL, "a new world of usual size");
            helper.assertValueEqual(start(usual, true, C, OVERWORLD), Factors.USUAL, "the same with other settings later");
            helper.assertFalse(WorldFactors.open(usual, true, C, OVERWORLD).isOlder(), "it is not older than the mod");
        }
        helper.succeed();
    }

    /** Without the mod, nobody touches the file. The folder can be copied, renamed, or moved from a player to a server. */
    @GameTest(template = TEMPLATE)
    public static void copiesAndWorldsWithoutTheModKeepIt(GameTestHelper helper) throws IOException {
        try (TestLevels levels = new TestLevels(helper)) {
            Path world = levels.folder();
            start(world, false, C, OVERWORLD);
            Path copy = levels.folder().resolve("server").resolve("another name");
            FileUtils.copyDirectory(world.toFile(), copy.toFile());
            helper.assertValueEqual(start(copy, true, OTHER, OVERWORLD), C, "a copy on a server with other settings");
            helper.assertValueEqual(start(world, true, OTHER, OVERWORLD), C, "the original, after some time without the mod");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void olderWorldsStayAsTheyAre(GameTestHelper helper) throws IOException {
        try (TestLevels levels = new TestLevels(helper)) {
            Path older = levels.folder();
            helper.assertValueEqual(start(older, true, C, OVERWORLD), Factors.USUAL, "an older world");
            helper.assertValueEqual(start(older, true, C, OVERWORLD), Factors.USUAL, "the same at the next start");
            helper.assertTrue(WorldFactors.open(older, true, C, OVERWORLD).isOlder(), "nobody can see why");
            // No level.dat, so the game says that it is new. But there is land.
            Path damaged = levels.folder();
            Files.createDirectories(damaged.resolve("region"));
            helper.assertValueEqual(start(damaged, false, C, OVERWORLD), C, "an empty folder for land");
            FileUtils.deleteDirectory(damaged.resolve("data").toFile());
            Files.createFile(damaged.resolve("region").resolve("r.0.0.mca"));
            helper.assertValueEqual(start(damaged, false, C, OVERWORLD), Factors.USUAL, "a world with land, without level.dat");
        }
        helper.succeed();
    }

    /** A dimension of another mod that came while this one was not there. */
    @GameTest(template = TEMPLATE)
    public static void laterDimensionsKeepTheLandTheyHave(GameTestHelper helper) throws IOException {
        try (TestLevels levels = new TestLevels(helper)) {
            Path world = levels.folder();
            ResourceKey<Level> late = TestLevels.dimension("late");
            LevelStem stem = levels.overworld();
            Supplier<WorldFactors.Size> start = () -> {
                WorldFactors factors = WorldFactors.open(world, true, OTHER, OVERWORLD);
                WorldFactors.setCurrent(factors);
                Stretching.whileCreating(late, stem.generator(), () -> NoiseGameTests.usual(levels, stem));
                return factors.sizes().get(late);
            };
            WorldFactors.open(world, false, C, List.of(late));
            Path land = world.resolve("dimensions").resolve(WeiteMod.ID).resolve("late").resolve("region");
            Files.createDirectories(land);
            Files.createFile(land.resolve("r.0.0.mca"));
            WorldFactors.Size kept = new WorldFactors.Size(Factors.USUAL, C, WorldFactors.Note.OTHER_LAND);
            helper.assertValueEqual(start.get(), kept, "land from a time without the mod");
            Files.delete(land.resolve("r.0.0.mca"));
            helper.assertValueEqual(start.get(), kept, "the same at the next start");
            helper.assertFalse(WorldFactors.current().hasProblem(), "that is no problem");
        }
        helper.succeed();
    }

    /** The first start ends before the land is there, or the next one is with a broken mixin. */
    @GameTest(template = TEMPLATE)
    public static void interruptedAndBrokenStarts(GameTestHelper helper) throws IOException {
        try (TestLevels levels = new TestLevels(helper)) {
            Path world = levels.folder();
            WorldFactors.open(world, false, C, OVERWORLD);
            helper.assertValueEqual(start(world, false, OTHER, OVERWORLD), C, "after a crash at the first start");
            byte[] written = Files.readAllBytes(file(world));
            WorldFactors broken = WorldFactors.open(world, true, C, OVERWORLD);
            broken.created(Level.OVERWORLD, Set.of(Part.CLIMATE), Set.of());
            helper.assertValueEqual(
                    broken.broken(Level.OVERWORLD), Set.of(Part.MOUNTAINS, Part.CONTINENTS), "what no longer works");
            helper.assertTrue(broken.hasProblem(), "nobody is told");
            WorldFactors missing = WorldFactors.open(world, true, C, OVERWORLD);
            missing.loaded(Level.OVERWORLD);
            helper.assertValueEqual(missing.broken(Level.OVERWORLD), EnumSet.allOf(Part.class), "without any mixin");
            WorldFactors flat = WorldFactors.open(world, true, C, OVERWORLD);
            flat.keepUsual(Level.OVERWORLD, WorldFactors.Note.NO_NOISES);
            helper.assertTrue(flat.hasProblem(), "a world that became flat");
            helper.assertTrue(Arrays.equals(Files.readAllBytes(file(world)), written), "the world must remember what it had");
            WorldFactors again = WorldFactors.open(world, true, C, OVERWORLD);
            again.created(Level.OVERWORLD, EnumSet.allOf(Part.class), Set.of());
            again.loaded(Level.OVERWORLD);
            helper.assertFalse(again.hasProblem(), "all is well again");
        }
        helper.succeed();
    }

    /** Never guess: wrong land is there for ever. */
    @GameTest(template = TEMPLATE)
    public static void unreadableFilesStopTheServer(GameTestHelper helper) throws IOException {
        try (TestLevels levels = new TestLevels(helper)) {
            Path world = levels.folder();
            start(world, false, C, OVERWORLD);
            byte[] good = Files.readAllBytes(file(world));
            CompoundTag newer = NbtIo.readCompressed(file(world), NbtAccounter.unlimitedHeap());
            newer.putInt("format", 2);
            NbtIo.writeCompressed(newer, file(world));
            assertStops(helper, world, "a newer format");
            Files.write(file(world), Arrays.copyOf(good, good.length / 2));
            assertStops(helper, world, "half of the file");
            Files.write(file(world), new byte[0]);
            assertStops(helper, world, "an empty file");
            // The game was stopped between two steps of saving.
            Files.delete(file(world));
            helper.assertValueEqual(start(world, true, OTHER, OVERWORLD), C, "from the file before");
            // Somebody has deleted a damaged file, and there is land already.
            Path played = levels.folder();
            start(played, false, C, OVERWORLD);
            Files.createDirectories(played.resolve("region"));
            Files.createFile(played.resolve("region").resolve("r.0.0.mca"));
            Files.delete(file(played));
            WorldFactors restored = WorldFactors.open(played, true, OTHER, OVERWORLD);
            helper.assertFalse(restored.hasOtherLand(Level.OVERWORLD), "takes its own land for that of a time without the mod");
            helper.assertValueEqual(
                    restored.sizes().get(Level.OVERWORLD), new WorldFactors.Size(C, C, WorldFactors.Note.LARGER), "from the backup");
        }
        helper.succeed();
    }

    private static void assertStops(GameTestHelper helper, Path world, String what) throws IOException {
        byte[] before = Files.readAllBytes(file(world));
        try {
            WorldFactors.open(world, true, OTHER, OVERWORLD);
            helper.fail("must not start with " + what);
        } catch (IllegalStateException e) {
            helper.assertTrue(e.getMessage().contains(WorldFactors.FILE), "says which file: " + e.getMessage());
        }
        helper.assertTrue(Arrays.equals(Files.readAllBytes(file(world)), before), "must not change " + what);
    }

    /** Worlds of today must still be read by every later version. */
    @GameTest(template = TEMPLATE)
    public static void readsTheFirstFormat(GameTestHelper helper) throws Exception {
        try (TestLevels levels = new TestLevels(helper)) {
            Path world = levels.folder();
            Files.createDirectories(file(world).getParent());
            NbtIo.writeCompressed(
                    TagParser.parseTag("""
                            {format:1,older:0b,dimensions:{
                              "minecraft:overworld":{note:"failed",factors:{climate:2.5d,mountains:1d,continents:1d},asked:{climate:2.5d,mountains:3d,continents:1d}},
                              "minecraft:the_nether":{note:"planned",factors:{climate:4d,mountains:1d,continents:1d},asked:{climate:4d,mountains:1d,continents:1d}},
                              "a:flat":{note:"no_noises",factors:{climate:1d,mountains:1d,continents:1d},asked:{climate:3d,mountains:3d,continents:1d}},
                              "a:large":{note:"large_biomes",factors:{climate:1d,mountains:1d,continents:1d},asked:{climate:3d,mountains:3d,continents:1d}},
                              "a:larger":{note:"larger",factors:{climate:1d,mountains:1d,continents:2d},asked:{climate:1d,mountains:1d,continents:2d}}}}"""),
                    file(world));
            WorldFactors factors = WorldFactors.open(world, true, OTHER, OVERWORLD);
            helper.assertValueEqual(factors.sizes().size(), 5, "dimensions");
            helper.assertValueEqual(
                    factors.sizes().get(Level.OVERWORLD),
                    new WorldFactors.Size(new Factors(2.5, 1, 1), new Factors(2.5, 3, 1), WorldFactors.Note.FAILED),
                    "the Overworld");
            helper.assertValueEqual(factors.factors(Level.NETHER), new Factors(4, 1, 1), "the Nether");
            helper.assertFalse(factors.isOlder(), "not older");
            // And today's version writes it like that.
            factors.created(Level.NETHER, ALL, Set.of());
            CompoundTag written = NbtIo.readCompressed(file(world), NbtAccounter.unlimitedHeap());
            helper.assertValueEqual(written.getInt("format"), 1, "format");
            helper.assertValueEqual(
                    written.getCompound("dimensions").getCompound("minecraft:the_nether"),
                    TagParser.parseTag(
                            "{note:\"larger\",factors:{climate:4d,mountains:1d,continents:1d},asked:{climate:4d,mountains:1d,continents:1d}}"),
                    "the Nether in the file");
        }
        helper.succeed();
    }

    /** The world of this test server is new and flat. */
    @GameTest(template = TEMPLATE)
    public static void theServerOpensItsWorld(GameTestHelper helper) {
        WorldFactors world = WorldFactors.current();
        helper.assertValueEqual(world.sizes().get(Level.OVERWORLD).note(), WorldFactors.Note.NO_NOISES, "a flat world");
        helper.assertFalse(world.isOlder(), "older");
        helper.assertTrue(
                Files.isRegularFile(file(helper.getLevel().getServer().getWorldPath(LevelResource.ROOT))),
                "no file in the world");
        helper.succeed();
    }
}
