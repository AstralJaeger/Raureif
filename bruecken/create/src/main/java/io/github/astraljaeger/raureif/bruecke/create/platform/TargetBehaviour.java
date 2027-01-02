package io.github.astraljaeger.raureif.bruecke.create.platform;

import com.simibubi.create.foundation.blockEntity.behaviour.CenteredSideValueBoxTransform;
import com.simibubi.create.foundation.blockEntity.behaviour.ValueSettingsBoard;
import com.simibubi.create.foundation.blockEntity.behaviour.ValueSettingsFormatter;
import com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.ScrollValueBehaviour;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.common.Tags;

/** The value box on top of a machine, for the temperature in the room. */
final class TargetBehaviour extends ScrollValueBehaviour {
    /** Degrees between two marks on the slider. */
    private static final int MARKS = 5;

    private final Machine machine;

    TargetBehaviour(MechanicalBlockEntity entity, Machine machine, Runnable onChange) {
        super(
                Component.translatable("target.raureif_bruecke_create"),
                entity,
                new CenteredSideValueBoxTransform((state, side) -> side == Direction.UP));
        this.machine = machine;
        between(machine.lowest, machine.highest);
        withFormatter(TargetBehaviour::degrees);
        withCallback(degrees -> onChange.run());
        value = machine.usual;
    }

    private static String degrees(int value) {
        return value + " \u00b0C";
    }

    /** The slider of Create always begins at 0, so it shows how far it is from the lowest target. */
    @Override
    public ValueSettingsBoard createBoard(Player player, BlockHitResult hit) {
        return new ValueSettingsBoard(
                label,
                machine.highest - machine.lowest,
                MARKS,
                List.of(Component.literal("\u00b0C")),
                new ValueSettingsFormatter(settings -> Component.literal(degrees(machine.lowest + settings.value()))));
    }

    @Override
    public ValueSettings getValueSettings() {
        return new ValueSettings(0, value - machine.lowest);
    }

    @Override
    public void setValueSettings(Player player, ValueSettings settings, boolean ctrlDown) {
        if (!settings.equals(getValueSettings())) {
            setValue(machine.lowest + settings.value());
            playFeedbackSound(this);
        }
    }

    /** A wrench turns the machine. */
    @Override
    public boolean bypassesInput(ItemStack mainhandItem) {
        return mainhandItem.is(Tags.Items.TOOLS_WRENCH);
    }

    /** Without any data, such as from a command, it keeps what is usual. */
    @Override
    public void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        if (tag.contains("ScrollValue")) {
            super.read(tag, registries, clientPacket);
        }
    }
}
