package io.github.astraljaeger.raureif.wege.platform;

import io.github.astraljaeger.raureif.wege.domain.BridgeShape;
import io.github.astraljaeger.raureif.wege.domain.Compass;
import io.github.astraljaeger.raureif.wege.domain.Distance;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ChunkResult;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.structures.BuriedTreasurePieces;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** What chunks make of the plans. */
@GameTestHolder(WegeMod.ID)
@PrefixGameTestTemplate(false)
public final class RemainGameTests {
    private static final String TEMPLATE = "empty";

    /** Of a bridge, and nothing that grows or lies around by itself. */
    private static final Set<Block> MASONRY = Set.of(
            Blocks.STONE_BRICKS,
            Blocks.MOSSY_STONE_BRICKS,
            Blocks.CRACKED_STONE_BRICKS,
            Blocks.MOSSY_COBBLESTONE,
            Blocks.MOSSY_STONE_BRICK_STAIRS,
            Blocks.MOSSY_STONE_BRICK_WALL,
            Blocks.CHISELED_STONE_BRICKS);

    private RemainGameTests() {}

    private static List<ChunkPos> chunks(RemainPiece piece) {
        BoundingBox box = piece.getBoundingBox();
        return ChunkPos.rangeClosed(
                        new ChunkPos(box.minX() >> 4, box.minZ() >> 4), new ChunkPos(box.maxX() >> 4, box.maxZ() >> 4))
                .toList();
    }

    private static void make(ServerLevel level, List<ChunkPos> chunks) {
        chunks.forEach(chunk -> level.getChunk(chunk.x, chunk.z, ChunkStatus.FEATURES));
    }

    /** The game drops such a piece while it loads the chunk, and keeps the others. */
    @GameTest(template = TEMPLATE)
    public static void aDamagedBridgeIsDropped(GameTestHelper helper) {
        StructurePieceSerializationContext context = StructurePieceSerializationContext.fromLevel(helper.getLevel());
        BridgePiece bridge = new BridgePiece(new BridgeShape(1, 20), Direction.Axis.X, 0, 0, 70, 6, 6, 50, false);
        CompoundTag damaged = bridge.createTag(context);
        damaged.putInt("width", 2_000_000_000);
        ListTag pieces = new ListTag();
        pieces.add(damaged);
        pieces.add(bridge.createTag(context));
        List<StructurePiece> loaded = PiecesContainer.load(pieces, context).pieces();
        helper.assertValueEqual(loaded.size(), 1, "pieces");
        helper.assertValueEqual(((BridgePiece) loaded.getFirst()).width(), 20, "width");
        helper.succeed();
    }

    /** All blocks in the box of a remain, without the land deep below it. */
    private static Map<BlockPos, BlockState> blocks(ServerLevel level, RemainPiece piece) {
        Map<BlockPos, BlockState> blocks = new HashMap<>();
        BlockPos.betweenClosedStream(piece.getBoundingBox()).forEach(pos -> {
            BlockState state = chunk(level, pos).getBlockState(pos);
            if (!state.isAir()) {
                blocks.put(pos.immutable(), state);
            }
        });
        return blocks;
    }

    private static ChunkAccess chunk(ServerLevel level, BlockPos pos) {
        return level.getChunk(pos.getX() >> 4, pos.getZ() >> 4, ChunkStatus.FEATURES);
    }

    private static boolean isOurs(BlockState state) {
        return MASONRY.contains(state.getBlock())
                || state.is(Blocks.COBBLESTONE)
                || state.is(Blocks.GRAVEL)
                || state.is(Blocks.OAK_SIGN);
    }

    /**
     * The same bridge and the same path, from the first chunk to the last, from the last to the first, and all at once on the threads
     * of the game. Only trees of a chunk that was first can stand in the way of the next one, as everywhere in the game.
     */
    @GameTest(template = TEMPLATE, timeoutTicks = 6_000)
    public static void theOrderOfChunksDoesNotMatter(GameTestHelper helper) {
        try (TestLevels levels = new TestLevels(helper).seed(21)) {
            ServerLevel forwards = levels.level();
            ServerLevel backwards = levels.level();
            ServerLevel atOnce = levels.level();
            List<Remains.Found> remains = new ArrayList<>(
                    Remains.find(forwards, 5, piece -> piece instanceof BridgePiece && chunks(piece).size() > 1));
            remains.addAll(Remains.find(forwards, 5, piece -> piece instanceof PathPiece && chunks(piece).size() > 2));
            for (Remains.Found remain : remains) {
                List<ChunkPos> chunks = chunks(remain.piece());
                make(forwards, chunks);
                make(backwards, chunks.reversed());
                // Asked from another thread, because the game would finish one after the other for its own.
                CompletableFuture<List<CompletableFuture<ChunkResult<ChunkAccess>>>> all =
                        CompletableFuture.supplyAsync(() -> chunks.stream()
                                .map(chunk -> atOnce.getChunkSource().getChunkFuture(chunk.x, chunk.z, ChunkStatus.FEATURES, true))
                                .toList());
                while (!all.isDone() || !all.join().stream().allMatch(CompletableFuture::isDone)) {
                    if (!atOnce.getChunkSource().pollTask()) {
                        Thread.onSpinWait();
                    }
                }
                Map<BlockPos, BlockState> first = blocks(forwards, remain.piece());
                int ours = (int) first.values().stream().filter(RemainGameTests::isOurs).count();
                helper.assertTrue(ours >= 5, "only " + ours + " blocks at " + remain.piece().middle());
                assertSame(helper, remain, first, forwards, backwards, "from the last to the first");
                assertSame(helper, remain, first, forwards, atOnce, "all at once");
            }
        }
        helper.succeed();
    }

    private static void assertSame(
            GameTestHelper helper,
            Remains.Found remain,
            Map<BlockPos, BlockState> first,
            ServerLevel forwards,
            ServerLevel other,
            String how) {
        Map<BlockPos, BlockState> second = blocks(other, remain.piece());
        Set<BlockPos> places = new HashSet<>(first.keySet());
        places.addAll(second.keySet());
        for (BlockPos pos : places) {
            BlockState one = first.getOrDefault(pos, Blocks.AIR.defaultBlockState());
            BlockState two = second.getOrDefault(pos, Blocks.AIR.defaultBlockState());
            if ((isOurs(one) || isOurs(two)) && !one.equals(two)) {
                boolean tree = hasTree(forwards, pos) || hasTree(other, pos);
                helper.assertTrue(
                        tree, "chunks " + how + ": " + one + " and " + two + " at " + pos.toShortString() + " of " + remain.piece().middle());
            }
        }
    }

    private static boolean hasTree(ServerLevel level, BlockPos pos) {
        return BlockPos.betweenClosedStream(pos.offset(-1, 0, -1), pos.offset(1, 8, 1)).anyMatch(near -> {
            BlockState state = chunk(level, pos).getPos().equals(new ChunkPos(near))
                    ? chunk(level, pos).getBlockState(near)
                    : Blocks.AIR.defaultBlockState();
            return state.is(BlockTags.LOGS) || state.is(BlockTags.LEAVES);
        });
    }

    /** Bridges hang on a bank or a pillar, and paths lie on the ground. */
    @GameTest(template = TEMPLATE, timeoutTicks = 6_000)
    public static void nothingFloats(GameTestHelper helper) {
        try (TestLevels levels = new TestLevels(helper).seed(33)) {
            ServerLevel level = levels.level();
            for (Remains.Found remain : Remains.find(level, 12, piece -> piece instanceof BridgePiece && !piece.isSandy)) {
                make(level, chunks(remain.piece()));
                assertHeld(helper, level, remain.piece(), 15);
            }
            int paved = 0;
            for (Remains.Found remain : Remains.find(level, 12, piece -> piece instanceof PathPiece && !piece.isSandy)) {
                make(level, chunks(remain.piece()));
                Map<BlockPos, BlockState> blocks = blocks(level, remain.piece());
                for (Map.Entry<BlockPos, BlockState> entry : blocks.entrySet()) {
                    BlockPos pos = entry.getKey();
                    if (entry.getValue().is(Blocks.COBBLESTONE) || entry.getValue().is(Blocks.MOSSY_STONE_BRICKS)) {
                        paved++;
                        helper.assertTrue(blocks.containsKey(pos.below()), "nothing below " + pos.toShortString());
                        int ground = chunk(level, pos).getHeight(Heightmap.Types.OCEAN_FLOOR_WG, pos.getX() & 15, pos.getZ() & 15);
                        helper.assertTrue(ground >= pos.getY(), "higher than the ground: " + pos.toShortString());
                    }
                }
            }
            helper.assertTrue(paved > 50, "only " + paved + " blocks of path");
        }
        helper.succeed();
    }

    /** @param least how many blocks there must be */
    private static void assertHeld(GameTestHelper helper, ServerLevel level, RemainPiece piece, int least) {
        Map<BlockPos, BlockState> blocks = blocks(level, piece);
        Set<BlockPos> bridge = new HashSet<>();
        blocks.forEach((pos, state) -> {
            if (MASONRY.contains(state.getBlock())) {
                bridge.add(pos);
            }
        });
        helper.assertTrue(bridge.size() > least, "only " + bridge.size() + " blocks at " + piece.middle());
        Deque<BlockPos> held = new ArrayDeque<>();
        Set<BlockPos> safe = new HashSet<>();
        for (BlockPos pos : bridge) {
            BlockState below = blocks.getOrDefault(pos.below(), Blocks.AIR.defaultBlockState());
            if (!bridge.contains(pos.below()) && !below.isAir() && below.getFluidState().isEmpty() && !below.canBeReplaced()) {
                safe.add(pos);
                held.add(pos);
            }
        }
        while (!held.isEmpty()) {
            BlockPos pos = held.remove();
            for (Direction side : Direction.values()) {
                if (bridge.contains(pos.relative(side)) && safe.add(pos.relative(side))) {
                    held.add(pos.relative(side));
                }
            }
        }
        bridge.removeAll(safe);
        helper.assertTrue(bridge.isEmpty(), "in the air at " + bridge + " of " + piece.middle());
    }

    /** Whatever a chunk hears first: the text on a sign, and where the game has put the village. */
    @GameTest(template = TEMPLATE, timeoutTicks = 6_000)
    public static void signsTellTheTruth(GameTestHelper helper) {
        assertTrue(helper, new TestLevels(helper).seed(5), 12);
        helper.succeed();
    }

    static void assertTrue(GameTestHelper helper, TestLevels world, int count) {
        try (TestLevels levels = world) {
            ServerLevel level = levels.level();
            int read = 0;
            for (Remains.Found remain : Remains.find(level, count, piece -> piece.sign() != null)) {
                SignPost sign = remain.piece().sign();
                ChunkPos chunk = new ChunkPos(sign.x() >> 4, sign.z() >> 4);
                ChunkAccess made = level.getChunk(chunk.x, chunk.z, ChunkStatus.FULL);
                int y = made.getHeight(Heightmap.Types.WORLD_SURFACE, sign.x() & 15, sign.z() & 15);
                BlockPos pos = new BlockPos(sign.x(), y, sign.z());
                while (y > level.getMinBuildHeight() && !(level.getBlockEntity(pos.atY(y)) instanceof SignBlockEntity)) {
                    y--;
                }
                if (!(level.getBlockEntity(pos.atY(y)) instanceof SignBlockEntity block)) {
                    continue; // a tree or something else was in the way
                }
                read++;
                helper.assertTrue(level.getBlockState(pos.atY(y)).canSurvive(level, pos.atY(y)), "a sign in the air");
                helper.assertTrue(block.isWaxed(), "somebody could change it");
                Component[] lines = block.getFrontText().getMessages(false);
                helper.assertValueEqual(List.of(block.getBackText().getMessages(false)), List.of(lines), "the other side");
                String direction = key(lines[1]);
                int distance = Integer.parseInt(((TranslatableContents) lines[2].getContents()).getArgs()[0].toString());
                assertVillage(helper, level, pos, key(lines[0]), direction, distance);
            }
            helper.assertTrue(read >= count / 2, "only " + read + " of " + count + " signs");
        }
    }

    private static String key(Component line) {
        TranslatableContents text = (TranslatableContents) line.getContents();
        if (text.getFallback() == null || text.getFallback().isBlank()) {
            throw new IllegalStateException("players without the mod would read " + text.getKey());
        }
        return text.getKey().substring(text.getKey().indexOf('.', "sign.".length()) + 1);
    }

    /** Exactly between two directions, both are right, and one block decides. */
    private static boolean isTowards(String direction, int dx, int dz) {
        double said = Compass.valueOf(direction.toUpperCase(Locale.ROOT)).ordinal() * 45;
        double off = Math.abs((said - Math.toDegrees(Math.atan2(-dx, dz)) + 900) % 360 - 180);
        return off <= 23;
    }

    /** Looks for it as somebody does who only has the sign. */
    private static void assertVillage(
            GameTestHelper helper, ServerLevel level, BlockPos sign, String place, String direction, int distance) {
        int reach = (distance + 160) / 16;
        for (Structure structure : level.registryAccess().registryOrThrow(Registries.STRUCTURE)) {
            var id = level.registryAccess().registryOrThrow(Registries.STRUCTURE).getKey(structure);
            boolean isNamed = place.equals("place." + id.getNamespace() + "." + id.getPath());
            boolean isAny = place.equals("place")
                    && level.registryAccess().registryOrThrow(Registries.STRUCTURE).wrapAsHolder(structure).is(Villages.SIGNPOSTED);
            if (!isNamed && !isAny) {
                continue;
            }
            for (var placement : level.getChunkSource().getGeneratorState()
                    .getPlacementsForStructure(level.registryAccess().registryOrThrow(Registries.STRUCTURE).wrapAsHolder(structure))) {
                for (int x = -reach; x <= reach; x++) {
                    for (int z = -reach; z <= reach; z++) {
                        ChunkPos chunk = new ChunkPos((sign.getX() >> 4) + x, (sign.getZ() >> 4) + z);
                        if (!placement.isStructureChunk(level.getChunkSource().getGeneratorState(), chunk.x, chunk.z)) {
                            continue;
                        }
                        StructureStart start =
                                level.getChunk(chunk.x, chunk.z, ChunkStatus.STRUCTURE_STARTS).getStartForStructure(structure);
                        if (start == null || !start.isValid()) {
                            continue;
                        }
                        BlockPos middle = start.getPieces().getFirst().getBoundingBox().getCenter();
                        int dx = middle.getX() - sign.getX();
                        int dz = middle.getZ() - sign.getZ();
                        if (Math.abs(Distance.between(0, 0, dx, dz) - distance) <= 60
                                && isTowards(direction, dx, dz)) {
                            return;
                        }
                    }
                }
            }
        }
        helper.fail("no " + place + " " + distance + " blocks " + direction + " of " + sign.toShortString());
    }

    /** Both chunks leave out all of the span that it is in, keep the rest, and nothing of that hangs in the air. */
    @GameTest(template = TEMPLATE, timeoutTicks = 6_000)
    public static void buildingsOfOthersStayFree(GameTestHelper helper) {
        for (int along : new int[] {-11, -8, -6, -3, 0, 3, 6, 8, 11}) {
            try (TestLevels levels = new TestLevels(helper).seed(33)) {
                ServerLevel level = levels.level();
                Remains.Found remain = Remains.find(
                                level,
                                1,
                                piece -> piece instanceof BridgePiece bridge && !piece.isSandy && bridge.width() >= 17)
                        .getFirst();
                boolean isAlongX = remain.piece().getBoundingBox().getXSpan() == length(remain.piece());
                BlockPos building = remain.piece().middle().offset(isAlongX ? along : 0, 0, isAlongX ? 0 : along);
                List<ChunkPos> chunks = chunks(remain.piece());
                // As if the game had put it there. Its only piece is a single block.
                Structure other = level.registryAccess()
                        .registryOrThrow(Registries.STRUCTURE)
                        .getOrThrow(BuiltinStructures.BURIED_TREASURE);
                ChunkPos home = new ChunkPos(building);
                ChunkAccess chunk = level.getChunk(home.x, home.z, ChunkStatus.STRUCTURE_REFERENCES);
                chunk.setStartForStructure(
                        other,
                        new StructureStart(
                                other,
                                home,
                                0,
                                new PiecesContainer(List.of(new BuriedTreasurePieces.BuriedTreasurePiece(building)))));
                chunk.addReferenceForStructure(other, home.toLong());
                make(level, along % 2 == 0 ? chunks : chunks.reversed());
                assertHeld(helper, level, remain.piece(), 5);
                blocks(level, remain.piece()).forEach((pos, state) -> helper.assertFalse(
                        MASONRY.contains(state.getBlock())
                                && Math.abs(pos.getX() - building.getX()) <= 2
                                && Math.abs(pos.getZ() - building.getZ()) <= 2,
                        "in the way of the other building: " + pos.toShortString()));
            }
        }
        helper.succeed();
    }

    private static int length(RemainPiece piece) {
        return Math.max(piece.getBoundingBox().getXSpan(), piece.getBoundingBox().getZSpan());
    }

    /** Neither remains nor signs if a server has switched them off, or all structures of the game. */
    @GameTest(template = TEMPLATE, timeoutTicks = 2_400)
    public static void theyCanBeSwitchedOff(GameTestHelper helper) {
        ChunkPos chunk;
        try (TestLevels levels = new TestLevels(helper).seed(5)) {
            ServerLevel level = levels.level();
            chunk = Remains.find(level, 1, piece -> piece.sign() != null).getFirst().chunk();
            levels.set(WegeConfig.SIGNS, false);
            helper.assertTrue(Remains.at(level, chunk).orElseThrow().piece().sign() == null, "a sign");
            levels.set(WegeConfig.REMAINS, false);
            helper.assertTrue(Remains.at(level, chunk).isEmpty(), "a remain");
            helper.assertFalse(hasStart(level, chunk), "a remain in the chunk");
        }
        try (TestLevels levels = new TestLevels(helper).seed(5)) {
            helper.assertTrue(hasStart(levels.level(), chunk), "no remain, so this proves nothing");
        }
        try (TestLevels levels = new TestLevels(helper).seed(5, false)) {
            helper.assertFalse(hasStart(levels.level(), chunk), "a remain in a world without structures");
        }
        helper.succeed();
    }

    private static boolean hasStart(ServerLevel level, ChunkPos chunk) {
        StructureStart start = level.getChunk(chunk.x, chunk.z, ChunkStatus.STRUCTURE_STARTS)
                .getStartForStructure(Remains.structure(level));
        return start != null && start.isValid();
    }

    /** So it cannot take long, whatever a world looks like. */
    @GameTest(template = TEMPLATE, timeoutTicks = 2_400)
    public static void aPlanAsksForLittle(GameTestHelper helper) {
        try (TestLevels levels = new TestLevels(helper).seed(21)) {
            ServerLevel level = levels.level();
            var placement = Remains.placement(level);
            int most = 0;
            for (int i = 0; i < 400; i++) {
                ChunkPos chunk = placement.getPotentialStructureChunk(
                        level.getSeed(), (i % 20 - 10) * placement.spacing(), (i / 20 - 10) * placement.spacing());
                Planner planner = new Planner(TestLevels.context(level, chunk));
                planner.plan();
                most = Math.max(most, planner.ground().looks());
            }
            helper.assertTrue(most > 10 && most <= Ground.MOST_LOOKS + 12, "looks: " + most);
        }
        helper.succeed();
    }
}
