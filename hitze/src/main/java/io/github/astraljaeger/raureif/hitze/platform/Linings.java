package io.github.astraljaeger.raureif.hitze.platform;

import java.util.List;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/** The two linings, and how armour remembers which one it has. What they do is in the data map of {@link Protection}. */
final class Linings {
    /**
     * The ID of the item that was used as a lining. Only the ID, so that it stays if the item does not exist for a while,
     * because a mod or a datapack is missing.
     */
    static final DataComponentType<ResourceLocation> COMPONENT = DataComponentType.<ResourceLocation>builder()
            .persistent(ResourceLocation.CODEC)
            .networkSynchronized(ResourceLocation.STREAM_CODEC)
            .cacheEncoding()
            .build();

    /** What the recipes of the two linings accept. */
    static final TagKey<Item> CAN_BE_LINED =
            TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(HitzeMod.ID, "can_be_lined"));

    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(HitzeMod.ID);

    static final Supplier<Item> WARM = ITEMS.registerItem("warm_lining", LiningItem::new);
    static final Supplier<Item> COOL = ITEMS.registerItem("cool_lining", LiningItem::new);

    private Linings() {}

    static void register(IEventBus modBus) {
        ITEMS.register(modBus);
        var components = DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, HitzeMod.ID);
        components.register("lining", () -> COMPONENT);
        components.register(modBus);
        var recipes = DeferredRegister.create(Registries.RECIPE_SERIALIZER, HitzeMod.ID);
        recipes.register("lining", () -> LiningRecipe.SERIALIZER);
        recipes.register(modBus);
        modBus.addListener((BuildCreativeModeTabContentsEvent event) -> {
            if (event.getTabKey() == CreativeModeTabs.INGREDIENTS) {
                event.accept(WARM.get());
                event.accept(COOL.get());
            }
        });
    }

    /** Says how to use it, because the smithing table itself asks for a template. */
    private static final class LiningItem extends Item {
        private LiningItem(Properties properties) {
            super(properties);
        }

        @Override
        public void appendHoverText(
                ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
            lines.add(Component.translatable("item." + HitzeMod.ID + ".lining.hint").withStyle(ChatFormatting.GRAY));
        }
    }
}
