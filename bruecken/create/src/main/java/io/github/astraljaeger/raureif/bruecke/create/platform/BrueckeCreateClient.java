package io.github.astraljaeger.raureif.bruecke.create.platform;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

/** Entry point on the client. Only for the screen with the settings. */
@Mod(value = BrueckeCreateMod.ID, dist = Dist.CLIENT)
public final class BrueckeCreateClient {
    public BrueckeCreateClient(ModContainer container) {
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
    }
}
