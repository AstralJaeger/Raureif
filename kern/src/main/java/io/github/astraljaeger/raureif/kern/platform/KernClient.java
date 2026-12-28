package io.github.astraljaeger.raureif.kern.platform;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModLoader;
import net.neoforged.fml.ModLoadingIssue;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;

/** Entry point on the client. Nothing outside of it may lead to client classes, or a dedicated server crashes. */
@Mod(value = KernMod.ID, dist = Dist.CLIENT)
public final class KernClient {
    public KernClient(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.CLIENT, KernClientConfig.SPEC);
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        // Below everything except effects such as the pumpkin, so vanilla stays readable where something overlaps.
        modBus.addListener((RegisterGuiLayersEvent event) -> event.registerAbove(
                VanillaGuiLayers.CAMERA_OVERLAYS,
                ResourceLocation.fromNamespaceAndPath(KernMod.ID, "season"),
                new SeasonHud()));
        modBus.addListener(KernClient::onClientSetup);
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> clear());
        // A proxy can move a player to another server without logging out. The date arrives after this event.
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingIn event) -> clear());
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> {
            if (!Minecraft.getInstance().isPaused()) {
                ClientClimate.tick();
            }
        });
    }

    private static void clear() {
        ClientCalendar.clear();
        ClientClimate.clear();
    }

    /** Shows the player why Raureif is switched off, on NeoForge's warning screen before the main menu. */
    private static void onClientSetup(FMLClientSetupEvent event) {
        if (OtherSeasonMods.isAnyInstalled()) {
            // Mods are set up in parallel, and the list of issues is not made for that.
            event.enqueueWork(() -> ModLoader.addLoadingIssue(
                    ModLoadingIssue.warning(OtherSeasonMods.LOAD_WARNING_KEY, OtherSeasonMods.names())));
        }
    }
}
