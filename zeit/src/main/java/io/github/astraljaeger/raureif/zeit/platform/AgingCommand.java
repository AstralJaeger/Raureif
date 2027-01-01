package io.github.astraljaeger.raureif.zeit.platform;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * {@code /raureif aging}: what will become of the block that a player looks at, and why. {@code preview} shows all blocks around
 * that will age. Both are for every player. Operators can also let everything age at once with {@code finish}, and undo it with
 * {@code restore}.
 */
final class AgingCommand {
    private static final String PREFIX = "commands.raureif_zeit.aging.";
    private static final int LARGEST_RADIUS = 32;

    /** Blocks that a player can look at. */
    private static final double SIGHT = 32;

    private AgingCommand() {}

    static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("raureif")
                .then(Commands.literal("aging")
                        .executes(context -> show(context.getSource()))
                        .then(Commands.literal("preview").executes(context -> preview(context.getSource())))
                        .then(Commands.literal("finish")
                                .requires(source -> source.hasPermission(Commands.LEVEL_GAMEMASTERS))
                                .then(Commands.argument("radius", IntegerArgumentType.integer(1, LARGEST_RADIUS))
                                        .executes(context -> finish(
                                                context.getSource(), IntegerArgumentType.getInteger(context, "radius")))))
                        .then(Commands.literal("restore")
                                .requires(source -> source.hasPermission(Commands.LEVEL_GAMEMASTERS))
                                .then(Commands.argument("radius", IntegerArgumentType.integer(1, LARGEST_RADIUS))
                                        .executes(context -> restore(
                                                context.getSource(), IntegerArgumentType.getInteger(context, "radius")))))));
    }

    /** @return false if nothing ages here at all, after saying why */
    private static boolean hasAging(CommandSourceStack source, ServerLevel level) {
        String reason = AgingRules.hasOtherMod()
                ? "other_mod"
                : !AgingRules.INSTANCE.isOn()
                        ? "switched_off"
                        : !AgingRules.hasAging(level) ? "no_aging" : null;
        if (reason != null) {
            send(source, reason);
        }
        return reason == null;
    }

    // One block

    /** @return 1 if the block will age, otherwise 0 */
    private static int show(CommandSourceStack source) throws CommandSyntaxException {
        // Not that of /execute in, because a player looks at a block in the own dimension.
        ServerLevel level = source.getEntity() instanceof ServerPlayer player ? player.serverLevel() : source.getLevel();
        BlockPos pos = target(source);
        if (!hasAging(source, level)) {
            // Axes and honeycomb still work while aging is switched off.
            if (AgingRules.INSTANCE.hasTools() && pos != null && AgingRules.chunk(level, pos) != null) {
                Honeycombs.Found found = Honeycombs.protecting(level, pos);
                if (found != null && found.pos() != null) {
                    describe(source, level, pos, AgingRules.Keeper.HONEYCOMB);
                }
            }
            return 0;
        }
        if (pos == null) {
            send(source, "look");
            return 0;
        }
        if (AgingRules.chunk(level, pos) == null) {
            throw BlockPosArgument.ERROR_NOT_LOADED.create(); // only possible with /execute
        }
        return describe(source, level, pos);
    }

    /** What a player looks at, and for everybody else the block that they stand on. */
    @Nullable
    private static BlockPos target(CommandSourceStack source) {
        if (source.getEntity() instanceof ServerPlayer player) {
            return isLoadedInSight(player)
                            && player.pick(SIGHT, 1, false) instanceof BlockHitResult hit
                            && hit.getType() == HitResult.Type.BLOCK
                    ? hit.getBlockPos()
                    : null;
        }
        return BlockPos.containing(source.getPosition().add(0, -0.2, 0));
    }

    /** Or the look would load chunks, or even generate them, and the server would wait for that. */
    private static boolean isLoadedInSight(ServerPlayer player) {
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(player.getViewVector(1).scale(SIGHT));
        return SectionPos.betweenClosedStream(
                        Mth.floor(Math.min(eye.x, end.x)) >> 4,
                        0,
                        Mth.floor(Math.min(eye.z, end.z)) >> 4,
                        Mth.floor(Math.max(eye.x, end.x)) >> 4,
                        0,
                        Mth.floor(Math.max(eye.z, end.z)) >> 4)
                .allMatch(section -> player.serverLevel().getChunkSource().getChunkNow(section.x(), section.z()) != null);
    }

    private static int describe(CommandSourceStack source, ServerLevel level, BlockPos pos) {
        AgingRules rules = AgingRules.INSTANCE;
        BlockState state = level.getBlockState(pos);
        Component name = state.getBlock().getName();
        AgingBlocks.Forms forms = AgingBlocks.forms(state.getBlock());
        AgingBlocks.Origin origin = AgingBlocks.origin(state.getBlock());
        AgingRules.Plan plan = null;
        if (origin != null) {
            send(source, rules.renewed(level, pos, state) == null ? "aged.placed" : "aged", name, origin.block().getName());
        } else if (forms == null) {
            send(source, "never", name);
        } else if (pos.getY() < AgingRules.LOWEST) {
            send(source, "low", name, AgingRules.LOWEST);
        } else if (AgingRules.look(level, pos) == null) {
            send(source, "covered", name);
        } else {
            plan = rules.plan(level, pos, forms);
        }
        AgingRules.Keeper keeper = rules.keptBy(level, pos, state);
        double rate = plan == null ? 0 : rules.usualRate(level, plan);
        boolean isOpen = forms != null && pos.getY() >= AgingRules.LOWEST && AgingRules.look(level, pos) != null;
        if (isOpen && plan == null) {
            send(source, "stays", name);
        } else if (isOpen && rate == 0) {
            send(source, "climate", name);
        } else if (isOpen && keeper == null) {
            long hours = Math.max(1, Math.round(1 / (rate * ZeitConfig.SPEED.getAsDouble())));
            send(source, plan.kind() == AgingKind.MOSSY ? "mossy" : "cracked", name, hours);
            send(source, "advice", Honeycombs.RADIUS);
        }
        if (keeper != null && (forms != null || origin != null && keeper == AgingRules.Keeper.HONEYCOMB)) {
            describe(source, level, pos, keeper);
        }
        return plan != null && rate > 0 && keeper == null ? 1 : 0;
    }

    private static void describe(CommandSourceStack source, ServerLevel level, BlockPos pos, AgingRules.Keeper keeper) {
        switch (keeper) {
            case NEIGHBOUR -> send(source, "kept.neighbour");
            case MACHINE -> send(source, "kept.machine", ZeitConfig.MACHINES.getAsInt());
            case OTHER_MOD -> send(source, "kept.other_mod");
            case HONEYCOMB -> {
                Honeycombs.Found found = Honeycombs.protecting(level, pos);
                if (found == null || found.pos() == null) {
                    send(source, "kept.unknown");
                    return;
                }
                send(source, "kept.honeycomb", found.pos().getX(), found.pos().getY(), found.pos().getZ());
                if (source.getEntity() instanceof ServerPlayer player) {
                    Shown.INSTANCE.area(player, found.pos());
                }
            }
        }
    }

    // Many blocks

    interface Visitor {
        void visit(BlockPos pos, BlockState state, AgingBlocks.Forms forms, AgingRules.Plan plan);
    }

    interface Any {
        void visit(BlockPos pos, BlockState state);
    }

    /** Blocks in a cube that can age and will. Without looking at what protects them. Never loads a chunk. */
    static void forEachAging(ServerLevel level, BlockPos middle, int radius, Visitor visitor) {
        forEach(level, middle, radius, (pos, state) -> {
            AgingBlocks.Forms forms = AgingBlocks.forms(state.getBlock());
            AgingRules.Plan plan = forms == null ? null : AgingRules.INSTANCE.plan(level, pos, forms);
            if (plan != null && AgingRules.INSTANCE.isPossible(level, plan)) {
                visitor.visit(pos.immutable(), state, forms, plan);
            }
        });
    }

    /** All blocks that are on the list, new or aged. Sections without any are left out at once. */
    private static void forEach(ServerLevel level, BlockPos middle, int radius, Any visitor) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int lowest = Math.max(middle.getY() - radius, AgingRules.LOWEST);
        if (lowest > middle.getY() + radius) {
            return; // deep below, and the stream would not end with corners in the wrong order
        }
        for (SectionPos place : SectionPos.betweenClosedStream(
                        middle.getX() - radius >> 4,
                        lowest >> 4,
                        middle.getZ() - radius >> 4,
                        middle.getX() + radius >> 4,
                        middle.getY() + radius >> 4,
                        middle.getZ() + radius >> 4)
                .toList()) {
            LevelChunk chunk = level.getChunkSource().getChunkNow(place.x(), place.z());
            int index = level.getSectionIndexFromSectionY(place.y());
            if (chunk == null || index < 0 || index >= chunk.getSectionsCount()) {
                continue;
            }
            LevelChunkSection section = chunk.getSection(index);
            if (section.hasOnlyAir() || !section.maybeHas(state -> AgingBlocks.isKnown(state.getBlock()))) {
                continue;
            }
            for (int i = 0; i < 4_096; i++) {
                pos.set(place.minBlockX() + (i & 15), place.minBlockY() + (i >> 8), place.minBlockZ() + (i >> 4 & 15));
                BlockState state = section.getBlockState(i & 15, i >> 8, i >> 4 & 15);
                if (pos.getY() >= lowest
                        && Math.abs(pos.getX() - middle.getX()) <= radius
                        && Math.abs(pos.getY() - middle.getY()) <= radius
                        && Math.abs(pos.getZ() - middle.getZ()) <= radius
                        && AgingBlocks.isKnown(state.getBlock())) {
                    visitor.visit(pos, state);
                }
            }
        }
    }

    private static int preview(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        if (!hasAging(source, player.serverLevel())) {
            return 0;
        }
        if (Shown.INSTANCE.isBusy(player)) {
            send(source, "preview.wait");
            return 0;
        }
        Shown.Preview preview = Shown.INSTANCE.preview(player);
        int all = preview.mossy() + preview.cracked();
        if (all == 0) {
            send(source, "preview.none", Shown.RADIUS);
        } else {
            send(source, "preview", Shown.RADIUS, preview.mossy(), preview.cracked());
            if (!preview.isComplete()) {
                send(source, "preview.most", Shown.MOST);
            }
        }
        return all;
    }

    /** @return the number of changed blocks */
    private static int finish(CommandSourceStack source, int radius) {
        ServerLevel level = source.getLevel();
        if (!hasAging(source, level)) {
            return 0;
        }
        int[] changed = new int[1];
        BlockPos middle = BlockPos.containing(source.getPosition());
        AgingRules.Kept kept = AgingRules.INSTANCE.keptIn(level, middle, radius);
        forEachAging(level, middle, radius, (pos, state, forms, plan) -> {
            if (!kept.isKept(pos, state) && AgingRules.INSTANCE.age(level, pos, state, forms, plan)) {
                changed[0]++;
            }
        });
        source.sendSuccess(() -> Component.translatable(PREFIX + "finish", changed[0], radius), true);
        return changed[0];
    }

    /** Leaves mossy blocks alone that Zeit cannot have aged, everything that is protected, and what a machine could need. */
    private static int restore(CommandSourceStack source, int radius) {
        if (AgingRules.hasOtherMod()) {
            send(source, "other_mod");
            return 0;
        }
        ServerLevel level = source.getLevel();
        int[] changed = new int[1];
        BlockPos middle = BlockPos.containing(source.getPosition());
        AgingRules.Kept kept = AgingRules.INSTANCE.keptIn(level, middle, radius);
        forEach(level, middle, radius, (pos, state) -> {
            BlockState renewed = AgingRules.INSTANCE.renewed(level, pos, state);
            if (renewed != null
                    && !kept.isKept(pos, state)
                    && level.setBlock(pos.immutable(), renewed, AgingRules.QUIETLY)) {
                changed[0]++;
            }
        });
        source.sendSuccess(() -> Component.translatable(PREFIX + "restore", changed[0], radius), true);
        return changed[0];
    }

    private static void send(CommandSourceStack source, String key, Object... arguments) {
        source.sendSuccess(() -> Component.translatable(PREFIX + key, arguments), false);
    }
}
