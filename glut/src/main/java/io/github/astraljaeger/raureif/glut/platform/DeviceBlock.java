package io.github.astraljaeger.raureif.glut.platform;

import io.github.astraljaeger.raureif.kern.api.Thermostat;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

/** A device of two blocks. The main one has the fire, the fuel and everything else, and the other one only belongs to it. */
abstract class DeviceBlock extends BaseEntityBlock {
    enum Part implements StringRepresentable {
        MAIN,
        SECOND;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }

        private Part other() {
            return this == MAIN ? SECOND : MAIN;
        }
    }

    static final EnumProperty<Part> PART = EnumProperty.create("part", Part.class);

    /** To the player who has placed it. */
    static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;

    /** While it burns. */
    static final BooleanProperty LIT = BlockStateProperties.LIT;

    /** What is set, for everybody to see, as on a repeater. */
    static final IntegerProperty THERMOSTAT = IntegerProperty.create("thermostat", 1, Thermostat.STEPS);

    DeviceBlock(Properties properties, Thermostat.Job job) {
        super(properties);
        registerDefaultState(stateDefinition
                .any()
                .setValue(PART, Part.MAIN)
                .setValue(FACING, Direction.NORTH)
                .setValue(LIT, false)
                .setValue(THERMOSTAT, Thermostat.usual(job).step()));
    }

    /** From the main block to the second one. */
    abstract Direction toSecond(BlockState state);

    /** Which of the two is where the player has clicked. */
    abstract Part placedFirst();

    abstract DeviceBlockEntity create(BlockPos pos, BlockState state);

    private Direction toOther(BlockState state) {
        Direction direction = toSecond(state);
        return state.getValue(PART) == Part.MAIN ? direction : direction.getOpposite();
    }

    private BlockPos main(BlockState state, BlockPos pos) {
        return state.getValue(PART) == Part.MAIN ? pos : pos.relative(toOther(state));
    }

    /** From both blocks. Null for half a device, which only commands can make. */
    @Nullable
    DeviceBlockEntity device(BlockGetter level, BlockPos pos, BlockState state) {
        return level.getBlockEntity(main(state, pos)) instanceof DeviceBlockEntity device ? device : null;
    }

    // Two blocks that belong together

    @Override
    @Nullable
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState state = defaultBlockState()
                .setValue(FACING, context.getHorizontalDirection().getOpposite())
                .setValue(PART, placedFirst());
        BlockPos other = context.getClickedPos().relative(toOther(state));
        Level level = context.getLevel();
        return !level.isOutsideBuildHeight(other)
                        && level.getBlockState(other).canBeReplaced(context)
                        && level.getWorldBorder().isWithinBounds(other)
                ? state
                : null;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        level.setBlockAndUpdate(
                pos.relative(toOther(state)), state.setValue(PART, state.getValue(PART).other()));
    }

    @Override
    protected void neighborChanged(
            BlockState state, Level level, BlockPos pos, Block neighbour, BlockPos neighbourPos, boolean moved) {
        if (!level.isClientSide && device(level, pos, state) instanceof DeviceBlockEntity device) {
            device.device().look(); // it could be redstone
        }
    }

    /** Without its other half, neither of them stays. */
    @Override
    protected BlockState updateShape(
            BlockState state, Direction side, BlockState neighbour, LevelAccessor level, BlockPos pos, BlockPos neighbourPos) {
        if (side != toOther(state)) {
            return state;
        }
        boolean fits = neighbour.is(this)
                && neighbour.getValue(PART) != state.getValue(PART)
                && neighbour.getValue(FACING) == state.getValue(FACING);
        return fits ? state : Blocks.AIR.defaultBlockState();
    }

    /** Only the main block drops the item. So without this, one could get it in Creative, or with bare hands, at the other one. */
    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        BlockPos main = main(state, pos);
        if (!level.isClientSide
                && !main.equals(pos)
                && (player.isCreative() || !player.hasCorrectToolForDrops(state, level, pos))
                && level.getBlockState(main).is(this)) {
            level.setBlock(main, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
            level.levelEvent(player, LevelEvent.PARTICLES_DESTROY_BLOCK, main, Block.getId(state));
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moved) {
        if (!next.is(this) && level.getBlockEntity(pos) instanceof DeviceBlockEntity device) {
            device.dropFuel();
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
        builder.add(PART, FACING, LIT, THERMOSTAT);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    /** Both look the same way, so that nobody has to ask the other one. */
    void update(ServerLevel level, BlockPos pos, BlockState state, boolean lit, int thermostat) {
        for (BlockPos each : new BlockPos[] {pos, pos.relative(toOther(state))}) {
            BlockState before = level.getBlockState(each);
            if (before.is(this)) {
                level.setBlockAndUpdate(each, before.setValue(LIT, lit).setValue(THERMOSTAT, thermostat));
            }
        }
    }

    // What players do

    @Override
    protected ItemInteractionResult useItemOn(
            ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!DeviceBlockEntity.isFuel(stack)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (player instanceof ServerPlayer server
                && device(level, pos, state) instanceof DeviceBlockEntity device
                && !device.addFuel(server, hand)) {
            server.openMenu(device); // nothing fits, so the player has to take something out first
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    /** While sneaking, it only shows its room. */
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player instanceof ServerPlayer server && device(level, pos, state) instanceof DeviceBlockEntity device) {
            if (player.isSecondaryUseActive()) {
                device.showRoom(server);
            } else {
                server.openMenu(device);
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return state.getValue(PART) == Part.MAIN;
    }

    /** How much fuel there is, as for a chest. */
    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return device(level, pos, state) instanceof DeviceBlockEntity device ? device.signal() : 0;
    }

    // The block entity

    @Override
    @Nullable
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return state.getValue(PART) == Part.MAIN ? create(pos, state) : null;
    }
}
