package io.github.astraljaeger.raureif.bruecke.create.platform;

import com.mojang.authlib.GameProfile;
import com.simibubi.create.content.contraptions.AbstractContraptionEntity;
import com.simibubi.create.content.contraptions.glue.SuperGlueEntity;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

/** A house high above a test, with machines in it and motors of Create beside it. On close, everything there is air again. */
final class MachineSession implements AutoCloseable {
    final GameTestHelper helper;
    final ServerLevel level;
    final BlockPos pos;
    final FakePlayer player;
    private final Deque<BlockPos> changed = new ArrayDeque<>();

    MachineSession(GameTestHelper helper) {
        this.helper = helper;
        TestChunks.loadAround(helper, 2); // or nothing would turn
        level = helper.getLevel();
        pos = helper.absolutePos(BlockPos.ZERO).offset(8, 110, 8);
        player = FakePlayerFactory.get(level, new GameProfile(new UUID(7, 9), "create"));
        player.setPos(pos.getCenter().add(0, 1, 0));
        player.setGameMode(GameType.SURVIVAL);
    }

    void set(BlockPos at, BlockState state) {
        changed.push(at.immutable());
        level.setBlock(at, state, Block.UPDATE_ALL);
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

    MechanicalBlockEntity place(Block block, BlockPos at, Direction front) {
        set(at, block.defaultBlockState().setValue(MechanicalBlock.HORIZONTAL_FACING, front));
        return machine(at);
    }

    MechanicalBlockEntity machine(BlockPos at) {
        return (MechanicalBlockEntity) level.getBlockEntity(at);
    }

    /** From a motor in the east to the block east of the last place. */
    CreativeMotorBlockEntity drive(BlockPos motor, int shafts, int speed) {
        for (int i = 1; i <= shafts; i++) {
            set(motor.west(i), PackGameTests.state("create:shaft", "axis=x"));
        }
        set(motor, PackGameTests.state("create:creative_motor", "facing=west"));
        CreativeMotorBlockEntity entity = (CreativeMotorBlockEntity) level.getBlockEntity(motor);
        entity.generatedSpeed.setValue(speed);
        return entity;
    }

    @Override
    public void close() {
        TestCold.fixed = null;
        level.getEntitiesOfClass(Entity.class, new AABB(pos).inflate(40), entity ->
                        entity instanceof AbstractContraptionEntity || entity instanceof SuperGlueEntity || entity instanceof ItemEntity)
                .forEach(Entity::discard);
        for (BlockPos at : changed) {
            level.setBlock(at, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
    }
}
