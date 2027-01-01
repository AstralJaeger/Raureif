package io.github.astraljaeger.raureif.kern.example;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.api.ClimateCondition;
import io.github.astraljaeger.raureif.kern.api.ConditionChangedEvent;
import io.github.astraljaeger.raureif.kern.api.Season;
import io.github.astraljaeger.raureif.kern.api.SeasonInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.NeoForge;

/** The example in the wiki, and nothing else, so that the build proves that it compiles. */
// In the constructor of your mod, if Kern is loaded: LateHeatExample.register();
public final class LateHeatExample implements ClimateCondition {
    static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("yourmod", "late_heat");

    public static void register() {
        ClimateApi.get().registerCondition(ID, new LateHeatExample());
        NeoForge.EVENT_BUS.addListener(LateHeatExample::onConditionChanged);
    }

    @Override
    public boolean isActive(ServerLevel level) {
        SeasonInfo date = ClimateApi.get().season(level);
        return level.dimension() == Level.OVERWORLD
                && date != null
                && date.season() == Season.SUMMER
                && date.dayOfSeason() > date.seasonLength() - 2;
    }

    @Override
    public float offset(ServerLevel level, BlockPos pos) {
        return 5f;
    }

    private static void onConditionChanged(ConditionChangedEvent event) {
        if (event.isActive() && event.getCondition().equals(ID)) {
            event.getLevel().players().forEach(
                    player -> player.sendSystemMessage(Component.literal("Summer is not over yet.")));
        }
    }
}
