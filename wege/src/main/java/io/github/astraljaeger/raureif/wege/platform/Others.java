package io.github.astraljaeger.raureif.wege.platform;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;

/** Everything else that is built around a chunk. A remain leaves room for it, no matter which of both is placed first. */
final class Others {
    private static final int DISTANCE = 2;

    /** How far away the game lets a chunk look for the beginning of a structure while it is made. */
    private static final int REACH = 8;

    private final List<BoundingBox> boxes = new ArrayList<>();

    /**
     * Also looks at the neighbours, because a part of a bridge must be left out by both chunks or by none.
     *
     * @param box of the remain
     */
    Others(WorldGenLevel level, StructureManager structures, ChunkPos center, BoundingBox box) {
        BoundingBox near = box.inflatedBy(DISTANCE);
        ChunkPos.rangeClosed(center, 1).forEach(chunk -> level.getChunk(chunk.x, chunk.z, ChunkStatus.STRUCTURE_REFERENCES)
                .getAllReferences()
                .forEach((structure, starts) -> {
                    if (structure instanceof RemainStructure) {
                        return;
                    }
                    for (long reference : starts) {
                        ChunkPos start = new ChunkPos(reference);
                        // One that begins 9 chunks away and still comes here would be larger than the game allows.
                        if (start.getChessboardDistance(center) <= REACH) {
                            StructureStart found = level.getChunk(start.x, start.z, ChunkStatus.STRUCTURE_STARTS)
                                    .getStartForStructure(structure);
                            if (found != null && found.isValid()) {
                                add(found, near);
                            }
                        }
                    }
                }));
    }

    private void add(StructureStart start, BoundingBox near) {
        for (StructurePiece piece : start.getPieces()) {
            if (piece.getBoundingBox().intersects(near)) {
                boxes.add(piece.getBoundingBox().inflatedBy(DISTANCE));
            }
        }
    }

    boolean isAt(BoundingBox part) {
        for (BoundingBox box : boxes) {
            if (box.intersects(part)) {
                return true;
            }
        }
        return false;
    }
}
