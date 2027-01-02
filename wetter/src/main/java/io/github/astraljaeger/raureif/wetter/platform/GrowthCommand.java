package io.github.astraljaeger.raureif.wetter.platform;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.api.LocalNumbers;
import io.github.astraljaeger.raureif.wetter.domain.CropGrowth;
import io.github.astraljaeger.raureif.wetter.domain.CropGrowth.Remedy;
import io.github.astraljaeger.raureif.wetter.domain.CropPlace;
import io.github.astraljaeger.raureif.wetter.domain.CropPlace.Protection;
import io.github.astraljaeger.raureif.wetter.domain.PlantClimate;
import java.util.Locale;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * {@code /raureif growth}: how well crops grow where the player stands, and what would help them. For every player, since
 * nothing else in the game tells them.
 */
final class GrowthCommand {
    private static final String PREFIX = "commands.raureif_wetter.growth.";

    /** Share of a plant's own speed that is good enough. An ordinary crop then shows 1.0. */
    private static final float GOOD = 0.95f;

    private GrowthCommand() {}

    static LiteralArgumentBuilder<CommandSourceStack> create() {
        return Commands.literal("growth").executes(context -> show(context.getSource()));
    }

    /** @return the speed in percent */
    private static int show(CommandSourceStack source) throws CommandSyntaxException {
        ClimateApi climate = ClimateApi.get();
        ServerLevel level = source.getLevel();
        // A little higher, because farmland, mud and soul sand are lower than a block, and the feet are still inside.
        BlockPos pos = BlockPos.containing(source.getPosition().add(0, 0.2, 0));
        if (!level.hasChunk(SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getZ()))) {
            throw BlockPosArgument.ERROR_NOT_LOADED.create(); // only possible with /execute
        }
        // Most plants have no collision, so a player can stand in one and ask about it.
        BlockState feet = level.getBlockState(pos);
        boolean own = PlantEntry.isSet(feet) && !SaplingListener.isSapling(feet);
        Component name = own ? feet.getBlock().getName() : Component.translatable(PREFIX + "crops");
        PlantClimate plant = own ? PlantEntry.climate(feet) : PlantClimate.USUAL;

        if (!WetterConfig.GROWTH.getAsBoolean()) {
            return send(source, "switched_off", 0);
        }
        if (plant == null) {
            return send(source, "exempt", 0, name);
        }
        if (plant.speed() == 0) {
            return send(source, "never", 0, name);
        }
        if (!climate.hasSeasons(level)) {
            float speed = CropGrowth.withoutSeasons(plant);
            return send(source, "no_seasons", speed, name, format(speed));
        }
        CropPlace place = OutdoorGrowth.place(climate, level, pos, feet, plant);
        float open = place.speed(Protection.OPEN_SKY);
        float roof = place.speed(Protection.ROOF);
        boolean hasRoof = climate.isSheltered(level, pos);
        boolean greenhouse = climate.hasGreenhouseRoof(level, pos);
        float heated = place.speed(greenhouse ? Protection.HEATED_GREENHOUSE : Protection.HEATED_ROOF);
        Protection protection = !hasRoof
                ? Protection.OPEN_SKY
                : OutdoorGrowth.hasWhatItNeeds(climate, level, pos, place) ? place.best(greenhouse) : Protection.ROOF;
        float now = place.speed(protection);

        send(source, "here", now, name, format(now), Math.round(place.temperature()));
        if (place.speedInRain() > now && CropGrowthListener.isWatered(climate, level, pos)) {
            send(source, "watered", now, format(place.speedInRain()));
        }
        send(source, "options", now, format(open), format(roof), format(heated));
        // Only what grows on farmland can gain from water, so not a berry bush. On free ground, this is about crops.
        boolean onFarmland = !own && feet.canBeReplaced()
                || Heatwave.needsFarmland(feet) && level.getBlockState(pos.below()).getBlock() instanceof FarmBlock;
        float heat = Heatwave.heat(climate, level);
        if (heat > 0
                && onFarmland
                && now < GOOD * plant.speed()
                && place.onWetSoil(heat).speed(protection) > now) {
            return send(source, "advice.wet_farmland", now);
        }
        return send(source, "advice." + advice(plant, place.remedy(), now, roof, heated), now);
    }

    /** What the player can do next. Says so too if nothing is needed, or if nothing helps. */
    private static String advice(PlantClimate plant, Remedy remedy, float now, float roof, float heated) {
        if (now >= GOOD * plant.speed()) {
            return "good";
        }
        if (now == 0) {
            return remedy.name().toLowerCase(Locale.ROOT);
        }
        if (heated > roof) {
            return "faster_with_heat";
        }
        return roof > now ? "faster_with_roof" : "best";
    }

    private static int send(CommandSourceStack source, String key, float speed, Object... arguments) {
        source.sendSuccess(() -> Component.translatable(PREFIX + key, arguments), false);
        return Math.round(speed * 100);
    }

    /** One decimal place, but never 0.0 for a crop that does grow. */
    private static Component format(float speed) {
        return LocalNumbers.exactly(speed > 0 ? Math.max(speed, 0.1f) : 0f, 1);
    }
}
