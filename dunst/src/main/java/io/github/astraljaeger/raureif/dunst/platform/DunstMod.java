package io.github.astraljaeger.raureif.dunst.platform;


import com.mojang.logging.LogUtils;
import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import net.minecraft.advancements.CriterionTrigger;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import net.neoforged.neoforge.registries.datamaps.RegisterDataMapTypesEvent;

/** Entry point of Raureif: Dunst. It adds no blocks or items, so a world stays an ordinary one without it. */
@Mod(DunstMod.ID)
public final class DunstMod {
    public static final String ID = "raureif_dunst";

    /** Raise this when a payload changes. Client and server must have the same one to connect. */
    private static final String NETWORK_VERSION = "1";

    /** Ticks between two looks at the weather and the players. */
    static final int INTERVAL = 20;

    /** Ticks since the game was started. Only decides which chunks have their turn. */
    private static long ticks;

    static long ticks() {
        return ticks;
    }

    public DunstMod(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.SERVER, DunstConfig.SPEC);
        DeferredRegister<AttachmentType<?>> attachments =
                DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, ID);
        attachments.register(ChunkAir.NAME, () -> ChunkAir.TYPE);
        attachments.register(LoadedChunks.NAME, () -> LoadedChunks.TYPE);
        attachments.register(modBus);
        DeferredRegister<CriterionTrigger<?>> triggers = DeferredRegister.create(Registries.TRIGGER_TYPE, ID);
        triggers.register("acid_rain", () -> AcidRain.IN_ACID_RAIN);
        triggers.register("air_cleared", () -> AirRules.AIR_CLEARED);
        triggers.register(modBus);
        modBus.addListener((RegisterDataMapTypesEvent event) -> event.register(Emission.DATA_MAP));
        modBus.addListener((RegisterPayloadHandlersEvent event) -> event.registrar(NETWORK_VERSION)
                .playToClient(AirPayload.TYPE, AirPayload.STREAM_CODEC, (payload, context) -> ClientAir.accept(payload))
                .playToClient(
                        RainWarning.TYPE,
                        RainWarning.STREAM_CODEC,
                        (payload, context) -> ClientAir.accept(payload)));
        ClimateApi climate = ClimateApi.get();
        climate.registerModifier(FrostWarmth.ID, FrostWarmth.INSTANCE);
        climate.registerPlaceCondition(AcidRain.ID, AcidRain.INSTANCE::falls);
        NeoForge.EVENT_BUS.addListener(Burning::onDataMaps);
        NeoForge.EVENT_BUS.addListener(LoadedChunks::onLoad);
        NeoForge.EVENT_BUS.addListener(LoadedChunks::onUnload);
        NeoForge.EVENT_BUS.addListener(LoadedChunks::onStopping);
        NeoForge.EVENT_BUS.addListener(AcidRain.INSTANCE::onCropGrow);
        // Low, so Kern knows the weather of this tick.
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, DunstMod::onServerTick);
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent event) -> {
            // Otherwise Kern explains under the same command why nothing works.
            if (climate.isActive()) {
                AirCommand.register(event.getDispatcher());
            }
        });
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent event) -> report(climate));
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> AirSync.INSTANCE.forget());
    }

    private static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (!ClimateApi.get().isActive() || !server.tickRateManager().runsNormally()) {
            return; // nothing burns while the game is frozen
        }
        ticks++;
        boolean isDue = ticks % INTERVAL == 0;
        boolean isOn = AirRules.INSTANCE.isOn();
        if (isOn || isDue) {
            for (ServerLevel level : server.getAllLevels()) {
                if (AirRules.hasAir(level) && !isOn) {
                    AirClockData.of(level.getDataStorage()).interrupt(); // or rain could be acid at once later
                } else if (AirRules.hasAir(level)) {
                    if (isDue) {
                        AirClockData.of(level.getDataStorage())
                                .advance(INTERVAL, ClimateApi.get().conditions(level).contains(ClimateApi.RAIN));
                    }
                    LoadedChunks.tick(level, ticks);
                }
            }
        }
        if (isDue) {
            AirSync.INSTANCE.tick(server.getPlayerList().getPlayers());
        }
    }

    /** Once at the start of a server, for its owner. */
    static void report(ClimateApi climate) {
        if (climate.isActive() && AirRules.hasOtherMod() && DunstConfig.SMOKE.getAsBoolean()) {
            LogUtils.getLogger().info("Dunst makes no smoke, because Pollution of the Realms decides about the air.");
        }
    }
}
