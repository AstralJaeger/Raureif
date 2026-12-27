package io.github.astraljaeger.raureif.wetter.platform;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.grower.TreeGrower;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Blocks as other mods could add them. They are in no tag, and only exist in development. */
@Mod(WetterMod.ID)
public final class TestPlants {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(WetterMod.ID);

    static final DeferredBlock<CropBlock> CROP = BLOCKS.registerBlock(
            "gametest_crop", CropBlock::new, BlockBehaviour.Properties.ofFullCopy(Blocks.WHEAT));

    static final DeferredBlock<Sapling> SAPLING = BLOCKS.registerBlock(
            "gametest_sapling", Sapling::new, BlockBehaviour.Properties.ofFullCopy(Blocks.JUNGLE_SAPLING));

    static final DeferredBlock<Machine> MACHINE = BLOCKS.registerBlock(
            "gametest_machine", Machine::new, BlockBehaviour.Properties.of().randomTicks());

    public TestPlants(IEventBus modBus) {
        BLOCKS.register(modBus);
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
