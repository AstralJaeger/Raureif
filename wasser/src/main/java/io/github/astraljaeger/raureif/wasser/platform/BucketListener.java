package io.github.astraljaeger.raureif.wasser.platform;

import io.github.astraljaeger.raureif.wasser.platform.BucketHint.Kind;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.advancements.critereon.PlayerTrigger;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

/** Tells players who use an empty bucket that the water of a place runs out, and why there is none. Changes nothing. */
final class BucketListener {
    static final BucketListener INSTANCE = new BucketListener();

    /** For players who want water where nothing is left. */
    static final PlayerTrigger WATER_USED_UP = new PlayerTrigger();

    /** Ticks between two messages for the same player. */
    static final int PAUSE = 1_200;

    /** Below this share, a chunk runs low. */
    static final double LOW = 0.25;

    // By connection, which is forgotten when the player has left.
    private final Map<ServerGamePacketListenerImpl, Integer> told = new WeakHashMap<>();

    void onUse(PlayerInteractEvent.RightClickItem event) {
        if (!(event.getEntity() instanceof ServerPlayer player)
                || player.isFakePlayer()
                || player.connection == null
                || !isEmptyBucket(event.getItemStack())
                || !WaterRules.INSTANCE.isOn()) {
            return;
        }
        ServerLevel level = player.serverLevel();
        BucketHint hint = hint(level, player);
        if (hint == null) {
            return;
        }
        if (hint.kind() != Kind.LOW) {
            WATER_USED_UP.trigger(player);
        }
        tell(player, hint);
    }

    private static boolean isEmptyBucket(ItemStack stack) {
        return stack.getItem() instanceof BucketItem bucket && bucket.content == Fluids.EMPTY;
    }

    @Nullable
    private static BucketHint hint(ServerLevel level, ServerPlayer player) {
        // The same source that the bucket will take in a moment, or else a hole.
        BlockPos source = target(player, ClipContext.Fluid.SOURCE_ONLY);
        if (source != null && level.getFluidState(source).is(WaterRules.LIMITED)) {
            return hint(level, source);
        }
        BlockPos hole = target(player, ClipContext.Fluid.ANY);
        return hole != null && SourceCount.isHole(level, hole) ? hint(level, hole) : null;
    }

    /** Whether water comes back at a position, as the sources around it will be asked. */
    @Nullable
    @SuppressWarnings("deprecation") // The game asks isSolid for the same reason.
    private static BucketHint hint(ServerLevel level, BlockPos pos) {
        List<BlockPos> feeding = SourceCount.feeding(level, pos);
        BlockState below = level.getBlockState(pos.below());
        if (feeding.size() < 2
                || !below.isSolid() && !WaterRules.isSource(level, pos.below())
                || !level.getGameRules().getBoolean(GameRules.RULE_WATER_SOURCE_CONVERSION)) {
            return null; // it would not renew in the normal game either
        }
        BlockPos payer = null;
        int empty = 0;
        for (BlockPos source : feeding) {
            switch (WaterRules.INSTANCE.askWithout(level, source, pos)) {
                case FREE, UNKNOWN -> {
                    return null;
                }
                case PAID -> payer = payer == null ? source : payer; // the first one, as when it forms
                case EMPTY -> empty++;
            }
        }
        if (feeding.size() - empty < 2) {
            return new BucketHint(WaterRules.INSTANCE.isDrought(level) ? Kind.DROUGHT : Kind.EMPTY, 0);
        }
        LevelChunk chunk = level.getChunkAt(payer);
        double share = WaterRules.left(level, chunk) / BiomeWater.supply(chunk).most();
        return share < LOW && !WaterRules.isSmallestPool(level, payer, pos) && Boolean.FALSE.equals(WaterRules.isLarge(level, payer, pos))
                ? new BucketHint(Kind.LOW, (int) (100 * share))
                : null;
    }

    /** What a player looks at, as buckets see it. */
    @Nullable
    private static BlockPos target(ServerPlayer player, ClipContext.Fluid fluids) {
        Vec3 eyes = player.getEyePosition();
        Vec3 end = eyes.add(player.getViewVector(1).scale(player.blockInteractionRange()));
        BlockHitResult hit = player.level().clip(new ClipContext(eyes, end, ClipContext.Block.OUTLINE, fluids, player));
        return hit.getType() == HitResult.Type.BLOCK ? hit.getBlockPos() : null;
    }

    private void tell(ServerPlayer player, BucketHint hint) {
        int now = player.server.getTickCount();
        Integer last = told.get(player.connection);
        if (!WasserConfig.MESSAGES.getAsBoolean()
                || last != null && now - last < PAUSE
                || !player.connection.hasChannel(BucketHint.TYPE)) {
            return;
        }
        told.put(player.connection, now);
        PacketDistributor.sendToPlayer(player, hint);
    }
}
