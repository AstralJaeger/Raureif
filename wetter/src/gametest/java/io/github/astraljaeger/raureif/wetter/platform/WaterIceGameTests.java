package io.github.astraljaeger.raureif.wetter.platform;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.api.ClimateSource;
import io.github.astraljaeger.raureif.wetter.domain.ChangeBudget;
import io.github.astraljaeger.raureif.wetter.platform.GroundMixinPlugin.Part;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.commands.FillBiomeCommand;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.storage.ChunkSerializer;
import net.minecraft.world.level.entity.PersistentEntitySectionManager;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.level.ChunkDataEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Each test runs within one tick and undoes its changes through {@link Session}. Flowing water moves in that tick too,
 * see {@link Session#flow}.
 */
@GameTestHolder(WetterMod.ID)
@PrefixGameTestTemplate(false)
public final class WaterIceGameTests {
    private static final String TEMPLATE = "empty";
    private static final String BATCH = "water_ice";
    private static final int MANY = 60;
    private static final BlockState WATER = Blocks.WATER.defaultBlockState();
    private static final BlockState STONE = Blocks.STONE.defaultBlockState();
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();

    private WaterIceGameTests() {}

    // Still water

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void stillWaterFreezesAndThaws(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            BlockPos pos = session.pos;
            session.floor();
            session.pool(pos.offset(-5, 0, -5), 2, 2, 1); // a source for machines
            session.pool(pos.offset(0, 0, -5), 5, 5, 3); // a lake
            session.pool(pos.offset(-5, 0, 3), 9, 1, 1); // a channel of sources
            Map<BlockPos, BlockState> before = session.blocks();
            session.setTemperature(0.5f);
            session.turns(MANY);
            session.assertSame(before, "at 0.5 degrees");

            session.setTemperature(-1);
            BlockPos middle = pos.offset(2, 0, -3);
            session.turnsAt(middle, MANY);
            session.assertBlock(middle, Blocks.WATER, "the middle of a lake before its edge");
            session.turns(MANY);
            session.shake();
            for (Map.Entry<BlockPos, BlockState> entry : before.entrySet()) {
                boolean surface = entry.getValue().is(Blocks.WATER) && entry.getKey().getY() == pos.getY();
                BlockState expected = surface ? Blocks.ICE.defaultBlockState() : entry.getValue();
                helper.assertTrue(
                        session.level.getBlockState(entry.getKey()) == expected, "in the frost: " + entry.getValue());
            }
            helper.assertValueEqual(session.entries(), 4 + 25 + 9, "stored positions");

            session.setTemperature(5);
            session.turns(MANY);
            session.shake();
            session.assertSame(before, "after the thaw");
            helper.assertValueEqual(session.entries(), 0, "stored positions after the thaw");
            helper.assertFalse(session.chunk(pos).hasData(FrozenWater.TYPE), "nothing must be stored any more");
        }
        helper.succeed();
    }

    /** The dates of the wiki, with the real temperatures. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void datesAreAsPromised(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            session.assertDates(Biomes.PLAINS, false, "winter", 7, "winter", 31);
            session.assertDates(Biomes.RIVER, false, "fall", 29, "spring", 9);
            session.assertDates(Biomes.TAIGA, false, "fall", 20, "spring", 18);
            session.assertDates(Biomes.SNOWY_PLAINS, false, "fall", 10, "spring", 28);
            session.assertDates(Biomes.RIVER, true, "winter", 7, "winter", 34);
            session.assertDates(Biomes.TAIGA, true, "fall", 32, "spring", 9);
            session.assertDates(Biomes.SNOWY_PLAINS, true, "fall", 22, "spring", 19);
            session.setBiome(Biomes.PLAINS);
            session.setDate("winter", 19);
            helper.assertFalse(WaterIce.INSTANCE.hasLongFrost(session.level, session.pos), "streams in plains");
            // A blizzard is too short to count.
            session.setEvent(-10f);
            helper.assertFalse(WaterIce.INSTANCE.hasLongFrost(session.level, session.pos), "streams in a blizzard");
            session.setEvent(null);
            session.setBiome(Biomes.FROZEN_PEAKS);
            session.setDate("summer", 19);
            helper.assertTrue(WaterIce.INSTANCE.hasLongFrost(session.level, session.pos), "streams on frozen peaks");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void waterStaysLiquidWhereItShould(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            BlockPos pos = session.pos;
            session.setTemperature(-10);
            session.assertFreezes(true, "in the open", () -> {});
            session.assertFreezes(false, "below a roof", () -> session.set(pos.above(3), Blocks.GLASS));
            session.assertFreezes(false, "below a lily pad", () -> session.set(pos.above(), Blocks.LILY_PAD));
            session.assertFreezes(false, "below frogspawn", () -> session.set(pos.above(), Blocks.FROGSPAWN));
            session.assertFreezes(false, "next to sugar cane", () -> {
                session.set(pos.west(), Blocks.SAND);
                session.set(pos.west().above(), Blocks.SUGAR_CANE);
            });
            session.assertFreezes(false, "8 blocks from a heat source", () -> session.set(pos.east(8), Blocks.MAGMA_BLOCK));
            session.assertFreezes(true, "9 blocks from a heat source", () -> session.set(pos.east(9), Blocks.MAGMA_BLOCK));
            session.assertFreezes(false, "near a light", () -> {
                session.set(pos.east(2).above(), Blocks.SEA_LANTERN);
                session.updateLight();
            });
            session.set(pos.east(2).above(), AIR);
            session.updateLight();
            session.assertFreezes(true, "next to a chest", () -> session.set(pos.east(), Blocks.CHEST));
            session.override(WetterConfig.ICE_DISTANCE, 3);
            session.assertFreezes(false, "3 blocks from a chest", () -> session.set(pos.east(3).above(5), Blocks.CHEST));
            session.assertFreezes(true, "4 blocks from a chest", () -> session.set(pos.east(4), Blocks.CHEST));
            session.override(WetterConfig.ICE_DISTANCE, 0);
            session.assertFreezes(false, "around a boat", () -> session.spawn(EntityType.BOAT, pos));
            session.assertFreezes(false, "around a fish", () -> session.spawn(EntityType.COD, pos));
            session.assertFreezes(false, "next to a fish in shallow water", () -> {
                session.set(pos.south(), WATER);
                session.set(pos.south(2), WATER);
                session.spawn(EntityType.COD, pos.south(2));
            });
            session.assertFreezes(false, "above a swimmer", () -> {
                session.pool(pos.offset(-1, 0, -1), 3, 3, 5);
                session.spawn(EntityType.PIG, pos.below(4));
            });
            session.assertFreezes(true, "above a fish in deep water", () -> {
                session.pool(pos, 1, 1, 5);
                session.spawn(EntityType.COD, pos.below(4));
            });
            session.assertFreezes(true, "above a waterlogged slab", () -> session.set(
                    pos.below(),
                    Blocks.OAK_SLAB
                            .defaultBlockState()
                            .setValue(BlockStateProperties.WATERLOGGED, true)));
            session.setBiome(Biomes.OCEAN);
            session.assertFreezes(false, "in an ocean", () -> {});
            session.setBiome(Biomes.FROZEN_OCEAN);
            session.assertFreezes(true, "in a frozen ocean", () -> {});
        }
        helper.succeed();
    }

    /** The game gives a chunk its turns as soon as its blocks are loaded, and its creatures can follow much later. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void waterWaitsUntilCreaturesAreLoaded(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            ChunkPos chunk = new ChunkPos(session.pos);
            // Towards the border of the chunk that is nearer. A creature in the next chunk can reach 2 blocks out of it, and
            // 4 more stay liquid.
            boolean west = (session.pos.getX() & 15) < 8;
            BlockPos start = new BlockPos(chunk.getBlockX(west ? 0 : 15), session.pos.getY(), session.pos.getZ());
            BlockPos near = start.relative(west ? Direction.EAST : Direction.WEST, west ? 5 : 6);
            BlockPos far = near.relative(west ? Direction.EAST : Direction.WEST);
            ChunkPos neighbour = new ChunkPos(chunk.x + (west ? -1 : 1), chunk.z);
            session.setTemperature(-10);
            session.floor();
            session.set(near, WATER);
            session.withoutCreatures(chunk, () -> session.turnsAt(near, MANY));
            session.assertBlock(near, Blocks.WATER, "without the creatures of its chunk");
            session.withoutCreatures(neighbour, () -> session.turnsAt(near, MANY));
            session.assertBlock(near, Blocks.WATER, "without the creatures of the next chunk");
            session.turnsAt(near, MANY);
            session.assertBlock(near, Blocks.ICE, "with all creatures");
            session.set(near, STONE);
            session.set(far, WATER);
            session.withoutCreatures(neighbour, () -> session.turnsAt(far, MANY));
            session.assertBlock(far, Blocks.ICE, "too far away from the next chunk");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void heatThawsIceInTheFrost(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            BlockPos pos = session.pos;
            session.floor();
            session.pool(pos, 2, 2, 1);
            session.set(pos.offset(-4, 0, 0), Blocks.WATER);
            session.set(pos.offset(-4, -1, 0), Blocks.WATER);
            Map<BlockPos, BlockState> before = session.blocks();
            session.setTemperature(-10);
            session.turns(MANY);
            session.assertBlock(pos, Blocks.ICE, "without heat");
            // Ice from the generator of the world has no entry.
            session.set(pos.offset(-4, 0, 0), AIR);
            session.set(pos.offset(-4, 0, 0), Blocks.ICE);
            session.set(pos.above(6), Blocks.MAGMA_BLOCK.defaultBlockState());
            session.set(pos.above(6), AIR);
            session.set(pos.offset(3, 1, 0), Blocks.MAGMA_BLOCK);
            session.turns(MANY);
            session.set(pos.offset(3, 1, 0), AIR);
            session.assertSame(before, "with heat");
            // Heat must not be slower just above the limit than in a hard frost.
            session.turns(MANY);
            session.set(pos.offset(3, 1, 0), Blocks.MAGMA_BLOCK);
            session.setTemperature(0.01f);
            session.turns(1);
            session.set(pos.offset(3, 1, 0), AIR);
            session.assertBlock(pos, Blocks.WATER, "with heat at 0.01 degrees");

            BlockPos device = pos.offset(0, 12, 0);
            session.restore.push(() -> ClimateApi.get().setSources(session.level, device));
            session.setTemperature(-10);
            ClimateApi.get().setSources(session.level, device, ClimateSource.warm(12).toward(Direction.DOWN));
            session.turns(MANY);
            session.assertBlock(pos, Blocks.WATER, "below a heater");
            ClimateApi.get().setSources(session.level, device, ClimateSource.warm(12).toward(Direction.UP));
            session.turns(MANY);
            session.assertBlock(pos, Blocks.ICE, "below a heater that is turned around");
            session.setTemperature(5);
            ClimateApi.get().setSources(session.level, device, ClimateSource.cold(16));
            session.turns(MANY);
            session.assertBlock(pos, Blocks.WATER, "something cold makes no ice and keeps none");
        }
        helper.succeed();
    }

    // Ice of players and of the world

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void iceOfPlayersStays(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            BlockPos pos = session.pos;
            session.floor();
            for (int x = -6; x <= 6; x++) {
                session.set(pos.offset(x, 0, -6), Blocks.ICE); // a road for boats
                session.set(pos.offset(x, 0, -4), Blocks.PACKED_ICE);
                session.set(pos.offset(x, 0, -2), Blocks.BLUE_ICE);
            }
            session.pool(pos.offset(-6, 0, 0), 13, 5, 3);
            for (int x = -6; x <= 6; x++) {
                session.set(pos.offset(x, 1, 2), Blocks.ICE); // a bridge on top of a lake
            }
            BlockPos generated = pos.offset(0, 0, 4);
            session.set(generated, Blocks.ICE);
            session.setTemperature(20);
            Map<BlockPos, BlockState> before = session.blocks();
            session.turns(MANY);
            session.shake();
            session.assertBlock(generated, Blocks.WATER, "ice in the surface of a lake");
            before.put(generated, WATER);
            session.assertSame(before, "in summer");
        }
        helper.succeed();
    }

    /**
     * Whatever happens to the ice, new ice of a player at the same place must stay in summer. Each way to change a block
     * is one step here.
     */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void wrongPositionsAreForgotten(GameTestHelper helper) {
        Map<String, Consumer<Session>> changes = new LinkedHashMap<>();
        changes.put("broken", session -> session.level.destroyBlock(session.pos, false));
        changes.put("broken by a player", session -> {
            Player player = session.player();
            BlockState ice = session.level.getBlockState(session.pos);
            session.level.removeBlock(session.pos, false);
            ice.getBlock().playerDestroy(session.level, player, session.pos, ice, null, ItemStack.EMPTY);
            session.assertBlock(session.pos, Blocks.WATER, "ice broken by hand");
        });
        changes.put(
                "explosion",
                session -> session.level.explode(
                        null,
                        session.pos.getX() + 0.5,
                        session.pos.getY() + 1.5,
                        session.pos.getZ() + 0.5,
                        3,
                        Level.ExplosionInteraction.TNT));
        changes.put("piston", session -> {
            BlockPos piston = session.pos.west();
            session.set(session.pos.east(), AIR);
            session.set(
                    piston,
                    Blocks.PISTON
                            .defaultBlockState()
                            .setValue(BlockStateProperties.FACING, Direction.EAST));
            session.set(piston.below(), Blocks.REDSTONE_BLOCK);
            session.level.getBlockState(piston).triggerEvent(session.level, piston, 0, Direction.EAST.get3DDataValue());
            helper.assertFalse(session.level.getBlockState(session.pos).is(Blocks.ICE), "the piston must push the ice");
        });
        changes.put("setblock with ice", session -> session.command("setblock %s minecraft:ice"));
        changes.put("fill with ice", session -> session.command("fill %1$s %1$s minecraft:ice"));
        changes.put("setblock with air", session -> session.command("setblock %s minecraft:air"));
        changes.put("clone", session -> {
            session.set(session.pos.above(5), Blocks.ICE);
            session.command("clone " + session.at(session.pos.above(5)) + " " + session.at(session.pos.above(5)) + " %s");
            session.set(session.pos.above(5), AIR);
        });
        changes.put("structure", session -> {
            session.set(session.pos.above(5), Blocks.ICE);
            StructureTemplate template = new StructureTemplate();
            template.fillFromWorld(session.level, session.pos.above(5), new BlockPos(1, 1, 1), false, null);
            session.set(session.pos.above(5), AIR);
            template.placeInWorld(
                    session.level, session.pos, session.pos, new StructurePlaceSettings(), session.random, 2);
        });
        changes.put("a mod that uses the chunk", session -> session.chunk(session.pos)
                .setBlockState(session.pos, Blocks.ICE.defaultBlockState(), false));
        changes.put("a mod that uses the section", session -> {
            LevelChunk chunk = session.chunk(session.pos);
            chunk.getSection(chunk.getSectionIndex(session.pos.getY()))
                    .setBlockState(session.pos.getX() & 15, session.pos.getY() & 15, session.pos.getZ() & 15, STONE);
            session.turnsAt(session.pos, 1);
        });
        try (Session session = new Session(helper)) {
            BlockPos pos = session.pos;
            for (boolean stream : new boolean[] {false, true}) {
                for (Map.Entry<String, Consumer<Session>> change : changes.entrySet()) {
                    session.clear();
                    session.floor();
                    session.set(pos, WATER);
                    session.freezeOne(pos);
                    change.getValue().accept(session);
                    BlockState own = (stream ? Blocks.PACKED_ICE : Blocks.ICE).defaultBlockState();
                    session.set(pos, own);
                    session.setTemperature(25);
                    session.turnsAt(pos, MANY);
                    helper.assertTrue(session.level.getBlockState(pos) == own, change.getKey() + ": ice of a player");
                    helper.assertValueEqual(session.entries(), 0, "stored positions after: " + change.getKey());
                }
            }
        }
        helper.succeed();
    }

    /** In the middle of winter, through the files of the game. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void positionsAreSaved(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            BlockPos pos = session.pos;
            session.floor();
            session.set(pos, WATER);
            session.freezeOne(pos);
            LevelChunk chunk = session.chunk(pos);
            CompoundTag saved = ChunkSerializer.write(session.level, chunk);
            NeoForge.EVENT_BUS.post(new ChunkDataEvent.Save(chunk, session.level, saved));
            CompoundTag stored = saved.getCompound("neoforge:attachments").getCompound("raureif_wetter:frozen_water");
            helper.assertValueEqual(stored.getInt("version"), 1, "format version");
            helper.assertValueEqual(stored.getIntArray("blocks").length, 1, "stored positions");

            helper.assertValueEqual(session.load(saved, pos), FrozenWater.STILL, "after loading");
            // Saved once more while Raureif was off, which leaves the old time there.
            CompoundTag later = saved.copy();
            later.putLong("LastUpdate", saved.getLong("LastUpdate") + 1);
            helper.assertValueEqual(session.load(later, pos), FrozenWater.NONE, "after a time without Raureif");
            CompoundTag newer = saved.copy();
            newer.getCompound("neoforge:attachments")
                    .getCompound("raureif_wetter:frozen_water")
                    .putInt("version", 2);
            helper.assertValueEqual(session.load(newer, pos), FrozenWater.NONE, "from a later version");
            CompoundTag broken = saved.copy();
            broken.getCompound("neoforge:attachments")
                    .getCompound("raureif_wetter:frozen_water")
                    .putIntArray("blocks", new int[] {-1, 31, stored.getIntArray("blocks")[0]});
            helper.assertValueEqual(session.load(broken, pos), FrozenWater.STILL, "with damaged entries");

            session.setTemperature(20);
            session.turnsAt(pos, MANY);
            CompoundTag thawed = ChunkSerializer.write(session.level, chunk);
            helper.assertFalse(
                    thawed.getCompound("neoforge:attachments").contains("raureif_wetter:frozen_water"),
                    "nothing must be saved after the thaw");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void switchedOffMeansNoChange(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            BlockPos pos = session.pos;
            session.floor();
            session.set(pos, WATER);
            session.set(pos.east(3), WATER);
            session.freezeOne(pos);
            session.override(WetterConfig.SNOW, false);
            session.setTemperature(20);
            Map<BlockPos, BlockState> before = session.blocks();
            session.vanillaTurns(pos, MANY);
            session.vanillaTurns(pos.east(3), MANY);
            session.assertSame(before, "switched off, in plains");
            helper.assertValueEqual(session.entries(), 1, "stored positions while switched off");
            session.setBiome(Biomes.SNOWY_PLAINS);
            session.vanillaTurns(pos.east(3), MANY);
            session.assertBlock(pos.east(3), Blocks.ICE, "vanilla ice in snowy plains");
            helper.assertValueEqual(session.entries(), 1, "ice of the game must not be stored");
            session.set(pos.east(3), WATER);
            session.override(WetterConfig.SNOW, true);
            session.vanillaTurns(pos, MANY);
            session.vanillaTurns(pos.east(3), MANY);
            session.assertBlock(pos, Blocks.WATER, "switched on again");
            session.assertBlock(pos.east(3), Blocks.WATER, "snowy plains at 20 degrees");

            // The same if a mixin is missing.
            for (Part part : List.of(Part.ICE, Part.POSITIONS)) {
                WaterIce without = new WaterIce(ClimateApi.get(), Snowfall.INSTANCE, each -> each != part);
                helper.assertFalse(without.isOn(session.level), "without " + part);
            }
            helper.assertTrue(WaterIce.INSTANCE.isOn(session.level), "with all mixins");
        }
        helper.succeed();
    }

    // Streams. Each is built, frozen in deep winter and thawed in summer.

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true, timeoutTicks = 400)
    public static void waterfallComesBack(GameTestHelper helper) {
        assertStream(helper, "waterfall", true, session -> {
            session.floor();
            // A source in a notch at the edge of a cliff, from which water falls 6 blocks and spreads on the ground.
            for (BlockPos place : BlockPos.betweenClosed(session.pos.offset(-9, 1, -9), session.pos.offset(-4, 7, 9))) {
                session.set(place, STONE);
            }
            BlockPos source = session.pos.offset(-4, 7, 0);
            session.pour(source);
        });
    }

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true, timeoutTicks = 400)
    public static void longStreamComesBack(GameTestHelper helper) {
        assertStream(helper, "long stream", true, session -> {
            // Steps down a slope in open terrain, without walls at the sides.
            for (int x = -9; x <= 9; x++) {
                int height = x < -7 ? 6 : x < -4 ? 4 : x < -1 ? 2 : 0;
                for (int z = -9; z <= 9; z++) {
                    for (int y = -3; y <= height; y++) {
                        session.set(session.pos.offset(x, y, z), STONE);
                    }
                }
            }
            session.pour(session.pos.offset(-7, 5, -1));
            session.pour(session.pos.offset(-7, 5, 1));
        });
    }

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true, timeoutTicks = 400)
    public static void channelAtAMachineComesBack(GameTestHelper helper) {
        assertStream(helper, "channel", true, session -> {
            session.floor();
            for (int x = -4; x <= 3; x++) {
                session.set(session.pos.offset(x, 0, 0), AIR);
            }
            session.set(session.pos.offset(4, 0, 0), Blocks.HOPPER);
            session.set(session.pos.offset(3, 1, 1), Blocks.CHEST);
            session.pour(session.pos.offset(-4, 0, 0));
        });
    }

    /** A roof keeps water liquid, but water without a beginning dries up below it, and has to come back too. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true, timeoutTicks = 400)
    public static void streamBelowARoofComesBack(GameTestHelper helper) {
        assertStream(helper, "roof", null, session -> {
            session.floor();
            for (BlockPos place : BlockPos.betweenClosed(session.pos.offset(-9, 1, -9), session.pos.offset(-4, 7, 9))) {
                session.set(place, STONE);
            }
            for (BlockPos place : BlockPos.betweenClosed(session.pos.offset(1, 3, -9), session.pos.offset(2, 3, 9))) {
                session.set(place, Blocks.GLASS);
            }
            session.pour(session.pos.offset(-4, 7, 0));
        });
    }

    /** Water that has found its way before something was built. It would take another way if it started again. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void oldStreamComesBackAsItWas(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            session.setBiome(Biomes.SNOWY_PLAINS);
            session.floor();
            session.pour(session.pos.above());
            session.flow();
            // A hole close to the source. New water would only run there.
            session.set(session.pos.offset(2, 0, 0), AIR);
            session.set(session.pos.offset(2, -1, 0), AIR);
            session.shake();
            Map<BlockPos, BlockState> before = session.blocks();
            helper.assertTrue(session.count(Blocks.WATER) > 60, "water must be everywhere around");
            session.setDate("winter", 19);
            for (int i = 0; i < 80; i++) {
                session.turns(1);
            }
            helper.assertTrue(session.count(Blocks.PACKED_ICE) > 60, "all of it must freeze");
            session.setDate("summer", 19);
            for (int i = 0; i < 80; i++) {
                session.turns(1);
                session.flow();
            }
            session.assertSame(before, "after the thaw");
        }
        helper.succeed();
    }

    /**
     * Someone changes a frozen stream on open ground: melts or breaks its beginning, or takes a block out of it. Its water
     * must never run around the ice that is left.
     */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true, timeoutTicks = 400)
    public static void changedStreamDoesNotFlood(GameTestHelper helper) {
        BlockPos beginning = new BlockPos(-2, 1, 0);
        BlockPos light = beginning.west(2);
        Map<String, Consumer<Session>> changes = new LinkedHashMap<>();
        changes.put("light melts the beginning", session -> {
            session.set(session.pos.offset(light), Blocks.SEA_LANTERN);
            session.updateLight();
            BlockPos source = session.pos.offset(beginning);
            for (int i = 0; i < 5; i++) {
                session.level.getBlockState(source).randomTick(session.level, source, session.random);
            }
            session.assertBlock(source, Blocks.WATER, "melted by vanilla");
        });
        changes.put("a player breaks the beginning", session -> {
            BlockPos source = session.pos.offset(beginning);
            BlockState ice = session.level.getBlockState(source);
            session.level.removeBlock(source, false);
            ice.getBlock().playerDestroy(session.level, session.player(), source, ice, null, ItemStack.EMPTY);
            session.assertBlock(source, Blocks.WATER, "broken by hand");
        });
        changes.put("a gap at the start", session -> session.level.removeBlock(session.pos.offset(-1, 1, 0), false));
        changes.put("a gap", session -> session.level.removeBlock(session.pos.offset(0, 1, 0), false));
        changes.put("a wide gap", session -> {
            session.level.removeBlock(session.pos.offset(-1, 1, 0), false);
            session.level.removeBlock(session.pos.offset(0, 1, 0), false);
        });
        changes.forEach((name, change) -> {
            try (Session session = new Session(helper)) {
                session.setBiome(Biomes.SNOWY_PLAINS);
                session.floor();
                // Water runs straight to this hole. The ground on both sides stays dry.
                session.set(session.pos.offset(2, 0, 0), AIR);
                session.set(session.pos.offset(2, -1, 0), AIR);
                session.pour(session.pos.offset(beginning));
                session.flow();
                Map<BlockPos, BlockState> before = session.blocks();
                helper.assertValueEqual(session.count(Blocks.WATER), 7L, name + ": blocks of water");
                session.setDate("winter", 19);
                for (int i = 0; i < 80; i++) {
                    session.turns(1);
                }
                helper.assertValueEqual(session.count(Blocks.PACKED_ICE), 6L, name + ": frozen blocks");
                change.accept(session);
                session.afterTick();
                session.flow();
                session.set(session.pos.offset(light), AIR);
                session.updateLight();
                session.assertNoFlood(before, name + ", in winter");
                for (int i = 0; i < 40; i++) {
                    session.turns(1);
                    session.afterTick();
                    session.flow();
                    session.assertNoFlood(before, name + ", later in winter");
                }
                session.setDate("summer", 19);
                // The beginning has its turn first, and its water runs before anything else has one.
                session.turnsAt(session.pos.offset(beginning), 3);
                session.afterTick();
                session.flow();
                session.assertNoFlood(before, name + ", when the beginning thaws");
                for (int i = 0; i < 80; i++) {
                    session.turns(1);
                    session.afterTick();
                    session.flow();
                    session.assertNoFlood(before, name + ", in summer");
                }
                session.assertSame(before, name + ", after the thaw");
            }
        });
        helper.succeed();
    }

    /** Hundreds of blocks of ice on open ground, of which only the beginning ever gets a turn. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true, timeoutTicks = 400)
    public static void hugeStreamThawsFromItsBeginning(GameTestHelper helper) {
        assertThawsFromItsBeginning(helper, new BlockPos(0, 6, 0), 150, session -> {
            session.floor();
            // From a table, water falls on all sides and covers the ground around.
            for (BlockPos place : BlockPos.betweenClosed(session.pos.offset(-1, 1, -1), session.pos.offset(1, 5, 1))) {
                session.set(place, STONE);
            }
        }, session -> {});
    }

    /** Water that falls has its full range again where it lands, so it reaches ice far behind a gap. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void longGapWithAFallIsBridged(GameTestHelper helper) {
        assertThawsFromItsBeginning(helper, new BlockPos(-6, 5, 0), 12, session -> {
            session.floor();
            // Two channels, one above the other.
            for (BlockPos place : BlockPos.betweenClosed(session.pos.offset(-7, 1, -1), session.pos.offset(8, 5, 1))) {
                session.set(place, STONE);
            }
            for (int x = -6; x <= 7; x++) {
                for (int y = x < 0 ? 5 : 1; y <= 5; y++) {
                    session.set(session.pos.offset(x, y, 0), AIR);
                }
            }
        }, session -> {
            for (BlockPos place : BlockPos.betweenClosed(session.pos.offset(-5, 1, 0), session.pos.offset(3, 5, 0))) {
                if (session.level.getBlockState(place).is(Blocks.PACKED_ICE)) {
                    session.level.removeBlock(place, false);
                }
            }
        });
    }

    private static void assertThawsFromItsBeginning(
            GameTestHelper helper, BlockPos beginning, int least, Consumer<Session> build, Consumer<Session> change) {
        try (Session session = new Session(helper)) {
            session.setBiome(Biomes.SNOWY_PLAINS);
            build.accept(session);
            BlockPos source = session.pos.offset(beginning);
            session.pour(source);
            session.flow();
            Map<BlockPos, BlockState> before = session.blocks();
            session.setDate("winter", 19);
            for (int i = 0; i < 80; i++) {
                session.turns(1);
            }
            long ice = session.count(Blocks.PACKED_ICE);
            helper.assertTrue(ice >= least, "frozen blocks: " + ice);
            change.accept(session);
            session.afterTick();
            helper.assertTrue(session.count(Blocks.PACKED_ICE) > 0, "some ice must be left");
            session.setDate("summer", 19);
            for (int i = 0; i < 40; i++) {
                session.turnsAt(source, 1);
                session.flow();
                session.assertNoFlood(before, "turn " + i);
                helper.assertTrue(
                        !session.level.getBlockState(source).is(Blocks.WATER) || session.count(Blocks.PACKED_ICE) == 0,
                        "the beginning has thawed before the rest");
            }
            session.assertSame(before, "after the thaw");
        }
        helper.succeed();
    }

    /** What has thawed must not freeze again before the frost is back. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void waterfallDoesNotFreezeInSpring(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            session.setBiome(Biomes.SNOWY_PLAINS);
            session.floor();
            BlockPos top = session.pos.above(5);
            for (int y = 1; y <= 5; y++) {
                session.set(session.pos.above(y), WATER.setValue(LiquidBlock.LEVEL, 8));
            }
            session.setDate("winter", 19);
            session.turnsAt(top, 1);
            session.assertBlock(session.pos.above(), Blocks.PACKED_ICE, "the lower end");
            session.set(session.pos.above(), WATER.setValue(LiquidBlock.LEVEL, 8));
            session.setDate("spring", 21); // about -4 degrees
            session.turnsAt(top, 3);
            session.assertBlock(top, Blocks.PACKED_ICE, "the upper end after three turns with this random number");
            helper.assertFalse(
                    session.level.getBlockState(session.pos.above()).is(Blocks.PACKED_ICE), "frozen at -4 degrees");
        }
        helper.succeed();
    }

    /** The source is inside the rock, so it never freezes itself. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true, timeoutTicks = 400)
    public static void springInTheRockComesBack(GameTestHelper helper) {
        assertStream(helper, "spring", true, session -> {
            session.floor();
            for (BlockPos pos : BlockPos.betweenClosed(session.pos.offset(-6, 1, -2), session.pos.offset(-3, 5, 2))) {
                session.set(pos, STONE);
            }
            session.set(session.pos.offset(-3, 3, 0), AIR);
            session.pour(session.pos.offset(-4, 3, 0));
        });
    }

    /** Warm water that runs into the cold must neither be dammed up on open ground nor run anywhere else. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true, timeoutTicks = 400)
    public static void heatedSourceWithAColdOutlet(GameTestHelper helper) {
        // On open ground, all of it stays liquid.
        assertStream(helper, "heated, open", false, session -> {
            session.floor();
            session.set(session.pos.offset(-8, 0, 0), Blocks.MAGMA_BLOCK);
            session.pour(session.pos.offset(-1, 1, 0)); // runs up to 14 blocks away from the heat
        });
        // In a channel, the part that is too far away freezes.
        assertStream(helper, "heated, channel", null, session -> {
            session.floor();
            session.set(session.pos.offset(-8, 0, 0), Blocks.MAGMA_BLOCK);
            for (int x = -3; x <= 4; x++) {
                session.set(session.pos.offset(x, 0, 0), AIR);
            }
            session.pour(session.pos.offset(-3, 0, 0));
        });
    }

    /** When something wakes up the water while it freezes and thaws. Ice cuts parts off, and those then dry up. */
    private enum Updates {
        NEVER,
        IN_WINTER,
        ALWAYS
    }

    /** @param freezes whether everything under the open sky must freeze, or nothing. Null for a part of it. */
    private static void assertStream(GameTestHelper helper, String name, Boolean freezes, Consumer<Session> build) {
        for (Updates updates : Updates.values()) {
            try (Session session = new Session(helper)) {
                String title = name + ", updates " + updates;
                session.setBiome(Biomes.SNOWY_PLAINS);
                session.setDate("summer", 19);
                build.accept(session);
                session.flow();
                Map<BlockPos, BlockState> before = session.blocks();
                long water = before.values().stream()
                        .filter(state -> state.is(Blocks.WATER))
                        .count();
                helper.assertTrue(water >= 5, title + ": blocks of water " + water);

                session.setDate("winter", 19);
                for (int i = 0; i < 80; i++) {
                    session.turns(1);
                    if (updates != Updates.NEVER) {
                        session.shake();
                    }
                    session.assertNoFlood(before, title + ", freezing");
                }
                long ice = session.count(Blocks.ICE) + session.count(Blocks.PACKED_ICE);
                if (freezes == null) {
                    helper.assertTrue(ice > 0 && ice < water, title + ": frozen blocks " + ice + " of " + water);
                } else if (freezes) {
                    helper.assertTrue(ice >= Math.min(water, 7), title + ": frozen blocks " + ice + " of " + water);
                    helper.assertValueEqual(session.exposedWater(), 0, title + ": liquid blocks under the open sky");
                } else {
                    helper.assertValueEqual(ice, 0L, title + ": frozen blocks");
                    session.assertSame(before, title + ", in winter");
                }

                session.setDate("summer", 19);
                for (int i = 0; i < 80; i++) {
                    session.turns(1);
                    session.flow();
                    if (updates == Updates.ALWAYS) {
                        session.shake();
                    }
                    session.assertNoFlood(before, title + ", thawing");
                }
                session.flow();
                session.assertSame(before, title + ", after the thaw");
                session.shake();
                session.assertSame(before, title + ", after an update");
                helper.assertValueEqual(session.entries(), 0, title + ": stored positions");
            }
        }
        helper.succeed();
    }

    /** Broken by hand, packed ice leaves nothing. So nobody gets a source out of flowing water. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void iceGivesNoNewSources(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            session.setBiome(Biomes.SNOWY_PLAINS);
            session.floor();
            for (int x = -4; x <= 3; x++) {
                session.set(session.pos.offset(x, 0, 0), AIR);
            }
            session.pour(session.pos.offset(-4, 0, 0));
            session.flow();
            session.setDate("winter", 19);
            session.turns(MANY);
            session.assertBlock(session.pos.offset(-4, 0, 0), Blocks.ICE, "the source");
            for (int x = -3; x <= 3; x++) {
                BlockPos pos = session.pos.offset(x, 0, 0);
                BlockState ice = session.level.getBlockState(pos);
                helper.assertTrue(ice.is(Blocks.PACKED_ICE), "flowing water became " + ice);
                session.level.removeBlock(pos, false);
                ice.getBlock().playerDestroy(session.level, session.player(), pos, ice, null, ItemStack.EMPTY);
                session.assertBlock(pos, Blocks.AIR, "broken packed ice");
            }
            session.setDate("summer", 19);
            session.turns(MANY);
            session.flow();
            long sources = session.blocks().values().stream()
                    .filter(state -> state == WATER)
                    .count();
            helper.assertValueEqual(sources, 1L, "sources after the thaw");
            session.assertBlock(session.pos.offset(3, 0, 0), Blocks.WATER, "the end of the channel");
        }
        helper.succeed();
    }

    /** Ice below a new roof or bridge thaws too. Where something stands on the ice, it stays. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void buildingOnIceIsSafe(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            BlockPos pos = session.pos;
            session.floor();
            List<BlockPos> places = List.of(pos.west(6), pos.west(4), pos.west(2), pos, pos.east(2));
            for (BlockPos place : places) {
                session.set(place, WATER);
            }
            session.setTemperature(-10);
            session.turns(MANY);
            session.set(places.get(0).above(3), Blocks.OAK_PLANKS);
            session.set(places.get(1).above(), Blocks.OAK_PLANKS);
            session.set(places.get(2).above(), Blocks.RAIL);
            session.set(places.get(3).above(), Blocks.RED_CARPET);
            session.set(places.get(4).above(), Blocks.SAND);
            session.setTemperature(20);
            session.turns(MANY);
            session.assertBlock(places.get(0), Blocks.WATER, "below a roof");
            session.assertBlock(places.get(1), Blocks.WATER, "below planks");
            session.assertBlock(places.get(2), Blocks.ICE, "below a rail");
            session.assertBlock(places.get(3), Blocks.ICE, "below a carpet");
            session.assertBlock(places.get(4), Blocks.ICE, "below sand");
            session.set(places.get(2).above(), AIR);
            session.turns(MANY);
            session.assertBlock(places.get(2), Blocks.WATER, "after the rail is gone");
        }
        helper.succeed();
    }

    /** Nothing happens at the border of what is loaded, and nothing gets loaded. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void noChunkIsLoaded(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            BlockPos far = session.pos.offset(50_000, 0, 50_000);
            WaterIce.INSTANCE.turn(session.level, far.getX(), far.getZ(), session.random, new ChangeBudget(64));
            helper.assertFalse(session.level.hasChunkAt(far), "a turn must not load a chunk");
            // The last loaded chunk in one direction. Its neighbour is missing.
            int chunkX = SectionPos.blockToSectionCoord(session.pos.getX());
            int chunkZ = SectionPos.blockToSectionCoord(session.pos.getZ());
            while (session.level.getChunkSource().getChunkNow(chunkX + 1, chunkZ) != null) {
                chunkX++;
            }
            BlockPos edge = new BlockPos(SectionPos.sectionToBlockCoord(chunkX) + 15, 150, session.pos.getZ());
            session.setTemperature(-10);
            session.set(edge.below(), STONE);
            session.set(edge, WATER);
            session.set(edge.north(), STONE);
            session.set(edge.south(), STONE);
            session.set(edge.west(), STONE);
            session.turnsAt(edge, MANY);
            BlockState after = session.level.getBlockState(edge);
            for (BlockPos pos : List.of(edge, edge.below(), edge.north(), edge.south(), edge.west())) {
                session.set(pos, AIR);
            }
            helper.assertTrue(after == WATER, "at the border: " + after);
            helper.assertTrue(
                    session.level.getChunkSource().getChunkNow(chunkX + 1, chunkZ) == null, "the neighbour was loaded");
        }
        helper.succeed();
    }

    /** Planted crops keep their soil. Empty soil dries out, as in vanilla. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void cropsSurviveNextToIce(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            BlockPos water = session.pos;
            BlockState wet = Blocks.FARMLAND.defaultBlockState().setValue(BlockStateProperties.MOISTURE, 7);
            session.floor();
            session.set(water, WATER);
            session.set(water.west(), wet);
            session.set(water.west().above(), Blocks.WHEAT.defaultBlockState());
            session.set(water.east(), wet);
            session.freezeOne(water);
            for (int i = 0; i < 20; i++) {
                for (BlockPos soil : List.of(water.west(), water.east())) {
                    session.level.getBlockState(soil).randomTick(session.level, soil, session.random);
                }
            }
            session.assertBlock(water.west(), Blocks.FARMLAND, "soil with a crop");
            session.assertBlock(water.west().above(), Blocks.WHEAT, "crop");
            session.assertBlock(water.east(), Blocks.DIRT, "empty soil");
        }
        helper.succeed();
    }

    // What players find out

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void textsAndTagsExist(GameTestHelper helper) throws IOException {
        helper.assertValueEqual(WetterConfig.ICE_DISTANCE.getDefault(), 0, "distance to machines by default");
        List<String> keys = new ArrayList<>(List.of(
                "message.raureif_wetter.frozen_water",
                "raureif_wetter.configuration.iceDistance",
                "raureif_wetter.configuration.iceDistance.tooltip"));
        for (String key : List.of(
                "here", "options", "freezes", "liquid", "advice.warm", "advice.heated", "advice.sheltered", "advice.heat",
                "biome", "no_seasons", "switched_off", "other_mod")) {
            keys.add("commands.raureif_wetter.water." + key);
        }
        for (String language : List.of("en_us", "de_de")) {
            try (InputStreamReader reader = new InputStreamReader(
                    WetterMod.class.getResourceAsStream("/assets/raureif_wetter/lang/" + language + ".json"),
                    StandardCharsets.UTF_8)) {
                JsonObject texts = JsonParser.parseReader(reader).getAsJsonObject();
                keys.forEach(key -> helper.assertTrue(texts.has(key), key + " in " + language));
            }
        }
        var biomes = helper.getLevel().registryAccess().registryOrThrow(Registries.BIOME);
        for (ResourceKey<Biome> biome : List.of(Biomes.OCEAN, Biomes.DEEP_OCEAN, Biomes.WARM_OCEAN)) {
            helper.assertTrue(biomes.getHolderOrThrow(biome).is(WaterIce.WATER_STAYS_LIQUID), biome + " stays open");
        }
        for (ResourceKey<Biome> biome : List.of(Biomes.FROZEN_OCEAN, Biomes.DEEP_FROZEN_OCEAN, Biomes.RIVER)) {
            helper.assertFalse(biomes.getHolderOrThrow(biome).is(WaterIce.WATER_STAYS_LIQUID), biome + " freezes");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void bucketOnIceExplainsItself(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            BlockPos pos = session.pos;
            session.floor();
            session.set(pos, WATER);
            session.freezeOne(pos);
            session.set(pos.east(2), Blocks.ICE);
            helper.assertValueEqual(session.use(Items.BUCKET, pos), List.of("message.raureif_wetter.frozen_water"), "bucket");
            helper.assertValueEqual(session.use(Items.WATER_BUCKET, pos), List.of(), "full bucket");
            helper.assertValueEqual(session.use(Items.STICK, pos), List.of(), "stick");
            helper.assertValueEqual(session.use(Items.BUCKET, pos.east(2)), List.of(), "bucket on other ice");
            session.override(WetterConfig.SNOW, false);
            helper.assertValueEqual(session.use(Items.BUCKET, pos), List.of(), "while switched off");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void commandTellsWhatHelps(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            BlockPos pos = session.pos;
            session.setBiome(Biomes.SNOWY_PLAINS);
            session.setDate("winter", 19);
            session.assertCommand("here options advice.heat", "winter");
            session.set(pos.east(8), Blocks.MAGMA_BLOCK);
            session.assertCommand("here options advice.heated", "with heat");
            session.set(pos.east(8), AIR);
            session.set(pos.above(3), Blocks.GLASS);
            session.assertCommand("here options advice.sheltered", "below a roof");
            session.set(pos.above(3), AIR);
            session.setDate("summer", 19);
            session.assertCommand("here options advice.warm", "summer");
            session.setBiome(Biomes.OCEAN);
            session.assertCommand("biome", "ocean");
            session.override(WetterConfig.SNOW, false);
            session.assertCommand("switched_off", "switched off");
        }
        helper.succeed();
    }

    /** A year in the taiga, with the real temperatures: streams and still water freeze and thaw, and nothing else changes. */
    @GameTest(template = TEMPLATE, batch = "ice_year", skyAccess = true, timeoutTicks = 2_000)
    public static void waterSurvivesAWholeYear(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            session.setBiome(Biomes.TAIGA);
            session.setDate("summer", 19);
            session.floor();
            BlockPos pos = session.pos;
            session.pool(pos.offset(-7, 0, -7), 2, 2, 1);
            session.set(pos.offset(-5, 0, -7), Blocks.HOPPER);
            session.set(pos.offset(-7, 1, -5), Blocks.FURNACE);
            session.pool(pos.offset(0, 0, -7), 7, 6, 3);
            session.set(pos.offset(-1, 0, -4), Blocks.SAND);
            session.set(pos.offset(-1, 1, -4), Blocks.SUGAR_CANE);
            session.set(pos.offset(3, 1, -5), Blocks.LILY_PAD);
            session.set(pos.offset(6, 1, 2), Blocks.ICE);
            for (int x = -6; x <= 1; x++) {
                session.set(pos.offset(x, 0, 2), AIR);
            }
            session.set(pos.offset(2, 0, 2), Blocks.DISPENSER);
            for (int x = -3; x <= 0; x++) {
                session.set(pos.offset(x, 0, 4), Blocks.FARMLAND);
                session.set(pos.offset(x, 1, 4), Blocks.WHEAT);
            }
            session.pour(pos.offset(-6, 0, 2));
            session.flow();
            Map<BlockPos, BlockState> before = session.blocks();
            int most = 0;
            boolean streamFroze = false;
            for (int day = 0; day < 144; day++) {
                int date = (day + 54) % 144;
                session.setDate(List.of("spring", "summer", "fall", "winter").get(date / 36), date % 36 + 1);
                session.turns(6);
                if (day % 3 == 0) {
                    session.shake();
                }
                session.assertNoFlood(before, "day " + day);
                most = Math.max(most, (int) session.count(Blocks.ICE));
                streamFroze |= session.count(Blocks.PACKED_ICE) > 0;
            }
            helper.assertTrue(most >= 40, "frozen blocks: " + most);
            helper.assertTrue(streamFroze, "the stream must freeze");
            session.flow();
            session.assertSame(before, "after a year");
            helper.assertValueEqual(session.entries(), 0, "stored positions after a year");
        }
        helper.succeed();
    }

    /** A place high under the open sky in plains, at noon. All of it is empty before and afterwards. */
    private static final class Session implements AutoCloseable {
        private static final int RADIUS = 9;
        private static final int LOWEST = -5;
        private static final int HIGHEST = 9;
        private static final int LENGTH = 36;
        private static final int QUIETLY = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
        private static final List<String> SEASONS = List.of("spring", "summer", "fall", "winter");

        private final GameTestHelper helper;
        private final MinecraftServer server;
        private final ServerLevel level;
        private final BlockPos pos;
        private final RandomSource random = RandomSource.create(42);
        private final Deque<Runnable> restore = new ArrayDeque<>();
        private final List<Entity> spawned = new ArrayList<>();
        private long fluidTime;

        Session(GameTestHelper helper) {
            this.helper = helper;
            level = helper.getLevel();
            server = level.getServer();
            pos = helper.absolutePos(BlockPos.ZERO).atY(200);
            // Also the chunks in which water looks for swimmers and boats before it freezes
            TestChunks.settle(helper, pos.offset(-RADIUS - 7, 0, -RADIUS - 7), pos.offset(RADIUS + 7, 0, RADIUS + 7));
            fluidTime = level.getGameTime();
            float rain = level.getRainLevel(1f);
            long dayTime = level.getDayTime();
            boolean frozen = server.tickRateManager().isFrozen();
            restore.push(KernCalendar.rememberDay(level));
            restore.push(() -> {
                setEvent(null);
                TestClimate.fix(null);
                level.setRainLevel(rain);
                KernCalendar.setDayTime(level, dayTime);
                clear();
                freeze(frozen);
            });
            override(KernCalendar.setting("calendar.seasonLengthDays"), LENGTH);
            override(KernCalendar.setting("climate.altitudeCooling"), false);
            override(WetterConfig.SNOW, true);
            override(WetterConfig.ICE_DISTANCE, 0);
            level.setRainLevel(0f);
            KernCalendar.setDayTime(level, 6_000);
            freeze(true); // the calendar must not run on
            setBiome(Biomes.PLAINS);
            clear();
        }

        private void freeze(boolean frozen) {
            server.tickRateManager().setFrozen(frozen);
            server.tickRateManager().tick(); // applies it
        }

        <T> void override(ModConfigSpec.ConfigValue<T> setting, T value) {
            T previous = setting.get();
            restore.push(() -> setting.set(previous));
            setting.set(value); // in memory only
        }

        /** Only for still water, because streams follow the usual temperature. */
        void setTemperature(float celsius) {
            TestClimate.fix(celsius);
        }

        void setEvent(Float celsius) {
            TestClimate.startEvent(celsius);
            EventHooks.fireServerTickPost(() -> true, server);
        }

        void setDate(String season, int day) {
            command("raureif season set " + season + " " + day);
        }

        void command(String text) {
            server.getCommands()
                    .performPrefixedCommand(
                            server.createCommandSourceStack().withLevel(level).withSuppressedOutput(),
                            String.format(text, at(pos)));
        }

        String at(BlockPos place) {
            return place.getX() + " " + place.getY() + " " + place.getZ();
        }

        void setBiome(ResourceKey<Biome> biome) {
            ResourceKey<Biome> before = level.getBiome(pos).unwrapKey().orElseThrow();
            if (before != biome) {
                restore.push(() -> fillBiome(before));
                fillBiome(biome);
            }
            helper.assertTrue(level.getBiome(pos).is(biome), "biome must be " + biome.location());
        }

        private void fillBiome(ResourceKey<Biome> biome) {
            FillBiomeCommand.fill(
                            level,
                            pos.offset(-RADIUS - 4, -8, -RADIUS - 4),
                            pos.offset(RADIUS + 4, 12, RADIUS + 4),
                            level.registryAccess()
                                    .registryOrThrow(Registries.BIOME)
                                    .getHolderOrThrow(biome))
                    .orThrow();
        }

        /** With the first and the last day on which it freezes all day, as at the start of the day. */
        void assertDates(ResourceKey<Biome> biome, boolean flowing, String from, int first, String until, int last) {
            setBiome(biome);
            int start = SEASONS.indexOf(from) * LENGTH + first - 1;
            int end = (SEASONS.indexOf(until) * LENGTH + last - 1 + 4 * LENGTH - start) % (4 * LENGTH);
            for (int day = -1; day <= end + 1; day++) {
                int date = (start + day + 4 * LENGTH) % (4 * LENGTH);
                setDate(SEASONS.get(date / LENGTH), date % LENGTH + 1);
                boolean freezes = flowing
                        ? WaterIce.INSTANCE.hasLongFrost(level, pos)
                        : ClimateApi.get().dayTemperature(level, pos) <= 0;
                helper.assertValueEqual(
                        freezes,
                        day >= 0 && day <= end,
                        biome.location().getPath() + (flowing ? ", stream" : "") + " on " + SEASONS.get(date / LENGTH) + " "
                                + (date % LENGTH + 1));
            }
        }

        private Iterable<BlockPos> box() {
            return BlockPos.betweenClosed(
                    pos.offset(-RADIUS, LOWEST, -RADIUS), pos.offset(RADIUS, HIGHEST, RADIUS));
        }

        void clear() {
            TestChunks.removeLamps(helper, pos.offset(-RADIUS, LOWEST, -RADIUS), pos.offset(RADIUS, HIGHEST, RADIUS));
            spawned.forEach(Entity::discard);
            spawned.clear();
            // What an explosion has dropped would keep water liquid, also for the next test beside this one.
            level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(32)).forEach(Entity::discard);
            for (BlockPos place : box()) {
                set(place, AIR);
            }
            BoundingBox all = BoundingBox.fromCorners(
                    pos.offset(-RADIUS - 1, LOWEST - 1, -RADIUS - 1), pos.offset(RADIUS + 1, HIGHEST + 1, RADIUS + 1));
            level.getFluidTicks().clearArea(all);
            level.getBlockTicks().clearArea(all);
        }

        /** Stone up to the height of the place itself. */
        void floor() {
            for (BlockPos place : BlockPos.betweenClosed(
                    pos.offset(-RADIUS, LOWEST, -RADIUS), pos.offset(RADIUS, 0, RADIUS))) {
                set(place, STONE);
            }
        }

        void pool(BlockPos corner, int sizeX, int sizeZ, int depth) {
            for (BlockPos place :
                    BlockPos.betweenClosed(corner.offset(0, 1 - depth, 0), corner.offset(sizeX - 1, 0, sizeZ - 1))) {
                set(place, WATER);
            }
        }

        /** Nothing around it is updated. */
        void set(BlockPos place, BlockState state) {
            if (level.getBlockEntity(place) != null) {
                level.removeBlockEntity(place); // so that nothing drops
            }
            level.setBlock(place, state, QUIETLY);
            if (state == WATER) {
                level.getFluidTicks().clearArea(new BoundingBox(place));
            }
        }

        void set(BlockPos place, Block block) {
            set(place, block.defaultBlockState());
        }

        /** A source that flows. */
        void pour(BlockPos place) {
            level.setBlock(place, WATER, Block.UPDATE_ALL);
        }

        /** Lets water flow until it stands still. */
        void flow() {
            for (int i = 0; i < 400; i++) {
                fluidTime++;
                level.getFluidTicks().tick(fluidTime, 65_536, (place, fluid) -> {
                    if (level.getFluidState(place).is(fluid)) {
                        level.getFluidState(place).tick(level, place);
                    }
                });
            }
        }

        void afterTick() {
            EventHooks.fireServerTickPost(() -> true, server);
        }

        /** Wakes up all water, as anything that a player builds next to it would, and lets it flow. */
        void shake() {
            for (BlockPos place : box()) {
                BlockState state = level.getBlockState(place);
                if (!state.getFluidState().isEmpty()) {
                    level.neighborChanged(place.immutable(), Blocks.STONE, place.immutable());
                }
            }
            flow();
        }

        void turns(int count) {
            for (BlockPos place :
                    BlockPos.betweenClosed(pos.offset(-RADIUS, 0, -RADIUS), pos.offset(RADIUS, 0, RADIUS))) {
                turnsAt(place, count);
            }
        }

        /** Without a limit for changes. */
        void turnsAt(BlockPos place, int count) {
            ChangeBudget budget = new ChangeBudget(Integer.MAX_VALUE);
            for (int i = 0; i < count; i++) {
                WaterIce.INSTANCE.turn(level, place.getX(), place.getZ(), random, budget);
            }
        }

        void vanillaTurns(BlockPos place, int count) {
            for (int i = 0; i < count; i++) {
                level.tickPrecipitation(place);
            }
        }

        void freezeOne(BlockPos place) {
            setTemperature(-10);
            turnsAt(place, 1);
            assertBlock(place, Blocks.ICE, "in the frost");
            helper.assertValueEqual(entries(), 1, "stored positions");
        }

        LevelChunk chunk(BlockPos place) {
            return level.getChunkAt(place);
        }

        int entries() {
            int entries = 0;
            for (BlockPos place : box()) {
                entries += FrozenWater.kind(chunk(place), place) == FrozenWater.NONE ? 0 : 1;
            }
            return entries;
        }

        /** What the ice was, in a chunk that is loaded from this data. */
        byte load(CompoundTag data, BlockPos place) {
            return FrozenWater.kind(TestChunks.read(level, chunk(place).getPos(), data), place);
        }

        Map<BlockPos, BlockState> blocks() {
            Map<BlockPos, BlockState> blocks = new LinkedHashMap<>();
            for (BlockPos place : box()) {
                blocks.put(place.immutable(), level.getBlockState(place));
            }
            return blocks;
        }

        long count(Block block) {
            return blocks().values().stream().filter(state -> state.is(block)).count();
        }

        int exposedWater() {
            int found = 0;
            for (BlockPos place :
                    BlockPos.betweenClosed(pos.offset(-RADIUS, 0, -RADIUS), pos.offset(RADIUS, 0, RADIUS))) {
                BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, place)
                        .below();
                found += level.getBlockState(top).is(Blocks.WATER) ? 1 : 0;
            }
            return found;
        }

        void assertSame(Map<BlockPos, BlockState> expected, String when) {
            blocks().forEach((place, state) -> helper.assertTrue(
                    state == expected.get(place),
                    when + ": " + expected.get(place) + " became " + state + " at " + place.subtract(pos)));
        }

        /** Water may freeze or be missing in winter, but must not be anywhere else, and everything else stays. */
        void assertNoFlood(Map<BlockPos, BlockState> before, String when) {
            blocks().forEach((place, state) -> {
                BlockState then = before.get(place);
                boolean fine = state == then
                        || then.is(Blocks.WATER)
                                && (state.isAir()
                                        || state.is(then.getFluidState().isSource() ? Blocks.ICE : Blocks.PACKED_ICE)
                                        || state.is(Blocks.WATER) && !state.getFluidState().isSource());
                helper.assertTrue(fine, when + ": " + then + " became " + state + " at " + place.subtract(pos));
            });
        }

        void assertBlock(BlockPos place, Block expected, String what) {
            helper.assertTrue(level.getBlockState(place).is(expected), what + ": " + level.getBlockState(place));
        }

        /** One source in stone, with something else around it. */
        void assertFreezes(boolean expected, String where, Runnable around) {
            clear();
            floor();
            set(pos, WATER);
            around.run();
            turnsAt(pos, MANY);
            helper.assertValueEqual(level.getBlockState(pos).is(Blocks.ICE), expected, "ice " + where);
        }

        void spawn(EntityType<?> type, BlockPos place) {
            Entity entity = type.create(level);
            entity.moveTo(Vec3.atBottomCenterOf(place));
            level.addFreshEntity(entity);
            entity.baseTick(); // so that it knows about the water
            helper.assertTrue(entity.isInWater(), "must be in the water: " + type);
            spawned.add(entity);
        }

        void updateLight() {
            TestChunks.waitForLight(helper, pos.offset(-RADIUS, 0, -RADIUS), pos.offset(RADIUS, 0, RADIUS));
        }

        /** Until the action is over, nobody knows which creatures there are in a chunk, as right after loading it. */
        void withoutCreatures(ChunkPos chunk, Runnable action) {
            PersistentEntitySectionManager<?> entities =
                    ObfuscationReflectionHelper.getPrivateValue(ServerLevel.class, level, "entityManager");
            Long2ObjectMap<Object> states = ObfuscationReflectionHelper.getPrivateValue(
                    PersistentEntitySectionManager.class, entities, "chunkLoadStatuses");
            Object loaded = states.remove(chunk.toLong());
            try {
                helper.assertFalse(level.areEntitiesLoaded(chunk.toLong()), "the creatures must be missing");
                action.run();
            } finally {
                states.put(chunk.toLong(), loaded);
            }
        }

        Player player() {
            return helper.makeMockPlayer(GameType.SURVIVAL);
        }

        /** The messages that a player gets who uses an item on a block. */
        List<String> use(Item item, BlockPos place) {
            List<String> messages = new ArrayList<>();
            Player player = new Player(
                    level, pos, 0, new GameProfile(UUID.randomUUID(), "bucket-test")) {
                @Override
                public boolean isSpectator() {
                    return false;
                }

                @Override
                public boolean isCreative() {
                    return false;
                }

                @Override
                public void displayClientMessage(Component message, boolean aboveHotbar) {
                    helper.assertTrue(aboveHotbar, "must be above the hotbar");
                    messages.add(((TranslatableContents) message.getContents()).getKey());
                }
            };
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item));
            CommonHooks.onRightClickBlock(
                    player,
                    InteractionHand.MAIN_HAND,
                    place,
                    new BlockHitResult(Vec3.atCenterOf(place), Direction.UP, place, false));
            return messages;
        }

        /** As a player without any permission, who stands at the place. */
        void assertCommand(String expected, String when) {
            List<String> lines = new ArrayList<>();
            CommandSource chat = new CommandSource() {
                @Override
                public void sendSystemMessage(Component message) {
                    String key = ((TranslatableContents) message.getContents()).getKey();
                    // Other mods have their own lines, in the run with all mods.
                    if (!key.startsWith("commands.raureif_") || key.startsWith("commands.raureif_wetter.")) {
                        lines.add(key.replace("commands.raureif_wetter.water.", ""));
                    }
                }

                @Override
                public boolean acceptsSuccess() {
                    return true;
                }

                @Override
                public boolean acceptsFailure() {
                    return true;
                }

                @Override
                public boolean shouldInformAdmins() {
                    return false;
                }
            };
            CommandSourceStack source = new CommandSourceStack(
                    chat, Vec3.atBottomCenterOf(pos), Vec2.ZERO, level, 0, "", Component.empty(), server, null);
            server.getCommands().performPrefixedCommand(source, "raureif water");
            helper.assertValueEqual(String.join(" ", lines), expected, "answer in " + when);
        }

        @Override
        public void close() {
            while (!restore.isEmpty()) {
                restore.pop().run();
            }
        }
    }
}
