package io.github.astraljaeger.raureif.hitze.platform;

import com.mojang.logging.LogUtils;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.registries.datamaps.DataMapType;
import org.slf4j.Logger;

/**
 * How much an item helps against cold and heat, in degrees Celsius: armour while it is worn, or a lining in such armour. Below
 * 0, it does harm. A datapack can change it.
 *
 * @param cold how much lower the temperatures are that a player can stand
 * @param heat how much higher they are
 * @param needsEnergy whether the item only protects while it has energy, as NeoForge knows it
 */
record Protection(float cold, float heat, boolean needsEnergy) {
    static final Protection NONE = new Protection(0f, 0f);

    /** More would make no difference, because nobody can stand more than 100 °C in either direction. */
    private static final float LARGEST = 100f;

    private static final Codec<Float> DEGREES = Codec.floatRange(-LARGEST, LARGEST);

    static final Codec<Protection> CODEC = StrictCodec.of(
            RecordCodecBuilder.create(instance -> instance.group(
                            DEGREES.optionalFieldOf("cold", 0f).forGetter(Protection::cold),
                            DEGREES.optionalFieldOf("heat", 0f).forGetter(Protection::heat),
                            Codec.BOOL.optionalFieldOf("needs_energy", false).forGetter(Protection::needsEnergy))
                    .apply(instance, Protection::new)),
            List.of("cold", "heat", "needs_energy"));

    /** Synced for the tooltips. Clients without Hitze cannot join anyway. */
    static final DataMapType<Item, Protection> DATA_MAP = DataMapType.builder(
                    ResourceLocation.fromNamespaceAndPath(HitzeMod.ID, "protection"), Registries.ITEM, CODEC)
            .synced(CODEC, false)
            .build();

    /** Items that have failed once when they were asked for their energy. */
    private static final Set<Item> FAILED = ConcurrentHashMap.newKeySet();

    private static final Logger LOGGER = LogUtils.getLogger();

    Protection(float cold, float heat) {
        this(cold, heat, false);
    }

    /** What the item itself does right now, without its lining. */
    static Protection of(ItemStack stack) {
        Protection protection = entry(stack);
        return isOutOfEnergy(stack, protection) ? NONE : protection;
    }

    /** What the item itself can do, whether it has energy or not. */
    static Protection entry(ItemStack stack) {
        return isIgnored(stack.getItem()) ? NONE : of(stack.getItem());
    }

    /** Whether an item would protect, if it had energy. */
    static boolean isOutOfEnergy(ItemStack stack) {
        return isOutOfEnergy(stack, entry(stack));
    }

    private static boolean isOutOfEnergy(ItemStack stack, Protection protection) {
        return protection.needsEnergy && !hasEnergy(stack);
    }

    private static boolean hasEnergy(ItemStack stack) {
        try {
            IEnergyStorage energy = stack.getCapability(Capabilities.EnergyStorage.ITEM);
            return energy != null && energy.getEnergyStored() > 0;
        } catch (RuntimeException | LinkageError e) {
            if (FAILED.add(stack.getItem())) {
                LOGGER.error("Could not ask {} for its energy, so it does not protect", stack.getItem(), e);
            }
            return false;
        }
    }

    /** The setting is that of the server, also on a client. */
    private static boolean isIgnored(Item item) {
        List<? extends String> mods = HitzeConfig.SPEC.isLoaded() ? HitzeConfig.IGNORED_MODS.get() : List.of();
        return !mods.isEmpty() && mods.contains(BuiltInRegistries.ITEM.getKey(item).getNamespace());
    }

    /** Of the lining in an item. None if there is no lining, if its mod or datapack is gone, or if linings are switched off. */
    static Protection ofLining(ItemStack stack) {
        ResourceLocation lining = stack.get(Linings.COMPONENT);
        // The registry answers with air for an ID that it does not know.
        return lining == null || !HitzeConfig.hasLinings() ? NONE : of(BuiltInRegistries.ITEM.get(lining));
    }

    @SuppressWarnings("deprecation") // The holder is the only way to a data map.
    private static Protection of(Item item) {
        Protection protection = item.builtInRegistryHolder().getData(DATA_MAP);
        return protection == null ? NONE : protection;
    }
}
