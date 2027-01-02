package io.github.astraljaeger.raureif.kern.api;

import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;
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

    /** The same for a device that draws as much as its room needs, see {@link #powered}. All amounts are watts for one tick. */
    public interface PowerSupply {
        /** False while redstone or a computer has switched the device off. */
        boolean isOn();

        /** What is there. A device draws no more than that, so that it lasts until it looks again. */
        long left();

        /** Takes what the device has used. It is over, so if something is missing by now, take what is left. */
        void use(long amount);

        /**
         * For something that nobody can store, such as a shaft that turns. What the device does not need is lost. Call {@link
         * ClimateDevice#look} when it changes.
         *
         * @param watts that come in now
         */
        static PowerSupply steady(BooleanSupplier isOn, IntSupplier watts) {
            return new PowerSupply() {
                @Override
                public boolean isOn() {
                    return isOn.getAsBoolean();
                }

                @Override
                public long left() {
                    return (long) watts.getAsInt() * PAUSE;
                }

                @Override
                public void use(long amount) {}
            };
        }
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

    /** Watts that it can draw, or 0 if it runs by time only. */
    private final int rated;

    /** Watts of heat that it moves for each of them. */
    private final int factor;

    /** Watts since the last look. */
    private int drawn;

    /** Watts that it would draw if it could. */
    private int wanted;

    /** Watts that the room needs altogether. */
    private int needed;

    /** Degrees in the room by day, as far as its devices can do that. */
    private float reached;

    /** Whether it would do more if it had more energy. */
    private boolean isShort;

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

        /** One of these two. */
        @Nullable
        private final Supply supply;

        @Nullable
        private final PowerSupply power;

        private final Runnable afterLook;

        /** Game time of the last look. */
        private long last;

        private boolean isWoken;

        private Run(
                ServerLevel level,
                BlockPos pos,
                @Nullable Direction front,
                @Nullable Supply supply,
                @Nullable PowerSupply power,
                Runnable afterLook) {
            this.level = level;
            this.pos = pos.immutable();
            this.front = front;
            this.supply = supply;
            this.power = power;
            this.afterLook = afterLook;
            last = level.getGameTime();
        }

        public boolean isOver() {
            return run != this;
        }

        /** So that it looks around in the next tick, and only once, however often somebody asks for it. */
        public void wake() {
            if (!isWoken) {
                isWoken = true;
                ClimateApi.get().wakeDevice(level, this);
            }
        }

        /** When it is its turn. */
        public void look() {
            isWoken = false;
            lookNow();
        }

        /** Ticks since the last time that somebody has asked. */
        private int waited() {
            long now = level.getGameTime();
            int waited = (int) (now - last);
            last = now;
            return waited;
        }

        private void lookNow() {
            int waited = waited();
            // As for all block entities, nothing happens at the edge of what is loaded.
            if (level.shouldTickBlocksAt(pos)) {
                if (power == null) {
                    ClimateDevice.this.look(this, waited);
                } else {
                    lookAtPower(this, waited);
                }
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
        this(job, range, rangeOutdoors, length, 0, 1);
    }

    private ClimateDevice(Thermostat.Job job, int range, int rangeOutdoors, int length, int rated, int factor) {
        thermostat = Thermostat.usual(job);
        this.range = range;
        this.rangeOutdoors = rangeOutdoors;
        this.length = length;
        this.rated = rated;
        this.factor = factor;
    }

    /**
     * A device that draws as much as its room really needs: more if it is colder outside, if the room is larger, or if it has more
     * windows, see {@link RoomPower}. Its target is the temperature in the room. If its power is not enough, the room does not get that
     * warm, and below {@value ClimateApi#WARM_ENOUGH} °C, crops and animals notice it. Several of them in a room help each other.
     *
     * @param rated watts that it can draw
     * @param factor watts of heat that it moves for each watt that it draws. 1 for a heater, and more for what cools with a compressor
     */
    public static ClimateDevice powered(
            Thermostat.Job job, int range, int rangeOutdoors, int length, int rated, int factor) {
        return new ClimateDevice(job, range, rangeOutdoors, length, rated, factor);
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
        if (run != null) {
            run.wake();
        }
    }

    /** The same at once, for example to tell a player who has just clicked. Not from {@link Supply}. */
    public void lookNow() {
        if (run != null) {
            run.lookNow();
        }
    }

    public DeviceState state() {
        return state;
    }

    /** Only for {@link #powered}: watts that it can draw. */
    public int rated() {
        return rated;
    }

    /** Only for {@link #powered}: watts that it draws now. */
    public int drawn() {
        return drawn;
    }

    /** Only for {@link #powered}: watts that one device of this kind would have to draw to reach the target alone. */
    public int needed() {
        return needed;
    }

    /** Only for {@link #powered}: watts that it would draw if it could. Less than {@link #needed} if other devices help. */
    public int wanted() {
        return wanted;
    }

    /** Only for {@link #powered}: the temperature in the room by day. */
    public float reached() {
        return reached;
    }

    /** What to tell a player about the room around it. */
    public RoomState room() {
        return RoomState.of(run == null ? null : ClimateApi.get().room(run.level, run.pos));
    }

    /** Only for {@link #powered}: whether it is enough, and if not, why. */
    public Verdict verdict() {
        RoomState room = room();
        if (state == DeviceState.DISABLED) {
            return Verdict.DISABLED;
        }
        if (room == RoomState.UNKNOWN && drawn == 0) {
            return Verdict.MEASURING;
        }
        // In tenths, as players see it.
        int missing = Math.round(thermostat.target() * 10) - Math.round(reached * 10);
        return Verdict.of(
                state != DeviceState.OFF,
                state == DeviceState.EMPTY,
                needed,
                drawn,
                rated,
                thermostat.job() == Thermostat.Job.HEAT ? missing <= 0 : missing >= 0,
                room == RoomState.OPEN);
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
        start(new Run(level, pos, front, supply, null, afterLook));
    }

    /** The same for {@link #powered}. */
    public void start(
            ServerLevel level, BlockPos pos, @Nullable Direction front, PowerSupply power, Runnable afterLook) {
        start(new Run(level, pos, front, null, power, afterLook));
    }

    private void start(Run run) {
        this.run = run;
        ServerLevel level = run.level;
        BlockPos pos = run.pos;
        ClimateApi climate = ClimateApi.get();
        tell(climate, run, climate.dayTemperature(level, pos), true);
        climate.startDevice(level, pos, run);
        look(); // soon, because a new one has never looked around
    }

    /**
     * Only for {@link #powered}: call this when energy has come in. It looks around if that makes a difference, so that a room gets warm
     * soon after somebody has connected a cable.
     */
    public void onEnergy() {
        if (run != null && isShort && run.power.left() / PAUSE > 2L * drawn) {
            look();
        }
    }

    /** Otherwise, the last seconds before a chunk is unloaded would cost nothing. */
    private void settle() {
        if (run != null && run.power != null) {
            run.power.use((long) run.waited() * drawn);
        }
    }

    /** Call this in setRemoved of the block entity. */
    public void stop() {
        if (run != null) {
            settle();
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
        state = climate.isDeviceAllowed(run.level, run.pos)
                ? DeviceState.next(state, thermostat, outdoors, run.supply.isOn(), run.supply.has(PAUSE * cost))
                : DeviceState.DISABLED;
        tell(climate, run, outdoors, covered);
    }

    private void lookAtPower(Run run, int waited) {
        run.power.use((long) waited * drawn);
        ClimateApi climate = ClimateApi.get();
        float outdoors = climate.dayTemperature(run.level, run.pos);
        boolean isAllowed = climate.isDeviceAllowed(run.level, run.pos);
        boolean on = isAllowed && run.power.isOn();
        int available = on ? (int) Math.min(rated, run.power.left() / PAUSE) : 0;
        DeviceState without = on ? DeviceState.EMPTY : isAllowed ? DeviceState.OFF : DeviceState.DISABLED;
        RoomInfo room = climate.room(run.level, run.pos);
        if (room == null) {
            // It goes on as before if it can. Kern wakes it as soon as the room is known.
            if (available == 0) {
                drawn = 0;
                isShort = on;
                state = without;
                tell(climate, run, outdoors, true);
            }
            return;
        }
        boolean heats = thermostat.job() == Thermostat.Job.HEAT;
        double perDegree = RoomPower.ofRoom(room, rangeOutdoors);
        double heat = thermostat.job().isMissing(outdoors, thermostat.target())
                ? RoomPower.needed(perDegree, outdoors, thermostat.target())
                : 0;
        needed = (int) Math.ceil(heat / factor);
        // What others give is there already. So a second device only does what the first one cannot.
        int others = room.watts(heats) - drawn * factor;
        wanted = Math.max(0, (int) Math.ceil((heat - others) / factor));
        drawn = Math.min(wanted, available);
        int total = others + drawn * factor;
        // Rounded, so that 10 degrees are not a little less because of the last digit.
        reached = Math.round(RoomPower.reached(perDegree, outdoors, heats ? total : -total) * 100) / 100f;
        isShort = on && available < rated && (available == 0 || total < heat);
        state = available == 0 ? without : drawn > 0 ? DeviceState.RUNNING : DeviceState.IDLE;
        tell(climate, run, outdoors, room.isCovered());
    }

    /** Also if others do all the work, because it carries the heat further. */
    private boolean helps(float outdoors) {
        if (rated == 0 || state != DeviceState.RUNNING && state != DeviceState.IDLE) {
            return state.doesItsJob(thermostat.job(), outdoors);
        }
        return needed > 0 || thermostat.job().isMild(outdoors);
    }

    private void tell(ClimateApi climate, Run run, float outdoors, boolean covered) {
        boolean heats = thermostat.job() == Thermostat.Job.HEAT;
        ClimateSource wanted = source(climate, run, heats, covered).length(length);
        if (needed > 0) {
            wanted = wanted.reaching(reached, drawn * factor);
        }
        if (!helps(outdoors)) {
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

    /** Before you save your energy, because {@link #powered} takes what it has used until now. */
    public void save(CompoundTag tag) {
        settle();
        tag.putString("state", name(state));
        tag.putString("job", name(thermostat.job()));
        tag.putFloat("target", thermostat.target());
        if (rated > 0) {
            tag.putInt("drawn", drawn);
            tag.putInt("needed", needed);
            tag.putFloat("reached", reached);
        }
    }

    /** Keeps what is usual if nothing is there. */
    public void load(CompoundTag tag) {
        for (Thermostat.Job job : Thermostat.Job.values()) {
            if (name(job).equals(tag.getString("job"))) {
                setThermostat(Thermostat.usual(job).withTarget(tag.getFloat("target")));
            }
        }
        drawn = Math.clamp(tag.getInt("drawn"), 0, rated);
        needed = Math.max(0, tag.getInt("needed"));
        reached = tag.getFloat("reached");
        for (DeviceState saved : DeviceState.values()) {
            if (name(saved).equals(tag.getString("state"))) {
                state = saved;
            }
        }
    }
}
