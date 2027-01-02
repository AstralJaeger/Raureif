package io.github.astraljaeger.raureif.hitze.platform;

import io.github.astraljaeger.raureif.hitze.api.SurroundingsEvent;
import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.common.NeoForge;
import org.jetbrains.annotations.Nullable;

/**
 * Where somebody is right now: roof and heat from blocks of the world, or from other mods, which know about trains and the
 * like. Both are only looked up when needed, and other mods are asked at most once. Only for one look, never keep it.
 */
final class Place {
    private final ClimateApi climate;
    private final ServerLevel level;
    private final BlockPos pos;

    @Nullable
    private final LivingEntity entity;

    @Nullable
    private SurroundingsEvent others;

    /** @param entity null for a place where nobody is, so only blocks count */
    Place(ClimateApi climate, ServerLevel level, BlockPos pos, @Nullable LivingEntity entity) {
        this.climate = climate;
        this.level = level;
        this.pos = pos;
        this.entity = entity;
    }

    ServerLevel level() {
        return level;
    }

    BlockPos pos() {
        return pos;
    }

    /** Whether there is a roof that makes a difference. */
    boolean hasRoof() {
        return roofsHelp() && isSheltered();
    }

    /** Whether anything is above, also the ceiling of the Nether. */
    boolean isSheltered() {
        return climate.isSheltered(level, pos) || entity != null && others().hasRoof();
    }

    /** Everything counts as sheltered below a ceiling like that of the Nether, which has the same climate everywhere. */
    boolean roofsHelp() {
        return climate.hasSeasons(level) || !level.dimensionType().hasCeiling();
    }

    /** Whether something hot is near. The search in the world is by far the slowest part, so it comes last. */
    boolean isHeated() {
        return entity != null && others().hasHeatSource() || climate.isWarmed(level, pos);
    }

    /** How warm it is at least because of something hot, or negative infinity. */
    float warmth() {
        return entity != null && others().hasHeatSource() ? Float.POSITIVE_INFINITY : climate.warmth(level, pos);
    }

    /** How warm it is at most because of a device that cools, or positive infinity. */
    float coolness() {
        return climate.coolness(level, pos);
    }

    private SurroundingsEvent others() {
        if (others == null) {
            others = NeoForge.EVENT_BUS.post(new SurroundingsEvent(entity));
        }
        return others;
    }
}
