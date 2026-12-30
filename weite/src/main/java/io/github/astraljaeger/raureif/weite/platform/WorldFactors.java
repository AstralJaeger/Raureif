package io.github.astraljaeger.raureif.weite.platform;

import com.mojang.logging.LogUtils;
import io.github.astraljaeger.raureif.weite.domain.Factors;
import io.github.astraljaeger.raureif.weite.domain.Part;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.minecraft.Util;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

/**
 * How large everything is in one world. It is written into the folder of the world when that is created, before there is any
 * land, and never follows the settings afterwards: land that exists would no longer fit to what comes next.
 *
 * <p>This is not one of the usual saved files of the game, because those can only be read when a dimension is there, and by then
 * its noises are too.
 */
final class WorldFactors {
    static final String FILE = WeiteMod.ID + ".dat";

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int FORMAT = 1;

    /** Why a dimension has the size that it has. */
    enum Note {
        /** Larger, as asked for. */
        LARGER,
        /** Asked for, but the dimension was not there yet. */
        PLANNED,
        /** Not all of it was possible. */
        FAILED,
        /** Nothing to stretch, for example in a superflat world. */
        NO_NOISES,
        /** The world type of the game that is already larger. */
        LARGE_BIOMES,
        /** The dimension came later, and got its land while this mod was not there. */
        OTHER_LAND
    }

    /**
     * @param factors what counts
     * @param asked what the settings said when the world was created
     */
    record Size(Factors factors, Factors asked, Note note) {}

    /** Null while no server runs. */
    @Nullable
    private static volatile WorldFactors current;

    private final Path file;
    private final boolean isOlder;
    private final Map<ResourceKey<Level>, Size> sizes = new TreeMap<>();

    /** Dimensions whose noises were created since the start of the server. */
    private final Set<ResourceKey<Level>> seen = new HashSet<>();

    /** What does not work any more in a world that has it. */
    private final Map<ResourceKey<Level>, Set<Part>> broken = new TreeMap<>();

    private WorldFactors(Path file, boolean isOlder) {
        this.file = file;
        this.isOlder = isOlder;
    }

    @Nullable
    static WorldFactors current() {
        return current;
    }

    static void setCurrent(@Nullable WorldFactors factors) {
        current = factors;
    }

    /**
     * What a world has, or what it gets if it is new.
     *
     * @param world its folder
     * @param isStarted whether it was ever loaded completely
     * @param wanted for a new world
     * @param dimensions the same
     * @throws IllegalStateException if there is a file that nobody can read. New land would probably not fit then.
     */
    static WorldFactors open(Path world, boolean isStarted, Factors wanted, List<ResourceKey<Level>> dimensions) {
        Path file = world.resolve("data").resolve(FILE);
        Path backup = backup(file);
        if (Files.exists(file) || Files.exists(backup)) {
            return load(file, Files.exists(file) ? file : backup);
        }
        boolean isOlder = isStarted || hasLand(world);
        WorldFactors factors = new WorldFactors(file, isOlder);
        if (isOlder) {
            LOGGER.info("This world is older than Raureif: Weite, or its file {} is lost. It keeps the usual size.", FILE);
        } else if (!wanted.isUsual()) {
            dimensions.forEach(dimension -> factors.sizes.put(dimension, new Size(wanted, wanted, Note.PLANNED)));
        }
        factors.save();
        return factors;
    }

    /** If somebody has deleted {@code level.dat}, the game takes the world for a new one. */
    private static boolean hasLand(Path folder) {
        Path regions = folder.resolve("region");
        if (!Files.isDirectory(regions)) {
            return false;
        }
        try (Stream<Path> files = Files.list(regions)) {
            return files.anyMatch(file -> file.toString().endsWith(".mca"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    boolean isOlder() {
        return isOlder;
    }

    /** By the ID of the dimension. */
    Map<ResourceKey<Level>, Size> sizes() {
        return Map.copyOf(sizes);
    }

    /** What the noises of a dimension have to be stretched by. */
    Factors factors(ResourceKey<Level> dimension) {
        Size size = sizes.get(dimension);
        return size == null ? Factors.USUAL : size.factors;
    }

    /** Whether it is not decided yet what works in this dimension. */
    boolean isNew(ResourceKey<Level> dimension) {
        Size size = sizes.get(dimension);
        return size != null && size.note == Note.PLANNED;
    }

    /** Whether there is land from a time without this mod, in a dimension that should be larger. */
    boolean hasOtherLand(ResourceKey<Level> dimension) {
        return isNew(dimension)
                && hasLand(DimensionType.getStorageFolder(dimension, file.getParent().getParent()));
    }

    boolean isLarger(ResourceKey<Level> dimension) {
        return !factors(dimension).isUsual();
    }

    /** What should be larger but is not, because something has changed since the world was created. */
    Set<Part> broken(ResourceKey<Level> dimension) {
        return broken.getOrDefault(dimension, Set.of());
    }

    /** Whether an operator should know about something. */
    boolean hasProblem() {
        return !broken.isEmpty() || sizes.values().stream().anyMatch(size -> size.note == Note.FAILED);
    }

    /** The dimension has no noises that could be stretched, or none that should be. */
    void keepUsual(ResourceKey<Level> dimension, Note note) {
        seen.add(dimension);
        Size size = sizes.get(dimension);
        if (size == null) {
            return;
        }
        if (size.note == Note.PLANNED) {
            sizes.put(dimension, new Size(Factors.USUAL, size.asked, note));
            save();
            LOGGER.info(
                    "Biomes in {} have their usual size, because {}.",
                    dimension.location(),
                    switch (note) {
                        case LARGE_BIOMES -> "the world type Large Biomes makes them larger already";
                        case OTHER_LAND -> "there is land from a time without Raureif: Weite";
                        default -> "this kind of world has no climate zones";
                    });
        } else {
            breaks(dimension, larger(size.factors));
        }
    }

    /**
     * The noises of a dimension are there.
     *
     * @param inEffect the parts that are really larger
     * @param absent the parts that this kind of world does not have, so that nothing is wrong
     */
    void created(ResourceKey<Level> dimension, Set<Part> inEffect, Set<Part> absent) {
        seen.add(dimension);
        Size size = sizes.get(dimension);
        if (size == null) {
            return;
        }
        Set<Part> missing = larger(size.factors);
        missing.removeAll(inEffect);
        if (size.note != Note.PLANNED) {
            breaks(dimension, missing);
            return;
        }
        Factors now = size.factors.without(missing);
        missing.removeAll(absent);
        if (now.isUsual() && missing.isEmpty()) {
            keepUsual(dimension, Note.NO_NOISES);
            return;
        }
        sizes.put(dimension, new Size(now, size.asked, missing.isEmpty() ? Note.LARGER : Note.FAILED));
        save();
        if (!missing.isEmpty()) {
            LOGGER.error(
                    "THE BIOMES OF THIS NEW WORLD ARE NOT AS LARGE AS ASKED FOR. In {}, Raureif: Weite could not change: {}. Another mod"
                            + " has probably changed the same place of the game. The world keeps the usual size for that from now on, so that"
                            + " an update does not change its land. To get larger biomes, solve this first and then create another world.",
                    dimension.location(),
                    names(missing));
        } else {
            LOGGER.info(
                    "New world: in {}, climate zones are {} times as large as usual, mountain areas {} times, and continents {} times.",
                    dimension.location(),
                    now.climate(),
                    now.mountains(),
                    now.continents());
        }
    }

    /** At the end of loading a dimension. If nobody has seen its noises by now, no mixin is in place. */
    void loaded(ResourceKey<Level> dimension) {
        if (!seen.contains(dimension) && isLarger(dimension)) {
            created(dimension, Set.of(), Set.of());
        }
    }

    /** A world that was larger until now. Its file stays, so that all is well again when the cause is gone. */
    private void breaks(ResourceKey<Level> dimension, Set<Part> missing) {
        if (missing.isEmpty()) {
            broken.remove(dimension);
            return;
        }
        broken.put(dimension, missing);
        LOGGER.error(
                "NEW LAND IN {} DOES NOT FIT TO THE OLD. This world was created with larger biomes, but Raureif: Weite can no longer change:"
                        + " {}. Stop the server, and undo the last change of mods before anybody explores.",
                dimension.location(),
                names(missing));
    }

    private static Set<Part> larger(Factors factors) {
        Set<Part> parts = EnumSet.noneOf(Part.class);
        for (Part part : Part.values()) {
            if (factors.of(part) != 1) {
                parts.add(part);
            }
        }
        return parts;
    }

    private static String names(Collection<Part> parts) {
        return parts.stream().map(Part::id).sorted().collect(Collectors.joining(", "));
    }

    // The file

    private static Path backup(Path file) {
        return file.resolveSibling(FILE + "_old");
    }

    private static WorldFactors load(Path file, Path source) {
        try {
            CompoundTag tag = NbtIo.readCompressed(source, NbtAccounter.create(1 << 20));
            if (tag.getInt("format") != FORMAT || !tag.contains("dimensions", Tag.TAG_COMPOUND)) {
                throw new IllegalArgumentException("Unknown format " + tag.getInt("format"));
            }
            WorldFactors factors = new WorldFactors(file, tag.getBoolean("older"));
            CompoundTag dimensions = tag.getCompound("dimensions");
            for (String id : dimensions.getAllKeys()) {
                CompoundTag size = dimensions.getCompound(id);
                factors.sizes.put(
                        ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(id)),
                        new Size(
                                read(size.getCompound("factors")),
                                read(size.getCompound("asked")),
                                Note.valueOf(size.getString("note").toUpperCase(Locale.ROOT))));
            }
            return factors;
        } catch (IOException | RuntimeException e) {
            throw new IllegalStateException(
                    "Raureif: Weite cannot read how large the biomes of this world are, and stops so that no land is made that does not fit."
                            + " First replace " + source + " with a copy of " + backup(file).getFileName() + " next to it. If that is not"
                            + " readable either, take the file from a backup of the world, or install the version of Weite that wrote it."
                            + " Only if the world has biomes of the usual size, delete both files.",
                    e);
        }
    }

    private static Factors read(CompoundTag tag) {
        return new Factors(tag.getDouble("climate"), tag.getDouble("mountains"), tag.getDouble("continents"));
    }

    private static CompoundTag write(Factors factors) {
        CompoundTag tag = new CompoundTag();
        tag.putDouble("climate", factors.climate());
        tag.putDouble("mountains", factors.mountains());
        tag.putDouble("continents", factors.continents());
        return tag;
    }

    /** If this fails, the world must not go on, because nobody would know its size the next time. */
    private void save() {
        CompoundTag dimensions = new CompoundTag();
        sizes.forEach((dimension, size) -> {
            CompoundTag tag = new CompoundTag();
            tag.put("factors", write(size.factors));
            tag.put("asked", write(size.asked));
            tag.putString("note", size.note.name().toLowerCase(Locale.ROOT));
            dimensions.put(dimension.location().toString(), tag);
        });
        CompoundTag tag = new CompoundTag();
        tag.putInt("format", FORMAT);
        tag.putBoolean("older", isOlder);
        tag.put("dimensions", dimensions);
        try {
            Files.createDirectories(file.getParent());
            Path next = Files.createTempFile(file.getParent(), WeiteMod.ID, ".tmp");
            NbtIo.writeCompressed(tag, next);
            Util.safeReplaceFile(file, next, backup(file));
            if (Files.exists(next)) {
                throw new IOException("Cannot replace " + file);
            }
            // The one before says less, for example that nothing is decided yet. Then a restored world would lose its size.
            Files.copy(file, backup(file), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
