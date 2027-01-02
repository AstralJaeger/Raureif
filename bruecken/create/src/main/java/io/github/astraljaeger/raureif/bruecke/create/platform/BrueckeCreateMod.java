package io.github.astraljaeger.raureif.bruecke.create.platform;

import io.github.astraljaeger.raureif.kern.api.Guard;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;

/** Entry point of Raureif: Brücke Create. Never names a class of Create or Hitze itself, see {@link Shelter} and {@link Machines}. */
@Mod(BrueckeCreateMod.ID)
public final class BrueckeCreateMod {
    public static final String ID = "raureif_bruecke_create";

    static final String NAME = "Raureif: Brücke Create";

    public BrueckeCreateMod(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.SERVER, BrueckeCreateConfig.SPEC);
        Guard.noteNewerVersion(NAME, "create", testedVersion(container));
        Machines.register(modBus);
        if (ModList.get().isLoaded("raureif_hitze")) {
            Shelter.register();
        }
    }

    static String testedVersion(ModContainer container) {
        return (String) container.getModInfo().getModProperties().get("testedVersion");
    }
}
