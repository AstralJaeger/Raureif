package io.github.astraljaeger.raureif.glut.platform;

import com.mojang.serialization.MapCodec;
import io.github.astraljaeger.raureif.kern.api.Thermostat;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Two blocks long: one is cold, and the other one has a fire and gives off the heat. It sounds impossible, but there are real
 * refrigerators that run on a flame.
 */
final class CoolerBlock extends DeviceBlock {
    private static final MapCodec<CoolerBlock> CODEC = simpleCodec(CoolerBlock::new);

    CoolerBlock(Properties properties) {
        super(properties, Thermostat.Job.COOL);
    }

    /** The cold side looks at the player who has placed it. */
    @Override
    Direction toSecond(BlockState state) {
        return state.getValue(FACING);
    }

    @Override
    Part placedFirst() {
        return Part.SECOND;
    }

    @Override
    protected MapCodec<CoolerBlock> codec() {
        return CODEC;
    }

    @Override
    DeviceBlockEntity create(BlockPos pos, BlockState state) {
        return DeviceBlockEntity.cooler(pos, state);
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (!state.getValue(LIT)) {
            return;
        }
        boolean cold = state.getValue(PART) == Part.SECOND;
        Direction out = cold ? state.getValue(FACING) : state.getValue(FACING).getOpposite();
        double x = pos.getX() + 0.5 + out.getStepX() * 0.55 + out.getStepZ() * (random.nextDouble() - 0.5) * 0.6;
        double z = pos.getZ() + 0.5 + out.getStepZ() * 0.55 + out.getStepX() * (random.nextDouble() - 0.5) * 0.6;
        double y = pos.getY() + 0.2 + random.nextDouble() * 0.5;
        if (cold) {
            level.addParticle(ParticleTypes.SNOWFLAKE, x, y, z, out.getStepX() * 0.08, 0, out.getStepZ() * 0.08);
            return;
        }
        level.addParticle(ParticleTypes.SMOKE, x, y, z, out.getStepX() * 0.02, 0.02, out.getStepZ() * 0.02);
        if (random.nextInt(8) == 0) {
            level.playLocalSound(
                    x, y, z, SoundEvents.FURNACE_FIRE_CRACKLE, SoundSource.BLOCKS, 0.6f, 0.9f + random.nextFloat() * 0.2f, false);
        }
    }
}
