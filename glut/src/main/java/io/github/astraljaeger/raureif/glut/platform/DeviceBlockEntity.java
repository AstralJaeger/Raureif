package io.github.astraljaeger.raureif.glut.platform;

import io.github.astraljaeger.raureif.glut.domain.Fuel;
import io.github.astraljaeger.raureif.kern.api.ClimateDevice;
import io.github.astraljaeger.raureif.kern.api.DeviceState;
import io.github.astraljaeger.raureif.kern.api.LocalNumbers;
import io.github.astraljaeger.raureif.kern.api.Thermostat;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Clearable;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.items.ItemStackHandler;

/** Fuel and thermostat of a heater or a cooler. Everything that both can do is in Kern. */
final class DeviceBlockEntity extends BlockEntity implements ClimateDevice.Supply, Clearable {
    private final ClimateDevice device;

    /** Whether it has a cold and a hot side. */
    private final boolean hasSides;

    /** Ticks that are left of the item that burns now. */
    private int left;

    /** One kind of fuel. Hoppers and pipes may fill it, and take out empty buckets. */
    final ItemStackHandler fuel = new ItemStackHandler(1) {
        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return isFuel(stack);
        }

        /** Something that leaves an empty bucket needs the place for it. */
        @Override
        protected int getStackLimit(int slot, ItemStack stack) {
            return stack.hasCraftingRemainingItem() ? 1 : super.getStackLimit(slot, stack);
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return isFuel(getStackInSlot(slot)) ? ItemStack.EMPTY : super.extractItem(slot, amount, simulate);
        }

        @Override
        protected void onContentsChanged(int slot) {
            device.look();
            setChanged();
        }
    };

    private DeviceBlockEntity(
            BlockEntityType<DeviceBlockEntity> type, BlockPos pos, BlockState state, ClimateDevice device, boolean hasSides) {
        super(type, pos, state);
        this.device = device;
        this.hasSides = hasSides;
    }

    static DeviceBlockEntity heater(BlockPos pos, BlockState state) {
        return new DeviceBlockEntity(
                GlutMod.HEATER_ENTITY.get(), pos, state, new ClimateDevice(Thermostat.Job.HEAT, 10, 10, 2), false);
    }

    /** It counts from the hot block. So it reaches 8 and 10 blocks from its cold side. */
    static DeviceBlockEntity cooler(BlockPos pos, BlockState state) {
        return new DeviceBlockEntity(
                GlutMod.COOLER_ENTITY.get(), pos, state, new ClimateDevice(Thermostat.Job.COOL, 9, 11, 2), true);
    }

    // Running

    /** On both blocks, if they do not look like that already. */
    private void showState() {
        BlockState state = getBlockState();
        boolean lit = device.state() == DeviceState.RUNNING;
        int step = device.thermostat().step();
        if (state.getValue(DeviceBlock.LIT) != lit || state.getValue(DeviceBlock.THERMOSTAT) != step) {
            ((DeviceBlock) state.getBlock()).update((ServerLevel) getLevel(), worldPosition, state, lit, step);
        }
    }

    static boolean isFuel(ItemStack stack) {
        return stack.getBurnTime(RecipeType.SMELTING) > 0;
    }

    private static int ticks(ItemStack stack) {
        return Fuel.ticks(stack.getBurnTime(RecipeType.SMELTING));
    }

    /** Redstone at one of both blocks switches it off. */
    @Override
    public boolean isOn() {
        BlockState state = getBlockState();
        BlockPos second = worldPosition.relative(((DeviceBlock) state.getBlock()).toSecond(state));
        return !getLevel().hasNeighborSignal(worldPosition) && !getLevel().hasNeighborSignal(second);
    }

    @Override
    public boolean has(int ticks) {
        ItemStack stack = fuel.getStackInSlot(0);
        return left >= ticks || left + (long) ticks(stack) * stack.getCount() >= ticks;
    }

    @Override
    public void use(int ticks) {
        ItemStack stack;
        while (left < ticks && isFuel(stack = fuel.getStackInSlot(0))) {
            left += ticks(stack);
            ItemStack remains = stack.getCraftingRemainingItem();
            stack.shrink(1);
            fuel.setStackInSlot(0, stack.isEmpty() ? remains : stack);
        }
        left = Math.max(0, left - ticks);
        setChanged();
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (getLevel() instanceof ServerLevel level) {
            Direction front = hasSides ? getBlockState().getValue(DeviceBlock.FACING) : null;
            device.start(level, worldPosition, front, this, this::showState);
        }
    }

    /** For commands that move or replace blocks, so that the fuel is not there twice. */
    @Override
    public void clearContent() {
        fuel.setStackInSlot(0, ItemStack.EMPTY);
    }

    /** Also when its chunk is unloaded. It says everything again when it is loaded. */
    @Override
    public void setRemoved() {
        super.setRemoved();
        device.stop();
    }

    // Players

    void nextStep(ServerPlayer player) {
        device.setThermostat(device.thermostat().next());
        setChanged();
        device.lookNow();
        showState(); // also if it was placed in this tick, and does not look around yet
        getLevel()
                .playSound(
                        null,
                        worldPosition,
                        SoundEvents.COMPARATOR_CLICK,
                        SoundSource.BLOCKS,
                        0.3f,
                        0.5f + device.thermostat().step() * 0.05f);
        player.displayClientMessage(device.describe(), true);
    }

    void addFuel(ServerPlayer player, InteractionHand hand) {
        ItemStack inside = fuel.getStackInSlot(0);
        if (!inside.isEmpty() && !isFuel(inside)) {
            fuel.setStackInSlot(0, ItemStack.EMPTY);
            ItemHandlerHelper.giveItemToPlayer(player, inside);
        }
        ItemStack held = player.getItemInHand(hand);
        ItemStack rest = fuel.insertItem(0, held.copy(), false);
        if (rest.getCount() < held.getCount()) {
            player.setItemInHand(hand, player.hasInfiniteMaterials() ? held : rest);
            getLevel().playSound(null, worldPosition, SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 1, 0.8f);
        }
        player.displayClientMessage(describeFuel(), true);
    }

    /** All that there is to know, and the room with particles. */
    void show(ServerPlayer player) {
        player.sendSystemMessage(device.describe());
        player.sendSystemMessage(describeFuel());
        player.sendSystemMessage(ClimateDevice.describeRoom((ServerLevel) getLevel(), worldPosition));
        ClimateDevice.showRoom(player, worldPosition);
    }

    private Component describeFuel() {
        ItemStack stack = fuel.getStackInSlot(0);
        double days = Fuel.days(left, stack.getBurnTime(RecipeType.SMELTING), stack.getCount());
        return days == 0
                ? Component.translatable("message.raureif_glut.no_fuel")
                : Component.translatable("message.raureif_glut.fuel", LocalNumbers.exactly(days, 1));
    }

    int signal() {
        return ItemHandlerHelper.calcRedstoneFromInventory(fuel);
    }

    void dropFuel() {
        Containers.dropItemStack(
                getLevel(), worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), fuel.getStackInSlot(0));
    }

    ClimateDevice device() {
        return device;
    }

    // Saved data

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("fuel", fuel.serializeNBT(registries));
        tag.putInt("left", left);
        device.save(tag);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("fuel")) {
            fuel.deserializeNBT(registries, tag.getCompound("fuel"));
        }
        left = Math.max(0, tag.getInt("left"));
        device.load(tag);
    }
}
