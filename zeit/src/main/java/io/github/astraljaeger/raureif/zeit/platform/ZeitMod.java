package io.github.astraljaeger.raureif.zeit.platform;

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
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import net.neoforged.neoforge.registries.datamaps.RegisterDataMapTypesEvent;

/** Entry point of Raureif: Zeit. It adds no blocks or items, so a world stays an ordinary one without it. */
@Mod(ZeitMod.ID)
public final class ZeitMod {
    public static final String ID = "raureif_zeit";

    /** Ticks since the game was started. Only decides which chunks have their turn. */
    private static long ticks;

    public ZeitMod(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.SERVER, ZeitConfig.SPEC);
        DeferredRegister<AttachmentType<?>> attachments =
                DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, ID);
        attachments.register(Honeycombs.NAME, () -> Honeycombs.TYPE);
        attachments.register(LoadedChunks.NAME, () -> LoadedChunks.TYPE);
        attachments.register(modBus);
        DeferredRegister<CriterionTrigger<?>> triggers = DeferredRegister.create(Registries.TRIGGER_TYPE, ID);
        triggers.register("block_aged", () -> AgingRules.BLOCK_AGED);
        triggers.register("protected", () -> Tools.PROTECTED);
        triggers.register(modBus);
        modBus.addListener((RegisterDataMapTypesEvent event) -> event.register(AgingPath.DATA_MAP));
        ClimateApi climate = ClimateApi.get();
        NeoForge.EVENT_BUS.addListener(AgingBlocks::onDataMaps);
        NeoForge.EVENT_BUS.addListener(LoadedChunks::onLoad);
        NeoForge.EVENT_BUS.addListener(LoadedChunks::onUnload);
        // Low, so that everybody else can say no first.
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, Tools::onUse);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, Tools::onUseInAir);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, Tools::onScrape);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, Tools::onBreak);
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> tick(event.getServer()));
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent event) -> {
            // Otherwise Kern explains under the same command why nothing works.
            if (climate.isActive()) {
                AgingCommand.register(event.getDispatcher());
            }
        });
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent event) -> report(climate));
        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent event) -> Tools.endBroken());
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> Shown.INSTANCE.forget());
    }

    static void tick(MinecraftServer server) {
        Tools.endBroken();
        Shown.INSTANCE.tick(server);
        if (!AgingRules.INSTANCE.isOn() || !server.tickRateManager().runsNormally()) {
            return;
        }
        ticks++;
        for (ServerLevel level : server.getAllLevels()) {
            if (AgingRules.hasAging(level) && !AgingRules.isFrozen(level)) {
                LoadedChunks.tick(level, ticks);
            }
        }
    }

    /** Once at the start of a server, for its owner. */
    static void report(ClimateApi climate) {
        if (climate.isActive() && AgingRules.hasOtherMod()) {
            LogUtils.getLogger().info("Zeit does nothing, because Immersive Weathering lets blocks age.");
        }
    }
}
