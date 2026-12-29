package io.github.astraljaeger.raureif.wasser.platform;

import com.mojang.logging.LogUtils;
import io.github.astraljaeger.raureif.kern.api.ClimateApi;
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
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import net.neoforged.neoforge.registries.datamaps.RegisterDataMapTypesEvent;

/** Entry point of Raureif: Wasser. It adds no blocks, items or fluids, so a world stays an ordinary one without it. */
@Mod(WasserMod.ID)
public final class WasserMod {
    public static final String ID = "raureif_wasser";

    /** Raise this when a payload changes. Client and server must have the same one to connect. */
    private static final String NETWORK_VERSION = "1";

    public WasserMod(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.SERVER, WasserConfig.SPEC);
        DeferredRegister<AttachmentType<?>> attachments =
                DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, ID);
        attachments.register(ChunkWater.NAME, () -> ChunkWater.TYPE);
        attachments.register(LakeSizes.NAME, () -> LakeSizes.TYPE);
        attachments.register(WaitingWater.NAME, () -> WaitingWater.TYPE);
        attachments.register(modBus);
        DeferredRegister<CriterionTrigger<?>> triggers = DeferredRegister.create(Registries.TRIGGER_TYPE, ID);
        triggers.register("water_used_up", () -> BucketListener.WATER_USED_UP);
        triggers.register("rain_after_drought", () -> Droughts.RAIN_AFTER_DROUGHT);
        triggers.register(modBus);
        modBus.addListener((RegisterDataMapTypesEvent event) -> event.register(BiomeWater.DATA_MAP));
        modBus.addListener((RegisterPayloadHandlersEvent event) -> event.registrar(NETWORK_VERSION)
                .playToClient(
                        DroughtPayload.TYPE,
                        DroughtPayload.STREAM_CODEC,
                        (payload, context) -> ClientWater.accept(payload))
                .playToClient(
                        BucketHint.TYPE, BucketHint.STREAM_CODEC, (payload, context) -> ClientWater.accept(payload)));
        ClimateApi climate = ClimateApi.get();
        climate.registerCondition(Droughts.ID, Droughts.INSTANCE::isDrought);
        climate.registerWaterReport(ResourceLocation.fromNamespaceAndPath(ID, "renewal"), new RenewalReport());
        // Late, so that it sees what other mods have allowed.
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, WaterRules.INSTANCE::onCreateSource);
        // Low, so Kern has moved the calendar before.
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, Droughts.INSTANCE::onServerTick);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, BucketListener.INSTANCE::onUse);
        NeoForge.EVENT_BUS.addListener(WaitingWater::onLoad);
        NeoForge.EVENT_BUS.addListener(WaitingWater::onUnload);
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent event) -> report(climate));
    }

    /** Once at the start of a server, for its owner. */
    static void report(ClimateApi climate) {
        if (!climate.isActive() || !WasserConfig.LIMITED.getAsBoolean()) {
            return;
        }
        if (WaterRules.hasFlowingFluids()) {
            LogUtils.getLogger().info("Water is not limited, because Flowing Fluids decides how it moves.");
        } else if (!WaterRules.isCounting()) {
            LogUtils.getLogger()
                    .warn("Water behaves as in the normal game, because another mod has changed how it flows.");
        }
    }
}
