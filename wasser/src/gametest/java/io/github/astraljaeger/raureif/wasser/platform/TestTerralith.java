package io.github.astraljaeger.raureif.wasser.platform;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.event.AddPackFindersEvent;
import net.neoforged.neoforge.gametest.GameTestHooks;

/**
 * Biomes with the names and numbers of Terralith, but nothing in them. Only the server for tests has them, so that they never
 * replace the real ones if somebody plays with Terralith in the development environment.
 */
@Mod(WasserMod.ID)
public final class TestTerralith {
    public TestTerralith(IEventBus modBus) {
        if (!GameTestHooks.isGametestServer()) {
            return;
        }
        if (ModList.get().isLoaded("terralith")) {
            return; // in the project packtest, where the real biomes are
        }
        modBus.addListener((AddPackFindersEvent event) -> event.addPackFinders(
                ResourceLocation.fromNamespaceAndPath(WasserMod.ID, "gametest_terralith"),
                PackType.SERVER_DATA,
                Component.literal("Raureif: Wasser, stand-ins for Terralith"),
                PackSource.BUILT_IN,
                true,
                Pack.Position.TOP));
    }
}
