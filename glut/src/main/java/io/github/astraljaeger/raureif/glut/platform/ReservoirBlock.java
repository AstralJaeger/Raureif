package io.github.astraljaeger.raureif.glut.platform;

import com.mojang.serialization.MapCodec;
import io.github.astraljaeger.raureif.glut.domain.Joining;
import io.github.astraljaeger.raureif.glut.domain.Joining.Cell;
import io.github.astraljaeger.raureif.glut.domain.Joining.Place;
import io.github.astraljaeger.raureif.glut.domain.Water;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.fluids.FluidUtil;
import org.jetbrains.annotations.Nullable;

/** Collects rain. Blocks beside and above each other become one, see {@link Joining}. */
final class ReservoirBlock extends BaseEntityBlock {
    /** Ticks between two looks at the sky. */
    static final int PAUSE = 200;

    /** Steps in which one sees how much water there is. */
    static final int STEPS = 3;

    private static final List<Place> PLACES = places();

    /** All places of a square, one after the other, so that there are no states that cannot be. */
    static final IntegerProperty PLACE = IntegerProperty.create("place", 0, PLACES.size() - 1);

    static final IntegerProperty LAYER = IntegerProperty.create("layer", 0, Joining.HIGHEST - 1);
    static final IntegerProperty WATER = IntegerProperty.create("water", 0, STEPS);
    static final BooleanProperty FROZEN = BooleanProperty.create("frozen");

    /** All of them show it, but the bale itself belongs to the first block of the lowest layer. So there is never more than one. */
    static final BooleanProperty STRAW = BooleanProperty.create("straw");

    private static final MapCodec<ReservoirBlock> CODEC = simpleCodec(ReservoirBlock::new);

    /** A little lower than a block, or snow would lie on it. */
    private static final VoxelShape COLLISION = box(0, 0, 0, 16, 15, 16);

    ReservoirBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition
                .any()
                .setValue(PLACE, 0)
                .setValue(LAYER, 0)
                .setValue(WATER, 0)
                .setValue(FROZEN, false)
                .setValue(STRAW, false));
    }

    private static List<Place> places() {
        List<Place> places = new ArrayList<>();
        for (int size = 1; size <= Joining.WIDEST; size++) {
            for (int i = 0; i < size * size; i++) {
                places.add(new Place(size, i % size, i / size, 0));
            }
        }
        return places;
    }

    static Place place(BlockState state) {
        Place place = PLACES.get(state.getValue(PLACE));
        return new Place(place.size(), place.x(), place.z(), state.getValue(LAYER));
    }

    static BlockState with(BlockState state, Place place) {
        int index = PLACES.indexOf(new Place(place.size(), place.x(), place.z(), 0));
        return state.setValue(PLACE, index).setValue(LAYER, place.layer());
    }

    static Cell cell(BlockPos pos) {
        return new Cell(pos.getX(), pos.getY(), pos.getZ());
    }

    static BlockPos pos(Cell cell) {
        return new BlockPos(cell.x(), cell.y(), cell.z());
    }

    // Joining

    /** Never loads a chunk. */
    private record Loaded(Level level) implements Joining.Ground {
        @Override
        public boolean isLoaded(Cell cell) {
            return level.getChunkSource().getChunkNow(cell.x() >> 4, cell.z() >> 4) != null;
        }

        @Override
        @Nullable
        public Place at(Cell cell) {
            LevelChunk chunk = level.getChunkSource().getChunkNow(cell.x() >> 4, cell.z() >> 4);
            BlockState state = chunk == null ? null : chunk.getBlockState(pos(cell));
            return state != null && state.getBlock() instanceof ReservoirBlock ? place(state) : null;
        }
    }

    private static void apply(ServerLevel level, Map<Cell, Place> changes) {
        // Those from before too, because a block that stays as it is can have lost others.
        Set<Reservoir> affected = new HashSet<>();
        changes.keySet().forEach(cell -> {
            if (level.getBlockEntity(pos(cell)) instanceof ReservoirBlockEntity block) {
                affected.add(block.whole());
            }
        });
        changes.forEach((cell, place) -> {
            BlockState before = level.getBlockState(pos(cell));
            dropStraw(level, pos(cell), before);
            level.setBlock(pos(cell), with(before, place).setValue(STRAW, false), Block.UPDATE_ALL);
        });
        changes.keySet().forEach(cell -> {
            if (level.getBlockEntity(pos(cell)) instanceof ReservoirBlockEntity block) {
                Reservoir whole = block.whole();
                whole.add(0);
                affected.add(whole);
            }
            Networks.of(level).changed(pos(cell));
        });
        affected.forEach(Reservoir::tellComparators);
    }

    /** It looks around in the next tick, because its block entity is only there after this. */
    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState before, boolean moved) {
        if (!before.is(this) && level instanceof ServerLevel server) {
            level.scheduleTick(pos, this, 1);
            Networks.of(server).changed(pos);
        }
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        level.scheduleTick(pos, this, PAUSE);
        apply(level, Joining.afterLooking(new Loaded(level), cell(pos)));
        if (level.getBlockEntity(pos) instanceof ReservoirBlockEntity block) {
            block.look(level, level.getGameTime());
        }
    }

    /** Its water goes to the others, as far as they have room. */
    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moved) {
        int water = !next.is(this) && level.getBlockEntity(pos) instanceof ReservoirBlockEntity block ? block.water() : 0;
        super.onRemove(state, level, pos, next, moved);
        if (!next.is(this) && level instanceof ServerLevel server) {
            dropStraw(level, pos, state);
            Reservoir rest = Reservoir.around(level, pos, place(state));
            rest.add(water);
            apply(server, Joining.afterRemoving(new Loaded(level), cell(pos), place(state)));
            rest.tellComparators();
            Networks.of(server).changed(pos);
        }
    }

    /** As in a schematic that was turned around. */
    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        Place place = place(state);
        int last = place.size() - 1;
        return with(state, switch (rotation) {
            case NONE -> place;
            case CLOCKWISE_90 -> new Place(place.size(), last - place.z(), place.x(), place.layer());
            case CLOCKWISE_180 -> new Place(place.size(), last - place.x(), last - place.z(), place.layer());
            case COUNTERCLOCKWISE_90 -> new Place(place.size(), place.z(), last - place.x(), place.layer());
        });
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        Place place = place(state);
        int last = place.size() - 1;
        return with(state, switch (mirror) {
            case NONE -> place;
            case LEFT_RIGHT -> new Place(place.size(), place.x(), last - place.z(), place.layer());
            case FRONT_BACK -> new Place(place.size(), last - place.x(), place.z(), place.layer());
        });
    }

    // The look

    /** Several layers look like one tub: what belongs to the rim is only drawn where the same reservoir does not go on. */
    @Override
    protected boolean skipRendering(BlockState state, BlockState beside, Direction side) {
        return side.getAxis().isVertical()
                && beside.is(this)
                && beside.getValue(PLACE).equals(state.getValue(PLACE))
                && beside.getValue(LAYER) == state.getValue(LAYER) + side.getStepY();
    }

    // What players do

    @Override
    protected ItemInteractionResult useItemOn(
            ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        boolean isBale = stack.is(Items.HAY_BLOCK);
        if (isBale || stack.is(ItemTags.AXES) || stack.is(Tags.Items.TOOLS_SHEAR)) {
            BlockState first = first(level, pos, place(state));
            if (first == null) {
                return ItemInteractionResult.FAIL; // nobody there who knows of a bale
            }
            if (first.getValue(STRAW) != isBale) {
                return changeStraw(stack, !isBale, level, pos, player);
            }
        }
        if (FluidUtil.getFluidHandler(stack.copyWithCount(1)).isEmpty()) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!level.isClientSide) {
            FluidUtil.interactWithFluidHandler(player, hand, level, pos, hit.getDirection());
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof ReservoirBlockEntity block ? block.whole().signal() : 0;
    }

    /** The block that has the bale. The others can look different for a while, such as a new layer or what was not loaded. */
    @Nullable
    private static BlockState first(Level level, BlockPos pos, Place place) {
        BlockPos first = pos.offset(-place.x(), -place.layer(), -place.z());
        BlockState state = level.isLoaded(first) ? level.getBlockState(first) : Blocks.AIR.defaultBlockState();
        return state.getBlock() instanceof ReservoirBlock && place(state).equals(new Place(place.size(), 0, 0, 0)) ? state : null;
    }

    /** One bale is enough for all of it. */
    private static ItemInteractionResult changeStraw(ItemStack stack, boolean hasStraw, Level level, BlockPos pos, Player player) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof ReservoirBlockEntity block) {
            block.whole().setStraw(!hasStraw);
            level.playSound(null, pos, hasStraw ? SoundEvents.GRASS_BREAK : SoundEvents.GRASS_PLACE, SoundSource.BLOCKS, 1, 0.8f);
            if (!hasStraw) {
                stack.consume(1, player);
            } else if (!player.hasInfiniteMaterials()) {
                player.getInventory().placeItemBackInInventory(new ItemStack(Items.HAY_BLOCK));
            }
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    /** It falls off when the reservoir gets another shape. */
    private static void dropStraw(Level level, BlockPos pos, BlockState state) {
        Place place = place(state);
        if (state.getValue(STRAW) && place.x() == 0 && place.z() == 0 && place.layer() == 0) {
            popResource(level, pos, new ItemStack(Items.HAY_BLOCK));
        }
    }

    /** What one sees of this much water. Even a little of it can be seen. */
    static int step(int water) {
        return (water * STEPS + Water.MOST - 1) / Water.MOST;
    }

    // The block

    @Override
    protected MapCodec<ReservoirBlock> codec() {
        return CODEC;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return COLLISION;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(PLACE, LAYER, WATER, FROZEN, STRAW);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ReservoirBlockEntity(pos, state);
    }
}
