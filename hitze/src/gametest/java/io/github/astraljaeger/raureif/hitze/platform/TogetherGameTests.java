package io.github.astraljaeger.raureif.hitze.platform;

import io.github.astraljaeger.raureif.hitze.api.ExposureApi;
import io.github.astraljaeger.raureif.hitze.api.ExposureStage;
import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.commands.FillBiomeCommand;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ServerLevelData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Hitze next to the other feature mods. These tests are only registered in the run that has them, and only use Kern and
 * commands, because Hitze must not depend on another feature mod.
 */
@PrefixGameTestTemplate(false)
@EventBusSubscriber(modid = HitzeMod.ID, bus = EventBusSubscriber.Bus.MOD)
public final class TogetherGameTests {
    private static final String TEMPLATE = "empty";
    private static final String BATCH = "together";

    /** The names of the projects, separated by commas. Set by the build for this run. */
    private static final String OTHERS = System.getProperty("raureif.testedTogetherWith");

    private TogetherGameTests() {}

    @SubscribeEvent
    static void onRegister(RegisterGameTestsEvent event) {
        if (OTHERS != null) {
            event.register(TogetherGameTests.class);
        }
    }

    /** Otherwise this run would prove nothing. */
    @GameTest(templateNamespace = HitzeMod.ID, template = TEMPLATE, batch = BATCH)
    public static void otherModsAreThere(GameTestHelper helper) {
        helper.assertTrue(!OTHERS.isBlank(), "no other mods");
        for (String other : OTHERS.split(",")) {
            helper.assertTrue(ModList.get().isLoaded("raureif_" + other), other + " is missing");
        }
        helper.succeed();
    }

    /** A frost of Wetter reaches players through Kern, but never harms them. */
    @GameTest(templateNamespace = HitzeMod.ID, template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void frostMakesPlayersCold(GameTestHelper helper) {
        ClimateApi climate = ClimateApi.get();
        try (PlayerSession session = new PlayerSession(helper)) {
            long dayTime = session.level.getDayTime();
            session.later(() -> session.level.setDayTime(dayTime));
            session.later(KernCalendar.rememberDay(session.level));
            // Wetter then makes a new plan for the season of that day, the same as before this test.
            session.later(() -> {
                session.run(null, "raureif season set winter 1");
                EventHooks.fireServerTickPost(() -> true, session.server);
            });
            session.override(KernCalendar.setting("calendar.seasonLengthDays"), 36);
            session.override(KernCalendar.setting("climate.altitudeCooling"), true);
            session.run(null, "raureif season set spring 11");
            session.level.setDayTime(6_000);
            TestClimate.fix(null);
            ServerPlayer player = session.join();
            float before = climate.temperature(session.level, player.blockPosition());
            helper.assertTrue(before >= 0 && before < 8, "the test needs a mild place: " + before);
            session.seconds(player, 10);
            session.assertExposure(player, 0, "before the frost");

            session.run(null, "raureif event start late_frost");
            EventHooks.fireServerTickPost(() -> true, session.server);
            EventHooks.fireServerTickPost(() -> true, session.server);
            ResourceLocation frost = ResourceLocation.fromNamespaceAndPath("raureif_wetter", "late_frost");
            helper.assertTrue(climate.conditions(session.level).contains(frost), "the frost must be active");
            float now = climate.temperature(session.level, player.blockPosition());
            helper.assertTrue(Math.abs(now - before + 8) < 0.1, "temperature in the frost: " + now);
            helper.assertValueEqual(
                    climate.dangerousOffset(session.level, player.blockPosition()), 0f, "a frost is not dangerous");
            session.seconds(player, 10);
            session.assertExposure(player, 10 * 0.05f * now, "after 10 seconds of frost");
            session.seconds(player, 5_000);
            session.assertExposure(player, -75, "after a long time");
            helper.assertValueEqual(player.getHealth(), player.getMaxHealth(), "health");
            helper.assertTrue(ExposureApi.get().exposure(player) < 0, "cold");
        }
        helper.succeed();
    }

    /** A frost can only pause the bonus, and bees get nothing from Hitze, whether Wetter lets them rest or not. */
    @GameTest(templateNamespace = HitzeMod.ID, template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void frostPausesTheComfortOfAnimals(GameTestHelper helper) {
        try (PlayerSession session = new PlayerSession(helper)) {
            long dayTime = session.level.getDayTime();
            session.later(() -> session.level.setDayTime(dayTime));
            session.later(() -> session.run(null, "raureif event stop"));
            session.later(KernCalendar.rememberDay(session.level));
            session.later(() -> {
                session.run(null, "raureif season set winter 1");
                EventHooks.fireServerTickPost(() -> true, session.server);
            });
            session.override(HitzeConfig.ANIMALS, true);
            session.override(KernCalendar.setting("calendar.seasonLengthDays"), 36);
            session.override(KernCalendar.setting("climate.altitudeCooling"), false);
            session.run(null, "raureif season set spring 18");
            session.level.setDayTime(6_000);
            TestClimate.fix(null);
            BlockPos pos = session.at(8, 0, 8);
            session.set(pos.above(20), Blocks.GLASS.defaultBlockState());
            for (boolean frost : new boolean[] {false, true}) {
                if (frost) {
                    session.run(null, "raureif event start late_frost");
                    EventHooks.fireServerTickPost(() -> true, session.server);
                    EventHooks.fireServerTickPost(() -> true, session.server);
                }
                for (EntityType<? extends Animal> type : List.of(EntityType.COW, EntityType.BEE)) {
                    Animal animal = type.create(session.level);
                    animal.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
                    animal.setNoGravity(true);
                    animal.setNoAi(true);
                    animal.setAge(-24_000);
                    for (int tick = 0; tick < 800; tick++) {
                        session.level.tickNonPassenger(animal);
                    }
                    int expected = type == EntityType.COW && !frost ? 1_200 : 800;
                    helper.assertValueEqual(
                            animal.getAge() + 24_000, expected, type + (frost ? " in a frost" : " before the frost"));
                    helper.assertValueEqual(animal.getHealth(), animal.getMaxHealth(), "health of " + type);
                }
            }
        }
        helper.succeed();
    }

    // Heatwaves and blizzards of Wetter are the weather that costs health.

    private static final ResourceLocation HEATWAVE = ResourceLocation.fromNamespaceAndPath("raureif_wetter", "heatwave");
    private static final ResourceLocation BLIZZARD = ResourceLocation.fromNamespaceAndPath("raureif_wetter", "blizzard");

    /** The middle of summer at noon, with 24 °C in plains and 48 °C in a desert, and 12 more in the heatwave. */
    private static PlayerSession heatwave(GameTestHelper helper, ResourceKey<Biome> biome) {
        PlayerSession session = middleOf(helper, "summer", biome);
        session.run(null, "raureif event start heatwave");
        serverTick(session);
        helper.assertTrue(isActive(session, HEATWAVE), "the heatwave must be active");
        helper.assertValueEqual(
                ClimateApi.get().dangerousOffset(session.level, session.at(8, 0, 8)), 12f, "degrees that are dangerous");
        return session;
    }

    /** The middle of winter at noon: -2 °C in plains, -13 in a taiga, -18 in snowy plains, 22 in a desert, and 10 less in it. */
    private static PlayerSession blizzard(GameTestHelper helper, ResourceKey<Biome> biome) {
        PlayerSession session = middleOf(helper, "winter", biome);
        ServerLevelData data = (ServerLevelData) session.level.getLevelData();
        int clear = data.getClearWeatherTime();
        int rain = data.getRainTime();
        int thunder = data.getThunderTime();
        boolean raining = data.isRaining();
        boolean thundering = data.isThundering();
        session.later(() -> {
            session.level.setWeatherParameters(clear, rain, raining, thundering);
            data.setThunderTime(thunder);
        });
        session.level.setWeatherParameters(0, 0, false, false); // the server of the tests keeps the sky clear
        session.rule(GameRules.RULE_WEATHER_CYCLE, true);
        serverTick(session);
        session.run(null, "raureif event start blizzard");
        // First comes the snow, and Kern then notices the cold.
        serverTick(session);
        serverTick(session);
        helper.assertTrue(isActive(session, BLIZZARD), "the blizzard must be active");
        helper.assertTrue(data.isRaining(), "it must snow");
        BlockPos pos = session.at(8, 0, 8);
        helper.assertValueEqual(
                ClimateApi.get().dangerousOffset(session.level, pos),
                session.level.getBiome(pos).value().hasPrecipitation() ? -10f : 0f,
                "degrees that are dangerous");
        return session;
    }

    private static PlayerSession middleOf(GameTestHelper helper, String season, ResourceKey<Biome> biome) {
        PlayerSession session = new PlayerSession(helper);
        long dayTime = session.level.getDayTime();
        session.later(() -> session.level.setDayTime(dayTime));
        session.later(KernCalendar.rememberDay(session.level));
        // Wetter then makes a new plan for the season of that day, the same as before this test.
        session.later(() -> {
            session.run(null, "raureif event stop");
            session.run(null, "raureif season set winter 1");
            serverTick(session);
        });
        session.override(KernCalendar.setting("calendar.seasonLengthDays"), 36);
        session.override(KernCalendar.setting("climate.altitudeCooling"), false);
        BlockPos center = session.at(8, 0, 8);
        ResourceKey<Biome> before = session.level.getBiome(center).unwrapKey().orElseThrow();
        session.later(() -> fillBiome(session, before));
        fillBiome(session, biome);
        session.run(null, "raureif season set " + season + " 19");
        session.level.setDayTime(6_000);
        TestClimate.fix(null);
        return session;
    }

    private static void fillBiome(PlayerSession session, ResourceKey<Biome> biome) {
        BlockPos center = session.at(8, 0, 8);
        FillBiomeCommand.fill(
                        session.level,
                        center.offset(-12, -8, -12),
                        center.offset(12, 8, 12),
                        session.level
                                .registryAccess()
                                .registryOrThrow(Registries.BIOME)
                                .getHolderOrThrow(biome))
                .orThrow();
    }

    private static void serverTick(PlayerSession session) {
        EventHooks.fireServerTickPost(() -> true, session.server);
    }

    private static boolean isActive(PlayerSession session, ResourceLocation condition) {
        return ClimateApi.get().conditions(session.level).contains(condition);
    }

    /** The times of the README, and the limits of hunger. */
    @GameTest(templateNamespace = HitzeMod.ID, template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void heatwaveCostsHealth(GameTestHelper helper) {
        // Biome, seconds until 100% under the open sky, and below a roof, or 0 if it is comfortable there
        Object[][] places = {{Biomes.PLAINS, 500, 0}, {Biomes.DESERT, 72, 364}, {Biomes.SNOWY_PLAINS, 0, 0}};
        for (Object[] place : places) {
            @SuppressWarnings("unchecked")
            ResourceKey<Biome> biome = (ResourceKey<Biome>) place[0];
            for (int protection = 0; protection < 2; protection++) {
                try (PlayerSession session = heatwave(helper, biome)) {
                    String name = biome.location().getPath() + (protection == 0 ? ", open sky" : ", roof");
                    if (protection == 1) {
                        session.set(session.at(8, 20, 8), Blocks.GLASS.defaultBlockState());
                    }
                    ServerPlayer player = session.join();
                    int expected = (int) place[1 + protection];
                    if (expected == 0) {
                        session.seconds(player, 2_000);
                        session.assertExposure(player, 0, name);
                        helper.assertValueEqual(player.getHealth(), 20f, "health, " + name);
                        continue;
                    }
                    int seconds = 0;
                    while (ExposureApi.get().exposure(player) < 100 && seconds < 1_000) {
                        helper.assertValueEqual(player.getHealth(), 20f, "health before 100%, " + name);
                        session.seconds(player, 1);
                        seconds++;
                    }
                    helper.assertTrue(Math.abs(seconds - expected) <= 1, name + ", seconds until 100%: " + seconds);
                    session.seconds(player, 40);
                    helper.assertValueEqual(player.getHealth(), 10f, "health 40 seconds later, " + name);
                }
            }
        }
        Map<Difficulty, Float> left =
                Map.of(Difficulty.PEACEFUL, 20f, Difficulty.EASY, 10f, Difficulty.NORMAL, 1f, Difficulty.HARD, 0f);
        left.forEach((difficulty, health) -> {
            try (PlayerSession session = heatwave(helper, Biomes.PLAINS)) {
                ServerPlayer player = session.join();
                session.server.setDifficulty(difficulty, true);
                session.seconds(player, 700);
                helper.assertValueEqual(player.getHealth(), health, "health on " + difficulty);
                helper.assertValueEqual(player.isDeadOrDying(), health == 0, "dead on " + difficulty);
                session.removeItems();
            }
        });
        helper.succeed();
    }

    /** In a desert, where a roof alone is not enough. */
    @GameTest(templateNamespace = HitzeMod.ID, template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void whatHelpsInAHeatwave(GameTestHelper helper) {
        List<BiConsumer<PlayerSession, ServerPlayer>> remedies = List.of(
                (session, player) -> {
                    session.set(session.at(8, -1, 8), Blocks.STONE.defaultBlockState());
                    session.set(session.at(8, 0, 8), Blocks.WATER.defaultBlockState());
                    player.baseTick();
                },
                (session, player) -> player.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 100_000)),
                (session, player) -> {
                    // A cellar. The ground of this world is even lower.
                    session.set(session.at(8, 20, 8), Blocks.GLASS.defaultBlockState());
                    player.moveTo(player.getX(), 39, player.getZ());
                });
        for (int i = 0; i < remedies.size(); i++) {
            try (PlayerSession session = heatwave(helper, Biomes.DESERT)) {
                ServerPlayer player = session.join();
                remedies.get(i).accept(session, player);
                session.seconds(player, 500);
                session.assertExposure(player, 0, "with remedy " + i);
                session.expose(player, 100);
                session.seconds(player, 30);
                session.assertExposure(player, 40, "30 seconds later, with remedy " + i);
                helper.assertValueEqual(player.getHealth(), 20f, "health with remedy " + i);
            }
        }
        // A water bottle wins some time only.
        try (PlayerSession session = heatwave(helper, Biomes.DESERT)) {
            ServerPlayer player = session.join();
            session.expose(player, 100);
            ItemStack water = PotionContents.createItemStack(Items.POTION, Potions.WATER);
            EventHooks.onItemUseFinish(player, water.copy(), 0, water.finishUsingItem(session.level, player));
            session.assertExposure(player, 75, "after a water bottle");
            session.seconds(player, 17);
            helper.assertValueEqual(player.getHealth(), 20f, "health 17 seconds after a drink");
            session.seconds(player, 10);
            helper.assertTrue(player.getHealth() < 20, "the heat comes back");
        }
        helper.succeed();
    }

    /** By a command and by its own time. */
    @GameTest(templateNamespace = HitzeMod.ID, template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void damageEndsWithTheHeatwave(GameTestHelper helper) {
        for (boolean command : new boolean[] {true, false}) {
            // It is 48 degrees in this desert afterwards, which is still too hot.
            try (PlayerSession session = heatwave(helper, Biomes.DESERT)) {
                ServerPlayer player = session.join();
                session.expose(player, 100);
                session.seconds(player, 4);
                helper.assertValueEqual(player.getHealth(), 19f, "health in the heatwave");
                if (command) {
                    session.run(null, "raureif event stop");
                    serverTick(session);
                } else {
                    int ticks = 0;
                    while (isActive(session, HEATWAVE)) {
                        serverTick(session);
                        helper.assertTrue(++ticks <= 36_000, "must end within a day and a half");
                    }
                    helper.assertTrue(ticks > 20_000, "must last a day: " + ticks);
                }
                helper.assertFalse(isActive(session, HEATWAVE), "over");
                session.seconds(player, 1);
                session.assertExposure(player, 98, "a second later");
                session.seconds(player, 300);
                session.assertExposure(player, 75, "5 minutes later, everyday heat");
                helper.assertValueEqual(player.getHealth(), 19f, "health 5 minutes later");
            }
        }
        helper.succeed();
    }

    @GameTest(templateNamespace = HitzeMod.ID, template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void whoIsSafeInAHeatwave(GameTestHelper helper) {
        try (PlayerSession session = heatwave(helper, Biomes.DESERT)) {
            session.override(HitzeConfig.DAMAGE, false);
            ServerPlayer player = session.join();
            session.seconds(player, 300);
            session.assertExposure(player, 100, "without damage");
            helper.assertValueEqual(player.getHealth(), 20f, "health without damage");
            session.override(HitzeConfig.DAMAGE, true);
            player.setGameMode(GameType.CREATIVE);
            session.seconds(player, 300);
            session.assertExposure(player, 0, "in Creative");
            helper.assertValueEqual(player.getHealth(), 20f, "health in Creative");
        }
        try (PlayerSession session = heatwave(helper, Biomes.DESERT)) {
            ServerPlayer player = session.joinForTheFirstTime(true);
            session.seconds(player, 300);
            session.assertExposure(player, 0, "in the first 5 minutes");
            session.seconds(player, 71);
            helper.assertValueEqual(player.getHealth(), 20f, "health 71 seconds later");
            session.seconds(player, 10);
            helper.assertTrue(player.getHealth() < 20, "after them, the heat counts");
        }
        helper.succeed();
    }

    /** Neither the heat nor the extra time of comfortable animals costs a mob anything. */
    @GameTest(templateNamespace = HitzeMod.ID, template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void mobsNeverSufferInAHeatwave(GameTestHelper helper) {
        assertMobsAreUnharmed(heatwave(helper, Biomes.DESERT));
        helper.succeed();
    }

    @GameTest(templateNamespace = HitzeMod.ID, template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void mobsNeverSufferInABlizzard(GameTestHelper helper) {
        assertMobsAreUnharmed(blizzard(helper, Biomes.SNOWY_PLAINS));
        helper.succeed();
    }

    private static void assertMobsAreUnharmed(PlayerSession extreme) {
        try (PlayerSession session = extreme) {
            GameTestHelper helper = session.helper;
            session.override(HitzeConfig.ANIMALS, true);
            BlockPos pos = session.at(8, 0, 8);
            for (EntityType<? extends Mob> type : List.of(
                    EntityType.COW,
                    EntityType.POLAR_BEAR,
                    EntityType.CAMEL,
                    EntityType.BEE,
                    EntityType.VILLAGER,
                    EntityType.WANDERING_TRADER,
                    EntityType.IRON_GOLEM,
                    EntityType.HUSK,
                    EntityType.CREEPER)) {
                Mob mob = type.create(session.level);
                mob.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
                mob.setNoGravity(true);
                mob.setNoAi(true);
                if (mob instanceof AgeableMob young) {
                    young.setAge(-24_000);
                }
                double speed = mob.getAttributeBaseValue(Attributes.MOVEMENT_SPEED);
                for (int tick = 0; tick < 2_400; tick++) {
                    session.level.tickNonPassenger(mob);
                }
                helper.assertValueEqual(mob.getHealth(), mob.getMaxHealth(), "health of " + type);
                helper.assertValueEqual(mob.getAttributeBaseValue(Attributes.MOVEMENT_SPEED), speed, "speed of " + type);
                if (mob instanceof AgeableMob young) {
                    helper.assertValueEqual(young.getAge(), -21_600, "age of " + type + " under the open sky");
                }
            }
        }
    }

    /** The times of the README, by day and at night. */
    @GameTest(templateNamespace = HitzeMod.ID, template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void blizzardCostsHealth(GameTestHelper helper) {
        // Biome, seconds until 100% under the open sky by day and at night, and below a roof, or 0 if that never happens
        Object[][] places = {
            {Biomes.PLAINS, 167, 112, 0, 1_334},
            {Biomes.TAIGA, 87, 69, 500, 286},
            {Biomes.SNOWY_PLAINS, 72, 59, 308, 211},
            {Biomes.DESERT, 0, 0, 0, 0},
            // As cold as plains, but nothing ever falls there, so a blizzard is no danger
            {Biomes.THE_VOID, 0, 0, 0, 0},
        };
        for (Object[] place : places) {
            @SuppressWarnings("unchecked")
            ResourceKey<Biome> biome = (ResourceKey<Biome>) place[0];
            for (int i = 0; i < 4; i++) {
                try (PlayerSession session = blizzard(helper, biome)) {
                    String name = biome.location().getPath() + (i < 2 ? ", open sky" : ", roof") + (i % 2 == 0 ? "" : ", night");
                    session.level.setDayTime(i % 2 == 0 ? 6_000 : 18_000);
                    if (i >= 2) {
                        session.set(session.at(8, 20, 8), Blocks.GLASS.defaultBlockState());
                    }
                    ServerPlayer player = session.join();
                    int expected = (int) place[1 + i];
                    if (expected == 0) {
                        session.seconds(player, 2_000);
                        helper.assertTrue(ExposureApi.get().exposure(player) > -100, name + " must be survivable");
                        helper.assertValueEqual(player.getHealth(), 20f, "health, " + name);
                        continue;
                    }
                    int seconds = 0;
                    while (ExposureApi.get().exposure(player) > -100 && seconds < 2_000) {
                        helper.assertValueEqual(player.getHealth(), 20f, "health before 100%, " + name);
                        session.seconds(player, 1);
                        seconds++;
                    }
                    helper.assertTrue(Math.abs(seconds - expected) <= 1, name + ", seconds until 100%: " + seconds);
                    session.seconds(player, 40);
                    helper.assertValueEqual(player.getHealth(), 10f, "health 40 seconds later, " + name);
                }
            }
        }
        // A roof alone is not enough here, so both cost health on each difficulty.
        Map<Difficulty, Float> left =
                Map.of(Difficulty.PEACEFUL, 20f, Difficulty.EASY, 10f, Difficulty.NORMAL, 1f, Difficulty.HARD, 0f);
        for (boolean roof : new boolean[] {false, true}) {
            left.forEach((difficulty, health) -> {
                try (PlayerSession session = blizzard(helper, Biomes.SNOWY_PLAINS)) {
                    if (roof) {
                        session.set(session.at(8, 20, 8), Blocks.GLASS.defaultBlockState());
                    }
                    ServerPlayer player = session.join();
                    session.server.setDifficulty(difficulty, true);
                    session.seconds(player, 500);
                    String where = " on " + difficulty + (roof ? " below a roof" : " under the open sky");
                    helper.assertValueEqual(player.getHealth(), health, "health" + where);
                    helper.assertValueEqual(player.isDeadOrDying(), health == 0, "dead" + where);
                    session.removeItems();
                }
            });
        }
        helper.succeed();
    }

    /** In snowy plains at night, the coldest place that people settle in. On each difficulty, because fire must always do. */
    @GameTest(templateNamespace = HitzeMod.ID, template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void whatHelpsInABlizzard(GameTestHelper helper) {
        BlockState campfire = Blocks.CAMPFIRE.defaultBlockState();
        for (Difficulty difficulty : Difficulty.values()) {
            for (boolean roof : new boolean[] {true, false}) {
                try (PlayerSession session = blizzard(helper, Biomes.SNOWY_PLAINS)) {
                    session.level.setDayTime(18_000);
                    session.set(session.at(8, 0, 0), campfire); // 8 blocks away
                    if (roof) {
                        session.set(session.at(8, 20, 8), Blocks.GLASS.defaultBlockState());
                    }
                    ServerPlayer player = session.join();
                    session.server.setDifficulty(difficulty, true);
                    session.seconds(player, 1_500);
                    String name = "at a campfire on " + difficulty + (roof ? " below a roof" : " under the open sky");
                    session.assertExposure(player, 0, name);
                    session.expose(player, -100);
                    session.seconds(player, 30);
                    session.assertExposure(player, -40, "30 seconds later " + name);
                    helper.assertValueEqual(player.getHealth(), 20f, "health " + name);
                    // Snow puts out no campfire, or this would only help for a while.
                    helper.assertTrue(
                            session.level.getBlockState(session.at(8, 0, 0)) == campfire, "the campfire must burn");
                }
            }
        }
        // Water and Fire Resistance only help against heat.
        try (PlayerSession session = blizzard(helper, Biomes.PLAINS)) {
            ServerPlayer player = session.join();
            player.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 100_000));
            session.seconds(player, 200);
            helper.assertTrue(player.getHealth() < 20, "the cold counts with Fire Resistance");
        }
        // A cellar is as warm as always.
        try (PlayerSession session = blizzard(helper, Biomes.SNOWY_PLAINS)) {
            ServerPlayer player = session.join();
            session.set(session.at(8, 20, 8), Blocks.GLASS.defaultBlockState());
            player.moveTo(player.getX(), 39, player.getZ());
            session.seconds(player, 1_000);
            session.assertExposure(player, 0, "in a cellar");
        }
        helper.succeed();
    }

    /** By its command, by sleeping, by clear weather, by switching it off, and by its own time. */
    @GameTest(templateNamespace = HitzeMod.ID, template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void damageEndsWithTheBlizzard(GameTestHelper helper) {
        Map<String, Consumer<PlayerSession>> ends = Map.of(
                "command", session -> session.run(null, "raureif event stop"),
                // What the game does when enough players have slept
                "sleep", session -> session.level.resetWeatherCycle(),
                "clear weather", session -> session.run(null, "weather clear 1000000"),
                "time", session -> {
                    int ticks = 0;
                    while (isActive(session, BLIZZARD)) {
                        serverTick(session);
                        helper.assertTrue(++ticks <= 24_000, "must end within a day");
                    }
                    helper.assertTrue(ticks > 10_000, "must last half a day: " + ticks);
                });
        ends.forEach((name, end) -> {
            // It is -18 degrees here afterwards, which is still far too cold.
            try (PlayerSession session = blizzard(helper, Biomes.SNOWY_PLAINS)) {
                ServerPlayer player = session.join();
                session.expose(player, -100);
                session.seconds(player, 4);
                helper.assertValueEqual(player.getHealth(), 19f, "health in the blizzard");
                end.accept(session);
                serverTick(session);
                serverTick(session);
                helper.assertFalse(isActive(session, BLIZZARD), "over by " + name);
                session.seconds(player, 1);
                session.assertExposure(player, -98, "a second later, by " + name);
                session.seconds(player, 300);
                session.assertExposure(player, -75, "5 minutes later, by " + name);
                helper.assertValueEqual(player.getHealth(), 19f, "health 5 minutes later, by " + name);
            }
        });
        helper.succeed();
    }

    @GameTest(templateNamespace = HitzeMod.ID, template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void whoIsSafeInABlizzard(GameTestHelper helper) {
        try (PlayerSession session = blizzard(helper, Biomes.SNOWY_PLAINS)) {
            session.override(HitzeConfig.DAMAGE, false);
            ServerPlayer player = session.join();
            session.seconds(player, 300);
            session.assertExposure(player, -100, "without damage");
            helper.assertValueEqual(player.getHealth(), 20f, "health without damage");
            session.override(HitzeConfig.DAMAGE, true);
            for (GameType mode : List.of(GameType.CREATIVE, GameType.SPECTATOR)) {
                player.setGameMode(mode);
                session.seconds(player, 300);
                session.assertExposure(player, 0, "in " + mode);
                helper.assertValueEqual(player.getHealth(), 20f, "health in " + mode);
            }
        }
        try (PlayerSession session = blizzard(helper, Biomes.SNOWY_PLAINS)) {
            ServerPlayer player = session.joinForTheFirstTime(true);
            session.seconds(player, 300);
            session.assertExposure(player, 0, "in the first 5 minutes");
            session.seconds(player, 71);
            helper.assertValueEqual(player.getHealth(), 20f, "health 71 seconds later");
            session.seconds(player, 10);
            helper.assertTrue(player.getHealth() < 20, "after them, the cold counts");
        }
        helper.succeed();
    }

    /** Another mod already lets players freeze, so Hitze must not take health for the same reason. Everything else goes on. */
    @GameTest(templateNamespace = HitzeMod.ID, template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void blizzardNextToAnotherTemperatureMod(GameTestHelper helper) {
        try (PlayerSession session = blizzard(helper, Biomes.SNOWY_PLAINS)) {
            ServerPlayer player = session.join();
            session.expose(player, -100);
            session.seconds(player, 4);
            helper.assertValueEqual(player.getHealth(), 19f, "health without another mod");
            session.installOtherMods("cold_sweat");
            session.seconds(player, 600);
            session.assertExposure(player, 0, "next to it");
            helper.assertValueEqual(player.getHealth(), 19f, "health next to it");
            helper.assertTrue(isActive(session, BLIZZARD), "the blizzard itself goes on");
            helper.assertTrue(ClimateApi.get().isActive(), "Raureif goes on");
            session.override(HitzeConfig.MODE, HitzeConfig.Mode.ON);
            session.seconds(player, 60);
            helper.assertValueEqual(player.getHealth(), 19f, "it begins from the start again");
            session.seconds(player, 60);
            helper.assertTrue(player.getHealth() < 19, "with ON, both can harm");
        }
        helper.succeed();
    }

    /** Get cold first, and then warm up outdoors while it is still going on. */
    @GameTest(templateNamespace = HitzeMod.ID, template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void campfireInABlizzard(GameTestHelper helper) {
        for (String place : List.of("open", "roof", "no blizzard", "never cold")) {
            try (PlayerSession session = blizzard(helper, Biomes.SNOWY_PLAINS)) {
                ServerPlayer player = session.join();
                if (!place.equals("never cold")) {
                    session.seconds(player, 30);
                    session.assertStage(player, ExposureStage.NOTICEABLE, "without a fire");
                }
                session.set(session.at(5, 0, 8), Blocks.CAMPFIRE.defaultBlockState());
                if (place.equals("roof")) {
                    session.set(session.at(8, 5, 8), Blocks.GLASS.defaultBlockState());
                }
                if (place.equals("no blizzard")) {
                    session.run(null, "raureif event stop");
                    serverTick(session);
                    serverTick(session);
                }
                session.seconds(player, 60);
                session.assertExposure(player, 0, "at the fire, " + place);
                helper.assertValueEqual(
                        TestAdvancements.done(player).contains("hitze campfire"), place.equals("open"), "earned: " + place);
            }
        }
        // Next to another temperature mod, nobody gets cold in the way that counts here.
        try (PlayerSession session = blizzard(helper, Biomes.SNOWY_PLAINS)) {
            session.installOtherMods("cold_sweat");
            ServerPlayer player = session.join();
            session.seconds(player, 60);
            session.set(session.at(5, 0, 8), Blocks.CAMPFIRE.defaultBlockState());
            session.seconds(player, 60);
            helper.assertFalse(TestAdvancements.done(player).contains("hitze campfire"), "next to Cold Sweat");
        }
        helper.succeed();
    }

    /** Seconds until 100% in the tables of the README, or 0 for no limit. */
    private record Row(ResourceKey<Biome> biome, boolean night, boolean roof, String armour, int seconds) {}

    private static Row row(ResourceKey<Biome> biome, String place, String armour, int minutes, int seconds) {
        return new Row(biome, place.contains("night"), place.contains("roof"), armour, 60 * minutes + seconds);
    }

    /** "L" for leather, otherwise iron, and then one letter for each lining. */
    private static ItemStack[] armour(String name) {
        return name.startsWith("L")
                ? TestGear.set(TestGear.LEATHER, name.substring(1))
                : TestGear.set(TestGear.IRON, name);
    }

    private static void checkTable(PlayerSession session, ResourceKey<Biome> biome, List<Row> rows) {
        GameTestHelper helper = session.helper;
        ServerPlayer player = session.join();
        for (Row row : rows) {
            if (row.biome != biome) {
                continue;
            }
            session.level.setDayTime(row.night ? 18_000 : 6_000);
            session.set(
                    session.at(8, 20, 8),
                    row.roof ? Blocks.GLASS.defaultBlockState() : Blocks.AIR.defaultBlockState());
            session.expose(player, 0);
            player.setHealth(20);
            player.getFoodData().setFoodLevel(10); // too hungry to heal
            session.wear(player, armour(row.armour));
            int seconds = 0;
            int limit = row.seconds == 0 ? 600 : row.seconds + 10;
            while (Math.abs(ExposureApi.get().exposure(player)) < 100 && seconds < limit) {
                session.seconds(player, 1);
                seconds++;
            }
            if (row.seconds == 0) {
                session.assertExposure(player, 0, "of " + row);
            } else {
                helper.assertTrue(Math.abs(seconds - row.seconds) <= 1, row + ": " + seconds);
                session.seconds(player, 8);
                helper.assertTrue(player.getHealth() <= 19, "gear is no protection from the damage: " + row);
            }
        }
    }

    private static final List<ResourceKey<Biome>> PLACES =
            List.of(Biomes.PLAINS, Biomes.TAIGA, Biomes.SNOWY_PLAINS, Biomes.FROZEN_PEAKS, Biomes.DESERT);

    /** Gear replaces the fire, but not the house. */
    @GameTest(templateNamespace = HitzeMod.ID, template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void gearInABlizzard(GameTestHelper helper) {
        List<Row> rows = List.of(
                row(Biomes.PLAINS, "day", "", 2, 47), row(Biomes.PLAINS, "day", "w", 3, 43),
                row(Biomes.PLAINS, "day", "ww", 5, 34), row(Biomes.PLAINS, "day", "wwww", 0, 0),
                row(Biomes.PLAINS, "day", "L", 4, 10), row(Biomes.PLAINS, "day", "wwcc", 4, 10),
                row(Biomes.PLAINS, "night", "wwww", 5, 34), row(Biomes.PLAINS, "night", "Lwwww", 16, 40),
                row(Biomes.PLAINS, "night, roof", "", 22, 14), row(Biomes.PLAINS, "night, roof", "w", 0, 0),
                row(Biomes.TAIGA, "day", "wwww", 3, 2), row(Biomes.TAIGA, "night", "wwww", 1, 58),
                row(Biomes.TAIGA, "day", "Lwwww", 4, 46), row(Biomes.TAIGA, "night", "Lwwww", 2, 34),
                row(Biomes.TAIGA, "day, roof", "ww", 0, 0), row(Biomes.TAIGA, "night, roof", "ww", 33, 20),
                row(Biomes.TAIGA, "night, roof", "L", 11, 7), row(Biomes.TAIGA, "night, roof", "wwww", 0, 0),
                row(Biomes.SNOWY_PLAINS, "day", "wwww", 2, 5), row(Biomes.SNOWY_PLAINS, "night", "wwww", 1, 31),
                row(Biomes.SNOWY_PLAINS, "day", "Lwwww", 2, 47), row(Biomes.SNOWY_PLAINS, "night", "Lwwww", 1, 52),
                row(Biomes.SNOWY_PLAINS, "night, roof", "ww", 9, 32),
                row(Biomes.SNOWY_PLAINS, "night, roof", "wwww", 0, 0),
                row(Biomes.FROZEN_PEAKS, "day", "wwww", 1, 7), row(Biomes.FROZEN_PEAKS, "night", "Lwwww", 1, 3),
                row(Biomes.FROZEN_PEAKS, "day, roof", "wwww", 22, 14),
                row(Biomes.FROZEN_PEAKS, "night, roof", "wwww", 7, 25),
                row(Biomes.FROZEN_PEAKS, "day, roof", "Lwwww", 0, 0),
                row(Biomes.DESERT, "day", "", 0, 0), row(Biomes.DESERT, "night", "cccc", 0, 0));
        for (ResourceKey<Biome> biome : PLACES) {
            try (PlayerSession session = blizzard(helper, biome)) {
                checkTable(session, biome, rows);
            }
        }
        helper.succeed();
    }

    @GameTest(templateNamespace = HitzeMod.ID, template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void gearInAHeatwave(GameTestHelper helper) {
        List<Row> rows = List.of(
                row(Biomes.PLAINS, "day", "", 8, 20), row(Biomes.PLAINS, "day", "c", 33, 20),
                row(Biomes.PLAINS, "day", "cc", 0, 0), row(Biomes.PLAINS, "day", "wwcc", 0, 0),
                row(Biomes.PLAINS, "day", "wwww", 4, 10), row(Biomes.PLAINS, "day", "L", 8, 20),
                row(Biomes.DESERT, "day", "c", 1, 20), row(Biomes.DESERT, "day", "cc", 1, 31),
                row(Biomes.DESERT, "day", "cccc", 2, 5), row(Biomes.DESERT, "night", "cccc", 3, 20),
                row(Biomes.DESERT, "day, roof", "", 6, 4), row(Biomes.DESERT, "day, roof", "c", 13, 20),
                row(Biomes.DESERT, "day, roof", "cc", 0, 0), row(Biomes.DESERT, "night, roof", "c", 0, 0),
                row(Biomes.TAIGA, "day", "cccc", 0, 0), row(Biomes.TAIGA, "day", "wwww", 0, 0));
        for (ResourceKey<Biome> biome : PLACES) {
            try (PlayerSession session = heatwave(helper, biome)) {
                checkTable(session, biome, rows);
            }
        }
        helper.succeed();
    }

    /** All in one place, and all for every player. */
    @GameTest(templateNamespace = HitzeMod.ID, template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void commandsOfAllModsWork(GameTestHelper helper) {
        try (PlayerSession session = new PlayerSession(helper)) {
            ServerPlayer player = session.join();
            for (String command : List.of("growth", "water", "warmth")) {
                List<Component> answer = session.run(player, "raureif " + command);
                helper.assertTrue(
                        !answer.isEmpty()
                                && answer.getFirst().getContents() instanceof TranslatableContents text
                                && text.getKey().contains("." + command + "."),
                        command + " answers " + answer);
            }
            helper.assertTrue(
                    Set.of("growth", "water", "warmth")
                            .stream()
                            .allMatch(name -> session.server
                                    .getCommands()
                                    .getDispatcher()
                                    .getRoot()
                                    .getChild("raureif")
                                    .getChild(name)
                                    .canUse(player.createCommandSourceStack())),
                    "commands for every player");
        }
        helper.succeed();
    }
}
