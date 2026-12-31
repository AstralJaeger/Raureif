package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.wetter.domain.FrostRedraw;
import io.github.astraljaeger.raureif.wetter.domain.HoarFrost;
import java.util.function.LongConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

/** Hoarfrost on leaves. No block changes, and the server knows nothing about it. {@link FrostedLeaves} draws it. */
final class HoarFrostOnScreen {
    private static final HoarFrost FROST = new HoarFrost();
    private static final FrostRedraw REDRAW = new FrostRedraw();

    /** Read by the threads that draw chunks. NaN for no frost at all. */
    private static volatile float shift = Float.NaN;

    /** The last place that a thread has asked for. Leaves are close together, so it is mostly the same one again. */
    private static final ThreadLocal<LastPlace> LAST = ThreadLocal.withInitial(LastPlace::new);

    private static final class LastPlace {
        private int x;
        private int band;
        private int z;
        private float shift = Float.NaN;
        private int world;
        private int step;
    }

    /** So that nobody uses a place of the last world. */
    private static volatile int world;

    private HoarFrostOnScreen() {}

    /** In a new world or dimension. */
    static void clear() {
        world++;
        FROST.forget();
        REDRAW.clear();
        shift = Float.NaN;
    }

    static void tick(Minecraft minecraft, ClientLevel level, BlockPos player) {
        if (!FrostedLeaves.areThere()) {
            return;
        }
        // In a blizzard, a player in a desert does not feel the cold that there is behind its border.
        FROST.tick(
                WetterClientConfig.HOARFROST.getAsBoolean()
                        ? ClimateApi.get().clientGeneralOffset(level) + ClientSnow.coldElsewhere()
                        : Float.NaN);
        REDRAW.tick(
                SectionPos.blockToSectionCoord(player.getX()),
                SectionPos.blockToSectionCoord(player.getZ()),
                minecraft.options.getEffectiveRenderDistance(),
                FROST.shift(),
                new Leaves(level, minecraft.levelRenderer),
                !minecraft.levelRenderer.hasRenderedAllSections(),
                section -> minecraft.levelRenderer.setSectionDirty(
                        SectionPos.x(section), SectionPos.y(section), SectionPos.z(section)));
        shift = REDRAW.shown();
    }

    /** For any thread. */
    static int step(ClientLevel level, BlockPos pos) {
        float current = shift;
        if (Float.isNaN(current)) {
            return 0;
        }
        LastPlace last = LAST.get();
        int x = pos.getX() >> 2;
        int band = Math.floorDiv(pos.getY(), HoarFrost.BAND);
        int z = pos.getZ() >> 2;
        if (last.world != world || last.shift != current || last.x != x || last.band != band || last.z != z) {
            last.x = x;
            last.band = band;
            last.z = z;
            last.shift = current;
            last.world = world;
            last.step = step(level, level.getNoiseBiome(x, band * HoarFrost.BAND >> 2, z), band, current);
        }
        return last.step;
    }

    private static int step(ClientLevel level, Holder<Biome> biome, int band, float shift) {
        // Where nothing ever falls, the air is too dry.
        return biome.value().hasPrecipitation()
                ? HoarFrost.step(
                        ClimateApi.get().clientBaseTemperature(level, biome, band * HoarFrost.BAND + HoarFrost.BAND / 2), shift)
                : 0;
    }

    private record Leaves(ClientLevel level, LevelRenderer renderer) implements FrostRedraw.Land {
        @Override
        public void leaves(int chunkX, int chunkZ, LongConsumer sections) {
            LevelChunk chunk = level.getChunkSource().getChunk(chunkX, chunkZ, false);
            if (chunk == null) {
                return;
            }
            for (int i = 0; i < chunk.getSectionsCount(); i++) {
                LevelChunkSection section = chunk.getSection(i);
                if (!section.hasOnlyAir() && section.maybeHas(state -> state.getBlock() instanceof LeavesBlock)) {
                    sections.accept(SectionPos.asLong(chunkX, chunk.getSectionYFromSectionIndex(i), chunkZ));
                }
            }
        }

        @Override
        public boolean isDrawn(long section) {
            return renderer.isSectionCompiled(SectionPos.of(section).origin());
        }

        @Override
        public int look(long section, float shift) {
            LevelChunk chunk = level.getChunkSource().getChunk(SectionPos.x(section), SectionPos.z(section), false);
            if (chunk == null) {
                return 0;
            }
            int y = SectionPos.y(section);
            int[] look = {1};
            // Mostly a single biome. A second one is there twice if it is in both halves, which does no harm.
            chunk.getSection(chunk.getSectionIndexFromSectionY(y)).getBiomes().getAll(biome -> {
                int band = y * SectionPos.SECTION_SIZE / HoarFrost.BAND;
                look[0] = look[0] * 9 + step(level, biome, band, shift) * 3 + step(level, biome, band + 1, shift);
            });
            return look[0];
        }
    }
}
