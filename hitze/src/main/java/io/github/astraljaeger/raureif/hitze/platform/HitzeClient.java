package io.github.astraljaeger.raureif.hitze.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.event.AddAttributeTooltipsEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;

/** Entry point on the client. Nothing outside of it may lead to client classes, or a dedicated server crashes. */
@Mod(value = HitzeMod.ID, dist = Dist.CLIENT)
public final class HitzeClient {
    public HitzeClient(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.CLIENT, HitzeClientConfig.SPEC);
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        ClimateApi.get()
                .registerHudLine(ResourceLocation.fromNamespaceAndPath(HitzeMod.ID, "exposure"), new ExposureHud());
        // Below all texts and bars, and so below every menu too. The game draws its own frost in the layer before it.
        modBus.addListener((RegisterGuiLayersEvent event) -> event.registerAbove(
                VanillaGuiLayers.CAMERA_OVERLAYS,
                ResourceLocation.fromNamespaceAndPath(HitzeMod.ID, "screen_edge"),
                new ScreenEdge()));
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> {
            if (!Minecraft.getInstance().isPaused()) {
                ClientExposure.tick();
            }
        });
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> forget());
        // A proxy can move a player to another server without logging out. What the new one sends arrives after this event.
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingIn event) -> forget());
        NeoForge.EVENT_BUS.addListener(InventoryRange::onRender);
        // Below the lines about armour and toughness, because it belongs to them.
        NeoForge.EVENT_BUS.addListener((AddAttributeTooltipsEvent event) -> {
            if (HitzeClientConfig.PROTECTION_TOOLTIP.getAsBoolean()) {
                ProtectionTexts.lines(event.getStack(), ClientComfort.current().counts())
                        .forEach(event::addTooltipLines);
            }
        });
    }

    private static void forget() {
        ClientExposure.clear();
        ClientComfort.clear();
    }
}
