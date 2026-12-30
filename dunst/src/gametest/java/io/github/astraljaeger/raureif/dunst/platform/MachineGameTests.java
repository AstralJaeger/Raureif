package io.github.astraljaeger.raureif.dunst.platform;

import com.google.gson.JsonParser;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.serialization.JsonOps;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Machines of other mods by the data map: several cases, what they have saved, and furnaces that electricity heats. */
@GameTestHolder(DunstMod.ID)
@PrefixGameTestTemplate(false)
public final class MachineGameTests {
    private static final String TEMPLATE = "empty";
    private static final int MINUTE = LoadedChunks.TICKS_PER_ROUND;

    private MachineGameTests() {}

    private static Emission read(String json) {
        return Emission.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).getOrThrow();
    }

    /** With this entry for the test machine, and the usual ones. */
    private static void use(AirSession session, String json) {
        Map<Block, Burning.Rule> usual = Burning.rules;
        session.later(() -> Burning.rules = usual);
        Map<Block, Burning.Rule> rules = new IdentityHashMap<>(usual);
        rules.put(TestMachine.BLOCK.get(), Burning.compile(TestMachine.BLOCK.get(), read(json)));
        Burning.rules = rules;
    }

    private static TestMachine.Entity machine(AirSession session, BlockPos pos, boolean active) {
        session.set(pos, TestMachine.BLOCK.get().defaultBlockState().setValue(TestMachine.ACTIVE, active));
        return (TestMachine.Entity) session.level.getBlockEntity(pos);
    }

    private static double smoke(AirSession session) {
        return Burning.sources(session.chunk()).stream().mapToDouble(Burning.Source::smoke).sum();
    }

    /** A minute later, so that machines are asked again. */
    private static double later(AirSession session) {
        session.step(MINUTE);
        return smoke(session);
    }

    @GameTest(template = TEMPLATE, batch = AirSession.BATCH)
    public static void theFirstCaseThatFitsCounts(GameTestHelper helper) {
        try (AirSession session = new AirSession(helper)) {
            BlockPos pos = session.at(3, 0, 3);
            use(session, """
                    {"cases": [
                        {"smoke": 0, "data": {"heater": true}},
                        {"smoke": 3, "state": {"active": "true"}, "data": {"fuel": "coal"}},
                        {"smoke": 5, "state": {"active": ["true", "false"]}, "data": {"fuel": "oil"}},
                        {"smoke": 7, "state": {"active": "true"}}]}""");
            TestMachine.Entity machine = machine(session, pos, true);
            machine.data.putBoolean("heater", true);
            machine.data.putString("fuel", "coal");
            helper.assertValueEqual(smoke(session), 0.0, "the first case, although others fit too");
            machine.data.putBoolean("heater", false);
            helper.assertValueEqual(later(session), 3.0, "the second case");
            machine.data.putString("fuel", "oil");
            helper.assertValueEqual(later(session), 5.0, "the third case");
            machine.data.putString("fuel", "wood");
            helper.assertValueEqual(later(session), 7.0, "the last case, which asks for no data");
            machine(session, pos, false).data.merge(machine.data);
            helper.assertValueEqual(later(session), 0.0, "no case");
        }
        helper.succeed();
    }

    /** Half of an entry would be a surprise, so all of it is off. */
    @GameTest(template = TEMPLATE, batch = AirSession.BATCH)
    public static void oneWrongStateSwitchesOffTheWholeEntry(GameTestHelper helper) {
        try (AirSession session = new AirSession(helper);
                SmokeGameTests.Log log = new SmokeGameTests.Log(Burning.class)) {
            machine(session, session.at(3, 0, 3), true);
            use(session, "{\"cases\": [{\"smoke\": 3, \"state\": {\"active\": \"true\"}}, {\"smoke\": 5, \"state\": {\"active\": \"half\"}}]}");
            helper.assertValueEqual(smoke(session), 0.0, "smoke, although the first case fits");
            helper.assertValueEqual(log.lines.size(), 1, "messages: " + log.lines);
            helper.assertTrue(
                    log.lines.get(0).contains("gametest_machines:machine") && log.lines.get(0).contains("active=half"),
                    "says what is wrong: " + log.lines);
        }
        helper.succeed();
    }

    /** What true, false and a text mean for everything that a machine can save. */
    @GameTest(template = TEMPLATE, batch = AirSession.BATCH)
    public static void savedValuesAreReadAsTheWikiSays(GameTestHelper helper) throws CommandSyntaxException {
        CompoundTag data = TagParser.parseTag("""
                {on: 1b, off: 0b, half: 0.5d, none: 0.0f, name: "coal", empty: "", full: [1, 2], bare: [], numbers: [I; 1],
                 tank: {id: "mekanism:ethene", amount: 5L}, Items: [{Slot: 0b, id: "a:x"}, {Slot: 1b, id: "a:heater"}], nothing: {}}""");
        Map<String, SavedValue.Answer> expected = new LinkedHashMap<>();
        for (String some : List.of("on", "half", "name", "full", "numbers", "tank", "Items", "tank.id", "tank.amount", "Items[0]",
                "Items[{Slot:1b,id:\"a:heater\"}]", "Items[].id")) {
            expected.put("{\"" + some.replace("\"", "\\\"") + "\": true}", SavedValue.Answer.YES);
            expected.put("{\"" + some.replace("\"", "\\\"") + "\": false}", SavedValue.Answer.NO);
        }
        for (String no : List.of("off", "none", "empty", "bare", "nothing", "tank.other", "Items[5]", "Items[{Slot:0b,id:\"a:heater\"}]")) {
            expected.put("{\"" + no.replace("\"", "\\\"") + "\": true}", SavedValue.Answer.NO);
            expected.put("{\"" + no.replace("\"", "\\\"") + "\": false}", SavedValue.Answer.YES);
        }
        expected.put("{\"name\": \"coal\"}", SavedValue.Answer.YES);
        expected.put("{\"name\": \"coa\"}", SavedValue.Answer.NO);
        expected.put("{\"on\": \"1b\"}", SavedValue.Answer.NO);
        expected.put("{\"tank.id\": \"mekanism:ethene\"}", SavedValue.Answer.YES);
        expected.put("{\"Items[].id\": \"a:heater\"}", SavedValue.Answer.YES);
        for (String value : List.of("true", "false", "\"coal\"")) {
            expected.put("{\"burning\": " + value + "}", SavedValue.Answer.MISSING);
        }
        expected.forEach((json, answer) -> helper.assertValueEqual(
                SavedValue.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).getOrThrow().get(0).check(data), answer, json));
        helper.succeed();
    }

    /** Saving costs time, so a machine does it only if somebody wants to know, and at most once a minute. */
    @GameTest(template = TEMPLATE, batch = AirSession.BATCH)
    public static void machinesAreAskedAtMostOnceAMinute(GameTestHelper helper) {
        try (AirSession session = new AirSession(helper)) {
            BlockPos pos = session.at(3, 0, 3);
            TestMachine.Entity machine = machine(session, pos, true);
            smoke(session);
            Burning.unknown(session.chunk());
            helper.assertValueEqual(machine.timesSaved, 0, "without an entry");
            use(session, "{\"smoke\": 4, \"state\": {\"active\": \"true\"}}");
            helper.assertValueEqual(smoke(session), 4.0, "by the state alone");
            helper.assertValueEqual(machine.timesSaved, 0, "with an entry that asks for no data");

            use(session, "{\"smoke\": 4, \"state\": {\"active\": \"true\"}, \"data\": {\"burning\": true}}");
            machine.data.putBoolean("burning", true);
            for (int i = 0; i < 5; i++) {
                helper.assertValueEqual(smoke(session), 4.0, "burning");
                session.report(pos); // every player can do that
            }
            helper.assertValueEqual(machine.timesSaved, 1, "times that it was asked at once");
            machine.data.putBoolean("burning", false);
            session.step(MINUTE - 1);
            smoke(session);
            int before = machine.timesSaved;
            helper.assertTrue(before <= 2, "times in less than a minute: " + before);
            session.step(5 * MINUTE);
            helper.assertValueEqual(machine.timesSaved - before, 5, "times in 5 minutes");
            helper.assertValueEqual(smoke(session), 0.0, "not burning any more");

            TestMachine.Entity off = machine(session, session.at(5, 0, 3), false);
            later(session);
            helper.assertValueEqual(off.timesSaved, 0, "a machine whose state says no already");
        }
        helper.succeed();
    }

    /** The chunk gets its smoke in its turn, and nothing else happens to it or the machine. */
    @GameTest(template = TEMPLATE, batch = AirSession.BATCH)
    public static void askingChangesNothing(GameTestHelper helper) {
        try (AirSession session = new AirSession(helper)) {
            session.override(DunstConfig.SPREAD, 0.0);
            use(session, "{\"smoke\": 30, \"data\": {\"burning\": true}}");
            BlockPos pos = session.at(3, 0, 3);
            TestMachine.Entity machine = machine(session, pos, false);
            machine.data.putBoolean("burning", true);
            CompoundTag before = machine.data.copy();
            BlockState state = session.level.getBlockState(pos);
            session.chunk().setUnsaved(false);
            helper.assertValueEqual(smoke(session), 30.0, "smoke");
            helper.assertFalse(session.chunk().isUnsaved(), "the chunk has to be saved, only because somebody asked");
            session.step(MINUTE);
            SmokeGameTests.assertClose(helper, session.smoke(), 30, 0.5, "smoke after a minute");
            helper.assertValueEqual(machine.data, before, "data");
            helper.assertTrue(session.level.getBlockEntity(pos) == machine && !machine.isRemoved(), "the same machine");
            helper.assertTrue(session.level.getBlockState(pos) == state, "the same state");
        }
        helper.succeed();
    }

    /** Some machines look for others while they save, and the game then creates those. */
    @GameTest(template = TEMPLATE, batch = AirSession.BATCH)
    public static void machinesMayFindOthersWhileTheySave(GameTestHelper helper) {
        try (AirSession session = new AirSession(helper)) {
            use(session, "{\"smoke\": 2, \"data\": {\"burning\": true}}");
            for (int i = 0; i < 8; i++) {
                TestMachine.Entity machine = machine(session, session.at(i, 0, 3), true);
                machine.data.putBoolean("burning", true);
                BlockPos other = session.at(i, 0, 6);
                machine.sideEffect = () -> session.set(other, Blocks.CHEST.defaultBlockState());
            }
            helper.assertValueEqual(smoke(session), 16.0, "all of them");
        }
        helper.succeed();
    }

    /** As if a mod had renamed what it saves. */
    @GameTest(template = TEMPLATE, batch = AirSession.BATCH)
    public static void missingDataAreLoggedOnce(GameTestHelper helper) {
        for (String wanted : List.of("true", "false", "\"coal\"")) {
            try (AirSession session = new AirSession(helper);
                    SmokeGameTests.Log log = new SmokeGameTests.Log(Burning.class)) {
                use(session, "{\"cases\": [{\"smoke\": 3, \"data\": {\"burning\": " + wanted + "}}, {\"smoke\": 5}]}");
                TestMachine.Entity machine = machine(session, session.at(3, 0, 3), true);
                machine(session, session.at(4, 0, 3), true);
                for (int i = 0; i < 4; i++) {
                    helper.assertValueEqual(later(session), 0.0, "without it, also by a later case");
                }
                helper.assertValueEqual(log.lines.size(), 1, "messages: " + log.lines);
                helper.assertTrue(
                        log.lines.get(0).contains("gametest_machines:machine") && log.lines.get(0).contains("\"burning\""),
                        "says what is wrong: " + log.lines);
                machine.data.putString("burning", "coal");
                helper.assertValueEqual(later(session), wanted.equals("false") ? 5.0 : 3.0, "as soon as it is there");
            }
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = AirSession.BATCH)
    public static void machinesThatFailToSaveAreSkipped(GameTestHelper helper) {
        for (Throwable error : List.of(
                new IllegalStateException("on purpose, for a test"), new NullPointerException(), new NoSuchMethodError("on purpose"))) {
            try (AirSession session = new AirSession(helper);
                    SmokeGameTests.Log log = new SmokeGameTests.Log(Burning.class)) {
                use(session, "{\"smoke\": 3, \"data\": {\"burning\": true}}");
                session.furnaces(session.at(0, 0, 0), 2);
                TestMachine.Entity broken = machine(session, session.at(3, 0, 3), true);
                TestMachine.Entity another = machine(session, session.at(4, 0, 3), true);
                broken.failure = error;
                another.failure = error;
                for (int i = 0; i < 4; i++) {
                    helper.assertValueEqual(later(session), 2.0, "only the furnaces");
                }
                helper.assertValueEqual(broken.timesSaved + another.timesSaved, 1, "times that one of them was asked");
                helper.assertValueEqual(log.lines.size(), 1, "messages: " + log.lines);
                helper.assertTrue(log.lines.get(0).contains("gametest_machines:machine"), "names it: " + log.lines);
            }
        }
        helper.succeed();
    }

    /** The furnace looks lit, but only electricity heats it. */
    @GameTest(template = TEMPLATE, batch = AirSession.BATCH)
    public static void electricHeatersMakeNoSmoke(GameTestHelper helper) {
        try (AirSession session = new AirSession(helper)) {
            BlockPos furnace = session.at(0, 1, 0); // at the border, so one of the heaters is in another chunk
            session.set(furnace, AirSession.lit(Blocks.FURNACE));
            helper.assertValueEqual(smoke(session), 1.0, "a furnace alone");
            for (Direction side : Direction.values()) {
                BlockPos pos = furnace.relative(side);
                BlockState before = session.level.getBlockState(pos);
                machine(session, pos, false);
                helper.assertValueEqual(smoke(session), 1.0, "beside a heater that is off, " + side);
                machine(session, pos, true);
                helper.assertValueEqual(smoke(session), 0.0, "beside a heater that runs, " + side);
                session.set(pos, before);
            }
            machine(session, furnace.offset(1, 1, 0), true);
            helper.assertValueEqual(smoke(session), 1.0, "a heater at an edge does not reach it");
            // Only furnaces can be heated like that.
            use(session, "{\"smoke\": 6, \"state\": {\"active\": \"true\"}}");
            session.set(furnace, Blocks.AIR.defaultBlockState());
            machine(session, session.at(5, 0, 5), true);
            machine(session, session.at(6, 0, 5), true);
            helper.assertValueEqual(smoke(session), 18.0, "machines beside each other");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = AirSession.BATCH)
    public static void ignoredModsMakeNoSmoke(GameTestHelper helper) {
        try (AirSession session = new AirSession(helper)) {
            BlockPos pos = session.at(3, 0, 3);
            session.furnaces(session.at(0, 0, 0), 2);
            TestMachine.Entity machine = machine(session, pos, true);
            machine.data.putBoolean("burning", true);
            helper.assertTrue(
                    Burning.unknown(session.chunk()).containsKey("gametest_machines:machine[active=true]"), "without an entry");
            session.override(DunstConfig.IGNORED_MODS, List.of(TestMachine.MOD));
            helper.assertTrue(Burning.unknown(session.chunk()).isEmpty(), "nobody needs an entry for an ignored mod");
            use(session, "{\"smoke\": 5, \"data\": {\"burning\": true}}");
            helper.assertValueEqual(smoke(session), 2.0, "only the furnaces");
            helper.assertValueEqual(machine.timesSaved, 0, "times that an ignored machine was asked");
            session.override(DunstConfig.IGNORED_MODS, List.of("minecraft", "powah"));
            helper.assertValueEqual(smoke(session), 5.0, "only the machine");
            session.override(DunstConfig.IGNORED_MODS, List.of());
            helper.assertValueEqual(smoke(session), 7.0, "all");
        }
        helper.succeed();
    }
}
