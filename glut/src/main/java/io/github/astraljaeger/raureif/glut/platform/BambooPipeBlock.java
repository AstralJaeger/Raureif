package io.github.astraljaeger.raureif.glut.platform;

import com.mojang.serialization.MapCodec;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/** A cane that lies along its way. Where it turns, two of them are tied together. */
final class BambooPipeBlock extends PieceBlock {
    /** Where two sticks hold it, the best place first. Without them, its neighbours do. */
    enum Sticks implements StringRepresentable {
        NONE(null),
        BELOW(Direction.DOWN),
        ABOVE(Direction.UP),
        NORTH(Direction.NORTH),
        EAST(Direction.EAST),
        SOUTH(Direction.SOUTH),
        WEST(Direction.WEST);

        @Nullable
        private final Direction side;

        Sticks(@Nullable Direction side) {
            this.side = side;
        }

        private static Sticks at(Direction side) {
            for (Sticks sticks : values()) {
                if (sticks.side == side) {
                    return sticks;
                }
            }
            return NONE;
        }

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    static final EnumProperty<Sticks> STICKS = EnumProperty.create("sticks", Sticks.class);

    private static final MapCodec<BambooPipeBlock> CODEC = simpleCodec(BambooPipeBlock::new);
    private static final VoxelShape[] SHAPES = shapes();

    BambooPipeBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(STICKS, Sticks.NONE));
    }

    private static VoxelShape[] shapes() {
        VoxelShape[] shapes = new VoxelShape[1 << Direction.values().length];
        for (int i = 0; i < shapes.length; i++) {
            shapes[i] = box(5, 5, 5, 11, 11, 11);
            for (Direction side : Direction.values()) {
                if ((i >> side.ordinal() & 1) == 1) {
                    shapes[i] = Shapes.or(shapes[i], switch (side) {
                        case DOWN -> box(5, 0, 5, 11, 5, 11);
                        case UP -> box(5, 11, 5, 11, 16, 11);
                        case NORTH -> box(5, 5, 0, 11, 11, 5);
                        case SOUTH -> box(5, 5, 11, 11, 11, 16);
                        case WEST -> box(0, 5, 5, 5, 11, 11);
                        case EAST -> box(11, 5, 5, 16, 11, 11);
                    });
                }
            }
        }
        return shapes;
    }

    @Override
    boolean pours() {
        return true;
    }

    /** A block in the hand goes around it. While sneaking, it is placed beside it as usual. */
    @Override
    protected ItemInteractionResult useItemOn(
            ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        return PipeInWallBlock.wrap(stack, level, pos, player, hand, hit);
    }

    /** Where it is open, if it has only one neighbour. */
    @Nullable
    static Direction end(BlockState state) {
        Direction end = null;
        for (Direction side : Direction.values()) {
            if (state.getValue(SIDES.get(side))) {
                if (end != null) {
                    return null;
                }
                end = side.getOpposite();
            }
        }
        return end;
    }

    @Override
    BlockState connect(BlockState state, Direction side, BlockState neighbour, LevelAccessor level, BlockPos pos) {
        BlockState next = super.connect(state, side, neighbour, level, pos);
        return next.setValue(STICKS, sticks(next, level, pos));
    }

    /** Every second one of a line is enough. Both ends of it have some, and so has one that is alone. */
    private static Sticks sticks(BlockState state, LevelAccessor level, BlockPos pos) {
        long neighbours = SIDES.values().stream().filter(state::getValue).count();
        if (neighbours < 2 || (pos.getX() + pos.getY() + pos.getZ()) % 2 == 0) {
            for (Sticks sticks : Sticks.values()) {
                if (sticks.side != null && !state.getValue(SIDES.get(sticks.side))) {
                    BlockPos beside = pos.relative(sticks.side);
                    if (level.getBlockState(beside).isFaceSturdy(level, beside, sticks.side.getOpposite())) {
                        return sticks;
                    }
                }
            }
        }
        return Sticks.NONE;
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        Direction side = state.getValue(STICKS).side;
        BlockState turned = super.rotate(state, rotation);
        return side == null ? turned : turned.setValue(STICKS, Sticks.at(rotation.rotate(side)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        Direction side = state.getValue(STICKS).side;
        BlockState turned = super.mirror(state, mirror);
        return side == null ? turned : turned.setValue(STICKS, Sticks.at(mirror.mirror(side)));
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        int index = 0;
        for (Direction side : Direction.values()) {
            index |= state.getValue(SIDES.get(side)) ? 1 << side.ordinal() : 0;
        }
        return SHAPES[index];
    }

    @Override
    protected MapCodec<BambooPipeBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(STICKS);
    }
}
