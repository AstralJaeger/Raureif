package io.github.astraljaeger.raureif.glut.platform;

import com.mojang.serialization.MapCodec;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Fallable;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.jetbrains.annotations.Nullable;

/**
 * A bamboo pipe inside of another block, which it looks like. There is one of these for solid blocks, one for glass and one for
 * greenhouse glass: light, roofs and the heat of a room ask the block itself, and so they get the right answer.
 */
final class PipeInWallBlock extends PieceBlock implements EntityBlock {
    private static final MapCodec<PipeInWallBlock> CODEC = simpleCodec(PipeInWallBlock::new);

    PipeInWallBlock(Properties properties) {
        super(properties);
    }

    /** What it is hidden in. Air if that is not known, for example because its mod is gone. */
    static BlockState wall(BlockGetter level, BlockPos pos) {
        BlockState drawn = level.getModelData(pos).get(PipeInWallEntity.WALL); // other threads may only ask this
        if (drawn != null) {
            return drawn;
        }
        return level.getBlockEntity(pos) instanceof PipeInWallEntity entity ? entity.wall() : Blocks.AIR.defaultBlockState();
    }

    // Put it in, and take it out

    /** Puts the block in the hand around a pipe. */
    static ItemInteractionResult wrap(ItemStack stack, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        BlockState wall = stack.getItem() instanceof BlockItem item
                ? item.getBlock().getStateForPlacement(new InPlace(player, hand, stack, hit))
                : null;
        if (wall == null || !isOrdinary(wall, level, pos)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        BlockState next = updateFromNeighbourShapes(blockFor(wall, level, pos).defaultBlockState(), level, pos);
        if (!level.isUnobstructed(next, pos, CollisionContext.of(player))) {
            return ItemInteractionResult.FAIL;
        }
        if (!level.isClientSide) {
            level.setBlock(pos, next, UPDATE_ALL);
            ((PipeInWallEntity) level.getBlockEntity(pos)).setWall(wall);
            SoundType sound = wall.getSoundType(level, pos, player);
            level.playSound(null, pos, sound.getPlaceSound(), SoundSource.BLOCKS, (sound.getVolume() + 1) / 2, sound.getPitch() * 0.8f);
            stack.consume(1, player);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    /** For a block that goes where the pipe is, and not beside it. Otherwise one slab beside another would become two. */
    private static final class InPlace extends BlockPlaceContext {
        InPlace(Player player, InteractionHand hand, ItemStack stack, BlockHitResult hit) {
            super(player, hand, stack, hit);
        }

        @Override
        public BlockPos getClickedPos() {
            return getHitResult().getBlockPos();
        }
    }

    /** A full block that does nothing by itself, because in here it could not do it. Tinted glass would let light through. */
    private static boolean isOrdinary(BlockState wall, Level level, BlockPos pos) {
        return wall.isCollisionShapeFullBlock(level, pos)
                && !wall.hasBlockEntity()
                && !wall.isSignalSource()
                && wall.getLightEmission(level, pos) == 0
                && (wall.isSolidRender(level, pos) || wall.getLightBlock(level, pos) <= 1)
                && !(wall.getBlock() instanceof Fallable);
    }

    private static Block blockFor(BlockState wall, Level level, BlockPos pos) {
        if (wall.is(GlutMod.GREENHOUSE_ROOF)) {
            return GlutMod.PIPE_IN_GREENHOUSE_GLASS.get();
        }
        return wall.isSolidRender(level, pos) ? GlutMod.PIPE_IN_WALL.get() : GlutMod.PIPE_IN_GLASS.get();
    }

    private static void unwrap(Level level, BlockPos pos, Player player) {
        ItemStack wall = new ItemStack(wall(level, pos).getBlock());
        level.setBlock(pos, updateFromNeighbourShapes(GlutMod.PIPE.get().defaultBlockState(), level, pos), UPDATE_ALL);
        level.playSound(null, pos, SoundType.BAMBOO_WOOD.getHitSound(), SoundSource.BLOCKS, 1, 1);
        if (!player.hasInfiniteMaterials()) {
            player.getInventory().placeItemBackInInventory(wall);
        }
    }

    @Override
    protected ItemInteractionResult useItemOn(
            ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!stack.is(ItemTags.AXES)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!level.isClientSide) {
            unwrap(level, pos, player);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    /** The game only asks this of a sneaking player with empty hands. */
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!player.isSecondaryUseActive()) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide) {
            unwrap(level, pos, player);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** Both, because both were put there. */
    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        return params.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof PipeInWallEntity entity
                ? List.of(new ItemStack(GlutMod.PIPE_ITEM.get()), new ItemStack(entity.wall().getBlock()))
                : List.of(new ItemStack(GlutMod.PIPE_ITEM.get()));
    }

    // As the block around it

    @Override
    public BlockState getAppearance(
            BlockState state,
            BlockAndTintGetter level,
            BlockPos pos,
            Direction side,
            @Nullable BlockState queryState,
            @Nullable BlockPos queryPos) {
        BlockState wall = wall(level, pos);
        return wall.isAir() ? state : wall;
    }

    /** As glass beside the same glass. */
    @Override
    public boolean hidesNeighborFace(BlockGetter level, BlockPos pos, BlockState state, BlockState neighbour, Direction side) {
        return neighbour.skipRendering(wall(level, pos), side.getOpposite());
    }

    @Override
    public MapColor getMapColor(BlockState state, BlockGetter level, BlockPos pos, MapColor defaultColor) {
        return wall(level, pos).getMapColor(level, pos);
    }

    @Override
    public SoundType getSoundType(BlockState state, LevelReader level, BlockPos pos, @Nullable Entity entity) {
        return wall(level, pos).getSoundType(level, pos, entity);
    }

    @Override
    protected float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
        return wall(level, pos).getDestroyProgress(player, level, pos);
    }

    @Override
    public float getExplosionResistance(BlockState state, BlockGetter level, BlockPos pos, Explosion explosion) {
        return wall(level, pos).getExplosionResistance(level, pos, explosion);
    }

    @Override
    public ItemStack getCloneItemStack(BlockState state, HitResult target, LevelReader level, BlockPos pos, Player player) {
        return new ItemStack(wall(level, pos).getBlock());
    }

    @Override
    protected float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
        return state.canOcclude() ? super.getShadeBrightness(state, level, pos) : 1;
    }

    // The block

    @Override
    boolean pours() {
        return true;
    }

    /** There is no room for water. */
    @Override
    public boolean canPlaceLiquid(@Nullable Player player, BlockGetter level, BlockPos pos, BlockState state, Fluid fluid) {
        return false;
    }

    @Override
    protected MapCodec<PipeInWallBlock> codec() {
        return CODEC;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new PipeInWallEntity(pos, state);
    }
}
