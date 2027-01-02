package io.github.astraljaeger.raureif.zeit.platform;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import io.github.astraljaeger.raureif.zeit.api.AgingApi;
import io.github.astraljaeger.raureif.zeit.api.BlockAgedEvent;
import io.github.astraljaeger.raureif.zeit.api.BlockAgingEvent;
import io.github.astraljaeger.raureif.zeit.domain.ChunkRound;
import io.github.astraljaeger.raureif.zeit.domain.Exposure;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.block.state.properties.WallSide;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Which blocks age, and what never changes. */
@GameTestHolder(ZeitMod.ID)
@PrefixGameTestTemplate(false)
public final class AgingGameTests {
    private static final String TEMPLATE = "empty";

    private AgingGameTests() {}

    private static BlockState state(Block block) {
        return block.defaultBlockState();
    }

    /** What the game has. If another version has more, this list needs them too. */
    @GameTest(template = TEMPLATE)
    public static void allFormsOfTheGameAreThere(GameTestHelper helper) {
        Set<String> expected = new TreeSet<>();
        for (Block block : BuiltInRegistries.BLOCK) {
            ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
            if (id.getNamespace().equals("minecraft") && id.getPath().matches("(mossy|cracked)_.*")) {
                expected.add(id.getPath());
            }
        }
        Set<String> found = new TreeSet<>();
        AgingBlocks.current().all().forEach((block, forms) -> {
            String name = BuiltInRegistries.BLOCK.getKey(block).getPath();
            for (AgingKind kind : AgingKind.values()) {
                if (forms.of(kind) != null) {
                    String aged = BuiltInRegistries.BLOCK.getKey(forms.of(kind)).getPath();
                    helper.assertValueEqual(
                            aged.substring(aged.indexOf('_') + 1), name, "what " + aged + " was before");
                    helper.assertTrue(aged.startsWith(kind.name().toLowerCase(Locale.ROOT)), aged + " by " + kind);
                    found.add(aged);
                }
            }
        });
        helper.assertValueEqual(found, expected, "aged blocks");
        helper.succeed();
    }

    /** In all states, so with facing, water, the type of slabs, and the connections of walls. */
    @GameTest(template = TEMPLATE)
    public static void agedBlocksKeepAllTheirProperties(GameTestHelper helper) {
        int[] states = new int[1];
        AgingBlocks.current().all().forEach((block, forms) -> {
            for (AgingKind kind : AgingKind.values()) {
                Block aged = forms.of(kind);
                if (aged == null) {
                    continue;
                }
                helper.assertTrue(SameBlock.difference(block, aged) == null, block + ": " + SameBlock.difference(block, aged));
                for (BlockState before : block.getStateDefinition().getPossibleStates()) {
                    BlockState after = AgingBlocks.change(before, aged);
                    helper.assertValueEqual(after.getValues(), before.getValues(), "properties of " + before);
                    helper.assertValueEqual(AgingBlocks.change(after, block), before, "the way back");
                    states[0]++;
                }
            }
        });
        helper.assertTrue(states[0] > 800, "walls and stairs have many states: " + states[0]);
        helper.succeed();
    }

    private static AgingPath mossy(String id) {
        return new AgingPath(Optional.of(ResourceLocation.parse(id)), Optional.empty());
    }

    /** Whatever a pack writes, nothing can stop working. */
    @GameTest(template = TEMPLATE)
    public static void entriesThatChangeMoreThanTheLookAreLeftOut(GameTestHelper helper) {
        Map<String, String> wrong = new LinkedHashMap<>();
        wrong.put("stone_bricks", "glass"); // light
        wrong.put("cobblestone", "infested_cobblestone");
        wrong.put("infested_stone", "stone");
        wrong.put("furnace", "blast_furnace"); // block entities
        wrong.put("chest", "trapped_chest");
        wrong.put("oak_stairs", "stone_stairs"); // burning, hardness
        wrong.put("stone_slab", "stone_stairs"); // properties
        wrong.put("mossy_cobblestone", "obsidian"); // hardness
        wrong.put("sand", "sandstone");
        wrong.put("red_sand", "sand"); // falls when it is set
        wrong.put("stone", "iron_ore");
        wrong.put("iron_ore", "stone");
        wrong.put("smooth_stone", "redstone_block");
        wrong.put("bricks", "bricks");
        wrong.put("dirt", "missing_block");
        wrong.put("packed_ice", "ice");
        wrong.put("oak_planks", "stone");
        wrong.forEach((from, to) -> {
            Map<ResourceLocation, AgingPath> paths = Map.of(ResourceLocation.parse(from), mossy(to));
            helper.assertTrue(
                    AgingBlocks.compile(BuiltInRegistries.BLOCK, paths).all().isEmpty(), from + " turns into " + to);
        });
        Map<ResourceLocation, AgingPath> chain = new LinkedHashMap<>();
        chain.put(ResourceLocation.parse("andesite"), mossy("diorite"));
        chain.put(ResourceLocation.parse("diorite"), mossy("granite"));
        chain.put(ResourceLocation.parse("polished_granite"), mossy("granite"));
        Set<Block> left = AgingBlocks.compile(BuiltInRegistries.BLOCK, chain).all().keySet();
        helper.assertValueEqual(left, Set.of(Blocks.DIORITE), "no chain, and only one way back");
        helper.assertValueEqual(
                AgingBlocks.compile(BuiltInRegistries.BLOCK, Map.of(ResourceLocation.parse("andesite"), mossy("diorite")))
                        .all()
                        .size(),
                1,
                "an entry of a pack that is fine");
        helper.assertTrue(AgingPath.DATA_MAP.mandatorySync(), "clients without Zeit must not join");
        for (String json : List.of("{\"mossy\": 3}", "{\"moss\": \"minecraft:stone\"}", "\"minecraft:stone\"")) {
            helper.assertTrue(
                    AgingPath.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).isError(), "accepted: " + json);
        }
        helper.succeed();
    }

    /** A wall of all shapes in a row, with water and with neighbours that a wall connects to. */
    @GameTest(template = TEMPLATE, batch = AgingSession.BATCH)
    public static void agingChangesNothingElseInTheWorld(GameTestHelper helper) {
        try (AgingSession session = new AgingSession(helper)) {
            session.hurry();
            ServerLevel level = session.level;
            session.fill(session.at(0, -1, 0), session.at(15, -1, 15), Blocks.GRASS_BLOCK.defaultBlockState());
            BlockState[] row = {
                state(Blocks.COBBLESTONE_WALL).setValue(WallBlock.EAST_WALL, WallSide.TALL)
                        .setValue(WallBlock.WATERLOGGED, true),
                state(Blocks.STONE_BRICK_STAIRS).setValue(StairBlock.FACING, Direction.EAST)
                        .setValue(StairBlock.HALF, Half.TOP),
                state(Blocks.COBBLESTONE_SLAB).setValue(SlabBlock.TYPE, SlabType.TOP).setValue(SlabBlock.WATERLOGGED, true),
                state(Blocks.STONE_BRICK_SLAB).setValue(SlabBlock.TYPE, SlabType.DOUBLE),
                state(Blocks.STONE_BRICKS),
                state(Blocks.NETHER_BRICKS),
            };
            for (int x = 0; x < 12; x++) {
                for (int z = 0; z < 6; z++) {
                    session.set(session.at(x, 0, 2 * z), row[(x + z) % row.length]);
                }
            }
            // All of this would fall, break or start to flow if the block beside it told it about a change.
            for (int z = 1; z < 11; z += 2) {
                session.set(session.at(3, -1, z), state(Blocks.AIR));
                session.set(session.at(3, 0, z), state(Blocks.SAND)); // in the air, between two walls
            }
            session.set(session.at(5, 0, 1), state(Blocks.TORCH));
            session.set(session.at(7, 0, 1), state(Blocks.RAIL).setValue(BlockStateProperties.RAIL_SHAPE, RailShape.ASCENDING_NORTH));
            session.set(session.at(9, 0, 1), state(Blocks.WALL_TORCH));
            level.getBlockTicks().clearArea(BoundingBox.fromCorners(session.at(3, 0, 1), session.at(3, 0, 9))); // from placing it
            List<String> updates = new ArrayList<>();
            session.listen(BlockEvent.NeighborNotifyEvent.class, event -> updates.add(event.getPos().toShortString()));
            Map<BlockPos, BlockState> before = blocks(session);
            session.age(session.at(-1, -1, -1), session.at(12, 2, 12), 400);
            int aged = 0;
            for (Map.Entry<BlockPos, BlockState> entry : before.entrySet()) {
                BlockState was = entry.getValue();
                BlockState now = level.getBlockState(entry.getKey());
                if (now != was) {
                    AgingBlocks.Origin origin = AgingBlocks.origin(now.getBlock());
                    helper.assertTrue(origin != null && was.is(origin.block()), was + " is now " + now);
                    helper.assertValueEqual(now.getValues(), was.getValues(), "properties of " + now);
                    aged++;
                }
            }
            helper.assertTrue(aged > 20, "aged: " + aged);
            helper.assertValueEqual(updates, List.of(), "updates of blocks around");
            for (int z = 1; z < 11; z += 2) {
                helper.assertFalse(
                        level.getBlockTicks().hasScheduledTick(session.at(3, 0, z), Blocks.SAND), "the sand would fall");
            }
        }
        helper.succeed();
    }

    private static Map<BlockPos, BlockState> blocks(AgingSession session) {
        Map<BlockPos, BlockState> all = new LinkedHashMap<>();
        for (BlockPos pos : BlockPos.betweenClosed(session.at(-2, -2, -2), session.at(17, 12, 17))) {
            all.put(pos.immutable(), session.level.getBlockState(pos));
        }
        return all;
    }

    private static Set<BlockPos> aged(AgingSession session, Map<BlockPos, BlockState> before) {
        Set<BlockPos> aged = new HashSet<>();
        before.forEach((pos, state) -> {
            if (session.level.getBlockState(pos) != state) {
                aged.add(pos);
            }
        });
        return aged;
    }

    /** After thousands of hours, exactly those blocks have aged that the preview names on the first day. */
    @GameTest(template = TEMPLATE, batch = AgingSession.BATCH)
    public static void theLimitHoldsForEver(GameTestHelper helper) {
        try (AgingSession session = new AgingSession(helper)) {
            session.override(ZeitConfig.SPEED, 100.0);
            session.fill(session.at(0, -1, 0), session.at(15, -1, 15), Blocks.GRASS_BLOCK.defaultBlockState());
            for (int z = 1; z < 16; z += 3) {
                session.fill(session.at(0, 0, z), session.at(15, 9, z), Blocks.STONE_BRICKS.defaultBlockState());
            }
            Map<BlockPos, BlockState> before = blocks(session);
            Set<BlockPos> planned = new HashSet<>();
            before.keySet().stream().filter(pos -> session.plan(pos) != null).forEach(planned::add);
            helper.assertTrue(planned.size() > 20 && planned.size() < 120, "of 800 blocks will age: " + planned.size());
            for (String day : List.of("summer 19", "winter 5", "spring 30")) { // moss, frost, and both a little
                session.command("raureif season set " + day);
                session.age(session.at(0, 0, 0), session.at(15, 9, 15), 300); // 100 times as fast: 34,000 hours each
            }
            Set<BlockPos> aged = aged(session, before);
            helper.assertTrue(planned.containsAll(aged), "blocks that should never age");
            helper.assertTrue(aged.size() > planned.size() * 0.9, "aged: " + aged.size() + " of " + planned.size());
            // The same place again, as after an axe.
            session.fill(session.at(0, 0, 1), session.at(15, 9, 1), Blocks.STONE_BRICKS.defaultBlockState());
            session.command("raureif season set summer 19");
            session.age(session.at(0, 0, 0), session.at(15, 9, 15), 300);
            helper.assertTrue(planned.containsAll(aged(session, before)), "another place after making it new");
        }
        helper.succeed();
    }

    /** A house with everything that could make its walls age, but all of it below a roof. */
    @GameTest(template = TEMPLATE, batch = AgingSession.BATCH)
    public static void nothingAgesIndoors(GameTestHelper helper) {
        for (Block roof : List.of(Blocks.STONE_BRICKS, Blocks.GLASS, Blocks.OAK_SLAB)) {
            try (AgingSession session = new AgingSession(helper)) {
                session.hurry();
                session.fill(session.at(2, -1, 2), session.at(13, -1, 13), Blocks.GRASS_BLOCK.defaultBlockState());
                session.fill(session.at(1, 0, 1), session.at(14, 5, 14), Blocks.OAK_PLANKS.defaultBlockState());
                session.fill(session.at(2, 0, 2), session.at(13, 5, 13), Blocks.STONE_BRICKS.defaultBlockState());
                session.fill(session.at(3, 0, 3), session.at(12, 5, 12), Blocks.AIR.defaultBlockState());
                session.fill(session.at(5, 0, 5), session.at(5, 4, 9), Blocks.COBBLESTONE_WALL.defaultBlockState());
                session.fill(session.at(3, 0, 3), session.at(4, 0, 12), Blocks.WATER.defaultBlockState());
                session.fill(session.at(12, 0, 3), session.at(12, 2, 12), Blocks.OAK_LEAVES.defaultBlockState());
                session.fill(session.at(1, 6, 1), session.at(14, 6, 14), roof.defaultBlockState());
                Map<BlockPos, BlockState> before = blocks(session);
                session.age(session.at(2, 0, 2), session.at(13, 5, 13), 200);
                helper.assertValueEqual(aged(session, before), Set.of(), "aged below " + roof);
                // The same without a roof, so that this proves something.
                session.fill(session.at(1, 6, 1), session.at(14, 6, 14), Blocks.AIR.defaultBlockState());
                before = blocks(session);
                session.age(session.at(2, 0, 2), session.at(13, 5, 13), 200);
                helper.assertTrue(aged(session, before).size() > 20, "nothing ages without a roof");
            }
        }
        helper.succeed();
    }

    /** Exactly from y = 40 on, with so large an amount that nearly every block in a deep trench would age. */
    @GameTest(template = TEMPLATE, batch = AgingSession.BATCH)
    public static void nothingAgesBelow40(GameTestHelper helper) {
        try (AgingSession session = new AgingSession(helper)) {
            session.hurry();
            session.override(ZeitConfig.AMOUNT, 100.0);
            int bottom = session.at(0, 0, 0).getY();
            BlockState bricks = Blocks.STONE_BRICKS.defaultBlockState();
            // Up to the sky, so that only the height decides.
            session.fill(session.at(-1, 34 - bottom, 0), session.at(-1, 46 - bottom, 15), Blocks.AIR.defaultBlockState());
            session.fill(session.at(-1, -1, 0), session.at(-1, -1, 15), Blocks.AIR.defaultBlockState());
            session.fill(session.at(0, 34 - bottom, 0), session.at(0, 45 - bottom, 15), bricks);
            session.age(session.at(0, 34 - bottom, 0), session.at(0, 45 - bottom, 15), 300);
            Set<Integer> heights = new TreeSet<>();
            for (BlockPos pos : BlockPos.betweenClosed(session.at(0, 34 - bottom, 0), session.at(0, 45 - bottom, 15))) {
                if (session.level.getBlockState(pos) != bricks) {
                    heights.add(pos.getY());
                }
            }
            helper.assertValueEqual(heights, Set.of(40, 41, 42, 43, 44, 45), "heights with aged blocks");
        }
        helper.succeed();
    }

    /** Fortress mobs only spawn on nether bricks, so this must never depend on a pack. */
    @GameTest(template = TEMPLATE)
    public static void nothingAgesInTheNetherAndTheEnd(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        GameRules.IntegerValue speed = server.getGameRules().getRule(GameRules.RULE_RANDOMTICKING);
        int usual = speed.get();
        try {
            speed.set(3, server); // the server for tests has 0
            helper.assertTrue(AgingRules.hasAging(helper.getLevel()), "the Overworld");
            helper.assertTrue(ZeitMod.hasTurns(helper.getLevel()), "turns in the Overworld");
            for (ResourceKey<Level> dimension : List.of(Level.NETHER, Level.END)) {
                ServerLevel level = server.getLevel(dimension);
                if (level != null) {
                    helper.assertFalse(AgingRules.hasAging(level), dimension.location().toString());
                    helper.assertFalse(AgingRules.hasSky(level), "clients in " + dimension.location());
                    helper.assertFalse(ZeitMod.hasTurns(level), "turns in " + dimension.location());
                }
            }
        } finally {
            speed.set(usual, server);
        }
        helper.succeed();
    }

    private static CompoundTag data(BlockEntity entity) {
        return entity.saveWithFullMetadata(entity.getLevel().registryAccess());
    }

    /** They stay the same objects with the same content, also right beside blocks that age. */
    @GameTest(template = TEMPLATE, batch = AgingSession.BATCH)
    public static void blockEntitiesNeverChange(GameTestHelper helper) {
        try (AgingSession session = new AgingSession(helper)) {
            session.hurry();
            ServerLevel level = session.level;
            session.fill(session.at(0, 0, 0), session.at(15, 3, 15), Blocks.STONE_BRICKS.defaultBlockState());
            List<Block> kinds = List.of(
                    Blocks.CHEST, Blocks.FURNACE, Blocks.HOPPER, Blocks.BARREL, Blocks.BREWING_STAND, Blocks.CHISELED_BOOKSHELF,
                    Blocks.DECORATED_POT, Blocks.LECTERN, Blocks.CRAFTER, Blocks.JUKEBOX);
            Map<BlockPos, CompoundTag> before = new LinkedHashMap<>();
            Map<BlockPos, BlockEntity> objects = new LinkedHashMap<>();
            for (int i = 0; i < 40; i++) {
                BlockPos pos = session.at(1 + 3 * (i % 5), i / 20 * 2 + 1, 1 + 3 * (i / 5 % 4));
                session.set(pos, kinds.get(i % kinds.size()).defaultBlockState());
                if (level.getBlockEntity(pos) instanceof Container container) {
                    container.setItem(0, new ItemStack(Items.DIAMOND, 1));
                    session.later(container::clearContent); // or it would fall out
                }
                objects.put(pos, level.getBlockEntity(pos));
                before.put(pos, data(level.getBlockEntity(pos)));
            }
            Map<BlockPos, BlockState> blocks = blocks(session);
            session.age(session.at(0, 0, 0), session.at(15, 3, 15), 200);
            helper.assertTrue(aged(session, blocks).size() > 0, "nothing has aged between them");
            before.forEach((pos, data) -> {
                helper.assertTrue(level.getBlockEntity(pos) == objects.get(pos), "another object at " + pos);
                helper.assertValueEqual(data(level.getBlockEntity(pos)), data, "content at " + pos);
                helper.assertValueEqual(level.getBlockState(pos), blocks.get(pos), "block at " + pos);
            });
        }
        helper.succeed();
    }

    /** Each corner of the cube, over the borders of chunks. */
    @GameTest(template = TEMPLATE, batch = AgingSession.BATCH)
    public static void nothingAgesCloseToAMachine(GameTestHelper helper) {
        try (AgingSession session = new AgingSession(helper)) {
            session.hurry();
            BlockState bricks = Blocks.STONE_BRICKS.defaultBlockState();
            BlockPos pos = session.chosen(bricks, AgingKind.MOSSY);
            for (int distance : new int[] {8, 3}) {
                session.override(ZeitConfig.MACHINES, distance);
                for (int corner = 0; corner < 8; corner++) {
                    BlockPos side = new BlockPos((corner & 1) * 2 - 1, (corner & 2) - 1, (corner >> 2) * 2 - 1);
                    for (int far = distance; far <= distance + 1; far++) {
                        BlockPos machine = pos.offset(side.multiply(far));
                        BlockState was = session.level.getBlockState(machine);
                        session.level.setBlock(machine, TestMachine.MACHINE.get().defaultBlockState(), AgingRules.QUIETLY);
                        session.age(pos, pos, 200);
                        boolean aged = !session.level.getBlockState(pos).is(Blocks.STONE_BRICKS);
                        session.level.setBlock(pos, bricks, AgingRules.QUIETLY);
                        session.level.setBlock(machine, was, AgingRules.QUIETLY);
                        // In the ground or above, a machine could cover the block, but not at these places.
                        helper.assertValueEqual(aged, far > distance, "aged with a machine at " + side.multiply(far));
                    }
                }
            }
            // A chest of the game is no machine.
            session.set(pos.offset(2, 0, 2), Blocks.CHEST.defaultBlockState());
            session.age(pos, pos, 200);
            helper.assertFalse(session.level.getBlockState(pos).is(Blocks.STONE_BRICKS), "a chest keeps it");
            // Neither are machines that do not need the blocks around them.
            session.level.setBlock(pos, bricks, AgingRules.QUIETLY);
            session.set(pos.offset(2, 0, 2), TestMachine.HARMLESS.get().defaultBlockState());
            session.age(pos, pos, 200);
            helper.assertFalse(session.level.getBlockState(pos).is(Blocks.STONE_BRICKS), "a harmless machine keeps it");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = AgingSession.BATCH)
    public static void nothingAgesNextToPistonsOrLava(GameTestHelper helper) {
        try (AgingSession session = new AgingSession(helper)) {
            session.hurry();
            BlockPos pos = session.chosen(Blocks.COBBLESTONE.defaultBlockState(), AgingKind.MOSSY);
            for (Block keeper : List.of(Blocks.LAVA, Blocks.PISTON, Blocks.STICKY_PISTON, Blocks.OBSERVER, Blocks.DISPENSER, Blocks.DROPPER)) {
                session.set(pos.west(), keeper.defaultBlockState());
                session.age(pos, pos, 200);
                helper.assertTrue(session.level.getBlockState(pos).is(Blocks.COBBLESTONE), "aged next to " + keeper);
            }
            session.set(pos.west(), Blocks.STONE.defaultBlockState());
            session.age(pos, pos, 200);
            helper.assertTrue(session.level.getBlockState(pos).is(Blocks.MOSSY_COBBLESTONE), "aged next to stone");
        }
        helper.succeed();
    }

    /** At the end of the loaded world, blocks wait instead of loading the next chunk. */
    @GameTest(template = TEMPLATE, batch = AgingSession.BATCH)
    public static void noChunkIsLoaded(GameTestHelper helper) {
        try (AgingSession session = new AgingSession(helper)) {
            session.hurry();
            ServerLevel level = session.level;
            LevelChunk edge = session.loadedAround().stream()
                    .filter(chunk -> level.getChunkSource().getChunkNow(chunk.getPos().x + 1, chunk.getPos().z) == null)
                    .findFirst()
                    .orElseThrow();
            BlockPos corner = edge.getPos().getBlockAt(15, 150, 0);
            session.fill(corner.west(3), corner.offset(0, 9, 15), Blocks.STONE_BRICKS.defaultBlockState());
            List<ChunkPos> loaded = new ArrayList<>();
            session.listen(ChunkEvent.Load.class, event -> loaded.add(event.getChunk().getPos()));
            int before = level.getChunkSource().getLoadedChunksCount();
            for (int i = 0; i < 2_000; i++) {
                AgingRules.INSTANCE.turn(level, edge);
            }
            session.age(corner.west(3), corner.offset(0, 9, 15), 20);
            for (int z = 0; z < 16; z++) {
                for (int y = 0; y < 10; y++) {
                    BlockPos pos = corner.offset(0, y, z);
                    helper.assertTrue(level.getBlockState(pos).is(Blocks.STONE_BRICKS), "aged at the end of the world: " + pos);
                    AgingApi.get().next(level, pos);
                    AgingApi.get().next(level, pos.east());
                    helper.assertTrue(AgingApi.get().isProtected(level, pos.east()), "nobody knows, so it is protected");
                }
            }
            ServerPlayer player = session.join(corner.above(11));
            for (String command : List.of("preview", "", "finish 32", "restore 32")) {
                session.look(player, corner.above(9));
                session.ask(player, 2, ("raureif aging " + command).strip());
            }
            helper.assertValueEqual(loaded, List.of(), "loaded chunks");
            helper.assertValueEqual(level.getChunkSource().getLoadedChunksCount(), before, "number of chunks");
        }
        helper.succeed();
    }

    /** What the share of aging blocks depends on. */
    @GameTest(template = TEMPLATE, batch = AgingSession.BATCH)
    public static void surroundingsDecide(GameTestHelper helper) {
        try (AgingSession session = new AgingSession(helper)) {
            BlockPos pos = session.at(8, 3, 8);
            session.set(pos, Blocks.STONE_BRICKS.defaultBlockState());
            assertExposure(helper, session, pos, "in the air", new Exposure(false, false, false, true, false));
            session.set(pos.above(), Blocks.STONE.defaultBlockState());
            assertExposure(helper, session, pos, "below a block", new Exposure(false, false, false, false, false));
            session.set(pos.east().below(), Blocks.GRASS_BLOCK.defaultBlockState());
            assertExposure(helper, session, pos, "beside grass", new Exposure(true, false, false, false, false));
            session.set(pos.east().below(), Blocks.DIRT_PATH.defaultBlockState());
            assertExposure(helper, session, pos, "beside a path", new Exposure(false, false, false, false, false));
            session.set(pos.east().below(), Blocks.AIR.defaultBlockState());
            session.set(pos.east().below(2), Blocks.DIRT.defaultBlockState());
            assertExposure(helper, session, pos, "one above", new Exposure(false, true, false, false, false));
            session.set(pos.north(), Blocks.VINE.defaultBlockState());
            assertExposure(helper, session, pos, "with vines", new Exposure(true, true, false, false, false));
            session.set(pos.north(), Blocks.AIR.defaultBlockState());
            session.set(pos.west(), Blocks.WATER.defaultBlockState());
            assertExposure(helper, session, pos, "at water", new Exposure(true, true, false, false, true));
            session.set(pos.west(), Blocks.AIR.defaultBlockState());
            session.fill(pos.offset(-1, 4, -1), pos.offset(1, 4, 1), Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true));
            assertExposure(helper, session, pos, "below a tree", new Exposure(false, true, true, false, false));
            session.fill(pos.offset(-1, 5, -1), pos.offset(1, 5, 1), Blocks.OAK_TRAPDOOR.defaultBlockState());
            helper.assertTrue(AgingRules.look(session.level, pos) == null, "below a roof");
        }
        helper.succeed();
    }

    private static void assertExposure(
            GameTestHelper helper, AgingSession session, BlockPos pos, String name, Exposure expected) {
        AgingRules.Outside outside = AgingRules.look(session.level, pos);
        helper.assertTrue(outside != null, name + ": it must be outside");
        helper.assertValueEqual(outside.exposure(), expected, name);
    }

    private static double hours(double rate) {
        return rate == 0 ? 0 : 1 / rate;
    }

    private static void assertHours(GameTestHelper helper, double rate, double hours, String name) {
        helper.assertTrue(Math.abs(hours(rate) - hours) <= 0.03 * hours, name + ": " + hours(rate) + " hours, not " + hours);
    }

    /** The table in the wiki. */
    @GameTest(template = TEMPLATE, batch = AgingSession.BATCH)
    public static void theClimateDecidesHowFast(GameTestHelper helper) {
        // Moss, moss at water, cracks
        Map<ResourceKey<Biome>, double[]> table = Map.of(
                Biomes.PLAINS, new double[] {48, 24, 83},
                Biomes.JUNGLE, new double[] {19, 19, 56},
                Biomes.TAIGA, new double[] {44, 44, 101},
                Biomes.DESERT, new double[] {0, 45, 95},
                Biomes.FROZEN_PEAKS, new double[] {0, 0, 0});
        table.forEach((biome, hours) -> {
            try (AgingSession session = new AgingSession(helper)) {
                session.setBiome(biome);
                BlockPos pos = session.at(8, 2, 8);
                String name = biome.location().getPath();
                AgingRules rules = AgingRules.INSTANCE;
                Exposure dry = new Exposure(false, false, false, true, false);
                Exposure wet = new Exposure(true, false, false, true, true);
                assertHours(helper, rules.usualRate(session.level, new AgingRules.Plan(AgingKind.MOSSY, dry, pos)), hours[0], "moss in " + name);
                assertHours(helper, rules.usualRate(session.level, new AgingRules.Plan(AgingKind.MOSSY, wet, pos)), hours[1], "at water in " + name);
                assertHours(helper, rules.usualRate(session.level, new AgingRules.Plan(AgingKind.CRACKED, dry, pos)), hours[2], "cracks in " + name);
            }
        });
        helper.succeed();
    }

    /** What really happens at one moment: rain, acid rain, frost, and the season. */
    @GameTest(template = TEMPLATE, batch = AgingSession.BATCH)
    public static void theWeatherDecidesHowFast(GameTestHelper helper) {
        try (AgingSession session = new AgingSession(helper)) {
            BlockPos pos = session.at(8, 2, 8);
            Exposure open = new Exposure(false, false, false, true, false);
            AgingRules.Plan moss = new AgingRules.Plan(AgingKind.MOSSY, open, pos);
            AgingRules.Plan cracks = new AgingRules.Plan(AgingKind.CRACKED, open, pos);
            AgingRules rules = AgingRules.INSTANCE;
            double usual = rules.rate(session.level, pos, moss);
            helper.assertTrue(usual > 0, "moss grows in summer");
            helper.assertValueEqual(rules.rate(session.level, pos, cracks), 0.0, "cracks in summer");
            session.setRain(true);
            session.step(1);
            assertHours(helper, rules.rate(session.level, pos, moss), hours(3 * usual), "moss in rain");
            session.set(pos.above(2), Blocks.STONE.defaultBlockState());
            assertHours(helper, rules.rate(session.level, pos, moss), hours(usual), "moss below something in rain");
            session.set(pos.above(2), Blocks.AIR.defaultBlockState());
            TestMachine.isAcid = true;
            helper.assertValueEqual(rules.rate(session.level, pos, moss), 0.0, "moss in acid rain");
            session.setRain(false);
            session.command("raureif season set winter 2");
            session.step(1);
            assertHours(helper, rules.rate(session.level, pos, cracks), 16, "cracks in changing frost");
            session.setRain(true);
            session.step(1);
            assertHours(helper, rules.rate(session.level, pos, cracks), 16 / 3.0, "cracks in acid rain");
            session.command("raureif season set winter 19");
            session.step(1);
            helper.assertValueEqual(rules.rate(session.level, pos, cracks), 0.0, "cracks while it never thaws");
        }
        helper.succeed();
    }

    /** With the real clock: only near players, and not while somebody has frozen the world. */
    @GameTest(template = TEMPLATE, batch = AgingSession.BATCH)
    public static void timeOnlyPassesNearPlayers(GameTestHelper helper) {
        try (AgingSession session = new AgingSession(helper)) {
            session.hurry();
            session.fill(session.at(0, -1, 0), session.at(15, -1, 15), Blocks.GRASS_BLOCK.defaultBlockState());
            Runnable walls = () -> {
                for (int z = 1; z < 16; z += 2) {
                    session.fill(session.at(0, 0, z), session.at(15, 3, z), Blocks.COBBLESTONE.defaultBlockState());
                }
            };
            walls.run();
            Map<BlockPos, BlockState> before = blocks(session);
            for (int i = 0; i < 1_000; i++) {
                AgingRules.INSTANCE.turn(session.level, session.chunk());
            }
            helper.assertFalse(aged(session, before).isEmpty(), "nothing ages in a turn of the chunk");
            walls.run();
            GameRules.IntegerValue speed = session.level.getGameRules().getRule(GameRules.RULE_RANDOMTICKING);
            int usual = speed.get();
            session.later(() -> speed.set(usual, session.server));
            speed.set(3, session.server); // the server for tests has 0
            pass(session);
            helper.assertValueEqual(aged(session, before), Set.of(), "aged without a player");
            helper.assertTrue(session.level.shouldTickBlocksAt(session.chunk.toLong()), "the test needs a chunk that is always loaded");
            ServerPlayer player = session.join(session.at(200, 5, 8));
            findPlayers(session, player);
            pass(session);
            helper.assertValueEqual(aged(session, before), Set.of(), "aged with a player far away");
            session.move(player, session.at(8, 5, 8));
            player.setGameMode(GameType.SPECTATOR);
            findPlayers(session, player);
            pass(session);
            helper.assertValueEqual(aged(session, before), Set.of(), "aged with a spectator");
            player.setGameMode(GameType.SURVIVAL);
            findPlayers(session, player);
            speed.set(0, session.server);
            pass(session);
            helper.assertValueEqual(aged(session, before), Set.of(), "aged in a frozen world");
            speed.set(3, session.server);
            pass(session);
            helper.assertFalse(aged(session, before).isEmpty(), "nothing ages near a player");
        }
        helper.succeed();
    }

    /** As if each section had one random block per second, although a chunk only has its turn every 16 seconds. */
    @GameTest(template = TEMPLATE, batch = AgingSession.BATCH)
    public static void blocksAgeAsFastAsWithOneTurnPerSecond(GameTestHelper helper) {
        try (AgingSession session = new AgingSession(helper)) {
            session.hurry();
            session.fill(session.at(0, -1, 0), session.at(15, -1, 15), Blocks.GRASS_BLOCK.defaultBlockState());
            for (int z = 1; z < 16; z += 2) {
                session.fill(session.at(0, 0, z), session.at(15, 3, z), Blocks.COBBLESTONE.defaultBlockState());
            }
            Map<BlockPos, BlockState> before = blocks(session);
            // With this speed, each block that can age does so in its first turn.
            int seconds = 2_048;
            for (int i = 0; i < seconds * 20 / ChunkRound.TICKS; i++) {
                AgingRules.INSTANCE.turn(session.level, session.chunk());
            }
            int early = aged(session, before).size();
            for (int i = 0; i < 4_000; i++) {
                AgingRules.INSTANCE.turn(session.level, session.chunk());
            }
            int all = aged(session, before).size();
            double expected = 1 - Math.exp(-seconds / 4_096.0);
            helper.assertTrue(all > 100, "blocks that can age: " + all);
            // With one block for each turn of the chunk, it would be 3 percent and not 39.
            helper.assertTrue(
                    Math.abs((double) early / all - expected) < 0.2, "aged early: " + early + " of " + all + ", expected " + expected);
        }
        helper.succeed();
    }

    /** In one round, whoever is near it. */
    @GameTest(template = TEMPLATE, batch = AgingSession.BATCH)
    public static void eachChunkNearPlayersHasOneTurn(GameTestHelper helper) {
        try (AgingSession session = new AgingSession(helper)) {
            List<ServerPlayer> players = new ArrayList<>();
            players.add(session.join(session.at(8, 5, 8)));
            assertTurns(helper, session, players, "one player");
            players.add(session.join(session.at(60, 5, -40)));
            assertTurns(helper, session, players, "two players near the same chunks");
            players.get(0).setGameMode(GameType.SPECTATOR);
            assertTurns(helper, session, players, "a spectator and a player");
            players.get(1).setGameMode(GameType.SPECTATOR);
            assertTurns(helper, session, players, "two spectators");
        }
        helper.succeed();
    }

    private static void assertTurns(
            GameTestHelper helper, AgingSession session, List<ServerPlayer> players, String when) {
        players.forEach(player -> findPlayers(session, player));
        ServerLevel level = session.level;
        Map<ChunkPos, Integer> expected = new HashMap<>();
        for (LevelChunk chunk : session.loadedAround()) {
            ChunkPos pos = chunk.getPos();
            boolean near = players.stream()
                    .anyMatch(player -> !player.isSpectator()
                            && Math.hypot(player.getX() - pos.getMiddleBlockX(), player.getZ() - pos.getMiddleBlockZ()) < 128);
            if (near
                    && level.shouldTickBlocksAt(pos.toLong())
                    && level.getChunkSource().chunkMap.getDistanceManager().hasPlayersNearby(pos.toLong())) {
                expected.put(pos, 1);
            }
        }
        Map<ChunkPos, Integer> turns = new HashMap<>();
        for (int tick = 1_000; tick < 1_000 + ChunkRound.TICKS; tick++) {
            NearbyChunks.tick(level, tick, chunk -> turns.merge(chunk.getPos(), 1, Integer::sum));
        }
        helper.assertTrue(
                players.stream().allMatch(ServerPlayer::isSpectator) == expected.isEmpty(), "chunks for " + when + ": " + expected.size());
        helper.assertValueEqual(turns, expected, "turns with " + when);
    }

    /** 1,000 turns for each chunk. Only for Zeit, because in four days, Wetter could let it hail. */
    private static void pass(AgingSession session) {
        for (int i = 0; i < 20_000; i++) {
            ZeitMod.tick(session.server);
        }
    }

    /** Lets the game look again which chunks are near a player. */
    private static void findPlayers(AgingSession session, ServerPlayer player) {
        session.level.getChunkSource().move(player);
        session.level.getChunkSource().tick(() -> true, false);
    }

    @GameTest(template = TEMPLATE, batch = AgingSession.BATCH)
    public static void eachPartHasASwitch(GameTestHelper helper) {
        try (AgingSession session = new AgingSession(helper)) {
            session.hurry();
            BlockState bricks = Blocks.STONE_BRICKS.defaultBlockState();
            BlockPos moss = session.chosen(bricks, AgingKind.MOSSY);
            session.override(ZeitConfig.MOSS, false);
            BlockPos cracks = session.chosen(bricks, AgingKind.CRACKED);
            AgingRules.Plan other = session.plan(moss);
            helper.assertTrue(other == null || other.kind() == AgingKind.CRACKED, "moss is switched off");
            session.override(ZeitConfig.CRACKS, false);
            helper.assertTrue(session.plan(cracks) == null, "cracks are switched off");
            helper.assertFalse(AgingApi.get().isActive(), "both are off");
            helper.assertTrue(AgingRules.INSTANCE.hasTools(), "axes and honeycomb still work");
            session.override(ZeitConfig.CRACKS, true);
            helper.assertTrue(AgingApi.get().isActive(), "cracks are on");
            session.override(ZeitConfig.AMOUNT, 0.0);
            helper.assertTrue(session.plan(cracks) == null, "an amount of 0");
            AgingRules.setOtherMod(true);
            helper.assertFalse(AgingApi.get().isActive() || AgingRules.INSTANCE.hasTools(), "next to Immersive Weathering");
            AgingRules.setOtherMod(false);
            helper.assertTrue(AgingApi.get().isActive(), "without it");
            session.later(() -> KernCalendar.setSeasonMods(List.of()));
            KernCalendar.setSeasonMods(List.of("sereneseasons"));
            helper.assertFalse(AgingApi.get().isActive() || AgingRules.INSTANCE.hasTools(), "while Raureif is off");
        }
        helper.succeed();
    }

    /** Then nobody knows what must stay as it is, so nothing changes. */
    @GameTest(template = TEMPLATE, batch = AgingSession.BATCH)
    public static void brokenProtectionsProtectEverything(GameTestHelper helper) {
        try (AgingSession session = new AgingSession(helper)) {
            session.hurry();
            BlockPos pos = session.chosen(Blocks.STONE_BRICKS.defaultBlockState(), AgingKind.MOSSY);
            Protections usual = AgingRules.INSTANCE.protections;
            session.later(() -> AgingRules.INSTANCE.protections = usual);
            Protections broken = new Protections();
            AgingRules.INSTANCE.protections = broken;
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath(ZeitMod.ID, "gametest_broken");
            int[] asked = new int[1];
            broken.register(id, (level, place, state) -> {
                if (asked[0]++ < 1) {
                    return false;
                }
                throw new NoSuchMethodError("on purpose, for a test");
            });
            AgingApi api = AgingApi.get();
            helper.assertFalse(api.isProtected(session.level, pos), "while it works");
            helper.assertTrue(api.isProtected(session.level, pos), "when it fails");
            helper.assertTrue(api.isProtected(session.level, pos), "after it has failed");
            helper.assertTrue(api.next(session.level, pos).isEmpty(), "next");
            session.age(pos, pos, 200);
            helper.assertTrue(session.level.getBlockState(pos).is(Blocks.STONE_BRICKS), "aged with a broken protection");
            helper.assertValueEqual(asked[0], 2, "questions to the broken protection");
            try {
                broken.register(id, (level, place, state) -> false);
            } catch (IllegalArgumentException e) {
                helper.succeed();
                return;
            }
        }
        helper.fail("The same ID was accepted twice");
    }

    @GameTest(template = TEMPLATE, batch = AgingSession.BATCH)
    public static void otherModsCanPreventIt(GameTestHelper helper) {
        try (AgingSession session = new AgingSession(helper)) {
            session.hurry();
            AgingApi api = AgingApi.get();
            BlockPos pos = session.chosen(Blocks.STONE_BRICKS.defaultBlockState(), AgingKind.MOSSY);
            BlockState mossy = Blocks.MOSSY_STONE_BRICKS.defaultBlockState();
            helper.assertValueEqual(api.next(session.level, pos), Optional.of(mossy), "next");
            helper.assertValueEqual(api.renewed(mossy), Optional.of(Blocks.STONE_BRICKS.defaultBlockState()), "renewed");
            TestMachine.isProtected = true;
            helper.assertTrue(api.isProtected(session.level, pos) && api.next(session.level, pos).isEmpty(), "protected");
            session.age(pos, pos, 200);
            helper.assertTrue(session.level.getBlockState(pos).is(Blocks.STONE_BRICKS), "aged although protected");
            TestMachine.isProtected = false;
            List<String> events = new ArrayList<>();
            boolean[] isAllowed = new boolean[1];
            session.listen(BlockAgingEvent.class, event -> {
                events.add("aging " + event.getAfter().is(Blocks.MOSSY_STONE_BRICKS));
                event.setCanceled(!isAllowed[0]);
            });
            session.listen(BlockAgedEvent.class, event -> events.add("aged " + event.getLevel().getBlockState(event.getPos()).is(Blocks.MOSSY_STONE_BRICKS)));
            for (int i = 0; i < 1_000 && events.isEmpty(); i++) {
                session.age(pos, pos, 1);
            }
            helper.assertTrue(session.level.getBlockState(pos).is(Blocks.STONE_BRICKS), "aged although cancelled");
            isAllowed[0] = true;
            session.age(pos, pos, 200);
            helper.assertValueEqual(new TreeSet<>(events), new TreeSet<>(List.of("aging true", "aged true")), "events");
            helper.assertTrue(session.level.getBlockState(pos).is(Blocks.MOSSY_STONE_BRICKS), "does not age");
        }
        helper.succeed();
    }
}
