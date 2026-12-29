package io.github.astraljaeger.raureif.hitze.example;

import io.github.astraljaeger.raureif.hitze.api.ExposureApi;
import io.github.astraljaeger.raureif.hitze.api.ExposureDamageEvent;
import io.github.astraljaeger.raureif.hitze.api.ExposureStage;
import io.github.astraljaeger.raureif.hitze.api.ExposureStageChangedEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.SubscribeEvent;

/** The example in the README, and nothing else, so that a test proves that it works. */
// In the constructor of your mod, if Hitze is loaded: NeoForge.EVENT_BUS.register(ExposureExample.class);
public final class ExposureExample {
    /** A hint above the hotbar when the cold begins to slow a player down. */
    @SubscribeEvent
    public static void onStageChanged(ExposureStageChangedEvent event) {
        if (!event.isHot()
                && event.getPrevious() == ExposureStage.NOTICEABLE
                && event.getCurrent() == ExposureStage.STRONG) {
            event.getPlayer().displayClientMessage(Component.literal("Find some warmth!"), true);
        }
    }

    /** Somebody who holds a blaze rod loses no health to the cold. */
    @SubscribeEvent
    public static void onDamage(ExposureDamageEvent event) {
        if (!event.isHot() && event.getPlayer().isHolding(Items.BLAZE_ROD)) {
            event.setCanceled(true);
        }
    }

    /** For a thermometer: how far a player is from comfort, from 0 to 15. */
    public static int needle(ServerPlayer player) {
        return Math.round(Math.abs(ExposureApi.get().exposure(player)) / 100 * 15);
    }
}
