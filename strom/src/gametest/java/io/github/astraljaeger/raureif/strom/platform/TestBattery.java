package io.github.astraljaeger.raureif.strom.platform;

import com.mojang.serialization.Codec;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.energy.ComponentEnergyStorage;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Items with energy, as other mods have them: one that gives 250 FE at a time, and one that never gives any. Only exist in development. */
@Mod(StromMod.ID)
public final class TestBattery {
    static final int CAPACITY = 100_000;
    static final int PER_TICK = 250;

    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(StromMod.ID);
    private static final DeferredRegister.DataComponents COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, StromMod.ID);

    static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> ENERGY = COMPONENTS.registerComponentType(
            "gametest_energy", builder -> builder.persistent(Codec.INT).networkSynchronized(ByteBufCodecs.VAR_INT));
    static final DeferredItem<Item> BATTERY = ITEMS.registerSimpleItem("gametest_battery");
    static final DeferredItem<Item> DRILL = ITEMS.registerSimpleItem("gametest_drill");

    public TestBattery(IEventBus modBus) {
        ITEMS.register(modBus);
        COMPONENTS.register(modBus);
        modBus.addListener((RegisterCapabilitiesEvent event) -> {
            event.registerItem(
                    Capabilities.EnergyStorage.ITEM,
                    (stack, nothing) -> new ComponentEnergyStorage(stack, ENERGY.get(), CAPACITY, CAPACITY, PER_TICK),
                    BATTERY);
            event.registerItem(
                    Capabilities.EnergyStorage.ITEM,
                    (stack, nothing) -> new ComponentEnergyStorage(stack, ENERGY.get(), CAPACITY, CAPACITY, 0),
                    DRILL);
        });
    }

    static ItemStack of(DeferredItem<Item> item, int energy) {
        ItemStack stack = new ItemStack(item.get());
        stack.set(ENERGY, energy);
        return stack;
    }

    static int energy(ItemStack stack) {
        return stack.getOrDefault(ENERGY, 0);
    }
}
