package io.github.astraljaeger.raureif.kern.platform;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.event.AddPackFindersEvent;

/**
 * A datapack with temperatures for biomes of the End. A pack of its own, because the same file in the resources of the tests
 * would replace the one of Kern instead of being added to it.
 */
@Mod(KernMod.ID)
public final class TestBiomes {
    public TestBiomes(IEventBus modBus) {
        modBus.addListener((AddPackFindersEvent event) -> event.addPackFinders(
                ResourceLocation.fromNamespaceAndPath(KernMod.ID, "gametest_pack"),
                PackType.SERVER_DATA,
                Component.literal("Raureif: Kern, biomes of the game tests"),
                PackSource.BUILT_IN,
                true,
                Pack.Position.TOP));
    }
}
