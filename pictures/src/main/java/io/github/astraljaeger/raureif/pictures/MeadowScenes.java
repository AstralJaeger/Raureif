package io.github.astraljaeger.raureif.pictures;

import io.github.astraljaeger.raureif.dunst.platform.DunstScene;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.worldgen.features.TreeFeatures;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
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
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;

/**
 * Pictures of something that is built for them, on a meadow with a wood behind it. South, where z gets larger, is where the camera
 * is.
 */
final class MeadowScenes {
    private static final int FORENOON = 2_000;
    private static final int LATE = 11_600;

    // These three are far enough from each other that nobody sees two of them.

    /** By chance, a little more of this wall turns mossy than of most others. Which blocks do depends on the place alone. */
    private static final BlockPos WALL = new BlockPos(-1, 0, 2);
    private static final BlockPos GREENHOUSE = new BlockPos(600, 0, 0);
    private static final BlockPos HEATED_GREENHOUSE = new BlockPos(600, 0, 400);
    private static final BlockPos FACTORY = new BlockPos(0, 0, 600);

    private MeadowScenes() {}

    /** From the middle of a site, as in {@link Site}. */
    private static Vec3 point(BlockPos site, double x, double y, double z) {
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
        greenhouse(stage, "greenhouse", GREENHOUSE, site -> {
            buildGreenhouse(site, Blocks.GLASS);
            // The fire in the middle warms all of it. Its light keeps snow away from the walls, but not from the field.
            site.set(0, 0, 0, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true));
        });
    }

    /** The same with the blocks of Glut. */
    static void heater(Stage stage) {
        greenhouse(stage, "heater", HEATED_GREENHOUSE, site -> {
            buildGreenhouse(site, glut("greenhouse_glass"));
            BlockState heater = glut("heater").defaultBlockState();
            site.set(0, 0, 0, heater);
            site.set(0, 1, 0, with(heater, "part", "second"));
            var fuel = site.level.getCapability(Capabilities.ItemHandler.BLOCK, site.at(0, 0, 0), null);
            fuel.insertItem(0, new ItemStack(Items.COAL, 64), false);
        });
    }

    private static Block glut(String name) {
        return BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("raureif_glut", name));
    }

    /** For blocks of a mod that has no API, because nobody else needs one. */
    private static BlockState with(BlockState state, String property, String value) {
        return withValue(state, state.getBlock().getStateDefinition().getProperty(property), value);
    }

    private static <T extends Comparable<T>> BlockState withValue(BlockState state, Property<T> property, String value) {
        return state.setValue(property, property.getValue(value).orElseThrow());
    }

    private static void greenhouse(Stage stage, String name, BlockPos where, Consumer<Site> build) {
        Shot[] shots = new Shot[1];
        stage.world(World.MEADOW);
        stage.showHoarfrost(true);
        stage.place("the greenhouse", level -> where);
        stage.server("build a greenhouse", 60, level -> build.accept(new Site(level, where)));
        stage.date("winter", 18, LATE);
        // By the rules of the game and of Wetter, only without the waiting. All were sown at the same time.
        stage.server("let crops grow", 60, level -> grow(new Site(level, where)));
        stage.camera(() -> View.at(point(where, 7.5, 3.6, 10.5), point(where, 3.5, 1.8, 0), View.USUAL_FIELD));
        stage.take(name, shot -> shots[0] = shot);
        Predicate<Place> isInside = place -> Math.abs(place.blockX() - where.getX()) <= 6
                && Math.abs(place.blockZ() - where.getZ()) <= 5;
        stage.check("the greenhouse", () -> Checks.greenhouse(shots[0], isInside));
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

    private static void grow(Site site) {
        for (int turn = 0; turn < RANDOM_TICKS; turn++) {
            for (int x = -5; x <= 14; x++) {
                for (int row : ROWS) {
                    BlockPos pos = site.at(x, 0, row);
                    BlockState state = site.level.getBlockState(pos);
                    if (state.getBlock() instanceof CropBlock) {
                        state.randomTick(site.level, pos, site.level.random);
                    }
                }
            }
        }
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
