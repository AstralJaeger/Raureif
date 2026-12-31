package io.github.astraljaeger.raureif.wege.platform;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import net.minecraft.Util;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.progress.LoggerChunkProgressListener;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.structure.Structure;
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
        WorldOptions options = server.getWorldData().worldGenOptions();
        restore.push(() -> setOptions(options));
        restore.push(Villages::forget);
    }

    /** From now on, for all levels. */
    TestLevels seed(long seed) {
        return seed(seed, true);
    }

    TestLevels seed(long seed, boolean structures) {
        setOptions(new WorldOptions(seed, structures, false));
        return this;
    }

    private void setOptions(WorldOptions options) {
        ObfuscationReflectionHelper.setPrivateValue(
                PrimaryLevelData.class, (PrimaryLevelData) server.getWorldData(), options, "worldOptions");
    }

    /** As in a new world, so with the land of mods and datapacks. The world for tests itself is flat. */
    LevelStem overworld() {
        ResourceLocation file = ResourceLocation.withDefaultNamespace("dimension/overworld.json");
        return server.getResourceManager()
                .getResource(file)
                .map(resource -> {
                    try (Reader reader = resource.openAsReader()) {
                        return LevelStem.CODEC
                                .parse(
                                        server.registryAccess().createSerializationContext(JsonOps.INSTANCE),
                                        JsonParser.parseReader(reader))
                                .getOrThrow();
                    } catch (IOException e) {
                        throw new UncheckedIOException(e);
                    }
                })
                .orElseGet(() -> server.registryAccess()
                        .registryOrThrow(Registries.WORLD_PRESET)
                        .getHolderOrThrow(net.minecraft.world.level.levelgen.presets.WorldPresets.NORMAL)
                        .value()
                        .createWorldDimensions()
                        .get(LevelStem.OVERWORLD)
                        .orElseThrow());
    }

    static ResourceKey<Level> next() {
        return ResourceKey.create(
                Registries.DIMENSION, ResourceLocation.fromNamespaceAndPath(WegeMod.ID, "gametest" + number++));
    }

    ServerLevel level() {
        return level(next(), overworld());
    }

    ServerLevel level(ResourceKey<Level> dimension, LevelStem stem) {
        LevelStorageSource.LevelStorageAccess files;
        try {
            Path folder = Files.createTempDirectory("raureif_wege");
            restore.push(() -> FileUtils.deleteDirectory(folder.toFile()));
            files = LevelStorageSource.createDefault(folder).createAccess("world"); // never those of the server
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

    /** What the game asks a structure with, for a chunk that does not have to exist. */
    static Structure.GenerationContext context(ServerLevel level, ChunkPos chunk) {
        ChunkGenerator generator = level.getChunkSource().getGenerator();
        return new Structure.GenerationContext(
                level.registryAccess(),
                generator,
                generator.getBiomeSource(),
                level.getChunkSource().randomState(),
                level.getServer().getStructureManager(),
                level.getSeed(),
                chunk,
                level,
                biome -> true);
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
