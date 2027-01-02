package io.github.astraljaeger.raureif.strom.platform;

import org.jetbrains.annotations.Nullable;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;

/** Connects the screen with the device. It has no slots. */
final class DeviceMenu extends AbstractContainerMenu {
    /** The buttons of the screen. */
    static final int LOWER = 0;

    static final int HIGHER = 1;
    static final int SHOW_ROOM = 2;

    /** Null on the client. */
    @Nullable
    private final ElectricBlockEntity device;

    private final ContainerLevelAccess access;

    /** Once is enough, because the screen closes then. And nobody can flood the server with particles. */
    private boolean hasShown;

    final Reading reading;

    DeviceMenu(int id, Inventory inventory) {
        this(id, new SimpleContainerData(Reading.VALUES.length), ContainerLevelAccess.NULL, null);
    }

    DeviceMenu(int id, ContainerData data, ContainerLevelAccess access, @Nullable ElectricBlockEntity device) {
        super(StromMod.MENU.get(), id);
        this.device = device;
        this.access = access;
        reading = new Reading(data);
        addDataSlots(data);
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
        return access.evaluate((level, pos) -> level.getBlockEntity(pos) == device && player.canInteractWithBlock(pos, 4), true);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int slot) {
        return ItemStack.EMPTY;
    }
}
