package io.github.astraljaeger.raureif.dunst.platform;


import io.github.astraljaeger.raureif.dunst.api.AcidRainStartingEvent;
import io.github.astraljaeger.raureif.dunst.api.AirApi;
import io.github.astraljaeger.raureif.dunst.domain.Stages;
import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.event.level.block.CropGrowEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** When rain is acid, and what it does to crops. Only Dunst is asked here, also in the run with all mods. */
@GameTestHolder(DunstMod.ID)
@PrefixGameTestTemplate(false)
public final class AcidRainGameTests {
    private static final String TEMPLATE = "empty";
    private static final BlockState WHEAT = Blocks.WHEAT.defaultBlockState();
    private static final int ATTEMPTS = 4_000;

    private AcidRainGameTests() {}

    /** The share of attempts to grow that Dunst lets through. */
    static double growth(AirSession session, BlockPos pos, BlockState crop) {
        int grown = 0;
        for (int i = 0; i < ATTEMPTS; i++) {
            CropGrowEvent.Pre event = new CropGrowEvent.Pre(session.level, pos, crop);
            AcidRain.INSTANCE.onCropGrow(event);
            grown += event.getResult() == CropGrowEvent.Pre.Result.DO_NOT_GROW ? 0 : 1;
        }
        return (double) grown / ATTEMPTS;
    }

    /** What mods hear that only know Kern. */
    private static boolean isAcidForKern(AirSession session, BlockPos pos) {
        return ClimateApi.get().isActiveAt(session.level, pos, ResourceLocation.parse("raureif_dunst:acid_rain"));
    }

    private static void assertGrowth(AirSession session, BlockPos pos, double expected, String when) {
        double growth = growth(session, pos, WHEAT);
        // Exact where nothing is left to chance.
        double most = expected == 1 || expected == 0 ? 0 : 0.04;
        SmokeGameTests.assertClose(session.helper, growth, expected, most, when);
    }

    @GameTest(template = TEMPLATE, batch = AirSession.BATCH)
    public static void smogMakesCropsSlower(GameTestHelper helper) {
        try (AirSession session = new AirSession(helper)) {
            BlockPos crop = session.at(8, 0, 8);
            session.setSmoke(200);
            assertGrowth(session, crop, 1, "without rain");
            session.setRain(true);
            session.step(60);
            assertGrowth(session, crop, 1, "in the first minute of rain");
            session.pass(AcidRain.WARNING);
            session.setSmoke(200);
            assertGrowth(session, crop, 0.5, "in smog");
            helper.assertTrue(isAcidForKern(session, crop.above()), "mods that only know Kern hear of it");
            helper.assertFalse(isAcidForKern(session, crop.below()), "in the ground");
            session.setSmoke(500);
            assertGrowth(session, crop, 0.25, "in heavy smog");
            session.setSmoke(100);
            assertGrowth(session, crop, 1, "in haze");
            session.setSmoke(500);
            session.override(DunstConfig.GROWTH_IN_HEAVY, 0.0);
            assertGrowth(session, crop, 0, "stopped by the setting");
            session.override(DunstConfig.GROWTH_IN_SMOG, 0.0);
            session.override(DunstConfig.GROWTH_IN_HEAVY, 1.0);
            assertGrowth(session, crop, 0, "never better than in smog");
            session.override(DunstConfig.ACID_RAIN, false);
            assertGrowth(session, crop, 1, "switched off");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = AirSession.BATCH)
    public static void whatProtectsCrops(GameTestHelper helper) {
        BlockPos[] crop = {null};
        Map<String, Consumer<AirSession>> protections = Map.of(
                "glass", session -> session.set(crop[0].above(4), Blocks.GLASS.defaultBlockState()),
                "leaves", session -> session.set(crop[0].above(2), Blocks.OAK_LEAVES.defaultBlockState()),
                "a desert", session -> session.setBiome(Biomes.DESERT),
                "the end of the rain", session -> session.setRain(false),
                "another chunk", session -> crop[0] = session.at(24, 0, 8),
                "an event", session -> session.listen(AcidRainStartingEvent.class, event -> event.setCanceled(true)));
        protections.forEach((name, protection) -> {
            try (AirSession session = new AirSession(helper)) {
                crop[0] = session.at(8, 0, 8);
                session.setSmoke(500);
                session.acidRain();
                session.setSmoke(500);
                protection.accept(session);
                assertGrowth(session, crop[0], 1, "with " + name);
                helper.assertFalse(AirApi.get().isInAcidRain(session.level, crop[0].above()), "in the API with " + name);
                helper.assertFalse(isAcidForKern(session, crop[0].above()), "in Kern with " + name);
            }
        });
        try (AirSession session = new AirSession(helper)) {
            session.setBiome(Biomes.SNOWY_PLAINS);
            session.command("raureif season set winter 19");
            session.setSmoke(500);
            session.acidRain();
            session.setSmoke(500);
            assertGrowth(session, session.at(8, 0, 8), 1, "in the snow");
        }
        helper.succeed();
    }

    /** Another mod that has decided about an attempt is right. */
    @GameTest(template = TEMPLATE, batch = AirSession.BATCH)
    public static void decisionsOfOtherModsStay(GameTestHelper helper) {
        try (AirSession session = new AirSession(helper)) {
            session.override(DunstConfig.GROWTH_IN_HEAVY, 0.0);
            session.setSmoke(500);
            session.acidRain();
            for (var result : List.of(CropGrowEvent.Pre.Result.GROW, CropGrowEvent.Pre.Result.DO_NOT_GROW)) {
                CropGrowEvent.Pre event = new CropGrowEvent.Pre(session.level, session.at(8, 0, 8), WHEAT);
                event.setResult(result);
                AcidRain.INSTANCE.onCropGrow(event);
                helper.assertValueEqual(event.getResult(), result, "decision");
            }
            // The game asks Dunst at all, and a rejected crop keeps its stage.
            BlockPos pos = session.at(8, 0, 8);
            session.set(pos.below(), Blocks.FARMLAND.defaultBlockState());
            session.set(pos, WHEAT);
            for (int i = 0; i < 300; i++) {
                WHEAT.randomTick(session.level, pos, session.level.getRandom());
            }
            helper.assertValueEqual(session.level.getBlockState(pos), WHEAT, "the crop");
            // It would have grown without the acid.
            session.setSmoke(0);
            for (int i = 0; i < 2_000 && session.level.getBlockState(pos).equals(WHEAT); i++) {
                WHEAT.randomTick(session.level, pos, session.level.getRandom());
            }
            helper.assertFalse(session.level.getBlockState(pos).equals(WHEAT), "the crop in clean air must grow");
        }
        helper.succeed();
    }

    /** One question per chunk and rain, also if nothing grows there. */
    @GameTest(template = TEMPLATE, batch = AirSession.BATCH)
    public static void otherModsHearOfItOnce(GameTestHelper helper) {
        try (AirSession session = new AirSession(helper)) {
            List<ChunkPos> asked = new ArrayList<>();
            session.listen(AcidRainStartingEvent.class, event -> asked.add(event.getChunk()));
            session.override(DunstConfig.SPREAD, 0.0);
            for (int rain = 1; rain <= 2; rain++) {
                session.setSmoke(1_500);
                session.setRain(true);
                session.step(40);
                helper.assertValueEqual(asked.size(), rain - 1, "in the first minute");
                session.minutes(4);
                assertGrowth(session, session.at(8, 0, 8), 0.25, "acid");
                helper.assertValueEqual(asked, Collections.nCopies(rain, session.chunk), "asked for");
                session.setRain(false);
                session.step(40);
            }
        }
        helper.succeed();
    }

    /** The smog that made the rain acid is washed out by it. */
    @GameTest(template = TEMPLATE, batch = AirSession.BATCH)
    public static void rainEndsTheSmog(GameTestHelper helper) {
        try (AirSession session = new AirSession(helper)) {
            for (int x = -2; x <= 2; x++) {
                for (int z = -2; z <= 2; z++) {
                    session.setSmoke(session.chunk(x, z), 200);
                }
            }
            session.acidRain();
            helper.assertTrue(AcidRain.INSTANCE.falls(session.level, session.chunk(), session.at(8, 1, 8)), "acid at first");
            session.minutes(20);
            helper.assertTrue(session.stage() < Stages.SMOG, "after 20 minutes: " + session.smoke());
            helper.assertFalse(AcidRain.INSTANCE.falls(session.level, session.chunk(), session.at(8, 1, 8)), "ordinary rain");
        }
        helper.succeed();
    }
}
