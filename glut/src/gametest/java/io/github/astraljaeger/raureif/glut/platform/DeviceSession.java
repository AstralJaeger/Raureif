package io.github.astraljaeger.raureif.glut.platform;

import com.mojang.authlib.GameProfile;
import io.github.astraljaeger.raureif.glut.platform.DeviceBlock.Part;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

/** High above a test, with a player who can place, click and break. On close, everything there is air again. */
final class DeviceSession implements AutoCloseable {
    private static final int AROUND = 20;

    final GameTestHelper helper;
    final ServerLevel level;
    final BlockPos pos;
    final FakePlayer player;
    private final Deque<BlockPos> changed = new ArrayDeque<>();

    DeviceSession(GameTestHelper helper) {
        this.helper = helper;
        level = helper.getLevel();
        pos = helper.absolutePos(BlockPos.ZERO).offset(8, 110, 8);
        player = FakePlayerFactory.get(level, new GameProfile(new UUID(7, 7), "glut"));
        player.setPos(pos.getCenter().add(0, 3, 0));
        player.getInventory().clearContent();
        player.setShiftKeyDown(false);
        mode(GameType.SURVIVAL);
    }

    void mode(GameType mode) {
        player.setGameMode(mode);
    }

    void set(BlockPos at, Block block) {
        set(at, block.defaultBlockState());
    }

    void set(BlockPos at, BlockState state) {
        changed.push(at.immutable());
        level.setBlock(at, state, Block.UPDATE_ALL | Block.UPDATE_KNOWN_SHAPE);
    }

    BlockState state(BlockPos at) {
        return level.getBlockState(at);
    }

    /** As with a right click on a block below. The player looks to the north, so the block looks to the south. */
    boolean place(Item item, BlockPos at, Direction look) {
        player.setYRot(look.toYRot());
        ItemStack stack = new ItemStack(item);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        InteractionResult result = stack.useOn(new UseOnContext(
                level, player, InteractionHand.MAIN_HAND, stack, new BlockHitResult(at.getCenter(), Direction.UP, at, true)));
        for (Direction side : Direction.values()) {
            changed.push(at.relative(side));
        }
        changed.push(at);
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        return result.consumesAction();
    }

    void click(BlockPos at, ItemStack stack) {
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        player.gameMode.useItemOn(
                player, level, stack, InteractionHand.MAIN_HAND, new BlockHitResult(at.getCenter(), Direction.UP, at, true));
    }

    DeviceBlockEntity device(BlockPos at) {
        BlockState state = state(at);
        return ((DeviceBlock) state.getBlock()).device(level, at, state);
    }

    /** Both blocks, and that they fit together. */
    void assertWhole(BlockPos main, Block block, Direction facing, String what) {
        BlockState first = state(main);
        helper.assertTrue(first.is(block) && first.getValue(DeviceBlock.PART) == Part.MAIN, "main block, " + what + ": " + first);
        helper.assertValueEqual(first.getValue(DeviceBlock.FACING), facing, "side, " + what);
        BlockState second = state(main.relative(((DeviceBlock) block).toSecond(first)));
        helper.assertValueEqual(second, first.setValue(DeviceBlock.PART, Part.SECOND), "second block, " + what);
    }

    /** What lies around, and takes it away. */
    int drops(Item item) {
        List<ItemEntity> found = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(AROUND));
        int count = found.stream()
                .map(ItemEntity::getItem)
                .filter(stack -> stack.is(item))
                .mapToInt(ItemStack::getCount)
                .sum();
        found.stream().filter(entity -> entity.getItem().is(item)).forEach(ItemEntity::discard);
        return count;
    }

    /** Of stone, with air from -west to east, 3 high. The roof can be something else. */
    void house(int west, int east, int half, Block roof) {
        for (BlockPos at : BlockPos.betweenClosed(pos.offset(-west - 1, -1, -half - 1), pos.offset(east + 1, 3, half + 1))) {
            BlockPos offset = at.subtract(pos);
            boolean wall = offset.getX() < -west || offset.getX() > east || Math.abs(offset.getZ()) > half || offset.getY() < 0;
            set(at, offset.getY() == 3 ? roof : wall ? Blocks.STONE : Blocks.AIR);
        }
    }

    @Override
    public void close() {
        TestClimate.fix(null);
        for (BlockPos at : changed) {
            level.removeBlockEntity(at);
            level.setBlock(at, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
        level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(AROUND)).forEach(ItemEntity::discard);
        player.getInventory().clearContent();
    }
}
