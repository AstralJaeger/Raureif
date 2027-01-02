package io.github.astraljaeger.raureif.hitze.platform;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.github.astraljaeger.raureif.hitze.api.ComfortRange;
import io.github.astraljaeger.raureif.hitze.domain.Comfort;
import io.github.astraljaeger.raureif.hitze.domain.PlayerExposure;
import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import java.util.List;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;

/**
 * {@code /raureif warmth}: how warm it feels to the player, and what would help. For every player, so that nobody has to guess
 * why it gets harder to walk or to mine. The last line is about ordinary animals in the same place.
 */
final class WarmthCommand {
    private static final String PREFIX = "commands.raureif_hitze.warmth.";

    private WarmthCommand() {}

    static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("raureif")
                .then(Commands.literal("warmth").executes(context -> show(context.getSource()))));
    }

    private static int show(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        Place here = Exposures.INSTANCE.surroundings().at(player);
        int result = showPlayer(source, player, here);
        if (Animals.INSTANCE.isOn()) {
            AnimalPlace place = Exposures.INSTANCE
                    .surroundings()
                    .animalPlace(here, AnimalClimate.ORDINARY);
            send(source, "animals." + place.key(), result);
        }
        return result;
    }

    /** @return the temperature that the player feels, in whole degrees */
    private static int showPlayer(CommandSourceStack source, ServerPlayer player, Place here) {
        if (!Exposures.INSTANCE.isOn()) {
            if (HitzeConfig.MODE.get() == HitzeConfig.Mode.AUTO) {
                source.sendSuccess(OtherTemperatureMods::message, false);
                return 0;
            }
            return send(source, "switched_off", 0);
        }
        if (!Exposures.INSTANCE.affects(player)) {
            return send(source, "game_mode", 0);
        }
        ServerLevel level = player.serverLevel();
        BlockPos pos = here.pos();
        ComfortRange range = Surroundings.comfortRange(player);
        float outside = ClimateApi.get().temperature(level, pos);
        float alone = Surroundings.felt(here, outside);
        float felt = alone;
        if (alone < range.coldest()) {
            felt = Comfort.nearHeat(alone, player.isOnFire() ? Float.POSITIVE_INFINITY : here.warmth());
        } else if (alone > range.hottest()) {
            felt = Comfort.nearCooling(alone, here.coolness(), range.coldest(), range.hottest());
        }
        boolean heated = felt > alone;
        boolean cooled = felt < alone;
        float discomfort = Comfort.discomfort(felt, range.coldest(), range.hottest());
        int result = degrees(felt, range);

        send(source, "here", result, result, degrees(outside, range), WarmthTexts.coldest(range), WarmthTexts.hottest(range));
        boolean roofsHelp = here.roofsHelp();
        float roof = Comfort.felt(outside, true, pos.getY());
        if (roofsHelp) {
            send(source, "options", result, degrees(outside, range), degrees(roof, range), degrees(Comfort.nearHeat(outside, Float.POSITIVE_INFINITY), range));
        }
        List<Component> withoutEnergy = player.getInventory().armor.stream()
                .filter(Protection::isOutOfEnergy)
                .map(ItemStack::getHoverName)
                .toList();
        if (!withoutEnergy.isEmpty()) {
            send(source, "no_energy", result, ComponentUtils.formatList(withoutEnergy, ComponentUtils.DEFAULT_NO_STYLE_SEPARATOR));
        }
        PlayerExposure exposure = player.getData(ExposureData.TYPE);
        if (exposure.shown() != 0) {
            send(source, "exposure", result, WarmthTexts.exposure(exposure.shown(), exposure.trend()));
        }
        boolean roofIsEnough = roofsHelp
                && !here.hasRoof()
                && Comfort.discomfort(roof, range.coldest(), range.hottest()) == 0;
        if (exposure.protectedTicks() > 0 && discomfort != 0) {
            send(source, "protected", result);
        }
        return send(source, "advice." + advice(player, discomfort, heated, cooled, roofIsEnough, level.dimensionType().ultraWarm()), result);
    }

    /** What helps first, which is what is the least work. */
    private static String advice(
            ServerPlayer player,
            float discomfort,
            boolean heated,
            boolean cooled,
            boolean roofIsEnough,
            boolean withoutWater) {
        if (discomfort == 0) {
            return heated ? "heated" : cooled ? "cooled" : "good";
        }
        if (discomfort < 0) {
            return roofIsEnough ? "roof" : "heat";
        }
        if (player.hasEffect(MobEffects.FIRE_RESISTANCE)) {
            return "fire_resistance";
        }
        if (player.isInWater()) {
            return "in_water";
        }
        if (withoutWater) {
            return "drink";
        }
        return roofIsEnough ? "shade" : "water";
    }

    /** Whole degrees. A limit must not look as if it were kept, so -0.4 is shown as -1. */
    private static int degrees(float celsius, ComfortRange range) {
        if (celsius < range.coldest()) {
            return (int) Math.floor(celsius);
        }
        return celsius > range.hottest()
                ? (int) Math.ceil(celsius)
                : Math.clamp(Math.round(celsius), WarmthTexts.coldest(range), WarmthTexts.hottest(range));
    }

    private static int send(CommandSourceStack source, String key, int result, Object... arguments) {
        source.sendSuccess(() -> Component.translatable(PREFIX + key, arguments), false);
        return result;
    }
}
