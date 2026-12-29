package io.github.astraljaeger.raureif.hitze.platform;

import io.github.astraljaeger.raureif.hitze.api.ExposureApi;
import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Animal;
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
