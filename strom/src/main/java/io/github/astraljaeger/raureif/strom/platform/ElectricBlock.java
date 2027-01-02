package io.github.astraljaeger.raureif.strom.platform;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;

/** A device that is one block. Everything that it does is in its block entity. */
abstract class ElectricBlock extends BaseEntityBlock {
    /** To the player who has placed it. */
    static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;

    /** While it draws energy. */
    static final BooleanProperty LIT = BlockStateProperties.LIT;

    ElectricBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(LIT, false));
    }

    /** Warms everything around it. */
    static final class Heater extends ElectricBlock {
        private static final MapCodec<Heater> CODEC = simpleCodec(Heater::new);

        Heater(Properties properties) {
            super(properties);
        }

        @Override
        protected MapCodec<Heater> codec() {
            return CODEC;
        }

        @Override
        public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
            return ElectricBlockEntity.heater(pos, state);
        }
    }

    /** For a wall: it cools what is in front of it, and the heat comes out at the back. */
    static final class AirConditioner extends ElectricBlock {
        private static final MapCodec<AirConditioner> CODEC = simpleCodec(AirConditioner::new);

        AirConditioner(Properties properties) {
            super(properties);
        }

        @Override
        protected MapCodec<AirConditioner> codec() {
            return CODEC;
        }

        @Override
        public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
            return ElectricBlockEntity.airConditioner(pos, state);
        }

        @Override
        public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
            if (!state.getValue(LIT) || random.nextInt(3) > 0) {
                return;
            }
            Direction out = state.getValue(FACING);
            double beside = (random.nextDouble() - 0.5) * 0.7;
            level.addParticle(
                    ParticleTypes.SNOWFLAKE,
                    pos.getX() + 0.5 + out.getStepX() * 0.55 + out.getStepZ() * beside,
                    pos.getY() + 0.3 + random.nextDouble() * 0.3,
                    pos.getZ() + 0.5 + out.getStepZ() * 0.55 + out.getStepX() * beside,
                    out.getStepX() * 0.08,
                    0,
                    out.getStepZ() * 0.08);
        }
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected void neighborChanged(
            BlockState state, Level level, BlockPos pos, Block neighbour, BlockPos neighbourPos, boolean moved) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof ElectricBlockEntity device) {
            device.device().look(); // it could be redstone
        }
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player instanceof ServerPlayer && level.getBlockEntity(pos) instanceof ElectricBlockEntity device) {
            player.openMenu(device);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    /** How much energy is stored. */
    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof ElectricBlockEntity device ? device.signal() : 0;
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moved) {
        if (!next.is(this) && level.getBlockEntity(pos) instanceof ElectricBlockEntity device) {
            device.dropBattery();
        }
        super.onRemove(state, level, pos, next, moved);
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return rotate(state, mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, LIT);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }
}
