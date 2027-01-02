package io.github.astraljaeger.raureif.glut.platform;

import io.github.astraljaeger.raureif.glut.domain.Water;
import io.github.astraljaeger.raureif.glut.platform.SprinklerBlock.Flow;
import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.FarmlandWaterManager;
import net.neoforged.neoforge.common.ticket.AABBTicket;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import org.jetbrains.annotations.Nullable;

/** Says that it is there, and keeps its field wet while it runs. Nothing of that has to be saved. */
final class SprinklerBlockEntity extends BlockEntity {
    /** Blocks to each side. */
    static final int REACH = 4;

    /** Blocks down to the lowest farmland. */
    private static final int DEPTH = 4;

    /** Of the farmland. */
    final AABB field;

    /** The game time up to which it has its water. */
    private long paid;

    /** Keeps the farmland wet, without anybody asking for it in between. */
    @Nullable
    private AABBTicket ticket;

    final Joke joke = new Joke();

    SprinklerBlockEntity(BlockPos pos, BlockState state) {
        super(GlutMod.SPRINKLER_ENTITY.get(), pos, state);
        field = AABB.encapsulatingFullBlocks(pos.offset(-REACH, -DEPTH, -REACH), pos.offset(REACH, 0, REACH));
    }

    /** Runs or stops. */
    void serve(ServerLevel level, Network network, long now) {
        if (joke.isOn()) {
            return;
        }
        boolean runs = wantsWater(level) && (now < paid || network.pay(level, worldPosition.getY(), Network.ROUND / 20, now));
        if (runs && now >= paid) {
            paid = now + Network.ROUND;
        }
        show(level, runs ? Flow.WATER : Flow.NONE);
        if (runs && ticket == null) {
            ticket = FarmlandWaterManager.addAABBTicket(level, field);
            Networks.of(level).start(this);
        } else if (runs) {
            ticket.validate(); // it ends if the chunk next door is unloaded
        } else {
            stop(level);
        }
    }

    private void show(ServerLevel level, Flow flow) {
        if (getBlockState().getValue(SprinklerBlock.FLOW) != flow) {
            level.setBlock(worldPosition, getBlockState().setValue(SprinklerBlock.FLOW, flow), Block.UPDATE_CLIENTS);
        }
    }

    /** It rests in the rain, which does the same. */
    private boolean wantsWater(ServerLevel level) {
        ClimateApi climate = ClimateApi.get();
        return climate.isActive()
                && !level.hasNeighborSignal(worldPosition)
                && !level.dimensionType().ultraWarm()
                && !level.isRainingAt(worldPosition.above())
                && (climate.isSheltered(level, worldPosition) || !Outdoors.isFrosty(climate, level, worldPosition, 0));
    }

    private void stop(ServerLevel level) {
        if (ticket != null) {
            ticket.invalidate();
            ticket = null;
            Networks.of(level).stop(this);
        }
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (getLevel() instanceof ServerLevel level) {
            Networks.of(level).ask(worldPosition);
        }
    }

    /** Also when its chunk is unloaded. */
    @Override
    public void setRemoved() {
        super.setRemoved();
        if (getLevel() instanceof ServerLevel level) {
            stop(level);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (joke.isOpen) {
            tag.putInt("lava", joke.lava);
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        joke.isOpen = tag.contains("lava");
        joke.lava = Math.clamp(tag.getInt("lava"), 0, Water.BUCKET);
    }

    /**
     * It rains lava. Never worse than the bucket that the same player could have emptied there:
     *
     * <ul>
     *   <li>Somebody has to pour in the first bucket by hand, where protected land can say no. Only then, pipes can bring more.
     *   <li>It never leaves its chunk, so it does not reach the land of a neighbour.
     *   <li>It hurts as a campfire does, and sets nothing on fire. Villagers, pets and armour stands are spared.
     *   <li>It stops with the game rule for fire, with redstone, and as soon as a pipe is connected.
     * </ul>
     */
    final class Joke implements IFluidHandler {
        private static final int PAUSE = 20;

        private boolean isOpen;
        private int lava;

        boolean isOpen() {
            return isOpen;
        }

        private boolean isOn() {
            return lava > 0 && !SprinklerBlock.isConnected(getBlockState());
        }

        void open() {
            if (!isOpen) {
                isOpen = true;
                setChanged();
                getLevel().invalidateCapabilities(worldPosition);
            }
        }

        void tick(ServerLevel level) {
            if (!isOn()) {
                lava = 0;
                Networks.of(level).serve(level, worldPosition);
                return;
            }
            level.scheduleTick(worldPosition, getBlockState().getBlock(), PAUSE);
            stop(level);
            boolean runs = ClimateApi.get().isActive()
                    && level.getGameRules().getBoolean(GameRules.RULE_DOFIRETICK)
                    && !level.hasNeighborSignal(worldPosition);
            if (runs) {
                lava--;
                setChanged();
                hurt(level);
            }
            show(level, runs && lava > 0 ? Flow.LAVA : Flow.NONE);
        }

        private void hurt(ServerLevel level) {
            ChunkPos chunk = new ChunkPos(worldPosition);
            AABB below = field.intersect(new AABB(
                    chunk.getMinBlockX(), field.minY, chunk.getMinBlockZ(), chunk.getMaxBlockX() + 1, field.maxY, chunk.getMaxBlockZ() + 1));
            for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, below, entity -> below.contains(entity.position()))) {
                boolean isSpared = entity instanceof AbstractVillager
                        || entity instanceof ArmorStand // it would burn
                        || entity instanceof OwnableEntity pet && pet.getOwnerUUID() != null;
                if (!isSpared && isUnderIt(level, entity)) {
                    entity.hurt(level.damageSources().campfire(), 1);
                }
            }
        }

        /** Not below another roof. */
        private boolean isUnderIt(ServerLevel level, LivingEntity entity) {
            Vec3 head = entity.getEyePosition();
            Vec3 drop = new Vec3(head.x, Math.max(head.y, worldPosition.getY()), head.z);
            return level.clip(new ClipContext(drop, head, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, entity)).getType()
                    == HitResult.Type.MISS;
        }

        @Override
        public int getTanks() {
            return 1;
        }

        @Override
        public FluidStack getFluidInTank(int tank) {
            return new FluidStack(Fluids.LAVA, lava);
        }

        @Override
        public int getTankCapacity(int tank) {
            return Water.BUCKET;
        }

        @Override
        public boolean isFluidValid(int tank, FluidStack stack) {
            return stack.is(Fluids.LAVA);
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            if (!isFluidValid(0, resource) || SprinklerBlock.isConnected(getBlockState())) {
                return 0;
            }
            int amount = Math.min(resource.getAmount(), Water.BUCKET - lava);
            if (action.execute() && amount > 0) {
                if (lava == 0) {
                    getLevel().scheduleTick(worldPosition, getBlockState().getBlock(), 1);
                }
                lava += amount;
                setChanged();
            }
            return amount;
        }

        /** Nobody gets it back. */
        @Override
        public FluidStack drain(FluidStack resource, FluidAction action) {
            return FluidStack.EMPTY;
        }

        @Override
        public FluidStack drain(int most, FluidAction action) {
            return FluidStack.EMPTY;
        }
    }
}
