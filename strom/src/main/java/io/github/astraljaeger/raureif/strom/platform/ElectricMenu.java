package io.github.astraljaeger.raureif.strom.platform;

import io.github.astraljaeger.raureif.kern.api.menu.DeviceMenu;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandlerModifiable;
import org.jetbrains.annotations.Nullable;

/** One slot for a battery, or anything else that has energy. */
final class ElectricMenu extends DeviceMenu {
    static final int SLOT_X = 39;
    static final int SLOT_Y = 49;

    final Reading reading;

    ElectricMenu(int id, Inventory inventory) {
        this(id, inventory, new Battery(() -> {}), new SimpleContainerData(Reading.VALUES.length), null);
    }

    ElectricMenu(int id, Inventory inventory, IItemHandlerModifiable battery, ContainerData data, @Nullable Device device) {
        super(StromMod.MENU.get(), id, inventory, battery, SLOT_X, SLOT_Y, data, device);
        reading = new Reading(data);
    }

    @Override
    protected int most(ItemStack stack) {
        return Battery.MOST;
    }
}
