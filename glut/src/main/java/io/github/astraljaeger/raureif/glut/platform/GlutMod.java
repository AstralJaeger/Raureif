package io.github.astraljaeger.raureif.glut.platform;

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
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.TransparentBlock;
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

/** Entry point of Raureif: Glut, heaters and coolers that burn something, close to the ordinary game. */
@Mod(GlutMod.ID)
public final class GlutMod {
    public static final String ID = "raureif_glut";

    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(ID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, ID);
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, ID);

    static final DeferredBlock<HeaterBlock> HEATER =
            BLOCKS.registerBlock("heater", HeaterBlock::new, device(MapColor.TERRACOTTA_ORANGE, 13));
    static final DeferredBlock<CoolerBlock> COOLER =
            BLOCKS.registerBlock("cooler", CoolerBlock::new, device(MapColor.METAL, 9));
    static final DeferredBlock<TransparentBlock> GREENHOUSE_GLASS = BLOCKS.registerBlock(
            "greenhouse_glass", TransparentBlock::new, BlockBehaviour.Properties.ofFullCopy(Blocks.GLASS));

    static final DeferredItem<Item> FAN = ITEMS.registerSimpleItem("fan");
    static final DeferredItem<BlockItem> HEATER_ITEM =
            ITEMS.registerItem("heater", properties -> new DeviceItem(HEATER.get(), properties));
    static final DeferredItem<BlockItem> COOLER_ITEM =
            ITEMS.registerItem("cooler", properties -> new DeviceItem(COOLER.get(), properties));
    static final DeferredItem<BlockItem> GREENHOUSE_GLASS_ITEM = ITEMS.registerSimpleBlockItem(GREENHOUSE_GLASS);

    static final Supplier<BlockEntityType<DeviceBlockEntity>> HEATER_ENTITY = ENTITIES.register(
            "heater",
            () -> BlockEntityType.Builder.of(DeviceBlockEntity::heater, HEATER.get()).build(null));
    static final Supplier<BlockEntityType<DeviceBlockEntity>> COOLER_ENTITY = ENTITIES.register(
            "cooler",
            () -> BlockEntityType.Builder.of(DeviceBlockEntity::cooler, COOLER.get()).build(null));

    static final Supplier<MenuType<FuelMenu>> MENU =
            MENUS.register("device", () -> new MenuType<>(FuelMenu::new, FeatureFlags.DEFAULT_FLAGS));

    public GlutMod(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        ENTITIES.register(modBus);
        MENUS.register(modBus);
        modBus.addListener(GlutMod::onRegisterCapabilities);
        modBus.addListener(GlutMod::onFillTab);
    }

    /** As hard as a furnace. Pistons cannot move a furnace either. */
    private static BlockBehaviour.Properties device(MapColor color, int light) {
        return BlockBehaviour.Properties.of()
                .mapColor(color)
                .requiresCorrectToolForDrops()
                .strength(3.5f)
                .sound(SoundType.STONE)
                .pushReaction(PushReaction.BLOCK)
                .lightLevel(state -> state.getValue(DeviceBlock.LIT)
                                && state.getValue(DeviceBlock.PART) == DeviceBlock.Part.MAIN
                        ? light
                        : 0);
    }

    /** From both blocks, so that a hopper above the chimney works too. */
    private static void onRegisterCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlock(
                Capabilities.ItemHandler.BLOCK,
                (level, pos, state, entity, side) ->
                        ((DeviceBlock) state.getBlock()).device(level, pos, state) instanceof DeviceBlockEntity device
                                ? device.fuel
                                : null,
                HEATER.get(),
                COOLER.get());
    }

    private static void onFillTab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.FUNCTIONAL_BLOCKS) {
            event.insertAfter(
                    new ItemStack(Items.BLAST_FURNACE),
                    new ItemStack(HEATER_ITEM.get()),
                    CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS);
            event.insertAfter(
                    new ItemStack(HEATER_ITEM.get()),
                    new ItemStack(COOLER_ITEM.get()),
                    CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS);
        } else if (event.getTabKey() == CreativeModeTabs.COLORED_BLOCKS) {
            event.accept(GREENHOUSE_GLASS_ITEM.get());
        } else if (event.getTabKey() == CreativeModeTabs.INGREDIENTS) {
            event.accept(FAN.get());
        }
    }

    /** Says what it needs. */
    private static final class DeviceItem extends BlockItem {
        DeviceItem(Block block, Properties properties) {
            super(block, properties);
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
            super.appendHoverText(stack, context, lines, flag);
            lines.add(Component.translatable(getDescriptionId() + ".hint").withStyle(ChatFormatting.GRAY));
        }
    }
}
