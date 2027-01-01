package io.github.astraljaeger.raureif.zeit.platform;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.github.astraljaeger.raureif.zeit.api.AgingApi;
import java.util.List;
import net.minecraft.advancements.critereon.BlockPredicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.AdventureModePredicate;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Axes and honeycomb, as a player uses them. */
@GameTestHolder(ZeitMod.ID)
@PrefixGameTestTemplate(false)
public final class ToolGameTests {
    private static final String TEMPLATE = "empty";

    private ToolGameTests() {}

    private static final BlockState BRICKS = Blocks.STONE_BRICKS.defaultBlockState();
    private static final BlockState MOSSY = Blocks.MOSSY_STONE_BRICKS.defaultBlockState();

    private static ServerPlayer player(AgingSession session, BlockPos pos, Item item) {
        ServerPlayer player = session.join(pos.offset(2, 0, 0));
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item, item == Items.HONEYCOMB ? 5 : 1));
        session.told(player);
        return player;
    }

    /** Aged by Zeit in a place where that can happen. */
    private static BlockPos aged(AgingSession session) {
        BlockPos pos = session.chosen(BRICKS, AgingKind.MOSSY);
        session.set(pos, MOSSY);
        return pos;
    }

    private static void assertBlock(GameTestHelper helper, AgingSession session, BlockPos pos, BlockState state, String name) {
        helper.assertValueEqual(session.level.getBlockState(pos), state, name);
    }

    @GameTest(template = TEMPLATE, batch = AgingSession.BATCH)
    public static void anAxeMakesAgedBlocksNew(GameTestHelper helper) {
        try (AgingSession session = new AgingSession(helper)) {
            BlockPos pos = aged(session);
            ServerPlayer player = player(session, pos, Items.IRON_AXE);
            ServerPlayer other = session.join(pos.offset(-2, 0, 0));
            session.sent(other, Object.class);
            helper.assertTrue(session.click(player, pos).consumesAction(), "the axe does nothing");
            assertBlock(helper, session, pos, BRICKS, "after the axe");
            helper.assertValueEqual(player.getMainHandItem().getDamageValue(), 1, "wear");
            helper.assertValueEqual(session.sent(player, ClientboundSoundPacket.class).size(), 1, "sounds for the player");
            helper.assertValueEqual(session.sent(other, ClientboundSoundPacket.class).size(), 1, "sounds for others");
            // Nothing is left to do.
            session.click(player, pos);
            assertBlock(helper, session, pos, BRICKS, "after a second click");
            helper.assertValueEqual(player.getMainHandItem().getDamageValue(), 1, "wear for nothing");

            session.set(pos, MOSSY);
            player.setGameMode(GameType.CREATIVE);
            session.click(player, pos);
            assertBlock(helper, session, pos, BRICKS, "in Creative");
            helper.assertValueEqual(player.getMainHandItem().getDamageValue(), 1, "wear in Creative");
            player.setGameMode(GameType.SPECTATOR);
            session.set(pos, MOSSY);
            session.click(player, pos);
            assertBlock(helper, session, pos, MOSSY, "for spectators");
        }
        helper.succeed();
    }

    /** With everything that belongs to a block, such as water and direction. */
    @GameTest(template = TEMPLATE, batch = AgingSession.BATCH)
    public static void anAxeKeepsPropertiesAndWorksOnCracks(GameTestHelper helper) {
        try (AgingSession session = new AgingSession(helper)) {
            BlockPos pos = session.at(8, 1, 8);
            ServerPlayer player = player(session, pos, Items.NETHERITE_AXE);
            player.setShiftKeyDown(true);
            BlockState stairs = Blocks.MOSSY_COBBLESTONE_STAIRS
                    .defaultBlockState()
                    .setValue(StairBlock.FACING, Direction.WEST)
                    .setValue(StairBlock.WATERLOGGED, true);
            session.set(pos, stairs);
            session.click(player, pos);
            assertBlock(helper, session, pos, AgingBlocks.change(stairs, Blocks.COBBLESTONE_STAIRS), "stairs");
            session.set(pos, Blocks.CRACKED_NETHER_BRICKS.defaultBlockState());
            session.click(player, pos);
            assertBlock(helper, session, pos, Blocks.NETHER_BRICKS.defaultBlockState(), "cracked bricks");
        }
        helper.succeed();
    }

    /** What a player has built from mossy blocks on purpose only changes while sneaking. */
    @GameTest(template = TEMPLATE, batch = AgingSession.BATCH)
    public static void placedMossNeedsSneaking(GameTestHelper helper) {
        try (AgingSession session = new AgingSession(helper)) {
            BlockPos pos = session.ignored(MOSSY);
            ServerPlayer player = player(session, pos, Items.IRON_AXE);
            session.click(player, pos);
            assertBlock(helper, session, pos, MOSSY, "without sneaking");
            helper.assertValueEqual(session.told(player), List.of("sneak"), "message");
            helper.assertValueEqual(player.getMainHandItem().getDamageValue(), 0, "wear");
            player.setShiftKeyDown(true);
            session.click(player, pos);
            assertBlock(helper, session, pos, BRICKS, "with sneaking");
            helper.assertValueEqual(player.getMainHandItem().getDamageValue(), 1, "wear");
            // A block that Zeit has aged stays its own, also if somebody has switched it off since then.
            BlockPos aged = aged(session);
            player.setShiftKeyDown(false);
            session.override(ZeitConfig.MOSS, false);
            session.override(ZeitConfig.AMOUNT, 0.0);
            session.click(player, aged);
            assertBlock(helper, session, aged, BRICKS, "after switching moss off");
        }
        helper.succeed();
    }

    /** The torch in the other hand is what the player wants to place. */
    @GameTest(template = TEMPLATE, batch = AgingSession.BATCH)
    public static void theOtherHandComesFirst(GameTestHelper helper) {
        try (AgingSession session = new AgingSession(helper)) {
            BlockPos pos = aged(session);
            ServerPlayer player = player(session, pos, Items.IRON_AXE);
            for (Item item : List.of(Items.TORCH, Items.SHIELD, Items.COBBLESTONE, Items.BREAD, Items.ENDER_PEARL)) {
                player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(item));
                helper.assertFalse(session.click(player, pos).consumesAction(), "the axe is used with " + item);
                assertBlock(helper, session, pos, MOSSY, "with " + item);
                helper.assertValueEqual(session.told(player), List.of(), "message with " + item);
            }
            player.setShiftKeyDown(true);
            session.click(player, pos);
            assertBlock(helper, session, pos, BRICKS, "with sneaking");
            // It never needs a click.
            player.setShiftKeyDown(false);
            player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.TOTEM_OF_UNDYING));
            session.set(pos, MOSSY);
            session.click(player, pos);
            assertBlock(helper, session, pos, BRICKS, "with a totem");
            // And an axe still does what it always did.
            session.set(pos, Blocks.OAK_LOG.defaultBlockState());
            session.click(player, pos);
            assertBlock(helper, session, pos, Blocks.STRIPPED_OAK_LOG.defaultBlockState(), "a log");
            session.set(pos, Blocks.WAXED_EXPOSED_COPPER.defaultBlockState());
            session.click(player, pos);
            assertBlock(helper, session, pos, Blocks.EXPOSED_COPPER.defaultBlockState(), "copper");
            session.click(player, pos);
            assertBlock(helper, session, pos, Blocks.COPPER_BLOCK.defaultBlockState(), "copper again");
        }
        helper.succeed();
    }

    private static AdventureModePredicate on(Block block) {
        return new AdventureModePredicate(
                List.of(BlockPredicate.Builder.block().of(block).build()), true);
    }

    @GameTest(template = TEMPLATE, batch = AgingSession.BATCH)
    public static void adventureModeDecides(GameTestHelper helper) {
        try (AgingSession session = new AgingSession(helper)) {
            BlockPos pos = aged(session);
            ServerPlayer player = player(session, pos, Items.IRON_AXE);
            player.setGameMode(GameType.ADVENTURE);
            session.click(player, pos);
            assertBlock(helper, session, pos, MOSSY, "axe in Adventure");
            player.getMainHandItem().set(DataComponents.CAN_PLACE_ON, on(Blocks.MOSSY_STONE_BRICKS));
            session.click(player, pos);
            assertBlock(helper, session, pos, BRICKS, "axe that may be used here");

            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.HONEYCOMB, 2));
            session.click(player, pos);
            helper.assertFalse(Honeycombs.isAt(session.level, pos), "honeycomb in Adventure");
            helper.assertValueEqual(player.getMainHandItem().getCount(), 2, "honeycomb");
            Honeycombs.add(session.level, pos);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_AXE));
            session.click(player, pos);
            helper.assertTrue(Honeycombs.isAt(session.level, pos), "taken off in Adventure");
            // Only the block itself counts, and not the one behind it.
            session.set(pos.south(), Blocks.DIRT.defaultBlockState());
            player.getMainHandItem().set(DataComponents.CAN_PLACE_ON, on(Blocks.DIRT));
            session.click(player, pos);
            helper.assertTrue(Honeycombs.isAt(session.level, pos), "taken off with an axe for another block");
            player.getMainHandItem().set(DataComponents.CAN_PLACE_ON, on(Blocks.STONE_BRICKS));
            session.click(player, pos);
            helper.assertFalse(Honeycombs.isAt(session.level, pos), "with an axe that may be used here");
        }
        helper.succeed();
    }

    /** Mods with claims cancel one of these. */
    @GameTest(template = TEMPLATE, batch = AgingSession.BATCH)
    public static void claimsAreRespected(GameTestHelper helper) {
        for (int kind = 0; kind < 3; kind++) {
            try (AgingSession session = new AgingSession(helper)) {
                BlockPos pos = aged(session);
                ServerPlayer player = player(session, pos, Items.IRON_AXE);
                String name;
                if (kind == 0) {
                    name = "right-click";
                    session.listen(PlayerInteractEvent.RightClickBlock.class, event -> event.setCanceled(true));
                } else if (kind == 1) {
                    name = "use of a tool";
                    session.listen(BlockEvent.BlockToolModificationEvent.class, event -> event.setCanceled(true));
                } else {
                    name = "placing";
                    session.listen(BlockEvent.EntityPlaceEvent.class, event -> event.setCanceled(true));
                }
                session.click(player, pos);
                assertBlock(helper, session, pos, MOSSY, "with a cancelled " + name);
                helper.assertValueEqual(player.getMainHandItem().getDamageValue(), kind == 2 ? 1 : 0, "wear with a cancelled " + name); // as for logs
                if (kind == 0) {
                    player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.HONEYCOMB));
                    session.click(player, pos);
                    helper.assertFalse(Honeycombs.isAt(session.level, pos), "honeycomb in a claim");
                }
                if (kind < 2) {
                    Honeycombs.add(session.level, pos);
                    player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_AXE));
                    session.click(player, pos);
                    helper.assertTrue(Honeycombs.isAt(session.level, pos), "honeycomb taken off with a cancelled " + name);
                    helper.assertValueEqual(player.getMainHandItem().getDamageValue(), 0, "wear with honeycomb and a cancelled " + name);
                }
            }
        }
        helper.succeed();
    }

    // Honeycomb

    @GameTest(template = TEMPLATE, batch = AgingSession.BATCH)
    public static void honeycombKeepsEverythingAroundIt(GameTestHelper helper) {
        try (AgingSession session = new AgingSession(helper)) {
            session.hurry();
            BlockPos middle = session.at(8, 1, 8);
            session.fill(session.at(-2, 0, -2), session.at(18, 0, 18), BRICKS);
            session.set(middle, BRICKS);
            ServerPlayer player = player(session, middle, Items.HONEYCOMB);
            helper.assertTrue(session.click(player, middle).consumesAction(), "honeycomb does nothing");
            helper.assertValueEqual(player.getMainHandItem().getCount(), 4, "honeycomb after one use");
            helper.assertValueEqual(session.told(player), List.of("protected[8]"), "message");
            session.age(session.at(-2, 0, -2), session.at(18, 1, 18), 200);
            int aged = 0;
            for (BlockPos pos : BlockPos.betweenClosed(session.at(-2, 0, -2), session.at(18, 1, 18))) {
                if (AgingBlocks.origin(session.level.getBlockState(pos).getBlock()) != null) {
                    int far = Math.max(Math.abs(pos.getX() - middle.getX()), Math.abs(pos.getZ() - middle.getZ()));
                    helper.assertTrue(far > 8, "aged " + far + " blocks away");
                    helper.assertFalse(AgingApi.get().isProtected(session.level, pos), "protected " + far + " blocks away");
                    aged++;
                }
            }
            helper.assertTrue(aged > 0, "nothing ages around it");
            for (int y : new int[] {-8, 8}) {
                helper.assertTrue(AgingApi.get().isProtected(session.level, middle.above(y)), "protected at height " + y);
                helper.assertFalse(AgingApi.get().isProtected(session.level, middle.above(y + Integer.signum(y))), "too far at height " + y);
            }
            // A second one in the same area would be for nothing.
            for (BlockPos pos : List.of(middle, middle.offset(8, -1, 8))) {
                session.set(pos, BRICKS);
                session.click(player, pos);
                helper.assertValueEqual(player.getMainHandItem().getCount(), 4, "honeycomb for nothing");
                helper.assertValueEqual(session.told(player), List.of("protected_already[8]"), "message for the second");
            }
            // Beside it, it adds to the area.
            session.set(middle.offset(9, -1, 0), BRICKS);
            session.click(player, middle.offset(9, -1, 0));
            helper.assertValueEqual(player.getMainHandItem().getCount(), 3, "honeycomb beside the area");
            helper.assertTrue(AgingApi.get().isProtected(session.level, middle.offset(17, 0, 0)), "the new area");

            player.setGameMode(GameType.CREATIVE);
            session.set(middle.offset(0, 0, -9), MOSSY);
            session.click(player, middle.offset(0, 0, -9));
            helper.assertTrue(Honeycombs.isAt(session.level, middle.offset(0, 0, -9)), "in Creative, on moss");
            helper.assertValueEqual(player.getMainHandItem().getCount(), 3, "honeycomb in Creative");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = AgingSession.BATCH)
    public static void honeycombIsSavedWithItsChunk(GameTestHelper helper) {
        try (AgingSession session = new AgingSession(helper)) {
            LevelChunk chunk = session.chunk();
            for (int x : new int[] {0, 1}) {
                chunk.setUnsaved(false);
                Honeycombs.add(session.level, session.at(x, 0, 0));
                helper.assertTrue(chunk.isUnsaved(), "honeycomb " + x + " is not saved");
            }
            for (int x : new int[] {0, 1}) {
                chunk.setUnsaved(false);
                Honeycombs.remove(session.level, session.at(x, 0, 0));
                helper.assertTrue(chunk.isUnsaved(), "the end of honeycomb " + x + " is not saved");
            }
        }
        helper.succeed();
    }

    /** As for copper: first the honeycomb goes, then the age. */
    @GameTest(template = TEMPLATE, batch = AgingSession.BATCH)
    public static void anAxeTakesOffHoneycombFirst(GameTestHelper helper) {
        try (AgingSession session = new AgingSession(helper)) {
            BlockPos pos = aged(session);
            Honeycombs.add(session.level, pos);
            ServerPlayer player = player(session, pos, Items.IRON_AXE);
            session.click(player, pos);
            assertBlock(helper, session, pos, MOSSY, "after the first click");
            helper.assertFalse(Honeycombs.isAt(session.level, pos), "honeycomb after the first click");
            helper.assertValueEqual(session.told(player), List.of("not_protected"), "message");
            helper.assertValueEqual(player.getMainHandItem().getDamageValue(), 1, "wear");
            session.click(player, pos);
            assertBlock(helper, session, pos, BRICKS, "after the second click");
            Honeycombs.add(session.level, pos);
            Honeycombs.add(session.level, pos.north(3));
            session.click(player, pos);
            helper.assertValueEqual(session.told(player), List.of("still_protected"), "message with another one close by");
        }
        helper.succeed();
    }

    /** Only a player ends it. A building must not lose its protection without anybody noticing. */
    @GameTest(template = TEMPLATE, batch = AgingSession.BATCH)
    public static void onlyPlayersEndTheProtection(GameTestHelper helper) {
        try (AgingSession session = new AgingSession(helper)) {
            ServerLevel level = session.level;
            BlockPos pos = session.at(8, 1, 8);
            session.set(pos, BRICKS);
            Honeycombs.add(level, pos);
            // What WorldEdit, /fill and an explosion do.
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            helper.assertTrue(Honeycombs.isAt(level, pos), "after /setblock with air");
            session.set(pos, BRICKS);
            level.destroyBlock(pos, false);
            helper.assertTrue(Honeycombs.isAt(level, pos), "after an explosion");
            session.set(pos, BRICKS);
            session.set(pos.east(), Blocks.AIR.defaultBlockState());
            session.set(pos.east(2), Blocks.AIR.defaultBlockState());
            session.set(pos.west(), Blocks.AIR.defaultBlockState());
            level.setBlock(pos.east(), BRICKS, AgingRules.QUIETLY); // as if a piston had moved it
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), AgingRules.QUIETLY);
            helper.assertTrue(AgingApi.get().isProtected(level, pos.east()), "after a piston");
            // Somebody takes the block away, but a claim prevents it.
            level.setBlock(pos, BRICKS, AgingRules.QUIETLY);
            ServerPlayer player = player(session, pos, Items.IRON_PICKAXE);
            boolean[] claimed = {true};
            session.listen(BlockEvent.BreakEvent.class, event -> event.setCanceled(claimed[0]));
            player.gameMode.destroyBlock(pos);
            session.step(1);
            helper.assertTrue(Honeycombs.isAt(level, pos), "after a break that was cancelled");
            claimed[0] = false;
            // Other mods only ask in this way.
            NeoForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level, pos, BRICKS, player));
            session.step(1);
            helper.assertTrue(Honeycombs.isAt(level, pos), "after a question");
            ServerPlayer machine = session.join(pos, true);
            machine.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
            machine.gameMode.destroyBlock(pos);
            session.step(1);
            helper.assertTrue(level.getBlockState(pos).isAir() && Honeycombs.isAt(level, pos), "after a machine broke it");
            level.setBlock(pos, BRICKS, AgingRules.QUIETLY);
            player.gameMode.destroyBlock(pos);
            session.step(1);
            helper.assertFalse(Honeycombs.isAt(level, pos), "after a player broke it");
            helper.assertValueEqual(session.told(player), List.of("not_protected"), "message");
            helper.assertFalse(session.chunk().hasData(Honeycombs.TYPE), "empty data");
            session.level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(4))
                    .forEach(Entity::discard);
        }
        helper.succeed();
    }

    /** A machine cannot end it, and a click does only one thing. */
    @GameTest(template = TEMPLATE, batch = AgingSession.BATCH)
    public static void takingOffHoneycombIsOneClick(GameTestHelper helper) {
        try (AgingSession session = new AgingSession(helper)) {
            BlockPos pos = session.at(8, 1, 8);
            session.set(pos, BRICKS);
            Honeycombs.add(session.level, pos);
            ServerPlayer machine = session.join(pos.offset(2, 0, 0), true);
            machine.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_AXE));
            session.click(machine, pos);
            helper.assertTrue(Honeycombs.isAt(session.level, pos), "taken off by a machine");

            ServerPlayer player = player(session, pos, Items.IRON_AXE);
            ItemStack stones = new ItemStack(Items.COBBLESTONE, 2);
            player.setItemInHand(InteractionHand.OFF_HAND, stones);
            player.setShiftKeyDown(true);
            // What a client sends if nothing seems to happen with the first hand.
            session.click(player, pos);
            helper.assertFalse(Honeycombs.isAt(session.level, pos), "honeycomb after a click");
            session.click(player, pos, InteractionHand.OFF_HAND);
            helper.assertTrue(session.level.getBlockState(pos.north()).isAir(), "the same click has placed a block");
            ItemStack pearls = new ItemStack(Items.ENDER_PEARL, 2);
            player.setItemInHand(InteractionHand.OFF_HAND, pearls);
            player.gameMode.useItem(player, session.level, pearls, InteractionHand.OFF_HAND);
            helper.assertValueEqual(pearls.getCount(), 2, "the same click has thrown a pearl");
            player.setItemInHand(InteractionHand.OFF_HAND, stones);
            session.setTick(session.server.getTickCount() + 1);
            session.click(player, pos, InteractionHand.OFF_HAND);
            helper.assertTrue(session.level.getBlockState(pos.north()).is(Blocks.COBBLESTONE), "the next click places a block");
            session.level.setBlock(pos.north(), Blocks.AIR.defaultBlockState(), AgingRules.QUIETLY);
        }
        helper.succeed();
    }

    /** Nothing ages there, so honeycomb would be for nothing. */
    @GameTest(template = TEMPLATE, batch = AgingSession.BATCH)
    public static void honeycombIsNotUsedUpInTheNether(GameTestHelper helper) {
        try (AgingSession session = new AgingSession(helper)) {
            ServerLevel nether = session.server.getLevel(Level.NETHER);
            BlockPos pos = new BlockPos(8, 100, 8);
            for (int i = 0; i < 9; i++) {
                nether.getChunk(i / 3 - 1, i % 3 - 1); // what is not loaded counts as protected
            }
            BlockState before = nether.getBlockState(pos);
            session.later(() -> nether.setBlock(pos, before, AgingRules.QUIETLY));
            nether.setBlock(pos, Blocks.NETHER_BRICKS.defaultBlockState(), AgingRules.QUIETLY);
            ServerPlayer player = player(session, session.at(8, 1, 8), Items.HONEYCOMB);
            int count = player.getMainHandItem().getCount();
            BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.NORTH, pos, false);
            ItemStack honeycomb = player.getMainHandItem();
            honeycomb.useOn(new UseOnContext(nether, player, InteractionHand.MAIN_HAND, honeycomb, hit));
            helper.assertFalse(Honeycombs.isAt(nether, pos), "honeycomb in the Nether");
            helper.assertValueEqual(player.getMainHandItem().getCount(), count, "honeycomb that is left");
        }
        helper.succeed();
    }

    /** Copper keeps its own rule, and honeycomb does nothing on other blocks. */
    @GameTest(template = TEMPLATE, batch = AgingSession.BATCH)
    public static void honeycombOnOtherBlocksIsAsBefore(GameTestHelper helper) {
        try (AgingSession session = new AgingSession(helper)) {
            BlockPos pos = session.at(8, 1, 8);
            ServerPlayer player = player(session, pos, Items.HONEYCOMB);
            session.set(pos, Blocks.COPPER_BLOCK.defaultBlockState());
            session.click(player, pos);
            assertBlock(helper, session, pos, Blocks.WAXED_COPPER_BLOCK.defaultBlockState(), "copper");
            helper.assertValueEqual(player.getMainHandItem().getCount(), 4, "honeycomb");
            session.set(pos, Blocks.STONE.defaultBlockState());
            helper.assertFalse(session.click(player, pos).consumesAction(), "stone");
            helper.assertFalse(session.chunk().hasData(Honeycombs.TYPE), "data for copper or stone");
            AgingRules.setOtherMod(true);
            session.set(pos, BRICKS);
            helper.assertFalse(session.click(player, pos).consumesAction(), "next to Immersive Weathering");
        }
        helper.succeed();
    }

    // Data

    /** Worlds with this format exist, so this text must never change: 6 151 9, and 15 -64 0. */
    private static final String FORMAT_1 = "{version:1,places:[I;507919,563094]}";

    /** Of any kind, not only a compound. */
    private static Tag parse(String data) throws CommandSyntaxException {
        return new TagParser(new StringReader(data)).readValue();
    }

    private static void read(AgingSession session, LevelChunk chunk, String data) throws CommandSyntaxException {
        CompoundTag tag = new CompoundTag();
        tag.put(ZeitMod.ID + ":" + Honeycombs.NAME, parse(data));
        chunk.readAttachmentsFromNBT(session.level.registryAccess(), tag);
    }

    @GameTest(template = TEMPLATE, batch = AgingSession.BATCH)
    public static void readsTheFirstFormat(GameTestHelper helper) throws CommandSyntaxException {
        try (AgingSession session = new AgingSession(helper)) {
            LevelChunk chunk = session.chunk();
            read(session, chunk, FORMAT_1);
            ChunkPos pos = chunk.getPos();
            helper.assertTrue(Honeycombs.isAt(session.level, pos.getBlockAt(6, 151, 9)), "the first place");
            helper.assertTrue(Honeycombs.isAt(session.level, pos.getBlockAt(15, -64, 0)), "the second place");
            helper.assertFalse(Honeycombs.isAt(session.level, pos.getBlockAt(9, 151, 6)), "another place");
            helper.assertValueEqual(session.saved(chunk), TagParser.parseTag(FORMAT_1), "saved again");
        }
        helper.succeed();
    }

    /** Nobody knows what is protected then, so everything is, and a later version still finds its data. */
    @GameTest(template = TEMPLATE, batch = AgingSession.BATCH)
    public static void unknownDataProtectEverything(GameTestHelper helper) throws CommandSyntaxException {
        try (AgingSession session = new AgingSession(helper)) {
            session.hurry();
            LevelChunk chunk = session.chunk();
            for (String data : List.of(
                    "{version:2,places:[I;507919],more:1b}", "{places:[I;1]}", "{version:1}", "{version:1,places:[I;-5]}",
                    "{version:1,places:\"many\"}", "\"text\"", "[I;507919]")) {
                read(session, chunk, data);
                BlockPos pos = session.chosen(BRICKS, AgingKind.MOSSY);
                session.age(pos, pos, 200);
                assertBlock(helper, session, pos, BRICKS, "aged with " + data);
                helper.assertTrue(AgingApi.get().isProtected(session.level, session.at(-8, 0, 8)), "close to it with " + data);
                helper.assertFalse(AgingApi.get().isProtected(session.level, session.at(-9, 0, 8)), "far away with " + data);
                Honeycombs.add(session.level, pos);
                helper.assertValueEqual(
                        chunk.writeAttachmentsToNBT(session.level.registryAccess()).get(ZeitMod.ID + ":" + Honeycombs.NAME),
                        parse(data),
                        "saved again");
                BlockPos beside = session.at(-8, 0, 8);
                AgingRules.Kept kept = AgingRules.INSTANCE.keptIn(session.level, beside, 2);
                helper.assertTrue(kept.isKept(beside, BRICKS), "in the preview, close to it with " + data);
                helper.assertFalse(kept.isKept(beside.west(), BRICKS), "in the preview, far away with " + data);
            }
            chunk.removeData(Honeycombs.TYPE);
        }
        helper.succeed();
    }
}
