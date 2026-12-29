package io.github.astraljaeger.raureif.hitze.platform;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.datamaps.DataMapType;

/**
 * How much an item helps against cold and heat, in degrees Celsius: armour while it is worn, or a lining in such armour. Below
 * 0, it does harm. A datapack can change it.
 *
 * @param cold how much lower the temperatures are that a player can stand
 * @param heat how much higher they are
 */
record Protection(float cold, float heat) {
    static final Protection NONE = new Protection(0f, 0f);

    /** More would make no difference, because nobody can stand more than 100 °C in either direction. */
    private static final float LARGEST = 100f;

    private static final Codec<Float> DEGREES = Codec.floatRange(-LARGEST, LARGEST);

    static final Codec<Protection> CODEC = StrictCodec.of(
            RecordCodecBuilder.create(instance -> instance.group(
                            DEGREES.optionalFieldOf("cold", 0f).forGetter(Protection::cold),
                            DEGREES.optionalFieldOf("heat", 0f).forGetter(Protection::heat))
                    .apply(instance, Protection::new)),
            List.of("cold", "heat"));

    /** Synced for the tooltips. Clients without Hitze cannot join anyway. */
    static final DataMapType<Item, Protection> DATA_MAP = DataMapType.builder(
                    ResourceLocation.fromNamespaceAndPath(HitzeMod.ID, "protection"), Registries.ITEM, CODEC)
            .synced(CODEC, false)
            .build();

    /** Of the item itself, without its lining. */
    static Protection of(ItemStack stack) {
        return of(stack.getItem());
    }

    /** Of the lining in an item. None if there is no lining, or if its mod or datapack is gone. */
    static Protection ofLining(ItemStack stack) {
        ResourceLocation lining = stack.get(Linings.COMPONENT);
        // The registry answers with air for an ID that it does not know.
        return lining == null ? NONE : of(BuiltInRegistries.ITEM.get(lining));
    }

    @SuppressWarnings("deprecation") // The holder is the only way to a data map.
    private static Protection of(Item item) {
        Protection protection = item.builtInRegistryHolder().getData(DATA_MAP);
        return protection == null ? NONE : protection;
    }
}
