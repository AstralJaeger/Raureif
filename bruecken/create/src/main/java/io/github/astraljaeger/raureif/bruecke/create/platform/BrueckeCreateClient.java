package io.github.astraljaeger.raureif.bruecke.create.platform;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

/** Entry point on the client. Never names a class of Create itself. */
@Mod(value = BrueckeCreateMod.ID, dist = Dist.CLIENT)
public final class BrueckeCreateClient {
    public BrueckeCreateClient(IEventBus modBus, ModContainer container) {
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        modBus.addListener((EntityRenderersEvent.RegisterRenderers event) ->
                Machines.GUARD.run(() -> MachinesClient.onRegisterRenderers(event)));
        modBus.addListener((FMLClientSetupEvent event) -> event.enqueueWork(() -> Machines.GUARD.run(MachinesClient::setUp)));
    }
}
