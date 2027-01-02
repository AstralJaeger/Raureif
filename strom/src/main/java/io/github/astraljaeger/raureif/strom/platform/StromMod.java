package io.github.astraljaeger.raureif.strom.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateDevice;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Entry point of Raureif: Strom, a heater and an air conditioner that run on the energy of any tech mod. */
@Mod(StromMod.ID)
public final class StromMod {
    public static final String ID = "raureif_strom";

    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(ID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, ID);
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, ID);

    static final DeferredBlock<ElectricBlock> HEATER =
            BLOCKS.registerBlock("electric_heater", ElectricBlock.Heater::new, device(7));
    static final DeferredBlock<ElectricBlock> AIR_CONDITIONER =
            BLOCKS.registerBlock("air_conditioner", ElectricBlock.AirConditioner::new, device(0));

    static final DeferredItem<BlockItem> HEATER_ITEM =
            ITEMS.registerItem("electric_heater", properties -> new DeviceItem(HEATER.get(), properties));
    static final DeferredItem<BlockItem> AIR_CONDITIONER_ITEM =
            ITEMS.registerItem("air_conditioner", properties -> new DeviceItem(AIR_CONDITIONER.get(), properties));

    static final Supplier<BlockEntityType<ElectricBlockEntity>> HEATER_ENTITY = ENTITIES.register(
            "electric_heater",
            () -> BlockEntityType.Builder.of(ElectricBlockEntity::heater, HEATER.get()).build(null));
    static final Supplier<BlockEntityType<ElectricBlockEntity>> AIR_CONDITIONER_ENTITY = ENTITIES.register(
            "air_conditioner",
            () -> BlockEntityType.Builder.of(ElectricBlockEntity::airConditioner, AIR_CONDITIONER.get())
                    .build(null));

    static final Supplier<MenuType<DeviceMenu>> MENU =
            MENUS.register("device", () -> new MenuType<>(DeviceMenu::new, FeatureFlags.DEFAULT_FLAGS));

    public StromMod(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        ENTITIES.register(modBus);
        MENUS.register(modBus);
        modBus.addListener(StromMod::onRegisterCapabilities);
        modBus.addListener(StromMod::onFillTab);
    }

    /** As hard as a furnace. Pistons cannot move a furnace either. */
    private static BlockBehaviour.Properties device(int light) {
        return BlockBehaviour.Properties.of()
                .mapColor(MapColor.METAL)
                .requiresCorrectToolForDrops()
                .strength(3.5f)
                .sound(SoundType.COPPER)
                .pushReaction(PushReaction.BLOCK)
                .lightLevel(state -> state.getValue(ElectricBlock.LIT) ? light : 0);
    }

    /** On all sides, because every mod has other cables. */
    private static void onRegisterCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, HEATER_ENTITY.get(), (device, side) -> device.energy);
        event.registerBlockEntity(
                Capabilities.EnergyStorage.BLOCK, AIR_CONDITIONER_ENTITY.get(), (device, side) -> device.energy);
    }

    private static void onFillTab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.FUNCTIONAL_BLOCKS) {
            event.insertAfter(
                    new ItemStack(Items.BLAST_FURNACE),
                    new ItemStack(HEATER_ITEM.get()),
                    CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS);
            event.insertAfter(
                    new ItemStack(HEATER_ITEM.get()),
                    new ItemStack(AIR_CONDITIONER_ITEM.get()),
                    CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS);
        }
    }

    /** Says what it needs, and that it is far more expensive outdoors. */
    private static final class DeviceItem extends BlockItem {
        DeviceItem(Block block, Properties properties) {
            super(block, properties);
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
            super.appendHoverText(stack, context, lines, flag);
            lines.add(Component.translatable(getDescriptionId() + ".hint").withStyle(ChatFormatting.GRAY));
            lines.add(Component.translatable("item.raureif_strom.uncovered", ClimateDevice.UNCOVERED)
                    .withStyle(ChatFormatting.GRAY));
        }
    }
}
