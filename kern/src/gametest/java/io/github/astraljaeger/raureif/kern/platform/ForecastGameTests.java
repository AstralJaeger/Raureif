package io.github.astraljaeger.raureif.kern.platform;

import io.github.astraljaeger.raureif.kern.api.Forecast;
import io.github.astraljaeger.raureif.kern.application.Forecasts;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Who may know the weather to come. The real one comes from Wetter, so these use registries of their own. */
@GameTestHolder(KernMod.ID)
@PrefixGameTestTemplate(false)
public final class ForecastGameTests {
    private static final String TEMPLATE = "empty";
    private static final Forecast HAIL = new Forecast(
            ResourceLocation.fromNamespaceAndPath("yourmod", "hail"),
            Component.literal("Hail"),
            Forecast.Kind.STORM,
            true,
            true,
            100,
            200,
            300);

    private ForecastGameTests() {}

    @GameTest(template = TEMPLATE)
    public static void onlyOneModPlansTheWeather(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Forecasts forecasts = new Forecasts();
        helper.assertFalse(forecasts.isKnown(), "nobody knows it at first");
        helper.assertTrue(forecasts.upcoming(level, BlockPos.ZERO, 1_000) == null, "nobody to ask");
        forecasts.register((where, pos, until) -> until < HAIL.warning() ? List.of() : List.of(HAIL));
        helper.assertTrue(forecasts.isKnown(), "one knows it");
        helper.assertValueEqual(forecasts.upcoming(level, BlockPos.ZERO, 99), List.of(), "too early");
        helper.assertValueEqual(forecasts.upcoming(level, BlockPos.ZERO, 100), List.of(HAIL), "with the warning");
        try {
            forecasts.register((where, pos, until) -> List.of());
        } catch (IllegalStateException e) {
            helper.assertValueEqual(forecasts.upcoming(level, BlockPos.ZERO, 100), List.of(HAIL), "the first one stays");
            helper.succeed();
            return;
        }
        helper.fail("two plans at once");
    }

    @GameTest(template = TEMPLATE)
    public static void aForecastThatFailsIsNotAskedAgain(GameTestHelper helper) {
        int[] asked = new int[1];
        Forecasts forecasts = new Forecasts();
        forecasts.register((where, pos, until) -> {
            asked[0]++;
            throw new NoSuchMethodError("on purpose, for a test");
        });
        for (int i = 0; i < 3; i++) {
            helper.assertTrue(forecasts.upcoming(helper.getLevel(), BlockPos.ZERO, 0) == null, "answer");
        }
        helper.assertValueEqual(asked[0], 1, "questions");
        helper.assertFalse(forecasts.isKnown(), "nobody knows it any more");
        helper.succeed();
    }
}
