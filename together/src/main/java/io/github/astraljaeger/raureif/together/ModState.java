package io.github.astraljaeger.raureif.together;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * What a mod keeps in memory and in the world, for the run with all mods. Each mod has one such class beside its tests, with
 * a constructor without parameters. {@link TestWorld} finds it by itself and uses it around each test.
 */
public interface ModState {
    /** The ID of the mod. */
    String mod();

    /** Makes it as in a new world: clocks, conditions, chunk data, and everything that only tests can switch. */
    void reset(MinecraftServer server);

    /** Says how it is now. A test must leave behind what it has found. */
    void describe(MinecraftServer server, Report report);

    /**
     * Changes everything that {@link #describe} names, as a careless test would. A test uses it to prove that all of it is
     * found, and that {@link #reset} brings it back.
     *
     * @param chunk loaded, and nobody else needs it
     */
    void disturb(ServerLevel level, LevelChunk chunk);

    interface Report {
        /** Something that only changes on purpose. */
        void add(String name, Object value);

        /**
         * Something that also changes by itself while a test of another mod lets time pass, such as a drought during a
         * heatwave of Wetter. That test cannot know about it, so only tests of the own mod have to put it back.
         */
        void addForOwnTests(String name, Object value);
    }
}
