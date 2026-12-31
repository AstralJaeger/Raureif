package io.github.astraljaeger.raureif.bruecke.create.platform;

import com.mojang.logging.LogUtils;
import io.github.astraljaeger.raureif.kern.api.Guard;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;

/** Entry point of Raureif: Brücke Create. Never names a class of Create or Hitze itself, see {@link Shelter}. */
@Mod(BrueckeCreateMod.ID)
public final class BrueckeCreateMod {
    public static final String ID = "raureif_bruecke_create";

    static final String NAME = "Raureif: Brücke Create";

    public BrueckeCreateMod(ModContainer container) {
        container.registerConfig(ModConfig.Type.SERVER, BrueckeCreateConfig.SPEC);
        if (ModList.get().isLoaded("raureif_hitze")) {
            Guard.noteNewerVersion(NAME, "create", testedVersion(container));
            Shelter.register();
        } else {
            LogUtils.getLogger().info("{} has nothing to do, because Raureif: Hitze is not installed.", NAME);
        }
    }

    static String testedVersion(ModContainer container) {
        return (String) container.getModInfo().getModProperties().get("testedVersion");
    }
}
