package io.github.astraljaeger.raureif.dunst.platform;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.commands.arguments.NbtPathArgument.NbtPath;
import net.minecraft.nbt.CollectionTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;

/**
 * Something that a machine saves, as {@code /data get block} shows it, and what it must be: {@code {"burning": true}}.
 *
 * @param name the place in the data, written as for {@code /data}
 * @param path the same, read
 * @param expected true if it must be there and neither 0 nor empty, false for the opposite, or an exact text
 */
record SavedValue(String name, NbtPath path, Either<Boolean, String> expected) {
    static final Codec<List<SavedValue>> CODEC = Codec.unboundedMap(Codec.STRING, Codec.either(Codec.BOOL, Codec.STRING))
            .comapFlatMap(SavedValue::read, SavedValue::write);

    /** Letters. The game reads nested names without a limit, and a very deep one would end in a {@link StackOverflowError}. */
    private static final int LONGEST = 256;

    /** What the data say. */
    enum Answer {
        YES,
        NO,
        /** There is no such value at all, so nobody knows. */
        MISSING
    }

    private static DataResult<List<SavedValue>> read(Map<String, Either<Boolean, String>> values) {
        List<SavedValue> read = new ArrayList<>();
        for (Map.Entry<String, Either<Boolean, String>> value : values.entrySet()) {
            String name = value.getKey();
            if (name.length() > LONGEST) {
                return DataResult.error(() -> "The name of a place in saved data has more than " + LONGEST + " letters");
            }
            try {
                NbtPath path = NbtPath.of(name);
                if (name.isBlank() || !path.asString().equals(name)) {
                    return DataResult.error(() -> "\"" + name + "\" is not a place in saved data");
                }
                read.add(new SavedValue(name, path, value.getValue()));
            } catch (CommandSyntaxException | RuntimeException e) { // the latter for a bracket at the end
                return DataResult.error(() -> "\"" + name + "\" is not a place in saved data: " + e.getMessage());
            }
        }
        return DataResult.success(List.copyOf(read));
    }

    private static Map<String, Either<Boolean, String>> write(List<SavedValue> values) {
        Map<String, Either<Boolean, String>> written = new LinkedHashMap<>();
        values.forEach(value -> written.put(value.name, value.expected));
        return written;
    }

    Answer check(CompoundTag saved) {
        List<Tag> found = find(saved);
        if (found.isEmpty() && isAlwaysSaved()) {
            return Answer.MISSING;
        }
        boolean fits = expected.map(
                wanted -> found.stream().anyMatch(SavedValue::isSomething) == wanted,
                text -> found.stream().anyMatch(tag -> tag instanceof StringTag && tag.getAsString().equals(text)));
        return fits ? Answer.YES : Answer.NO;
    }

    private List<Tag> find(CompoundTag saved) {
        try {
            return path.countMatching(saved) == 0 ? List.of() : path.get(saved);
        } catch (CommandSyntaxException e) {
            return List.of();
        }
    }

    /**
     * A plain name must be there, or the mod has renamed it. Something inside of a list or of another value can be missing for
     * good reasons, such as a tank that is empty.
     */
    private boolean isAlwaysSaved() {
        return name.chars().allMatch(letter -> Character.isLetterOrDigit(letter) || letter == '_' || letter == '-' || letter == ':');
    }

    private static boolean isSomething(Tag tag) {
        return switch (tag) {
            case NumericTag number -> number.getAsDouble() != 0;
            case CollectionTag<?> list -> !list.isEmpty();
            case CompoundTag compound -> !compound.isEmpty();
            default -> !tag.getAsString().isEmpty();
        };
    }
}
