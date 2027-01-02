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
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.NeoForge;

/** Works out how warm it is for a player or an animal. The only place that knows what makes a difference. */
final class Surroundings {
    private static final ComfortRange WITHOUT_GEAR = new ComfortRange(Comfort.COLDEST, Comfort.HOTTEST);

    /** Blocks from the feet of somebody who sits up to the seat. */
    private static final double SITTING = 0.5;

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
        Place place = at(player);
        float discomfort =
                discomfort(place, climate.temperature(place.level(), place.pos()), place.hasRoof(), range, player.isOnFire());
        return discomfort > 0 && isSafeFromHeat(player) ? 0f : discomfort;
    }

    /** Where a player or an animal is, also with what other mods know. */
    Place at(LivingEntity entity) {
        // The feet of somebody who sits can be in the block below the seat. Then the seat itself would be a roof.
        BlockPos pos = entity.isPassenger()
                ? BlockPos.containing(entity.getX(), entity.getY() + SITTING, entity.getZ())
                : entity.blockPosition();
        return new Place(climate, (ServerLevel) entity.level(), pos, entity);
    }

    /** Only with the blocks of the world. */
    Place at(ServerLevel level, BlockPos pos) {
        return new Place(climate, level, pos, null);
    }

    /**
     * Whether a place is comfortable for animals. Mild weather is not enough: without a roof, they are as in the normal game.
     * It counts the temperature by day, as for crops, so nothing changes at night.
     */
    boolean isComfortable(Place place, ComfortRange range) {
        return place.hasRoof() && animalDiscomfort(place, range) == 0;
    }

    /** The same, with the reason. */
    AnimalPlace animalPlace(Place place, ComfortRange range) {
        if (!place.roofsHelp()) {
            return AnimalPlace.AS_USUAL;
        }
        float discomfort = animalDiscomfort(place, range);
        if (discomfort > 0) {
            return AnimalPlace.TOO_HOT;
        }
        boolean roof = place.hasRoof();
        if (discomfort < 0) {
            return roof ? AnimalPlace.NEEDS_HEAT : AnimalPlace.NEEDS_ROOF_AND_HEAT;
        }
        return roof ? AnimalPlace.COMFORTABLE : AnimalPlace.NEEDS_ROOF;
    }

    /** As if there were a roof, because nothing else matters without one. */
    private float animalDiscomfort(Place place, ComfortRange range) {
        return discomfort(place, climate.dayTemperature(place.level(), place.pos()), true, range, false);
    }

    /**
     * What roof, heat sources and range mean, the same for players and animals. The search for a heat source only takes place
     * if it is too cold without one. A heat source never makes it too hot, because nobody has to go closer than they like. For the
     * same reason, something that cools never makes it too cold. An electric device that is too weak only helps a little.
     */
    private static float discomfort(Place place, float outside, boolean roof, ComfortRange range, boolean burning) {
        float felt = Comfort.felt(outside, roof, place.pos().getY());
        float discomfort = Comfort.discomfort(felt, range.coldest(), range.hottest());
        if (discomfort < 0) {
            float warmth = burning ? Float.POSITIVE_INFINITY : place.warmth();
            felt = Math.min(Comfort.nearHeat(felt, warmth), range.hottest());
        } else if (discomfort > 0) {
            felt = Comfort.nearCooling(felt, place.coolness(), range.coldest(), range.hottest());
        }
        return Comfort.discomfort(felt, range.coldest(), range.hottest());
    }

    /** Without heat sources, devices that cool and water. */
    static float felt(Place place, float outside) {
        return Comfort.felt(outside, place.hasRoof(), place.pos().getY());
    }

    static boolean isSafeFromHeat(ServerPlayer player) {
        return player.isInWater() || player.hasEffect(MobEffects.FIRE_RESISTANCE);
    }
}
