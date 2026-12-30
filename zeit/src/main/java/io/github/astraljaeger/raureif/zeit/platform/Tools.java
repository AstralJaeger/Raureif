package io.github.astraljaeger.raureif.zeit.platform;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.advancements.critereon.PlayerTrigger;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundLevelEventPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.pattern.BlockInWorld;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.entity.player.UseItemOnBlockEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import org.jetbrains.annotations.Nullable;

/**
 * Axes and honeycomb, which do the same as for copper: an axe takes off honeycomb first, and makes a mossy or cracked block new
 * after that. Honeycomb keeps blocks as they are.
 *
 * <p>The change of a block goes through the axe itself, with its sound, wear and statistics, and all checks of the game and of
 * other mods. So it does what claims and the adventure mode say, and axes of other mods work too.
 */
final class Tools {
    /** For players who protect something with honeycomb. */
    static final PlayerTrigger PROTECTED = new PlayerTrigger();

    private static final String PREFIX = "message.raureif_zeit.";

    /** The last player who has taken off honeycomb, and when. */
    @Nullable
    private static UUID takenOffBy;

    private static int takenOffAt;

    private Tools() {}

    /**
     * Whether a player wants to use the axe and not what is in the other hand. That comes first, such as a torch, a shield or
     * food, because a click with the axe would take its turn. Only a totem never needs a click. Whoever sneaks always means the
     * axe.
     */
    private static boolean isMeant(Player player, ItemStack axe) {
        ItemStack other = player.getOffhandItem();
        return player.isSecondaryUseActive()
                || axe == other
                || other.isEmpty()
                || other.is(Items.TOTEM_OF_UNDYING);
    }

    /**
     * Whether this is the second half of a click that has taken off honeycomb. Clients do not know where honeycomb is, so they
     * go on with the other hand, and a torch there would be placed too.
     */
    private static boolean hasJustTakenOff(ServerPlayer player, InteractionHand hand) {
        return hand == InteractionHand.OFF_HAND
                && player.getUUID().equals(takenOffBy)
                && player.server.getTickCount() == takenOffAt;
    }

    /** The same for what is used without a block, such as an ender pearl or a bucket. */
    static void onUseInAir(PlayerInteractEvent.RightClickItem event) {
        if (event.getEntity() instanceof ServerPlayer player && hasJustTakenOff(player, event.getHand())) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.FAIL);
            player.containerMenu.sendAllDataToRemote();
        }
    }

    /** After the block itself had its turn, and after mods with claims had theirs. On both sides. */
    static void onUse(UseItemOnBlockEvent event) {
        Player player = event.getPlayer();
        if (player instanceof ServerPlayer real && hasJustTakenOff(real, event.getHand())) {
            event.cancelWithResult(ItemInteractionResult.FAIL);
            real.containerMenu.sendAllDataToRemote(); // the client believes that it has used up an item
            return;
        }
        if (event.getUsePhase() != UseItemOnBlockEvent.UsePhase.ITEM_AFTER_BLOCK
                || player == null
                || !AgingRules.INSTANCE.hasTools()) {
            return;
        }
        ItemStack stack = event.getItemStack();
        BlockPos pos = event.getPos();
        BlockState state = event.getLevel().getBlockState(pos);
        boolean comb = stack.is(Items.HONEYCOMB)
                && AgingBlocks.isKnown(state.getBlock())
                && AgingRules.hasSky(event.getLevel())
                && !(event.getLevel() instanceof ServerLevel level && !AgingRules.hasAging(level));
        boolean axe = stack.canPerformAction(ItemAbilities.AXE_SCRAPE) && isMeant(player, stack);
        if (!comb && !axe || !mayUse(player, stack, pos)) {
            return;
        }
        if (!(event.getLevel() instanceof ServerLevel level)) {
            // Only moves the hand. The server decides, because clients do not know which places can age.
            if (comb || AgingBlocks.origin(state.getBlock()) != null) {
                event.cancelWithResult(ItemInteractionResult.SUCCESS);
            }
        } else if (comb) {
            protect(level, pos, player, stack);
            event.cancelWithResult(ItemInteractionResult.SUCCESS);
        } else if (stack.canPerformAction(ItemAbilities.AXE_WAX_OFF)
                && !player.isFakePlayer()
                && Honeycombs.isAt(level, pos)
                // Asks mods with claims, as for copper.
                && EventHooks.onToolUse(state, event.getUseOnContext(), ItemAbilities.AXE_WAX_OFF, false) != null
                && Honeycombs.remove(level, pos)) {
            takenOffBy = player.getUUID();
            takenOffAt = level.getServer().getTickCount();
            level.playSound(null, pos, SoundEvents.AXE_WAX_OFF, SoundSource.BLOCKS, 1, 1);
            level.levelEvent(null, LevelEvent.PARTICLES_WAX_OFF, pos, 0);
            stack.hurtAndBreak(1, player, LivingEntity.getSlotForHand(event.getHand()));
            player.awardStat(Stats.ITEM_USED.get(stack.getItem()));
            tellRemoved(level, pos, player);
            event.cancelWithResult(ItemInteractionResult.SUCCESS);
        }
    }

    /** The same question as before an item is used on a block. In Adventure mode, the item must name this block. */
    private static boolean mayUse(Player player, ItemStack stack, BlockPos pos) {
        return player.mayBuild() || stack.canPlaceOnBlockInAdventureMode(new BlockInWorld(player.level(), pos, false));
    }

    private static void protect(ServerLevel level, BlockPos pos, Player player, ItemStack stack) {
        Honeycombs.Found before = Honeycombs.protecting(level, pos);
        if (before == null) {
            Honeycombs.add(level, pos);
            level.levelEvent(null, LevelEvent.PARTICLES_AND_SOUND_WAX_ON, pos, 0);
            player.awardStat(Stats.ITEM_USED.get(stack.getItem()));
            stack.consume(1, player);
            if (player instanceof ServerPlayer real) {
                PROTECTED.trigger(real);
            }
        }
        tell(player, before == null ? "protected" : "protected_already", Honeycombs.RADIUS);
        BlockPos middle = before == null ? pos : before.pos();
        if (player instanceof ServerPlayer real && middle != null) {
            Shown.INSTANCE.area(real, middle);
        }
    }

    private static void tellRemoved(ServerLevel level, BlockPos pos, Player player) {
        tell(player, Honeycombs.protecting(level, pos) == null ? "not_protected" : "still_protected");
    }

    /**
     * Called by every axe. Only answers for blocks that Zeit can have aged itself. For any other, such as a mossy block that a
     * player has placed on purpose, the player has to sneak.
     */
    static void onScrape(BlockEvent.BlockToolModificationEvent event) {
        BlockState state = event.getState();
        if (event.getItemAbility() != ItemAbilities.AXE_SCRAPE
                || event.getFinalState() != state
                || !(event.getLevel() instanceof ServerLevel level)
                || !AgingRules.INSTANCE.hasTools()) {
            return;
        }
        AgingBlocks.Origin origin = AgingBlocks.origin(state.getBlock());
        Player player = event.getPlayer();
        if (origin == null || player != null && !isMeant(player, event.getHeldItemStack())) {
            return;
        }
        BlockState renewed = AgingRules.INSTANCE.renewed(level, event.getPos(), state);
        if (renewed == null && player != null && player.isSecondaryUseActive()) {
            renewed = AgingBlocks.change(state, origin.block());
        }
        if (renewed != null) {
            event.setFinalState(renewed);
            showScraping(event, player);
        } else if (!event.isSimulated() && player != null) {
            tell(player, "sneak");
        }
    }

    /** The axe shows and plays this to everybody except the player, whose client did not know what would happen. */
    private static void showScraping(BlockEvent.BlockToolModificationEvent event, @Nullable Player player) {
        if (!event.isSimulated() && player instanceof ServerPlayer real && !real.isFakePlayer()) {
            real.playNotifySound(SoundEvents.AXE_SCRAPE, SoundSource.BLOCKS, 1, 1);
            real.connection.send(new ClientboundLevelEventPacket(LevelEvent.PARTICLES_SCRAPE, event.getPos(), 0, false));
        }
    }

    /** A block with honeycomb that a player is about to break. */
    private record Breaking(ServerLevel level, BlockPos pos, BlockState state, Player player) {}

    /** Until the end of the tick. */
    private static final List<Breaking> BREAKING = new ArrayList<>();

    /**
     * Honeycomb ends with its block, but only if a player breaks it, and not a machine. Other mods also ask in this way whether
     * a player may break a block, so only the end of the tick shows whether it is gone.
     */
    static void onBreak(BlockEvent.BreakEvent event) {
        if (event.getLevel() instanceof ServerLevel level
                && AgingRules.INSTANCE.hasTools()
                && !event.getPlayer().isFakePlayer()
                && Honeycombs.isAt(level, event.getPos())) {
            BREAKING.add(new Breaking(level, event.getPos().immutable(), event.getState(), event.getPlayer()));
        }
    }

    /** At the end of a tick, and before the server stops. */
    static void endBroken() {
        for (Breaking block : BREAKING) {
            if (Honeycombs.isAt(block.level, block.pos)
                    && !block.level.getBlockState(block.pos).is(block.state.getBlock())
                    && Honeycombs.remove(block.level, block.pos)) {
                tellRemoved(block.level, block.pos, block.player);
            }
        }
        BREAKING.clear();
    }

    private static void tell(Player player, String key, Object... arguments) {
        if (!player.isFakePlayer()) {
            player.displayClientMessage(Component.translatable(PREFIX + key, arguments), true);
        }
    }
}
