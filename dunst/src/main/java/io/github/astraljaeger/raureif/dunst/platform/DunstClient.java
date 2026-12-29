package io.github.astraljaeger.raureif.dunst.platform;


import io.github.astraljaeger.raureif.dunst.domain.Stages;
import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.api.HudLine;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.NeoForge;
import org.jetbrains.annotations.Nullable;

/** Entry point on the client. Nothing outside of it may lead to client classes, or a dedicated server crashes. */
@Mod(value = DunstMod.ID, dist = Dist.CLIENT)
public final class DunstClient {
    // They never change, so they are built only once.
    private static final HudLine SMOG = line("smog", "smog");
    private static final HudLine HEAVY_SMOG = line("smog", "heavy_smog");
    private static final HudLine ACID_RAIN = line("acid_rain", "acid_rain");

    public DunstClient(ModContainer container) {
        container.registerConfig(ModConfig.Type.CLIENT, DunstClientConfig.SPEC);
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        ClimateApi.get().registerHudLine(id("air"), DunstClient::line);
        NeoForge.EVENT_BUS.addListener(DunstClient::onClientTick);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, HazeOnScreen::onFogColour);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, HazeOnScreen::onFog);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, HazeOnScreen::afterFog);
        // After respawning or travelling.
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.Clone event) -> HazeOnScreen.clear());
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> clear());
        // A proxy can move a player to another server without logging out. The payload arrives after this.
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingIn event) -> clear());
    }

    private static ResourceLocation id(String name) {
        return ResourceLocation.fromNamespaceAndPath(DunstMod.ID, name);
    }

    private static HudLine line(String icon, String text) {
        return new HudLine(id(icon), Component.translatable("hud.raureif_dunst." + text));
    }

    @Nullable
    private static HudLine line() {
        ClientLevel level = Minecraft.getInstance().level;
        AirPayload air = level == null ? null : ClientAir.air(level.dimension());
        if (air == null || air.stage() < Stages.SMOG || !DunstClientConfig.HUD.getAsBoolean()) {
            return null;
        }
        return air.acidRain() ? ACID_RAIN : air.stage() == Stages.HEAVY ? HEAVY_SMOG : SMOG;
    }

    private static void clear() {
        ClientAir.clear();
        HazeOnScreen.clear();
    }

    private static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.player == null || minecraft.isPaused()) {
            return;
        }
        HazeOnScreen.tick(minecraft, minecraft.level);
        RainWarning warning = ClientAir.takeWarning();
        if (warning != null && DunstClientConfig.RAIN_WARNING.getAsBoolean()) {
            // Above the hotbar. The game also passes it to the narrator.
            minecraft.getChatListener().handleSystemMessage(warning.text(), true);
        }
    }
}
