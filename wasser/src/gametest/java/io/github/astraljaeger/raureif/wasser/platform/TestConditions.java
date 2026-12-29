package io.github.astraljaeger.raureif.wasser.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.wasser.api.WaterApi;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.common.Mod;

/** A heat and a protection as other mods would register them. Both do nothing outside of the tests. */
@Mod(WasserMod.ID)
public final class TestConditions {
    static final ResourceLocation HEAT = id("gametest_heat");

    /** Kern notices it at the end of a tick. */
    static boolean hot;

    /** Water that is protected, or null. */
    static BlockPos protectedWater;

    static boolean protectionFails;

    static int asked;

    public TestConditions() {
        ClimateApi.get().registerCondition(HEAT, level -> hot);
        WaterApi.get().registerProtection(id("gametest"), (level, source) -> source.equals(protectedWater));
        WaterApi.get().registerProtection(id("gametest_broken"), (level, source) -> {
            if (protectionFails) {
                asked++;
                throw new IllegalStateException("on purpose, for a test");
            }
            return false;
        });
    }

    static void reset() {
        hot = false;
        protectedWater = null;
        protectionFails = false;
    }

    private static ResourceLocation id(String name) {
        return ResourceLocation.fromNamespaceAndPath(WasserMod.ID, name);
    }
}
