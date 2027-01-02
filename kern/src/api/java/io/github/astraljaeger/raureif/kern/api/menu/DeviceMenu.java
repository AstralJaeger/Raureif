package io.github.astraljaeger.raureif.kern.api.menu;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandlerModifiable;
import net.neoforged.neoforge.items.SlotItemHandler;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

/**
 * The menu of a {@link io.github.astraljaeger.raureif.kern.api.ClimateDevice} with one slot for what it runs on. It only shows the
 * device and passes clicks on, so a computer can do the same without it.
 */
@ApiStatus.Experimental
public abstract class DeviceMenu extends AbstractContainerMenu {
    /** The block entity. */
    public interface Device {
        /** One step to a higher target if positive, or to a lower one. */
        void step(int direction);

        void showRoom(ServerPlayer player);

        /** False once it is gone, or too far away from the player. */
        boolean isInReach(Player player);
    }

    /** The buttons of the screen. */
    public static final int LOWER = 0;

    public static final int HIGHER = 1;
    public static final int SHOW_ROOM = 2;

    /** Below the menu of the game, where the items of the player are. */
    private static final int INVENTORY_Y = 84;

    private static final int FIRST_OF_PLAYER = 1;
    private static final int FIRST_OF_HOTBAR = FIRST_OF_PLAYER + 27;
    private static final int END = FIRST_OF_HOTBAR + 9;

    /** Null on the client. */
    @Nullable
    private final Device device;

    /** Once is enough, because the screen closes then. And nobody can flood the server with particles. */
    private boolean hasShown;

    /**
     * @param supply of the device, with one slot. Its rules for taking something out are for hoppers and pipes. Players may take
     *     everything
     * @param data what the screen shows. Each value must fit into 16 bits
     * @param device null on the client
     */
    protected DeviceMenu(
            MenuType<?> type,
            int id,
            Inventory inventory,
            IItemHandlerModifiable supply,
            int x,
            int y,
            ContainerData data,
            @Nullable Device device) {
        super(type, id);
        this.device = device;
        addSlot(new SupplySlot(supply, x, y));
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                addSlot(new Slot(inventory, 9 + 9 * row + column, 8 + 18 * column, INVENTORY_Y + 18 * row));
            }
        }
        for (int column = 0; column < 9; column++) {
            addSlot(new Slot(inventory, column, 8 + 18 * column, INVENTORY_Y + 58));
        }
        addDataSlots(data);
    }

    /** How many of an item have room in the slot of the device. */
    protected abstract int most(ItemStack stack);

    private final class SupplySlot extends SlotItemHandler {
        private final IItemHandlerModifiable supply;

        private SupplySlot(IItemHandlerModifiable supply, int x, int y) {
            super(supply, 0, x, y);
            this.supply = supply;
        }

        @Override
        public int getMaxStackSize(ItemStack stack) {
            return most(stack);
        }

        @Override
        public boolean mayPickup(Player player) {
            return true;
        }

        @Override
        public ItemStack remove(int amount) {
            ItemStack taken = getItem().split(amount);
            setChanged();
            return taken;
        }

        /** The game changes the stack itself, and the device has to hear of it. */
        @Override
        public void setChanged() {
            supply.setStackInSlot(0, getItem());
        }
    }

    @Override
    public boolean clickMenuButton(Player player, int button) {
        if (device == null) {
            return true;
        }
        if (button == SHOW_ROOM) {
            if (!hasShown) {
                hasShown = true;
                device.showRoom((ServerPlayer) player);
            }
            return true;
        }
        // As for everything that others have built, nobody changes it in Adventure mode.
        if (!player.mayBuild() || button != LOWER && button != HIGHER) {
            return false;
        }
        device.step(button == HIGHER ? 1 : -1);
        return true;
    }

    @Override
    public boolean stillValid(Player player) {
        return device == null || device.isInReach(player);
    }

    /** As in a furnace: to the device if it is something for it, and otherwise between the two parts of the inventory. */
    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack before = stack.copy();
        boolean hasMoved;
        if (index < FIRST_OF_PLAYER) {
            hasMoved = moveItemStackTo(stack, FIRST_OF_PLAYER, END, true);
        } else if (slots.getFirst().mayPlace(stack)) {
            hasMoved = moveItemStackTo(stack, 0, FIRST_OF_PLAYER, false);
        } else if (index < FIRST_OF_HOTBAR) {
            hasMoved = moveItemStackTo(stack, FIRST_OF_HOTBAR, END, false);
        } else {
            hasMoved = moveItemStackTo(stack, FIRST_OF_PLAYER, FIRST_OF_HOTBAR, false);
        }
        if (!hasMoved) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        slot.onTake(player, stack);
        return before;
    }
}
