package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.wetter.domain.EventNotice;
import io.github.astraljaeger.raureif.wetter.domain.WeatherEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.NeoForge;

/** Entry point on the client. Nothing outside of it may lead to client classes, or a dedicated server crashes. */
@Mod(value = WetterMod.ID, dist = Dist.CLIENT)
public final class WetterClient {
    public WetterClient(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.CLIENT, WetterClientConfig.SPEC);
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        ClimateApi.get()
                .registerHudLine(ResourceLocation.fromNamespaceAndPath(WetterMod.ID, "event"), new EventHud());
        modBus.addListener(EventPriority.LOWEST, FrostedLeaves::onModels);
        modBus.addListener(RealCats::onAddLayers);
        NeoForge.EVENT_BUS.addListener(WetterClient::onClientTick);
        NeoForge.EVENT_BUS.addListener(EventSky::onFogColour);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, BlizzardOnScreen::onFog);
        // After respawning or travelling.
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.Clone event) -> {
            EventSky.reset();
            BlizzardOnScreen.onNewPlace();
            if (event.getOldPlayer().level() != event.getNewPlayer().level()) {
                HoarFrostOnScreen.clear();
            }
        });
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> clear());
        // A proxy can move a player to another server without logging out. The event arrives after this.
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingIn event) -> clear());
    }

    private static void clear() {
        ClientEvents.DISPLAY.clear();
        ClientSnow.clear();
        EventSky.reset();
        BlizzardOnScreen.clear();
        HoarFrostOnScreen.clear();
    }

    private static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.player == null || minecraft.isPaused()) {
            return;
        }
        long time = ClientEvents.DISPLAY.now(minecraft.level.getGameTime());
        EventNotice notice = ClientEvents.DISPLAY.current(time);
        ClientSnow.tick(
                minecraft.level,
                minecraft.player.blockPosition(),
                notice != null && notice.type() == WeatherEvent.BLIZZARD && notice.isRunning(time));
        EventSky.tick(notice == null ? null : notice.type());
        HailOnScreen.tick(minecraft, minecraft.level, notice, time);
        BlizzardOnScreen.tick(minecraft, minecraft.level, minecraft.player, notice, time);
        HoarFrostOnScreen.tick(minecraft, minecraft.level, minecraft.player.blockPosition());
        EventNotice first = ClientEvents.DISPLAY.takeNew(time);
        if (first == null) {
            return;
        }
        if (WetterClientConfig.SOUND.getAsBoolean()) {
            minecraft.getSoundManager().play(new CameraSound(minecraft.player, "warning." + first.type().id()));
        }
        if (WetterClientConfig.HUD.getAsBoolean()) {
            // Above the hotbar. The game also passes it to the narrator.
            minecraft.getChatListener().handleSystemMessage(EventTexts.announcement(first, time), true);
        }
    }
}
