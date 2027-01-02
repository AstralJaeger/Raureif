package io.github.astraljaeger.raureif.kern.api;

import java.util.List;
import java.util.ServiceLoader;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

/**
 * Season, local temperature, shelter, heat sources and conditions such as rain. Only call it on the server thread,
 * except for {@link #clientSeason()}, {@link #clientTemperature}, {@link #isActive()} and the methods that register
 * something.
 *
 * <p>To integrate optionally, check that the mod {@code raureif_kern} is loaded before touching this class.
 */
@ApiStatus.Experimental
@ApiStatus.NonExtendable
public interface ClimateApi {
    /** Largest radius {@link #hasHeatSourceNearby} accepts, and largest range of a device, in blocks. */
    int MAX_HEAT_RADIUS = 16;

    /** Blocks between a heat source and what it warms, for everything in Raureif: crops, hives, animals, water and players. */
    @ApiStatus.Experimental
    int USUAL_HEAT_RADIUS = 8;

    /** Degrees from which on a place counts as warmed: crops and animals like it from here on. */
    @ApiStatus.Experimental
    float WARM_ENOUGH = 10;

    /** Degrees up to which a place counts as cooled. */
    @ApiStatus.Experimental
    float COOL_ENOUGH = 30;

    /**
     * Condition while rain or snow falls somewhere in the dimension. Whether it reaches a position also depends on the
     * biome and on roofs. Kern reads it from the game, also if a mod controls the weather.
     */
    ResourceLocation RAIN = ResourceLocation.fromNamespaceAndPath("raureif_kern", "rain");

    /** Condition during a thunderstorm. {@link #RAIN} is then active too. */
    ResourceLocation THUNDER = ResourceLocation.fromNamespaceAndPath("raureif_kern", "thunder");

    /**
     * Returns the running instance.
     *
     * @throws IllegalStateException if Raureif: Kern is not installed
     */
    static ClimateApi get() {
        return Holder.INSTANCE;
    }

    /**
     * Whether Raureif runs. It is false if another season mod is installed, such as Serene Seasons. All Raureif mods
     * are then switched off: they stay installed and keep their content and saved data, but have no effect.
     *
     * <p>If your mod adds something to Raureif, check this on the server before anything it does there, and leave
     * saved data alone while it is false. All other methods can still be called then.
     *
     * <p>It can be called on any thread, from the constructor of any mod onwards, and does not change until the game
     * is closed. It must not be called earlier, for example from a mixin plugin.
     *
     * <p>The server decides. On a client this only describes the client's own installation, which can differ from the
     * server's. Client code should not check it, but only show what the server sends, such as {@link #clientSeason()}.
     */
    boolean isActive();

    /**
     * Current date. It is the same in every dimension of a world, including those where {@link #hasSeasons} is false,
     * such as the Nether.
     *
     * @return the date, or null if Raureif is switched off for the whole game, see {@link #isActive()}
     */
    @Nullable
    SeasonInfo season(ServerLevel level);

    /**
     * Exact time of the calendar in ticks since day 1 of the first spring. A day has 24000 of them, and it is the same in
     * every dimension. {@link #season} is made from it, together with the season length.
     *
     * <p>It counts ticks and not the time of day, so sleeping does not change it. It stands still while the calendar is
     * paused because no player is online, and during {@code /tick freeze}. A command can move it to another date, also
     * back, always to the start of a day. A new season length does not change it, but the date that belongs to it.
     *
     * @return the time, or 0 while Raureif is switched off, see {@link #isActive()}
     */
    long calendarTime(ServerLevel level);

    /**
     * The {@link #calendarTime} at which this world has started. It is 0 unless the server lets new worlds start on another
     * day than the first of spring, and never changes. Use it for anything that should spare new players for a while. New
     * and not used by other mods yet, so it can still change.
     *
     * <p>A command can move the calendar to a date before it.
     *
     * @return the time, or 0 while Raureif is switched off, see {@link #isActive()}
     */
    @ApiStatus.Experimental
    long calendarStart(ServerLevel level);

    /**
     * The date the server last sent to this client, or null if none has arrived since joining. It arrives shortly
     * after the player has joined, or never if Raureif is switched off on the server. Only call it on the client
     * thread.
     */
    @Nullable
    SeasonInfo clientSeason();

    /**
     * Whether the season and the time of day affect the temperature in this dimension. False in dimensions without
     * seasons, such as the Nether, where {@link #season} still returns the date of the world. Also false in every
     * dimension while Raureif is switched off, where {@link #season} returns null.
     */
    boolean hasSeasons(ServerLevel level);

    /**
     * Outdoor temperature at a position in degrees Celsius. Does not consider roofs or nearby heat sources.
     *
     * <p>In dimensions with seasons, it follows a smooth curve over the year, warmest in the middle of summer and
     * coldest in the middle of winter. It does not jump when the season changes, so do not derive the season from it.
     * Nights are colder than days.
     *
     * <p>Always 15 while Raureif is switched off, which is comfortable for players and too warm for frost and snow.
     */
    float temperature(ServerLevel level, BlockPos pos);

    /**
     * The same as {@link #temperature}, but as if it were day. Use it for anything that should not change twice a day or
     * depend on whether players sleep, such as the growth of plants. New and not used by other mods yet, so it can still
     * change.
     *
     * <p>It includes the yearly average of the biome, the season, altitude cooling, all modifiers
     * ({@link #registerModifier}) and the temperature of all active conditions ({@link #registerCondition}). A modifier
     * or condition that looks at the time of day itself still does so. Like {@link #temperature}, it does not consider
     * roofs or nearby heat sources.
     *
     * <p>In dimensions without seasons, where nights are not colder, it is always equal to {@link #temperature}. While
     * Raureif is switched off, it is always 15 too.
     */
    @ApiStatus.Experimental
    float dayTemperature(ServerLevel level, BlockPos pos);

    /**
     * The usual temperature by day on another date, before or after now. Use it for anything that needs warmth or cold for
     * several days, such as a river that freezes. New and not used by other mods yet, so it can still change.
     *
     * <p>It includes the yearly average of the biome, the season on that date and altitude cooling, with the settings of
     * now. It does <b>not</b> include modifiers ({@link #registerModifier}) and conditions ({@link #registerCondition}),
     * such as a heatwave or a blizzard, because nobody knows them for another date. So for now it can differ from
     * {@link #dayTemperature}. Like that one, it leaves out the colder nights, roofs and heat sources.
     *
     * <p>In dimensions without seasons, it is the same on every date. While Raureif is switched off, it is always 15.
     *
     * @param calendarTime the date, counted like {@link #calendarTime}. The year repeats, so it may also lie before the
     *     first spring, where it is negative.
     */
    @ApiStatus.Experimental
    float usualDayTemperature(ServerLevel level, BlockPos pos, long calendarTime);

    /**
     * The same as {@link #usualDayTemperature}, but at night. Use both to work out what the weather has done while nobody
     * was there, such as snow that has melted by day. New and not used by other mods yet, so it can still change.
     *
     * <p>In dimensions without seasons, where nights are not colder, both are always equal.
     */
    @ApiStatus.Experimental
    float usualNightTemperature(ServerLevel level, BlockPos pos, long calendarTime);

    /**
     * Whether it is night for {@link #temperature} right now. It depends on the time of day alone, so a dark thunderstorm
     * is not a night. Also false in dimensions without seasons, where nights are not colder, and while Raureif is switched
     * off. New and not used by other mods yet, so it can still change.
     */
    @ApiStatus.Experimental
    boolean isNight(ServerLevel level);

    /**
     * Outdoor temperature at a position on this client in degrees Celsius, for what the player sees and hears. Anything
     * that changes the world must ask the server with {@link #temperature}. Only call it on the client thread. New and not
     * used by other mods yet, so it can still change.
     *
     * <p>It includes the same as {@link #temperature}. Biome and height are those of the position, but season, night,
     * modifiers and conditions are those at the position of the player. So it is made for the surroundings of the player:
     * there it differs from the server by less than 0.3 degrees, unless a modifier or condition depends on the place. It is
     * wrong far away from the player if one does.
     *
     * <p>It follows the server with a delay. A change, such as nightfall, arrives within a second and then takes 9 seconds
     * to be complete, evenly and without a jump. After joining and in a new dimension, the first value is complete at once.
     *
     * @param level the level of the client
     * @return the temperature, or {@link Float#NaN} while it is unknown: shortly after joining or changing the dimension,
     *     always if Raureif is switched off on the server, and for a level that is not on a client. Every comparison with
     *     NaN is false, so check it with {@link Float#isNaN(float)}.
     */
    @ApiStatus.Experimental
    float clientTemperature(Level level, BlockPos pos);

    /**
     * The part of {@link #clientTemperature} that a place always has: from its biome and its height, but without season, night,
     * modifiers and conditions. Unlike that method, any thread of a client can call this, such as those that draw chunks. New and
     * not used by other mods yet, so it can still change.
     *
     * @param level the level of the client
     * @param y the height of the place
     * @return degrees Celsius, or {@link Float#NaN} whenever {@link #clientTemperature} is unknown
     */
    @ApiStatus.Experimental
    float clientBaseTemperature(Level level, net.minecraft.core.Holder<Biome> biome, int y);

    /**
     * What season, night and conditions add to {@link #clientBaseTemperature} now, for everything that the player sees. It leaves
     * out modifiers such as smoke, because those can be different a few blocks away. Conditions count as they are where the player
     * stands, so the cold of a blizzard is missing while the player is in a desert. It changes as slowly as
     * {@link #clientTemperature}. Only call it on the client thread. New and not used by other mods yet, so it can still change.
     *
     * @param level the level of the client
     * @return degrees Celsius, or {@link Float#NaN} whenever {@link #clientTemperature} is unknown
     */
    @ApiStatus.Experimental
    float clientGeneralOffset(Level level);

    /**
     * Whether a motion-blocking block or a fluid is anywhere above the position, including glass and leaves. The block
     * at the position itself does not count. Below the roof of a dimension such as the Nether, everything is sheltered.
     *
     * <p>Returns false if the chunk is not loaded, and never loads it.
     */
    boolean isSheltered(ServerLevel level, BlockPos pos);

    /**
     * Whether the roof above the position is greenhouse glass: a block from the tag {@code raureif_kern:greenhouse_glass}. Only the
     * highest block above it counts, because that is the one that the sun shines through. Like {@link #isSheltered}, it never
     * loads a chunk. New and not used by other mods yet, so it can still change.
     */
    @ApiStatus.Experimental
    boolean hasGreenhouseRoof(ServerLevel level, BlockPos pos);

    /**
     * Whether something keeps the cold away from the position: a block that gives heat within {@value #USUAL_HEAT_RADIUS} blocks,
     * see {@link #hasHeatSourceNearby}, or a device whose own range reaches it, see {@link #setSources}. A device that is too weak
     * for {@value #WARM_ENOUGH} °C does not count. Whether heat is enough, for example without a roof, is up to who asks. New, so it
     * can still change.
     */
    @ApiStatus.Experimental
    boolean isWarmed(ServerLevel level, BlockPos pos);

    /**
     * The same in degrees Celsius: how warm heat makes the position at least, by day. Positive infinity if it is as warm as anybody
     * needs, such as near a campfire, and negative infinity if nothing warms it. For those to whom a few degrees matter.
     */
    @ApiStatus.Experimental
    float warmth(ServerLevel level, BlockPos pos);

    /**
     * Whether the device at this position has any effect. False if the server has left out the mod of its block with the setting {@code
     * heat.ignoredMods}, or while {@link #isActive} is. A {@link ClimateDevice} asks by itself, and then uses nothing.
     */
    @ApiStatus.Experimental
    boolean isDeviceAllowed(ServerLevel level, BlockPos pos);

    /** How warm it is at most because something cools the position. Negative infinity if it is as cold as anybody needs, and positive
     * infinity if nothing cools it. */
    @ApiStatus.Experimental
    float coolness(ServerLevel level, BlockPos pos);

    /**
     * Whether a device keeps the heat away from the position, see {@link #setSources}. One that is too weak for {@value #COOL_ENOUGH} °C
     * does not count, and no block of the game cools. Something warm and something cold do not cancel each other out: each only helps against one of them. New, so it can still change.
     */
    @ApiStatus.Experimental
    boolean isCooled(ServerLevel level, BlockPos pos);

    /**
     * Says what a device at this position gives to its surroundings from now on, instead of what it gave before. Without any
     * sources, it is off or gone. So an air conditioner gives something cold on one side and something warm on the other.
     *
     * <p>Soon after, Kern finds the room around the device, see {@link #room}. From then on, only places in this room count, if it is
     * covered. Kern looks again by itself when a wall changes.
     *
     * <p>Kern does not save it, and forgets it when the chunk is unloaded. So a block entity calls this when it is loaded, when
     * something changes, and without sources when it is removed. It may also do so every second. Nothing happens if the chunk is not
     * loaded.
     *
     * <p>The block of a device must not be in the tag or data map {@code raureif_kern:heat_sources}, or it would always reach
     * {@value #USUAL_HEAT_RADIUS} blocks in all directions too. Servers can leave out all devices of a mod, as they can for blocks.
     */
    @ApiStatus.Experimental
    void setSources(ServerLevel level, BlockPos pos, ClimateSource... sources);

    /**
     * The room that the first source of the device at this position reaches. Null if it is not known yet, which takes about a second,
     * or if there is no device.
     */
    @ApiStatus.Experimental
    @Nullable
    RoomInfo room(ServerLevel level, BlockPos pos);

    /** Only for {@link ClimateDevice}: lets it look around every 10 seconds until it is over. */
    @ApiStatus.Internal
    void startDevice(ServerLevel level, BlockPos pos, ClimateDevice.Run device);

    /** Only for {@link ClimateDevice}: lets it look around in the next tick too. */
    @ApiStatus.Internal
    void wakeDevice(ServerLevel level, ClimateDevice.Run device);

    /**
     * Whether a block from the tag {@code raureif_kern:heat_sources} is within the radius, measured in a straight line
     * between block centres. The position itself counts, and walls do not matter. Blocks with a {@code lit} property
     * only count while lit.
     *
     * <p>Only for blocks. To know whether something keeps a place warm, ask {@link #isWarmed}, which also knows devices.
     *
     * <p>Chunks that are not loaded are skipped and never loaded.
     *
     * @param radius 0 to {@value #MAX_HEAT_RADIUS} blocks
     * @throws IllegalArgumentException if the radius is out of range
     */
    boolean hasHeatSourceNearby(ServerLevel level, BlockPos pos, int radius);

    /**
     * Whether a block in this state gives heat, by the same rules as {@link #hasHeatSourceNearby}: the data map and the tag
     * {@code raureif_kern:heat_sources}, and the mods that a server leaves out. For blocks that are not in the world, such as
     * those of a moving structure.
     *
     * <p>Fast, but the answer can change with every {@code /reload} and setting, so do not keep it for long.
     */
    @ApiStatus.Experimental
    boolean isHeatSource(BlockState state);

    /**
     * Adds a permanent part to the temperature. Register it once during mod setup and return 0 while it is inactive.
     * It is accepted but never called while Raureif is switched off.
     *
     * <p>{@code /raureif climate} shows it while it has an effect, with the translation {@code modifier.<namespace>.<path>},
     * or with its ID if there is none.
     *
     * <p>If the temperature belongs to a state of the whole dimension, such as a heatwave, use
     * {@link #registerCondition} instead.
     *
     * @throws IllegalArgumentException if the ID is already taken
     */
    void registerModifier(ResourceLocation id, ClimateModifier modifier);

    /**
     * The conditions that are active in a dimension, such as {@link #RAIN}. They are updated at the end of each server
     * tick, see {@link ConditionChangedEvent}. Empty while Raureif is switched off.
     *
     * @return a set that cannot be modified and does not change later, so ask again instead of keeping it
     */
    Set<ResourceLocation> conditions(ServerLevel level);

    /**
     * Adds a condition. Register it once during mod setup, from any thread. A later registration also works and counts
     * from the end of the current tick, but it cannot be undone and stays for all worlds until the game is closed. It is
     * accepted but never asked while Raureif is switched off.
     *
     * <p>{@code /raureif climate} shows the condition with the translation {@code condition.<namespace>.<path>}, or with
     * its ID if there is none.
     *
     * @param id use the ID of your mod as namespace
     * @throws IllegalArgumentException if the ID is already taken
     */
    void registerCondition(ResourceLocation id, ClimateCondition condition);

    /**
     * Adds something that is only true in some places, such as acid rain. So two mods can work together without knowing each
     * other. Register it once during mod setup, from any thread. It is accepted but never asked while Raureif is switched off.
     *
     * <p>If it throws an error, Kern logs it once and does not ask it again until the game is started again.
     *
     * @param id use the ID of your mod as namespace, and not that of a condition of the whole dimension
     * @throws IllegalArgumentException if the ID is already taken
     */
    @ApiStatus.Experimental
    void registerPlaceCondition(ResourceLocation id, PlaceCondition condition);

    /**
     * Whether a condition is active at a position. For one of {@link #registerPlaceCondition}, that is what its mod says. One
     * of {@link #registerCondition} is active everywhere in its dimension, so for {@link #RAIN}, this does not tell whether
     * rain reaches the position. New and not used by other mods yet, so it can still change.
     *
     * @return false also if nobody knows the condition, for example because its mod is not installed, and while Raureif is
     *     switched off
     */
    @ApiStatus.Experimental
    boolean isActiveAt(ServerLevel level, BlockPos pos, ResourceLocation condition);

    /**
     * Says who knows the weather to come. Register it once during mod setup, from any thread. There can only be one, because two plans
     * could not both come true. It is accepted but never asked while Raureif is switched off.
     *
     * <p>If it throws an error, Kern logs it once and does not ask it again until the game is started again.
     *
     * @throws IllegalStateException if there is one already
     */
    @ApiStatus.Experimental
    void registerForecast(ForecastSource source);

    /** Whether anybody knows the weather to come, see {@link #registerForecast}. False while Raureif is switched off. */
    @ApiStatus.Experimental
    boolean hasForecast();

    /**
     * The weather to come, up to the end of the next season at the latest. A plan can still change, by a command, a setting, another
     * mod or players who sleep.
     *
     * <p><b>Do not show this to players for free.</b> In Raureif, a forecast has to be earned, for example with a weather station that must
     * be built first. Without one, players only get the warning a few minutes ahead.
     *
     * @param until calendar time up to which an event must be announced, to be in the list
     * @return in the order of their start, or null in a dimension without weather and if {@link #hasForecast} is false
     */
    @ApiStatus.Experimental
    @Nullable
    List<Forecast> forecast(ServerLevel level, BlockPos pos, long until);

    /**
     * The part of the temperature at a position that comes from active conditions which are a danger for players, see
     * {@link ClimateCondition#isDangerous}. {@link #temperature} already includes it. New and not used by other mods yet,
     * so it can still change.
     *
     * <p>Use it to tell everyday cold and heat from an event that may do harm.
     *
     * @return degrees Celsius: below 0 while a dangerous cold reaches this position, above 0 for heat, and 0 if there is no
     *     such condition or while Raureif is switched off
     */
    @ApiStatus.Experimental
    float dangerousOffset(ServerLevel level, BlockPos pos);

    /**
     * The part of the temperature at a position that one active condition brings. {@link #temperature} already includes it.
     * Unlike that one, this can be asked from a {@link ClimateModifier}, for example to take away a part of the cold of a
     * frost and never more than that. New and not used by other mods yet, so it can still change.
     *
     * @return degrees Celsius, or 0 if the condition is not active or not known, while Raureif is switched off, or if a
     *     {@link ClimateCondition} asks for it
     */
    @ApiStatus.Experimental
    float conditionOffset(ServerLevel level, BlockPos pos, ResourceLocation condition);

    /**
     * Shows a line with an icon next to the season on the player's screen. Kern draws it in the corner that the player has
     * chosen, below the season, and hides it with F1 and F3. Lines are sorted by the namespace of their
     * ID and then by its path.
     *
     * <p>Register it once during mod setup, from any thread. It is accepted on a dedicated server too, but never asked
     * there.
     *
     * <p>Kern asks for the line <b>in every frame</b>, on the client thread. So the supplier must be fast, and must
     * return the same {@link HudLine} with the same text as long as nothing changes. A line that counts down creates a new
     * one once per second, not in every frame.
     *
     * <p>If the supplier throws an error, Kern logs it and hides the line until the game is started again.
     *
     * @param id use the ID of your mod as namespace
     * @param line returns null while there is nothing to show
     * @throws IllegalArgumentException if the ID is already taken
     */
    void registerHudLine(ResourceLocation id, Supplier<@Nullable HudLine> line);

    /**
     * Adds lines to the command {@code /raureif water}, which every player can use to find out about the water in a place.
     * Two mods must not register that command themselves, because the game would only keep one of them. Lines are sorted
     * like those of {@link #registerHudLine}.
     *
     * <p>Register it once during mod setup, from any thread. It is accepted but never asked while Raureif is switched off.
     *
     * @param id use the ID of your mod as namespace
     * @throws IllegalArgumentException if the ID is already taken
     */
    void registerWaterReport(ResourceLocation id, WaterReport report);

    /** Loads the implementation on first use. */
    @ApiStatus.Internal
    final class Holder {
        private static final ClimateApi INSTANCE = ServiceLoader.load(ClimateApi.class, ClimateApi.class.getClassLoader())
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("Raureif: Kern is not installed"));

        private Holder() {}
    }
}
