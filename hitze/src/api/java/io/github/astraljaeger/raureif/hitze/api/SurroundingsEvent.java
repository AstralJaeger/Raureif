package io.github.astraljaeger.raureif.hitze.api;

import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.Event;
import org.jetbrains.annotations.ApiStatus;

/**
 * Fired on the game event bus to ask what shelters or warms a player or an animal, if it is not a block in the world. For
 * example the wagon of a train, or a tent that is an entity. Everything that blocks do already counts without this event.
 *
 * <p>Only on the server, on its thread, and never while Raureif or everything that asks is switched off. It comes at most
 * once per second for each player who feels heat and cold, every 40 seconds for an animal that grows up or has bred, and
 * each time a player uses {@code /raureif warmth} or an advancement asks. It does not come where it could make no
 * difference, such as below a roof of blocks in mild weather. So a listener must be fast and must not count how often it is
 * called.
 *
 * <p>Nothing is remembered: a listener that adds nothing the next time ends its shelter.
 */
@ApiStatus.Experimental
public final class SurroundingsEvent extends Event {
    /** Blocks between somebody and a heat source, in a straight line between the middles of the blocks, as in the world. */
    public static final int HEAT_RADIUS = 8;

    private final LivingEntity entity;
    private boolean roof;
    private boolean heat;

    @ApiStatus.Internal
    public SurroundingsEvent(LivingEntity entity) {
        this.entity = entity;
    }

    /** A player or an animal. */
    public LivingEntity getEntity() {
        return entity;
    }

    /**
     * There is a roof above. It counts like one of blocks, so it does nothing in a dimension with a ceiling such as the
     * Nether, and below y = 40 it is as mild as in a cellar.
     */
    public void addRoof() {
        roof = true;
    }

    /** There is a heat source within {@value #HEAT_RADIUS} blocks. It keeps the cold away and never makes it too hot. */
    public void addHeatSource() {
        heat = true;
    }

    /** So far. Other listeners can still add one. */
    public boolean hasRoof() {
        return roof;
    }

    /** So far. Other listeners can still add one. */
    public boolean hasHeatSource() {
        return heat;
    }
}
