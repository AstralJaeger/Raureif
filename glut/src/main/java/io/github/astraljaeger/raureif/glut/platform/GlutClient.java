package io.github.astraljaeger.raureif.glut.platform;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

/** Entry point on the client. Nothing outside of it may lead to client classes, or a dedicated server crashes. */
@Mod(value = GlutMod.ID, dist = Dist.CLIENT)
public final class GlutClient {
    public GlutClient(IEventBus modBus) {
        modBus.addListener((RegisterMenuScreensEvent event) -> event.register(GlutMod.MENU.get(), FuelScreen::new));
    }
}
