package io.github.astraljaeger.raureif.dunst.platform;


import io.github.astraljaeger.raureif.dunst.domain.Stages;
import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.api.ClimateModifier;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * Smoke keeps out a frost. It takes away a part of its cold and never more than all of it, so a place is never warmer than
 * without the frost. As everything else reads the temperature from Kern, crops, hives, ice, animals and players all follow.
 */
final class FrostWarmth implements ClimateModifier {
    static final FrostWarmth INSTANCE = new FrostWarmth();
    static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(DunstMod.ID, "smoke");

    private static final float IN_HAZE = 0.5f;
    private static final float IN_SMOG = 1f;

    /** The setting, and what it means. The setting is a new list after each change. */
    private List<? extends String> setting = List.of();

    private List<ResourceLocation> frosts = List.of();

    private FrostWarmth() {}

    /** Asked for every temperature, so it looks at the conditions first, which are hardly ever there. */
    @Override
    public float offset(ServerLevel level, BlockPos pos) {
        Set<ResourceLocation> conditions = ClimateApi.get().conditions(level);
        if (conditions.isEmpty() || !AirRules.INSTANCE.isOn() || !DunstConfig.FROST.getAsBoolean()) {
            return 0f;
        }
        float cold = 0f;
        for (ResourceLocation frost : frosts()) {
            if (conditions.contains(frost)) {
                cold += ClimateApi.get().conditionOffset(level, pos, frost);
            }
        }
        return cold < 0 ? -cold * share(level, pos) : 0f;
    }

    private static float share(ServerLevel level, BlockPos pos) {
        LevelChunk chunk = AirRules.chunk(level, pos.getX() >> 4, pos.getZ() >> 4);
        int stage = chunk == null || !chunk.hasData(ChunkAir.TYPE) ? Stages.CLEAR : AirRules.INSTANCE.stage(level, chunk);
        return stage >= Stages.SMOG ? IN_SMOG : stage == Stages.HAZE ? IN_HAZE : 0f;
    }

    private List<ResourceLocation> frosts() {
        List<? extends String> now = DunstConfig.FROSTS.get();
        if (now != setting) {
            setting = now;
            frosts = now.stream().map(ResourceLocation::parse).distinct().toList();
        }
        return frosts;
    }
}
