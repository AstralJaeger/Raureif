package io.github.astraljaeger.raureif.hitze.platform;

import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterials;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.energy.EnergyStorage;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Armour as other mods could add it, and the usual armour with linings. The items only exist in development. */
@Mod(HitzeMod.ID)
public final class TestGear {
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(HitzeMod.ID);

    /** Up to 16 in one slot. The datapack of the tests allows linings in it. */
    static final Supplier<ArmorItem> STACKABLE = ITEMS.register(
            "gametest_stackable_helmet",
            () -> new ArmorItem(
                    ArmorMaterials.IRON, ArmorItem.Type.HELMET, new Item.Properties().stacksTo(16)));

    /** Has energy, except if it has a name of its own. */
    static final Supplier<Item> SUIT = ITEMS.registerSimpleItem("gametest_suit");

    /** Protects by the datapack of the tests, but only with energy. It has some, except if it has a name of its own. */
    static final Supplier<ArmorItem> POWERED = ITEMS.register(
            "gametest_powered_helmet",
            () -> new ArmorItem(ArmorMaterials.IRON, ArmorItem.Type.HELMET, new Item.Properties()));

    /** The same, but it fails when somebody asks for its energy. */
    static final Supplier<ArmorItem> BROKEN = ITEMS.register(
            "gametest_broken_boots", () -> new ArmorItem(ArmorMaterials.IRON, ArmorItem.Type.BOOTS, new Item.Properties()));

    /** How often the broken one was asked. */
    static int timesAsked;

    static final List<Item> IRON =
            List.of(Items.IRON_HELMET, Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS, Items.IRON_BOOTS);
    static final List<Item> LEATHER =
            List.of(Items.LEATHER_HELMET, Items.LEATHER_CHESTPLATE, Items.LEATHER_LEGGINGS, Items.LEATHER_BOOTS);

    public TestGear(IEventBus modBus) {
        ITEMS.register(modBus);
        modBus.addListener((RegisterCapabilitiesEvent event) -> event.registerItem(
                Capabilities.EnergyStorage.ITEM,
                (stack, context) ->
                        new EnergyStorage(100, 100, 100, stack.has(DataComponents.CUSTOM_NAME) ? 0 : 50),
                SUIT.get(),
                POWERED.get()));
        modBus.addListener((RegisterCapabilitiesEvent event) -> event.registerItem(
                Capabilities.EnergyStorage.ITEM,
                (stack, context) -> {
                    timesAsked++;
                    throw new IllegalStateException("on purpose, for a test");
                },
                BROKEN.get()));
    }

    /** From head to feet, with "w" for a warm lining, "c" for a cool one, and anything else for none. */
    static ItemStack[] set(List<Item> armour, String linings) {
        ItemStack[] set = armour.stream().map(ItemStack::new).toArray(ItemStack[]::new);
        for (int i = 0; i < linings.length(); i++) {
            char lining = linings.charAt(i);
            if (lining == 'w' || lining == 'c') {
                set[i] = lined(set[i], lining == 'w' ? Linings.WARM.get() : Linings.COOL.get());
            }
        }
        return set;
    }

    static ItemStack lined(ItemStack armour, Item lining) {
        ItemStack lined = armour.copy();
        lined.set(Linings.COMPONENT, BuiltInRegistries.ITEM.getKey(lining));
        return lined;
    }
}
