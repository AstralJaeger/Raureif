package io.github.astraljaeger.raureif.bruecke.create.platform;

import com.simibubi.create.content.kinetics.base.ShaftRenderer;
import com.simibubi.create.content.kinetics.base.ShaftVisual;
import com.simibubi.create.foundation.item.ItemDescription;
import com.simibubi.create.foundation.item.KineticStats;
import com.simibubi.create.foundation.item.TooltipModifier;
import dev.engine_room.flywheel.lib.visualization.SimpleBlockEntityVisualizer;
import net.createmod.catnip.lang.FontHelper.Palette;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** The shaft that turns in them, and tooltips as for all machines of Create. Only on the client. */
final class MachinesClient {
    private MachinesClient() {}

    @SuppressWarnings("unchecked")
    private static BlockEntityType<MechanicalBlockEntity> type() {
        return (BlockEntityType<MechanicalBlockEntity>) Machines.ENTITY.get();
    }

    /** For when Flywheel is switched off. */
    static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(type(), ShaftRenderer::new);
    }

    static void setUp() {
        SimpleBlockEntityVisualizer.builder(type()).factory(ShaftVisual::new).apply();
        addTooltip(Machines.HEATER_ITEM.get());
        addTooltip(Machines.COOLER_ITEM.get());
    }

    private static void addTooltip(Item item) {
        TooltipModifier description = new ItemDescription.Modifier(item, Palette.STANDARD_CREATE);
        TooltipModifier.REGISTRY.register(item, description.andThen(TooltipModifier.mapNull(KineticStats.create(item))));
    }
}
