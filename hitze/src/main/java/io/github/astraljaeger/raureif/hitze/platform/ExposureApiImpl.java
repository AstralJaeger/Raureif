package io.github.astraljaeger.raureif.hitze.platform;

import io.github.astraljaeger.raureif.hitze.api.ComfortRange;
import io.github.astraljaeger.raureif.hitze.api.ExposureApi;
import io.github.astraljaeger.raureif.hitze.api.ExposureStage;
import io.github.astraljaeger.raureif.hitze.domain.PlayerExposure;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

/** Loaded by {@link ExposureApi#get()} through the service file. */
public final class ExposureApiImpl implements ExposureApi {
    @Override
    public float exposure(ServerPlayer player) {
        PlayerExposure exposure = find(player);
        return exposure == null ? 0f : exposure.value();
    }

    @Override
    public ExposureStage stage(ServerPlayer player) {
        PlayerExposure exposure = find(player);
        return exposure == null ? ExposureStage.COMFORTABLE : Exposures.publicStage(exposure.stage());
    }

    @Override
    public ComfortRange comfortRange(ServerPlayer player) {
        return Surroundings.comfortRange(player);
    }

    @Override
    public int clientExposure() {
        return ClientExposure.current().value();
    }

    /** Null if heat and cold do not matter, also if there is still something in the saved data. */
    @Nullable
    private static PlayerExposure find(ServerPlayer player) {
        return Exposures.INSTANCE.affects(player) ? player.getExistingDataOrNull(ExposureData.TYPE) : null;
    }
}
