package io.github.astraljaeger.raureif.bruecke.create.platform;

import com.simibubi.create.api.stress.BlockStressValues;
import net.minecraft.world.level.block.Block;

/** Tells Create what the machines cost. Its tooltips and its goggles ask for the same number. */
final class Stress {
    private Stress() {}

    static void register() {
        register(Machines.HEATER.get(), Machine.FRICTION_HEATER);
        register(Machines.COOLER.get(), Machine.MECHANICAL_COOLER);
    }

    private static void register(Block block, Machine machine) {
        BlockStressValues.IMPACTS.register(block, () -> machine.impact);
    }
}
