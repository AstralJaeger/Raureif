package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.wetter.domain.WeatherEvent;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** A whole year with each kind of weather event, with the real temperatures of plains. */
@GameTestHolder(WetterMod.ID)
@PrefixGameTestTemplate(false)
public final class EventYearGameTests {
    private static final int DURATION = 3_600;

    /** Ticks of an event between two turns of all columns. */
    private static final int STEP = 300;

    /** Only exists for a moment, while a piston moves something. */
    private static final Set<Block> LEFT_OUT = Set.of(Blocks.MOVING_PISTON);

    private record Planned(String season, int day, WeatherEvent type) {}

    private static final List<Planned> YEAR = List.of(
            new Planned("spring", 12, WeatherEvent.LATE_FROST),
            new Planned("spring", 25, WeatherEvent.HAIL),
            new Planned("summer", 8, WeatherEvent.THUNDERSTORM),
            new Planned("summer", 18, WeatherEvent.HEATWAVE),
            new Planned("summer", 30, WeatherEvent.HAIL),
            new Planned("fall", 18, WeatherEvent.EARLY_FROST),
            new Planned("fall", 28, WeatherEvent.THUNDERSTORM),
            new Planned("winter", 12, WeatherEvent.BLIZZARD),
            new Planned("winter", 24, WeatherEvent.BLIZZARD));

    private EventYearGameTests() {}

    /**
     * Every block of the game with data of its own, such as chests, furnaces and signs, under the open sky. Not one of them may
     * change, down to the content. Between them are crops, water and free ground, to see that the weather is really there.
     * Lightning is left out: it is that of the game, which can set fire to things.
     */
    @GameTest(template = "empty", batch = "event_year", skyAccess = true, timeoutTicks = 2_000)
    public static void noBlockEntityChanges(GameTestHelper helper) {
        try (EventSession session = new EventSession(helper)) {
            TestClimate.fix(null);
            session.setBiome(Biomes.PLAINS);
            session.floor(-2, Blocks.STONE.defaultBlockState());
            session.floor(-1, Blocks.STONE.defaultBlockState());
            // So that the snow is gone afterwards, on the ground and on top of the blocks.
            session.floor(0, Blocks.AIR.defaultBlockState());
            session.floor(1, Blocks.AIR.defaultBlockState());
            List<Block> blocks = BuiltInRegistries.BLOCK.stream()
                    .filter(block -> block instanceof EntityBlock && !LEFT_OUT.contains(block))
                    .filter(block -> block.builtInRegistryHolder().key().location().getNamespace().equals("minecraft"))
                    .toList();
            Map<BlockPos, BlockState> states = new LinkedHashMap<>();
            Map<BlockPos, CompoundTag> data = new LinkedHashMap<>();
            for (int i = 0; i < blocks.size(); i++) {
                BlockPos pos = session.at(i % 12, 0, i / 12);
                BlockState state = blocks.get(i).defaultBlockState();
                // A burning campfire would keep the water beside it from freezing.
                session.set(pos, state.hasProperty(CampfireBlock.LIT) ? state.setValue(CampfireBlock.LIT, false) : state);
                BlockEntity entity = session.level.getBlockEntity(pos);
                if (entity == null) {
                    continue;
                }
                if (entity instanceof Container container && container.canPlaceItem(0, new ItemStack(Items.COAL))) {
                    container.setItem(0, new ItemStack(Items.COAL, 7));
                }
                states.put(pos, session.level.getBlockState(pos));
                data.put(pos, entity.saveWithFullMetadata(session.level.registryAccess()));
            }
            helper.assertTrue(data.size() > 100 && blocks.size() <= 12 * 16, "blocks with data: " + data.size() + " of " + blocks.size());
            BlockPos wheat = session.at(13, 0, 4);
            BlockPos water = session.at(14, -1, 12); // not at the border, because it would flow away there
            BlockState ripe = Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, CropBlock.MAX_AGE);
            session.set(wheat.below(), Blocks.FARMLAND.defaultBlockState().setValue(FarmBlock.MOISTURE, FarmBlock.MAX_MOISTURE));
            session.set(wheat, ripe);
            session.set(water, Blocks.WATER.defaultBlockState());
            BlockPos free = session.at(14, 0, 8);
            session.set(free, Blocks.AIR.defaultBlockState());
            session.join(session.at(14, 0, 6));

            Set<WeatherEvent> seen = EnumSet.noneOf(WeatherEvent.class);
            boolean isWhite = false;
            boolean isFrozen = false;
            for (Planned planned : YEAR) {
                String when = " in the " + planned.type().id() + " of " + planned.season();
                session.setDate(planned.season(), planned.day());
                if (planned.type() == WeatherEvent.HAIL) {
                    session.level.setBlock(wheat, ripe, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                }
                session.begin(planned.type(), DURATION);
                for (int tick = 0; tick < DURATION; tick += STEP) {
                    session.step(STEP);
                    turns(session);
                }
                seen.add(planned.type());
                if (planned.type() == WeatherEvent.HAIL) {
                    helper.assertValueEqual(session.level.getBlockState(wheat).getValue(CropBlock.AGE), CropBlock.MAX_AGE - 1, "wheat" + when);
                }
                isWhite |= session.level.getBlockState(free).is(Blocks.SNOW);
                isFrozen |= session.level.getBlockState(water).is(Blocks.ICE);
                // Some calm days of the same season, in which snow and ice can melt again.
                for (int day = 0; day < 6; day++) {
                    session.setDate(planned.season(), planned.day() + day);
                    turns(session);
                }
                states.forEach((pos, state) -> {
                    helper.assertValueEqual(session.level.getBlockState(pos), state, "block" + when);
                    helper.assertValueEqual(
                            session.level.getBlockEntity(pos).saveWithFullMetadata(session.level.registryAccess()),
                            data.get(pos),
                            "data of " + state + when);
                });
            }
            helper.assertValueEqual(seen, EnumSet.allOf(WeatherEvent.class), "kinds of events in this year");
            helper.assertTrue(isWhite, "it never snowed on the free ground");
            helper.assertTrue(isFrozen, "the water never froze");
        }
        helper.succeed();
    }

    /** Several for each column, as in the time between two of them. */
    private static void turns(EventSession session) {
        for (int turn = 0; turn < 4; turn++) {
            for (int x = 0; x < 16; x++) {
                for (int z = 0; z < 16; z++) {
                    GroundTurn.onTurn(session.level, session.at(x, 0, z));
                }
            }
        }
    }
}
