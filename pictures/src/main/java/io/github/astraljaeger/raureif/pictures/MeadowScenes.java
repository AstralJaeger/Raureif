package io.github.astraljaeger.raureif.pictures;

import io.github.astraljaeger.raureif.dunst.platform.DunstScene;
import io.github.astraljaeger.raureif.warte.platform.WarteScene;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.worldgen.features.TreeFeatures;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cat;
import net.minecraft.world.entity.animal.CatVariant;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BlastFurnaceBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/**
 * Pictures of something that is built for them, on a meadow with a wood behind it. South, where z gets larger, is where the camera
 * is.
 */
final class MeadowScenes {
    static final int FORENOON = 2_000;
    private static final int LATE = 11_600;

    // These three are far enough from each other that nobody sees two of them.

    /** By chance, a little more of this wall turns mossy than of most others. Which blocks do depends on the place alone. */
    private static final BlockPos WALL = new BlockPos(-1, 0, 2);
    private static final BlockPos GREENHOUSE = new BlockPos(600, 0, 0);
    private static final BlockPos HEATED_GREENHOUSE = new BlockPos(600, 0, 400);
    private static final BlockPos FACTORY = new BlockPos(0, 0, 600);
    private static final BlockPos ELECTRIC_HOUSE = new BlockPos(600, 0, 800);
    private static final BlockPos GARDEN = new BlockPos(600, 0, 2_000);
    private static final BlockPos LOOKOUT = new BlockPos(600, 0, 1_600);
    private static final BlockPos COTTAGE = new BlockPos(600, 0, 1_200);

    private MeadowScenes() {}

    /** From the middle of a site, as in {@link Site}. */
    static Vec3 point(BlockPos site, double x, double y, double z) {
        return new Vec3(site.getX() + x, World.GROUND + 1 + y, site.getZ() + z);
    }

    // The wall

    static void wall(Stage stage) {
        Shot[] shots = new Shot[2];
        stage.world(World.MEADOW);
        stage.date("summer", 4, FORENOON);
        stage.place("the wall", level -> WALL);
        stage.server("build a castle", 60, level -> buildCastle(new Site(level, WALL)));
        stage.camera(() -> View.at(point(WALL, -6.5, 3.4, 8.5), point(WALL, -1.5, 2.4, 1), 60));
        stage.take("wall-new", shot -> shots[0] = shot);
        // What takes about 200 hours of play. Each block that would age by then does so now, and no other one.
        stage.server("let it age", 60, level -> {
            int blocks = Stage.command(
                    level,
                    "execute positioned " + WALL.getX() + " " + (World.GROUND + 4) + " " + WALL.getZ() + " run raureif aging finish 32");
            stage.say("    " + blocks + " blocks have aged");
        });
        stage.drawn();
        stage.take("wall-aged", shot -> shots[1] = shot);
        stage.check("the aged wall", () -> Checks.aged(shots[0], shots[1]));
    }

    private static final Block[] FLOWERS = {Blocks.DANDELION, Blocks.AZURE_BLUET, Blocks.POPPY, Blocks.OXEYE_DAISY};

    /** A castle on a low bank behind a moat. Moss likes the stones at the water and those behind the flowers most. */
    private static void buildCastle(Site site) {
        site.clear(-26, -16, 26, 22);
        site.wood(-70, -70, 70, -18, 110);
        // The bank, held by a wall in the water
        site.fill(-20, -1, -12, 22, 0, 2, Blocks.DIRT);
        site.fill(-20, 1, -12, 22, 1, 2, Blocks.GRASS_BLOCK);
        site.fill(-20, -3, 3, 22, 1, 3, Blocks.COBBLESTONE);
        // The moat, with lily pads along the wall
        site.fill(-20, -3, 4, 22, -3, 6, Blocks.CLAY);
        site.fill(-20, -2, 4, 22, -1, 6, Blocks.WATER);
        for (int x = -20; x <= 22; x++) {
            if (Math.floorMod(7 * x + 3, 10) < 7) {
                site.set(x, 0, 4, Blocks.LILY_PAD);
            }
        }
        // The wall of the castle, with flowers in front of it
        site.fill(-20, 2, 0, 22, 6, 0, Blocks.STONE_BRICKS);
        site.fill(-20, 6, -2, 22, 6, -1, Blocks.STONE_BRICKS);
        for (int x = -20; x <= 22; x++) {
            if (x % 2 == 0) {
                site.set(x, 7, 0, Blocks.STONE_BRICKS);
            }
            site.set(x, 2, 1, FLOWERS[Math.floorMod(x * x + x / 3, FLOWERS.length)]);
        }
        // The gate, and a bridge with steps down to the path
        site.fill(4, 2, 0, 6, 4, 1, Blocks.AIR);
        for (int side : new int[] {4, 6}) {
            site.set(
                    side,
                    4,
                    0,
                    Blocks.STONE_BRICK_STAIRS
                            .defaultBlockState()
                            .setValue(StairBlock.FACING, side == 4 ? Direction.WEST : Direction.EAST)
                            .setValue(StairBlock.HALF, Half.TOP));
        }
        site.fill(4, 1, -12, 6, 1, 2, Blocks.GRAVEL);
        site.fill(4, 0, 4, 6, 0, 4, Blocks.AIR);
        site.fill(4, 1, 4, 6, 1, 6, Blocks.SPRUCE_PLANKS);
        for (int x = 4; x <= 6; x++) {
            BlockState step = Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.NORTH);
            site.set(x, 1, 7, step);
            site.set(x, 0, 7, Blocks.SPRUCE_PLANKS);
            site.set(x, 0, 8, step);
        }
        site.fill(4, -1, 9, 6, -1, 20, Blocks.GRAVEL);
        // A tower behind the gate
        site.fill(11, 2, -5, 17, 11, 1, Blocks.STONE_BRICKS);
        site.fill(12, 2, -4, 16, 10, 0, Blocks.AIR);
        for (int i = 0; i <= 6; i += 2) {
            site.set(11 + i, 12, 1, Blocks.STONE_BRICKS);
            site.set(11 + i, 12, -5, Blocks.STONE_BRICKS);
            site.set(11, 12, 1 - i, Blocks.STONE_BRICKS);
            site.set(17, 12, 1 - i, Blocks.STONE_BRICKS);
        }
        site.fill(14, 7, 1, 14, 8, 1, Blocks.IRON_BARS);
    }

    // The greenhouse

    /** Of each crop, as many as it gets in 16 days. The game chooses three blocks in 4,096 in each tick. */
    private static final int RANDOM_TICKS = 16 * 24_000 * 3 / 4_096;

    private static final Block[] CROPS = {
        Blocks.WHEAT, Blocks.CARROTS, Blocks.POTATOES, Blocks.WHEAT, Blocks.BEETROOTS, Blocks.CARROTS
    };
    private static final int[] ROWS = {-3, -2, -1, 1, 2, 3};

    static void greenhouse(Stage stage) {
        View view = View.at(point(GREENHOUSE, 7.5, 3.6, 10.5), point(GREENHOUSE, 3.5, 1.8, 0), View.USUAL_FIELD);
        greenhouse(stage, "greenhouse", GREENHOUSE, view, site -> {
            buildGreenhouse(site, Blocks.GLASS);
            // It warms all of it. Right in the middle, its light would keep a single block before the front wall free of snow.
            site.set(0, -1, -1, Blocks.STONE_BRICKS);
            site.set(0, 0, -1, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true));
        });
    }

    /** The same with the blocks of Glut. The camera is closer, and looks at the heater between two posts. */
    static void heater(Stage stage) {
        View view = View.at(point(HEATED_GREENHOUSE, 6.2, 2.6, 8.6), point(HEATED_GREENHOUSE, 4.1, 1.5, 0), View.USUAL_FIELD);
        Shot[] shots = greenhouse(stage, "heater", HEATED_GREENHOUSE, view, site -> {
            buildGreenhouse(site, Site.block("raureif_glut:greenhouse_glass"));
            // A way to the heater, or ripe wheat would hide it
            site.fill(3, -1, 2, 4, -1, 3, Blocks.STONE_BRICKS);
            site.fill(3, 0, 2, 4, 0, 3, Blocks.AIR);
            placeHeater(site, 3, 0, 2);
        });
        stage.check("the heater", () -> Checks.burning(shots[0], HEATER, 40, 0.01));
    }

    private static final String HEATER = "raureif_glut:heater";

    /** With its opening to the camera, and with enough coal for hours. */
    private static void placeHeater(Site site, int x, int y, int z) {
        BlockState heater = Site.block(HEATER).defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH);
        site.set(x, y, z, heater);
        site.set(x, y + 1, z, Site.with(heater, "part", "second"));
        var fuel = site.level.getCapability(Capabilities.ItemHandler.BLOCK, site.at(x, y, z), null);
        fuel.insertItem(0, new ItemStack(Items.COAL, 64), false);
    }

    private static Shot[] greenhouse(Stage stage, String name, BlockPos where, View view, Consumer<Site> build) {
        Shot[] shots = new Shot[1];
        stage.world(World.MEADOW);
        stage.showHoarfrost(true);
        stage.place("the greenhouse", level -> where);
        stage.server("build a greenhouse", 60, level -> build.accept(new Site(level, where)));
        stage.date("winter", 18, LATE);
        // By the rules of the game and of Wetter, only without the waiting. All were sown at the same time.
        stage.server("let crops grow", 60, level -> grow(new Site(level, where), -5, 14, ROWS));
        stage.camera(() -> view);
        stage.take(name, shot -> shots[0] = shot);
        Predicate<Place> isInside = place -> Math.abs(place.blockX() - where.getX()) <= 6
                && Math.abs(place.blockZ() - where.getZ()) <= 5;
        stage.check("the greenhouse", () -> Checks.greenhouse(shots[0], isInside));
        return shots;
    }

    private static void buildGreenhouse(Site site, Block glass) {
        site.clear(-20, -14, 26, 20);
        site.wood(-70, -70, 70, -16, 110);
        // The house: a floor of stone, and walls of glass between posts
        site.fill(-6, -1, -4, 6, -1, 4, Blocks.STONE_BRICKS);
        for (int y = 0; y <= 2; y++) {
            site.fill(-6, y, -4, 6, y, -4, glass);
            site.fill(-6, y, 4, 6, y, 4, glass);
            site.fill(-6, y, -4, -6, y, 4, glass);
            site.fill(6, y, -4, 6, y, 4, glass);
        }
        // A steep roof of glass between rafters. All wood on it is stairs and slabs, on which no snow lies.
        for (int step = 0; step <= 3; step++) {
            for (int side : new int[] {-1, 1}) {
                int z = side * (4 - step);
                BlockState rafter = Blocks.SPRUCE_STAIRS
                        .defaultBlockState()
                        .setValue(StairBlock.FACING, side > 0 ? Direction.NORTH : Direction.SOUTH);
                for (int x = -6; x <= 6; x++) {
                    boolean isWood = step == 0 || Math.floorMod(x + 6, 4) == 0;
                    site.set(x, 3 + step, z, isWood ? rafter : glass.defaultBlockState());
                }
                for (int x : new int[] {-6, 6}) {
                    site.fill(x, 3, z, x, 2 + step, z, glass);
                }
            }
        }
        for (int x : new int[] {-6, 6}) {
            site.fill(x, 3, 0, x, 6, 0, glass);
        }
        site.fill(-6, 7, 0, 6, 7, 0, Blocks.SPRUCE_SLAB);
        for (int x = -6; x <= 6; x += 4) {
            for (int z : new int[] {-4, 4}) {
                site.fill(x, 0, z, x, 2, z, Blocks.STRIPPED_SPRUCE_LOG);
            }
        }
        BlockState door = Blocks.SPRUCE_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.WEST);
        site.set(6, 0, 0, door);
        site.set(6, 1, 0, door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        field(site, -5, 5);
        site.set(5, -1, 0, Blocks.SPRUCE_PLANKS);
        site.set(0, -1, 0, Blocks.STONE_BRICKS);
        // The same field under the open sky
        field(site, 9, 14);
        for (int x = 8; x <= 14; x++) {
            site.set(x, 0, -5, Blocks.SPRUCE_FENCE);
        }
        for (int z = -5; z <= 5; z++) {
            site.set(15, 0, z, Blocks.SPRUCE_FENCE);
        }
        site.tree(-14, 2, TreeFeatures.SPRUCE);
        site.tree(-16, 9, TreeFeatures.BIRCH);
        site.tree(19, -9, TreeFeatures.SPRUCE);
    }

    private static void field(Site site, int from, int to) {
        for (int x = from; x <= to; x++) {
            site.set(x, -1, 0, Blocks.WATER);
            for (int i = 0; i < ROWS.length; i++) {
                site.set(x, -1, ROWS[i], Blocks.FARMLAND.defaultBlockState().setValue(FarmBlock.MOISTURE, FarmBlock.MAX_MOISTURE));
                site.set(x, 0, ROWS[i], CROPS[i]);
            }
        }
    }

    private static void grow(Site site, int from, int to, int... rows) {
        for (int turn = 0; turn < RANDOM_TICKS; turn++) {
            for (int x = from; x <= to; x++) {
                for (int row : rows) {
                    BlockPos pos = site.at(x, 0, row);
                    BlockState state = site.level.getBlockState(pos);
                    if (state.getBlock() instanceof CropBlock) {
                        state.randomTick(site.level, pos, site.level.random);
                    }
                }
            }
        }
    }

    // The garden with rainwater

    private static final String RESERVOIR = "raureif_glut:rain_reservoir";

    /** Of each block of a reservoir, in thousandths of a bucket. */
    private static final int WATER_IN_BLOCK = 12_000;

    private static final int[] BEDS = {-7, -6, -5, -4, -3, -2, -1, 0, 1};

    /** A large reservoir on a base, whose water runs to a field and through a wall of glass to another one. Beside it, a small one in straw. */
    static void rain(Stage stage) {
        Shot[] shots = new Shot[1];
        BlockPos garden = GARDEN.atY(World.GROUND + 1);
        BlockPos large = garden.offset(-9, 3, -4);
        BlockPos small = garden.offset(-7, 0, 0);
        List<BlockPos> sprinklers = List.of(garden.offset(-1, 2, -3), garden.offset(9, 2, -3));
        stage.world(World.MEADOW);
        stage.place("the garden", level -> GARDEN);
        stage.server("build a garden", 60, level -> buildGarden(new Site(level, GARDEN)));
        stage.date("summer", 6, FORENOON);
        // Blocks beside each other become one by themselves, and only then there is room for all the water.
        stage.waitFor("the reservoirs", 60, level -> room(level, large) == 27 * WATER_IN_BLOCK && room(level, small) == 2 * WATER_IN_BLOCK);
        stage.server("fill them, and lay pipes", 60, level -> {
            water(level, large).fill(new FluidStack(Fluids.WATER, 23 * WATER_IN_BLOCK), IFluidHandler.FluidAction.EXECUTE);
            water(level, small).fill(new FluidStack(Fluids.WATER, WATER_IN_BLOCK), IFluidHandler.FluidAction.EXECUTE);
            Site site = new Site(level, GARDEN);
            for (int x = -6; x <= 9; x++) {
                piece(site, x, 3, -3, "raureif_glut:bamboo_pipe");
            }
            sprinklers.forEach(pos -> piece(level, pos, "raureif_glut:sprinkler"));
        });
        BlockPos wall = garden.offset(5, 3, -3);
        Block inGlass = Site.block("raureif_glut:bamboo_pipe_in_greenhouse_glass");
        stage.click(
                "a pipe in the glass",
                View.at(point(GARDEN, 3.5, 4.2, -0.5), wall.getCenter(), View.USUAL_FIELD),
                wall,
                Site.block("raureif_glut:greenhouse_glass").asItem(),
                level -> level.getBlockState(wall).is(inGlass));
        stage.click(
                "a coat of straw",
                View.at(point(GARDEN, -5, 1.7, 2.8), small.getCenter(), View.USUAL_FIELD),
                small,
                Items.HAY_BLOCK,
                level -> level.getBlockState(small).toString().contains("straw=true"));
        stage.waitFor(
                "the sprinklers", 60, level -> sprinklers.stream().allMatch(pos -> level.getBlockState(pos).toString().contains("flow=water")));
        stage.server("let crops grow", 60, level -> grow(new Site(level, GARDEN), -5, 12, BEDS));
        // From close by, to see whether the models are right
        stage.camera(() -> View.at(point(GARDEN, -4.2, 3.4, 4.5), point(GARDEN, -7.6, 2.9, -1.5), View.USUAL_FIELD));
        stage.takeToCompare("rain-reservoirs", shot -> {});
        stage.camera(() -> View.at(point(GARDEN, 1.8, 4.6, 0.6), point(GARDEN, 5, 3.4, -2.5), 60));
        stage.takeToCompare("rain-pipe-in-glass", shot -> {});
        // Close to the sprinkler, or its drops are too small to see
        stage.camera(() -> View.at(point(GARDEN, -2.5, 4.6, 6), point(GARDEN, -1.5, 2.2, -3), View.USUAL_FIELD));
        stage.waitForDrops(20);
        stage.take("rain", shot -> shots[0] = shot);
        stage.check("the garden", () -> Checks.rainwater(shots[0], place -> place.blockX() == small.getX() && place.blockZ() == small.getZ()));
    }

    private static IFluidHandler water(ServerLevel level, BlockPos reservoir) {
        return level.getCapability(Capabilities.FluidHandler.BLOCK, reservoir, null);
    }

    private static int room(ServerLevel level, BlockPos reservoir) {
        return water(level, reservoir).getTankCapacity(0);
    }

    private static void piece(Site site, int x, int y, int z, String block) {
        piece(site.level, site.at(x, y, z), block);
    }

    /** With all that it connects to, as if a player had placed it. */
    private static void piece(ServerLevel level, BlockPos pos, String block) {
        level.setBlockAndUpdate(pos, Block.updateFromNeighbourShapes(Site.block(block).defaultBlockState(), level, pos));
    }

    private static void buildGarden(Site site) {
        site.clear(-20, -14, 26, 20);
        site.wood(-70, -70, 70, -16, 110);
        // High enough for the water to run down
        site.fill(-9, 0, -4, -7, 2, -2, Blocks.STONE_BRICKS);
        site.fill(-9, 3, -4, -7, 5, -2, Site.block(RESERVOIR));
        site.fill(-7, 0, 0, -7, 1, 0, Site.block(RESERVOIR));
        beds(site, -5, 3);
        // Posts below the pipe
        for (int x : new int[] {-6, 4}) {
            site.fill(x, 0, -3, x, 2, -3, Blocks.STRIPPED_SPRUCE_LOG);
        }
        // A greenhouse right beside the field
        Block glass = Site.block("raureif_glut:greenhouse_glass");
        site.fill(5, -1, -8, 13, -1, 2, Blocks.STONE_BRICKS);
        site.fill(5, 0, -8, 13, 5, 2, glass);
        site.fill(6, 0, -7, 12, 4, 1, Blocks.AIR);
        for (int x : new int[] {5, 9, 13}) {
            for (int z : new int[] {-8, 2}) {
                site.fill(x, 0, z, x, 5, z, Blocks.STRIPPED_SPRUCE_LOG);
            }
        }
        beds(site, 6, 12);
        site.tree(-15, -6, TreeFeatures.BIRCH);
        site.tree(18, -9, TreeFeatures.SPRUCE);
    }

    private static void beds(Site site, int from, int to) {
        for (int i = 0; i < BEDS.length; i++) {
            for (int x = from; x <= to; x++) {
                site.set(x, -1, BEDS[i], Blocks.FARMLAND.defaultBlockState().setValue(FarmBlock.MOISTURE, FarmBlock.MAX_MOISTURE));
                site.set(x, 0, BEDS[i], CROPS[i % CROPS.length]);
            }
        }
    }

    // The cottage with the cats

    private static final int MIDNIGHT = 18_000;

    /** The cats of the maintainer. With these names, they get the best places. */
    private static final List<String> CATS = List.of("Findus", "Aristoteles");

    /** A warm room in a blizzard at night. The cats begin at the other end of it, and find the fire by themselves. */
    static void cats(Stage stage) {
        Shot[] shots = new Shot[1];
        BlockPos middle = COTTAGE.atY(World.GROUND + 1);
        BlockPos fire = middle.offset(0, 0, -2);
        List<BlockPos> starts = List.of(middle.offset(-2, 0, 2), middle.offset(-1, 0, 3));
        stage.world(World.MEADOW);
        stage.place("the cottage", level -> COTTAGE);
        stage.server("build a cottage", 60, level -> buildCottage(new Site(level, COTTAGE)));
        stage.date("winter", 18, MIDNIGHT);
        stage.event("blizzard");
        View view = View.at(point(COTTAGE, 2.5, 2.2, 1.9), point(COTTAGE, 0.5, 0.8, -1.6), 64);
        stage.camera(() -> view);
        // Only now, because they belong to the player, and a cat does not stay where its owner is far away.
        stage.server("let the cats in", 30, level -> {
            addCat(level, CATS.get(0), CatVariant.ALL_BLACK, starts.get(0).getBottomCenter());
            addCat(level, CATS.get(1), CatVariant.TABBY, starts.get(1).getBottomCenter());
        });
        stage.waitForCats(CATS);
        stage.camera(() -> view); // a cat can have pushed the player on its way
        stage.take("cats", shot -> shots[0] = shot);
        stage.check("the cats", () -> stage.cats(CATS, starts, fire));
        // Less than elsewhere, because a cat lies in front of the fire.
        stage.check("the heater", () -> Checks.burning(shots[0], HEATER, 150, 0.004));
        Predicate<Place> isInside = place -> Math.abs(place.blockX() - COTTAGE.getX()) <= 4
                && Math.abs(place.blockZ() - COTTAGE.getZ()) <= 4
                && !place.isSky();
        stage.check("the light", () -> Checks.warmLight(shots[0], isInside));
    }

    private static final String FUEL = "screen.raureif_glut.";

    /** The same room by day, and the menu of its heater: first as it should be, and then with a hole in the roof. */
    static void heaterMenu(Stage stage) {
        stage.world(World.MEADOW);
        stage.place("the cottage", level -> COTTAGE);
        stage.server("build a cottage", 60, level -> buildCottage(new Site(level, COTTAGE)));
        stage.date("winter", 18, FORENOON);
        stage.camera(() -> View.at(point(COTTAGE, 2.5, 2.2, 1.9), point(COTTAGE, 0.5, 0.8, -1.6), 64));
        stage.open("the brick heater", MeadowScenes::brickHeater);
        stage.waitForText(FUEL + "runs.heat");
        stage.sayScreen();
        stage.takeScreen("heater-screen");
        stage.menuScale();
        stage.takeWithNumbers("menu-heater", List.of(
                Stage.SLOT, "-", FUEL + "runs.heat", "+", DEVICE + "show_room", DEVICE + "outside"));
        stage.guiScale(0);
        stage.readWithKeyboard(List.of("-", "+", FUEL + "runs.heat", DEVICE + "outside", DEVICE + "show_room"));
        stage.pressWithKeyboard("+");
        stage.pause("let the server answer", 20);
        stage.check("one step more", () -> new Findings().atLeast("the target", stage.screenNumber(FUEL + "runs.heat"), 15));
        stage.closeScreen();

        stage.server("make a hole in the roof", 30, level -> new Site(level, COTTAGE).set(2, 3, 2, Blocks.AIR));
        stage.pause("let the heater look", 260);
        stage.open("the brick heater", MeadowScenes::brickHeater);
        stage.waitForText(DEVICE + "room_open");
        stage.hintWithKeyboard(DEVICE + "room_open", DEVICE + "room_open");
        stage.takeScreen("heater-screen-open");
        stage.closeScreen();
    }

    private static BlockPos brickHeater(ServerLevel level) {
        return new Site(level, COTTAGE).at(0, 0, -2);
    }

    private static Cat addCat(ServerLevel level, String name, ResourceKey<CatVariant> variant, Vec3 place) {
        Cat cat = EntityType.CAT.create(level);
        cat.setVariant(BuiltInRegistries.CAT_VARIANT.getHolderOrThrow(variant));
        cat.setCustomName(Component.literal(name));
        cat.tame(level.getServer().getPlayerList().getPlayers().getFirst());
        cat.moveTo(place);
        level.addFreshEntity(cat);
        return cat;
    }

    /**
     * The two cats of the maintainer, as they really look. First with the coats of the game, and then the same cats with other coats
     * and with the names that make them look like that. Not published, because players should find it themselves.
     */
    static void realCats(Stage stage) {
        Shot[] shots = new Shot[2];
        List<Cat> cats = new ArrayList<>();
        stage.world(World.MEADOW);
        stage.place("the cottage", level -> COTTAGE);
        stage.server("build a cottage", 60, level -> {
            Site site = new Site(level, COTTAGE);
            buildCottage(site);
            site.fill(0, -2, 1, 0, -1, 1, Blocks.AIR); // for the feet of the player, or the floor would push the camera away
        });
        stage.date("winter", 18, FORENOON);
        stage.camera(() -> View.at(point(COTTAGE, 0.5, 0.5, 1.6), point(COTTAGE, 0.5, 0.42, -0.5), 40));
        // On both sides of the fire, because its flames move.
        stage.server("let the cats sit down", 30, level -> {
            cats.add(addCat(level, CATS.get(0), CatVariant.ALL_BLACK, point(COTTAGE, -0.35, 0, -0.5)));
            cats.add(addCat(level, CATS.get(1), CatVariant.TABBY, point(COTTAGE, 1.35, 0, -0.5)));
            for (Cat cat : cats) {
                cat.setNoAi(true); // or they would look around
                cat.setOrderedToSit(true);
                cat.setInSittingPose(true);
            }
        });
        stage.pause("let them appear", 40);
        stage.takeToCompare("cats-of-the-game", shot -> shots[0] = shot);
        stage.server("give them their real names", 30, level -> {
            for (Cat cat : cats) {
                cat.setVariant(BuiltInRegistries.CAT_VARIANT.getHolderOrThrow(CatVariant.WHITE));
                cat.setCustomName(Component.literal("_" + cat.getCustomName().getString()));
            }
        });
        stage.pause("let them change", 40);
        stage.takeToCompare("cats-real", shot -> shots[1] = shot);
        stage.check("the real cats", () -> Checks.realCats(
                shots[0].picture(), shots[1].picture(), stage.part("_" + CATS.get(0)), stage.part("_" + CATS.get(1))));
    }

    private static void buildCottage(Site site) {
        // Those of the last scene would still be at the fire
        site.level.getEntitiesOfClass(Cat.class, new AABB(site.at(0, 0, 0)).inflate(16)).forEach(Cat::discard);
        site.clear(-20, -14, 26, 20);
        site.wood(-70, -70, 70, -16, 110);
        // 7 x 7 x 3 blocks of air between bricks and wood
        site.fill(-4, -1, -4, 4, 3, 4, Blocks.SPRUCE_PLANKS);
        site.fill(-4, 0, -4, 4, 0, 4, Blocks.BRICKS);
        site.fill(-3, 0, -3, 3, 2, 3, Blocks.AIR);
        for (int x : new int[] {-4, 4}) {
            for (int z : new int[] {-4, 4}) {
                site.fill(x, 0, z, x, 3, z, Blocks.STRIPPED_SPRUCE_LOG);
            }
        }
        site.fill(2, 1, -4, 3, 2, -4, Blocks.GLASS);
        site.fill(-4, 1, -1, -4, 2, 1, Blocks.GLASS);
        // Lanterns outside, or the snow in front of the windows would be black
        for (int[] place : new int[][] {{2, -7}, {-7, 0}}) {
            site.fill(place[0], 0, place[1], place[0], 1, place[1], Blocks.SPRUCE_FENCE);
            site.set(place[0], 2, place[1], Blocks.LANTERN);
        }
        // The heater at a chimney of bricks. Beside it is wood, so the free places at the fire are in front of it and on its right.
        site.fill(-1, 0, -3, 1, 2, -3, Blocks.BRICKS);
        site.fill(-1, -1, -3, 1, -1, -2, Blocks.BRICKS);
        site.fill(0, -1, -1, 2, -1, 1, Blocks.GREEN_WOOL);
        site.set(-1, 0, -2, Blocks.SPRUCE_LOG.defaultBlockState().setValue(BlockStateProperties.AXIS, Direction.Axis.Z));
        site.set(-1, 1, -2, Blocks.POTTED_FERN);
        placeHeater(site, 0, 0, -2);
        site.fill(-3, 0, -3, -2, 1, -3, Blocks.BOOKSHELF);
        site.set(-3, 2, -3, Blocks.LANTERN);
        site.set(3, 0, -3, Blocks.BARREL);
        site.set(-2, 2, 1, Blocks.LANTERN.defaultBlockState().setValue(BlockStateProperties.HANGING, true));
        site.set(-3, 0, 1, Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.WEST));
    }

    // The house with an electric heater

    private static final String SCREEN = "screen.raureif_strom.";

    /** What the screens of all devices have in common. */
    private static final String DEVICE = "screen.raureif_kern.";

    /** A living room in winter, and the screen of its heater: first as it should be, and then with a hole in the roof. */
    static void electric(Stage stage) {
        Shot[] shots = new Shot[1];
        stage.world(World.MEADOW);
        stage.place("the electric house", level -> ELECTRIC_HOUSE);
        stage.server("build a house", 60, level -> buildElectricHouse(new Site(level, ELECTRIC_HOUSE)));
        stage.date("winter", 18, FORENOON);
        keepPowered(stage);
        stage.camera(() -> View.at(point(ELECTRIC_HOUSE, 3.1, 2.1, 3.2), point(ELECTRIC_HOUSE, -0.6, 1.1, -3), View.USUAL_FIELD));
        stage.take("electric", shot -> shots[0] = shot);
        stage.check("the heater", () -> Checks.burning(shots[0], "raureif_strom:electric_heater", 100, 0.01)
                .atLeast("places of the air conditioner", shots[0].count(place -> place.block().equals("raureif_strom:air_conditioner")), 20));

        keepPowered(stage);
        stage.open("the heater", level -> electricHeater(level));
        stage.waitForText(DEVICE + "state.enough");
        stage.sayScreen();
        stage.takeScreen("electric-screen");
        stage.menuScale();
        stage.takeWithNumbers("menu-electric", List.of(
                SCREEN + "stored",
                Stage.SLOT,
                "-",
                SCREEN + "target",
                "+",
                SCREEN + "per_tick",
                DEVICE + "show_room",
                DEVICE + "inside",
                DEVICE + "outside",
                DEVICE + "state.enough"));
        stage.guiScale(0);
        stage.readWithKeyboard(List.of(
                "-",
                "+",
                SCREEN + "target",
                DEVICE + "state.enough",
                SCREEN + "per_tick",
                SCREEN + "stored",
                DEVICE + "inside",
                DEVICE + "outside",
                DEVICE + "show_room"));
        stage.pressWithKeyboard("+");
        stage.pause("let the server answer", 20);
        stage.check("one degree more", () -> new Findings().atLeast("the target", stage.screenNumber(SCREEN + "target"), 11));
        stage.closeScreen();

        stage.server("make a hole in the roof", 30, level -> new Site(level, ELECTRIC_HOUSE).set(2, 4, 1, Blocks.AIR));
        keepPowered(stage);
        stage.open("the heater", level -> electricHeater(level));
        stage.waitForText(SCREEN + "needs");
        stage.sayScreen();
        stage.hintWithKeyboard(DEVICE + "room_open", DEVICE + "room_open");
        stage.takeScreen("electric-screen-open");
        stage.closeScreen();
    }

    private static BlockPos electricHeater(ServerLevel level) {
        return new Site(level, ELECTRIC_HOUSE).at(-1, 0, -2);
    }

    /** As with a cable, until the heater has looked around with a full store. */
    private static void keepPowered(Stage stage) {
        for (int i = 0; i < 3; i++) {
            stage.server("give it energy", 30, level -> {
                var energy = level.getCapability(Capabilities.EnergyStorage.BLOCK, electricHeater(level), null);
                while (energy.receiveEnergy(Integer.MAX_VALUE, false) > 0) {}
            });
            stage.pause("let it run", 40);
        }
    }

    private static void buildElectricHouse(Site site) {
        site.clear(-20, -14, 26, 20);
        site.wood(-70, -70, 70, -16, 110);
        // 7 x 7 x 4 blocks of air, as the small house in the guide
        site.fill(-4, -1, -4, 4, 4, 4, Blocks.SPRUCE_PLANKS);
        site.fill(-3, 0, -3, 3, 3, 3, Blocks.AIR);
        for (int x : new int[] {-4, 4}) {
            for (int z : new int[] {-4, 4}) {
                site.fill(x, 0, z, x, 4, z, Blocks.STRIPPED_SPRUCE_LOG);
            }
        }
        site.fill(0, 1, -4, 2, 2, -4, Blocks.GLASS);
        site.fill(-4, 1, -1, -4, 2, 1, Blocks.GLASS);
        site.set(-1, 0, -2, Site.block("raureif_strom:electric_heater").defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH));
        site.set(
                -2,
                2,
                -4,
                Site.block("raureif_strom:air_conditioner").defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH));
        site.fill(-3, 0, -3, -3, 2, -3, Blocks.BOOKSHELF);
        site.set(3, 0, -3, Blocks.CRAFTING_TABLE);
        site.set(3, 1, -3, Blocks.POTTED_FERN);
        site.set(1, 3, -1, Blocks.LANTERN.defaultBlockState().setValue(BlockStateProperties.HANGING, true));
    }

    // The weather station

    private static final String PAGE = "screen.raureif_warte.";

    /** On a quiet day, and then on one for which a blizzard is planned in this world. */
    static void station(Stage stage) {
        Shot[] shots = new Shot[2];
        stage.world(World.MEADOW);
        stage.place("the lookout", level -> LOOKOUT);
        stage.server("build a lookout", 60, level -> buildLookout(new Site(level, LOOKOUT)));
        stage.date("winter", 5, FORENOON);
        // From below the edge of the roof, so that they stand against the sky, and no snow on the roof can hide them
        stage.camera(() -> View.at(point(LOOKOUT, 1.7, 2.7, 3.7), point(LOOKOUT, 0.6, 3.9, 0.5), View.USUAL_FIELD));
        stage.take("station-calm", shot -> shots[0] = shot);

        stage.plannedDay("winter", 8, FORENOON);
        stage.server("let it look", 30, level -> WarteScene.letItLearn(level, stationOf(level)));
        stage.pause("let the light follow", 20);
        stage.take("station", shot -> shots[1] = shot);
        stage.check("the warning", () -> Checks.danger(shots[0], shots[1]));

        stage.open("the station", MeadowScenes::stationOf);
        stage.waitForText(PAGE + "signal.on");
        stage.takeScreen("station-page");
        stage.menuScale();
        stage.takeWithNumbers("menu-station", List.of(
                PAGE + "day.today", PAGE + "day.tomorrow", PAGE + "day.after_tomorrow", PAGE + "reach", PAGE + "signal.on"));
        stage.guiScale(0);
        stage.readWithKeyboard(List.of(PAGE + "day.today", PAGE + "day.tomorrow", PAGE + "day.after_tomorrow", PAGE + "reach", PAGE + "signal.on"));
        stage.hintWithKeyboard(PAGE + "day.today", PAGE + "outlook.soon");
        stage.takeScreen("station-page-hint");
        stage.closeScreen();

        stage.server("take the barometer away", 30, level -> level.setBlockAndUpdate(
                stationOf(level), Site.with(level.getBlockState(stationOf(level)), "barometer", "false")));
        stage.open("the station", MeadowScenes::stationOf);
        stage.waitForText(PAGE + "reach");
        stage.hintWithKeyboard(PAGE + "day.after_tomorrow", PAGE + "barometer");
        stage.takeScreen("station-page-fog");
        stage.closeScreen();
    }

    private static BlockPos stationOf(ServerLevel level) {
        return new Site(level, LOOKOUT).at(0, 3, 0);
    }

    /** A small house with a flat roof. All three stand on its front edge, and the wood is far behind it. */
    private static void buildLookout(Site site) {
        site.clear(-20, -14, 20, 20);
        site.wood(-70, -70, 70, -45, 60);
        site.fill(-4, 0, -6, 4, 1, 0, Blocks.BRICKS);
        site.fill(-3, 0, -5, 3, 1, -1, Blocks.AIR);
        site.fill(-4, 2, -6, 4, 2, 0, Blocks.STONE_BRICKS);
        site.fill(-1, 1, 0, 1, 1, 0, Blocks.GLASS);
        Block station = Site.block("raureif_warte:weather_station");
        site.set(
                0,
                3,
                0,
                Site.with(station.defaultBlockState(), "barometer", "true")
                        .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH));
        site.set(1, 3, 0, Blocks.BELL);
        site.set(-1, 3, 0, Blocks.REDSTONE_LAMP);
        WarteScene.letItLearn(site.level, site.at(0, 3, 0));
    }

    // The factory

    private static final int HALF_FACTORY = 22;

    /** Ten hours of play, which the README says too. This is heavy smog. */
    private static final int MINUTES = 600;

    /**
     * How much of the contrast may be left from 64 blocks on. The fog of this smog leaves 57% of a colour there, and nothing from
     * about 100 blocks on. Without smog, all of it is left.
     */
    private static final double LEFT_IN_SMOG = 0.8;

    static void factory(Stage stage) {
        Shot[] shots = new Shot[2];
        View view = View.at(point(FACTORY, 27, 10, 33), point(FACTORY, -3, 5, -6), View.USUAL_FIELD);
        BlockPos camera = BlockPos.containing(view.eye());
        stage.world(World.MEADOW);
        stage.date("summer", 18, FORENOON);
        stage.place("the factory", level -> FACTORY);
        stage.server("build a factory", 60, level -> buildFactory(new Site(level, FACTORY)));
        stage.camera(() -> view);
        stage.take("factory-clean", shot -> shots[0] = shot);
        stage.server("start all furnaces", 60, level -> fuel(new Site(level, FACTORY)));
        stage.pause("let them burn", 60);
        stage.server("wait for the smoke", 120, level -> {
            DunstScene.burn(level, MINUTES);
            stage.say(String.format("    %.0f smoke at the camera after %d minutes", DunstScene.smoke(level, camera), MINUTES));
        });
        // The haze follows within 5 seconds, and smoke has to rise from the chimneys.
        stage.pause("let the haze come", 300);
        stage.drawn();
        stage.take("factory-smog", shot -> shots[1] = shot);
        stage.check("less sight", () -> Checks.shortSight(shots[0], shots[1], 64, LEFT_IN_SMOG));
        stage.check("the horizon", () -> Checks.greyHorizon(shots[0], shots[1]));
    }

    private static void buildFactory(Site site) {
        int half = HALF_FACTORY;
        site.clear(-half - 10, -30, half + 14, 40);
        site.wood(-110, -110, 110, -34, 260);
        site.wood(-110, -34, -half - 14, 30, 60);
        // The hall: brick pillars, open bays between them, and a flat roof with an edge
        site.fill(-half, -1, -14, half, -1, 2, Blocks.POLISHED_ANDESITE);
        site.fill(-half, 0, -14, half, 8, -14, Blocks.BRICKS);
        site.fill(-half, 0, -14, -half, 8, 0, Blocks.BRICKS);
        site.fill(half, 0, -14, half, 8, 0, Blocks.BRICKS);
        for (int x = -half; x <= half; x += 11) {
            site.fill(x - 1, 0, 0, x + 1, 8, 0, Blocks.BRICKS);
        }
        site.fill(-half, 6, 0, half, 8, 0, Blocks.BRICKS);
        for (int x = -half + 3; x <= half - 3; x++) {
            if (Math.floorMod(x + half, 11) > 2 && Math.floorMod(x + half, 11) < 9) {
                site.set(x, 7, 0, Blocks.GLASS);
            }
        }
        for (int z : new int[] {-11, -7, -3}) {
            for (int side : new int[] {-half, half}) {
                site.fill(side, 2, z - 1, side, 5, z, Blocks.GLASS);
            }
        }
        site.fill(-half - 1, 9, -15, half + 1, 9, 1, Blocks.DEEPSLATE_TILES);
        site.fill(-half, 10, -14, half, 10, 0, Blocks.DEEPSLATE_TILE_SLAB);
        // Two long rows of blast furnaces, four high
        forEachFurnace((x, y, z) -> site.set(
                x, y, z, Blocks.BLAST_FURNACE.defaultBlockState().setValue(BlastFurnaceBlock.FACING, Direction.SOUTH)));
        // Three chimneys
        for (int x : new int[] {-14, 0, 14}) {
            site.fill(x - 1, 9, -11, x + 1, 22, -9, Blocks.BRICKS);
            site.fill(x, 9, -10, x, 22, -10, Blocks.AIR);
            site.set(x, 19, -10, Blocks.HAY_BLOCK);
        }
        // What lies around
        site.fill(-4, -1, 3, 4, -1, 38, Blocks.GRAVEL);
        site.fill(-18, 0, 5, -14, 0, 8, Blocks.COAL_BLOCK);
        site.fill(-17, 1, 6, -15, 1, 7, Blocks.COAL_BLOCK);
        site.fill(11, 0, 5, 14, 1, 6, Blocks.RAW_IRON_BLOCK);
        site.fill(16, 0, 5, 18, 0, 6, Blocks.IRON_BLOCK);
        site.set(17, 1, 5, Blocks.IRON_BLOCK);
        for (int x = 7; x <= 9; x++) {
            site.set(x, 0, 4, Blocks.BARREL);
        }
    }

    private interface Furnace {
        void at(int x, int y, int z);
    }

    private static void forEachFurnace(Furnace furnace) {
        for (int x = -HALF_FACTORY + 1; x < HALF_FACTORY; x++) {
            for (int y = 0; y <= 3; y++) {
                furnace.at(x, y, -13);
                furnace.at(x, y, -8);
            }
        }
    }

    /** As players would do it. Each one burns for hours with this. */
    private static void fuel(Site site) {
        ServerLevel level = site.level;
        forEachFurnace((x, y, z) -> {
            if (level.getBlockEntity(site.at(x, y, z)) instanceof AbstractFurnaceBlockEntity furnace) {
                furnace.setItem(0, new ItemStack(Items.RAW_IRON, 64));
                furnace.setItem(1, new ItemStack(Items.COAL_BLOCK, 64));
            }
        });
        for (int x : new int[] {-14, 0, 14}) {
            site.set(
                    x,
                    20,
                    -10,
                    Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true).setValue(CampfireBlock.SIGNAL_FIRE, true));
        }
    }
}
