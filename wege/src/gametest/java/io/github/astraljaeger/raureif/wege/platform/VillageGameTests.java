package io.github.astraljaeger.raureif.wege.platform;

import io.github.astraljaeger.raureif.wege.domain.Distance;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.BuiltinStructureSets;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadType;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Whether villages are where a sign says. */
@GameTestHolder(WegeMod.ID)
@PrefixGameTestTemplate(false)
public final class VillageGameTests {
    private static final String TEMPLATE = "empty";

    private VillageGameTests() {}

    private static StructureSet set(ServerLevel level, ResourceKey<StructureSet> set) {
        return level.registryAccess().registryOrThrow(Registries.STRUCTURE_SET).getOrThrow(set);
    }

    /**
     * Asks the game itself, for every place in a large area. These sets have several structures with weights, others that they keep
     * away from, a frequency, or structures that are not made of jigsaws.
     */
    @GameTest(template = TEMPLATE, timeoutTicks = 2_400)
    public static void theGamePutsThemThere(GameTestHelper helper) {
        assertSame(helper, 12, List.of(
                BuiltinStructureSets.VILLAGES,
                BuiltinStructureSets.PILLAGER_OUTPOSTS,
                BuiltinStructureSets.RUINED_PORTALS,
                BuiltinStructureSets.SHIPWRECKS,
                BuiltinStructureSets.OCEAN_RUINS,
                BuiltinStructureSets.IGLOOS));
        helper.succeed();
    }

    static void assertSame(GameTestHelper helper, int cells, List<ResourceKey<StructureSet>> sets) {
        try (TestLevels levels = new TestLevels(helper).seed(7)) {
            ServerLevel level = levels.level();
            ChunkGeneratorStructureState state = level.getChunkSource().getGeneratorState();
            for (ResourceKey<StructureSet> key : sets) {
                StructureSet set = set(level, key);
                helper.assertTrue(Villages.isPredictable(set.placement()), "cannot tell: " + key.location());
                RandomSpreadStructurePlacement placement = (RandomSpreadStructurePlacement) set.placement();
                int there = 0;
                for (int i = 0; i < cells * cells; i++) {
                    ChunkPos chunk = placement.getPotentialStructureChunk(
                            level.getSeed(), (i % cells - cells / 2) * placement.spacing(), (i / cells - cells / 2) * placement.spacing());
                    Villages.Village said = Villages.find(TestLevels.context(level, chunk), state, set, chunk);
                    ChunkAccess real = level.getChunk(chunk.x, chunk.z, ChunkStatus.STRUCTURE_STARTS);
                    Optional<Holder<Structure>> made = set.structures().stream()
                            .map(StructureSet.StructureSelectionEntry::structure)
                            .filter(structure -> {
                                StructureStart start = real.getStartForStructure(structure.value());
                                return start != null && start.isValid();
                            })
                            .findFirst();
                    String where = key.location() + " at " + chunk + ": ";
                    helper.assertValueEqual(Optional.ofNullable(said).map(Villages.Village::structure), made, where + "structure");
                    if (said != null) {
                        there++;
                        // What a sign points to is the middle of its first piece. Other structures begin at a corner.
                        if (said.structure().is(Villages.SIGNPOSTED)) {
                            BlockPos middle = real.getStartForStructure(said.structure().value())
                                    .getPieces()
                                    .getFirst()
                                    .getBoundingBox()
                                    .getCenter();
                            helper.assertTrue(
                                    Math.abs(middle.getX() - said.x()) <= 1 && Math.abs(middle.getZ() - said.z()) <= 1,
                                    where + "in the middle of " + middle + ", but said " + said.x() + ", " + said.z());
                        }
                    }
                }
                helper.assertTrue(there > 0 && there < cells * cells, key.location() + ": " + there + ", so this proves nothing");
            }
        }
    }

    /** Then there is no sign. To ask for the rings of strongholds would wait for other threads. */
    @GameTest(template = TEMPLATE)
    @SuppressWarnings("deprecation")
    public static void whatNobodyCanTellIsLeftOut(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        StructurePlacement rings = set(level, BuiltinStructureSets.STRONGHOLDS).placement();
        helper.assertFalse(Villages.isPredictable(rings), "strongholds");
        StructurePlacement own = new RandomSpreadStructurePlacement(34, 8, RandomSpreadType.LINEAR, 1) {
            @Override
            protected boolean isPlacementChunk(ChunkGeneratorStructureState state, int x, int z) {
                return false;
            }
        };
        helper.assertFalse(Villages.isPredictable(own), "a kind of its own");
        StructurePlacement near = new RandomSpreadStructurePlacement(
                Vec3i.ZERO,
                StructurePlacement.FrequencyReductionMethod.DEFAULT,
                1f,
                1,
                Optional.of(new StructurePlacement.ExclusionZone(
                        level.registryAccess()
                                .registryOrThrow(Registries.STRUCTURE_SET)
                                .getHolderOrThrow(BuiltinStructureSets.STRONGHOLDS),
                        4)),
                34,
                8,
                RandomSpreadType.LINEAR);
        helper.assertFalse(Villages.isPredictable(near), "one that keeps away from strongholds");
        helper.succeed();
    }

    /** Looks at every place in reach instead of only the likely ones. */
    @GameTest(template = TEMPLATE, timeoutTicks = 2_400)
    public static void theNearestOneIsNamed(GameTestHelper helper) {
        try (TestLevels levels = new TestLevels(helper).seed(9)) {
            ServerLevel level = levels.level();
            StructureSet set = set(level, BuiltinStructureSets.VILLAGES);
            ChunkGeneratorStructureState state = level.getChunkSource().getGeneratorState();
            int signs = 0;
            int others = 0;
            List<Remains.Found> remains = Remains.find(level, 600, piece -> true);
            for (Remains.Found remain : remains) {
                double nearest = nearest(level, set, state, remain.piece().middle(), Planner.NEAREST_VILLAGE);
                helper.assertTrue(
                        nearest > Planner.NEAREST_VILLAGE,
                        "a village " + (int) nearest + " blocks from " + remain.piece().middle().toShortString());
            }
            for (Remains.Found remain : remains.subList(0, 60)) {
                BlockPos middle = remain.piece().middle();
                double nearest = nearest(level, set, state, middle, Planner.SIGN_RANGE);
                SignPost sign = remain.piece().sign();
                if (sign != null) {
                    signs++;
                    helper.assertTrue(nearest <= Planner.SIGN_RANGE, "a sign without a village at " + middle.toShortString());
                    others += Math.abs(sign.distance() - nearest) > 70 ? 1 : 0;
                }
            }
            helper.assertTrue(signs > 20 && others <= signs / 10, others + " of " + signs + " signs point to one farther away");
        }
        helper.succeed();
    }

    /** How far away it is, or a very large number. */
    private static double nearest(
            ServerLevel level, StructureSet set, ChunkGeneratorStructureState state, BlockPos middle, int range) {
        double nearest = Double.MAX_VALUE;
        for (ChunkPos chunk : ChunkPos.rangeClosed(new ChunkPos(middle), range / 16 + 4).toList()) {
            if (set.placement().isStructureChunk(state, chunk.x, chunk.z)) {
                Villages.Village village = Villages.find(TestLevels.context(level, chunk), state, set, chunk);
                if (village != null) {
                    nearest = Math.min(nearest, Distance.between(middle.getX(), middle.getZ(), village.x(), village.z()));
                }
            }
        }
        return nearest;
    }

    private static CompoundTag save(ServerLevel level, Remains.Found remain) {
        return remain.piece().createTag(StructurePieceSerializationContext.fromLevel(level));
    }

    /**
     * Other threads plan while this one, which is the thread of the server, only waits for them. If one of them asked for a chunk, or
     * for anything that only the server can do, all of them would hang.
     */
    @GameTest(template = TEMPLATE, timeoutTicks = 1_200)
    public static void manyThreadsPlanTheSameWithoutTheServer(GameTestHelper helper)
            throws ExecutionException, InterruptedException, TimeoutException {
        try (TestLevels levels = new TestLevels(helper).seed(11)) {
            ServerLevel level = levels.level();
            int loaded = level.getChunkSource().getLoadedChunksCount();
            RandomSpreadStructurePlacement placement = Remains.placement(level);
            List<ChunkPos> chunks = new ArrayList<>();
            for (int i = 0; i < 64; i++) {
                chunks.add(placement.getPotentialStructureChunk(
                        level.getSeed(), (i % 8 - 4) * placement.spacing(), (i / 8 - 4) * placement.spacing()));
            }
            List<CompletableFuture<List<Optional<CompoundTag>>>> threads = new ArrayList<>();
            for (int i = 0; i < 8; i++) {
                int first = i * 8;
                threads.add(new CompletableFuture<>());
                CompletableFuture<List<Optional<CompoundTag>>> result = threads.getLast();
                Thread thread = new Thread(
                        () -> {
                            try {
                                List<Optional<CompoundTag>> found = new ArrayList<>();
                                for (int j = 0; j < chunks.size(); j++) {
                                    found.add(null);
                                }
                                for (int j = 0; j < chunks.size(); j++) {
                                    int index = (first + j) % chunks.size(); // each thread in another order
                                    found.set(index, Remains.at(level, chunks.get(index)).map(remain -> save(level, remain)));
                                }
                                result.complete(found);
                            } catch (Throwable e) {
                                result.completeExceptionally(e);
                            }
                        },
                        "wege-gametest-" + i);
                thread.setDaemon(true);
                thread.start();
            }
            List<Optional<CompoundTag>> first = threads.getFirst().get(2, TimeUnit.MINUTES);
            for (CompletableFuture<List<Optional<CompoundTag>>> thread : threads) {
                helper.assertValueEqual(thread.get(2, TimeUnit.MINUTES), first, "what another thread has planned");
            }
            long signs = first.stream().flatMap(Optional::stream).filter(tag -> tag.contains("sign")).count();
            helper.assertTrue(signs > 3, "only " + signs + " signs, so this proves nothing");
            helper.assertValueEqual(level.getChunkSource().getLoadedChunksCount(), loaded, "chunks");
        }
        helper.succeed();
    }

    /** Without structures there are no villages either. A datapack with other ones changes what a sign names. */
    @GameTest(template = TEMPLATE)
    public static void onlyStructuresWithTheTagCount(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        List<String> tagged = level.registryAccess().registryOrThrow(Registries.STRUCTURE).holders()
                .filter(structure -> structure.is(Villages.SIGNPOSTED))
                .map(structure -> structure.key().location())
                .filter(id -> id.getNamespace().equals(ResourceLocation.DEFAULT_NAMESPACE))
                .map(ResourceLocation::getPath)
                .sorted()
                .toList();
        helper.assertValueEqual(
                tagged,
                List.of("village_desert", "village_plains", "village_savanna", "village_snowy", "village_taiga"),
                "what signs point to");
        helper.succeed();
    }
}
