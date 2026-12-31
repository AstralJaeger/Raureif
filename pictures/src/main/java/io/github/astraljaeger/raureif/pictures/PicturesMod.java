package io.github.astraljaeger.raureif.pictures;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

/** Makes the game take pictures of a world by itself, and quit. */
@Mod(value = PicturesMod.ID, dist = Dist.CLIENT)
public final class PicturesMod {
    static final String ID = "raureif_pictures";

    public PicturesMod() {
        Watchdog watchdog = new Watchdog();
        watchdog.start();
        Director director = new Director(watchdog);
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> director.tick());
    }
}
