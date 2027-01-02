package io.github.astraljaeger.raureif.kern.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateSource;
import io.github.astraljaeger.raureif.kern.api.RoomInfo;
import io.github.astraljaeger.raureif.kern.domain.Room;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import org.jetbrains.annotations.Nullable;

/** A room with everybody who uses it. */
final class SharedRoom implements RoomInfo {
    final Room room;
    final List<Outlet> users = new ArrayList<>(2);

    /** Game time at which it is looked at again, in case that nobody has heard of a change. */
    final long expires;

    /**
     * Degrees that weak devices reach together, or NaN. All of them say it at each look, and the last one knows best. So nobody has to
     * wait until the others look around too.
     */
    private float warmth = Float.NaN;

    private float coolness = Float.NaN;

    /** Something has changed, so nobody else may move in. */
    boolean old;

    SharedRoom(Room room, long expires) {
        this.room = room;
        this.expires = expires;
    }

    @Override
    public boolean isCovered() {
        return room.isCovered();
    }

    @Override
    public int size() {
        return room.size();
    }

    @Override
    public int loss() {
        return room.loss();
    }

    @Override
    @Nullable
    public BlockPos opening() {
        int[] opening = room.opening();
        return opening == null ? null : new BlockPos(opening[0], opening[1], opening[2]);
    }

    @Override
    public int watts(boolean warm) {
        int watts = 0;
        for (int i = 0; i < users.size(); i++) {
            ClimateSource source = users.get(i).source;
            watts += source.isActive() && source.isWarm() == warm ? source.watts() : 0;
        }
        return watts;
    }

    void onSource(ClimateSource source) {
        if (Float.isFinite(source.limit())) {
            if (source.isWarm()) {
                warmth = source.limit();
            } else {
                coolness = source.limit();
            }
        }
    }

    /** What a source of this room reaches. */
    float limit(ClimateSource source) {
        float together = source.isWarm() ? warmth : coolness;
        return Float.isFinite(source.limit()) && Float.isFinite(together) ? together : source.limit();
    }

    @Override
    public boolean contains(BlockPos pos) {
        return room.at(pos.getX(), pos.getY(), pos.getZ()) != Room.OUTSIDE;
    }
}
