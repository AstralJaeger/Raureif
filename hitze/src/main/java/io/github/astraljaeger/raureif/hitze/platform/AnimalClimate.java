package io.github.astraljaeger.raureif.hitze.platform;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Decoder;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.MapLike;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.astraljaeger.raureif.hitze.api.ComfortRange;
import java.util.List;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.neoforged.neoforge.registries.datamaps.DataMapType;
import org.jetbrains.annotations.Nullable;

/**
 * What a datapack says about a kind of animal. Everything can be left out and then keeps its usual value.
 *
 * @param comfortable temperatures by day that it likes
 * @param exempt whether it always stays as in the normal game, whatever else the entry says
 */
record AnimalClimate(ComfortRange comfortable, boolean exempt) {
    /** For all animals without an entry, also those of other mods. */
    static final ComfortRange ORDINARY = new ComfortRange(10f, 25f);

    /** Beyond every temperature that Kern or another mod could reach. */
    private static final float LARGEST_TEMPERATURE = 1000f;

    /** Two temperatures, the lower one first. */
    private static final Codec<ComfortRange> RANGE = Codec.floatRange(-LARGEST_TEMPERATURE, LARGEST_TEMPERATURE)
            .listOf()
            .validate(AnimalClimate::checkRange)
            .xmap(
                    range -> new ComfortRange(range.get(0), range.get(1)),
                    range -> List.of(range.coldest(), range.hottest()));

    private static final Codec<AnimalClimate> FIELDS = RecordCodecBuilder.create(instance -> instance.group(
                    RANGE.optionalFieldOf("comfortable", ORDINARY).forGetter(AnimalClimate::comfortable),
                    Codec.BOOL.optionalFieldOf("exempt", false).forGetter(AnimalClimate::exempt))
            .apply(instance, AnimalClimate::new));

    private static final Set<String> NAMES = Set.of("comfortable", "exempt");

    /**
     * Rejects unknown fields. NeoForge also allows {@code {"value": {...}, "replace": true}}. If the value in there is
     * broken, it tries to read all of that as an entry, which would work without any message, because nothing is required.
     */
    static final Codec<AnimalClimate> CODEC = Codec.of(FIELDS, new Decoder<>() {
        @Override
        public <T> DataResult<Pair<AnimalClimate, T>> decode(DynamicOps<T> ops, T input) {
            List<String> unknown = ops.getMap(input).result().stream()
                    .flatMap(MapLike::entries)
                    .map(entry -> ops.getStringValue(entry.getFirst()).result().orElse("?"))
                    .filter(name -> !NAMES.contains(name))
                    .toList();
            return unknown.isEmpty()
                    ? FIELDS.decode(ops, input)
                    : DataResult.error(() -> "Unknown fields " + unknown + ", only \"comfortable\" and \"exempt\" exist");
        }
    });

    /** Not synced, because only the server lets animals grow up. */
    static final DataMapType<EntityType<?>, AnimalClimate> DATA_MAP = DataMapType.builder(
                    ResourceLocation.fromNamespaceAndPath(HitzeMod.ID, "animal_comfort"), Registries.ENTITY_TYPE, CODEC)
            .build();

    /** Counts the values here, because a list with a fixed size would hide the message about a value that is no number. */
    private static DataResult<List<Float>> checkRange(List<Float> range) {
        if (range.size() != 2) {
            return DataResult.error(() -> "Two temperatures are needed: " + range);
        }
        return range.get(0) <= range.get(1)
                ? DataResult.success(range)
                : DataResult.error(() -> "The lower temperature must come first: " + range);
    }

    /** The temperatures that a kind of animal likes, or null if it always stays as in the normal game. */
    @Nullable
    static ComfortRange range(EntityType<?> type) {
        AnimalClimate climate = BuiltInRegistries.ENTITY_TYPE.wrapAsHolder(type).getData(DATA_MAP);
        if (climate == null) {
            return ORDINARY;
        }
        return climate.exempt ? null : climate.comfortable;
    }
}
