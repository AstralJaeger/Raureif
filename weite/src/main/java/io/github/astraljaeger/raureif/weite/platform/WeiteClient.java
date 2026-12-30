package io.github.astraljaeger.raureif.weite.platform;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

/** Entry point on the client: only the screen with the settings. */
@Mod(value = WeiteMod.ID, dist = Dist.CLIENT)
public final class WeiteClient {
    public WeiteClient(ModContainer container) {
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
    }
}
