package io.github.astraljaeger.raureif.zeit.platform;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

/** Entry point on the client. Nothing outside of it may lead to client classes, or a dedicated server crashes. */
@Mod(value = ZeitMod.ID, dist = Dist.CLIENT)
public final class ZeitClient {
    public ZeitClient(ModContainer container) {
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
    }
}
