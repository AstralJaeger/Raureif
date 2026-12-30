package io.github.astraljaeger.raureif.zeit.platform;

import io.github.astraljaeger.raureif.zeit.api.AgingApi;
import io.github.astraljaeger.raureif.zeit.api.AgingProtection;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

/** Loaded by {@link AgingApi#get()} through the service file. */
public final class AgingApiImpl implements AgingApi {
    @Override
    public boolean isActive() {
        return AgingRules.INSTANCE.isOn();
    }

    @Override
    public Optional<BlockState> next(ServerLevel level, BlockPos pos) {
        AgingRules rules = AgingRules.INSTANCE;
        LevelChunk chunk = AgingRules.chunk(level, pos);
        if (chunk == null || !rules.isOn() || !AgingRules.hasAging(level)) {
            return Optional.empty();
        }
        BlockState state = chunk.getBlockState(pos);
        AgingBlocks.Forms forms = AgingBlocks.forms(state.getBlock());
        AgingRules.Plan plan = forms == null ? null : rules.plan(level, pos, forms);
        return plan == null || !rules.isPossible(level, plan) || rules.keptBy(level, pos, state) != null
                ? Optional.empty()
                : Optional.of(AgingBlocks.change(state, forms.of(plan.kind())));
    }

    @Override
    public Optional<BlockState> renewed(BlockState state) {
        AgingBlocks.Origin origin = AgingBlocks.origin(state.getBlock());
        return origin == null ? Optional.empty() : Optional.of(AgingBlocks.change(state, origin.block()));
    }

    @Override
    public boolean isProtected(ServerLevel level, BlockPos pos) {
        LevelChunk chunk = AgingRules.chunk(level, pos);
        return chunk == null
                || Honeycombs.protecting(level, pos) != null
                || AgingRules.INSTANCE.protections.isProtected(level, pos, chunk.getBlockState(pos));
    }

    @Override
    public void registerProtection(ResourceLocation id, AgingProtection protection) {
        AgingRules.INSTANCE.protections.register(id, protection);
    }
}
