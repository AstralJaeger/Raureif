package io.github.astraljaeger.raureif.wege.platform;

import com.mojang.serialization.MapCodec;
import java.util.Optional;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;

/** A remain of an ancient road. The game decides where to try it, by the structure set, and {@link Planner} what it is. */
final class RemainStructure extends Structure {
    static final MapCodec<RemainStructure> CODEC = simpleCodec(RemainStructure::new);
    static final StructureType<RemainStructure> TYPE = () -> CODEC;

    private RemainStructure(StructureSettings settings) {
        super(settings);
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        // Others, such as that of flat worlds, have no noises to ask.
        if (!WegeConfig.REMAINS.getAsBoolean() || !(context.chunkGenerator() instanceof NoiseBasedChunkGenerator)) {
            return Optional.empty();
        }
        RemainPiece piece = new Planner(context).plan();
        return piece == null
                ? Optional.empty()
                : Optional.of(new GenerationStub(piece.middle(), pieces -> pieces.addPiece(piece)));
    }

    @Override
    public StructureType<?> type() {
        return TYPE;
    }
}
