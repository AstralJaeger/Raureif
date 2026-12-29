package io.github.astraljaeger.raureif.hitze.platform;

import io.github.astraljaeger.raureif.hitze.api.ExposureApi;
import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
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
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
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

    // The heatwave of Wetter is the first weather that costs health.

    private static final ResourceLocation HEATWAVE = ResourceLocation.fromNamespaceAndPath("raureif_wetter", "heatwave");

    /** The middle of summer at noon, with 24 °C in plains and 48 °C in a desert, and 12 more in the heatwave. */
    private static PlayerSession heatwave(GameTestHelper helper, ResourceKey<Biome> biome) {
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
        session.run(null, "raureif season set summer 19");
        session.level.setDayTime(6_000);
        TestClimate.fix(null);
        session.run(null, "raureif event start heatwave");
        serverTick(session);
        helper.assertTrue(isHeatwave(session), "the heatwave must be active");
        helper.assertValueEqual(
                ClimateApi.get().dangerousOffset(session.level, center), 12f, "degrees that are dangerous");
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

    private static boolean isHeatwave(PlayerSession session) {
        return ClimateApi.get().conditions(session.level).contains(HEATWAVE);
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
                    while (isHeatwave(session)) {
                        serverTick(session);
                        helper.assertTrue(++ticks <= 36_000, "must end within a day and a half");
                    }
                    helper.assertTrue(ticks > 20_000, "must last a day: " + ticks);
                }
                helper.assertFalse(isHeatwave(session), "over");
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
        try (PlayerSession session = heatwave(helper, Biomes.DESERT)) {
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
