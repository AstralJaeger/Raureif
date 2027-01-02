package io.github.astraljaeger.raureif.strom.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.api.ClimateDevice;
import io.github.astraljaeger.raureif.kern.api.DeviceState;
import io.github.astraljaeger.raureif.kern.api.Thermostat;
import io.github.astraljaeger.raureif.kern.api.menu.DeviceMenu;
import io.github.astraljaeger.raureif.strom.domain.Energy;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.Clearable;
import net.minecraft.world.Container;
import net.minecraft.world.Containers;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.energy.EnergyStorage;

/** Energy and target of a heater or an air conditioner. How much it draws, and what that does to the room, is in Kern. */
final class ElectricBlockEntity extends BlockEntity
        implements ClimateDevice.PowerSupply, Clearable, MenuProvider, DeviceMenu.Device, ContainerData {
    /** About as long as between two looks of a device. */
    private static final int CHARGING_TICKS = 200;

    private final ClimateDevice device;
    private final int lowest;
    private final int highest;

    /** Watts for a tick that it has used, but that are not a whole FE yet. */
    private int rest;

    final Store energy;

    final Battery battery = new Battery(this::onBattery);

    /** Takes energy from everybody and gives nothing back, or cables would use it as a battery. */
    final class Store extends EnergyStorage {
        private Store(int capacity, int perTick) {
            super(capacity, perTick, 0);
        }

        @Override
        public int receiveEnergy(int most, boolean simulate) {
            int received = super.receiveEnergy(most, simulate);
            if (received > 0 && !simulate) {
                setChanged();
                device.onEnergy();
            }
            return received;
        }

        void set(int amount) {
            energy = Math.clamp(amount, 0, capacity);
        }
    }

    private ElectricBlockEntity(
            BlockEntityType<ElectricBlockEntity> type,
            BlockPos pos,
            BlockState state,
            ClimateDevice device,
            int capacity,
            int lowest,
            int highest) {
        super(type, pos, state);
        this.device = device;
        this.lowest = lowest;
        this.highest = highest;
        energy = new Store(capacity, 10 * Energy.perTick(device.rated()));
    }

    /** 100 FE per tick: a small house in every winter, and a hall with several of them. */
    static ElectricBlockEntity heater(BlockPos pos, BlockState state) {
        return new ElectricBlockEntity(
                StromMod.HEATER_ENTITY.get(),
                pos,
                state,
                ClimateDevice.powered(Thermostat.Job.HEAT, 12, 8, 1, 100 * Energy.WATTS, 1),
                40_000,
                0,
                30);
    }

    /** 20 FE per tick, because it only moves the heat. */
    static ElectricBlockEntity airConditioner(BlockPos pos, BlockState state) {
        ClimateDevice device = ClimateDevice.powered(Thermostat.Job.COOL, 12, 8, 1, 20 * Energy.WATTS, 3);
        device.setThermostat(device.thermostat().withTarget(25)); // animals like it up to here
        return new ElectricBlockEntity(
                StromMod.AIR_CONDITIONER_ENTITY.get(), pos, state, device, 10_000, 15, 40);
    }

    ClimateDevice device() {
        return device;
    }

    // Running

    private void onBattery() {
        device.look();
        setChanged();
    }

    private void showState() {
        BlockState state = getBlockState();
        boolean lit = device.state() == DeviceState.RUNNING;
        if (state.getValue(ElectricBlock.LIT) != lit) {
            getLevel().setBlockAndUpdate(worldPosition, state.setValue(ElectricBlock.LIT, lit));
        }
        setChanged(); // also for comparators
    }

    @Override
    public boolean isOn() {
        return !getLevel().hasNeighborSignal(worldPosition);
    }

    @Override
    public long left() {
        return (long) energy.getEnergyStored() * Energy.WATTS - rest;
    }

    @Override
    public void use(long amount) {
        long used = amount + rest;
        rest = (int) (used % Energy.WATTS);
        int stored = (int) Math.max(0, energy.getEnergyStored() - used / Energy.WATTS);
        // Only as much as it can need until its next look. What a cable has filled is still more than that, so then the battery rests.
        int missing = energy.getMaxEnergyStored() / 2 - stored;
        energy.set(stored + battery.give(missing, CHARGING_TICKS));
    }

    @Override
    public void onLoad() {
        super.onLoad();
        start();
    }

    /** For a wrench that turns it in its place. */
    @Override
    @SuppressWarnings("deprecation")
    public void setBlockState(BlockState state) {
        boolean isTurned = state.getValue(ElectricBlock.FACING) != getBlockState().getValue(ElectricBlock.FACING);
        super.setBlockState(state);
        if (isTurned) {
            device.stop();
            start();
        }
    }

    private void start() {
        if (getLevel() instanceof ServerLevel level) {
            Direction front = device.thermostat().job() == Thermostat.Job.COOL
                    ? getBlockState().getValue(ElectricBlock.FACING)
                    : null;
            device.start(level, worldPosition, front, this, this::showState);
        }
    }

    /** Also when its chunk is unloaded. It says everything again when it is loaded. */
    @Override
    public void setRemoved() {
        super.setRemoved();
        device.stop();
    }

    /** For commands that move or replace blocks, so that the battery is not there twice. */
    @Override
    public void clearContent() {
        battery.setStackInSlot(0, ItemStack.EMPTY);
    }

    void dropBattery() {
        Containers.dropItemStack(
                getLevel(), worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), battery.getStackInSlot(0));
    }

    int signal() {
        return Mth.lerpDiscrete(energy.getEnergyStored() / (float) energy.getMaxEnergyStored(), 0, 15);
    }

    // The screen

    @Override
    public Component getDisplayName() {
        return getBlockState().getBlock().getName();
    }

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new ElectricMenu(id, inventory, battery, this, this);
    }

    @Override
    public boolean isInReach(Player player) {
        return Container.stillValidBlockEntity(this, player);
    }

    /** One degree up or down. */
    @Override
    public void step(int degrees) {
        float target = Math.clamp(device.thermostat().target() + degrees, lowest, highest);
        if (target == device.thermostat().target()) {
            return;
        }
        device.setThermostat(device.thermostat().withTarget(target));
        device.lookNow(); // so that the screen shows at once what it costs
        setChanged();
    }

    @Override
    public void showRoom(ServerPlayer player) {
        player.sendSystemMessage(ClimateDevice.describeRoom(player.serverLevel(), worldPosition));
        ClimateDevice.showRoom(player, worldPosition);
    }

    @Override
    public int get(int index) {
        return switch (Reading.VALUES[index]) {
            case VERDICT -> device.verdict().ordinal();
            case TARGET -> Math.round(device.thermostat().target());
            case DRAWN -> Energy.perTick(device.drawn());
            case RATED -> Energy.perTick(device.rated());
            case NEEDED -> Math.min(Short.MAX_VALUE, Energy.perTick(device.needed()));
            case REACHED -> tenths(device.reached());
            case OUTDOORS -> tenths(ClimateApi.get().dayTemperature((ServerLevel) getLevel(), worldPosition));
            case ROOM -> device.room().ordinal();
            case STORED -> (int) ((long) Reading.FULL * energy.getEnergyStored() / energy.getMaxEnergyStored());
            case CAPACITY -> energy.getMaxEnergyStored() / 1_000;
        };
    }

    private static int tenths(float celsius) {
        return Math.round(Math.clamp(celsius, -1_000, 1_000) * 10);
    }

    /** Only the client sets values, and it has no block entity in its menu. */
    @Override
    public void set(int index, int value) {
        throw new UnsupportedOperationException();
    }

    @Override
    public int getCount() {
        return Reading.VALUES.length;
    }

    // Saved data

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        device.save(tag);
        tag.putInt("energy", energy.getEnergyStored());
        tag.put("battery", battery.serializeNBT(registries));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        energy.set(tag.getInt("energy"));
        if (tag.contains("battery")) {
            battery.deserializeNBT(registries, tag.getCompound("battery"));
        }
        device.load(tag);
    }
}
