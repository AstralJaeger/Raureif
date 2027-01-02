package io.github.astraljaeger.raureif.warte.platform;

import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

/** Entry point on the client. Nothing outside of it may lead to client classes, or a dedicated server crashes. */
@Mod(value = WarteMod.ID, dist = Dist.CLIENT)
public final class WarteClient {
    public WarteClient(IEventBus modBus) {
        WarteMod.reader = StationScreen::open;
        modBus.addListener((FMLClientSetupEvent event) -> event.enqueueWork(() -> ItemProperties.register(
                WarteMod.CALENDAR.get(),
                ResourceLocation.fromNamespaceAndPath(WarteMod.ID, "season"),
                (stack, level, entity, seed) -> CalendarItem.picture())));
    }
}
