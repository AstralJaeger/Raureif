package io.github.astraljaeger.raureif.wetter.platform;

import com.electronwill.nightconfig.core.file.FileWatcher;
import net.minecraft.gametest.framework.GameTestServer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.config.ModConfigs;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;

/**
 * Keeps the settings of a test as they are. NeoForge loads a settings file again a moment after it was written, which
 * is while the first tests run if there was no file before. That would overwrite what a test has set.
 */
@Mod(WetterMod.ID)
public final class TestSettings {
    public TestSettings() {
        NeoForge.EVENT_BUS.addListener((ServerAboutToStartEvent event) -> {
            if (event.getServer() instanceof GameTestServer) {
                for (ModConfig config : ModConfigs.getConfigSet(ModConfig.Type.SERVER)) {
                    FileWatcher.defaultInstance()
                            .removeWatchFuture(config.getFullPath())
                            .join();
                }
            }
        });
    }
}
