package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.wetter.domain.WeatherEvent;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cat;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Cats before and during a blizzard. Each test runs within one tick of the server, and lets the cats tick in a loop. */
@GameTestHolder(WetterMod.ID)
@PrefixGameTestTemplate(false)
public final class CatGameTests {
    private static final String TEMPLATE = "empty";
    private static final String BATCH = "cats";

    /** Longer than a cat waits between two looks, and than it walks. */
    private static final int A_WHILE = 500;

    /** Ticks without any cat that gets up. */
    private static final int QUIET = 40;

    private static final BlockState FIRE = Blocks.CAMPFIRE.defaultBlockState();

    private CatGameTests() {}

    /** A floor with a campfire below a small roof of glass. */
    private static EventSession room(GameTestHelper helper, BlockState fire, boolean roof) {
        EventSession session = new EventSession(helper);
        session.floor(0, Blocks.STONE.defaultBlockState());
        session.set(session.at(8, 1, 8), fire);
        for (BlockPos pos : BlockPos.betweenClosed(session.at(4, 5, 4), session.at(12, 5, 12))) {
            if (roof) {
                session.set(pos.immutable(), Blocks.GLASS.defaultBlockState());
            }
        }
        return session;
    }

    private static Cat cat(EventSession session, int x, int z, String name) {
        Cat cat = EntityType.CAT.create(session.level);
        cat.moveTo(session.at(x, 1, z).getBottomCenter());
        if (!name.isEmpty()) {
            cat.setCustomName(Component.literal(name));
        }
        session.later(cat::discard);
        session.level.addFreshEntity(cat);
        return cat;
    }

    private static void tick(EventSession session, int count, Cat... cats) {
        for (int i = 0; i < count; i++) {
            for (Cat cat : cats) {
                cat.tickCount++;
                cat.tick();
            }
        }
    }

    /**
     * They walk at random moments and push each other, so nobody knows how long it takes. A cat that has just been pushed out of its
     * place only gets up in the next tick, so all of them have to lie still for a moment.
     */
    private static void tickUntilAllLie(EventSession session, String what, Cat... cats) {
        int still = 0;
        for (int i = 0; i < 8 * A_WHILE; i++) {
            still = Stream.of(cats).allMatch(Cat::isLying) ? still + 1 : 0;
            if (still > QUIET) {
                return;
            }
            tick(session, 1, cats);
        }
        session.helper.fail("not all cats lie down: " + what);
    }

    private static double distance(EventSession session, Cat cat) {
        BlockPos fire = session.at(8, 1, 8);
        return Math.hypot(cat.getX() - fire.getX() - 0.5, cat.getZ() - fire.getZ() - 0.5);
    }

    private static void warn(EventSession session) {
        session.install(session.event(WeatherEvent.BLIZZARD, 1, 2_000));
        session.step(2);
    }

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void catsKnowItFirst(GameTestHelper helper) {
        try (EventSession session = room(helper, FIRE, true)) {
            Cat cat = cat(session, 2, 2, "");
            tick(session, A_WHILE, cat);
            helper.assertFalse(cat.isLying(), "nothing to fear yet");
            cat.moveTo(session.at(2, 1, 2).getBottomCenter());
            warn(session);
            tickUntilAllLie(session, "the warning is enough", cat);
            helper.assertTrue(distance(session, cat) < 4, "at the fire: " + distance(session, cat));
            session.step(EventSession.WARNING);
            tick(session, A_WHILE, cat);
            helper.assertTrue(cat.isLying(), "it stays during the blizzard");
            session.run("raureif event stop");
            session.step(1);
            tick(session, 20, cat);
            helper.assertFalse(cat.isLying(), "it gets up afterwards");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void onlyAWarmPlaceWillDo(GameTestHelper helper) {
        for (int i = 0; i < 4; i++) {
            try (EventSession session = room(helper, i == 0 ? FIRE.setValue(CampfireBlock.LIT, false) : FIRE, i != 1)) {
                Cat cat = cat(session, 2, 2, "");
                if (i == 2) {
                    cat.setTame(true, false);
                    cat.setOrderedToSit(true);
                } else if (i == 3) {
                    session.override(WetterConfig.CATS, false);
                }
                warn(session);
                tick(session, A_WHILE, cat);
                String what = new String[] {"a cold campfire", "no roof", "it was told to sit", "switched off"}[i];
                helper.assertFalse(cat.isLying(), what);
                helper.assertTrue(i != 2 || distance(session, cat) > 7, "it has not moved");
            }
        }
        helper.succeed();
    }

    /** The closest fire is behind a wall, and the other one goes out later. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void aFireBehindAWallIsNotTheOnlyOne(GameTestHelper helper) {
        try (EventSession session = room(helper, FIRE, true)) {
            BlockPos sealed = session.at(3, 1, 12);
            for (BlockPos pos : BlockPos.betweenClosed(sealed.offset(-2, 0, -2), sealed.offset(2, 3, 2))) {
                BlockPos offset = pos.subtract(sealed);
                boolean wall = Math.abs(offset.getX()) == 2 || Math.abs(offset.getZ()) == 2 || offset.getY() == 3;
                session.set(pos.immutable(), (wall ? Blocks.STONE : Blocks.AIR).defaultBlockState());
            }
            session.set(sealed, FIRE);
            Cat cat = cat(session, 3, 8, "");
            warn(session);
            tickUntilAllLie(session, "one fire is behind a wall", cat);
            helper.assertTrue(distance(session, cat) < 4, "at the fire that it can get to");
            session.set(session.at(8, 1, 8), FIRE.setValue(CampfireBlock.LIT, false));
            tick(session, 20, cat);
            helper.assertFalse(cat.isLying(), "the fire has gone out");
        }
        helper.succeed();
    }

    /** They look at the same time, and still none lies on another one. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void everyCatHasItsOwnPlace(GameTestHelper helper) {
        try (EventSession session = room(helper, FIRE, true)) {
            Cat[] cats = new Cat[5];
            for (int i = 0; i < cats.length; i++) {
                cats[i] = cat(session, 2 + 2 * i, 2, "");
            }
            warn(session);
            tickUntilAllLie(session, "five at one fire", cats);
            long places = Stream.of(cats).map(Cat::blockPosition).distinct().count();
            helper.assertValueEqual(places, 5L, "places");
        }
        helper.succeed();
    }

    /** Whoever comes first. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void twoCatsGetTheBestPlace(GameTestHelper helper) {
        try (EventSession session = room(helper, FIRE, true)) {
            Cat stranger = cat(session, 5, 8, "Garfield");
            warn(session);
            tickUntilAllLie(session, "the first one", stranger);
            Cat findus = cat(session, 2, 2, "Findus");
            Cat aristoteles = cat(session, 13, 13, "Aristoteles");
            tickUntilAllLie(session, "three at one fire", stranger, findus, aristoteles);
            for (Cat cat : new Cat[] {stranger, findus, aristoteles}) {
                helper.assertValueEqual(distance(session, cat) < 1.6, cat != stranger, cat.getName().getString() + " right beside it");
            }
            helper.assertFalse(findus.blockPosition().equals(aristoteles.blockPosition()), "not one on top of the other");
        }
        helper.succeed();
    }
}
