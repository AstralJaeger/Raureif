package io.github.astraljaeger.raureif.glut.platform;

import io.github.astraljaeger.raureif.glut.domain.Joining.Place;
import io.github.astraljaeger.raureif.glut.domain.Water;
import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Clearable;
import net.minecraft.world.level.biome.Biome.Precipitation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import org.jetbrains.annotations.Nullable;

/** The water of one block. So nothing is lost or doubled, whatever happens to the others. */
final class ReservoirBlockEntity extends BlockEntity implements Clearable {
    private int water;

    /** When it has collected rain for the last time. At first in the far future, so that nothing counts from before its first look. */
    private long collected = Long.MAX_VALUE;

    /** Everything that it belongs to, as far as it is loaded. */
    @Nullable
    private Reservoir whole;

    final IFluidHandler tank = new Tank();

    ReservoirBlockEntity(BlockPos pos, BlockState state) {
        super(GlutMod.RESERVOIR_ENTITY.get(), pos, state);
    }

    int water() {
        return water;
    }

    Reservoir whole() {
        return whole == null || whole.isOver() ? join() : whole;
    }

    /** Looks for the others again. */
    Reservoir join() {
        return Reservoir.around(getLevel(), worldPosition, ReservoirBlock.place(getBlockState()));
    }

    void belongTo(Reservoir next) {
        leave();
        whole = next;
    }

    private void leave() {
        if (whole != null) {
            whole.end();
        }
    }

    void setWater(int next) {
        if (next == water) {
            return;
        }
        water = next;
        getLevel().blockEntityChanged(worldPosition);
        show(getBlockState().setValue(ReservoirBlock.WATER, ReservoirBlock.step(next)));
    }

    void setFrozen(boolean frozen) {
        show(getBlockState().setValue(ReservoirBlock.FROZEN, frozen));
    }

    boolean isFrozen() {
        return getBlockState().getValue(ReservoirBlock.FROZEN);
    }

    void setStraw(boolean straw) {
        show(getBlockState().setValue(ReservoirBlock.STRAW, straw));
    }

    private void show(BlockState state) {
        if (state != getBlockState()) {
            getLevel().setBlock(worldPosition, state, Block.UPDATE_CLIENTS);
        }
    }

    // The weather

    void look(ServerLevel level, long now) {
        ClimateApi climate = ClimateApi.get();
        int ticks = Math.clamp(now - collected, 0, ReservoirBlock.PAUSE);
        collected = now;
        if (!climate.isActive()) {
            return;
        }
        Precipitation falling = Outdoors.falling(level, worldPosition);
        if (falling != Precipitation.NONE) {
            whole().add(Water.collected(ticks, falling == Precipitation.SNOW));
        }
        Place place = ReservoirBlock.place(getBlockState());
        if (place.layer() > 0) {
            return;
        }
        if (place.x() == 0 && place.z() == 0) {
            whole().setStraw(getBlockState().getValue(ReservoirBlock.STRAW)); // new layers get some too
            whole().updateFrost(climate, level);
        }
        for (Direction side : Direction.values()) {
            if (side != Direction.UP) {
                Networks.of(level).ask(worldPosition.relative(side));
            }
        }
    }

    // Coming and going

    @Override
    public void onLoad() {
        super.onLoad();
        if (getLevel() instanceof ServerLevel level) {
            level.scheduleTick(worldPosition, getBlockState().getBlock(), ReservoirBlock.PAUSE); // if it has lost its own one
            join();
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    public void setBlockState(BlockState state) {
        boolean isMoved = !ReservoirBlock.place(state).equals(ReservoirBlock.place(getBlockState()));
        super.setBlockState(state);
        if (isMoved) {
            leave();
        }
    }

    /** Also when its chunk is unloaded. */
    @Override
    public void setRemoved() {
        super.setRemoved();
        leave();
    }

    /** For commands that move blocks, so that the water is not there twice. */
    @Override
    public void clearContent() {
        water = 0;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("water", water);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        water = Math.clamp(tag.getInt("water"), 0, Water.MOST);
    }

    /** For buckets, pipes and pumps. It always stands for the whole reservoir. */
    private final class Tank implements IFluidHandler {
        @Override
        public int getTanks() {
            return 1;
        }

        @Override
        public FluidStack getFluidInTank(int tank) {
            return new FluidStack(Fluids.WATER, whole().water());
        }

        @Override
        public int getTankCapacity(int tank) {
            return whole().capacity();
        }

        @Override
        public boolean isFluidValid(int tank, FluidStack stack) {
            return stack.is(Fluids.WATER);
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            Reservoir reservoir = whole();
            if (!isFluidValid(0, resource)) {
                return 0;
            }
            int amount = Math.min(resource.getAmount(), reservoir.room());
            if (action.execute()) {
                reservoir.add(amount);
            }
            return amount;
        }

        @Override
        public FluidStack drain(FluidStack resource, FluidAction action) {
            return isFluidValid(0, resource) ? drain(resource.getAmount(), action) : FluidStack.EMPTY;
        }

        @Override
        public FluidStack drain(int most, FluidAction action) {
            Reservoir reservoir = whole();
            int amount = Math.min(most, reservoir.liquid());
            if (action.execute()) {
                reservoir.add(-amount);
            }
            return new FluidStack(Fluids.WATER, amount);
        }
    }
}
