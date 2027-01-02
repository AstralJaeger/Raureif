package io.github.astraljaeger.raureif.glut.platform;

import io.github.astraljaeger.raureif.kern.api.menu.DeviceMenu;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandlerModifiable;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jetbrains.annotations.Nullable;

/** One slot for the fuel, as in a furnace. */
final class FuelMenu extends DeviceMenu {
    static final int SLOT_X = 26;
    static final int SLOT_Y = 49;

    final Reading reading;

    FuelMenu(int id, Inventory inventory) {
        this(id, inventory, new ItemStackHandler(1) {
            @Override
            public boolean isItemValid(int slot, ItemStack stack) {
                return DeviceBlockEntity.isFuel(stack);
            }
        }, new SimpleContainerData(Reading.VALUES.length), null);
    }

    FuelMenu(int id, Inventory inventory, IItemHandlerModifiable fuel, ContainerData data, @Nullable Device device) {
        super(GlutMod.MENU.get(), id, inventory, fuel, SLOT_X, SLOT_Y, data, device);
        reading = new Reading(data);
    }

    @Override
    protected int most(ItemStack stack) {
        return DeviceBlockEntity.most(stack);
    }
}
