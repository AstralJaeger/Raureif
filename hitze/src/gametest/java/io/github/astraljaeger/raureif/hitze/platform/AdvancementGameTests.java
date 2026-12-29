package io.github.astraljaeger.raureif.hitze.platform;

import com.mojang.authlib.GameProfile;
import io.github.astraljaeger.raureif.hitze.api.ExposureStage;
import io.github.astraljaeger.raureif.hitze.api.ExposureStageChangedEvent;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Advancements for linings, animals and a campfire in a blizzard. */
@GameTestHolder(HitzeMod.ID)
@PrefixGameTestTemplate(false)
public final class AdvancementGameTests {
    private static final String TEMPLATE = "empty";
    private static final String BATCH = "advancements";

    private AdvancementGameTests() {}

    private static final boolean HAS_WETTER = ModList.get().isLoaded("raureif_wetter");

    /** The campfire needs a blizzard, so it only exists together with Wetter. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void allAreInTheTab(GameTestHelper helper) {
        Set<String> names = new TreeSet<>(Set.of("hitze animals", "hitze linings"));
        if (HAS_WETTER) {
            names.add("hitze campfire");
        }
        TestAdvancements.assertShown(helper, HitzeMod.ID, names, names);
        helper.succeed();
    }

    private static Set<String> done(ServerPlayer player) {
        Set<String> done = TestAdvancements.done(player);
        done.removeIf(name -> !name.startsWith("hitze "));
        return done;
    }

    /** The datapack of the README: no tab, but recipes are still unlocked, and everything goes on. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void packCanRemoveTheTab(GameTestHelper helper) {
        try (PlayerSession session = new PlayerSession(helper)) {
            Path folder = ModList.get().getModFileById(HitzeMod.ID).getFile().findResource("gametest_no_tab");
            PathPackResources filter = new PathPackResources(
                    new PackLocationInfo("no_tab", Component.literal("No tab"), PackSource.WORLD, Optional.empty()),
                    folder);
            TestAdvancements.Loaded before = TestAdvancements.load(session.server);
            TestAdvancements.Loaded after = TestAdvancements.load(session.server, filter);
            helper.assertValueEqual(after.problems(), List.of(), "problems with the pack");
            helper.assertFalse(before.ours().isEmpty(), "the test needs advancements");
            helper.assertValueEqual(after.ours(), Set.of(), "advancements of Raureif");
            helper.assertValueEqual(
                    after.manager().getAllAdvancements().size(),
                    before.manager().getAllAdvancements().size() - before.ours().size(),
                    "all others, such as those for recipes");
            helper.assertTrue(
                    after.manager().get(ResourceLocation.fromNamespaceAndPath(HitzeMod.ID, "recipes/misc/warm_lining"))
                            != null,
                    "recipes are still unlocked");

            ServerPlayer player = session.join();
            player.getAdvancements().reload(after.manager());
            List<ExposureStage> stages = new ArrayList<>();
            session.listen(ExposureStageChangedEvent.class, event -> stages.add(event.getCurrent()));
            AdvancementHolder own = TestAdvancements.listen(player, "raureif_hitze:exposure", "{}");
            TestClimate.fix(-40f);
            session.seconds(player, 13);
            helper.assertValueEqual(stages, List.of(ExposureStage.NOTICEABLE), "events for mods");
            helper.assertTrue(TestAdvancements.isDone(player, own), "a pack can still use the trigger");
            session.wear(player, TestGear.set(TestGear.IRON, "wwww"));
            player.inventoryMenu.broadcastChanges();
            helper.assertValueEqual(done(player), Set.of(), "advancements without the tab");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void fourLinings(GameTestHelper helper) {
        for (String linings : List.of("", "w", "www", "wwcc", "wwwc", "wwww", "cccc")) {
            try (PlayerSession session = new PlayerSession(helper)) {
                ServerPlayer player = session.join();
                ItemStack[] set = TestGear.set(TestGear.IRON, linings);
                for (ItemStack armour : set) {
                    player.getInventory().add(armour.copy());
                }
                player.inventoryMenu.broadcastChanges();
                helper.assertValueEqual(done(player), Set.of(), "carried with " + linings);
                helper.assertFalse(isExampleDone(player, "warm_chest"), "example of the README, carried");
                session.wear(player, set);
                player.inventoryMenu.broadcastChanges();
                boolean all = linings.equals("wwww") || linings.equals("cccc");
                helper.assertValueEqual(
                        done(player), all ? Set.of("hitze linings") : Set.of(), "worn with " + linings);
                helper.assertValueEqual(
                        isExampleDone(player, "warm_chest"),
                        linings.length() > 1 && linings.charAt(1) == 'w',
                        "example of the README with " + linings);
            }
        }
        helper.succeed();
    }

    private static boolean isExampleDone(ServerPlayer player, String name) {
        return TestAdvancements.isDone(
                player,
                player.server.getAdvancements().get(ResourceLocation.fromNamespaceAndPath("yourpack", name)));
    }

    /** What is left out does not matter. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void conditionsOfExposure(GameTestHelper helper) {
        for (boolean hot : new boolean[] {false, true}) {
            for (boolean roof : new boolean[] {false, true}) {
                String name = (hot ? "hot" : "cold") + (roof ? " below a roof" : " outdoors");
                try (PlayerSession session = new PlayerSession(helper)) {
                    if (roof) {
                        session.set(session.at(8, 5, 8), Blocks.GLASS.defaultBlockState());
                    }
                    TestClimate.fix(hot ? 140f : -90f);
                    ServerPlayer player = session.join();
                    session.setDanger(hot ? 10 : -10);
                    Map<String, Boolean> cases = new LinkedHashMap<>();
                    cases.put("{}", true);
                    cases.put("{\"stage\": \"noticeable\"}", true);
                    cases.put("{\"stage\": \"strong\"}", false);
                    cases.put("{\"stage\": \"noticeable\", \"from\": \"comfortable\"}", true);
                    cases.put("{\"stage\": \"noticeable\", \"from\": \"strong\"}", false);
                    cases.put("{\"kind\": \"heat\"}", hot);
                    cases.put("{\"kind\": \"cold\"}", !hot);
                    cases.put("{\"condition\": \"raureif_hitze:gametest_danger\"}", true);
                    cases.put("{\"condition\": \"yourmod:unknown\"}", false);
                    cases.put("{\"sheltered\": true}", roof);
                    cases.put("{\"sheltered\": false}", !roof);
                    cases.put("{\"near_heat_source\": true}", false);
                    cases.put("{\"near_heat_source\": false}", true);
                    Map<String, AdvancementHolder> advancements = new LinkedHashMap<>();
                    cases.keySet().forEach(conditions -> advancements.put(
                            conditions, TestAdvancements.listen(player, "raureif_hitze:exposure", conditions)));
                    session.expose(player, hot ? 24 : -24);
                    session.seconds(player, 1);
                    cases.forEach((conditions, expected) -> helper.assertValueEqual(
                            TestAdvancements.isDone(player, advancements.get(conditions)),
                            expected,
                            conditions + ", " + name));
                }
            }
        }
        helper.succeed();
    }

    /** A second can pass several stages. The last part is the example of the README. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void everyStageCounts(GameTestHelper helper) {
        try (PlayerSession session = new PlayerSession(helper)) {
            session.override(HitzeConfig.RATE, 10.0);
            TestClimate.fix(182f);
            ServerPlayer player = session.join();
            Map<String, AdvancementHolder> up = new LinkedHashMap<>();
            for (String stage : List.of("noticeable", "strong", "severe")) {
                up.put(stage, TestAdvancements.listen(player, "raureif_hitze:exposure", "{\"stage\": \"" + stage + "\"}"));
            }
            helper.assertFalse(isExampleDone(player, "heatstroke"), "example before");
            session.seconds(player, 1);
            session.assertStage(player, ExposureStage.SEVERE, "after a second");
            up.forEach((stage, advancement) ->
                    helper.assertTrue(TestAdvancements.isDone(player, advancement), "passed " + stage));
            helper.assertTrue(isExampleDone(player, "heatstroke"), "example of the README");
        }
        helper.succeed();
    }

    /** Whoever dies, or is switched to Creative, has not warmed up. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void onlyWarmthEndsTheCold(GameTestHelper helper) {
        List<Consumer<ServerPlayer>> ends = List.of(
                player -> player.hurt(player.damageSources().genericKill(), Float.MAX_VALUE),
                player -> player.setGameMode(GameType.CREATIVE),
                player -> HitzeConfig.MODE.set(HitzeConfig.Mode.OFF));
        for (Consumer<ServerPlayer> end : ends) {
            try (PlayerSession session = new PlayerSession(helper)) {
                session.later(session::removeItems);
                TestClimate.fix(-40f);
                ServerPlayer player = session.join();
                AdvancementHolder comfortable = TestAdvancements.listen(
                        player, "raureif_hitze:exposure", "{\"stage\": \"comfortable\"}");
                session.expose(player, -60);
                end.accept(player);
                session.seconds(player, 5);
                session.assertExposure(player, 0, "at the end");
                helper.assertFalse(TestAdvancements.isDone(player, comfortable), "ended by something else");
            }
        }
        try (PlayerSession session = new PlayerSession(helper)) {
            ServerPlayer player = session.join();
            AdvancementHolder comfortable =
                    TestAdvancements.listen(player, "raureif_hitze:exposure", "{\"stage\": \"comfortable\"}");
            session.expose(player, -30);
            session.seconds(player, 60);
            helper.assertTrue(TestAdvancements.isDone(player, comfortable), "warmed up");
        }
        helper.succeed();
    }

    private static Cow cow(PlayerSession session, BlockPos pos, ServerPlayer feeder) {
        Cow cow = EntityType.COW.create(session.level);
        cow.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        cow.setInLove(feeder);
        return cow;
    }

    private static void breed(PlayerSession session, Animal one, Animal other) {
        one.spawnChildFromBreeding(session.level, other);
        session.level
                .getEntitiesOfClass(Cow.class, one.getBoundingBox().inflate(5))
                .forEach(cow -> cow.discard());
    }

    /** It counts for the player who has fed them. The barn must suit both. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void comfortableAnimals(GameTestHelper helper) {
        for (boolean first : new boolean[] {false, true}) {
            for (boolean second : new boolean[] {false, true}) {
                String name = "comfortable: " + first + " and " + second;
                try (PlayerSession session = new PlayerSession(helper)) {
                    session.override(HitzeConfig.ANIMALS, true);
                    BlockPos one = session.at(6, 0, 8);
                    BlockPos other = session.at(7, 0, 8);
                    for (BlockPos pos : List.of(one, other)) {
                        if (pos == one ? first : second) {
                            session.set(pos.above(5), Blocks.GLASS.defaultBlockState());
                        }
                    }
                    ServerPlayer feeder = session.join();
                    ServerPlayer watcher = session.join();
                    AdvancementHolder any = TestAdvancements.listen(feeder, "raureif_hitze:animal_bred", "{}");
                    breed(session, cow(session, one, null), cow(session, other, null));
                    helper.assertFalse(TestAdvancements.isDone(feeder, any), "without a player");
                    FakePlayer machine = new FakePlayer(session.level, new GameProfile(UUID.randomUUID(), "machine"));
                    breed(session, cow(session, one, machine), cow(session, other, machine));
                    helper.assertFalse(TestAdvancements.isDone(feeder, any), "fed by a machine");
                    breed(session, cow(session, one, null), cow(session, other, feeder));
                    helper.assertTrue(TestAdvancements.isDone(feeder, any), "fed one of them");
                    helper.assertValueEqual(
                            done(feeder), first && second ? Set.of("hitze animals") : Set.of(), "of the feeder, " + name);
                    helper.assertValueEqual(
                            isExampleDone(feeder, "draughty_barn"), !(first && second), "example of the README, " + name);
                    helper.assertValueEqual(done(watcher), Set.of(), "of somebody else, " + name);
                    session.level
                            .getEntitiesOfClass(ExperienceOrb.class, feeder.getBoundingBox().inflate(20))
                            .forEach(orb -> orb.discard());
                }
            }
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void nothingCountsWhileSwitchedOff(GameTestHelper helper) {
        try (PlayerSession session = new PlayerSession(helper)) {
            session.override(HitzeConfig.ANIMALS, true);
            session.set(session.at(6, 5, 8), Blocks.GLASS.defaultBlockState());
            ServerPlayer player = session.join();
            AdvancementHolder bred = TestAdvancements.listen(player, "raureif_hitze:animal_bred", "{}");
            AdvancementHolder exposed = TestAdvancements.listen(player, "raureif_hitze:exposure", "{}");
            session.switchRaureifOff();
            BlockPos pos = session.at(6, 0, 8);
            breed(session, cow(session, pos, player), cow(session, pos, player));
            session.expose(player, -24);
            TestClimate.fix(-90f);
            session.seconds(player, 60);
            helper.assertFalse(TestAdvancements.isDone(player, bred), "bred while off");
            helper.assertFalse(TestAdvancements.isDone(player, exposed), "exposed while off");
            helper.assertValueEqual(done(player), Set.of(), "advancements while off");
            session.level
                    .getEntitiesOfClass(ExperienceOrb.class, player.getBoundingBox().inflate(20))
                    .forEach(orb -> orb.discard());
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void wrongConditionsAreRejected(GameTestHelper helper) {
        Map<String, String> exposure = new LinkedHashMap<>();
        exposure.put(
                "{\"stage\": \"frozen\"}",
                "Unknown name \"frozen\", only [comfortable, noticeable, strong, severe, harmful] exist");
        exposure.put("{\"kind\": \"warm\"}", "Unknown name \"warm\", only [heat, cold] exist");
        exposure.put("{\"condition\": \"Not an ID\"}", "Not a valid resource location");
        exposure.put(
                "{\"level\": 3}",
                "Unknown fields [level], only [player, stage, from, kind, condition, sheltered, near_heat_source] exist");
        TestAdvancements.assertRejected(helper, "raureif_hitze:exposure", exposure);
        TestAdvancements.assertRejected(
                helper,
                "raureif_hitze:animal_bred",
                Map.of("{\"cosy\": true}", "Unknown fields [cosy], only [player, comfortable] exist"));
        helper.succeed();
    }
}
