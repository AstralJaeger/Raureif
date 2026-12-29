package io.github.astraljaeger.raureif.wetter.platform;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Decoder;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.MapLike;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/** Codecs that tell a pack maker about a mistake instead of ignoring it. */
final class StrictCodec {
    private StrictCodec() {}

    /**
     * Rejects unknown fields. In a data map, NeoForge also allows {@code {"value": {...}, "replace": true}}. If the value in
     * there is broken, it tries to read all of that as an entry, which would work without any message where nothing is
     * required.
     *
     * @param names all fields that exist, in the order of the README
     */
    static <E> Codec<E> of(Codec<E> fields, List<String> names) {
        return Codec.of(fields, new Decoder<>() {
            @Override
            public <T> DataResult<Pair<E, T>> decode(DynamicOps<T> ops, T input) {
                List<String> unknown = ops.getMap(input).result().stream()
                        .flatMap(MapLike::entries)
                        .map(entry -> ops.getStringValue(entry.getFirst()).result().orElse("?"))
                        .filter(name -> !names.contains(name))
                        .toList();
                return unknown.isEmpty()
                        ? fields.decode(ops, input)
                        : DataResult.error(() -> "Unknown fields " + unknown + ", only " + names + " exist");
            }
        });
    }

    /** The names of an enum in lower case. */
    static <E extends Enum<E>> Codec<E> oneOf(Class<E> type) {
        List<String> names = Stream.of(type.getEnumConstants()).map(StrictCodec::name).toList();
        return Codec.STRING.comapFlatMap(
                name -> names.contains(name)
                        ? DataResult.success(type.getEnumConstants()[names.indexOf(name)])
                        : DataResult.error(() -> "Unknown name \"" + name + "\", only " + names + " exist"),
                StrictCodec::name);
    }

    private static String name(Enum<?> value) {
        return value.name().toLowerCase(Locale.ROOT);
    }
}
