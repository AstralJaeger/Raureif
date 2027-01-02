package io.github.astraljaeger.raureif.pictures;

import java.util.List;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

/** Makes the game take pictures of a world by itself, and quit. */
@Mod(value = PicturesMod.ID, dist = Dist.CLIENT)
public final class PicturesMod {
    static final String ID = "raureif_pictures";

    public PicturesMod() {
        // First, so that a wrong name is an error at once.
        List<Scene> scenes = Scenes.named(System.getProperty("raureif.pictures.scenes", ""), ModList.get().isLoaded("create"));
        Watchdog watchdog = new Watchdog();
        watchdog.start();
        Director director = new Director(watchdog, scenes, Boolean.getBoolean("raureif.pictures.scout"));
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> director.tick());
    }
}
