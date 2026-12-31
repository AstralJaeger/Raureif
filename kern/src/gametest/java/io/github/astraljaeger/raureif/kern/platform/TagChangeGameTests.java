package io.github.astraljaeger.raureif.kern.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Kern remembers what tags say. After {@code /reload}, only the new ones may count. */
@GameTestHolder(KernMod.ID)
@PrefixGameTestTemplate(false)
public final class TagChangeGameTests {
    private static final String TEMPLATE = "empty";
    private static final String BATCH = "tag_changes";
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    private TagChangeGameTests() {}

    /** As the game does it in a reload. */
    private static <T> void reload(ServerLevel level, Holder<T> holder, List<TagKey<T>> tags) {
        try {
            Method bind = Holder.Reference.class.getDeclaredMethod("bindTags", Collection.class);
            bind.setAccessible(true);
            bind.invoke(holder, tags);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
        // As if a client had got them, because NeoForge can only go through the other kind in a real reload.
        NeoForge.EVENT_BUS.post(new TagsUpdatedEvent(level.registryAccess(), true, true));
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void heatSourcesFollowTheirTag(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(BlockPos.ZERO).above(60);
        BlockState before = level.getBlockState(pos);
        Holder<Block> magma = Blocks.MAGMA_BLOCK.defaultBlockState().getBlockHolder();
        List<TagKey<Block>> tags = magma.tags().toList();
        try {
            level.setBlock(pos, Blocks.MAGMA_BLOCK.defaultBlockState(), FLAGS);
            for (int i = 0; i < 2; i++) {
                helper.assertTrue(ClimateApi.get().hasHeatSourceNearby(level, pos.east(2), 3), "magma with its tag");
                reload(level, magma, tags.stream().filter(tag -> !tag.equals(HeatSources.TAG)).toList());
                helper.assertFalse(ClimateApi.get().hasHeatSourceNearby(level, pos.east(2), 3), "magma without its tag");
                reload(level, magma, tags);
            }
        } finally {
            reload(level, magma, tags);
            level.setBlock(pos, before, FLAGS);
        }
        helper.succeed();
    }

    /** As the wiki describes it for packs: with its type in the tag, a dimension gets the calendar, winters and cold nights. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void packsCanGiveADimensionSeasons(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerLevel nether = level.getServer().getLevel(ServerLevel.NETHER);
        BlockPos pos = helper.absolutePos(BlockPos.ZERO).atY(64);
        nether.getChunkAt(pos);
        var type = nether.dimensionTypeRegistration();
        var tags = type.tags().toList();
        ClimateApi climate = ClimateApi.get();
        long now = climate.calendarTime(nether);
        long halfAYear = 2L * climate.season(level).seasonLength() * 24_000;
        try {
            helper.assertValueEqual(
                    climate.usualDayTemperature(nether, pos, now),
                    climate.usualDayTemperature(nether, pos, now + halfAYear / 2),
                    "the same all year without the tag");
            var more = new ArrayList<>(tags);
            more.add(KernMod.HAS_SEASONS);
            reload(level, type, more);
            helper.assertTrue(climate.hasSeasons(nether), "seasons with the tag");
            float coldest = Float.MAX_VALUE;
            float hottest = -Float.MAX_VALUE;
            for (long time = now; time < now + 2 * halfAYear; time += 24_000) {
                float celsius = climate.usualDayTemperature(nether, pos, time);
                coldest = Math.min(coldest, celsius);
                hottest = Math.max(hottest, celsius);
            }
            helper.assertTrue(Math.abs(hottest - coldest - 26) < 1, "between winter and summer: " + coldest + ", " + hottest);
        } finally {
            reload(level, type, tags);
        }
        helper.assertFalse(climate.hasSeasons(nether), "no seasons after the test");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void seasonsFollowTheirTag(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerLevel nether = level.getServer().getLevel(ServerLevel.NETHER);
        var type = level.dimensionTypeRegistration();
        var tags = type.tags().toList();
        try {
            for (int i = 0; i < 2; i++) {
                helper.assertTrue(ClimateApi.get().hasSeasons(level), "the Overworld with its tag");
                helper.assertFalse(ClimateApi.get().hasSeasons(nether), "the Nether, asked right after it");
                helper.assertTrue(ClimateApi.get().hasSeasons(level), "the Overworld, asked right after the Nether");
                reload(level, type, tags.stream().filter(tag -> !tag.equals(KernMod.HAS_SEASONS)).toList());
                helper.assertFalse(ClimateApi.get().hasSeasons(level), "the Overworld without its tag");
                reload(level, type, tags);
            }
        } finally {
            reload(level, type, tags);
        }
        helper.succeed();
    }
}
