package io.github.astraljaeger.raureif.strom.platform;

import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.items.ItemStackHandler;

/**
 * The item from which a device charges itself. It only gives, and never gets anything. Hoppers and pipes put in what has energy, and
 * take out what has none left. So a row of them can run a device for ever, and none of them goes in and out again.
 */
final class Battery extends ItemStackHandler {
    /** Some mods let several of them lie in one stack, and then nobody knows whose energy it is. */
    static final int MOST = 1;

    private final Runnable onChange;

    Battery(Runnable onChange) {
        super(1);
        this.onChange = onChange;
    }

    private static boolean hasEnergy(ItemStack stack) {
        IEnergyStorage energy = stack.getCapability(Capabilities.EnergyStorage.ITEM);
        return energy != null && energy.extractEnergy(Integer.MAX_VALUE, true) > 0;
    }

    /**
     * @param most FE that are missing
     * @param ticks for which it gives as much as it can
     * @return what it has given. That can be more than was missing, if the item only gives all or nothing
     */
    int give(int most, int ticks) {
        IEnergyStorage energy = getStackInSlot(0).getCapability(Capabilities.EnergyStorage.ITEM);
        int given = 0;
        for (int i = 0; energy != null && i < ticks && given < most; i++) {
            int now = energy.extractEnergy(most - given, false);
            if (now <= 0) {
                break;
            }
            given += now;
        }
        return given;
    }

    @Override
    public int getSlotLimit(int slot) {
        return MOST;
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        return hasEnergy(stack.copyWithCount(1)); // because some mods do not answer for several at once
    }

    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        return hasEnergy(getStackInSlot(slot)) ? ItemStack.EMPTY : super.extractItem(slot, amount, simulate);
    }

    @Override
    protected void onContentsChanged(int slot) {
        onChange.run();
    }
}
