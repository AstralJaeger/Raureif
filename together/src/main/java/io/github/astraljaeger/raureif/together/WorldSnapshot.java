package io.github.astraljaeger.raureif.together;

import com.electronwill.nightconfig.core.UnmodifiableConfig;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Consumer;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.DimensionDataStorage;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.storage.ServerLevelData;
import net.minecraft.world.ticks.LevelChunkTicks;
import net.neoforged.bus.EventBus;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.config.ModConfigs;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.NeoForge;
import org.apache.commons.io.FileUtils;

/** The part of the test world that belongs to the game and not to a mod. Only looks at loaded chunks. */
final class WorldSnapshot {
    private static final int BLOCK_FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    /** The flat world and what the framework builds end below this. */
    private static final int LOWEST_SKY = -32;

    private static final Method CHUNKS = ObfuscationReflectionHelper.findMethod(ChunkMap.class, "getChunks");

    /** Something that is different now, and how to put it back. */
    record Leftover(String text, Runnable undo) {}

    private record Weather(
            int clear, int rain, int thunder, boolean raining, boolean thundering, float rainLevel, float thunderLevel) {}

    /** Null instead of blocks where there is only air. */
    private record Column(
            List<PalettedContainer<BlockState>> blocks,
            List<PalettedContainer<Holder<Biome>>> biomes,
            Map<String, BlockPos> updates) {}

    private final MinecraftServer server;
    private final CompoundTag rules;
    private final GameRules rulesCopy;
    private final Difficulty difficulty;
    private final Weather weather;
    private final long gameTime;
    private final long dayTime;
    private final int tick;
    private final boolean frozen;
    private final Map<String, ModConfigSpec.ConfigValue<?>> settings = new LinkedHashMap<>();
    private final Map<String, Object> settingValues = new HashMap<>();
    private final Map<ServerLevel, Map<String, SavedData>> savedData = new LinkedHashMap<>();
    private final Set<Object> listeners;
    private final Set<Entity> entities = Collections.newSetFromMap(new IdentityHashMap<>());
    private final Map<LevelChunk, Column> chunks = new IdentityHashMap<>();
    private final Set<Path> files;

    WorldSnapshot(MinecraftServer server) {
        this.server = server;
        ServerLevel level = server.overworld();
        rules = level.getGameRules().createTag();
        rulesCopy = level.getGameRules().copy();
        difficulty = level.getDifficulty();
        weather = weather(level);
        gameTime = level.getGameTime();
        dayTime = level.getDayTime();
        tick = server.getTickCount();
        frozen = server.tickRateManager().isFrozen();
        for (ModConfig.Type type : List.of(ModConfig.Type.SERVER, ModConfig.Type.COMMON)) {
            for (ModConfig config : ModConfigs.getConfigSet(type)) {
                if (config.getSpec() instanceof ModConfigSpec spec) {
                    addSettings(config.getModId(), spec.getValues());
                }
            }
        }
        for (ServerLevel each : server.getAllLevels()) {
            savedData.put(each, Map.copyOf(withoutMissing(savedData(each))));
            for (LevelChunk chunk : loadedChunks(each)) {
                chunks.put(chunk, column(chunk));
            }
        }
        level.getAllEntities().forEach(entities::add);
        entities.addAll(server.getPlayerList().getPlayers());
        listeners = Collections.newSetFromMap(new IdentityHashMap<>());
        listeners.addAll(listeners());
        files = files(server);
    }

    /** All chunks of a dimension that are loaded now. */
    static List<LevelChunk> loadedChunks(ServerLevel level) {
        List<LevelChunk> loaded = new ArrayList<>();
        try {
            for (Object holder : (Iterable<?>) CHUNKS.invoke(level.getChunkSource().chunkMap)) {
                LevelChunk chunk = level.getChunkSource()
                        .getChunkNow(((ChunkHolder) holder).getPos().x, ((ChunkHolder) holder).getPos().z);
                if (chunk != null) {
                    loaded.add(chunk);
                }
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        return loaded;
    }

    /** What is different now. */
    List<Leftover> leftovers() {
        List<Leftover> found = new ArrayList<>();
        ServerLevel level = server.overworld();
        ServerLevelData data = (ServerLevelData) level.getLevelData();
        findRules(level, found);
        find("difficulty", difficulty, level.getDifficulty(), value -> server.setDifficulty(value, true), found);
        find("freeze of the game", frozen, server.tickRateManager().isFrozen(), this::freeze, found);
        // Both go on by themselves during a test over several ticks.
        long passed = server.getTickCount() - tick;
        find("game time", gameTime + passed, level.getGameTime(), data::setGameTime, found);
        find("time of day", dayTime + passed, level.getDayTime(), value -> setDayTime(level, value), found);
        find("weather", weather, weather(level), value -> setWeather(level, value), found);
        settings.forEach((name, setting) -> findSetting(name, setting, found));
        findPlayers(found);
        for (ServerLevel each : server.getAllLevels()) {
            Map<String, SavedData> now = savedData(each);
            savedData.get(each).forEach((name, before) -> {
                if (now.get(name) != before) {
                    found.add(new Leftover("another object for the saved data " + name, () -> now.put(name, before)));
                }
            });
            if (each == level) {
                findEntities(each, found); // elsewhere, the game itself puts creatures into new chunks
            }
            now.forEach((name, file) -> {
                if (file != null && !savedData.get(each).containsKey(name)) {
                    // Kept, because somebody may hold on to it. It is only reported once.
                    found.add(new Leftover("new saved data " + name, () -> {}));
                }
            });
            findChunks(each, found);
        }
        for (Object listener : listeners()) {
            if (!listeners.contains(listener)) {
                String type = (listener instanceof Class<?> type0 ? type0 : listener.getClass()).getName();
                found.add(new Leftover(
                        "event listener of " + type.replaceAll("\\$\\$Lambda.*", ""),
                        () -> NeoForge.EVENT_BUS.unregister(listener)));
            }
        }
        for (Path file : files(server)) {
            if (!files.contains(file)) {
                found.add(new Leftover("file " + file.getFileName() + " in the world", this::deleteNewFiles));
            }
        }
        return found;
    }

    private void deleteNewFiles() {
        for (Path file : files(server)) {
            if (!files.contains(file)) {
                try {
                    FileUtils.forceDelete(file.toFile());
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            }
        }
    }

    private static <T> void find(String name, T before, T now, Consumer<T> restore, List<Leftover> found) {
        if (!before.equals(now)) {
            found.add(new Leftover(name + ": " + now + ", was " + before, () -> restore.accept(before)));
        }
    }

    private void findRules(ServerLevel level, List<Leftover> found) {
        CompoundTag now = level.getGameRules().createTag();
        for (String rule : now.getAllKeys()) {
            if (!now.getString(rule).equals(rules.getString(rule))) {
                found.add(new Leftover(
                        "game rule " + rule + ": " + now.getString(rule) + ", was " + rules.getString(rule),
                        () -> level.getGameRules().assignFrom(rulesCopy, server)));
            }
        }
    }

    private void freeze(boolean value) {
        server.tickRateManager().setFrozen(value);
        server.tickRateManager().tick(); // applies it
    }

    /** Also decides whether it is dark. The game only does that in its next tick. */
    static void setDayTime(ServerLevel level, long time) {
        level.setDayTime(time);
        level.updateSkyBrightness();
    }

    private static Weather weather(ServerLevel level) {
        ServerLevelData data = (ServerLevelData) level.getLevelData();
        // The getter would multiply the last one with the rain.
        Float thunderLevel = ObfuscationReflectionHelper.getPrivateValue(Level.class, level, "thunderLevel");
        return new Weather(
                data.getClearWeatherTime(),
                data.getRainTime(),
                data.getThunderTime(),
                data.isRaining(),
                data.isThundering(),
                level.getRainLevel(1f),
                Objects.requireNonNull(thunderLevel));
    }

    private static void setWeather(ServerLevel level, Weather weather) {
        level.setWeatherParameters(weather.clear, weather.rain, weather.raining, weather.thundering);
        ((ServerLevelData) level.getLevelData()).setThunderTime(weather.thunder);
        level.setRainLevel(weather.rainLevel);
        level.setThunderLevel(weather.thunderLevel);
    }

    // Settings

    private void addSettings(String name, Object setting) {
        if (setting instanceof ModConfigSpec.ConfigValue<?> value) {
            settings.put(name, value);
            settingValues.put(name, value.get());
        } else if (setting instanceof UnmodifiableConfig section) {
            section.entrySet().forEach(entry -> addSettings(name + " " + entry.getKey(), entry.getValue()));
        }
    }

    private <T> void findSetting(String name, ModConfigSpec.ConfigValue<T> setting, List<Leftover> found) {
        @SuppressWarnings("unchecked")
        T before = (T) settingValues.get(name);
        find("setting " + name, before, setting.get(), setting::set, found);
    }

    // Players and creatures

    private void findPlayers(List<Leftover> found) {
        for (ServerPlayer player : List.copyOf(server.getPlayerList().getPlayers())) {
            if (!entities.contains(player)) {
                found.add(new Leftover("player " + player.getGameProfile().getName(), () -> {
                    server.getPlayerList().remove(player);
                    // The game has just saved the player, and would load that for the next one with this name.
                    deleteNewFiles();
                }));
            }
        }
    }

    private void findEntities(ServerLevel level, List<Leftover> found) {
        for (Entity entity : level.getAllEntities()) {
            if (!entities.contains(entity) && !entity.isRemoved() && !(entity instanceof ServerPlayer)) {
                String name = entity instanceof ItemEntity item
                        ? "item " + item.getItem()
                        : entity.getType().toShortString();
                found.add(new Leftover(
                        name + " at " + entity.blockPosition().toShortString(),
                        entity::discard));
            }
        }
    }

    // Chunks

    private static Column column(LevelChunk chunk) {
        List<PalettedContainer<BlockState>> blocks = new ArrayList<>();
        List<PalettedContainer<Holder<Biome>>> biomes = new ArrayList<>();
        for (LevelChunkSection section : chunk.getSections()) {
            blocks.add(section.hasOnlyAir() ? null : section.getStates().copy());
            biomes.add(biomes(section).copy());
        }
        return new Column(blocks, biomes, updates(chunk));
    }

    /**
     * Blocks and fluids that will change soon, such as water that still flows. If the block is another one by then, the game
     * does nothing, so those do not count.
     */
    private static Map<String, BlockPos> updates(LevelChunk chunk) {
        Map<String, BlockPos> updates = new TreeMap<>();
        ((LevelChunkTicks<Fluid>) chunk.getFluidTicks())
                .getAll()
                .filter(tick -> chunk.getFluidState(tick.pos()).is(tick.type()))
                .forEach(tick -> updates.put(
                        BuiltInRegistries.FLUID.getKey(tick.type()) + " at " + tick.pos().toShortString(), tick.pos()));
        ((LevelChunkTicks<Block>) chunk.getBlockTicks())
                .getAll()
                .filter(tick -> chunk.getBlockState(tick.pos()).is(tick.type()))
                .forEach(tick -> updates.put(
                        BuiltInRegistries.BLOCK.getKey(tick.type()) + " at " + tick.pos().toShortString(), tick.pos()));
        return updates;
    }

    private static PalettedContainer<Holder<Biome>> biomes(LevelChunkSection section) {
        return (PalettedContainer<Holder<Biome>>) section.getBiomes();
    }

    private void findChunks(ServerLevel level, List<Leftover> found) {
        List<LevelChunk> all = loadedChunks(level);
        // Also those that were unloaded in the meantime. They still know what is in their files.
        Set<LevelChunk> loaded = Collections.newSetFromMap(new IdentityHashMap<>());
        loaded.addAll(all);
        chunks.keySet().stream()
                .filter(chunk -> chunk.getLevel() == level && !loaded.contains(chunk))
                .forEach(all::add);
        for (LevelChunk chunk : all) {
            Column before = chunks.get(chunk);
            for (int i = 0; i < chunk.getSectionsCount(); i++) {
                int bottom = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(i));
                // Nobody knows how a chunk was that the test has loaded, except that there was nothing in the sky.
                if (before != null || level.dimension() == Level.OVERWORLD && bottom >= LOWEST_SKY) {
                    findBlocks(level, chunk, i, bottom, before == null ? null : before.blocks.get(i), found);
                }
            }
            if (before != null) {
                findBiomes(level, chunk, before, found);
                findUpdates(level, chunk, before, found);
            }
        }
    }

    private static void findBlocks(
            ServerLevel level,
            LevelChunk chunk,
            int index,
            int bottom,
            PalettedContainer<BlockState> before,
            List<Leftover> found) {
        LevelChunkSection section = chunk.getSection(index);
        if (before == null && section.hasOnlyAir()) {
            return;
        }
        BlockState air = Blocks.AIR.defaultBlockState();
        for (int y = 0; y < 16; y++) {
            for (int z = 0; z < 16; z++) {
                for (int x = 0; x < 16; x++) {
                    BlockState now = section.getBlockState(x, y, z);
                    BlockState then = before == null ? air : before.get(x, y, z);
                    if (now != then) {
                        BlockPos pos = chunk.getPos().getBlockAt(x, bottom + y, z);
                        found.add(new Leftover(
                                now + " at " + pos.toShortString() + ", was " + then,
                                () -> level.setBlock(pos, then, BLOCK_FLAGS)));
                    }
                }
            }
        }
    }

    private static void findBiomes(ServerLevel level, LevelChunk chunk, Column before, List<Leftover> found) {
        for (int i = 0; i < chunk.getSectionsCount(); i++) {
            PalettedContainer<Holder<Biome>> now = biomes(chunk.getSection(i));
            PalettedContainer<Holder<Biome>> then = before.biomes.get(i);
            for (int place = 0; place < 64; place++) {
                Holder<Biome> is = now.get(place & 3, place >> 4, place >> 2 & 3);
                Holder<Biome> was = then.get(place & 3, place >> 4, place >> 2 & 3);
                if (is != was) {
                    found.add(new Leftover(
                            "biome " + is.getRegisteredName() + " in the chunk " + chunk.getPos() + ", was "
                                    + was.getRegisteredName(),
                            () -> chunk.fillBiomesFromNoise(
                                    (x, y, z, sampler) -> before.biomes
                                            .get(chunk.getSectionIndexFromSectionY(QuartPos.toSection(y)))
                                            .get(x & 3, y & 3, z & 3),
                                    level.getChunkSource().randomState().sampler())));
                    return; // once for each chunk is enough
                }
            }
        }
    }

    private static void findUpdates(ServerLevel level, LevelChunk chunk, Column before, List<Leftover> found) {
        Map<String, BlockPos> now = updates(chunk);
        now.keySet().removeAll(before.updates.keySet());
        if (!now.isEmpty()) {
            found.add(new Leftover("planned updates of " + now.keySet(), () -> now.values().forEach(pos -> {
                level.getFluidTicks().clearArea(new BoundingBox(pos));
                level.getBlockTicks().clearArea(new BoundingBox(pos));
            })));
        }
    }

    // Behind private fields

    private static Map<String, SavedData> savedData(ServerLevel level) {
        return Objects.requireNonNull(
                ObfuscationReflectionHelper.getPrivateValue(DimensionDataStorage.class, level.getDataStorage(), "cache"));
    }

    /** The game remembers files that do not exist. */
    private static Map<String, SavedData> withoutMissing(Map<String, SavedData> all) {
        Map<String, SavedData> existing = new HashMap<>(all);
        existing.values().removeIf(Objects::isNull);
        return existing;
    }

    private static Set<Object> listeners() {
        Map<Object, ?> all =
                ObfuscationReflectionHelper.getPrivateValue(EventBus.class, (EventBus) NeoForge.EVENT_BUS, "listeners");
        return Set.copyOf(Objects.requireNonNull(all).keySet());
    }

    /** Folders of tests, and everything about players. The game itself writes the rest at any time. */
    private static Set<Path> files(MinecraftServer server) {
        Set<Path> all = new TreeSet<>();
        addFiles(server, LevelResource.ROOT, all);
        all.removeIf(file -> !file.getFileName().toString().contains("raureif"));
        addFiles(server, LevelResource.PLAYER_DATA_DIR, all);
        addFiles(server, LevelResource.PLAYER_STATS_DIR, all);
        addFiles(server, LevelResource.PLAYER_ADVANCEMENTS_DIR, all);
        return all;
    }

    private static void addFiles(MinecraftServer server, LevelResource place, Set<Path> all) {
        Path folder = server.getWorldPath(place);
        if (Files.isDirectory(folder)) {
            try (Stream<Path> files = Files.list(folder)) {
                files.forEach(all::add);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
    }
}
