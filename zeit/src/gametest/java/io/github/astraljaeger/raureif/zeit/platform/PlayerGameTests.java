package io.github.astraljaeger.raureif.zeit.platform;

import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.astraljaeger.raureif.zeit.example.AgingExample;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** What players see and can ask for, recipes, advancements and texts. */
@GameTestHolder(ZeitMod.ID)
@PrefixGameTestTemplate(false)
public final class PlayerGameTests {
    private static final String TEMPLATE = "empty";

    private PlayerGameTests() {}

    private static final BlockState BRICKS = Blocks.STONE_BRICKS.defaultBlockState();

    // The command

    private static List<String> ask(AgingSession session, ServerPlayer player, BlockPos pos) {
        player.setPos(pos.getX() + 0.5, pos.getY() + 1.2, pos.getZ() + 0.5);
        session.look(player, pos);
        return session.ask(player, 0, "raureif aging");
    }

    @GameTest(template = TEMPLATE, batch = AgingSession.BATCH)
    public static void theCommandSaysWhy(GameTestHelper helper) {
        try (AgingSession session = new AgingSession(helper)) {
            ServerPlayer player = session.join(session.at(8, 2, 8));
            String bricks = "[block.minecraft.stone_bricks";
            BlockPos moss = session.chosen(BRICKS, AgingKind.MOSSY);
            helper.assertValueEqual(
                    ask(session, player, moss), List.of("mossy" + bricks + ", 48]", "advice[8]"), "will turn mossy");
            session.override(ZeitConfig.SPEED, 2.0);
            helper.assertValueEqual(ask(session, player, moss).get(0), "mossy" + bricks + ", 24]", "twice as fast");
            session.set(moss.west(), Blocks.PISTON.defaultBlockState());
            helper.assertValueEqual(ask(session, player, moss), List.of("kept.neighbour"), "beside a piston");
            session.set(moss.west(), TestMachine.MACHINE.get().defaultBlockState());
            helper.assertValueEqual(ask(session, player, moss), List.of("kept.machine[8]"), "beside a machine");
            session.set(moss.west(), Blocks.AIR.defaultBlockState());
            TestMachine.isProtected = true;
            helper.assertValueEqual(ask(session, player, moss), List.of("kept.other_mod"), "protected by a mod");
            TestMachine.isProtected = false;
            BlockPos comb = moss.offset(2, 0, 0);
            Honeycombs.add(session.level, comb);
            helper.assertValueEqual(
                    ask(session, player, moss),
                    List.of("kept.honeycomb[" + comb.getX() + ", " + comb.getY() + ", " + comb.getZ() + "]"),
                    "protected by honeycomb");
            helper.assertFalse(Shown.INSTANCE.isEmpty(), "the area is shown");
            session.set(moss.west(), Blocks.PISTON.defaultBlockState());
            helper.assertTrue(ask(session, player, moss).get(0).startsWith("kept.honeycomb["), "honeycomb beside a piston");
            session.set(moss.west(), Blocks.AIR.defaultBlockState());
            session.override(ZeitConfig.MOSS, false);
            session.override(ZeitConfig.CRACKS, false);
            List<String> off = ask(session, player, moss);
            helper.assertTrue(
                    off.size() == 2 && off.get(0).equals("switched_off") && off.get(1).startsWith("kept.honeycomb["),
                    "honeycomb while nothing ages: " + off);
            session.override(ZeitConfig.MOSS, true);
            session.override(ZeitConfig.CRACKS, true);
            Honeycombs.remove(session.level, comb);
            session.set(moss, Blocks.MOSSY_STONE_BRICKS.defaultBlockState());
            helper.assertValueEqual(
                    ask(session, player, moss),
                    List.of("aged[block.minecraft.mossy_stone_bricks, block.minecraft.stone_bricks]"),
                    "aged");
            BlockPos cracks = session.chosen(BRICKS, AgingKind.CRACKED);
            helper.assertValueEqual(ask(session, player, cracks).get(0), "cracked" + bricks + ", 42]", "will crack");
            BlockPos never = session.ignored(BRICKS);
            helper.assertValueEqual(ask(session, player, never), List.of("stays" + bricks + "]"), "stays");
            BlockPos placed = session.ignored(Blocks.MOSSY_STONE_BRICKS.defaultBlockState());
            helper.assertValueEqual(
                    ask(session, player, placed),
                    List.of("aged.placed[block.minecraft.mossy_stone_bricks, block.minecraft.stone_bricks]"),
                    "placed");
            session.set(never, Blocks.STONE.defaultBlockState());
            helper.assertValueEqual(ask(session, player, never), List.of("never[block.minecraft.stone]"), "stone");
            session.set(never, BRICKS);
            session.fill(never.offset(-1, 4, -1), never.offset(1, 4, 1), Blocks.GLASS.defaultBlockState());
            helper.assertValueEqual(ask(session, player, never), List.of("covered" + bricks + "]"), "below glass");
            player.setXRot(-90);
            player.setPos(player.getX() + 4, player.getY() + 60, player.getZ());
            helper.assertValueEqual(session.ask(player, 0, "raureif aging"), List.of("look"), "the sky");
        }
        try (AgingSession session = new AgingSession(helper)) {
            session.setBiome(Biomes.DESERT);
            ServerPlayer player = session.join(session.at(8, 2, 8));
            BlockPos moss = session.chosen(BRICKS, AgingKind.MOSSY);
            helper.assertValueEqual(
                    ask(session, player, moss), List.of("climate[block.minecraft.stone_bricks]"), "moss in a desert");
            session.override(ZeitConfig.MOSS, false);
            session.override(ZeitConfig.CRACKS, false);
            helper.assertValueEqual(ask(session, player, moss), List.of("switched_off"), "switched off");
            AgingRules.setOtherMod(true);
            helper.assertValueEqual(ask(session, player, moss), List.of("other_mod"), "next to another mod");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = AgingSession.BATCH)
    public static void operatorsCanFinishAndRestore(GameTestHelper helper) {
        try (AgingSession session = new AgingSession(helper)) {
            session.override(ZeitConfig.AMOUNT, 8.0); // so that there is moss near the honeycomb, wherever in the world this is
            ServerPlayer player = session.join(session.at(8, 2, 8));
            for (String command : List.of("raureif aging finish 8", "raureif aging restore 8")) {
                List<String> answers = session.ask(player, 0, command);
                helper.assertTrue(answers.stream().noneMatch(line -> line.startsWith("finish") || line.startsWith("restore")), command + ": " + answers);
            }
            session.fill(session.at(0, 0, 0), session.at(15, 0, 15), BRICKS);
            BlockPos comb = session.at(0, 0, 0);
            Honeycombs.add(session.level, comb);
            Map<BlockPos, AgingKind> planned = new HashMap<>();
            for (BlockPos pos : BlockPos.betweenClosed(session.at(0, 0, 0), session.at(15, 0, 15))) {
                AgingRules.Plan plan = session.plan(pos);
                if (plan != null && (pos.getX() - comb.getX() > 8 || pos.getZ() - comb.getZ() > 8)) {
                    planned.put(pos.immutable(), plan.kind());
                }
            }
            // One that somebody has placed, and that Zeit would never age.
            BlockPos placed = BlockPos.betweenClosedStream(session.at(9, 0, 0), session.at(15, 0, 15))
                    .map(BlockPos::immutable)
                    .filter(pos -> session.plan(pos) == null)
                    .findFirst()
                    .orElseThrow();
            session.set(placed, Blocks.MOSSY_STONE_BRICKS.defaultBlockState());
            // One that has aged before somebody has protected it.
            BlockPos kept = BlockPos.betweenClosedStream(comb, comb.offset(8, 0, 8))
                    .map(BlockPos::immutable)
                    .filter(pos -> session.plan(pos) != null && session.plan(pos).kind() == AgingKind.MOSSY)
                    .findFirst()
                    .orElseThrow();
            session.set(kept, Blocks.MOSSY_STONE_BRICKS.defaultBlockState());
            BlockPos machine = session.at(8, 4, 8);
            session.set(machine, TestMachine.MACHINE.get().defaultBlockState());
            session.override(ZeitConfig.MACHINES, 32);
            helper.assertValueEqual(session.ask(player, 2, "raureif aging finish 8"), List.of("finish[0, 8]"), "finish near a machine");
            session.set(machine, Blocks.AIR.defaultBlockState());
            helper.assertValueEqual(
                    session.ask(player, 2, "raureif aging finish 8"), List.of("finish[" + planned.size() + ", 8]"), "finish");
            session.set(machine, TestMachine.MACHINE.get().defaultBlockState());
            helper.assertValueEqual(session.ask(player, 2, "raureif aging restore 8"), List.of("restore[0, 8]"), "restore near a machine");
            session.set(machine, Blocks.AIR.defaultBlockState());
            planned.forEach((pos, kind) -> helper.assertTrue(
                    session.level.getBlockState(pos).is(kind == AgingKind.MOSSY ? Blocks.MOSSY_STONE_BRICKS : Blocks.CRACKED_STONE_BRICKS),
                    "not finished: " + pos));
            helper.assertValueEqual(
                    session.ask(player, 2, "raureif aging finish 8"), List.of("finish[0, 8]"), "finish again");
            helper.assertValueEqual(
                    session.ask(player, 2, "raureif aging restore 8"), List.of("restore[" + planned.size() + ", 8]"), "restore");
            planned.keySet().forEach(pos -> helper.assertValueEqual(session.level.getBlockState(pos), BRICKS, "restored"));
            helper.assertTrue(session.level.getBlockState(placed).is(Blocks.MOSSY_STONE_BRICKS), "what somebody has placed");
            helper.assertTrue(session.level.getBlockState(kept).is(Blocks.MOSSY_STONE_BRICKS), "what honeycomb protects");
            // Far below everything that can age, where nothing is to be searched.
            player.setPos(player.getX(), -40, player.getZ());
            helper.assertValueEqual(session.ask(player, 0, "raureif aging preview"), List.of("preview.none[16]"), "preview in the deep");
            helper.assertValueEqual(session.ask(player, 2, "raureif aging finish 1"), List.of("finish[0, 1]"), "finish in the deep");
            helper.assertValueEqual(session.ask(player, 2, "raureif aging restore 32"), List.of("restore[0, 32]"), "restore in the deep");
            helper.assertValueEqual(
                    session.ask(player, 2, "execute in minecraft:the_nether run raureif aging finish 8"), List.of("no_aging"), "finish in the Nether");
            Shown.INSTANCE.forget();
            helper.assertValueEqual(
                    session.ask(player, 2, "execute in minecraft:the_nether run raureif aging preview"),
                    List.of("preview.none[16]"),
                    "a preview is for where the player is");
        }
        helper.succeed();
    }

    // Particles

    private static int particles(AgingSession session, ServerPlayer player) {
        return session.sent(player, ClientboundLevelParticlesPacket.class).size();
    }

    /** Lets ticks pass as the server counts them. */
    private static void show(AgingSession session, int from, int ticks) {
        for (int i = 1; i <= ticks; i++) {
            session.setTick(from + i);
            Shown.INSTANCE.tick(session.server);
        }
    }

    @GameTest(template = TEMPLATE, batch = AgingSession.BATCH)
    public static void onlyWhoAsksSeesThePreview(GameTestHelper helper) {
        try (AgingSession session = new AgingSession(helper)) {
            session.override(ZeitConfig.AMOUNT, 4.0);
            session.fill(session.at(-6, 0, -6), session.at(21, 0, 21), BRICKS);
            ServerPlayer player = session.join(session.at(8, 1, 8));
            ServerPlayer other = session.join(session.at(9, 1, 8));
            int now = session.server.getTickCount();
            int[] planned = new int[2];
            for (BlockPos pos : BlockPos.betweenClosed(session.at(-6, 0, -6), session.at(21, 0, 21))) {
                AgingRules.Plan plan = session.plan(pos);
                if (plan != null) {
                    planned[plan.kind().ordinal()]++;
                }
            }
            helper.assertTrue(planned[0] + planned[1] > Shown.MOST, "the test needs more: " + (planned[0] + planned[1]));
            session.sent(player, Object.class);
            session.sent(other, Object.class);
            helper.assertValueEqual(
                    session.ask(player, 0, "raureif aging preview"),
                    List.of("preview[16, " + planned[0] + ", " + planned[1] + "]", "preview.most[128]"),
                    "preview");
            helper.assertValueEqual(particles(session, player), Shown.MOST, "particles at once");
            // Again and again: nobody gets more of them, and no other player can start a second search in the same tick.
            for (int i = 0; i < 50; i++) {
                helper.assertValueEqual(session.ask(player, 0, "raureif aging preview"), List.of("preview.wait"), "too early");
                helper.assertValueEqual(session.ask(other, 0, "raureif aging preview"), List.of("preview.wait"), "same tick");
            }
            helper.assertValueEqual(particles(session, player), 0, "particles for more questions");
            show(session, now, Shown.PREVIEW_TICKS + 50);
            int all = particles(session, player);
            helper.assertTrue(all <= Shown.MOST * Shown.PREVIEW_TICKS / Shown.INTERVAL && all > Shown.MOST * 15, "all particles: " + all);
            helper.assertValueEqual(particles(session, other), 0, "particles for another player");
            helper.assertTrue(Shown.INSTANCE.isEmpty(), "it never ends");
            // What shows something else does not end the time until the next search.
            session.setTick(now + 1_000);
            session.ask(player, 0, "raureif aging preview");
            Shown.INSTANCE.area(player, session.at(8, 0, 8));
            session.setTick(now + 1_001);
            helper.assertValueEqual(session.ask(player, 0, "raureif aging preview"), List.of("preview.wait"), "after another picture");
            Shown.INSTANCE.forget();
            // A machine of another mod keeps everything.
            BlockPos machine = session.at(8, 6, 8);
            session.set(machine, TestMachine.MACHINE.get().defaultBlockState());
            session.override(ZeitConfig.MACHINES, 32);
            helper.assertValueEqual(session.ask(player, 0, "raureif aging preview"), List.of("preview.none[16]"), "near a machine");
            session.set(machine, Blocks.AIR.defaultBlockState());
            Shown.INSTANCE.forget();
            // Half of the floor is protected now.
            Honeycombs.add(session.level, session.at(2, 0, 2));
            int[] open = new int[2];
            for (BlockPos pos : BlockPos.betweenClosed(session.at(-6, 0, -6), session.at(21, 0, 21))) {
                AgingRules.Plan plan = session.plan(pos);
                if (plan != null && Honeycombs.protecting(session.level, pos) == null) {
                    open[plan.kind().ordinal()]++;
                }
            }
            helper.assertTrue(open[0] < planned[0], "the test needs moss near the honeycomb");
            helper.assertValueEqual(
                    session.ask(player, 0, "raureif aging preview").get(0),
                    "preview[16, " + open[0] + ", " + open[1] + "]",
                    "after it is over, with honeycomb");
            helper.assertValueEqual(session.level.getBlockState(session.at(8, 0, 8)), BRICKS, "the preview changes nothing");
        }
        helper.succeed();
    }

    /** The preview asks for a whole cube at once, because one block after the other took seconds next to many machines. */
    @GameTest(template = TEMPLATE, batch = AgingSession.BATCH)
    public static void aCubeIsKeptLikeItsBlocks(GameTestHelper helper) {
        try (AgingSession session = new AgingSession(helper)) {
            session.fill(session.at(-6, 0, -6), session.at(21, 0, 21), BRICKS);
            session.fill(session.at(-6, 2, -6), session.at(21, 9, 21), Blocks.CHEST.defaultBlockState());
            session.set(session.at(-5, 3, 4), TestMachine.MACHINE.get().defaultBlockState());
            session.set(session.at(20, 1, 20), Blocks.PISTON.defaultBlockState());
            Honeycombs.add(session.level, session.at(17, 7, 2));
            session.override(ZeitConfig.MACHINES, 5);
            BlockPos middle = session.at(8, 1, 8);
            AgingRules.Kept kept = AgingRules.INSTANCE.keptIn(session.level, middle, Shown.RADIUS);
            int[] count = new int[2];
            for (BlockPos pos : BlockPos.betweenClosed(session.at(-6, 0, -6), session.at(21, 1, 21))) {
                count[kept.isKept(pos, session.level.getBlockState(pos)) ? 1 : 0]++;
            }
            for (BlockPos pos : BlockPos.betweenClosed(session.at(-6, 0, -6), session.at(21, 1, 21))) {
                BlockState state = session.level.getBlockState(pos);
                helper.assertValueEqual(
                        kept.isKept(pos, state), AgingRules.INSTANCE.keptBy(session.level, pos, state) != null, "kept at " + pos);
            }
            helper.assertTrue(count[0] > 100 && count[1] > 100, "the test needs both: " + count[0] + ", " + count[1]);

            // Where the land ends that is loaded.
            BlockPos edge = session.at(15, 40, 8);
            while (session.level.getChunkSource().getChunkNow(edge.getX() + 1 >> 4, edge.getZ() >> 4) != null) {
                edge = edge.east(16);
            }
            AgingRules.Kept atEdge = AgingRules.INSTANCE.keptIn(session.level, edge, Shown.RADIUS);
            for (int away = 0; away <= Shown.RADIUS; away++) {
                BlockPos pos = edge.west(away);
                helper.assertValueEqual(
                        atEdge.isKept(pos, BRICKS), AgingRules.INSTANCE.keptBy(session.level, pos, BRICKS) != null, "kept, blocks from the edge: " + away);
            }
            helper.assertFalse(atEdge.isKept(edge.west(Shown.RADIUS), BRICKS), "the test needs a place that is far enough from the edge");
        }
        helper.succeed();
    }

    /** A player who has just arrived somewhere. The game itself only loads the chunk in which somebody stands. */
    @GameTest(template = TEMPLATE, batch = AgingSession.BATCH)
    public static void askingLoadsNoChunk(GameTestHelper helper) {
        try (AgingSession session = new AgingSession(helper)) {
            ServerPlayer player = session.join(session.at(8, 1, 8));
            BlockPos far = session.at(500_015, 20, 8);
            BlockPos beside = far.east();
            player.setPos(Vec3.atBottomCenterOf(far));
            session.look(player, far.offset(20, 1, 0));
            helper.assertValueEqual(session.ask(player, 0, "raureif aging"), List.of("look"), "answer");
            helper.assertTrue(session.level.getChunkSource().getChunkNow(beside.getX() >> 4, beside.getZ() >> 4) == null, "a chunk was loaded");
            player.pick(32, 1, false);
            helper.assertTrue(
                    session.level.getChunkSource().getChunkNow(beside.getX() >> 4, beside.getZ() >> 4) != null,
                    "a look loads none either, so this proves nothing");
            player.setPos(Vec3.atBottomCenterOf(session.at(8, 1, 8)));
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = AgingSession.BATCH)
    public static void honeycombShowsItsArea(GameTestHelper helper) {
        try (AgingSession session = new AgingSession(helper)) {
            BlockPos pos = session.at(8, 1, 8);
            session.set(pos, BRICKS);
            ServerPlayer player = session.join(pos.offset(2, 0, 0));
            ServerPlayer other = session.join(pos.offset(-2, 0, 0));
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.HONEYCOMB, 64));
            session.sent(player, Object.class);
            session.sent(other, Object.class);
            int now = session.server.getTickCount();
            session.click(player, pos);
            List<ClientboundLevelParticlesPacket> sent = session.sent(player, ClientboundLevelParticlesPacket.class);
            helper.assertTrue(sent.size() > 80 && sent.size() <= 128, "particles: " + sent.size());
            for (ClientboundLevelParticlesPacket packet : sent) {
                double x = packet.getX() - pos.getX() - 0.5;
                double y = packet.getY() - pos.getY() - 0.5;
                double z = packet.getZ() - pos.getZ() - 0.5;
                helper.assertValueEqual(Math.max(Math.abs(x), Math.max(Math.abs(y), Math.abs(z))), 8.5, "distance");
            }
            // Clicking like mad does not send more.
            for (int i = 1; i <= 200; i++) {
                session.click(player, pos);
                session.setTick(now + i);
                Shown.INSTANCE.tick(session.server);
            }
            int all = particles(session, player);
            helper.assertTrue(all <= 21 * 128 && all >= 15 * sent.size(), "particles in 10 seconds of clicking: " + all);
            helper.assertValueEqual(particles(session, other), 0, "particles for another player");
        }
        helper.succeed();
    }

    // Recipes

    private static List<RecipeHolder<CraftingRecipe>> crafting(ServerLevel level, ItemStack... items) {
        return level.getRecipeManager()
                .getRecipesFor(RecipeType.CRAFTING, CraftingInput.of(items.length, 1, List.of(items)), level);
    }

    /** One block back for one, no other recipe with the same items, and no way to gain something by going in circles. */
    @GameTest(template = TEMPLATE)
    public static void recipesOnlyTurnBackWhatHasAged(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        int[] recipes = new int[1];
        AgingBlocks.current().all().forEach((block, forms) -> {
            for (AgingKind kind : AgingKind.values()) {
                if (forms.of(kind) == null) {
                    continue;
                }
                ItemStack aged = new ItemStack(forms.of(kind));
                ItemStack clay = new ItemStack(Items.CLAY_BALL);
                List<RecipeHolder<CraftingRecipe>> found =
                        kind == AgingKind.MOSSY ? crafting(level, aged) : crafting(level, aged, clay);
                helper.assertValueEqual(found.size(), 1, "recipes for " + aged);
                ItemStack result = found.get(0).value().getResultItem(level.registryAccess());
                helper.assertTrue(result.is(block.asItem()) && result.getCount() == 1, aged + " becomes " + result);
                // Bricks crack in a furnace, which gives experience. So the way back must cost something.
                if (kind == AgingKind.CRACKED) {
                    helper.assertValueEqual(crafting(level, aged).size(), 0, "for nothing: " + aged);
                }
                helper.assertValueEqual(
                        level.getRecipeManager()
                                .getRecipesFor(RecipeType.SMELTING, new SingleRecipeInput(aged), level)
                                .size(),
                        0,
                        "smelting of " + aged);
                // The recipe book shows it as soon as a player has such a block.
                helper.assertTrue(
                        level.getServer().getAdvancements().get(found.get(0).id().withPrefix("recipes/building_blocks/")) != null,
                        "unlocked: " + found.get(0).id());
                recipes[0]++;
            }
        });
        long ours = level.getRecipeManager().getRecipes().stream()
                .filter(recipe -> recipe.id().getNamespace().equals(ZeitMod.ID))
                .count();
        helper.assertValueEqual(ours, (long) recipes[0], "recipes of Zeit");
        // Stonecutting of the game: never more new blocks than from the same number of new ones.
        int cut = 0;
        for (RecipeHolder<?> recipe : level.getRecipeManager().getRecipes()) {
            ItemStack result = recipe.value().getResultItem(level.registryAccess());
            AgingBlocks.Origin origin = AgingBlocks.origin(Block.byItem(result.getItem()));
            if (origin == null || recipe.value().getType() != RecipeType.STONECUTTING) {
                continue;
            }
            Block from = Block.byItem(recipe.value().getIngredients().get(0).getItems()[0].getItem());
            Block usual = AgingBlocks.origin(from) == null ? from : AgingBlocks.origin(from).block();
            int most = level.getRecipeManager()
                    .getRecipesFor(RecipeType.STONECUTTING, new SingleRecipeInput(new ItemStack(usual)), level)
                    .stream()
                    .map(other -> other.value().getResultItem(level.registryAccess()))
                    .filter(other -> other.is(origin.block().asItem()))
                    .mapToInt(ItemStack::getCount)
                    .max()
                    .orElse(0);
            helper.assertTrue(result.getCount() <= most, recipe.id() + " gives " + result.getCount() + ", usually " + most);
            cut++;
        }
        helper.assertTrue(cut > 5, "recipes for the stonecutter: " + cut);
        helper.succeed();
    }

    // Advancements and texts

    @GameTest(template = TEMPLATE, batch = AgingSession.BATCH)
    public static void advancementsExplainWhatHelps(GameTestHelper helper) {
        TestAdvancements.assertShown(helper, ZeitMod.ID, Set.of("zeit tooth_of_time", "zeit forever_young"), Set.of());
        try (AgingSession session = new AgingSession(helper)) {
            session.hurry();
            BlockPos pos = session.chosen(BRICKS, AgingKind.MOSSY);
            ServerPlayer player = session.join(pos.offset(3, 0, 0));
            ServerPlayer far = session.join(pos.offset(20, 0, 0));
            session.ask(player, 2, "raureif aging finish 8");
            helper.assertValueEqual(TestAdvancements.done(player), Set.of(), "for a command");
            session.level.setBlock(pos, BRICKS, AgingRules.QUIETLY);
            session.age(pos, pos, 200);
            helper.assertValueEqual(TestAdvancements.done(player), Set.of("zeit tooth_of_time"), "close by");
            helper.assertValueEqual(TestAdvancements.done(far), Set.of(), "far away");
            far.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.HONEYCOMB));
            session.click(far, pos);
            helper.assertValueEqual(TestAdvancements.done(far), Set.of("zeit forever_young"), "with honeycomb");
        }
        helper.succeed();
    }

    private static JsonObject texts(String language) {
        try (InputStreamReader file = new InputStreamReader(
                ZeitMod.class.getResourceAsStream("/assets/raureif_zeit/lang/" + language + ".json"), StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(file).getAsJsonObject();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @GameTest(template = TEMPLATE)
    public static void allTextsExistInBothLanguages(GameTestHelper helper) {
        JsonObject english = texts("en_us");
        JsonObject german = texts("de_de");
        helper.assertValueEqual(german.keySet(), english.keySet(), "keys");
        for (String key : english.keySet()) {
            helper.assertValueEqual(arguments(german, key), arguments(english, key), "values in " + key);
        }
        Set<String> settings = new TreeSet<>();
        addNames(ZeitConfig.SPEC.getValues(), settings);
        for (String setting : settings) {
            helper.assertTrue(english.has("raureif_zeit.configuration." + setting), "no text for " + setting);
        }
        helper.succeed();
    }

    /** Numbers of the values in a text. A percent sign alone would be shown wrong in some places. */
    private static List<String> arguments(JsonObject texts, String key) {
        Matcher found = Pattern.compile("%(\\d\\$)?s").matcher(texts.get(key).getAsString());
        List<String> all = new ArrayList<>();
        while (found.find()) {
            all.add(found.group());
        }
        all.sort(null);
        return all;
    }

    private static void addNames(UnmodifiableConfig section, Set<String> names) {
        section.entrySet().forEach(entry -> {
            names.add(entry.getKey());
            if (entry.getValue() instanceof UnmodifiableConfig inner) {
                addNames(inner, names);
            }
        });
    }

    // The API

    @GameTest(template = TEMPLATE, batch = AgingSession.BATCH)
    public static void theExampleInTheWikiWorks(GameTestHelper helper) {
        try (AgingSession session = new AgingSession(helper)) {
            session.hurry();
            NeoForge.EVENT_BUS.register(AgingExample.class);
            session.later(() -> NeoForge.EVENT_BUS.unregister(AgingExample.class));
            AgingExample.aged = 0;
            BlockPos pos = session.chosen(BRICKS, AgingKind.CRACKED);
            session.set(pos.below(), Blocks.IRON_BLOCK.defaultBlockState());
            helper.assertTrue(AgingExample.isProtected(session.level, pos, BRICKS), "on a beacon");
            session.command("raureif season set winter 2");
            session.step(1);
            session.age(pos, pos, 200);
            helper.assertValueEqual(session.level.getBlockState(pos), BRICKS, "cracks in the first year");
            helper.assertValueEqual(AgingExample.aged, 0, "counted");
            BlockPos moss = session.chosen(BRICKS, AgingKind.MOSSY);
            session.set(moss.below(), Blocks.STONE.defaultBlockState());
            helper.assertValueEqual(
                    AgingExample.lookAhead(session.level, moss),
                    Optional.of(Blocks.MOSSY_STONE_BRICKS.defaultBlockState()),
                    "looking ahead");
            session.command("raureif season set summer 19");
            session.step(1);
            session.age(moss, moss, 200);
            helper.assertValueEqual(AgingExample.aged, 1, "counted moss");
            // Without the example, it does crack there.
            NeoForge.EVENT_BUS.unregister(AgingExample.class);
            session.command("raureif season set winter 2");
            session.step(1);
            session.age(pos, pos, 200);
            helper.assertTrue(session.level.getBlockState(pos).is(Blocks.CRACKED_STONE_BRICKS), "the test needs a block that cracks");
        }
        helper.succeed();
    }
}
