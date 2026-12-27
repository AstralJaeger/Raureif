package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.registries.datamaps.RegisterDataMapTypesEvent;

/** Entry point of Raureif: Wetter. */
@Mod(WetterMod.ID)
public final class WetterMod {
    public static final String ID = "raureif_wetter";

    public WetterMod(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.SERVER, WetterConfig.SPEC);
        modBus.addListener((RegisterDataMapTypesEvent event) -> event.register(CropSpeeds.DATA_MAP));
        // Low, so other mods decide first.
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, new CropGrowthListener(ClimateApi.get())::onCropGrow);
    }
}
