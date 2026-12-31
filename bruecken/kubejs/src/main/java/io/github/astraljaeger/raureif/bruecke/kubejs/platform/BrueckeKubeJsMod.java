package io.github.astraljaeger.raureif.bruecke.kubejs.platform;

import io.github.astraljaeger.raureif.kern.api.DayChangedEvent;
import io.github.astraljaeger.raureif.kern.api.Guard;
import io.github.astraljaeger.raureif.kern.api.SeasonChangedEvent;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;

/**
 * Entry point of Raureif: Brücke KubeJS. Listens to the events of the Raureif mods that are installed. {@link RaureifPlugin} is
 * what KubeJS loads.
 */
@Mod(BrueckeKubeJsMod.ID)
public final class BrueckeKubeJsMod {
    public static final String ID = "raureif_bruecke_kubejs";

    static final String NAME = "Raureif: Brücke KubeJS";

    public BrueckeKubeJsMod(ModContainer container) {
        Guard.noteNewerVersion(NAME, "kubejs", testedVersion(container));
        Part kern = new Part("events of Kern");
        kern.listen(SeasonChangedEvent.class, event -> KernEvents.onSeason(event));
        kern.listen(DayChangedEvent.class, event -> KernEvents.onDay(event));
        // The classes of a mod that is missing must not even be looked for, so each one has a class of its own here.
        if (isInstalled("wetter")) {
            WetterEvents.register(new Part("events of Wetter"));
        }
        if (isInstalled("hitze")) {
            HitzeEvents.register(new Part("events of Hitze"));
        }
        if (isInstalled("wasser")) {
            WasserEvents.register(new Part("events of Wasser"));
        }
        if (isInstalled("dunst")) {
            DunstEvents.register(new Part("events of Dunst"));
        }
        if (isInstalled("zeit")) {
            ZeitEvents.register(new Part("events of Zeit"));
        }
    }

    static String testedVersion(ModContainer container) {
        return (String) container.getModInfo().getModProperties().get("testedVersion");
    }

    static boolean isInstalled(String mod) {
        return ModList.get().isLoaded("raureif_" + mod);
    }
}
