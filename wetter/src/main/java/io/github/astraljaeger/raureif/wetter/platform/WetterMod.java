package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.wetter.domain.WeatherEvent;
import net.minecraft.advancements.CriterionTrigger;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import net.neoforged.neoforge.registries.datamaps.RegisterDataMapTypesEvent;

/** Entry point of Raureif: Wetter. */
@Mod(WetterMod.ID)
public final class WetterMod {
    public static final String ID = "raureif_wetter";

    /** Raise this when a payload changes. Client and server must have the same one to connect. */
    private static final String NETWORK_VERSION = "2";

    public WetterMod(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.SERVER, WetterConfig.SPEC);
        DeferredRegister<AttachmentType<?>> attachments =
                DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, ID);
        attachments.register(FrozenWater.NAME, () -> FrozenWater.TYPE);
        attachments.register(GroundTime.NAME, () -> GroundTime.TYPE);
        attachments.register(modBus);
        DeferredRegister<CriterionTrigger<?>> triggers = DeferredRegister.create(Registries.TRIGGER_TYPE, ID);
        triggers.register("weather_event", () -> WeatherEventTrigger.INSTANCE);
        triggers.register("crop_planted", () -> CropPlantedTrigger.INSTANCE);
        triggers.register(modBus);
        modBus.addListener((RegisterDataMapTypesEvent event) -> event.register(PlantEntry.DATA_MAP));
        ClimateApi.get().registerWaterReport(ResourceLocation.fromNamespaceAndPath(ID, "ice"), new IceReport());
        ClimateApi.get().registerForecast(new WeatherForecast(ClimateApi.get()));
        modBus.addListener((RegisterPayloadHandlersEvent event) -> event.registrar(NETWORK_VERSION)
                .playToClient(
                        EventPayload.TYPE,
                        EventPayload.STREAM_CODEC,
                        (payload, context) -> ClientEvents.accept(payload))
                .playToClient(
                        SnowPayload.TYPE,
                        SnowPayload.STREAM_CODEC,
                        (payload, context) -> ClientSnow.accept(payload)));
        Frost.register(ClimateApi.get());
        Heatwave.register(ClimateApi.get());
        Blizzard.register(ClimateApi.get());
        // Low, so other mods decide first.
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, new CropGrowthListener(ClimateApi.get())::onCropGrow);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, new BoneMealListener(ClimateApi.get())::onBoneMeal);
        // First, so it sees the tree of the game before other mods change it. This also slows down mods that cancel
        // the event and grow their own tree, except if they do so in the event for a large tree at a single sapling.
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, new SaplingListener(ClimateApi.get())::onGrow);
        NeoForge.EVENT_BUS.addListener(new BeeListener(HiveRest.INSTANCE, HiveMixinPlugin::isApplied)::onTick);
        // Low, so Kern has moved the calendar before.
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, WeatherSchedules.INSTANCE::onServerTick);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, Snowfall.INSTANCE::onServerTick);
        NeoForge.EVENT_BUS.addListener(WaterIce.INSTANCE::onServerTick);
        NeoForge.EVENT_BUS.addListener(CatchUp.INSTANCE::onLoad);
        NeoForge.EVENT_BUS.addListener(CatchUp.INSTANCE::onUnload);
        NeoForge.EVENT_BUS.addListener(CatchUp.INSTANCE::onWatch);
        NeoForge.EVENT_BUS.addListener(CatchUp.INSTANCE::onLevelTick);
        NeoForge.EVENT_BUS.addListener(FrozenWater::onSave);
        NeoForge.EVENT_BUS.addListener(FrozenWater::onLoad);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, BucketListener::onUse);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, CropPlantedTrigger.INSTANCE::onPlace);
        NeoForge.EVENT_BUS.addListener(AnimalsNearIce::onDamage);
        NeoForge.EVENT_BUS.addListener(CatsByTheFire::onJoin);
        NeoForge.EVENT_BUS.addListener(CatsByTheFire::onDamage);
        NeoForge.EVENT_BUS.addListener(DogGoal::onJoin);
        NeoForge.EVENT_BUS.addListener(VillagersByTheFire::onJoin);
        NeoForge.EVENT_BUS.addListener(VillagersByTheFire::onDamage);
        NeoForge.EVENT_BUS.addListener(VillagersByTheFire::onStop);
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent event) -> {
            // Otherwise Kern explains under the same command why nothing works.
            if (ClimateApi.get().isActive()) {
                WetterCommands.register(event.getDispatcher());
            }
        });
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent event) -> {
            if (HiveRest.INSTANCE.isOn()) {
                HiveMixinPlugin.warnIfMissing();
            }
            if (ClimateApi.get().isActive() && WetterConfig.MAXIMUM.get(WeatherEvent.HEATWAVE).getAsInt() > 0) {
                FarmlandMixinPlugin.warnIfMissing();
            }
            if (ClimateApi.get().isActive() && WetterConfig.SNOW.getAsBoolean()) {
                SnowMixinPlugin.warnIfMissing();
                GroundMixinPlugin.warnIfMissing();
                SendingMixinPlugin.warnIfMissing();
            }
        });
    }
}
