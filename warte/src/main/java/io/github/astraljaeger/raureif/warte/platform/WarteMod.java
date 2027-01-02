package io.github.astraljaeger.raureif.warte.platform;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.advancements.CriterionTrigger;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Entry point of Raureif: Warte, a weather station that sees dangerous weather coming. */
@Mod(WarteMod.ID)
public final class WarteMod {
    public static final String ID = "raureif_warte";

    /** Raise this when a payload changes. Client and server must have the same one to connect. */
    private static final String NETWORK_VERSION = "1";

    /** Shows the page of a station to the player. Only a client has one. */
    static Consumer<List<Component>> reader = lines -> {};

    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(ID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, ID);

    static final DeferredBlock<StationBlock> STATION = BLOCKS.registerBlock(
            "weather_station",
            StationBlock::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_ORANGE)
                    .requiresCorrectToolForDrops()
                    .strength(3)
                    .sound(SoundType.COPPER)
                    .noOcclusion()
                    .pushReaction(PushReaction.BLOCK)
                    .lightLevel(state -> state.getValue(StationBlock.SIGN) == Sign.DANGER ? 7 : 0));

    static final DeferredItem<BlockItem> STATION_ITEM =
            ITEMS.registerItem("weather_station", StationItem::new);
    static final DeferredItem<CalendarItem> CALENDAR = ITEMS.registerItem("calendar", CalendarItem::new);
    static final DeferredItem<Item> BAROMETER = ITEMS.registerItem("barometer", HintItem::new);

    static final Supplier<BlockEntityType<StationBlockEntity>> STATION_ENTITY = ENTITIES.register(
            "weather_station",
            () -> BlockEntityType.Builder.of(StationBlockEntity::new, STATION.get()).build(null));

    public WarteMod(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        ENTITIES.register(modBus);
        DeferredRegister<CriterionTrigger<?>> triggers = DeferredRegister.create(Registries.TRIGGER_TYPE, ID);
        triggers.register("placed_outside", () -> StationBlock.PLACED_OUTSIDE);
        triggers.register(modBus);
        modBus.addListener(WarteMod::onFillTab);
        modBus.addListener((RegisterPayloadHandlersEvent event) -> event.registrar(NETWORK_VERSION)
                .playToClient(
                        StationPage.TYPE,
                        StationPage.STREAM_CODEC,
                        (page, context) -> reader.accept(page.lines())));
    }

    private static void onFillTab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.FUNCTIONAL_BLOCKS) {
            addAfter(event, Items.LIGHTNING_ROD, STATION_ITEM);
        } else if (event.getTabKey() == CreativeModeTabs.REDSTONE_BLOCKS) {
            addAfter(event, Items.BELL, STATION_ITEM);
        } else if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
            addAfter(event, Items.CLOCK, CALENDAR);
            addAfter(event, CALENDAR, BAROMETER);
        }
    }

    private static void addAfter(BuildCreativeModeTabContentsEvent event, ItemLike before, ItemLike added) {
        event.insertAfter(
                new ItemStack(before), new ItemStack(added), CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS);
    }

    private static void addHint(Item item, List<Component> lines) {
        lines.add(Component.translatable(item.getDescriptionId() + ".hint").withStyle(ChatFormatting.GRAY));
    }

    private static final class StationItem extends BlockItem {
        StationItem(Properties properties) {
            super(STATION.get(), properties);
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
            super.appendHoverText(stack, context, lines, flag);
            addHint(this, lines);
        }
    }

    private static final class HintItem extends Item {
        HintItem(Properties properties) {
            super(properties);
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
            addHint(this, lines);
        }
    }
}
