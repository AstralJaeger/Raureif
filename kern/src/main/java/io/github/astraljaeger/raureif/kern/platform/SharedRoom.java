package io.github.astraljaeger.raureif.kern.platform;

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
    public boolean contains(BlockPos pos) {
        return room.at(pos.getX(), pos.getY(), pos.getZ()) != Room.OUTSIDE;
    }
}
