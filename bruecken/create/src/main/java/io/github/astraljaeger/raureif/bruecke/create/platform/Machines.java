package io.github.astraljaeger.raureif.bruecke.create.platform;

import io.github.astraljaeger.raureif.kern.api.Guard;
import java.util.Locale;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** The heater and the cooler. Never names a class of Create itself, because a later one could lack what they are made from. */
final class Machines {
    static final Guard GUARD = new Guard(BrueckeCreateMod.NAME, "mechanical heaters and coolers", () -> true);

    private static final ResourceLocation TAB_OF_CREATE = ResourceLocation.fromNamespaceAndPath("create", "base");

    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(BrueckeCreateMod.ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(BrueckeCreateMod.ID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, BrueckeCreateMod.ID);

    static final DeferredBlock<Block> HEATER = block(Machine.FRICTION_HEATER, 7);
    static final DeferredBlock<Block> COOLER = block(Machine.MECHANICAL_COOLER, 0);
    static final DeferredItem<BlockItem> HEATER_ITEM = ITEMS.registerSimpleBlockItem(HEATER);
    static final DeferredItem<BlockItem> COOLER_ITEM = ITEMS.registerSimpleBlockItem(COOLER);

    /** Of both. Missing if Create does not fit. */
    static Supplier<BlockEntityType<?>> ENTITY;

    private Machines() {}

    static void register(IEventBus modBus) {
        // Java looks for what they are made from here, and not when the game asks for the blocks. Nobody could catch it there.
        GUARD.keepUp(() -> {
            load("MechanicalBlock");
            load("MechanicalBlockEntity");
            load("TargetBehaviour");
        });
        if (GUARD.isOn()) {
            ENTITY = ENTITIES.register("machine", () -> MechanicalBlockEntity.type(HEATER.get(), COOLER.get()));
            modBus.addListener((FMLCommonSetupEvent event) -> event.enqueueWork(() -> GUARD.keepUp(Stress::register)));
        }
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        ENTITIES.register(modBus);
        modBus.addListener(Machines::onFillTab);
    }

    private static void load(String name) {
        try {
            Class.forName(Machines.class.getPackageName() + "." + name);
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException(e);
        }
    }

    private static DeferredBlock<Block> block(Machine machine, int light) {
        return BLOCKS.registerBlock(
                machine.name().toLowerCase(Locale.ROOT),
                properties -> GUARD.isOn() ? MechanicalBlock.create(properties, machine) : new StandIn(properties),
                BlockBehaviour.Properties.of()
                        .mapColor(MapColor.PODZOL)
                        .requiresCorrectToolForDrops()
                        .strength(3.5f)
                        .sound(SoundType.METAL)
                        .noOcclusion() // or the shaft inside would be black
                        .pushReaction(PushReaction.BLOCK)
                        .lightLevel(state -> state.getValue(BlockStateProperties.LIT) ? light : 0));
    }

    private static void onFillTab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey().location().equals(TAB_OF_CREATE)) {
            event.accept(HEATER_ITEM);
            event.accept(COOLER_ITEM);
        } else if (event.getTabKey() == CreativeModeTabs.FUNCTIONAL_BLOCKS) {
            addAfter(event, Items.BLAST_FURNACE, HEATER_ITEM.get());
            addAfter(event, HEATER_ITEM.get(), COOLER_ITEM.get());
        }
    }

    private static void addAfter(BuildCreativeModeTabContentsEvent event, Item before, Item added) {
        event.insertAfter(
                new ItemStack(before), new ItemStack(added), CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS);
    }
}
