package io.github.astraljaeger.raureif.kern.example;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerWakeUpEvent;

/** The example in the wiki, and nothing else, so that the build proves that it compiles. */
// In the constructor of your mod:
//     if (ModList.get().isLoaded("raureif_kern")) {
//         ThermometerExample.register();
//     }
public final class ThermometerExample {
    public static void register() {
        NeoForge.EVENT_BUS.addListener(ThermometerExample::onWakeUp);
    }

    /** Tells players who get out of bed how cold it is where they are. */
    private static void onWakeUp(PlayerWakeUpEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && ClimateApi.get().isActive()) {
            float celsius = ClimateApi.get().temperature(player.serverLevel(), player.blockPosition());
            player.sendSystemMessage(Component.translatable("message.yourmod.cold_feet", Math.round(celsius)));
        }
    }
}
