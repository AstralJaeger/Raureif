package io.github.astraljaeger.raureif.wasser.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.api.HudLine;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.NeoForge;

/** Entry point on the client. Nothing outside of it may lead to client classes, or a dedicated server crashes. */
@Mod(value = WasserMod.ID, dist = Dist.CLIENT)
public final class WasserClient {
    private static final ResourceLocation DROUGHT = ResourceLocation.fromNamespaceAndPath(WasserMod.ID, "drought");

    /** Never changes, so it is built only once. */
    private static final HudLine LINE = new HudLine(DROUGHT, Component.translatable("hud.raureif_wasser.drought"));

    public WasserClient(ModContainer container) {
        container.registerConfig(ModConfig.Type.CLIENT, WasserClientConfig.SPEC);
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        ClimateApi.get()
                .registerHudLine(
                        DROUGHT, () -> ClientWater.isDrought() && WasserClientConfig.HUD.getAsBoolean() ? LINE : null);
        NeoForge.EVENT_BUS.addListener(WasserClient::onClientTick);
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> ClientWater.clear());
        // A proxy can move a player to another server without logging out. The payload arrives after this.
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingIn event) -> ClientWater.clear());
    }

    private static void onClientTick(ClientTickEvent.Post event) {
        BucketHint hint = ClientWater.takeHint();
        if (hint != null && WasserClientConfig.BUCKET_MESSAGES.getAsBoolean()) {
            // Above the hotbar. The game also passes it to the narrator.
            Minecraft.getInstance().getChatListener().handleSystemMessage(hint.text(), true);
        }
    }
}
