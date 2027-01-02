package io.github.astraljaeger.raureif.hitze.platform;

import com.google.gson.JsonParser;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import io.github.astraljaeger.raureif.hitze.api.ComfortRange;
import io.github.astraljaeger.raureif.hitze.domain.AnimalAge;
import io.github.astraljaeger.raureif.hitze.domain.PlayerExposure;
import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.api.ClimateSource;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.Bee;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.conditions.ConditionalOps;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.registries.datamaps.DataMapFile;

/** Animals grow up and breed again sooner in comfort, and are exactly as in the normal game otherwise. */
@GameTestHolder(HitzeMod.ID)
@PrefixGameTestTemplate(false)
public final class AnimalGameTests {
    private static final String TEMPLATE = "empty";
    private static final String BATCH = "animals";
    private static final int INTERVAL = AnimalAge.INTERVAL;

    /** What a comfortable animal gets with the default speed, in addition to its usual ticks. */
    private static final int EXTRA = 400;

    private static final int BABY = -24_000;
    private static final int WAITING = 6_000;
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private static final BlockState GLASS = Blocks.GLASS.defaultBlockState();
    private static final BlockState CAMPFIRE = Blocks.CAMPFIRE.defaultBlockState();

    private AnimalGameTests() {}

    /** At noon, with the bonus switched on, and a roof above the place where the animals are. */
    private static PlayerSession barn(GameTestHelper helper, float celsius) {
        PlayerSession session = new PlayerSession(helper);
        session.override(HitzeConfig.ANIMALS, true);
        long dayTime = session.level.getDayTime();
        session.later(() -> session.level.setDayTime(dayTime));
        session.level.setDayTime(6_000);
        TestClimate.fix(celsius);
        roof(session, GLASS);
        return session;
    }

    private static void roof(PlayerSession session, BlockState state) {
        session.set(session.at(8, 20, 8), state);
    }

    private static void heat(PlayerSession session, BlockState state) {
        session.set(session.at(4, 0, 8), state);
    }

    /** It does not move, but everything else about it is real. It is not part of the world. */
    private static <T extends Mob> T create(ServerLevel level, EntityType<T> type, BlockPos pos) {
        T animal = type.create(level);
        animal.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        animal.setNoGravity(true);
        animal.setNoAi(true);
        return animal;
    }

    private static <T extends Mob> T create(PlayerSession session, EntityType<T> type) {
        return create(session.level, type, session.at(8, 0, 8));
    }

    /** What the server does with it in each tick. */
    private static void ticks(Entity entity, int count) {
        for (int i = 0; i < count; i++) {
            ((ServerLevel) entity.level()).tickNonPassenger(entity);
        }
    }

    /** The next tick is one in which Hitze looks at the animal. */
    private static void beforeALook(Entity entity) {
        entity.tickCount = 10 * INTERVAL - entity.getId() % INTERVAL - 1;
    }

    /** For a baby and for an adult that has to wait. */
    private static void assertExtra(AgeableMob animal, int extra, String name) {
        for (int age : new int[] {BABY, WAITING}) {
            animal.setAge(age);
            ticks(animal, INTERVAL);
            int moved = Math.abs(age) - Math.abs(animal.getAge());
            if (moved != INTERVAL + extra || Integer.signum(animal.getAge()) != Integer.signum(age)) {
                throw new AssertionError(name + ", from " + age + ": moved by " + moved);
            }
        }
    }

    /** In every single tick. */
    private static void assertVanilla(AgeableMob animal, String name) {
        for (int age : new int[] {BABY, WAITING, 0}) {
            animal.setAge(age);
            for (int tick = 1; tick <= INTERVAL; tick++) {
                ticks(animal, 1);
                int expected = age - tick * Integer.signum(age);
                if (animal.getAge() != expected) {
                    throw new AssertionError(name + ", from " + age + ": " + animal.getAge() + " in tick " + tick);
                }
            }
        }
    }

    /** All kinds of the game, each in its own comfort. Villagers, traders and bees are left out. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void allAnimalsGrowSooner(GameTestHelper helper) {
        try (PlayerSession session = barn(helper, 15f)) {
            session.rule(GameRules.RULE_DOMOBLOOT, false); // no scutes
            int animals = 0;
            for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
                if (!BuiltInRegistries.ENTITY_TYPE.getKey(type).getNamespace().equals("minecraft")
                        || !(type.create(session.level) instanceof AgeableMob)) {
                    continue;
                }
                @SuppressWarnings("unchecked")
                AgeableMob animal = create(session, (EntityType<? extends AgeableMob>) type);
                ComfortRange range = AnimalClimate.range(type);
                // A roof brings it halfway to 15.
                TestClimate.fix(range.coldest() + range.hottest() - 15);
                float health = animal.getHealth();
                if (animal instanceof Animal && !(animal instanceof Bee)) {
                    animals++;
                    assertExtra(animal, EXTRA, type + " in comfort");
                    roof(session, AIR);
                    assertVanilla(animal, type + " under the open sky");
                    roof(session, GLASS);
                } else {
                    assertVanilla(animal, type + ", which is left out");
                }
                helper.assertValueEqual(animal.getHealth(), health, "health of " + type);
                helper.assertTrue(animal.getActiveEffects().isEmpty(), "potion effects of " + type);
            }
            helper.assertTrue(animals >= 28, "kinds of animals: " + animals);
        }
        helper.succeed();
    }

    /** Never worse than in the normal game, whatever the weather is like. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void withoutComfortNothingChanges(GameTestHelper helper) {
        for (float celsius : new float[] {-100, -8, 4.9f, 35.1f, 60, 200}) {
            try (PlayerSession session = barn(helper, celsius)) {
                Animal cow = create(session, EntityType.COW);
                assertVanilla(cow, "at " + celsius);
                session.setDanger(celsius < 15 ? -50 : 50);
                assertVanilla(cow, "in dangerous weather at " + celsius);
                helper.assertValueEqual(cow.getHealth(), cow.getMaxHealth(), "health at " + celsius);
            }
        }
        for (String reason : List.of("setting", "speed", "raureif")) {
            try (PlayerSession session = barn(helper, 15f)) {
                Animal cow = create(session, EntityType.COW);
                assertExtra(cow, EXTRA, "before");
                ServerPlayer player = session.join();
                session.packets(player);
                switch (reason) {
                    case "setting" -> session.override(HitzeConfig.ANIMALS, false);
                    case "speed" -> session.override(HitzeConfig.ANIMAL_SPEED, 1.0);
                    default -> session.switchRaureifOff();
                }
                assertVanilla(cow, "switched off by " + reason);
                helper.assertValueEqual(particles(session, player), 0, "particles, switched off by " + reason);
            }
        }
        // Players and animals do not depend on each other.
        try (PlayerSession session = barn(helper, 15f)) {
            session.override(HitzeConfig.MODE, HitzeConfig.Mode.OFF);
            assertExtra(create(session, EntityType.COW), EXTRA, "while players feel nothing");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void speedFollowsTheSetting(GameTestHelper helper) {
        try (PlayerSession session = barn(helper, 15f)) {
            Animal cow = create(session, EntityType.COW);
            Map.of(1.1, 80, 1.25, 200, 2.0, 800, 4.0, 2_400).forEach((speed, extra) -> {
                session.override(HitzeConfig.ANIMAL_SPEED, speed);
                assertExtra(cow, extra, "speed " + speed);
            });
            // Half a tick for each look.
            session.override(HitzeConfig.ANIMAL_SPEED, 1.000625);
            cow.setAge(BABY);
            ticks(cow, 10 * INTERVAL);
            helper.assertValueEqual(cow.getAge(), BABY + 10 * INTERVAL + 5, "age after 10 looks with half a tick each");
        }
        helper.succeed();
    }

    /** Everything that the game does at this moment happens exactly once, also if the bonus is what brings it there. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void growingUpIsComplete(GameTestHelper helper) {
        try (PlayerSession session = barn(helper, 15f)) {
            session.rule(GameRules.RULE_DOMOBLOOT, true);
            AABB around = new AABB(session.at(8, 0, 8)).inflate(10);
            session.later(() -> session.level.getEntitiesOfClass(ItemEntity.class, around).forEach(Entity::discard));
            for (int left : new int[] {1, 2, 3, 200, 399, 400, 401, 402, 403, 1_000}) {
                Animal turtle = create(session, EntityType.TURTLE);
                Animal goat = create(session, EntityType.GOAT);
                Animal cow = create(session, EntityType.COW);
                float adult = cow.getBbHeight();
                for (Animal animal : List.of(turtle, goat, cow)) {
                    // Comfortable for the goat too.
                    TestClimate.fix(animal == goat ? 5f : 15f);
                    animal.setAge(-left);
                    helper.assertTrue(animal.isBaby(), "the test needs a baby");
                    beforeALook(animal);
                    ticks(animal, 1);
                    int expected = -Math.max(0, left - 1 - EXTRA);
                    helper.assertValueEqual(animal.getAge(), expected, animal + " from " + -left);
                    helper.assertValueEqual(animal.isBaby(), expected < 0, "baby, from " + -left);
                }
                boolean grown = left <= 1 + EXTRA;
                // Set together with the data for clients.
                helper.assertValueEqual(cow.getBbHeight() == adult, grown, "size of an adult, from " + -left);
                helper.assertValueEqual(
                        goat.getAttributeBaseValue(Attributes.ATTACK_DAMAGE), grown ? 2.0 : 1.0, "strength of a goat");
                List<ItemEntity> scutes = session.level.getEntitiesOfClass(
                        ItemEntity.class, around, item -> item.getItem().is(Items.TURTLE_SCUTE));
                helper.assertValueEqual(scutes.size(), grown ? 1 : 0, "scutes, from " + -left);
                ticks(turtle, 2 * INTERVAL);
                scutes = session.level.getEntitiesOfClass(ItemEntity.class, around);
                helper.assertValueEqual(scutes.size(), 1, "scutes later, from " + -left);
                helper.assertValueEqual(turtle.getAge(), 0, "age later, from " + -left);
                scutes.forEach(Entity::discard);

                // The other side: it can breed again, and must not become a baby.
                turtle.setAge(left);
                beforeALook(turtle);
                ticks(turtle, 1);
                helper.assertValueEqual(turtle.getAge(), Math.max(0, left - 1 - EXTRA), "from " + left);
                for (int tick = 0; tick < 2 * INTERVAL; tick++) {
                    ticks(turtle, 1);
                    helper.assertTrue(turtle.getAge() >= 0, "never a baby again, from " + left);
                }
                helper.assertValueEqual(turtle.getAge(), 0, "later, from " + left);
                helper.assertTrue(
                        session.level.getEntitiesOfClass(ItemEntity.class, around).isEmpty(), "scutes of an adult");
            }
        }
        helper.succeed();
    }

    /** Another counter of the game, which only feeding uses. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void forcedAgeStaysAsItIs(GameTestHelper helper) {
        try (PlayerSession session = barn(helper, 15f)) {
            Animal cow = create(session, EntityType.COW);
            CompoundTag saved = new CompoundTag();
            cow.addAdditionalSaveData(saved);
            saved.putInt("Age", -600);
            saved.putInt("ForcedAge", 1_234);
            cow.readAdditionalSaveData(saved);
            // This look brings it to 0, where the game would use the forced age after feeding.
            cow.setAge(-300);
            beforeALook(cow);
            ticks(cow, 1);
            helper.assertValueEqual(cow.getAge(), 0, "age");
            CompoundTag after = new CompoundTag();
            cow.addAdditionalSaveData(after);
            helper.assertValueEqual(after.getInt("ForcedAge"), 1_234, "forced age");
            saved.putInt("Age", 0);
            helper.assertValueEqual(after.getAllKeys(), saved.getAllKeys(), "saved values");
            helper.assertFalse(cow.saveWithoutId(new CompoundTag()).toString().contains("raureif"), "own saved data");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void passengersCountToo(GameTestHelper helper) {
        try (PlayerSession session = barn(helper, 15f)) {
            Entity boat = EntityType.BOAT.create(session.level);
            BlockPos pos = session.at(8, 0, 8);
            boat.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
            Animal cow = create(session, EntityType.COW);
            helper.assertTrue(cow.startRiding(boat, true), "the test needs a passenger");
            cow.setAge(BABY);
            for (int tick = 0; tick < INTERVAL; tick++) {
                cow.tickCount++;
                cow.rideTick();
            }
            helper.assertValueEqual(cow.getAge(), BABY + INTERVAL + EXTRA, "age of a passenger");
            cow.stopRiding();
        }
        helper.succeed();
    }

    /** The places of the wiki, for all three groups. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void placesOfTheGroups(GameTestHelper helper) {
        ComfortRange cold = AnimalClimate.range(EntityType.GOAT);
        ComfortRange warm = AnimalClimate.range(EntityType.CAMEL);
        // Outside by day | ordinary, cold and warm animals below a roof | the same with a heat source
        Object[][] places = {
            {24f, "yes", "hot", "yes", "yes", "hot", "yes"}, // plains: summer, spring, winter
            {11f, "yes", "hot", "cold", "yes", "hot", "yes"},
            {-2f, "cold", "yes", "cold", "yes", "yes", "yes"},
            {48f, "hot", "hot", "yes", "hot", "hot", "yes"}, // desert
            {35f, "yes", "hot", "yes", "yes", "hot", "yes"},
            {22f, "yes", "hot", "yes", "yes", "hot", "yes"},
            {8f, "yes", "yes", "cold", "yes", "yes", "yes"}, // snowy plains
            {-5f, "cold", "yes", "cold", "yes", "yes", "yes"},
            {-18f, "cold", "yes", "cold", "yes", "yes", "yes"},
            {5f, "yes", "yes", "cold", "yes", "yes", "yes"}, // the limits
            {4.9f, "cold", "yes", "cold", "yes", "yes", "yes"},
            {35.1f, "hot", "hot", "yes", "hot", "hot", "yes"},
            {9f, "yes", "yes", "cold", "yes", "yes", "yes"},
            {9.1f, "yes", "hot", "cold", "yes", "hot", "yes"},
            {-45.1f, "cold", "cold", "cold", "yes", "yes", "yes"}, // a goat does not have to go close to the fire
        };
        Map<String, AnimalPlace> withRoof = Map.of(
                "yes", AnimalPlace.COMFORTABLE, "cold", AnimalPlace.NEEDS_HEAT, "hot", AnimalPlace.TOO_HOT);
        Map<String, AnimalPlace> withoutRoof = Map.of(
                "yes", AnimalPlace.NEEDS_ROOF, "cold", AnimalPlace.NEEDS_ROOF_AND_HEAT, "hot", AnimalPlace.TOO_HOT);
        try (PlayerSession session = barn(helper, 15f)) {
            Surroundings surroundings = Exposures.INSTANCE.surroundings();
            BlockPos pos = session.at(8, 0, 8);
            for (Object[] place : places) {
                TestClimate.fix((float) place[0]);
                for (int i = 0; i < 6; i++) {
                    heat(session, i < 3 ? AIR : CAMPFIRE);
                    ComfortRange range = List.of(AnimalClimate.ORDINARY, cold, warm).get(i % 3);
                    String name = place[0] + " outside, " + range + (i < 3 ? "" : ", heated");
                    for (BlockState roof : List.of(GLASS, AIR)) {
                        roof(session, roof);
                        AnimalPlace expected = (roof == GLASS ? withRoof : withoutRoof).get(place[i + 1]);
                        helper.assertValueEqual(surroundings.animalPlace(surroundings.at(session.level, pos), range), expected, name);
                        helper.assertValueEqual(
                                surroundings.isComfortable(surroundings.at(session.level, pos), range),
                                expected == AnimalPlace.COMFORTABLE,
                                "comfortable, " + name);
                    }
                }
            }
            // At night, players feel 4 degrees and animals still 10 by day.
            heat(session, AIR);
            roof(session, GLASS);
            session.level.setDayTime(18_000);
            TestClimate.fix(4f);
            helper.assertTrue(
                    surroundings.isComfortable(surroundings.at(session.level, pos), AnimalClimate.ORDINARY), "in a mild place at night");
            session.level.setDayTime(6_000);
            helper.assertFalse(
                    surroundings.isComfortable(surroundings.at(session.level, pos), AnimalClimate.ORDINARY), "in a colder place by day");

            // Trees are a roof too, and carpets are not. Deep down it is the same all year.
            TestClimate.fix(15f);
            for (Block roof : List.of(Blocks.OAK_LEAVES, Blocks.STONE_SLAB, Blocks.WHITE_CARPET)) {
                roof(session, roof.defaultBlockState());
                helper.assertValueEqual(
                        surroundings.isComfortable(surroundings.at(session.level, pos), AnimalClimate.ORDINARY),
                        roof != Blocks.WHITE_CARPET,
                        "below " + roof);
            }
            TestClimate.fix(-40f);
            roof(session, GLASS);
            BlockPos cellar = pos.atY(39);
            helper.assertTrue(surroundings.isComfortable(surroundings.at(session.level, cellar), AnimalClimate.ORDINARY), "in a cellar");
            helper.assertTrue(surroundings.isComfortable(surroundings.at(session.level, cellar), cold), "a goat in a cellar");
            helper.assertFalse(surroundings.isComfortable(surroundings.at(session.level, cellar.atY(40)), AnimalClimate.ORDINARY), "y 40");
        }
        helper.succeed();
    }

    /** As for heat, they need a roof too. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void devicesHelpAnimals(GameTestHelper helper) {
        try (PlayerSession session = barn(helper, 15f)) {
            Surroundings surroundings = Exposures.INSTANCE.surroundings();
            BlockPos pos = session.at(8, 0, 8);
            BlockPos device = session.at(8, 12, 8);
            session.later(() -> ClimateApi.get().setSources(session.level, device));
            ComfortRange lovesHeat = new ComfortRange(30, 45);
            Object[][] places = {
                {60f, ClimateSource.cold(12), AnimalPlace.COMFORTABLE, AnimalPlace.NEEDS_ROOF},
                {60f, ClimateSource.cold(11), AnimalPlace.TOO_HOT, AnimalPlace.TOO_HOT},
                {60f, ClimateSource.warm(12), AnimalPlace.TOO_HOT, AnimalPlace.TOO_HOT},
                {-20f, ClimateSource.warm(12), AnimalPlace.COMFORTABLE, AnimalPlace.NEEDS_ROOF},
                {-20f, ClimateSource.cold(12), AnimalPlace.NEEDS_HEAT, AnimalPlace.NEEDS_ROOF_AND_HEAT},
            };
            for (Object[] place : places) {
                TestClimate.fix((float) place[0]);
                ClimateSource source = (ClimateSource) place[1];
                ClimateApi.get().setSources(session.level, device, source);
                String name = place[0] + " °C, warm " + source.isWarm() + ", range " + source.range();
                roof(session, GLASS);
                helper.assertValueEqual(
                        surroundings.animalPlace(surroundings.at(session.level, pos), AnimalClimate.ORDINARY), place[2], name);
                roof(session, AIR);
                helper.assertValueEqual(
                        surroundings.animalPlace(surroundings.at(session.level, pos), AnimalClimate.ORDINARY),
                        place[3],
                        "without a roof, " + name);
            }
            roof(session, GLASS);
            TestClimate.fix(90f);
            ClimateApi.get().setSources(session.level, device, ClimateSource.cold(12));
            helper.assertTrue(
                    surroundings.isComfortable(surroundings.at(session.level, pos), lovesHeat), "never too cold for who loves the heat");
        }
        helper.succeed();
    }

    /** The Nether has a ceiling, but no roof that anybody has built. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void netherStaysAsItIs(GameTestHelper helper) {
        try (PlayerSession session = barn(helper, 15f)) {
            Surroundings surroundings = Exposures.INSTANCE.surroundings();
            ServerLevel nether = session.server.getLevel(Level.NETHER);
            nether.getChunk(0, 0);
            for (int y : new int[] {100, 20}) {
                BlockPos pos = new BlockPos(8, y, 8);
                helper.assertTrue(ClimateApi.get().isSheltered(nether, pos), "sheltered at y = " + y);
                for (EntityType<? extends Animal> type :
                        List.of(EntityType.HOGLIN, EntityType.STRIDER, EntityType.COW, EntityType.GOAT)) {
                    Animal animal = create(nether, type, pos);
                    animal.setInvulnerable(true); // it can be inside a wall or in lava
                    assertVanilla(animal, type + " in the Nether at y = " + y);
                    helper.assertValueEqual(
                            surroundings.animalPlace(surroundings.at(nether, pos), AnimalClimate.range(type)),
                            AnimalPlace.AS_USUAL,
                            type + " in the Nether");
                }
            }
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void neverLoadsAChunk(GameTestHelper helper) {
        try (PlayerSession session = barn(helper, 15f)) {
            BlockPos far = session.at(8, 0, 8).east(500_000);
            int x = SectionPos.blockToSectionCoord(far.getX());
            int z = SectionPos.blockToSectionCoord(far.getZ());
            Animal cow = create(session.level, EntityType.COW, far);
            cow.setAge(BABY);
            beforeALook(cow);
            Animals.INSTANCE.onTick(new EntityTickEvent.Post(tickedOnce(cow)));
            helper.assertValueEqual(cow.getAge(), BABY, "age in a chunk that is not loaded");
            helper.assertTrue(session.level.getChunkSource().getChunkNow(x, z) == null, "loaded a chunk");
        }
        helper.succeed();
    }

    private static Entity tickedOnce(Entity entity) {
        entity.tickCount++;
        return entity;
    }

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void animalsOfOtherMods(GameTestHelper helper) {
        try (PlayerSession session = barn(helper, 15f)) {
            helper.assertValueEqual(AnimalClimate.range(TestAnimals.UNKNOWN.get()), new ComfortRange(10, 25), "unknown");
            helper.assertValueEqual(AnimalClimate.range(TestAnimals.PICKY.get()), new ComfortRange(20, 21), "picky");
            helper.assertTrue(AnimalClimate.range(TestAnimals.EXEMPT.get()) == null, "exempt");
            assertExtra(create(session, TestAnimals.UNKNOWN.get()), EXTRA, "without an entry");
            Animal picky = create(session, TestAnimals.PICKY.get());
            assertVanilla(picky, "picky at 15");
            assertVanilla(create(session, TestAnimals.EXEMPT.get()), "exempt");
            assertVanilla(create(session, TestAnimals.BEE.get()), "a bee of another mod");
            TestClimate.fix(26f);
            assertExtra(picky, EXTRA, "picky at 20.5");

            // A mod that keeps a baby small by setting its age again and again.
            Animal small = create(session, EntityType.PIG);
            for (int tick = 0; tick < 3 * INTERVAL; tick++) {
                small.setAge(BABY);
                ticks(small, 1);
                helper.assertTrue(small.isBaby(), "must stay small");
            }
            small.setAge(Integer.MIN_VALUE);
            ticks(small, INTERVAL);
            helper.assertValueEqual(small.getAge(), Integer.MIN_VALUE + INTERVAL + EXTRA, "from the lowest age");
        }
        helper.succeed();
    }

    /** Exactly these kinds have an entry of ours. The datapack of the tests must not have replaced them. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void groupsOfTheGame(GameTestHelper helper) {
        Map<EntityType<?>, ComfortRange> expected = new LinkedHashMap<>();
        for (EntityType<?> type : List.of(EntityType.POLAR_BEAR, EntityType.GOAT, EntityType.FOX)) {
            expected.put(type, new ComfortRange(-15, 12));
        }
        for (EntityType<?> type :
                List.of(EntityType.CAMEL, EntityType.ARMADILLO, EntityType.STRIDER, EntityType.HOGLIN)) {
            expected.put(type, new ComfortRange(15, 40));
        }
        for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
            if (BuiltInRegistries.ENTITY_TYPE.getKey(type).getNamespace().equals("minecraft")) {
                helper.assertValueEqual(
                        AnimalClimate.range(type),
                        expected.getOrDefault(type, AnimalClimate.ORDINARY),
                        "range of " + type);
            }
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void dataMapReadsAllForms(GameTestHelper helper) {
        Map<String, AnimalClimate> entries = Map.of(
                "{}", new AnimalClimate(new ComfortRange(10, 25), false),
                "{\"comfortable\": [-15, 12.5]}", new AnimalClimate(new ComfortRange(-15, 12.5f), false),
                "{\"comfortable\": [20, 20]}", new AnimalClimate(new ComfortRange(20, 20), false),
                "{\"exempt\": true}", new AnimalClimate(new ComfortRange(10, 25), true));
        entries.forEach((json, expected) -> {
            AnimalClimate entry = parse(json).getOrThrow();
            helper.assertValueEqual(entry, expected, json);
            // Other mods can write data maps with code.
            helper.assertValueEqual(
                    AnimalClimate.CODEC
                            .encodeStart(JsonOps.INSTANCE, entry)
                            .flatMap(written -> AnimalClimate.CODEC.parse(JsonOps.INSTANCE, written))
                            .getOrThrow(),
                    expected,
                    json + ", written and read again");
        });
        helper.succeed();
    }

    /** With a message that says what is wrong. The game then logs it and skips the file. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void dataMapRejectsInvalidValues(GameTestHelper helper) {
        Map<String, String> invalid = new LinkedHashMap<>();
        invalid.put("1", "Not a JSON object");
        invalid.put("{\"comfortable\": 5}", "Not a json array: 5");
        invalid.put("{\"comfortable\": [5]}", "Two temperatures are needed: [5.0]");
        invalid.put("{\"comfortable\": [5, 6, 7]}", "Two temperatures are needed: [5.0, 6.0, 7.0]");
        invalid.put("{\"comfortable\": [40, 5]}", "The lower temperature must come first: [40.0, 5.0]");
        invalid.put("{\"comfortable\": [5, \"warm\"]}", "Not a number");
        invalid.put("{\"comfortable\": [null, 5]}", "Not a number");
        invalid.put("{\"comfortable\": [-1001, 5]}", "outside of range");
        invalid.put("{\"comfortable\": [5, NaN]}", "NaN");
        invalid.put("{\"exempt\": \"yes\"}", "Not a boolean");
        invalid.put("{\"comfortble\": [5, 40]}", "Unknown fields [comfortble]");
        invalid.forEach((json, message) -> {
            String error = parse(json).error().map(DataResult.Error::message).orElse("accepted");
            helper.assertTrue(error.contains(message), json + ": " + error);
            // The same in a file, in both forms that NeoForge knows.
            for (String entry : List.of(json, "{\"value\": " + json + ", \"replace\": true}")) {
                error = parseFile(helper, entry).error().map(DataResult.Error::message).orElse("accepted");
                helper.assertTrue(error.contains(message), "in a file, " + entry + ": " + error);
            }
        });
        for (String valid : List.of(
                "{\"comfortable\": [5, 40]}",
                "{\"value\": {\"comfortable\": [5, 40]}, \"replace\": true}",
                "{\"neoforge:conditions\": [{\"type\": \"neoforge:true\"}], \"comfortable\": [5, 40]}")) {
            var file = parseFile(helper, valid).getOrThrow();
            var entry = file.values().values().iterator().next().orElseThrow().carrier();
            helper.assertValueEqual(entry.value(), new AnimalClimate(new ComfortRange(5, 40), false), valid);
        }
        helper.succeed();
    }

    private static DataResult<AnimalClimate> parse(String json) {
        return AnimalClimate.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json));
    }

    /** As the game reads it. */
    private static DataResult<DataMapFile<AnimalClimate, EntityType<?>>> parseFile(GameTestHelper helper, String entry) {
        return DataMapFile.codec(Registries.ENTITY_TYPE, AnimalClimate.DATA_MAP)
                .parse(
                        new ConditionalOps<>(
                                helper.getLevel().registryAccess().createSerializationContext(JsonOps.INSTANCE),
                                ICondition.IContext.EMPTY),
                        JsonParser.parseString("{\"values\": {\"minecraft:cow\": " + entry + "}}"));
    }

    private static int particles(PlayerSession session, ServerPlayer player) {
        int packets = 0;
        for (Object message : session.packets(player)) {
            if (message instanceof ClientboundLevelParticlesPacket packet
                    && packet.getParticle().getType() == ParticleTypes.HAPPY_VILLAGER) {
                session.helper.assertTrue(packet.getCount() > 0 && packet.getCount() <= 4, "particles in a packet");
                packets++;
            }
        }
        return packets;
    }

    /** Once for each bonus, and only then. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void particlesShowTheBonus(GameTestHelper helper) {
        try (PlayerSession session = barn(helper, 15f)) {
            ServerPlayer near = session.join();
            ServerPlayer far = session.join();
            BlockPos pos = session.at(8, 0, 8);
            far.moveTo(pos.getX() + 34, pos.getY(), pos.getZ());
            Animal cow = create(session, EntityType.COW);
            session.packets(near);
            session.packets(far);
            for (int age : new int[] {BABY, WAITING}) {
                cow.setAge(age);
                ticks(cow, 3 * INTERVAL);
                helper.assertValueEqual(particles(session, near), 3, "from " + age);
            }
            cow.setAge(0);
            ticks(cow, 3 * INTERVAL);
            helper.assertValueEqual(particles(session, near), 0, "of an adult that does not wait");
            roof(session, AIR);
            cow.setAge(BABY);
            ticks(cow, 3 * INTERVAL);
            helper.assertValueEqual(particles(session, near), 0, "without a roof");
            roof(session, GLASS);
            // With 1.000625, every other look is worth nothing.
            session.override(HitzeConfig.ANIMAL_SPEED, 1.000625);
            ticks(cow, 4 * INTERVAL);
            helper.assertValueEqual(particles(session, near), 2, "with half a tick for each look");
            helper.assertValueEqual(particles(session, far), 0, "34 blocks away");
        }
        helper.succeed();
    }

    /** One line about ordinary animals after everything about the player, whatever the player feels. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void commandHasALineForAnimals(GameTestHelper helper) {
        try (PlayerSession session = barn(helper, 15f)) {
            ServerPlayer player = session.join();
            Map<AnimalPlace, Runnable> places = new LinkedHashMap<>();
            places.put(AnimalPlace.COMFORTABLE, () -> {});
            places.put(AnimalPlace.NEEDS_ROOF, () -> roof(session, AIR));
            places.put(AnimalPlace.NEEDS_ROOF_AND_HEAT, () -> TestClimate.fix(-10f));
            places.put(AnimalPlace.NEEDS_HEAT, () -> roof(session, GLASS));
            places.put(AnimalPlace.TOO_HOT, () -> TestClimate.fix(40f));
            places.forEach((place, change) -> {
                change.run();
                Component line = text("animals." + place.key());
                List<Component> answer = session.run(player, "raureif warmth");
                helper.assertValueEqual(answer.getLast(), line, "last line");
                helper.assertValueEqual(answer.size(), 4, "lines in " + answer);
                session.override(HitzeConfig.MODE, HitzeConfig.Mode.OFF);
                helper.assertValueEqual(
                        session.run(player, "raureif warmth"),
                        List.of(text("switched_off"), line),
                        "while players feel nothing");
                session.override(HitzeConfig.MODE, HitzeConfig.Mode.AUTO);
                player.setGameMode(GameType.CREATIVE);
                helper.assertValueEqual(
                        session.run(player, "raureif warmth"), List.of(text("game_mode"), line), "in Creative");
                player.setGameMode(GameType.SURVIVAL);
            });
            player.setData(ExposureData.TYPE, new PlayerExposure(0, 0));
            for (Runnable off : List.<Runnable>of(
                    () -> session.override(HitzeConfig.ANIMAL_SPEED, 1.0),
                    () -> session.override(HitzeConfig.ANIMALS, false))) {
                off.run();
                List<Component> answer = session.run(player, "raureif warmth");
                helper.assertValueEqual(answer.size(), 3, "lines without the bonus: " + answer);
            }
        }
        helper.succeed();
    }

    private static Component text(String key) {
        return Component.translatable("commands.raureif_hitze.warmth." + key);
    }

    /** Entity IDs spread the work, so a large barn does not need all its time in one tick. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void looksAreSpread(GameTestHelper helper) {
        try (PlayerSession session = barn(helper, 15f)) {
            List<Animal> cows = new ArrayList<>();
            for (int i = 0; i < INTERVAL; i++) {
                Animal cow = create(session, EntityType.COW);
                cow.setAge(BABY);
                cows.add(cow);
            }
            int looks = 0;
            for (int tick = 1; tick <= INTERVAL; tick++) {
                int now = 0;
                for (Animal cow : cows) {
                    int before = cow.getAge();
                    ticks(cow, 1);
                    now += cow.getAge() - before > 1 ? 1 : 0;
                }
                helper.assertTrue(now <= 4, "looks in one tick: " + now);
                looks += now;
            }
            helper.assertValueEqual(looks, INTERVAL, "looks in one interval");
        }
        helper.succeed();
    }
}
