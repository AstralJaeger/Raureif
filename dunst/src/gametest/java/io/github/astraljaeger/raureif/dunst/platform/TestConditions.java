package io.github.astraljaeger.raureif.dunst.platform;


import io.github.astraljaeger.raureif.dunst.api.AirApi;
import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.api.ClimateCondition;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.fml.common.Mod;

/** Frosts and filters as other mods would register them. All do nothing outside of the tests. */
@Mod(DunstMod.ID)
public final class TestConditions {
    static final ResourceLocation FROST = id("gametest_frost");
    static final ResourceLocation SECOND_FROST = id("gametest_second_frost");

    /** Degrees Celsius that they add, or 0 while they are not active. Kern notices it at the end of a tick. */
    static float frost;

    static float secondFrost;

    /** What the filter lets through. */
    static float filter = 1f;

    static boolean filterFails;

    static int asked;

    /** Questions to the filter that works. */
    static int counted;

    public TestConditions() {
        ClimateApi.get().registerCondition(FROST, condition(() -> frost));
        ClimateApi.get().registerCondition(SECOND_FROST, condition(() -> secondFrost));
        AirApi.get().registerFilter(id("gametest"), (level, source, smoke) -> {
            counted++;
            return smoke * filter;
        });
        AirApi.get().registerFilter(id("gametest_broken"), (level, source, smoke) -> {
            if (filterFails) {
                asked++;
                throw new IllegalStateException("on purpose, for a test");
            }
            return smoke;
        });
    }

    private interface Degrees {
        float now();
    }

    private static ClimateCondition condition(Degrees degrees) {
        return new ClimateCondition() {
            @Override
            public boolean isActive(ServerLevel level) {
                return degrees.now() != 0;
            }

            @Override
            public float offset(ServerLevel level, BlockPos pos) {
                return degrees.now();
            }
        };
    }

    static void reset() {
        frost = 0;
        secondFrost = 0;
        filter = 1;
        filterFails = false;
    }

    private static ResourceLocation id(String name) {
        return ResourceLocation.fromNamespaceAndPath(DunstMod.ID, name);
    }
}
