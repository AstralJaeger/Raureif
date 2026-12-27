package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.wetter.domain.Season;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.event.entity.player.BonemealEvent;

/** Refuses bone meal for crops that stand still in winter, without using it up. */
final class BoneMealListener {
    /** Crops from other mods that extend the vanilla class count even if they are not in the tag. */
    static final TagKey<Block> CROPS =
            TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(WetterMod.ID, "crops"));

    static final String TOO_COLD_KEY = "message.raureif_wetter.too_cold";

    /** The same as in the English language file, for players who do not have this mod. */
    static final String TOO_COLD = "Too cold. This crop needs a roof in winter.";

    private final ClimateApi climate;

    BoneMealListener(ClimateApi climate) {
        this.climate = climate;
    }

    void onBoneMeal(BonemealEvent event) {
        if (climate.isActive()
                && WetterConfig.GROWTH.getAsBoolean()
                && event.getLevel() instanceof ServerLevel level
                && event.isValidBonemealTarget()
                && isCrop(event.getState())
                && LocalSeason.of(climate, level) == Season.WINTER
                && CropSpeeds.outdoor(event.getState(), Season.WINTER) == 0f
                && !climate.isSheltered(level, event.getPos())) {
            event.setSuccessful(false);
            // Null for dispensers and villagers.
            Player player = event.getPlayer();
            if (player != null) {
                player.displayClientMessage(Component.translatableWithFallback(TOO_COLD_KEY, TOO_COLD), true);
            }
        }
    }

    private static boolean isCrop(BlockState state) {
        return state.is(CROPS) || state.getBlock() instanceof CropBlock;
    }
}
