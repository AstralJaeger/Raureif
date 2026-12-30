package io.github.astraljaeger.raureif.kern.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.api.ClimateCondition;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.neoforged.fml.common.Mod;
import org.jetbrains.annotations.Nullable;

/** Conditions as other mods could add them. They only exist in development, and stay inactive outside of the tests. */
@Mod(KernMod.ID)
public final class TestConditions {
    static final TestCondition WARM = new TestCondition("gametest_warm");
    static final TestCondition COLD = new TestCondition("gametest_cold");
    static final ResourceLocation PLACE = ResourceLocation.fromNamespaceAndPath(KernMod.ID, "gametest_place");

    /** The only position where {@link #PLACE} is active, or null. */
    static @Nullable BlockPos place;

    public TestConditions() {
        for (TestCondition condition : new TestCondition[] {WARM, COLD}) {
            ClimateApi.get().registerCondition(condition.id, condition);
        }
        ClimateApi.get().registerPlaceCondition(PLACE, (level, pos) -> pos.equals(place));
    }

    /** Does what the test sets. */
    static final class TestCondition implements ClimateCondition {
        final ResourceLocation id;
        ClimateCondition behaviour;
        int timesAsked;

        TestCondition(String name) {
            id = ResourceLocation.fromNamespaceAndPath(KernMod.ID, name);
            reset();
        }

        void reset() {
            behaviour = level -> false;
            timesAsked = 0;
        }

        /** Only in the overworld. */
        void start(float offset) {
            start(offset, false);
        }

        void start(float offset, boolean dangerous) {
            behaviour = new ClimateCondition() {
                @Override
                public boolean isActive(ServerLevel level) {
                    return level.dimension() == Level.OVERWORLD;
                }

                @Override
                public float offset(ServerLevel level, BlockPos pos) {
                    return offset;
                }

                @Override
                public boolean isDangerous() {
                    return dangerous;
                }
            };
        }

        @Override
        public boolean isActive(ServerLevel level) {
            timesAsked++;
            return behaviour.isActive(level);
        }

        @Override
        public float offset(ServerLevel level, BlockPos pos) {
            return behaviour.offset(level, pos);
        }

        @Override
        public boolean isDangerous() {
            return behaviour.isDangerous();
        }
    }
}
