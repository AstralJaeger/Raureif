package io.github.astraljaeger.raureif.hitze.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import net.minecraft.advancements.CriterionTrigger;
import net.minecraft.core.registries.Registries;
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

/** Entry point of Raureif: Hitze. */
@Mod(HitzeMod.ID)
public final class HitzeMod {
    public static final String ID = "raureif_hitze";

    /** Raise this when a payload changes. Client and server must have the same one to connect. */
    private static final String NETWORK_VERSION = "3";

    public HitzeMod(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.SERVER, HitzeConfig.SPEC);
        DeferredRegister<AttachmentType<?>> attachments =
                DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, ID);
        attachments.register(ExposureData.NAME, () -> ExposureData.TYPE);
        attachments.register(modBus);
        DeferredRegister<CriterionTrigger<?>> triggers = DeferredRegister.create(Registries.TRIGGER_TYPE, ID);
        triggers.register("exposure", () -> ExposureTrigger.INSTANCE);
        triggers.register("animal_bred", () -> AnimalBredTrigger.INSTANCE);
        triggers.register(modBus);
        modBus.addListener((RegisterPayloadHandlersEvent event) -> event.registrar(NETWORK_VERSION)
                .playToClient(
                        ExposurePayload.TYPE,
                        ExposurePayload.STREAM_CODEC,
                        (payload, context) -> ClientExposure.accept(payload))
                .playToClient(
                        ComfortPayload.TYPE,
                        ComfortPayload.STREAM_CODEC,
                        (payload, context) -> ClientComfort.accept(payload)));
        modBus.addListener((RegisterDataMapTypesEvent event) -> {
            event.register(AnimalClimate.DATA_MAP);
            event.register(Protection.DATA_MAP);
        });
        Linings.register(modBus);
        Exposures exposures = Exposures.INSTANCE;
        NeoForge.EVENT_BUS.addListener(exposures::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, exposures::onDeath);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, exposures::onGameModeChange);
        NeoForge.EVENT_BUS.addListener(exposures::onDrink);
        NeoForge.EVENT_BUS.addListener(ExposureDamage::onDamage);
        NeoForge.EVENT_BUS.addListener(Animals.INSTANCE::onTick);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, AnimalBredTrigger.INSTANCE::onBaby);
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent event) -> {
            // Otherwise Kern explains under the same command why nothing works.
            if (ClimateApi.get().isActive()) {
                WarmthCommand.register(event.getDispatcher());
            }
        });
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent event) -> {
            if (exposures.isOn()) {
                HungerMixinPlugin.warnIfMissing();
            }
            if (ClimateApi.get().isActive()) {
                OtherTemperatureMods.report();
            }
        });
    }
}
