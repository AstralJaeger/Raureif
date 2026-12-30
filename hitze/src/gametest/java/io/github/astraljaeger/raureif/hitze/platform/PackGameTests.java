package io.github.astraljaeger.raureif.hitze.platform;

import io.github.astraljaeger.raureif.hitze.api.ExposureApi;
import io.github.astraljaeger.raureif.hitze.api.ComfortRange;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The entries for armour, next to the real mod. */
@GameTestHolder("raureif_packtest_machines")
@PrefixGameTestTemplate(false)
public final class PackGameTests {
    private static final List<String> SUIT = List.of("helmet", "bodyarmor", "pants", "boots");

    private PackGameTests() {}

    private static ItemStack piece(String name) {
        return new ItemStack(BuiltInRegistries.ITEM
                .getOptional(ResourceLocation.fromNamespaceAndPath("mekanism", "mekasuit_" + name))
                .orElseThrow());
    }

    @GameTest(template = "empty", batch = "gear", skyAccess = true)
    public static void aMekaSuitProtectsWhileItHasEnergy(GameTestHelper helper) {
        try (PlayerSession session = new PlayerSession(helper)) {
            ServerPlayer player = session.join();
            ItemStack[] suit = SUIT.stream().map(PackGameTests::piece).toArray(ItemStack[]::new);
            session.wear(player, suit);
            helper.assertValueEqual(ExposureApi.get().comfortRange(player), new ComfortRange(0, 32), "as it is crafted, without energy");
            helper.assertTrue(says(session, player), "/raureif warmth has to say that energy is missing");
            for (int i = 0; i < suit.length; i++) {
                IEnergyStorage storage = suit[i].getCapability(Capabilities.EnergyStorage.ITEM);
                helper.assertTrue(storage != null && storage.receiveEnergy(1_000, false) > 0, "no energy for " + suit[i]);
                helper.assertValueEqual(
                        ExposureApi.get().comfortRange(player),
                        new ComfortRange(-9 * (i + 1), 32 + 7 * (i + 1)),
                        "with energy in " + (i + 1) + " pieces");
            }
            helper.assertFalse(says(session, player), "all have energy");
        }
        helper.succeed();
    }

    private static boolean says(PlayerSession session, ServerPlayer player) {
        List<Component> answer = session.run(player, "raureif warmth");
        return answer.stream().anyMatch(line -> line.toString().contains("warmth.no_energy"));
    }
}
