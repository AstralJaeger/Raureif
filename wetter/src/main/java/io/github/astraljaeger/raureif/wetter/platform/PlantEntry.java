package io.github.astraljaeger.raureif.wetter.platform;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Decoder;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.MapLike;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.astraljaeger.raureif.wetter.domain.PlantClimate;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.registries.datamaps.DataMapType;
import org.jetbrains.annotations.Nullable;

/**
 * What a datapack says about a crop or sapling. Everything can be left out and then keeps its usual value.
 *
 * @param climate the temperatures and the speed, ready to use
 * @param exempt whether the plant grows as in the normal game, whatever else the entry says
 */
record PlantEntry(PlantClimate climate, boolean exempt) {
    /** Beyond every temperature that Kern or another mod could reach. */
    private static final float LARGEST_TEMPERATURE = 1000f;

    private static final float LARGEST_SPEED = 100f;

    /** Two temperatures, the lower one first. */
    private static final Codec<List<Float>> RANGE = Codec.floatRange(-LARGEST_TEMPERATURE, LARGEST_TEMPERATURE)
            .listOf()
            .mapResult(new Codec.ResultFunction<>() {
                /** Without the numbers that could be read, or they would be counted too, with a second message. */
                @Override
                public <T> DataResult<Pair<List<Float>, T>> apply(
                        DynamicOps<T> ops, T input, DataResult<Pair<List<Float>, T>> result) {
                    return result.error()
                            .map(error -> DataResult.<Pair<List<Float>, T>>error(error::message))
                            .orElse(result);
                }

                @Override
                public <T> DataResult<T> coApply(DynamicOps<T> ops, List<Float> range, DataResult<T> result) {
                    return result;
                }
            })
            .validate(PlantEntry::checkRange);

    /** The entry as it is written in the file. */
    private record Json(Optional<List<Float>> grows, Optional<List<Float>> best, float speed, boolean exempt) {
        private static final Codec<Json> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                        RANGE.optionalFieldOf("grows").forGetter(Json::grows),
                        RANGE.optionalFieldOf("best").forGetter(Json::best),
                        Codec.floatRange(0f, LARGEST_SPEED)
                                .optionalFieldOf("speed", 1f)
                                .forGetter(Json::speed),
                        Codec.BOOL.optionalFieldOf("exempt", false).forGetter(Json::exempt))
                .apply(instance, Json::new));

        private DataResult<PlantEntry> read() {
            return climate().map(climate -> new PlantEntry(climate, exempt));
        }

        private DataResult<PlantClimate> climate() {
            if (grows.isEmpty()) {
                return DataResult.success(best.map(range -> PlantClimate.withBest(range.get(0), range.get(1), speed))
                        .orElseGet(() -> PlantClimate.withBest(
                                PlantClimate.USUAL.bestFrom(), PlantClimate.USUAL.bestTo(), speed)));
            }
            float coldest = grows.get().get(0);
            float hottest = grows.get().get(1);
            if (best.isEmpty()) {
                return DataResult.success(PlantClimate.withLimits(coldest, hottest, speed));
            }
            float bestFrom = best.get().get(0);
            float bestTo = best.get().get(1);
            return coldest <= bestFrom && bestTo <= hottest
                    ? DataResult.success(new PlantClimate(coldest, bestFrom, bestTo, hottest, speed))
                    : DataResult.error(() -> "\"best\" " + best.get() + " must lie within \"grows\" " + grows.get());
        }

        private static Json write(PlantEntry entry) {
            PlantClimate climate = entry.climate;
            return new Json(
                    Optional.of(List.of(climate.coldest(), climate.hottest())),
                    Optional.of(List.of(climate.bestFrom(), climate.bestTo())),
                    climate.speed(),
                    entry.exempt);
        }
    }

    private static final Codec<PlantEntry> FIELDS = Json.CODEC.comapFlatMap(Json::read, Json::write);

    /** In the order of the README. */
    private static final List<String> NAMES = List.of("grows", "best", "speed", "exempt");

    /**
     * Rejects unknown fields. NeoForge also allows {@code {"value": {...}, "replace": true}}. If the value in there is
     * broken, it tries to read all of that as an entry, which would work without any message, because nothing is required.
     */
    static final Codec<PlantEntry> CODEC = Codec.of(FIELDS, new Decoder<>() {
        @Override
        public <T> DataResult<Pair<PlantEntry, T>> decode(DynamicOps<T> ops, T input) {
            List<String> unknown = ops.getMap(input).result().stream()
                    .flatMap(MapLike::entries)
                    .map(entry -> ops.getStringValue(entry.getFirst()).result().orElse("?"))
                    .filter(name -> !NAMES.contains(name))
                    .toList();
            return unknown.isEmpty()
                    ? FIELDS.decode(ops, input)
                    : DataResult.error(() -> "Unknown fields " + unknown + ", only " + NAMES + " exist");
        }
    });

    /** Not synced, because only the server lets plants grow. */
    static final DataMapType<Block, PlantEntry> DATA_MAP = DataMapType.builder(
                    ResourceLocation.fromNamespaceAndPath(WetterMod.ID, "crop_growth"), Registries.BLOCK, CODEC)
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

    static boolean isSet(BlockState plant) {
        return plant.getBlockHolder().getData(DATA_MAP) != null;
    }

    /** The temperatures and speed of a crop or sapling, or null if it grows as in the normal game. */
    @Nullable
    static PlantClimate climate(BlockState plant) {
        PlantEntry entry = plant.getBlockHolder().getData(DATA_MAP);
        if (entry == null) {
            return PlantClimate.USUAL;
        }
        return entry.exempt ? null : entry.climate;
    }
}
