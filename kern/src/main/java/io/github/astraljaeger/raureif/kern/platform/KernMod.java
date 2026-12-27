package io.github.astraljaeger.raureif.kern.platform;

import io.github.astraljaeger.raureif.kern.application.CalendarService;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.dimension.DimensionType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.datamaps.RegisterDataMapTypesEvent;

/**
 * Entry point of Raureif: Kern. Everything is always registered. Next to another season mod, only the behaviour is
 * switched off, see {@link OtherSeasonMods}.
 */
@Mod(KernMod.ID)
public final class KernMod {
    public static final String ID = "raureif_kern";

    /** Raise this when a payload changes. Client and server must have the same one to connect. */
    private static final String NETWORK_VERSION = "1";

    /** Dimension types where the season and the time of day affect the temperature. */
    static final TagKey<DimensionType> HAS_SEASONS =
            TagKey.create(Registries.DIMENSION_TYPE, ResourceLocation.fromNamespaceAndPath(ID, "has_seasons"));

    static final CalendarService CALENDAR =
            new CalendarService(KernConfig.SEASON_LENGTH::getAsInt, NeoForge.EVENT_BUS::post);

    public KernMod(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.SERVER, KernConfig.SPEC);
        modBus.addListener((RegisterDataMapTypesEvent event) -> event.register(BiomeClimate.DATA_MAP));
        modBus.addListener((RegisterPayloadHandlersEvent event) -> event.registrar(NETWORK_VERSION)
                .playToClient(
                        CalendarPayload.TYPE,
                        CalendarPayload.STREAM_CODEC,
                        (payload, context) -> ClientCalendar.accept(payload)));
        NeoForge.EVENT_BUS.addListener(KernMod::onServerTick);
        NeoForge.EVENT_BUS.addListener(
                (PlayerEvent.PlayerLoggedInEvent event) -> onLogin((ServerPlayer) event.getEntity()));
        NeoForge.EVENT_BUS.addListener(KernMod::onRegisterCommands);
        NeoForge.EVENT_BUS.addListener(KernMod::onServerStarted);
    }

    private static void onServerStarted(ServerStartedEvent event) {
        if (OtherSeasonMods.isAnyInstalled()) {
            OtherSeasonMods.warnInLog();
        }
    }

    private static void onRegisterCommands(RegisterCommandsEvent event) {
        if (OtherSeasonMods.isAnyInstalled()) {
            KernCommands.registerSwitchedOff(event.getDispatcher());
        } else {
            KernCommands.register(event.getDispatcher());
        }
    }

    private static void onLogin(ServerPlayer player) {
        if (OtherSeasonMods.isAnyInstalled()) {
            OtherSeasonMods.warn(player);
        } else {
            CalendarSync.onLogin(player);
        }
    }

    private static void onServerTick(ServerTickEvent.Post event) {
        // Without this, the calendar would be loaded and saved, and its date would move on.
        if (OtherSeasonMods.isAnyInstalled()) {
            return;
        }
        MinecraftServer server = event.getServer();
        boolean paused = KernConfig.PAUSE_WHEN_EMPTY.getAsBoolean() && server.getPlayerCount() == 0;
        // Follows /tick freeze, since crops stand still then too.
        if (!paused && server.tickRateManager().runsNormally()) {
            CalendarData data = CalendarData.of(server);
            CALENDAR.tick(server, data.calendar());
            data.setDirty();
        }
        // Also while the calendar stands still, because a command or a setting can still change the date.
        CalendarSync.sendIfChanged(server);
    }
}
