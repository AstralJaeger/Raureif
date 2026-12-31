package io.github.astraljaeger.raureif.benchmark;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Runs the {@link Benchmark} as the only test of a server for game tests, because that needs no player and no EULA. This mod
 * replaces the flat world of these servers by a usual one. It knows no class of Raureif, so it also runs without it.
 */
@Mod(BenchmarkMod.ID)
@GameTestHolder(BenchmarkMod.ID)
@PrefixGameTestTemplate(false)
public final class BenchmarkMod {
    static final String ID = "raureif_benchmark";

    @GameTest(template = "empty", timeoutTicks = Integer.MAX_VALUE)
    public static void benchmark(GameTestHelper helper) {
        Benchmark benchmark = new Benchmark(helper.getLevel());
        // Everything of Raureif is between these two.
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (ServerTickEvent.Pre event) -> benchmark.beginTick());
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (ServerTickEvent.Post event) -> benchmark.endTick());
        helper.succeedWhen(() -> helper.assertTrue(benchmark.isDone(), "still measuring"));
    }
}
