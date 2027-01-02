package io.github.astraljaeger.raureif.hitze.platform;

import io.github.astraljaeger.raureif.hitze.api.ExposureStage;
import io.github.astraljaeger.raureif.hitze.api.SurroundingsEvent;
import io.github.astraljaeger.raureif.hitze.domain.Comfort;
import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.api.ClimateSource;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Roofs and heat that other mods add, such as those of a train. {@link PlayerSession} undoes everything. */
@GameTestHolder(HitzeMod.ID)
@PrefixGameTestTemplate(false)
public final class SurroundingsGameTests {
    private static final String TEMPLATE = "empty";
    private static final String BATCH = "surroundings";

    private SurroundingsGameTests() {}

    /** What another mod says, and whom it was asked about. */
    private static final class Train {
        final List<LivingEntity> asked = new ArrayList<>();
        boolean roof;
        boolean heat;

        Train(PlayerSession session) {
            session.listen(SurroundingsEvent.class, event -> {
                asked.add(event.getEntity());
                if (roof) {
                    event.addRoof();
                }
                if (heat) {
                    event.addHeatSource();
                }
            });
        }

        void has(boolean roof, boolean heat) {
            this.roof = roof;
            this.heat = heat;
        }
    }

    private static String advice(PlayerSession session, ServerPlayer player) {
        return session.run(player, "raureif warmth").stream()
                .map(line -> ((TranslatableContents) line.getContents()).getKey().replace("commands.raureif_hitze.warmth.", ""))
                .filter(key -> key.startsWith("advice."))
                .findFirst()
                .orElseThrow();
    }

    /** The same as with blocks, in every combination, and in the command too. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void theyCountLikeBlocks(GameTestHelper helper) {
        try (PlayerSession session = new PlayerSession(helper)) {
            ServerPlayer player = session.join();
            Train train = new Train(session);
            Surroundings surroundings = Exposures.INSTANCE.surroundings();
            Object[][] places = {
                {-10f, false, false, -10f, "advice.roof", -10},
                {-10f, true, false, 0f, "advice.good", 3},
                {-10f, false, true, 0f, "advice.heated", 15},
                {-10f, true, true, 0f, "advice.good", 3},
                {-40f, true, false, -12.5f, "advice.heat", -13},
                {-40f, true, true, 0f, "advice.heated", 15},
                {40f, false, true, 8f, "advice.shade", 40},
                {40f, true, true, 0f, "advice.good", 28},
            };
            for (Object[] place : places) {
                TestClimate.fix((float) place[0]);
                train.has((boolean) place[1], (boolean) place[2]);
                String name = place[0] + " °C, roof " + place[1] + ", heat " + place[2];
                helper.assertValueEqual(surroundings.discomfort(player), (float) place[3], "discomfort at " + name);
                helper.assertValueEqual(advice(session, player), (String) place[4], "advice at " + name);
                Component here = session.run(player, "raureif warmth").getFirst();
                helper.assertValueEqual(((TranslatableContents) here.getContents()).getArgs()[0], place[5], "felt at " + name);
            }
        }
        helper.succeed();
    }

    /** Each only helps against one of both, with its own range, and with or without a roof. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void devicesHelpPlayers(GameTestHelper helper) {
        try (PlayerSession session = new PlayerSession(helper)) {
            ServerPlayer player = session.join();
            Surroundings surroundings = Exposures.INSTANCE.surroundings();
            BlockPos device = session.at(8, 12, 8);
            session.later(() -> ClimateApi.get().setSources(session.level, device));
            Object[][] places = {
                {50f, ClimateSource.cold(12), 0f, "advice.cooled", 20},
                {50f, ClimateSource.cold(11), 18f, "advice.water", 50},
                {50f, ClimateSource.warm(12), 18f, "advice.water", 50},
                {20f, ClimateSource.cold(12), 0f, "advice.good", 20},
                {20f, ClimateSource.warm(12), 0f, "advice.good", 20},
                {-40f, ClimateSource.warm(12), 0f, "advice.heated", 15},
                {-40f, ClimateSource.warm(11), -40f, "advice.heat", -40},
                {-40f, ClimateSource.cold(12), -40f, "advice.heat", -40},
            };
            for (Object[] place : places) {
                TestClimate.fix((float) place[0]);
                ClimateSource source = (ClimateSource) place[1];
                ClimateApi.get().setSources(session.level, device, source);
                String name = place[0] + " °C, warm " + source.isWarm() + ", range " + source.range();
                helper.assertValueEqual(surroundings.discomfort(player), (float) place[2], "discomfort at " + name);
                helper.assertValueEqual(advice(session, player), (String) place[3], "advice at " + name);
                Component here = session.run(player, "raureif warmth").getFirst();
                helper.assertValueEqual(((TranslatableContents) here.getContents()).getArgs()[0], place[4], "felt at " + name);
            }
        }
        helper.succeed();
    }

    /** Nothing is remembered: the next second counts again. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void itEndsWithTheNextLook(GameTestHelper helper) {
        try (PlayerSession session = new PlayerSession(helper)) {
            ServerPlayer player = session.join();
            Train train = new Train(session);
            TestClimate.fix(-20f);
            train.has(false, true);
            session.seconds(player, 30);
            session.assertExposure(player, 0, "beside a stove of another mod");
            helper.assertTrue(train.asked.size() == 30 && train.asked.stream().allMatch(each -> each == player), "once per second");
            train.has(false, false);
            session.seconds(player, 30);
            session.assertExposure(player, -30, "without it");
            train.asked.clear();
            session.run(player, "raureif warmth");
            helper.assertValueEqual(train.asked.size(), 1, "times asked by the command");
        }
        helper.succeed();
    }

    /** Advancements see the same as the player feels. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void advancementsSeeThemToo(GameTestHelper helper) {
        for (boolean there : new boolean[] {false, true}) {
            try (PlayerSession session = new PlayerSession(helper)) {
                ServerPlayer player = session.join();
                Train train = new Train(session);
                train.has(there, there);
                TestClimate.fix(140f);
                Map<String, AdvancementHolder> advancements = new LinkedHashMap<>();
                for (String conditions : List.of(
                        "{\"sheltered\": true}", "{\"sheltered\": false}", "{\"near_heat_source\": true}", "{\"near_heat_source\": false}")) {
                    advancements.put(conditions, TestAdvancements.listen(player, "raureif_hitze:exposure", conditions));
                }
                session.expose(player, 24);
                session.seconds(player, 1);
                session.assertStage(player, ExposureStage.NOTICEABLE, "the test needs a new stage");
                advancements.forEach((conditions, advancement) -> helper.assertValueEqual(
                        TestAdvancements.isDone(player, advancement), conditions.contains("true") == there, conditions + ", " + there));
            }
        }
        helper.succeed();
    }

    /** Never without need, and never while nobody feels anything. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void nobodyIsAskedWithoutNeed(GameTestHelper helper) {
        try (PlayerSession session = new PlayerSession(helper)) {
            ServerPlayer player = session.join();
            Train train = new Train(session);
            session.set(session.at(8, 20, 8), Blocks.GLASS.defaultBlockState());
            session.seconds(player, 5);
            helper.assertValueEqual(train.asked.size(), 0, "in mild weather below glass");
            session.set(session.at(8, 20, 8), Blocks.AIR.defaultBlockState());
            session.override(HitzeConfig.MODE, HitzeConfig.Mode.OFF);
            session.seconds(player, 5);
            helper.assertValueEqual(train.asked.size(), 0, "switched off");
            session.override(HitzeConfig.MODE, HitzeConfig.Mode.AUTO);
            session.seconds(player, 1);
            helper.assertValueEqual(train.asked.size(), 1, "the test needs somebody who is asked");
            session.switchRaureifOff();
            session.seconds(player, 5);
            helper.assertValueEqual(train.asked.size(), 1, "while Raureif is off");
        }
        helper.succeed();
    }

    /** The Nether has a ceiling, where no roof makes a difference. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void aRoofDoesNothingInTheNether(GameTestHelper helper) {
        try (PlayerSession session = new PlayerSession(helper)) {
            Train train = new Train(session);
            train.has(true, false);
            ServerLevel nether = session.server.getLevel(Level.NETHER);
            Animal cow = EntityType.COW.create(nether);
            cow.moveTo(8.5, 100, 8.5);
            helper.assertFalse(Exposures.INSTANCE.surroundings().at(cow).hasRoof(), "a roof in the Nether");
        }
        helper.succeed();
    }

    /** Animals in a wagon too. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void animalsFindThemToo(GameTestHelper helper) {
        try (PlayerSession session = new PlayerSession(helper)) {
            session.override(HitzeConfig.ANIMALS, true);
            long dayTime = session.level.getDayTime();
            session.later(() -> session.level.setDayTime(dayTime));
            session.level.setDayTime(6_000);
            ServerPlayer player = session.join();
            Train train = new Train(session);
            Animal cow = EntityType.COW.create(session.level);
            cow.moveTo(session.at(8, 0, 8).getCenter());
            Object[][] places = {
                {15f, false, false, "animals.needs_roof"},
                {15f, true, false, "animals.comfortable"},
                {-10f, true, false, "animals.needs_heat"},
                {-10f, true, true, "animals.comfortable"},
                {-10f, false, true, "animals.needs_roof"},
            };
            for (Object[] place : places) {
                TestClimate.fix((float) place[0]);
                train.has((boolean) place[1], (boolean) place[2]);
                String name = place[0] + " °C, roof " + place[1] + ", heat " + place[2];
                helper.assertValueEqual(
                        Animals.INSTANCE.isComfortable(cow), place[3].equals("animals.comfortable"), "a cow at " + name);
                Component last = session.run(player, "raureif warmth").getLast();
                helper.assertValueEqual(
                        ((TranslatableContents) last.getContents()).getKey(),
                        "commands.raureif_hitze.warmth." + place[3],
                        "what the command says at " + name);
            }
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void theDistanceIsTheSameAsForBlocks(GameTestHelper helper) {
        helper.assertValueEqual(SurroundingsEvent.HEAT_RADIUS, ClimateApi.USUAL_HEAT_RADIUS, "blocks");
        helper.succeed();
    }
}
