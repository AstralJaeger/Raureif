package io.github.astraljaeger.raureif.bruecke.coldsweat.platform;

import io.github.astraljaeger.raureif.kern.api.Guard;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;

/** Entry point of Raureif: Brücke Cold Sweat. Never names a class of Cold Sweat itself, see {@link WorldTemperature}. */
@Mod(BrueckeColdSweatMod.ID)
public final class BrueckeColdSweatMod {
    public static final String ID = "raureif_bruecke_cold_sweat";

    static final String NAME = "Raureif: Brücke Cold Sweat";

    static final Guard GUARD = new Guard(
            NAME,
            "temperatures of Raureif in Cold Sweat",
            // A client also calculates for thermometers in item frames, and has no settings on a server without the Brücke.
            () -> BrueckeColdSweatConfig.SPEC.isLoaded() && BrueckeColdSweatConfig.TEMPERATURE.getAsBoolean());

    public BrueckeColdSweatMod(ModContainer container) {
        container.registerConfig(ModConfig.Type.SERVER, BrueckeColdSweatConfig.SPEC);
        Guard.noteNewerVersion(NAME, "cold_sweat", testedVersion(container));
        GUARD.keepUp(() -> WorldTemperature.register());
    }

    static String testedVersion(ModContainer container) {
        return (String) container.getModInfo().getModProperties().get("testedVersion");
    }
}
