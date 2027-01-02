package io.github.astraljaeger.raureif.zeit.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.api.SeasonInfo;
import io.github.astraljaeger.raureif.zeit.api.BlockAgedEvent;
import io.github.astraljaeger.raureif.zeit.api.BlockAgingEvent;
import io.github.astraljaeger.raureif.zeit.domain.Exposure;
import io.github.astraljaeger.raureif.zeit.domain.Fate;
import io.github.astraljaeger.raureif.zeit.domain.MarkedCube;
import io.github.astraljaeger.raureif.zeit.domain.Weathering;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.advancements.critereon.PlayerTrigger;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForge;
import org.jetbrains.annotations.Nullable;

/** Which blocks age, when, and how they change. */
final class AgingRules {
    static final AgingRules INSTANCE = new AgingRules(ClimateApi.get());

    /** Blocks that keep the stones beside them damp. Water always does. */
    static final TagKey<Block> DAMP = tag("damp");

    /** Nothing ages that touches one of these, such as a piston. Lava always counts. */
    static final TagKey<Block> KEEPS_NEW = tag("keeps_new");

    /** Machines that keep nothing new, because they are not built from the blocks around them. */
    static final TagKey<Block> HARMLESS_MACHINES = tag("harmless_machines");

    /** For players who are close when a block ages by itself. */
    static final PlayerTrigger BLOCK_AGED = new PlayerTrigger();

    /** Below, everything is a cave or a cellar. */
    static final int LOWEST = 40;

    /** Without updates for the blocks around, as for snow. So no observer or piston reacts, and no sand falls. */
    static final int QUIETLY = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    /** Each block has its turn about once in this time, because one of 4096 in its section has one every second. */
    static final double HOURS_PER_TURN = 4_096.0 / 3_600;

    private static final Predicate<BlockState> CAN_AGE = state -> AgingBlocks.forms(state.getBlock()) != null;

    private static final int NEAR = 16;

    /** Dates in a year that count for an average. Many, because the time in which frost comes and goes is short. */
    private static final int DATES = 240;

    /**
     * Dates that are enough to find out whether something ever happens. The coldest and the hottest day are among them, and
     * between two of them the temperature changes by less than between day and night. So no time of changing frost is missed.
     */
    private static final int FEW_DATES = 16;

    /** With the weather of Wetter, it rains about a quarter of the time, but less in the warm seasons, when moss grows. */
    private static final double SHARE_OF_RAIN = 0.2;

    /** Immersive Weathering, which lets the same blocks age by its own rules. */
    private static final String OTHER_MOD = "immersive_weathering";

    private static boolean otherMod = ModList.get().isLoaded(OTHER_MOD);

    /** Only tests replace it. */
    Protections protections = new Protections();

    private final ClimateApi climate;

    /** Not the one of the world, so that nothing else in it changes. */
    private final RandomSource random = RandomSource.create();

    private AgingRules(ClimateApi climate) {
        this.climate = climate;
    }

    private static TagKey<Block> tag(String name) {
        return TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(ZeitMod.ID, name));
    }

    static boolean hasOtherMod() {
        return otherMod;
    }

    /** Only for tests, which cannot install it. */
    static void setOtherMod(boolean installed) {
        otherMod = installed;
    }

    /** Whether axes and honeycomb work. They still do while nothing ages. */
    boolean hasTools() {
        return climate.isActive() && !otherMod;
    }

    boolean isOn() {
        return hasTools() && (ZeitConfig.MOSS.getAsBoolean() || ZeitConfig.CRACKS.getAsBoolean());
    }

    /** Never in the Nether or the End, whatever a pack says about their seasons: monsters there depend on nether bricks. */
    static boolean hasAging(ServerLevel level) {
        return hasSky(level) && ClimateApi.get().hasSeasons(level);
    }

    /** The part of {@link #hasAging} that clients know too. */
    static boolean hasSky(Level level) {
        return level.dimensionType().hasSkyLight()
                && !level.dimensionType().hasCeiling()
                && level.dimension() != Level.NETHER
                && level.dimension() != Level.END;
    }

    @Nullable
    static LevelChunk chunk(ServerLevel level, BlockPos pos) {
        return level.getChunkSource()
                .getChunkNow(SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getZ()));
    }

    // Time

    /**
     * One turn of a chunk: for each second since the last one, a random block in each section. Most sections have no block that
     * can age, and one look at the list of their blocks is enough then. It may still name some that are gone.
     */
    void turn(ServerLevel level, LevelChunk chunk) {
        int lowest = Math.max(chunk.getSectionIndex(LOWEST), 0);
        for (int i = chunk.getHighestFilledSectionIndex(); i >= lowest; i--) {
            LevelChunkSection section = chunk.getSection(i);
            if (section.hasOnlyAir() || !section.maybeHas(CAN_AGE)) {
                continue;
            }
            int bottom = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(i));
            for (int second = 0; second < NearbyChunks.SECONDS_PER_ROUND; second++) {
                int place = random.nextInt(4_096);
                BlockState state = section.getBlockState(place & 15, place >> 8, place >> 4 & 15);
                AgingBlocks.Forms forms = AgingBlocks.forms(state.getBlock());
                if (forms != null) {
                    turn(level, chunk.getPos().getBlockAt(place & 15, bottom + (place >> 8), place >> 4 & 15), state, forms);
                }
            }
        }
    }

    void turn(ServerLevel level, BlockPos pos, BlockState state, AgingBlocks.Forms forms) {
        Plan plan = plan(level, pos, forms);
        if (plan != null
                && random.nextDouble() < rate(level, pos, plan) * HOURS_PER_TURN * ZeitConfig.SPEED.getAsDouble()
                && keptBy(level, pos, state) == null
                && age(level, pos, state, forms, plan)) {
            reward(level, pos);
        }
    }

    /** Changes per hour, with the weather of now. */
    double rate(ServerLevel level, BlockPos pos, Plan plan) {
        BlockPos outside = plan.outside();
        Biome biome = level.getBiome(outside).value();
        boolean acid = level.isRaining() && isInAcidRain(level, outside);
        float day = climate.dayTemperature(level, outside);
        if (plan.kind() == AgingKind.MOSSY) {
            return Weathering.mossy(
                    day, humidity(biome), plan.exposure().water(), level.isRaining() && level.isRainingAt(outside), acid);
        }
        long now = climate.calendarTime(level);
        float colderAtNight = climate.usualDayTemperature(level, outside, now)
                - climate.usualNightTemperature(level, outside, now);
        return Weathering.cracked(day, day - colderAtNight, biome.hasPrecipitation(), acid);
    }

    /** Changes per hour on average over a year. */
    double usualRate(ServerLevel level, Plan plan) {
        double sum = 0;
        for (int i = 0; i < DATES; i++) {
            sum += usualRate(level, plan, (double) i / DATES);
        }
        return sum / DATES;
    }

    /** Whether the climate ever lets this happen. Faster than the average. */
    boolean isPossible(ServerLevel level, Plan plan) {
        for (int i = 0; i < FEW_DATES; i++) {
            if (usualRate(level, plan, (double) i / FEW_DATES) > 0) {
                return true;
            }
        }
        return false;
    }

    /** @param partOfYear from 0 to 1 */
    private double usualRate(ServerLevel level, Plan plan, double partOfYear) {
        SeasonInfo date = climate.season(level);
        if (date == null) {
            return 0;
        }
        BlockPos outside = plan.outside();
        Biome biome = level.getBiome(outside).value();
        long time = (long) (partOfYear * 4 * date.seasonLength() * 24_000);
        float day = climate.usualDayTemperature(level, outside, time);
        if (plan.kind() == AgingKind.CRACKED) {
            float night = climate.usualNightTemperature(level, outside, time);
            return Weathering.cracked(day, night, biome.hasPrecipitation(), false);
        }
        double humidity = humidity(biome);
        boolean water = plan.exposure().water();
        return (1 - SHARE_OF_RAIN) * Weathering.mossy(day, humidity, water, false, false)
                + SHARE_OF_RAIN * Weathering.mossy(day, humidity, water, biome.hasPrecipitation(), false);
    }

    private static double humidity(Biome biome) {
        return biome.getModifiedClimateSettings().downfall();
    }

    private boolean isInAcidRain(ServerLevel level, BlockPos pos) {
        for (String id : ZeitConfig.ACID_RAIN.get()) {
            if (climate.isActiveAt(level, pos, ResourceLocation.parse(id))) {
                return true;
            }
        }
        return false;
    }

    // Places

    /**
     * What will become of a block.
     *
     * @param outside a side of it that is under the open sky or below leaves
     */
    record Plan(AgingKind kind, Exposure exposure, BlockPos outside) {}

    /** Null if a block stays as it is for ever, because of where it is. Without looking at what protects it. */
    @Nullable
    Plan plan(ServerLevel level, BlockPos pos, AgingBlocks.Forms forms) {
        if (pos.getY() < LOWEST) {
            return null;
        }
        double amount = ZeitConfig.AMOUNT.getAsDouble();
        boolean canBeMossy = forms.mossy() != null && ZeitConfig.MOSS.getAsBoolean();
        boolean canCrack = forms.cracked() != null && ZeitConfig.CRACKS.getAsBoolean();
        double mossyFrom = canBeMossy ? threshold(level, pos, AgingKind.MOSSY) : Double.POSITIVE_INFINITY;
        double crackedFrom = canCrack ? threshold(level, pos, AgingKind.CRACKED) : Double.POSITIVE_INFINITY;
        if (mossyFrom >= Exposure.MOST_MOSSY * amount && crackedFrom >= Exposure.MOST_CRACKED * amount) {
            return null; // most turns end here
        }
        Outside outside = look(level, pos);
        if (outside == null) {
            return null;
        }
        Exposure exposure = outside.exposure();
        AgingKind kind = mossyFrom < exposure.mossy() * amount
                ? AgingKind.MOSSY
                : crackedFrom < exposure.cracked() * amount ? AgingKind.CRACKED : null;
        return kind == null ? null : new Plan(kind, exposure, outside.pos());
    }

    private static double threshold(ServerLevel level, BlockPos pos, AgingKind kind) {
        long seed = level.getSeed() ^ (long) level.dimension().location().hashCode() << 32 ^ kind.ordinal();
        return Fate.threshold(seed, pos.getX(), pos.getY(), pos.getZ());
    }

    record Outside(BlockPos pos, Exposure exposure) {}

    /** Null if no side of a block is outside, or if a chunk beside it is not loaded. A roof of leaves is none. */
    @Nullable
    static Outside look(ServerLevel level, BlockPos pos) {
        LevelChunk own = chunk(level, pos);
        if (own == null) {
            return null;
        }
        BlockPos outside = null;
        boolean water = isWater(own.getBlockState(pos));
        boolean damp = isDamp(own.getBlockState(pos.below()));
        boolean aboveDamp = false;
        boolean leaves = false;
        boolean top = false;
        for (Direction side : Direction.values()) {
            if (side == Direction.DOWN) {
                continue;
            }
            BlockPos next = pos.relative(side);
            LevelChunk chunk = chunk(level, next);
            if (chunk == null) {
                return null;
            }
            BlockState state = chunk.getBlockState(next);
            int roof = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, next.getX(), next.getZ());
            boolean isSurface = roof == next.getY()
                    && isWater(state)
                    && state.getCollisionShape(level, next).isEmpty();
            if (state.isSolidRender(level, next) || roof >= next.getY() && !isSurface) {
                continue;
            }
            outside = outside == null ? next : outside;
            top |= side == Direction.UP;
            leaves |= chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, next.getX(), next.getZ()) > next.getY();
            water |= isSurface;
            damp |= isDamp(state);
            if (side != Direction.UP) {
                BlockState below = chunk.getBlockState(next.below());
                damp |= isDamp(below);
                aboveDamp |= !below.isSolidRender(level, next.below()) && isDamp(chunk.getBlockState(next.below(2)));
            }
        }
        return outside == null
                ? null
                : new Outside(outside, new Exposure(damp || water, aboveDamp, leaves, top, water));
    }

    private static boolean isWater(BlockState state) {
        return state.getFluidState().is(FluidTags.WATER);
    }

    private static boolean isDamp(BlockState state) {
        return isWater(state) || state.is(DAMP);
    }

    // Protection

    enum Keeper {
        NEIGHBOUR,
        MACHINE,
        HONEYCOMB,
        OTHER_MOD
    }

    /** What keeps a block as it is, or null. If something cannot be known because a chunk is not loaded, the block stays. */
    @Nullable
    Keeper keptBy(ServerLevel level, BlockPos pos, BlockState state) {
        return Honeycombs.protecting(level, pos) != null
                ? Keeper.HONEYCOMB
                : touchesKeeper(level, pos)
                        ? Keeper.NEIGHBOUR
                        : isNearMachine(level, pos, ZeitConfig.MACHINES.getAsInt())
                                ? Keeper.MACHINE
                                : protections.isProtected(level, pos, state) ? Keeper.OTHER_MOD : null;
    }

    /** The same question for all blocks of a cube, because each single one would look at all machines and honeycomb around. */
    interface Kept {
        boolean isKept(BlockPos pos, BlockState state);
    }

    /** As it is now. Never loads a chunk. */
    Kept keptIn(ServerLevel level, BlockPos middle, int radius) {
        MarkedCube marked = new MarkedCube(middle.getX(), middle.getY(), middle.getZ(), radius);
        int machines = ZeitConfig.MACHINES.getAsInt();
        int reach = radius + Math.max(machines, Honeycombs.RADIUS);
        for (int x = middle.getX() - reach >> 4; x <= middle.getX() + reach >> 4; x++) {
            for (int z = middle.getZ() - reach >> 4; z <= middle.getZ() + reach >> 4; z++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(x, z);
                Honeycombs.mark(chunk, x, z, marked);
                if (chunk == null) {
                    markChunk(x, z, machines, marked);
                    continue;
                }
                for (BlockPos other : chunk.getBlockEntitiesPos()) {
                    if (isMachine(chunk.getBlockState(other))) {
                        marked.add(other.getX(), other.getY(), other.getZ(), machines);
                    }
                }
            }
        }
        return (pos, state) -> marked.contains(pos.getX(), pos.getY(), pos.getZ())
                || touchesKeeper(level, pos)
                || protections.isProtected(level, pos, state);
    }

    /** Everything close to a chunk of which nobody knows what is in it. */
    static void markChunk(int x, int z, int distance, MarkedCube marked) {
        int blockX = SectionPos.sectionToBlockCoord(x);
        int blockZ = SectionPos.sectionToBlockCoord(z);
        marked.add(
                blockX - distance,
                Integer.MIN_VALUE / 2,
                blockZ - distance,
                blockX + 15 + distance,
                Integer.MAX_VALUE / 2,
                blockZ + 15 + distance);
    }

    private static boolean touchesKeeper(ServerLevel level, BlockPos pos) {
        for (Direction side : Direction.values()) {
            BlockPos next = pos.relative(side);
            LevelChunk chunk = chunk(level, next);
            if (chunk == null) {
                return true;
            }
            BlockState state = chunk.getBlockState(next);
            FluidState fluid = state.getFluidState();
            if (state.is(KEEPS_NEW) || fluid.is(FluidTags.LAVA)) {
                return true;
            }
        }
        return false;
    }

    /** Whether a block of another mod with a block entity is within a cube. Its structure could need exactly this block. */
    static boolean isNearMachine(ServerLevel level, BlockPos pos, int distance) {
        for (int x = pos.getX() - distance >> 4; x <= pos.getX() + distance >> 4; x++) {
            for (int z = pos.getZ() - distance >> 4; z <= pos.getZ() + distance >> 4; z++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(x, z);
                if (chunk == null) {
                    return true;
                }
                for (BlockPos other : chunk.getBlockEntitiesPos()) {
                    if (Math.abs(other.getX() - pos.getX()) <= distance
                            && Math.abs(other.getY() - pos.getY()) <= distance
                            && Math.abs(other.getZ() - pos.getZ()) <= distance
                            && isMachine(chunk.getBlockState(other))) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** @param state of a block with a block entity */
    private static boolean isMachine(BlockState state) {
        boolean isOfTheGame = state.getBlockHolder()
                .unwrapKey()
                .map(key -> key.location().getNamespace().equals(ResourceLocation.DEFAULT_NAMESPACE))
                .orElse(false);
        return !isOfTheGame && !state.is(HARMLESS_MACHINES);
    }

    // Changes

    /** @return whether the block has aged */
    boolean age(ServerLevel level, BlockPos pos, BlockState state, AgingBlocks.Forms forms, Plan plan) {
        BlockState next = AgingBlocks.change(state, forms.of(plan.kind()));
        if (NeoForge.EVENT_BUS.post(new BlockAgingEvent(level, pos, state, next)).isCanceled()
                || level.getBlockState(pos) != state
                || !level.setBlock(pos, next, QUIETLY)) {
            return false;
        }
        NeoForge.EVENT_BUS.post(new BlockAgedEvent(level, pos, state, next));
        return true;
    }

    private static void reward(ServerLevel level, BlockPos pos) {
        // A copy, because an advancement can run a function that removes a player.
        for (ServerPlayer player : List.copyOf(level.players())) {
            if (player.isAlive() && !player.isSpectator() && player.blockPosition().closerThan(pos, NEAR)) {
                BLOCK_AGED.trigger(player);
            }
        }
    }

    /** What an aged block was before, if Zeit could have aged it itself in this place. Null for one that somebody has placed. */
    @Nullable
    BlockState renewed(ServerLevel level, BlockPos pos, BlockState state) {
        AgingBlocks.Origin origin = AgingBlocks.origin(state.getBlock());
        if (origin == null || !hasAging(level) || pos.getY() < LOWEST) {
            return null;
        }
        Outside outside = look(level, pos);
        if (outside == null) {
            return null;
        }
        double share = origin.kind() == AgingKind.MOSSY
                ? outside.exposure().mossy()
                : outside.exposure().cracked();
        // Also if somebody has switched it off or made it less since then.
        double amount = Math.max(ZeitConfig.AMOUNT.getAsDouble(), 1);
        return threshold(level, pos, origin.kind()) < share * amount ? AgingBlocks.change(state, origin.block()) : null;
    }

    /** Whether the game rule for random changes stops all of this too. Builders use it to freeze a world. */
    static boolean isFrozen(ServerLevel level) {
        return level.getGameRules().getInt(GameRules.RULE_RANDOMTICKING) <= 0;
    }
}
