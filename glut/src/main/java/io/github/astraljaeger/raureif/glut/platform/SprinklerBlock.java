package io.github.astraljaeger.raureif.glut.platform;

import com.mojang.serialization.MapCodec;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.fluids.FluidUtil;

/** Rains on the field below it. */
final class SprinklerBlock extends PieceBlock implements EntityBlock {
    /** What falls out of it. */
    enum Flow implements StringRepresentable {
        NONE,
        WATER,
        LAVA;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    static final EnumProperty<Flow> FLOW = EnumProperty.create("flow", Flow.class);

    private static final MapCodec<SprinklerBlock> CODEC = simpleCodec(SprinklerBlock::new);
    private static final VoxelShape SHAPE = Shapes.or(box(6, 5, 6, 10, 10, 10), box(3, 2, 3, 13, 5, 13));

    /** The game only asks for them now and then, so many fall at once. */
    private static final int DROPS = 24;

    SprinklerBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(FLOW, Flow.NONE));
    }

    @Override
    boolean pours() {
        return false;
    }

    /** It could be redstone. */
    @Override
    protected void neighborChanged(
            BlockState state, Level level, BlockPos pos, Block neighbour, BlockPos neighbourPos, boolean moved) {
        if (level instanceof ServerLevel server) {
            Networks.of(server).serve(server, pos);
        }
    }

    /** Somebody always asks what else it can rain. See {@link SprinklerBlockEntity.Joke}. */
    @Override
    protected ItemInteractionResult useItemOn(
            ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        boolean isLava = FluidUtil.getFluidContained(stack).filter(fluid -> fluid.is(Fluids.LAVA)).isPresent();
        if (!isLava || isConnected(state)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (level instanceof ServerLevel && level.getBlockEntity(pos) instanceof SprinklerBlockEntity sprinkler) {
            sprinkler.joke.open();
            FluidUtil.interactWithFluidHandler(player, hand, level, pos, hit.getDirection());
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    static boolean isConnected(BlockState state) {
        return SIDES.values().stream().anyMatch(state::getValue);
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (level.getBlockEntity(pos) instanceof SprinklerBlockEntity sprinkler) {
            sprinkler.joke.tick(level);
        }
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        Flow flow = state.getValue(FLOW);
        if (flow == Flow.NONE) {
            return;
        }
        for (int i = 0; i < DROPS; i++) {
            double x = pos.getX() + 0.5 + (random.nextDouble() * 2 - 1) * (SprinklerBlockEntity.REACH + 0.5);
            double z = pos.getZ() + 0.5 + (random.nextDouble() * 2 - 1) * (SprinklerBlockEntity.REACH + 0.5);
            level.addParticle(flow == Flow.LAVA ? ParticleTypes.FALLING_LAVA : ParticleTypes.FALLING_WATER, x, pos.getY() + 0.1 + random.nextDouble() * 0.3, z, 0, 0, 0);
        }
        if (flow == Flow.WATER && random.nextInt(3) == 0) {
            level.playLocalSound(pos, SoundEvents.WEATHER_RAIN, SoundSource.BLOCKS, 0.08f, 1.4f, false);
        }
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected MapCodec<SprinklerBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(FLOW);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SprinklerBlockEntity(pos, state);
    }
}
