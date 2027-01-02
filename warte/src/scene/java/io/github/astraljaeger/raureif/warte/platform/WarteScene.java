package io.github.astraljaeger.raureif.warte.platform;

import io.github.astraljaeger.raureif.warte.domain.Reach;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/** What only this mod knows when somebody wants to take a picture. For the project "pictures". */
public final class WarteScene {
    private WarteScene() {}

    /** As if the station had watched the sky for three days already. Only on the server thread. */
    public static void letItLearn(ServerLevel level, BlockPos station) {
        StationBlockEntity watching = (StationBlockEntity) level.getBlockEntity(station);
        watching.watchSince(level.getGameTime() - 3 * Reach.DAY);
        watching.look(level);
    }
}
