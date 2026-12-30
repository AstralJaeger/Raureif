package io.github.astraljaeger.raureif.weite.platform;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

/**
 * Entry point of Raureif: Weite. It only acts on the server and adds nothing that a client has to know. It needs no other mod of
 * the suite, and unlike them, it does not switch itself off next to another season mod: that would change the land of a world.
 */
@Mod(WeiteMod.ID)
public final class WeiteMod {
    public static final String ID = "raureif_weite";

    public WeiteMod(ModContainer container) {
        container.registerConfig(ModConfig.Type.COMMON, WeiteConfig.SPEC);
        NeoForge.EVENT_BUS.addListener((ServerAboutToStartEvent event) -> open(event.getServer()));
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> {
            WorldFactors.setCurrent(null);
            SearchLimit.forget(System::nanoTime);
        });
        NeoForge.EVENT_BUS.addListener((LevelEvent.Load event) -> {
            WorldFactors world = WorldFactors.current();
            if (world != null && event.getLevel() instanceof ServerLevel level) {
                world.loaded(level.dimension());
            }
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, MildStart::onCreateSpawn);
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent event) -> WeiteCommand.register(event.getDispatcher()));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) {
                WeiteCommand.warn(player);
            }
        });
    }

    /** Before the first dimension is there. */
    private static void open(MinecraftServer server) {
        WorldFactors.setCurrent(WorldFactors.open(
                server.getWorldPath(LevelResource.ROOT),
                server.getWorldData().overworldData().isInitialized(),
                WeiteConfig.factors(),
                WeiteConfig.dimensions()));
    }
}
