package io.github.astraljaeger.raureif.zeit.platform;

import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.electronwill.nightconfig.toml.TomlParser;
import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.zeit.api.AgingApi;
import io.github.astraljaeger.raureif.zeit.domain.Exposure;
import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.storage.ServerLevelData;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.config.ModConfigs;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Zeit next to the other mods, and its preset. These tests only run in the project {@code together}. They reach other mods by
 * commands, settings and names only, because Zeit must not depend on another feature mod.
 */
@GameTestHolder("raureif_together")
@PrefixGameTestTemplate(false)
public final class TogetherGameTests {
    private static final String TEMPLATE = "empty";
    private static final BlockState BRICKS = Blocks.STONE_BRICKS.defaultBlockState();
    private static final String WETTER = "io.github.astraljaeger.raureif.wetter.platform.";

    private TogetherGameTests() {}

    /** Wetter makes a new plan afterwards, the same as before. */
    private static AgingSession session(GameTestHelper helper) {
        AgingSession session = new AgingSession(helper);
        session.later(() -> {
            session.command("raureif event stop");
            session.command("raureif season set winter 1");
            session.step(1);
        });
        ZeitConfig.ACID_RAIN.set(ZeitConfig.ACID_RAIN.getDefault());
        return session;
    }

    /** What Wetter does with a column when the game gives it its turn. */
    private static void turns(AgingSession session, String type, BlockPos from, BlockPos to, int times) {
        ServerLevelData data = (ServerLevelData) session.level.getLevelData();
        try {
            Method turn = Class.forName(WETTER + type).getDeclaredMethod("onTurn", ServerLevel.class, BlockPos.class);
            for (int i = 0; i < times; i++) {
                data.setGameTime(data.getGameTime() + 20); // Wetter changes only some blocks in each tick
                for (BlockPos pos : BlockPos.betweenClosed(from, to)) {
                    turn.invoke(null, session.level, pos.immutable());
                }
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void keepGameTime(AgingSession session) {
        ServerLevelData data = (ServerLevelData) session.level.getLevelData();
        long time = data.getGameTime();
        session.later(() -> data.setGameTime(time));
    }

    private static int count(AgingSession session, BlockPos from, BlockPos to, Block block) {
        return (int) BlockPos.betweenClosedStream(from, to)
                .filter(pos -> session.level.getBlockState(pos).is(block))
                .count();
    }

    private static int aged(AgingSession session, BlockPos from, BlockPos to) {
        return (int) BlockPos.betweenClosedStream(from, to)
                .filter(pos -> AgingBlocks.origin(session.level.getBlockState(pos).getBlock()) != null)
                .count();
    }

    @GameTest(template = TEMPLATE, batch = AgingSession.BATCH)
    public static void acidRainOfDunstCracksBricks(GameTestHelper helper) {
        try (AgingSession session = session(helper)) {
            BlockPos pos = session.at(8, 2, 8);
            ServerPlayer player = session.join(pos);
            Exposure open = new Exposure(false, false, false, true, false);
            AgingRules.Plan moss = new AgingRules.Plan(AgingKind.MOSSY, open, pos);
            AgingRules.Plan cracks = new AgingRules.Plan(AgingKind.CRACKED, open, pos);
            AgingRules rules = AgingRules.INSTANCE;
            ResourceLocation acid = ResourceLocation.parse("raureif_dunst:acid_rain");
            session.command("raureif season set winter 19");
            session.setRain(true);
            session.step(1_300); // the first minute of a rain is never acid
            session.ask(player, 2, "raureif air set 500");
            helper.assertFalse(ClimateApi.get().isActiveAt(session.level, pos, acid), "snow is never acid");
            session.command("raureif season set winter 2");
            session.step(1);
            helper.assertTrue(ClimateApi.get().isActiveAt(session.level, pos, acid), "Kern does not know the acid rain");
            double inAcid = rules.rate(session.level, pos, cracks);
            session.ask(player, 2, "raureif air set 0");
            double inRain = rules.rate(session.level, pos, cracks);
            helper.assertTrue(inRain > 0 && Math.abs(inAcid / inRain - 3) < 0.01, "cracks in acid rain: " + inAcid + ", " + inRain);
            session.command("raureif season set summer 19");
            session.step(1);
            helper.assertTrue(rules.rate(session.level, pos, moss) > 0, "moss in rain");
            session.ask(player, 2, "raureif air set 500");
            helper.assertValueEqual(rules.rate(session.level, pos, moss), 0.0, "moss in acid rain");
        }
        helper.succeed();
    }

    /** Snow lies on aged blocks as on new ones, and stays there while they age. */
    @GameTest(template = TEMPLATE, batch = AgingSession.BATCH, skyAccess = true)
    public static void snowStaysOnAgingBlocks(GameTestHelper helper) {
        try (AgingSession session = session(helper)) {
            keepGameTime(session);
            session.hurry();
            BlockPos from = session.at(2, 0, 2);
            BlockPos to = session.at(13, 0, 13);
            session.fill(from, to, BRICKS);
            session.fill(from.above(), to.above(), Blocks.AIR.defaultBlockState());
            session.later(() -> BlockPos.betweenClosed(from.above(), to.above())
                    .forEach(pos -> session.level.setBlock(pos, Blocks.AIR.defaultBlockState(), AgingRules.QUIETLY)));
            session.command("raureif season set winter 19");
            session.setRain(true);
            session.step(1);
            turns(session, "SnowLayers", from.above(), to.above(), 8);
            helper.assertValueEqual(count(session, from.above(), to.above(), Blocks.SNOW), 144, "snow on new bricks");
            int layers = layers(session, from.above(), to.above());
            session.command("raureif season set winter 2"); // it thaws by day, which cracks bricks
            session.age(from, to, 200);
            session.command("raureif season set winter 19");
            session.step(1);
            helper.assertTrue(aged(session, from, to) > 0, "aged below the snow: " + aged(session, from, to));
            helper.assertValueEqual(layers(session, from.above(), to.above()), layers, "layers of snow after aging");
            session.fill(from.above(), to.above(), Blocks.AIR.defaultBlockState());
            turns(session, "SnowLayers", from.above(), to.above(), 8);
            helper.assertValueEqual(count(session, from.above(), to.above(), Blocks.SNOW), 144, "snow on aged bricks");
        }
        helper.succeed();
    }

    private static int layers(AgingSession session, BlockPos from, BlockPos to) {
        return BlockPos.betweenClosedStream(from, to)
                .map(session.level::getBlockState)
                .filter(state -> state.is(Blocks.SNOW))
                .mapToInt(state -> state.getValue(SnowLayerBlock.LAYERS))
                .sum();
    }

    /** The rim of a pond ages while the pond is frozen. Wetter still knows its ice, and Wasser counts nothing. */
    @GameTest(template = TEMPLATE, batch = AgingSession.BATCH, skyAccess = true)
    public static void pondsStayAsTheyAre(GameTestHelper helper) {
        try (AgingSession session = session(helper)) {
            keepGameTime(session);
            session.hurry();
            BlockPos from = session.at(3, 0, 3);
            BlockPos to = session.at(12, 0, 12);
            session.fill(from, to, BRICKS);
            session.fill(from.offset(1, 0, 1), to.offset(-1, 0, -1), Blocks.WATER.defaultBlockState());
            ServerPlayer player = session.join(session.at(8, 1, 8));
            List<String> water = session.ask(player, 0, "raureif water");
            int rim = aged(session, from, to);
            helper.assertValueEqual(rim, 0, "aged at first");
            session.command("raureif season set winter 19");
            session.step(1);
            turns(session, "WaterIce", from, to, 60);
            int ice = count(session, from, to, Blocks.ICE);
            helper.assertTrue(ice > 40, "ice: " + ice);
            helper.assertTrue(session.ask(player, 2, "raureif aging finish 16").get(0).startsWith("finish["), "finish");
            session.command("raureif season set summer 19");
            session.step(1);
            helper.assertValueEqual(count(session, from, to, Blocks.ICE), ice, "ice after aging");
            turns(session, "WaterIce", from, to, 100);
            helper.assertValueEqual(count(session, from, to, Blocks.WATER), 64, "water in summer");
            session.ask(player, 2, "raureif aging finish 16");
            helper.assertTrue(aged(session, from, to) > 0, "the rim has aged: " + aged(session, from, to));
            helper.assertValueEqual(count(session, from, to, Blocks.WATER), 64, "water after aging");
            helper.assertValueEqual(session.ask(player, 0, "raureif water"), water, "what Wasser says");
        }
        helper.succeed();
    }

    /** Houses of all kinds of villages: only stones change, so that villagers keep their beds, jobs and doors. */
    @GameTest(template = TEMPLATE, batch = AgingSession.BATCH)
    public static void villagesKeepWorking(GameTestHelper helper) {
        int stones = 0;
        int planned = 0; // depends on where in the world the test takes place
        int allJobs = 0;
        for (String house : List.of(
                "plains/houses/plains_armorer_house_1", "plains/houses/plains_weaponsmith_1", "plains/town_centers/plains_meeting_point_1",
                "taiga/houses/taiga_masons_house_1", "savanna/houses/savanna_weaponsmith_1", "snowy/houses/snowy_masons_house_1",
                "plains/houses/plains_big_house_1", "taiga/houses/taiga_armorer_house_1")) {
            try (AgingSession session = session(helper)) {
                session.hurry();
                ServerLevel level = session.level;
                StructureTemplate template = level.getStructureManager()
                        .get(ResourceLocation.withDefaultNamespace("village/" + house))
                        .orElseThrow();
                BlockPos from = session.at(0, 0, 0);
                BlockPos to = from.offset(template.getSize()).offset(-1, -1, -1);
                session.later(() -> {
                    for (BlockPos pos : BlockPos.betweenClosed(from, to)) {
                        level.removeBlockEntity(pos);
                        level.setBlock(pos, Blocks.AIR.defaultBlockState(), AgingRules.QUIETLY);
                    }
                });
                template.placeInWorld(
                        level,
                        from,
                        from,
                        new StructurePlaceSettings().setIgnoreEntities(true).setKnownShape(true),
                        RandomSource.create(1),
                        AgingRules.QUIETLY);
                Map<BlockPos, BlockState> before = new HashMap<>();
                for (BlockPos pos : BlockPos.betweenClosed(from, to)) {
                    before.put(pos.immutable(), level.getBlockState(pos));
                    planned += session.plan(pos) == null ? 0 : 1;
                }
                Map<BlockPos, PoiType> jobs = jobs(level, from, to);
                ServerPlayer player = session.join(from.offset(template.getSize().getX() / 2, 4, template.getSize().getZ() / 2));
                session.ask(player, 2, "raureif aging finish 32");
                for (Map.Entry<BlockPos, BlockState> entry : before.entrySet()) {
                    BlockState now = level.getBlockState(entry.getKey());
                    if (now != entry.getValue()) {
                        AgingBlocks.Origin origin = AgingBlocks.origin(now.getBlock());
                        helper.assertTrue(origin != null && entry.getValue().is(origin.block()), house + ": " + now);
                        stones++;
                    }
                }
                allJobs += jobs.size();
                helper.assertValueEqual(jobs(level, from, to), jobs, "beds, jobs and bells in " + house);
            }
        }
        helper.assertTrue(allJobs > 5, "beds, jobs and bells in all houses: " + allJobs);
        helper.assertTrue(stones > 0 || planned == 0, "no stone has aged in any house, but " + planned + " should");
        helper.succeed();
    }

    private static Map<BlockPos, PoiType> jobs(ServerLevel level, BlockPos from, BlockPos to) {
        Map<BlockPos, PoiType> jobs = new HashMap<>();
        BlockPos.betweenClosedStream(from, to)
                .forEach(pos -> level.getPoiManager().getType(pos).ifPresent(type -> jobs.put(pos.immutable(), type.value())));
        return jobs;
    }

    @GameTest(template = TEMPLATE, batch = AgingSession.BATCH)
    public static void commandsOfAllModsStay(GameTestHelper helper) {
        try (AgingSession session = session(helper)) {
            ServerPlayer player = session.join(session.at(8, 0, 8));
            for (String command : List.of("air", "water", "growth", "warmth")) {
                List<String> answers = session.ask(player, 0, "raureif " + command);
                helper.assertTrue(!answers.isEmpty() && answers.get(0).startsWith("commands.raureif_"), command + ": " + answers);
            }
            session.look(player, session.at(8, -1, 10));
            helper.assertValueEqual(
                    session.ask(player, 0, "raureif aging"), List.of("never[block.minecraft.stone]"), "aging");
        }
        helper.succeed();
    }

    // Presets

    /** All settings of a preset, as the game would read them in a new world. */
    private static void usePreset(AgingSession session, String name) {
        Path folder = Path.of(System.getProperty("raureif.repository"), "presets", name);
        try (Stream<Path> files = Files.list(folder)) {
            for (Path file : files.filter(file -> file.toString().endsWith(".toml")).toList()) {
                apply(session, file.getFileName().toString(), "", new TomlParser().parse(Files.readString(file)));
            }
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void apply(AgingSession session, String file, String prefix, UnmodifiableConfig config) {
        for (UnmodifiableConfig.Entry entry : config.entrySet()) {
            Object value = entry.getValue();
            if (value instanceof UnmodifiableConfig section) {
                apply(session, file, prefix + entry.getKey() + ".", section);
            } else {
                ModConfig settings = ModConfigs.getFileMap().get(file);
                ModConfigSpec.ConfigValue<Object> setting = ((ModConfigSpec) settings.getSpec())
                        .getValues()
                        .get(List.of((prefix + entry.getKey()).split("\\.")));
                session.override(setting, value);
            }
        }
    }

    @GameTest(template = TEMPLATE, batch = AgingSession.BATCH)
    public static void nothingAgesUnderground(GameTestHelper helper) {
        try (AgingSession session = session(helper)) {
            usePreset(session, "underground");
            helper.assertFalse(AgingApi.get().isActive(), "aging underground");
            helper.assertTrue(AgingRules.INSTANCE.hasTools(), "axes still work");
        }
        helper.succeed();
    }
}
