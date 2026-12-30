package io.github.astraljaeger.raureif.bruecke.coldsweat.platform;

import io.github.astraljaeger.raureif.kern.api.Guard;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;

/** Entry point of Raureif: Brücke Cold Sweat. Never names a class of Cold Sweat itself, see {@link WorldTemperature}. */
@Mod(BrueckeColdSweatMod.ID)
public final class BrueckeColdSweatMod {
    public static final String ID = "raureif_bruecke_cold_sweat";

    static final Guard GUARD = new Guard(
            "Raureif: Brücke Cold Sweat",
            "temperatures of Raureif in Cold Sweat",
            // A client also calculates for thermometers in item frames, and has no settings on a server without the Brücke.
            () -> BrueckeColdSweatConfig.SPEC.isLoaded() && BrueckeColdSweatConfig.TEMPERATURE.getAsBoolean());

    public BrueckeColdSweatMod(ModContainer container) {
        container.registerConfig(ModConfig.Type.SERVER, BrueckeColdSweatConfig.SPEC);
        GUARD.keepUp(() -> WorldTemperature.register());
    }
}
