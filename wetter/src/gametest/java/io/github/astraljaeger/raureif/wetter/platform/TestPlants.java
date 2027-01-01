package io.github.astraljaeger.raureif.wetter.platform;

import com.mojang.serialization.MapCodec;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.TransparentBlock;
import net.minecraft.world.level.block.grower.TreeGrower;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Blocks as other mods could add them. They are in no tag unless it says so, and only exist in development. */
@Mod(WetterMod.ID)
public final class TestPlants {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(WetterMod.ID);

    static final DeferredBlock<CropBlock> CROP = BLOCKS.registerBlock(
            "gametest_crop", CropBlock::new, BlockBehaviour.Properties.ofFullCopy(Blocks.WHEAT));

    static final DeferredBlock<Sapling> SAPLING = BLOCKS.registerBlock(
            "gametest_sapling", Sapling::new, BlockBehaviour.Properties.ofFullCopy(Blocks.JUNGLE_SAPLING));

    static final DeferredBlock<Machine> MACHINE = BLOCKS.registerBlock(
            "gametest_machine", Machine::new, BlockBehaviour.Properties.of().randomTicks());

    private static final BlockBehaviour.Properties WHEAT = BlockBehaviour.Properties.ofFullCopy(Blocks.WHEAT);

    static final DeferredBlock<SparseCrop> SPARSE_CROP =
            BLOCKS.registerBlock("gametest_sparse_crop", SparseCrop::new, WHEAT);

    static final DeferredBlock<BackwardsCrop> BACKWARDS_CROP =
            BLOCKS.registerBlock("gametest_backwards_crop", BackwardsCrop::new, WHEAT);

    static final DeferredBlock<BrokenCrop> BROKEN_CROP =
            BLOCKS.registerBlock("gametest_broken_crop", BrokenCrop::new, WHEAT);

    // These three are in the tag for crops through data of this source set.
    static final DeferredBlock<OffsetPlant> OFFSET_PLANT =
            BLOCKS.registerBlock("gametest_offset_plant", OffsetPlant::new, WHEAT);

    static final DeferredBlock<GappyPlant> GAPPY_PLANT =
            BLOCKS.registerBlock("gametest_gappy_plant", GappyPlant::new, WHEAT);

    static final DeferredBlock<TallPlant> TALL_PLANT =
            BLOCKS.registerBlock("gametest_tall_plant", TallPlant::new, WHEAT);

    static final DeferredBlock<TransparentBlock> GLASS = BLOCKS.registerBlock(
            "gametest_glass", TransparentBlock::new, BlockBehaviour.Properties.ofFullCopy(Blocks.GLASS));

    /** As most mods do it. */
    static final DeferredBlock<FarmBlock> FARMLAND = BLOCKS.registerBlock(
            "gametest_farmland", FarmBlock::new, BlockBehaviour.Properties.ofFullCopy(Blocks.FARMLAND));

    /** Always wet, and not based on the farmland of the game. */
    static final DeferredBlock<FertileSoil> FERTILE_SOIL = BLOCKS.registerBlock(
            "gametest_fertile_soil", FertileSoil::new, BlockBehaviour.Properties.ofFullCopy(Blocks.DIRT));

    public TestPlants(IEventBus modBus) {
        BLOCKS.register(modBus);
    }

    static final class FertileSoil extends Block {
        FertileSoil(BlockBehaviour.Properties properties) {
            super(properties);
        }

        @Override
        public boolean isFertile(BlockState state, BlockGetter level, BlockPos pos) {
            return true;
        }
    }

    /** Has an age with a name of its own, and only uses 0, 3 and 7 of it. */
    static final class SparseCrop extends CropBlock {
        static final IntegerProperty GROWTH = IntegerProperty.create("growth", 0, 7);
        static final BooleanProperty RED = BooleanProperty.create("red");

        SparseCrop(BlockBehaviour.Properties properties) {
            super(properties);
        }

        @Override
        protected IntegerProperty getAgeProperty() {
            return GROWTH;
        }

        @Override
        public BlockState getStateForAge(int age) {
            return super.getStateForAge(age == 0 ? 0 : age <= 3 ? 3 : 7);
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(GROWTH, RED);
        }
    }

    /** Counts down, so a lower number is a later stage. */
    static final class BackwardsCrop extends CropBlock {
        BackwardsCrop(BlockBehaviour.Properties properties) {
            super(properties);
        }

        @Override
        public int getAge(BlockState state) {
            return 7 - super.getAge(state);
        }
    }

    /** Throws an error once somebody asks for another stage. */
    static final class BrokenCrop extends CropBlock {
        int asked;

        BrokenCrop(BlockBehaviour.Properties properties) {
            super(properties);
        }

        @Override
        public BlockState getStateForAge(int age) {
            asked++;
            throw new UnsupportedOperationException("as a mod with an error could do it");
        }
    }

    /** Not a crop of the game, and its first age is 2. */
    static final class OffsetPlant extends Block {
        static final IntegerProperty AGE = IntegerProperty.create("age", 2, 5);

        OffsetPlant(BlockBehaviour.Properties properties) {
            super(properties);
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(AGE);
        }
    }

    /** Its ages are 1, 4 and 9. */
    static final class GappyPlant extends Block {
        static final Property<Integer> AGE = new Property<>("age", Integer.class) {
            @Override
            public Collection<Integer> getPossibleValues() {
                return List.of(9, 1, 4);
            }

            @Override
            public String getName(Integer value) {
                return value.toString();
            }

            @Override
            public Optional<Integer> getValue(String value) {
                return getPossibleValues().stream()
                        .filter(each -> each.toString().equals(value))
                        .findFirst();
            }
        };

        GappyPlant(BlockBehaviour.Properties properties) {
            super(properties);
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(AGE);
        }
    }

    /** Two blocks high from an age on that nobody else knows. */
    static final class TallPlant extends Block {
        static final IntegerProperty AGE = BlockStateProperties.AGE_3;
        static final EnumProperty<DoubleBlockHalf> HALF = EnumProperty.create("part", DoubleBlockHalf.class);

        TallPlant(BlockBehaviour.Properties properties) {
            super(properties);
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(AGE, HALF);
        }
    }

    /** Inherits its growth from a class of its mod. */
    static final class Sapling extends SaplingBase {
        Sapling(BlockBehaviour.Properties properties) {
            super(properties);
        }
    }

    /** Uses the method for bone meal for its natural growth. */
    private abstract static class SaplingBase extends SaplingBlock {
        SaplingBase(BlockBehaviour.Properties properties) {
            super(TreeGrower.JUNGLE, properties);
        }

        @Override
        protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
            performBonemeal(level, random, pos, state);
        }
    }

    /** Fertilises the plant three blocks below. */
    static final class Machine extends Block {
        private static final MapCodec<Machine> CODEC = simpleCodec(Machine::new);

        Machine(BlockBehaviour.Properties properties) {
            super(properties);
        }

        @Override
        protected MapCodec<Machine> codec() {
            return CODEC;
        }

        @Override
        protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
            BlockPos below = pos.below(3);
            BlockState plant = level.getBlockState(below);
            ((BonemealableBlock) plant.getBlock()).performBonemeal(level, random, below, plant);
        }
    }
}
