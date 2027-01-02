package io.github.astraljaeger.raureif.kern.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.application.CalendarService;
import io.github.astraljaeger.raureif.kern.application.ConditionService;
import io.github.astraljaeger.raureif.kern.application.DimensionConditions;
import io.github.astraljaeger.raureif.kern.application.Forecasts;
import io.github.astraljaeger.raureif.kern.application.PlaceConditions;
import net.minecraft.advancements.CriterionTrigger;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.dimension.DimensionType;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import net.neoforged.neoforge.registries.datamaps.RegisterDataMapTypesEvent;

/**
 * Entry point of Raureif: Kern. Everything is always registered. Next to another season mod, only the behaviour is
 * switched off, see {@link OtherSeasonMods}.
 */
@Mod(KernMod.ID)
public final class KernMod {
    public static final String ID = "raureif_kern";

    /** Raise this when a payload changes. Client and server must have the same one to connect. */
    private static final String NETWORK_VERSION = "3";

    /** Dimension types where the season and the time of day affect the temperature. */
    static final TagKey<DimensionType> HAS_SEASONS =
            TagKey.create(Registries.DIMENSION_TYPE, ResourceLocation.fromNamespaceAndPath(ID, "has_seasons"));

    static final CalendarService CALENDAR =
            new CalendarService(KernConfig.SEASON_LENGTH::getAsInt, NeoForge.EVENT_BUS::post);

    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, ID);

    /** Stored in the dimension itself, so nothing is left of it when the dimension is closed. Has no way to be saved. */
    static final DeferredHolder<AttachmentType<?>, AttachmentType<DimensionConditions>> DIMENSION_CONDITIONS =
            ATTACHMENTS.register(
                    "conditions",
                    () -> AttachmentType.builder(() -> new DimensionConditions()).build());

    static final PlaceConditions PLACE_CONDITIONS = new PlaceConditions();

    static final Forecasts FORECASTS = new Forecasts();

    /** They stay the same object as long as the dimension is loaded. */
    static final LastLevel<DimensionConditions> LAST_CONDITIONS =
            new LastLevel<>(level -> level.getData(DIMENSION_CONDITIONS));

    /** The same as for conditions: in the dimension itself, and never saved. */
    static final DeferredHolder<AttachmentType<?>, AttachmentType<DeviceSources>> DEVICE_SOURCES =
            ATTACHMENTS.register(
                    "device_sources",
                    () -> AttachmentType.builder(() -> new DeviceSources()).build());

    static final LastLevel<DeviceSources> SOURCES = new LastLevel<>(level -> level.getData(DEVICE_SOURCES));

    static final ConditionService CONDITIONS = new ConditionService(LAST_CONDITIONS::of, NeoForge.EVENT_BUS::post);

    static final HudLines HUD_LINES = new HudLines();

    static final WaterCommand WATER = new WaterCommand();

    static {
        // Not in the constructor, because mods that load earlier may register theirs before that.
        CONDITIONS.register(ClimateApi.RAIN, VanillaWeather::isRaining);
        CONDITIONS.register(ClimateApi.THUNDER, VanillaWeather::isThundering);
    }

    public KernMod(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.SERVER, KernConfig.SPEC);
        ATTACHMENTS.register(modBus);
        DeferredRegister<CriterionTrigger<?>> triggers = DeferredRegister.create(Registries.TRIGGER_TYPE, ID);
        triggers.register("season", () -> SeasonTrigger.INSTANCE);
        triggers.register(modBus);
        modBus.addListener((RegisterDataMapTypesEvent event) -> {
            event.register(BiomeClimate.DATA_MAP);
            event.register(HeatSource.DATA_MAP);
        });
        NeoForge.EVENT_BUS.addListener(HeatSources::onDataMaps);
        NeoForge.EVENT_BUS.addListener(DeviceSources::onUnload);
        // Last, because others can still cancel it.
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, DeviceSources::onChange);
        NeoForge.EVENT_BUS.addListener(DeviceSources::onServerTick);
        // First, so that nobody who hears of the new tags gets an answer from the old ones.
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (TagsUpdatedEvent event) -> {
            ClimateApiImpl.forget();
            HeatSources.forget();
        });
        NeoForge.EVENT_BUS.addListener((LevelEvent.Unload event) -> ClimateApiImpl.forget());
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> ClimateApiImpl.forget());
        modBus.addListener((RegisterPayloadHandlersEvent event) -> event.registrar(NETWORK_VERSION)
                .playToClient(
                        CalendarPayload.TYPE,
                        CalendarPayload.STREAM_CODEC,
                        (payload, context) -> ClientCalendar.accept(payload))
                .playToClient(
                        TemperaturePayload.TYPE,
                        TemperaturePayload.STREAM_CODEC,
                        (payload, context) -> ClientClimate.accept(payload)));
        NeoForge.EVENT_BUS.addListener(KernMod::onServerTick);
        NeoForge.EVENT_BUS.addListener(
                (PlayerEvent.PlayerLoggedInEvent event) -> onLogin((ServerPlayer) event.getEntity()));
        NeoForge.EVENT_BUS.addListener(KernMod::onRegisterCommands);
        CommandPause pause = new CommandPause();
        NeoForge.EVENT_BUS.addListener(pause::onCommand);
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> pause.forget());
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
        CalendarSync.welcome(server);
        // After the calendar, so a condition can start on the first tick of a new day or season.
        CONDITIONS.tick(server.getAllLevels());
        // Last, because date and conditions change the temperature.
        TemperatureSync.INSTANCE.tick(server.getPlayerList().getPlayers());
    }
}
