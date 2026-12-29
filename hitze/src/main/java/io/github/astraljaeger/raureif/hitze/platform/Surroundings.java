package io.github.astraljaeger.raureif.hitze.platform;

import io.github.astraljaeger.raureif.hitze.api.ComfortRange;
import io.github.astraljaeger.raureif.hitze.api.ComfortRangeEvent;
import io.github.astraljaeger.raureif.hitze.domain.Comfort;
import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.NeoForge;

/** Works out how warm it is for a player or an animal. The only place that knows what makes a difference. */
final class Surroundings {
    private static final ComfortRange WITHOUT_GEAR = new ComfortRange(Comfort.COLDEST, Comfort.HOTTEST);

    private final ClimateApi climate;

    Surroundings(ClimateApi climate) {
        this.climate = climate;
    }

    /** The only place that decides which temperatures a player can stand. Asks other mods too. */
    static ComfortRange comfortRange(ServerPlayer player) {
        if (!Exposures.INSTANCE.isOn()) {
            return WITHOUT_GEAR;
        }
        ComfortRangeEvent event = new ComfortRangeEvent(player);
        List<ItemStack> armor = player.getInventory().armor;
        for (int i = 0; i < armor.size(); i++) {
            ItemStack stack = armor.get(i);
            if (!stack.isEmpty()) {
                add(event, Protection.of(stack));
                add(event, Protection.ofLining(stack));
            }
        }
        NeoForge.EVENT_BUS.post(event);
        return new ComfortRange(Comfort.coldest(event.coldProtection()), Comfort.hottest(event.heatProtection()));
    }

    private static void add(ComfortRangeEvent event, Protection protection) {
        event.addColdProtection(protection.cold());
        event.addHeatProtection(protection.heat());
    }

    float discomfort(ServerPlayer player) {
        return discomfort(player, comfortRange(player));
    }

    /** Degrees outside of the comfort range, below 0 if it is too cold. */
    float discomfort(ServerPlayer player, ComfortRange range) {
        ServerLevel level = player.serverLevel();
        BlockPos pos = player.blockPosition();
        float outside = climate.temperature(level, pos);
        float discomfort =
                discomfort(level, pos, outside, hasRoof(level, pos), range, player.isOnFire());
        return discomfort > 0 && isCooled(player) ? 0f : discomfort;
    }

    /**
     * Whether a place is comfortable for animals. Mild weather is not enough: without a roof, they are as in the normal game.
     * It counts the temperature by day, as for crops, so nothing changes at night.
     */
    boolean isComfortable(ServerLevel level, BlockPos pos, ComfortRange range) {
        return hasRoof(level, pos) && animalDiscomfort(level, pos, range) == 0;
    }

    /** The same, with the reason. */
    AnimalPlace animalPlace(ServerLevel level, BlockPos pos, ComfortRange range) {
        if (!roofsHelp(level)) {
            return AnimalPlace.AS_USUAL;
        }
        float discomfort = animalDiscomfort(level, pos, range);
        if (discomfort > 0) {
            return AnimalPlace.TOO_HOT;
        }
        boolean roof = hasRoof(level, pos);
        if (discomfort < 0) {
            return roof ? AnimalPlace.NEEDS_HEAT : AnimalPlace.NEEDS_ROOF_AND_HEAT;
        }
        return roof ? AnimalPlace.COMFORTABLE : AnimalPlace.NEEDS_ROOF;
    }

    /** As if there were a roof, because nothing else matters without one. */
    private float animalDiscomfort(ServerLevel level, BlockPos pos, ComfortRange range) {
        return discomfort(level, pos, climate.dayTemperature(level, pos), true, range, false);
    }

    /**
     * What roof, heat sources and range mean, the same for players and animals. The search for a heat source is by far the
     * slowest part, so it only takes place if it is too cold without one. A heat source never makes it too hot, because
     * nobody has to go closer than they like.
     */
    private float discomfort(
            ServerLevel level, BlockPos pos, float outside, boolean roof, ComfortRange range, boolean burning) {
        float felt = Comfort.felt(outside, roof, pos.getY());
        float discomfort = Comfort.discomfort(felt, range.coldest(), range.hottest());
        if (discomfort < 0 && isHeated(level, pos, burning)) {
            float heated = Math.min(Comfort.nearHeat(felt), range.hottest());
            return Comfort.discomfort(heated, range.coldest(), range.hottest());
        }
        return discomfort;
    }

    /** Without heat sources and water. */
    float felt(ServerLevel level, BlockPos pos, float outside) {
        return Comfort.felt(outside, hasRoof(level, pos), pos.getY());
    }

    boolean hasRoof(ServerLevel level, BlockPos pos) {
        return roofsHelp(level) && climate.isSheltered(level, pos);
    }

    /** Everything counts as sheltered below a ceiling like that of the Nether, which has the same climate everywhere. */
    boolean roofsHelp(ServerLevel level) {
        return climate.hasSeasons(level) || !level.dimensionType().hasCeiling();
    }

    boolean isHeated(ServerPlayer player, BlockPos pos) {
        return isHeated(player.serverLevel(), pos, player.isOnFire());
    }

    private boolean isHeated(ServerLevel level, BlockPos pos, boolean burning) {
        return burning || climate.hasHeatSourceNearby(level, pos, Comfort.HEAT_RADIUS);
    }

    static boolean isCooled(ServerPlayer player) {
        return player.isInWater() || player.hasEffect(MobEffects.FIRE_RESISTANCE);
    }
}
