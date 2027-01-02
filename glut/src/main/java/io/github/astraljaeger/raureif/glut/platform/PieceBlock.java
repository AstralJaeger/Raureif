package io.github.astraljaeger.raureif.glut.platform;

import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/** Something that leads water on. It holds none itself, and never ticks: {@link Networks} does everything. */
abstract class PieceBlock extends Block implements SimpleWaterloggedBlock {
    /** Where it goes on. */
    static final Map<Direction, BooleanProperty> SIDES = PipeBlock.PROPERTY_BY_DIRECTION;

    private static final BooleanProperty WATERLOGGED = BlockStateProperties.WATERLOGGED;

    PieceBlock(Properties properties) {
        super(properties);
        BlockState state = stateDefinition.any().setValue(WATERLOGGED, false);
        for (BooleanProperty side : SIDES.values()) {
            state = state.setValue(side, false);
        }
        registerDefaultState(state);
    }

    /** Whether it can give water to other blocks than ours, such as a cauldron. */
    abstract boolean pours();

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        BlockState state = defaultBlockState().setValue(WATERLOGGED, level.getFluidState(pos).is(Fluids.WATER));
        for (Direction side : Direction.values()) {
            state = connect(state, side, level.getBlockState(pos.relative(side)), level, pos);
        }
        return state;
    }

    @Override
    protected BlockState updateShape(
            BlockState state, Direction side, BlockState neighbour, LevelAccessor level, BlockPos pos, BlockPos neighbourPos) {
        if (state.getValue(WATERLOGGED)) {
            level.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
        }
        return connect(state, side, neighbour, level, pos);
    }

    BlockState connect(BlockState state, Direction side, BlockState neighbour, LevelAccessor level, BlockPos pos) {
        return state.setValue(SIDES.get(side), isPartner(side, neighbour, level, pos));
    }

    private boolean isPartner(Direction side, BlockState neighbour, LevelAccessor level, BlockPos pos) {
        if (neighbour.getBlock() instanceof PieceBlock) {
            return true;
        }
        if (neighbour.getBlock() instanceof ReservoirBlock) {
            return isOutlet(neighbour, side);
        }
        return pours()
                && side != Direction.UP
                && level instanceof Level real
                && takesWater(real.getCapability(Capabilities.FluidHandler.BLOCK, pos.relative(side), side.getOpposite()));
    }

    /** Water leaves a reservoir at the sides and the bottom of its lowest layer. */
    static boolean isOutlet(BlockState reservoir, Direction toReservoir) {
        return toReservoir != Direction.DOWN && reservoir.getValue(ReservoirBlock.LAYER) == 0;
    }

    private static boolean takesWater(IFluidHandler tank) {
        if (tank == null) {
            return false;
        }
        FluidStack water = new FluidStack(Fluids.WATER, 1);
        for (int i = 0; i < tank.getTanks(); i++) {
            if (tank.isFluidValid(i, water)) {
                return true;
            }
        }
        return false;
    }

    /** Also if only its sides have changed, because something that takes water can be there now. */
    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState before, boolean moved) {
        if (level instanceof ServerLevel server && !(before.is(this) && hasSameSides(state, before))) {
            Networks.of(server).changed(pos);
        }
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moved) {
        super.onRemove(state, level, pos, next, moved);
        if (level instanceof ServerLevel server && !next.is(this)) {
            Networks.of(server).changed(pos);
        }
    }

    private static boolean hasSameSides(BlockState a, BlockState b) {
        return SIDES.values().stream().allMatch(side -> a.getValue(side) == b.getValue(side));
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        BlockState result = state;
        for (Direction side : Direction.Plane.HORIZONTAL) {
            result = result.setValue(SIDES.get(rotation.rotate(side)), state.getValue(SIDES.get(side)));
        }
        return result;
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        BlockState result = state;
        for (Direction side : Direction.Plane.HORIZONTAL) {
            result = result.setValue(SIDES.get(mirror.mirror(side)), state.getValue(SIDES.get(side)));
        }
        return result;
    }

    @Override
    protected FluidState getFluidState(BlockState state) {
        return state.getValue(WATERLOGGED) ? Fluids.WATER.getSource(false) : super.getFluidState(state);
    }

    @Override
    protected boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
        return !state.getValue(WATERLOGGED);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        SIDES.values().forEach(builder::add);
        builder.add(WATERLOGGED);
    }
}
