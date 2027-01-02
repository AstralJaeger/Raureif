package io.github.astraljaeger.raureif.kern.api;

import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

/**
 * Everything that heaters, coolers and air conditioners have in common. A block entity holds one, and starts and stops it. So a new
 * device is only a block, its numbers, and something that it runs on. It needs no ticker: Kern lets each device look around every 10
 * seconds, so thousands of them cost hardly anything. On the server only.
 */
@ApiStatus.Experimental
public final class ClimateDevice {
    /** What a device runs on: fuel, energy, or a shaft that turns. */
    public interface Supply {
        /** False while redstone or a computer has switched the device off. */
        boolean isOn();

        /** Whether there is enough to run for so many ticks. Must not change anything. */
        boolean has(int ticks);

        /** Takes what it has used in so many ticks. They are over, so if something is missing by now, it takes what is left. */
        void use(int ticks);
    }

    /** How many times as much a device needs without a closed room around it. */
    public static final int UNCOVERED = 3;

    /** Ticks between two looks. The temperature by day changes slowly, and {@link #look} is there for everything else. */
    @ApiStatus.Internal
    public static final int PAUSE = 200;

    /** For each look at the room. Enough to see its shape, and not too many for a slow computer. */
    private static final int PARTICLES = 120;

    private final int range;
    private final int rangeOutdoors;
    private final int length;
    private Thermostat thermostat;
    private DeviceState state = DeviceState.OFF;

    /** How many times as much as in a closed room it uses since the last look. */
    private int cost = 1;

    /** Null while it is not in a world. */
    @Nullable
    private Run run;

    /** From one start to the next stop. */
    @ApiStatus.Internal
    public final class Run {
        private final ServerLevel level;
        private final BlockPos pos;

        @Nullable
        private final Direction front;

        private final Supply supply;
        private final Runnable afterLook;

        /** Game time of the last look. */
        private long last;

        private boolean isWoken;

        private Run(ServerLevel level, BlockPos pos, @Nullable Direction front, Supply supply, Runnable afterLook) {
            this.level = level;
            this.pos = pos.immutable();
            this.front = front;
            this.supply = supply;
            this.afterLook = afterLook;
            last = level.getGameTime();
        }

        public boolean isOver() {
            return run != this;
        }

        public void look() {
            isWoken = false;
            long now = level.getGameTime();
            int waited = (int) (now - last);
            last = now;
            // As for all block entities, nothing happens at the edge of what is loaded.
            if (level.shouldTickBlocksAt(pos)) {
                ClimateDevice.this.look(this, waited);
                afterLook.run();
            }
        }
    }

    /**
     * @param job what it does at first
     * @param range blocks in a closed room, from 1 to {@value ClimateApi#MAX_HEAT_RADIUS}. Below greenhouse glass, heat always reaches
     *     as far as possible
     * @param rangeOutdoors the same without a closed room
     * @param length blocks of the device itself, upwards, or to its front if it has one. 1 for an ordinary block
     */
    public ClimateDevice(Thermostat.Job job, int range, int rangeOutdoors, int length) {
        thermostat = Thermostat.usual(job);
        this.range = range;
        this.rangeOutdoors = rangeOutdoors;
        this.length = length;
    }

    public Thermostat thermostat() {
        return thermostat;
    }

    /** From a click, a screen or a computer. It counts from the next tick on. */
    public void setThermostat(Thermostat thermostat) {
        this.thermostat = thermostat;
        look();
    }

    /** Makes it look around in the next tick. Call this if something has changed: fuel, redstone, or what it runs on. */
    public void look() {
        if (run != null && !run.isWoken) {
            run.isWoken = true;
            ClimateApi.get().wakeDevice(run.level, run);
        }
    }

    /** The same at once, for example to tell a player who has just clicked. Not from {@link Supply}. */
    public void lookNow() {
        if (run != null) {
            run.look();
        }
    }

    public DeviceState state() {
        return state;
    }

    /**
     * Call this in onLoad of the block entity. At first, it goes on as it was saved, so that nothing freezes until its first look. It
     * looks at no other blocks now, because they could be in a chunk that is not loaded yet.
     *
     * <p>From then on, it looks at the temperature and its room every 10 seconds, takes what it has used since then, and tells its
     * surroundings. Without a closed room, it uses {@value #UNCOVERED} times as much.
     *
     * @param front the side on which it does its job. While it runs, the other side then gives the opposite, like an air conditioner.
     *     Null for a device that does its job in all directions
     * @param afterLook comes after each look, so that the block can show {@link #state}
     */
    public void start(
            ServerLevel level, BlockPos pos, @Nullable Direction front, Supply supply, Runnable afterLook) {
        run = new Run(level, pos, front, supply, afterLook);
        ClimateApi climate = ClimateApi.get();
        tell(climate, run, climate.dayTemperature(level, pos), true);
        climate.startDevice(level, pos, run);
        look(); // soon, because a new one has never looked around
    }

    /** Call this in setRemoved of the block entity. */
    public void stop() {
        if (run != null) {
            ClimateApi.get().setSources(run.level, run.pos);
            run = null;
        }
    }

    private void look(Run run, int waited) {
        // First for the time that is over, or a redstone clock could run it for nothing.
        if (state == DeviceState.RUNNING) {
            run.supply.use(waited * cost);
        }
        ClimateApi climate = ClimateApi.get();
        float outdoors = climate.dayTemperature(run.level, run.pos);
        RoomInfo room = climate.room(run.level, run.pos);
        boolean covered = room == null || room.isCovered();
        cost = covered ? 1 : UNCOVERED;
        boolean on = climate.isActive() && run.supply.isOn();
        state = DeviceState.next(state, thermostat, outdoors, on, run.supply.has(PAUSE * cost));
        tell(climate, run, outdoors, covered);
    }

    private void tell(ClimateApi climate, Run run, float outdoors, boolean covered) {
        Thermostat.Job job = thermostat.job();
        boolean heats = job == Thermostat.Job.HEAT;
        ClimateSource wanted = source(climate, run, heats, covered).length(length);
        if (!state.doesItsJob(job, outdoors)) {
            wanted = wanted.inactive();
        }
        if (run.front == null) {
            climate.setSources(run.level, run.pos, wanted);
            return;
        }
        ClimateSource other = source(climate, run, !heats, covered);
        climate.setSources(
                run.level,
                run.pos,
                wanted.toward(run.front),
                (state == DeviceState.RUNNING ? other : other.inactive()).toward(run.front.getOpposite()));
    }

    private ClimateSource source(ClimateApi climate, Run run, boolean warm, boolean covered) {
        int usual = covered ? range : rangeOutdoors;
        if (!warm) {
            return ClimateSource.cold(usual);
        }
        // Only warm air stays below the glass. So nobody needs fewer coolers there. A device is not its own roof.
        BlockPos top = run.front == null ? run.pos.above(length - 1) : run.pos;
        return ClimateSource.warm(
                covered && climate.hasGreenhouseRoof(run.level, top) ? ClimateApi.MAX_HEAT_RADIUS : usual);
    }

    /** One line for a player: what is set, and what it does. */
    public Component describe() {
        return Component.translatable(
                "device.raureif_kern." + name(thermostat.job()),
                Math.round(thermostat.target()),
                Component.translatable("device.raureif_kern.state." + name(state)));
    }

    /** One line about the room that it warms or cools, and where it is open. */
    public static Component describeRoom(ServerLevel level, BlockPos pos) {
        RoomInfo room = ClimateApi.get().room(level, pos);
        if (room == null) {
            return Component.translatable("room.raureif_kern.unknown");
        }
        if (room.isCovered()) {
            return Component.translatable("room.raureif_kern.covered", room.size());
        }
        BlockPos opening = room.opening();
        return opening == null
                ? Component.translatable("room.raureif_kern.too_large", UNCOVERED)
                : Component.translatable(
                        "room.raureif_kern.open", opening.getX(), opening.getY(), opening.getZ(), UNCOVERED);
    }

    /** Shows one player how far the room goes, or the place where it is open. */
    public static void showRoom(ServerPlayer player, BlockPos pos) {
        ServerLevel level = player.serverLevel();
        RoomInfo room = ClimateApi.get().room(level, pos);
        if (room == null) {
            return;
        }
        BlockPos opening = room.opening();
        if (opening != null) {
            level.sendParticles(
                    player,
                    ParticleTypes.HAPPY_VILLAGER,
                    true,
                    opening.getX() + 0.5,
                    opening.getY() + 0.5,
                    opening.getZ() + 0.5,
                    PARTICLES / 4,
                    0.3,
                    0.3,
                    0.3,
                    0);
            return;
        }
        RandomSource random = level.getRandom();
        int reach = ClimateApi.MAX_HEAT_RADIUS;
        for (int i = 0, shown = 0; i < 40 * PARTICLES && shown < PARTICLES; i++) {
            BlockPos place = pos.offset(
                    random.nextIntBetweenInclusive(-reach, reach),
                    random.nextIntBetweenInclusive(-reach / 2, reach / 2),
                    random.nextIntBetweenInclusive(-reach, reach));
            if (room.contains(place) && level.isLoaded(place) && level.isEmptyBlock(place)) {
                level.sendParticles(
                        player,
                        ParticleTypes.HAPPY_VILLAGER,
                        true,
                        place.getX() + random.nextDouble(),
                        place.getY() + random.nextDouble(),
                        place.getZ() + random.nextDouble(),
                        1,
                        0,
                        0,
                        0,
                        0);
                shown++;
            }
        }
    }

    private static String name(Enum<?> value) {
        return value.name().toLowerCase(Locale.ROOT);
    }

    public void save(CompoundTag tag) {
        tag.putString("state", name(state));
        tag.putString("job", name(thermostat.job()));
        tag.putFloat("target", thermostat.target());
    }

    /** Keeps what is usual if nothing is there. */
    public void load(CompoundTag tag) {
        for (Thermostat.Job job : Thermostat.Job.values()) {
            if (name(job).equals(tag.getString("job"))) {
                setThermostat(Thermostat.usual(job).withTarget(tag.getFloat("target")));
            }
        }
        for (DeviceState saved : DeviceState.values()) {
            if (name(saved).equals(tag.getString("state"))) {
                state = saved;
            }
        }
    }
}
