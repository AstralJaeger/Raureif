package io.github.astraljaeger.raureif.glut.platform;

import com.mojang.serialization.MapCodec;
import io.github.astraljaeger.raureif.kern.api.Thermostat;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** An oven of fired bricks, two blocks high, with a chimney. It warms everything around it. */
final class HeaterBlock extends DeviceBlock {
    private static final VoxelShape CHIMNEY = Shapes.or(
            Block.box(1, 0, 1, 15, 2, 15),
            Block.box(2, 2, 2, 14, 4, 14),
            Block.box(3.5, 4, 3.5, 12.5, 6, 12.5),
            Block.box(5, 6, 5, 11, 8, 11),
            Block.box(6, 8, 6, 10, 14, 10),
            Block.box(5.5, 14, 5.5, 10.5, 16, 10.5));

    private static final MapCodec<HeaterBlock> CODEC = simpleCodec(HeaterBlock::new);

    HeaterBlock(Properties properties) {
        super(properties, Thermostat.Job.HEAT);
    }

    @Override
    Direction toSecond(BlockState state) {
        return Direction.UP;
    }

    @Override
    Part placedFirst() {
        return Part.MAIN;
    }

    @Override
    protected MapCodec<HeaterBlock> codec() {
        return CODEC;
    }

    @Override
    DeviceBlockEntity create(BlockPos pos, BlockState state) {
        return DeviceBlockEntity.heater(pos, state);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(PART) == Part.MAIN ? Shapes.block() : CHIMNEY;
    }

    @Override
    protected boolean useShapeForLightOcclusion(BlockState state) {
        return true;
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (!state.getValue(LIT)) {
            return;
        }
        if (state.getValue(PART) == Part.SECOND) {
            // Like a campfire, but less, because it burns slowly.
            level.addAlwaysVisibleParticle(
                    random.nextInt(3) == 0 ? ParticleTypes.CAMPFIRE_COSY_SMOKE : ParticleTypes.SMOKE,
                    pos.getX() + 0.5 + random.nextGaussian() * 0.05,
                    pos.getY() + 1,
                    pos.getZ() + 0.5 + random.nextGaussian() * 0.05,
                    0,
                    0.05,
                    0);
            return;
        }
        if (random.nextInt(8) == 0) {
            level.playLocalSound(
                    pos.getX() + 0.5,
                    pos.getY() + 0.5,
                    pos.getZ() + 0.5,
                    SoundEvents.FURNACE_FIRE_CRACKLE,
                    SoundSource.BLOCKS,
                    0.8f,
                    0.8f + random.nextFloat() * 0.2f,
                    false);
        }
    }
}
