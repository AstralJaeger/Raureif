package io.github.astraljaeger.raureif.bruecke.create.platform;

import com.simibubi.create.content.kinetics.KineticNetwork;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import io.github.astraljaeger.raureif.bruecke.create.domain.Work;
import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.api.ClimateDevice;
import io.github.astraljaeger.raureif.kern.api.DeviceState;
import io.github.astraljaeger.raureif.kern.api.Thermostat;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/** Connects a shaft of Create with a device of Kern. How much the room needs, and what that does to it, is in Kern. */
final class MechanicalBlockEntity extends KineticBlockEntity {
    private static final String DEVICE = "Device";
    private static final String READING = "Reading";

    private final ClimateDevice device = machine().device();

    /** The only place where the target is saved, so a schematic keeps it. Set by {@link #addBehaviours}, before all other fields. */
    private TargetBehaviour target;

    /** On the server what it has sent last, and on the client what the goggles show. Null until somebody knows it. */
    @Nullable
    private Reading reading;

    MechanicalBlockEntity(BlockPos pos, BlockState state) {
        super(Machines.ENTITY.get(), pos, state);
        takeTarget();
    }

    /** Whoever calls this needs no class of Create to be there. */
    static BlockEntityType<?> type(Block... blocks) {
        return BlockEntityType.Builder.of(MechanicalBlockEntity::new, blocks).build(null);
    }

    Machine machine() {
        return ((MechanicalBlock) getBlockState().getBlock()).machine;
    }

    ClimateDevice device() {
        return device;
    }

    TargetBehaviour target() {
        return target;
    }

    @Nullable
    Reading reading() {
        return reading;
    }

    @Override
    public void addBehaviours(List<BlockEntityBehaviour> behaviours) {
        super.addBehaviours(behaviours);
        target = new TargetBehaviour(this, machine(), this::takeTarget);
        behaviours.add(target);
    }

    private void takeTarget() {
        device.setThermostat(Thermostat.usual(machine().job).withTarget(target.getValue()));
    }

    // The shaft

    private boolean isOn() {
        return !getBlockState().getValue(MechanicalBlock.POWERED);
    }

    /** Always the same while it is on, whatever the weather is. So a network that runs today also runs in the next blizzard. */
    @Override
    public float calculateStressApplied() {
        lastStressApplied = isOn() ? super.calculateStressApplied() : 0;
        return lastStressApplied;
    }

    void onRedstone() {
        KineticNetwork network = hasNetwork() ? getOrCreateNetwork() : null;
        if (network != null && network.members.containsKey(this)) {
            network.updateStressFor(this, calculateStressApplied());
        } else {
            networkDirty = true; // it has just been loaded, and only joins in its next tick
        }
        device.look();
    }

    @Override
    public void onSpeedChanged(float previousSpeed) {
        super.onSpeedChanged(previousSpeed);
        device.look();
    }

    private int watts() {
        return Work.watts(machine().impact, getSpeed());
    }

    // The device

    @Override
    public void onLoad() {
        super.onLoad();
        start();
    }

    /** For a wrench that turns it in its place. */
    @Override
    @SuppressWarnings("deprecation")
    public void setBlockState(BlockState state) {
        boolean isTurned = state.getValue(MechanicalBlock.HORIZONTAL_FACING) != getBlockState().getValue(MechanicalBlock.HORIZONTAL_FACING);
        super.setBlockState(state);
        if (isTurned) {
            device.stop();
            start();
        }
    }

    private void start() {
        if (getLevel() instanceof ServerLevel level) {
            Direction front = machine().job == Thermostat.Job.COOL
                    ? getBlockState().getValue(MechanicalBlock.HORIZONTAL_FACING)
                    : null;
            device.start(level, worldPosition, front, ClimateDevice.PowerSupply.steady(this::isOn, this::watts), this::showState);
        }
    }

    /** When it is removed, and also when its chunk is unloaded. It says everything again when it is loaded. */
    @Override
    public void invalidate() {
        super.invalidate();
        device.stop();
    }

    private void showState() {
        BlockState state = getBlockState();
        boolean lit = device.state() == DeviceState.RUNNING;
        if (state.getValue(MechanicalBlock.LIT) != lit) {
            getLevel().setBlockAndUpdate(worldPosition, state.setValue(MechanicalBlock.LIT, lit));
        }
        setChanged();
        float outdoors = ClimateApi.get().dayTemperature((ServerLevel) getLevel(), worldPosition);
        Reading now = Reading.of(machine(), device, watts(), outdoors);
        if (!now.equals(reading)) {
            reading = now;
            sendData();
        }
    }

    // Goggles

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        boolean added = super.addToGoggleTooltip(tooltip, isPlayerSneaking);
        if (reading == null) {
            return added;
        }
        Goggles.show(tooltip, machine(), reading, isOverStressed());
        return true;
    }

    // Saved data

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        if (!clientPacket) {
            CompoundTag saved = new CompoundTag();
            device.save(saved);
            tag.put(DEVICE, saved);
        } else if (reading != null) {
            tag.putIntArray(READING, reading.toNumbers());
        }
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        if (clientPacket) {
            reading = Reading.of(tag.getIntArray(READING));
        } else {
            device.load(tag.getCompound(DEVICE));
            takeTarget();
        }
    }
}
