package io.github.astraljaeger.raureif.wege.platform;

import io.github.astraljaeger.raureif.wege.domain.BridgeShape;
import io.github.astraljaeger.raureif.wege.domain.PathShape;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import org.jetbrains.annotations.Nullable;

/** Decides once what is left of a road in some place, or that there is nothing. Only asks the noises, never a chunk. */
final class Planner {
    /** How far away from the middle of the chunk a river can be. */
    private static final int RIVER_REACH = 64;

    private static final int RIVER_STEP = 16;
    private static final int MOST_OTHERS = 8;

    /** While they are made, chunks only see structures that begin at most this many chunks away. */
    private static final int FARTHEST_CHUNK = 8;

    private static final int BANK_STEP = 8;

    /** How much one bank can be higher than the other, and the bridge higher than a bank. */
    private static final int MOST_CLIMB = 4;

    private static final int DEEPEST = 16;
    private static final int SHORTEST_PATH = 16;
    private static final int LONGEST_PATH = 48;
    private static final int PATH_TRIES = 3;

    /** Closer to a village, it would be odd to find a remain, and could be in the way. */
    static final int NEAREST_VILLAGE = 128;

    /** Of all remains that have a village in range. */
    static final float SIGNS = 0.55f;

    static final int SIGN_RANGE = 1_500;

    private static final TagKey<Biome> SANDSTONE =
            TagKey.create(Registries.BIOME, ResourceLocation.fromNamespaceAndPath(WegeMod.ID, "sandstone_remains"));

    private final Structure.GenerationContext context;
    private final RandomSource random;
    private final Ground ground;
    private final int middleX;
    private final int middleZ;

    Planner(Structure.GenerationContext context) {
        this.context = context;
        random = context.random();
        ground = new Ground(context);
        middleX = context.chunkPos().getMiddleBlockX();
        middleZ = context.chunkPos().getMiddleBlockZ();
    }

    Ground ground() {
        return ground;
    }

    @Nullable
    RemainPiece plan() {
        long seed = random.nextLong();
        boolean wantsSign = random.nextFloat() < SIGNS;
        RemainPiece piece = bridge(seed);
        if (piece == null) {
            piece = path(seed);
        }
        if (piece == null) {
            return null;
        }
        Villages villages = Villages.of(context);
        int x = piece.middle().getX();
        int z = piece.middle().getZ();
        if (villages.couldBeWithin(context, x, z, NEAREST_VILLAGE)) {
            return null;
        }
        if (wantsSign && WegeConfig.SIGNS.getAsBoolean()) {
            Villages.Village village = villages.nearest(context, x, z, SIGN_RANGE);
            if (village != null) {
                piece.addSign(village);
            }
        }
        return piece;
    }

    @Nullable
    private RemainPiece bridge(long seed) {
        int others = 0;
        for (int ring = 0; ring <= RIVER_REACH / RIVER_STEP; ring++) {
            for (int i = -ring; i <= ring; i++) {
                for (int j = -ring; j <= ring; j += Math.abs(i) == ring ? 1 : 2 * ring) {
                    int x = middleX + i * RIVER_STEP;
                    int z = middleZ + j * RIVER_STEP;
                    if (ground.couldBeWater(x, z)) {
                        if (!isRiver(x, z)) {
                            // Close to a sea, there is nothing but water.
                            if (++others >= MOST_OTHERS) {
                                return null;
                            }
                            continue;
                        }
                        // Only one try, because the next place is mostly in the same river.
                        return crossing(seed, x, z);
                    }
                }
            }
        }
        return null;
    }

    private boolean isRiver(int x, int z) {
        return ground.biome(x, z).is(BiomeTags.IS_RIVER)
                && !ground.isDry(x, z)
                && ground.isStone(x, ground.sea() - DEEPEST, z);
    }

    /** Across the river, and not along it: in the direction in which it is narrower. */
    @Nullable
    private RemainPiece crossing(long seed, int x, int z) {
        Water alongX = water(x, z, Direction.Axis.X, BridgeShape.WIDEST);
        Water alongZ = water(x, z, Direction.Axis.Z, alongX == null ? BridgeShape.WIDEST : alongX.width() - 1);
        Water narrower = alongZ != null ? alongZ : alongX;
        return narrower == null || narrower.width() < BridgeShape.NARROWEST ? null : bridge(seed, x, z, narrower);
    }

    /** @param before how many blocks away the first dry one is, on the side with the smaller coordinates */
    private record Water(Direction.Axis axis, int before, int after) {
        int width() {
            return before + after - 1;
        }
    }

    /** @return null if it is wider than that */
    @Nullable
    private Water water(int x, int z, Direction.Axis axis, int widest) {
        int before = toBank(x, z, axis, -1, widest);
        int after = before == 0 ? 0 : toBank(x, z, axis, 1, widest);
        Water water = new Water(axis, before, after);
        return after == 0 || water.width() > widest ? null : water;
    }

    @Nullable
    private RemainPiece bridge(long seed, int x, int z, Water water) {
        Direction.Axis axis = water.axis;
        int width = water.width();
        int along = axis == Direction.Axis.X ? x : z;
        int across = axis == Direction.Axis.X ? z : x;
        int from = along - water.before + 1;
        int near = axis == Direction.Axis.X ? ground.top(from - 3, across) : ground.top(across, from - 3);
        int far = axis == Direction.Axis.X ? ground.top(from + width + 2, across) : ground.top(across, from + width + 2);
        int deck = Math.max(ground.sea() + 1, Math.max(near, far));
        if (Math.min(near, far) < ground.sea() - 1 || deck - Math.min(near, far) > MOST_CLIMB) {
            return null;
        }
        RemainPiece bridge = new BridgePiece(
                new BridgeShape(seed, width),
                axis,
                from,
                across,
                deck,
                6 + random.nextInt(8),
                6 + random.nextInt(8),
                ground.sea() - DEEPEST - 6,
                isSandy(x, z));
        BoundingBox box = bridge.getBoundingBox();
        ChunkPos start = context.chunkPos();
        return start.getChessboardDistance(new ChunkPos(box.minX() >> 4, box.minZ() >> 4)) <= FARTHEST_CHUNK
                        && start.getChessboardDistance(new ChunkPos(box.maxX() >> 4, box.maxZ() >> 4)) <= FARTHEST_CHUNK
                ? bridge
                : null;
    }

    /** @return how many blocks away the first dry one is, or 0 if there is none that is close enough */
    private int toBank(int x, int z, Direction.Axis axis, int side, int farthest) {
        int water = 0;
        int bank = BANK_STEP;
        while (!isDry(x, z, axis, side * bank)) {
            water = bank;
            bank += BANK_STEP;
            if (bank >= farthest + BANK_STEP || ground.isTired()) {
                return 0;
            }
        }
        while (bank - water > 1) {
            int middle = (water + bank) / 2;
            if (isDry(x, z, axis, side * middle)) {
                bank = middle;
            } else {
                water = middle;
            }
        }
        return bank;
    }

    private boolean isDry(int x, int z, Direction.Axis axis, int away) {
        return axis == Direction.Axis.X ? ground.isDry(x + away, z) : ground.isDry(x, z + away);
    }

    @Nullable
    private RemainPiece path(long seed) {
        int top = ground.top(middleX, middleZ);
        if (!isAboveWater(top)) {
            return null;
        }
        for (int i = 0; i < PATH_TRIES && !ground.isTired(); i++) {
            double angle = random.nextDouble() * 2 * Math.PI;
            int length = SHORTEST_PATH + random.nextInt((LONGEST_PATH - SHORTEST_PATH) / (i + 1) + 1);
            PathShape shape = new PathShape(seed, middleX, middleZ, Math.cos(angle), Math.sin(angle), length);
            RemainPiece path = path(shape, top);
            if (path != null) {
                return path;
            }
        }
        return null;
    }

    @Nullable
    private RemainPiece path(PathShape shape, int top) {
        int lowest = top;
        int highest = top;
        int last = top;
        for (int along = 8; along < shape.length() + 8; along += 8) {
            int part = Math.min(along, shape.length());
            Integer next = ground.topNear(shape.x() + (int) (shape.dx() * part), shape.z() + (int) (shape.dz() * part), last);
            if (next == null || !isAboveWater(next)) {
                return null;
            }
            lowest = Math.min(lowest, next);
            highest = Math.max(highest, next);
            last = next;
        }
        return new PathPiece(shape, lowest - 6, highest + 6, isSandy(shape.x(), shape.z()));
    }

    /** Not a beach either. */
    private boolean isAboveWater(int top) {
        return top >= ground.sea();
    }

    private boolean isSandy(int x, int z) {
        return ground.biome(x, z).is(SANDSTONE);
    }
}
