package io.github.astraljaeger.raureif.glut.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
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
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** Entry point of Raureif: Glut, heaters and coolers that burn something, close to the ordinary game. */
@Mod(GlutMod.ID)
public final class GlutMod {
    public static final String ID = "raureif_glut";

    /** Of Kern. Packs can add other glass to it. */
    static final TagKey<Block> GREENHOUSE_ROOF = TagKey.create(
            Registries.BLOCK, ResourceLocation.fromNamespaceAndPath("raureif_kern", "greenhouse_glass"));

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

    static final DeferredBlock<ReservoirBlock> RESERVOIR = BLOCKS.registerBlock(
            "rain_reservoir",
            ReservoirBlock::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.PODZOL)
                    .strength(2)
                    .sound(SoundType.WOOD)
                    .ignitedByLava()
                    .pushReaction(PushReaction.BLOCK)
                    .noOcclusion()
                    .forceSolidOn()
                    .isSuffocating((state, level, pos) -> false)
                    .isViewBlocking((state, level, pos) -> false));
    static final DeferredBlock<BambooPipeBlock> PIPE =
            BLOCKS.registerBlock("bamboo_pipe", BambooPipeBlock::new, piece(MapColor.PLANT, SoundType.BAMBOO_WOOD));
    static final DeferredBlock<PipeInWallBlock> PIPE_IN_WALL = BLOCKS.registerBlock(
            "bamboo_pipe_in_wall",
            PipeInWallBlock::new,
            BlockBehaviour.Properties.of().strength(2).pushReaction(PushReaction.BLOCK).noLootTable());
    static final DeferredBlock<PipeInWallBlock> PIPE_IN_GLASS =
            BLOCKS.registerBlock("bamboo_pipe_in_glass", PipeInWallBlock::new, inGlass());
    static final DeferredBlock<PipeInWallBlock> PIPE_IN_GREENHOUSE_GLASS =
            BLOCKS.registerBlock("bamboo_pipe_in_greenhouse_glass", PipeInWallBlock::new, inGlass());
    static final DeferredBlock<SprinklerBlock> SPRINKLER =
            BLOCKS.registerBlock("sprinkler", SprinklerBlock::new, piece(MapColor.COLOR_ORANGE, SoundType.COPPER));

    static final DeferredItem<Item> FAN = ITEMS.registerSimpleItem("fan");
    static final DeferredItem<BlockItem> HEATER_ITEM = hinted(HEATER);
    static final DeferredItem<BlockItem> COOLER_ITEM = hinted(COOLER);
    static final DeferredItem<BlockItem> GREENHOUSE_GLASS_ITEM = ITEMS.registerSimpleBlockItem(GREENHOUSE_GLASS);

    static final DeferredItem<BlockItem> RESERVOIR_ITEM = hinted(RESERVOIR);
    static final DeferredItem<BlockItem> PIPE_ITEM = hinted(PIPE);
    static final DeferredItem<BlockItem> SPRINKLER_ITEM = hinted(SPRINKLER);

    static final Supplier<BlockEntityType<DeviceBlockEntity>> HEATER_ENTITY = ENTITIES.register(
            "heater",
            () -> BlockEntityType.Builder.of(DeviceBlockEntity::heater, HEATER.get()).build(null));
    static final Supplier<BlockEntityType<DeviceBlockEntity>> COOLER_ENTITY = ENTITIES.register(
            "cooler",
            () -> BlockEntityType.Builder.of(DeviceBlockEntity::cooler, COOLER.get()).build(null));

    static final Supplier<BlockEntityType<ReservoirBlockEntity>> RESERVOIR_ENTITY = ENTITIES.register(
            "rain_reservoir",
            () -> BlockEntityType.Builder.of(ReservoirBlockEntity::new, RESERVOIR.get()).build(null));
    static final Supplier<BlockEntityType<SprinklerBlockEntity>> SPRINKLER_ENTITY = ENTITIES.register(
            "sprinkler",
            () -> BlockEntityType.Builder.of(SprinklerBlockEntity::new, SPRINKLER.get()).build(null));

    static final Supplier<BlockEntityType<PipeInWallEntity>> PIPE_IN_WALL_ENTITY = ENTITIES.register(
            "bamboo_pipe_in_wall",
            () -> BlockEntityType.Builder.of(
                            PipeInWallEntity::new, PIPE_IN_WALL.get(), PIPE_IN_GLASS.get(), PIPE_IN_GREENHOUSE_GLASS.get())
                    .build(null));

    static final Supplier<MenuType<FuelMenu>> MENU =
            MENUS.register("device", () -> new MenuType<>(FuelMenu::new, FeatureFlags.DEFAULT_FLAGS));

    public GlutMod(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.SERVER, GlutConfig.SPEC);
        DeferredRegister<AttachmentType<?>> attachments =
                DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, ID);
        attachments.register(Networks.NAME, () -> Networks.TYPE);
        attachments.register(modBus);
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        ENTITIES.register(modBus);
        MENUS.register(modBus);
        modBus.addListener(GlutMod::onRegisterCapabilities);
        modBus.addListener(GlutMod::onFillTab);
        NeoForge.EVENT_BUS.addListener(Networks::onLoad);
        NeoForge.EVENT_BUS.addListener(Networks::onUnload);
        NeoForge.EVENT_BUS.addListener(Networks::onTick);
        ClimateApi.get()
                .registerPlaceCondition(
                        ResourceLocation.fromNamespaceAndPath(ID, "sprinkled"), Networks::isSprinkled);
    }

    private static DeferredItem<BlockItem> hinted(DeferredBlock<?> block) {
        return ITEMS.registerItem(block.getId().getPath(), properties -> new HintedItem(block.get(), properties));
    }

    /** Rain falls through it, so that it is no roof. */
    @SuppressWarnings("deprecation") // The game itself has no other way for a block with a shape that is not solid.
    private static BlockBehaviour.Properties piece(MapColor color, SoundType sound) {
        return BlockBehaviour.Properties.of()
                .mapColor(color)
                .strength(0.5f)
                .sound(sound)
                .pushReaction(PushReaction.DESTROY)
                .noOcclusion()
                .forceSolidOff();
    }

    private static BlockBehaviour.Properties inGlass() {
        return BlockBehaviour.Properties.ofFullCopy(Blocks.GLASS).pushReaction(PushReaction.BLOCK).noLootTable();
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
        event.registerBlockEntity(
                Capabilities.FluidHandler.BLOCK, RESERVOIR_ENTITY.get(), (reservoir, side) -> reservoir.tank);
        event.registerBlockEntity(
                Capabilities.FluidHandler.BLOCK,
                SPRINKLER_ENTITY.get(),
                (sprinkler, side) -> sprinkler.joke.isOpen() ? sprinkler.joke : null);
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
            event.insertAfter(
                    new ItemStack(Items.CAULDRON),
                    new ItemStack(RESERVOIR_ITEM.get()),
                    CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS);
            event.insertAfter(
                    new ItemStack(RESERVOIR_ITEM.get()),
                    new ItemStack(PIPE_ITEM.get()),
                    CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS);
            event.insertAfter(
                    new ItemStack(PIPE_ITEM.get()),
                    new ItemStack(SPRINKLER_ITEM.get()),
                    CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS);
        } else if (event.getTabKey() == CreativeModeTabs.COLORED_BLOCKS) {
            event.accept(GREENHOUSE_GLASS_ITEM.get());
        } else if (event.getTabKey() == CreativeModeTabs.INGREDIENTS) {
            event.accept(FAN.get());
        }
    }

    /** Says what it needs. */
    private static final class HintedItem extends BlockItem {
        HintedItem(Block block, Properties properties) {
            super(block, properties);
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
            super.appendHoverText(stack, context, lines, flag);
            lines.add(Component.translatable(getDescriptionId() + ".hint").withStyle(ChatFormatting.GRAY));
        }
    }
}
