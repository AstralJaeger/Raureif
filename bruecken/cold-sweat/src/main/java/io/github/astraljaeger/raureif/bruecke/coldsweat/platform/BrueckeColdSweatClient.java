package io.github.astraljaeger.raureif.bruecke.coldsweat.platform;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

/** Entry point on the client. Only for the screen with the settings. */
@Mod(value = BrueckeColdSweatMod.ID, dist = Dist.CLIENT)
public final class BrueckeColdSweatClient {
    public BrueckeColdSweatClient(ModContainer container) {
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
    }
}
