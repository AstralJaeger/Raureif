package io.github.astraljaeger.raureif.dunst.platform;


import io.github.astraljaeger.raureif.dunst.api.AirApi;
import io.github.astraljaeger.raureif.dunst.api.AirQuality;
import io.github.astraljaeger.raureif.dunst.api.EmissionFilter;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jetbrains.annotations.Nullable;

/** Loaded by {@link AirApi#get()} through the service file. */
public final class AirApiImpl implements AirApi {
    @Override
    public boolean isActive() {
        return AirRules.INSTANCE.isOn();
    }

    @Override
    @Nullable
    public AirQuality quality(ServerLevel level, ChunkPos chunk) {
        LevelChunk loaded = AirRules.chunk(level, chunk.x, chunk.z);
        return loaded == null ? null : AirRules.quality(AirRules.INSTANCE.stage(level, loaded));
    }

    @Override
    public float smoke(ServerLevel level, ChunkPos chunk) {
        LevelChunk loaded = AirRules.chunk(level, chunk.x, chunk.z);
        return loaded == null ? Float.NaN : (float) AirRules.INSTANCE.smoke(level, loaded);
    }

    @Override
    public boolean isInAcidRain(ServerLevel level, BlockPos pos) {
        LevelChunk loaded = AirRules.chunk(level, pos.getX() >> 4, pos.getZ() >> 4);
        return loaded != null && AcidRain.INSTANCE.falls(level, loaded, pos);
    }

    @Override
    public boolean emit(ServerLevel level, BlockPos source, float smoke) {
        if (!(smoke >= 0 && smoke < Float.POSITIVE_INFINITY)) {
            throw new IllegalArgumentException("smoke must be a number that is not below 0: " + smoke);
        }
        LevelChunk loaded = AirRules.chunk(level, source.getX() >> 4, source.getZ() >> 4);
        if (loaded == null || !AirRules.INSTANCE.isOn() || !AirRules.hasAir(level)) {
            return false;
        }
        double left = AirRules.INSTANCE.filters.apply(level, source, smoke) * DunstConfig.AMOUNT.getAsDouble();
        if (left <= 0) {
            return false;
        }
        AirRules.INSTANCE.add(level, loaded, left);
        return true;
    }

    @Override
    public void registerFilter(ResourceLocation id, EmissionFilter filter) {
        AirRules.INSTANCE.filters.register(id, filter);
    }
}
