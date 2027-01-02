package io.github.astraljaeger.raureif.warte.platform;

import com.mojang.serialization.MapCodec;
import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import net.minecraft.advancements.critereon.PlayerTrigger;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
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
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/** A box with instruments and a mast. It looks at the sky every 10 seconds, with the block ticks of the game, so it costs nothing between. */
final class StationBlock extends BaseEntityBlock {
    /** To the player who has placed it. */
    static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;

    static final EnumProperty<Sign> SIGN = EnumProperty.create("sign", Sign.class);
    static final BooleanProperty BAROMETER = BooleanProperty.create("barometer");

    static final PlayerTrigger PLACED_OUTSIDE = new PlayerTrigger();

    /** The most ticks between two looks. */
    static final int PAUSE = 200;

    private static final MapCodec<StationBlock> CODEC = simpleCodec(StationBlock::new);
    private static final VoxelShape SHAPE = Shapes.or(box(2, 0, 2, 14, 11, 14), box(1, 11, 1, 15, 12, 15), box(7, 12, 7, 9, 16, 9));

    StationBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition
                .any()
                .setValue(FACING, Direction.NORTH)
                .setValue(SIGN, Sign.BLIND)
                .setValue(BAROMETER, false));
    }

    @Override
    protected MapCodec<StationBlock> codec() {
        return CODEC;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new StationBlockEntity(pos, state);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    /** The game itself also counts a place below glass as open sky, but a station does not. */
    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        ClimateApi climate = ClimateApi.get();
        if (placer instanceof ServerPlayer builder && climate.isActive() && !climate.isSheltered(builder.serverLevel(), pos)) {
            PLACED_OUTSIDE.trigger(builder);
        }
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        // Not all at once for ever, if many were loaded in the same tick.
        level.scheduleTick(pos, this, PAUSE - random.nextInt(20));
        if (level.getBlockEntity(pos) instanceof StationBlockEntity station) {
            station.look(level);
        }
    }

    // Redstone. A bell beside it rings when the signal goes on.

    @Override
    protected boolean isSignalSource(BlockState state) {
        return true;
    }

    @Override
    protected int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction side) {
        return state.getValue(SIGN) == Sign.DANGER ? 15 : 0;
    }

    // Players

    @Override
    protected ItemInteractionResult useItemOn(
            ItemStack stack,
            BlockState state,
            Level level,
            BlockPos pos,
            Player player,
            InteractionHand hand,
            BlockHitResult hit) {
        if (!stack.is(WarteMod.BAROMETER) || state.getValue(BAROMETER) || !player.mayBuild()) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!level.isClientSide) {
            level.setBlockAndUpdate(pos, state.setValue(BAROMETER, true));
            stack.consume(1, player);
            level.playSound(null, pos, SoundEvents.COPPER_PLACE, SoundSource.BLOCKS);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player instanceof ServerPlayer reader && level.getBlockEntity(pos) instanceof StationBlockEntity station) {
            StationPage.show(reader, station.look(reader.serverLevel()));
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    // Shape

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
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
        builder.add(FACING, SIGN, BAROMETER);
    }
}
