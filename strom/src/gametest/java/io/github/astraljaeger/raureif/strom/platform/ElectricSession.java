package io.github.astraljaeger.raureif.strom.platform;

import com.mojang.authlib.GameProfile;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

/** A house high above a test, with devices in it. On close, everything there is air again. */
final class ElectricSession implements AutoCloseable {
    final GameTestHelper helper;
    final ServerLevel level;
    final BlockPos pos;
    final FakePlayer player;
    private final Deque<BlockPos> changed = new ArrayDeque<>();

    ElectricSession(GameTestHelper helper) {
        this.helper = helper;
        level = helper.getLevel();
        pos = helper.absolutePos(BlockPos.ZERO).offset(8, 110, 8);
        player = FakePlayerFactory.get(level, new GameProfile(new UUID(7, 9), "strom"));
        player.setPos(pos.getCenter().add(0, 1, 0));
        player.setGameMode(GameType.SURVIVAL);
    }

    void set(BlockPos at, BlockState state) {
        changed.push(at.immutable());
        level.setBlock(at, state, Block.UPDATE_ALL | Block.UPDATE_KNOWN_SHAPE);
    }

    /** Of stone, with so much air to all sides of the middle, and up. */
    void house(int half, int height) {
        for (BlockPos at : BlockPos.betweenClosed(pos.offset(-half - 1, -1, -half - 1), pos.offset(half + 1, height, half + 1))) {
            BlockPos offset = at.subtract(pos);
            boolean wall = Math.abs(offset.getX()) > half
                    || Math.abs(offset.getZ()) > half
                    || offset.getY() < 0
                    || offset.getY() == height;
            set(at, (wall ? Blocks.STONE : Blocks.AIR).defaultBlockState());
        }
    }

    ElectricBlockEntity place(Block block, BlockPos at, Direction front) {
        set(at, block.defaultBlockState().setValue(ElectricBlock.FACING, front));
        return device(at);
    }

    ElectricBlockEntity device(BlockPos at) {
        return (ElectricBlockEntity) level.getBlockEntity(at);
    }

    /** As a cable does it. */
    int fill(BlockPos at, int amount) {
        return level.getCapability(Capabilities.EnergyStorage.BLOCK, at, Direction.DOWN).receiveEnergy(amount, false);
    }

    @Override
    public void close() {
        TestClimate.fix(null);
        player.closeContainer();
        for (BlockPos at : changed) {
            level.removeBlockEntity(at);
            level.setBlock(at, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
        level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(20)).forEach(ItemEntity::discard);
    }
}
