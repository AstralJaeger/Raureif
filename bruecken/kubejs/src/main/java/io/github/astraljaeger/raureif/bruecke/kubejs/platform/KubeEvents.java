package io.github.astraljaeger.raureif.bruecke.kubejs.platform;

import dev.latvian.mods.kubejs.core.LevelKJS;
import dev.latvian.mods.kubejs.level.KubeLevelEvent;
import dev.latvian.mods.kubejs.level.LevelBlock;
import dev.latvian.mods.kubejs.typings.Info;
import dev.latvian.mods.rhino.Context;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;

/**
 * What events carry for scripts. Names of Raureif are always small texts such as {@code "winter"}, because those work with every
 * comparison of JavaScript. Never names a class of a Raureif mod, which can be missing.
 */
public final class KubeEvents {
    private KubeEvents() {}

    @Info("Something in one dimension.")
    public static class InLevel implements KubeLevelEvent {
        private final ServerLevel level;

        InLevel(ServerLevel level) {
            this.level = level;
        }

        @Override
        public ServerLevel getLevel() {
            return level;
        }
    }

    @Info("A new day or season. It is the same in all dimensions, and level is the Overworld.")
    public static final class Season extends InLevel {
        private final Answers.Season season;
        private final Answers.Season previous;

        Season(ServerLevel level, Answers.Season previous, Answers.Season season) {
            super(level);
            this.previous = previous;
            this.season = season;
        }

        @Info("The new date, as Raureif.season gives it.")
        public Answers.Season getDate() {
            return season;
        }

        @Info("The date before.")
        public Answers.Season getPreviousDate() {
            return previous;
        }

        @Info("The new season: spring, summer, fall or winter.")
        public String getSeason() {
            return season.getSeason();
        }
    }

    @Info("A weather event that is announced or starts.")
    public static class Weather extends InLevel {
        private final Answers.Weather weather;

        Weather(ServerLevel level, Answers.Weather weather) {
            super(level);
            this.weather = weather;
        }

        @Info("late_frost, early_frost, heatwave, blizzard, hail or thunderstorm.")
        public String getType() {
            return weather.getType();
        }

        @Info("Ticks until it starts, 0 if it is running.")
        public long getStartsIn() {
            return weather.getStartsIn();
        }

        @Info("Ticks until it ends, if nobody ends it earlier.")
        public long getEndsIn() {
            return weather.getEndsIn();
        }
    }

    @Info("A weather event that is over or was called off.")
    public static final class WeatherEnded extends Weather {
        private final boolean started;

        WeatherEnded(ServerLevel level, Answers.Weather weather, boolean started) {
            super(level, weather);
            this.started = started;
        }

        @Info("Whether it had started. False if it was called off during the warning.")
        public boolean hasStarted() {
            return started;
        }
    }

    @Info("Something that happens to one block.")
    public static class AtBlock extends InLevel {
        private final BlockPos pos;

        AtBlock(ServerLevel level, BlockPos pos) {
            super(level);
            this.pos = pos.immutable();
        }

        public BlockPos getPos() {
            return pos;
        }

        public LevelBlock getBlock() {
            return ((LevelKJS) getLevel()).kjs$getBlock(pos);
        }
    }

    @Info("A block that turns into another one.")
    public static final class BlockChange extends AtBlock {
        private final BlockState before;
        private final BlockState after;

        BlockChange(ServerLevel level, BlockPos pos, BlockState before, BlockState after) {
            super(level, pos);
            this.before = before;
            this.after = after;
        }

        public BlockState getBefore() {
            return before;
        }

        public BlockState getAfter() {
            return after;
        }
    }

    @Info("A source of water that has formed.")
    public static final class WaterSource extends AtBlock {
        private final boolean free;

        WaterSource(ServerLevel level, BlockPos pos, boolean free) {
            super(level, pos);
            this.free = free;
        }

        @Info("Whether it has cost nothing of the reserve of its chunk, such as in a river.")
        public boolean isFree() {
            return free;
        }
    }

    @Info("The end of a drought.")
    public static final class DroughtEnded extends InLevel {
        private final boolean byRain;

        DroughtEnded(ServerLevel level, boolean byRain) {
            super(level);
            this.byRain = byRain;
        }

        @Info("Whether rain has ended it.")
        public boolean isByRain() {
            return byRain;
        }
    }

    @Info("Something in one chunk.")
    public static class InChunk extends InLevel {
        private final ChunkPos chunk;

        InChunk(ServerLevel level, ChunkPos chunk) {
            super(level);
            this.chunk = chunk;
        }

        @Info("The chunk, with x and z.")
        public ChunkPos getChunk() {
            return chunk;
        }
    }

    @Info("The air of a chunk has become better or worse.")
    public static final class AirQuality extends InChunk {
        private final String quality;
        private final String previous;

        AirQuality(ServerLevel level, ChunkPos chunk, String previous, String quality) {
            super(level, chunk);
            this.previous = previous;
            this.quality = quality;
        }

        @Info("clear, haze, smog or heavy_smog.")
        public String getQuality() {
            return quality;
        }

        public String getPrevious() {
            return previous;
        }
    }

    @Info("Something that happens to one player.")
    public static class ToPlayer extends InLevel {
        private final ServerPlayer player;

        ToPlayer(ServerPlayer player) {
            super(player.serverLevel());
            this.player = player;
        }

        public ServerPlayer getPlayer() {
            return player;
        }
    }

    @Info("A player feels heat or cold more or less than before.")
    public static final class ExposureStage extends ToPlayer {
        private final String stage;
        private final String previous;
        private final boolean hot;

        ExposureStage(ServerPlayer player, String previous, String stage, boolean hot) {
            super(player);
            this.previous = previous;
            this.stage = stage;
            this.hot = hot;
        }

        @Info("comfortable, noticeable, strong, severe or harmful.")
        public String getStage() {
            return stage;
        }

        public String getPrevious() {
            return previous;
        }

        @Info("Whether it has become worse. Otherwise the player recovers.")
        public boolean isWorse() {
            return RaureifEvents.STAGES.indexOf(stage) > RaureifEvents.STAGES.indexOf(previous);
        }

        @Info("Whether it is heat. Otherwise it is cold.")
        public boolean isHot() {
            return hot;
        }
    }

    @Info("Heat or cold is about to hurt a player.")
    public static final class ExposureDamage extends ToPlayer {
        private final boolean hot;

        ExposureDamage(ServerPlayer player, boolean hot) {
            super(player);
            this.hot = hot;
        }

        @Info("Whether it is heat. Otherwise it is cold.")
        public boolean isHot() {
            return hot;
        }
    }

    @Info("Which temperatures a player can stand. It comes once per second for each player who feels heat and cold, so keep it short.")
    public static final class ComfortRange extends ToPlayer {
        private static final int MOST = 100;

        private double cold;
        private double heat;
        private boolean over;

        ComfortRange(ServerPlayer player) {
            super(player);
        }

        @Info("Degrees Celsius that the player can stand more cold, from -100 to 100. Several scripts add up.")
        public void addColdProtection(Context cx, Object degrees) {
            cold += check(cx, degrees);
        }

        @Info("Degrees Celsius that the player can stand more heat, from -100 to 100. Several scripts add up.")
        public void addHeatProtection(Context cx, Object degrees) {
            heat += check(cx, degrees);
        }

        private double check(Context cx, Object degrees) {
            Arguments args = new Arguments(cx);
            if (over) {
                throw args.error("This is too late. The protection must be added while the event is there, and only counts for one second");
            }
            return args.number(degrees, -MOST, MOST);
        }

        /** A script can keep the event and use it later. */
        void end() {
            over = true;
        }

        double cold() {
            return cold;
        }

        double heat() {
            return heat;
        }
    }
}
