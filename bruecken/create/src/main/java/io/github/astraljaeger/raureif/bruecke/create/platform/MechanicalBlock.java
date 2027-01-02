package io.github.astraljaeger.raureif.bruecke.create.platform;

import com.simibubi.create.content.kinetics.base.HorizontalKineticBlock;
import com.simibubi.create.foundation.block.IBE;
import io.github.astraljaeger.raureif.kern.api.ClimateDevice;
import io.github.astraljaeger.raureif.kern.api.Thermostat;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;

/** A machine on a shaft that goes through both of its sides, so several of them can stand in a row. */
final class MechanicalBlock extends HorizontalKineticBlock implements IBE<MechanicalBlockEntity> {
    /** While it does something for its room. */
    static final BooleanProperty LIT = BlockStateProperties.LIT;

    /** Redstone has switched it off, and it takes no stress. */
    static final BooleanProperty POWERED = BlockStateProperties.POWERED;

    final Machine machine;

    private MechanicalBlock(Properties properties, Machine machine) {
        super(properties);
        this.machine = machine;
        registerDefaultState(stateDefinition
                .any()
                .setValue(HORIZONTAL_FACING, Direction.NORTH)
                .setValue(LIT, false)
                .setValue(POWERED, false));
    }

    /** Whoever calls this needs no class of Create to be there. */
    static Block create(Properties properties, Machine machine) {
        return new MechanicalBlock(properties, machine);
    }

    @Override
    public Class<MechanicalBlockEntity> getBlockEntityClass() {
        return MechanicalBlockEntity.class;
    }

    @Override
    @SuppressWarnings("unchecked")
    public BlockEntityType<? extends MechanicalBlockEntity> getBlockEntityType() {
        return (BlockEntityType<MechanicalBlockEntity>) Machines.ENTITY.get();
    }

    // The shaft

    @Override
    public Direction.Axis getRotationAxis(BlockState state) {
        return state.getValue(HORIZONTAL_FACING).getClockWise().getAxis();
    }

    @Override
    public boolean hasShaftTowards(LevelReader level, BlockPos pos, BlockState state, Direction side) {
        return side.getAxis() == getRotationAxis(state);
    }

    /** To the player, but so that it fits to a shaft beside it. Somebody who sneaks decides alone, as for all machines of Create. */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction front = context.getHorizontalDirection().getOpposite();
        Direction shaft = getPreferredHorizontalFacing(context);
        if (shaft != null && shaft.getAxis() == front.getAxis() && !context.isSecondaryUseActive()) {
            front = front.getClockWise();
        }
        return defaultBlockState()
                .setValue(HORIZONTAL_FACING, front)
                .setValue(POWERED, context.getLevel().hasNeighborSignal(context.getClickedPos()));
    }

    // Redstone

    @Override
    protected void neighborChanged(
            BlockState state, Level level, BlockPos pos, Block neighbour, BlockPos neighbourPos, boolean moved) {
        if (!level.isClientSide && state.getValue(POWERED) != level.hasNeighborSignal(pos)) {
            level.setBlock(pos, state.cycle(POWERED), UPDATE_CLIENTS);
            withBlockEntityDo(level, pos, MechanicalBlockEntity::onRedstone);
        }
    }

    // Players

    /** Only with an empty hand, or nobody could build against it. */
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!player.getMainHandItem().isEmpty()) {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer builder) {
            builder.sendSystemMessage(ClimateDevice.describeRoom(builder.serverLevel(), pos));
            ClimateDevice.showRoom(builder, pos);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (machine.job != Thermostat.Job.COOL || !state.getValue(LIT) || random.nextInt(3) > 0) {
            return;
        }
        Direction out = state.getValue(HORIZONTAL_FACING);
        double beside = (random.nextDouble() - 0.5) * 0.7;
        level.addParticle(
                ParticleTypes.SNOWFLAKE,
                pos.getX() + 0.5 + out.getStepX() * 0.55 + out.getStepZ() * beside,
                pos.getY() + 0.3 + random.nextDouble() * 0.4,
                pos.getZ() + 0.5 + out.getStepZ() * 0.55 + out.getStepX() * beside,
                out.getStepX() * 0.08,
                0,
                out.getStepZ() * 0.08);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder.add(LIT, POWERED));
    }
}
