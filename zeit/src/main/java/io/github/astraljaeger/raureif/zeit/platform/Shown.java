package io.github.astraljaeger.raureif.zeit.platform;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * Particles that only one player sees for some seconds: blocks that will age some day, or the area that honeycomb protects. Each
 * player has one of them at a time, with a limited number of particles. So nobody can flood the server or others with them.
 */
final class Shown {
    static final Shown INSTANCE = new Shown();

    /** Not only another colour, but also another shape, for those who cannot tell green from orange. */
    static final ParticleOptions MOSSY = ParticleTypes.HAPPY_VILLAGER;

    static final ParticleOptions CRACKED = dust(1f, 0.55f, 0.1f);
    static final ParticleOptions PROTECTED = dust(1f, 0.85f, 0.35f);

    /** Blocks that the preview looks at, in each direction. */
    static final int RADIUS = 16;

    /** Of all blocks that will age, the nearest ones are shown. */
    static final int MOST = 128;

    static final int PREVIEW_TICKS = 200;
    static final int AREA_TICKS = 80;

    /** Dust disappears after about this time. */
    static final int INTERVAL = 10;

    private static final double IN_FRONT = 0.6;
    private static final int EDGE_STEP = 2;

    private final Map<UUID, Picture> pictures = new HashMap<>();

    /** The tick from which a player may ask for the next preview, whatever is shown until then. */
    private final Map<UUID, Integer> waiting = new HashMap<>();

    /** The tick of the last search. There is only one in each tick, for all players together. */
    private int searchedAt = -1;

    record Dot(ParticleOptions particle, Vec3 pos) {}

    record Picture(ServerLevel level, List<Dot> dots, int end) {}

    private Shown() {}

    private static DustParticleOptions dust(float red, float green, float blue) {
        return new DustParticleOptions(new Vector3f(red, green, blue), 1.5f);
    }

    /** What the preview has found, also if it does not show all of it. */
    record Preview(int mossy, int cracked, boolean isComplete) {}

    /** Whether this player may not ask for another preview yet. */
    boolean isBusy(ServerPlayer player) {
        int now = player.server.getTickCount();
        return searchedAt == now || now < waiting.getOrDefault(player.getUUID(), now);
    }

    /** Blocks around a player that will age if everything stays as it is. Never loads a chunk. */
    Preview preview(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        searchedAt = player.server.getTickCount();
        waiting.put(player.getUUID(), searchedAt + PREVIEW_TICKS);
        Vec3 eye = player.getEyePosition();
        List<Dot> dots = new ArrayList<>();
        int[] found = new int[2];
        AgingRules.Kept kept = AgingRules.INSTANCE.keptIn(level, player.blockPosition(), RADIUS);
        AgingCommand.forEachAging(level, player.blockPosition(), RADIUS, (pos, state, forms, plan) -> {
            if (!kept.isKept(pos, state)) {
                found[plan.kind().ordinal()]++;
                Vec3 middle = Vec3.atCenterOf(pos);
                dots.add(new Dot(
                        plan.kind() == AgingKind.MOSSY ? MOSSY : CRACKED,
                        middle.add(Vec3.atLowerCornerOf(plan.outside().subtract(pos)).scale(IN_FRONT))));
            }
        });
        dots.sort(Comparator.comparingDouble(dot -> dot.pos().distanceToSqr(eye)));
        boolean isComplete = dots.size() <= MOST;
        show(player, isComplete ? dots : List.copyOf(dots.subList(0, MOST)), PREVIEW_TICKS);
        return new Preview(found[0], found[1], isComplete);
    }

    /** The edges of the cube around honeycomb. */
    void area(ServerPlayer player, BlockPos middle) {
        double low = -Honeycombs.RADIUS;
        double high = Honeycombs.RADIUS + 1;
        List<Dot> dots = new ArrayList<>();
        for (double along = low; along <= high; along += EDGE_STEP) {
            for (double one : new double[] {low, high}) {
                for (double other : new double[] {low, high}) {
                    dots.add(new Dot(PROTECTED, Vec3.atLowerCornerOf(middle).add(along, one, other)));
                    dots.add(new Dot(PROTECTED, Vec3.atLowerCornerOf(middle).add(one, along, other)));
                    dots.add(new Dot(PROTECTED, Vec3.atLowerCornerOf(middle).add(one, other, along)));
                }
            }
        }
        show(player, dots, AREA_TICKS);
    }

    private void show(ServerPlayer player, List<Dot> dots, int ticks) {
        Picture before = pictures.get(player.getUUID());
        int now = player.server.getTickCount();
        Picture picture = new Picture(player.serverLevel(), dots, now + ticks);
        pictures.put(player.getUUID(), picture);
        // Not at once if there is one already, so that many clicks do not send more than one.
        if (before == null) {
            send(player, picture);
        }
    }

    void tick(MinecraftServer server) {
        int now = server.getTickCount();
        waiting.values().removeIf(end -> now >= end);
        for (Iterator<Map.Entry<UUID, Picture>> all = pictures.entrySet().iterator(); all.hasNext(); ) {
            Map.Entry<UUID, Picture> entry = all.next();
            Picture picture = entry.getValue();
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            if (player == null || player.serverLevel() != picture.level() || now >= picture.end()) {
                all.remove();
            } else if (now % INTERVAL == 0) {
                send(player, picture);
            }
        }
    }

    private static void send(ServerPlayer player, Picture picture) {
        for (Dot dot : picture.dots()) {
            // Also for players who have turned particles down, because they have asked for it.
            picture.level().sendParticles(player, dot.particle(), true, dot.pos().x, dot.pos().y, dot.pos().z, 1, 0, 0, 0, 0);
        }
    }

    void forget() {
        pictures.clear();
        waiting.clear();
        searchedAt = -1;
    }

    boolean isEmpty() {
        return pictures.isEmpty() && waiting.isEmpty();
    }
}
