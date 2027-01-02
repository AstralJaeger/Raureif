package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.wetter.domain.WeatherEvent;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import javax.imageio.ImageIO;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cat;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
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

    /** Ticks in which no cat moves. */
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
     * place only gets up in the next tick. So all of them have to lie in the same places for a moment, also in the last tick.
     */
    private static void tickUntilAllLie(EventSession session, String what, Cat... cats) {
        int still = 0;
        List<BlockPos> before = List.of();
        for (int i = 0; i < 8 * A_WHILE; i++) {
            List<BlockPos> places = Stream.of(cats).map(Cat::blockPosition).toList();
            still = Stream.of(cats).allMatch(Cat::isLying) && places.equals(before) ? still + 1 : 0;
            before = places;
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

    /** At first, only the fire behind the wall burns. The cat could lie right outside of that wall, but there it is not warm. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void aFireBehindAWallIsNotTheOnlyOne(GameTestHelper helper) {
        try (EventSession session = room(helper, FIRE, true)) {
            BlockPos sealed = session.at(3, 1, 12);
            for (BlockPos pos : BlockPos.betweenClosed(sealed.offset(-2, 0, -2), sealed.offset(2, 3, 2))) {
                BlockPos offset = pos.subtract(sealed);
                boolean wall = Math.abs(offset.getX()) == 2 || Math.abs(offset.getZ()) == 2 || offset.getY() == 3;
                Block block = !wall ? Blocks.AIR : offset.getY() == 1 ? Blocks.GLASS : Blocks.STONE; // with windows
                session.set(pos.immutable(), block.defaultBlockState());
            }
            session.set(sealed, FIRE);
            session.set(session.at(8, 1, 8), FIRE.setValue(CampfireBlock.LIT, false));
            Cat cat = cat(session, 7, 12, "");
            warn(session);
            tick(session, A_WHILE, cat);
            helper.assertFalse(cat.isLying(), "the only fire is behind a wall");
            cat.moveTo(session.at(3, 1, 8).getBottomCenter()); // it may stand on the logs
            session.set(session.at(8, 1, 8), FIRE);
            tickUntilAllLie(session, "one fire is behind a wall", cat);
            helper.assertTrue(distance(session, cat) < 4, "at the fire that it can get to");
            session.set(session.at(8, 1, 8), FIRE.setValue(CampfireBlock.LIT, false));
            tick(session, 20, cat);
            helper.assertFalse(cat.isLying(), "the fire has gone out");
        }
        helper.succeed();
    }

    /** Many fireplaces have a low edge, or glass in front of them. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void anEdgeAroundTheFireIsNoWall(GameTestHelper helper) {
        for (Block edge : new Block[] {Blocks.SPRUCE_TRAPDOOR, Blocks.GLASS, Blocks.BRICKS}) {
            try (EventSession session = room(helper, FIRE, true)) {
                for (Direction side : Direction.Plane.HORIZONTAL) {
                    BlockState state = edge.defaultBlockState();
                    session.set(
                            session.at(8, 1, 8).relative(side),
                            edge instanceof TrapDoorBlock
                                    ? state.setValue(TrapDoorBlock.FACING, side).setValue(TrapDoorBlock.OPEN, true)
                                    : state);
                }
                Cat cat = cat(session, 5, 8, "");
                warn(session);
                tickUntilAllLie(session, edge.getName().getString(), cat);
                helper.assertTrue(distance(session, cat) < 4, "at the fire");
            }
        }
        helper.succeed();
    }

    /** Another cat can push it there. Without a blizzard, a fire is as hot as ever. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void theFireDoesNotHurtThem(GameTestHelper helper) {
        for (BlockState fire : new BlockState[] {FIRE, Blocks.FIRE.defaultBlockState()}) {
            try (EventSession session = room(helper, fire, true)) {
                Cat cat = cat(session, 5, 8, "");
                warn(session);
                tickUntilAllLie(session, "before it is pushed", cat);
                float health = cat.getHealth();
                cat.moveTo(session.at(8, 1, 8).getBottomCenter());
                tickUntilAllLie(session, "after it was pushed into the fire", cat);
                helper.assertValueEqual(cat.getHealth(), health, "health at the fire");
                helper.assertFalse(cat.isOnFire(), "it does not burn");
                session.run("raureif event stop");
                session.step(1);
                tick(session, 2, cat);
                cat.moveTo(session.at(8, 1, 8).getBottomCenter());
                tick(session, 1, cat);
                helper.assertTrue(cat.getHealth() < health, "a fire on any other day");
            }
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
            Cat findus = cat(session, 2, 2, "_Findus");
            Cat aristoteles = cat(session, 13, 13, "Aristoteles");
            tickUntilAllLie(session, "three at one fire", stranger, findus, aristoteles);
            for (Cat cat : new Cat[] {stranger, findus, aristoteles}) {
                int blocks = cat.blockPosition().distManhattan(session.at(8, 1, 8)); // one that lies askew is closer than its place
                helper.assertValueEqual(blocks == 1, cat != stranger, cat.getName().getString() + " right beside it");
            }
            helper.assertFalse(findus.blockPosition().equals(aristoteles.blockPosition()), "not one on top of the other");
        }
        helper.succeed();
    }

    /** They lie above the coat of the game, so everything else has to be empty. */
    @GameTest(template = TEMPLATE)
    public static void realCatsHaveTheirMarks(GameTestHelper helper) throws IOException {
        for (var marks : Map.of("findus", Set.of("28 4"), "aristoteles", Set.of("8 6", "9 6")).entrySet()) {
            try (InputStream file = WetterMod.class.getResourceAsStream("/assets/raureif_wetter/textures/entity/cat/" + marks.getKey() + ".png")) {
                BufferedImage image = ImageIO.read(file);
                Set<String> found = new HashSet<>();
                for (int i = 0; i < image.getWidth() * image.getHeight(); i++) {
                    int x = i % image.getWidth();
                    int y = i / image.getWidth();
                    if (image.getRGB(x, y) >>> 24 != 0) {
                        found.add(x + " " + y);
                    }
                }
                helper.assertValueEqual(image.getWidth() + "x" + image.getHeight(), "64x32", "size for " + marks.getKey());
                helper.assertValueEqual(found, marks.getValue(), "pixels of " + marks.getKey());
            }
        }
        helper.succeed();
    }
}
