package io.github.astraljaeger.raureif.wasser.platform;

import io.github.astraljaeger.raureif.kern.api.WaterReport;
import io.github.astraljaeger.raureif.wasser.domain.Supply;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;

/** What {@code /raureif water} of Kern says about limited water: how much the chunk has left, and what helps. */
final class RenewalReport implements WaterReport {
    private static final String PREFIX = "commands.raureif_wasser.water.";
    private static final int TICKS_PER_MINUTE = 1_200;

    @Override
    public List<Component> describe(ServerLevel level, BlockPos pos) {
        if (!WasserConfig.LIMITED.getAsBoolean()) {
            return List.of(text("switched_off"));
        }
        if (WaterRules.hasFlowingFluids()) {
            return List.of(text("flowing_fluids"));
        }
        if (!WaterRules.isCounting()) {
            return List.of(text("other_mod"));
        }
        LevelChunk chunk = level.getChunk(pos.getX() >> 4, pos.getZ() >> 4);
        if (BiomeWater.isEndless(chunk, pos)) {
            return List.of(text("endless_biome"));
        }
        BlockPos water = level.getFluidState(pos).is(WaterRules.LIMITED) ? pos : pos.below();
        List<BlockPos> feeding = SourceCount.feeding(level, water);
        // In a hole, the water around it tells what it is.
        BlockPos source = WaterRules.isSource(level, water) ? water : SourceCount.isHole(level, water) ? feeding.getFirst() : null;
        if (source != null) {
            if (WaterRules.INSTANCE.protections.isProtected(level, source)) {
                return List.of(text("protected"));
            }
            if (level.getData(LakeSizes.TYPE).isLargeNow(level, source)) {
                return List.of(text("large", WasserConfig.LARGE_FROM.getAsInt()));
            }
            if (feeding.size() >= 2 && WaterRules.isSmallestPool(level, feeding.getFirst(), water)) {
                return List.of(text("smallest_pool"));
            }
        }
        Supply supply = BiomeWater.supply(chunk);
        double left = WaterRules.left(level, chunk);
        List<Component> lines = new ArrayList<>();
        boolean isDrought = WaterRules.INSTANCE.isDrought(level);
        boolean isStopped = WaterRules.INSTANCE.isStopped(level, pos);
        if (!isStopped) {
            lines.add(text("here", (int) left, (int) supply.most()));
        }
        if (isDrought) {
            lines.add(text(isStopped ? "drought.stops" : "drought"));
            lines.add(text(Droughts.canRain(level) ? "drought.rain" : "drought.heat"));
        } else {
            lines.add(text("refill", perMinute(supply.perTick()), perMinute(supply.perTickOfRain())));
        }
        if (isDrought || left < BucketListener.LOW * supply.most()) {
            lines.add(text("advice", WasserConfig.LARGE_FROM.getAsInt()));
        }
        return lines;
    }

    /** Without decimals that say nothing. */
    private static String perMinute(float perTick) {
        String number = String.format(Locale.ROOT, "%.2f", perTick * TICKS_PER_MINUTE);
        return number.replaceAll("\\.?0+$", "");
    }

    private static Component text(String key, Object... arguments) {
        return Component.translatable(PREFIX + key, arguments);
    }
}
