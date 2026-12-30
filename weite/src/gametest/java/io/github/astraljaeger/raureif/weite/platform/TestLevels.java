package io.github.astraljaeger.raureif.weite.platform;

import io.github.astraljaeger.raureif.weite.domain.Factors;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.Util;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.progress.LoggerChunkProgressListener;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPreset;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.world.level.storage.PrimaryLevelData;
import net.minecraft.world.level.storage.ServerLevelData;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.apache.commons.io.FileUtils;

/**
 * Worlds with real land, next to the flat one in which tests run. The game creates them in the same way as any other dimension.
 * Everything is as before when this is closed.
 */
final class TestLevels implements AutoCloseable {
    private static int number;

    final MinecraftServer server;
    private final Deque<AutoCloseable> restore = new ArrayDeque<>();

    TestLevels(GameTestHelper helper) {
        server = helper.getLevel().getServer();
        WorldFactors factors = WorldFactors.current();
        restore.push(() -> WorldFactors.setCurrent(factors));
        WorldOptions options = server.getWorldData().worldGenOptions();
        restore.push(() -> setOptions(options));
    }

    /** From now on, for all levels and for structures. */
    TestLevels seed(long seed) {
        setOptions(new WorldOptions(seed, true, false));
        return this;
    }

    void setOptions(WorldOptions options) {
        ObfuscationReflectionHelper.setPrivateValue(
                PrimaryLevelData.class, (PrimaryLevelData) server.getWorldData(), options, "worldOptions");
    }

    static ResourceKey<Level> dimension(String name) {
        return ResourceKey.create(Registries.DIMENSION, ResourceLocation.fromNamespaceAndPath(WeiteMod.ID, name));
    }

    /** A new dimension, which no other test has. */
    static ResourceKey<Level> next() {
        return dimension("gametest" + number++);
    }

    Path folder() {
        try {
            Path folder = Files.createTempDirectory("raureif_weite");
            restore.push(() -> FileUtils.deleteDirectory(folder.toFile()));
            return folder;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** As in a new world with these settings. */
    WorldFactors world(Factors factors, List<ResourceKey<Level>> dimensions) {
        WorldFactors world = WorldFactors.open(folder(), false, factors, dimensions);
        WorldFactors.setCurrent(world);
        return world;
    }

    LevelStem stem(ResourceKey<WorldPreset> preset, ResourceKey<LevelStem> stem) {
        return server.registryAccess()
                .registryOrThrow(Registries.WORLD_PRESET)
                .getHolderOrThrow(preset)
                .value()
                .createWorldDimensions()
                .get(stem)
                .orElseThrow();
    }

    LevelStem overworld() {
        return stem(WorldPresets.NORMAL, LevelStem.OVERWORLD);
    }

    ServerLevel level(ResourceKey<Level> dimension, LevelStem stem) {
        LevelStorageSource.LevelStorageAccess files;
        try {
            files = LevelStorageSource.createDefault(folder()).createAccess("world"); // never those of the server
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        restore.push(files);
        ServerLevel level = new ServerLevel(
                server,
                Util.backgroundExecutor(),
                files,
                (ServerLevelData) server.overworld().getLevelData(),
                dimension,
                stem,
                LoggerChunkProgressListener.create(0),
                false,
                BiomeManager.obfuscateSeed(server.getWorldData().worldGenOptions().seed()),
                List.of(),
                false,
                null);
        restore.push(() -> {
            settle(level);
            level.close();
        });
        return level;
    }

    /** Lets the game finish what other threads still do for this level. Later, the server would wait for its files for ever. */
    private void settle(ServerLevel level) {
        long quietSince = System.nanoTime();
        while (System.nanoTime() - quietSince < 100_000_000) {
            if (server.getPendingTasksCount() > 0 || level.getChunkSource().getPendingTasksCount() > 0) {
                quietSince = System.nanoTime();
            }
            server.managedBlock(() -> server.getPendingTasksCount() == 0);
            if (!level.getChunkSource().pollTask()) {
                Thread.onSpinWait();
            }
        }
    }

    <T> void set(ModConfigSpec.ConfigValue<T> setting, T value) {
        T before = setting.get();
        restore.push(() -> setting.set(before));
        setting.set(value);
    }

    /**
     * From now on, searches do not take the time of this computer, but the same for each look at the clock: once at the beginning,
     * once for each place, and once at the end.
     *
     * @return how often somebody has looked at it
     */
    AtomicInteger clock(long nanosPerLook) {
        AtomicInteger looks = new AtomicInteger();
        SearchLimit.forget(() -> looks.incrementAndGet() * nanosPerLook);
        restore.push(() -> SearchLimit.forget(System::nanoTime));
        return looks;
    }

    void later(AutoCloseable action) {
        restore.push(action);
    }

    @Override
    public void close() {
        RuntimeException failure = null;
        while (!restore.isEmpty()) {
            try {
                restore.pop().close();
            } catch (Exception e) {
                failure = new IllegalStateException(e);
            }
        }
        if (failure != null) {
            throw failure;
        }
    }
}
