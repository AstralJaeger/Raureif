package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.wetter.domain.CropGrowth;
import io.github.astraljaeger.raureif.wetter.domain.CropGrowth.Remedy;
import io.github.astraljaeger.raureif.wetter.domain.PlantClimate;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.neoforged.neoforge.event.entity.player.BonemealEvent;

/** Refuses bone meal for crops that stand still because it is too cold or too hot, without using it up. */
final class BoneMealListener {
    /** Crops from other mods that extend the vanilla class count even if they are not in the tag. */
    static final TagKey<Block> CROPS =
            TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(WetterMod.ID, "crops"));

    private final ClimateApi climate;

    BoneMealListener(ClimateApi climate) {
        this.climate = climate;
    }

    void onBoneMeal(BonemealEvent event) {
        if (!climate.isActive()
                || !WetterConfig.GROWTH.getAsBoolean()
                || !(event.getLevel() instanceof ServerLevel level)
                || !event.isValidBonemealTarget()
                || !isCrop(event.getState())
                || !climate.hasSeasons(level)) {
            return;
        }
        PlantClimate plant = PlantEntry.climate(event.getState());
        if (plant == null) {
            return;
        }
        Remedy remedy = OutdoorGrowth.place(climate, level, aboveSoil(event), event.getState(), plant)
                .remedy();
        if (!isInPlace(remedy, level, event.getPos())) {
            event.setSuccessful(false);
            // Null for dispensers and villagers.
            Player player = event.getPlayer();
            if (player != null) {
                player.displayClientMessage(message(remedy), true);
            }
        }
    }

    /** A player can also click the upper half of a pitcher crop. */
    private static BlockPos aboveSoil(BonemealEvent event) {
        boolean upper = event.getState()
                .getOptionalValue(BlockStateProperties.DOUBLE_BLOCK_HALF)
                .filter(half -> half == DoubleBlockHalf.UPPER)
                .isPresent();
        return upper ? event.getPos().below() : event.getPos();
    }

    private boolean isInPlace(Remedy remedy, ServerLevel level, BlockPos crop) {
        return switch (remedy) {
            case NONE -> true;
            case ROOF, SHADE -> climate.isSheltered(level, crop);
            case HEATED_ROOF -> climate.isSheltered(level, crop)
                    && climate.hasHeatSourceNearby(level, crop, CropGrowth.HEAT_RADIUS);
            case HOPELESS -> false;
        };
    }

    /** With the text of the English language file, for players who do not have this mod. */
    static Component message(Remedy remedy) {
        String text =
                switch (remedy) {
                    case NONE -> throw new IllegalArgumentException("The crop grows");
                    case ROOF -> "Too cold. This crop needs a roof here.";
                    case HEATED_ROOF -> "Too cold. This crop needs a roof and a heat source here.";
                    case SHADE -> "Too hot. This crop needs the shade of a roof here.";
                    case HOPELESS -> "Too hot for this crop, even below a roof.";
                };
        return Component.translatableWithFallback(
                "message.raureif_wetter.crop." + remedy.name().toLowerCase(Locale.ROOT), text);
    }

    static boolean isCrop(BlockState state) {
        return state.is(CROPS) || state.getBlock() instanceof CropBlock;
    }
}
