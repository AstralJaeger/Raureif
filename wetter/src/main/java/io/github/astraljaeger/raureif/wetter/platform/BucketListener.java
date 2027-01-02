package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/** Tells players who try to fill a bucket why they get no water. */
final class BucketListener {
    private BucketListener() {}

    static void onUse(PlayerInteractEvent.RightClickBlock event) {
        if (!event.getItemStack().is(Items.BUCKET)
                || !(event.getLevel() instanceof ServerLevel level)
                || !WaterIce.INSTANCE.isOn(level)) {
            return;
        }
        LevelChunk chunk = level.getChunkSource()
                .getChunkNow(event.getPos().getX() >> 4, event.getPos().getZ() >> 4);
        if (chunk != null && FrozenWater.kind(chunk, event.getPos()) != FrozenWater.NONE) {
            event.getEntity()
                    .displayClientMessage(
                            Component.translatableWithFallback(
                                    "message.raureif_wetter.frozen_water",
                                    "Frozen. A heat source within %s blocks thaws it.",
                                    ClimateApi.USUAL_HEAT_RADIUS),
                            true);
        }
    }
}
