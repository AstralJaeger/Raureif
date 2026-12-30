package io.github.astraljaeger.raureif.bruecke.kubejs.platform;

import dev.latvian.mods.kubejs.error.KubeRuntimeException;
import dev.latvian.mods.kubejs.level.LevelBlock;
import dev.latvian.mods.kubejs.script.SourceLine;
import dev.latvian.mods.rhino.Context;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Position;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.Nullable;

/**
 * Checks what a script has given. Anything can come from there. An error ends the function of the script, and KubeJS writes it
 * into its log with the line.
 *
 * @param cx of the script that calls, which knows the line. Null while a script begins to listen: KubeJS finds it then.
 */
record Arguments(@Nullable Context cx) {
    KubeRuntimeException error(String text) {
        return new KubeRuntimeException(text).source(SourceLine.of(cx));
    }

    private KubeRuntimeException wrong(String expected, Object value) {
        return error("Expected " + expected + ", but got " + describe(value));
    }

    private static String describe(Object value) {
        return switch (value) {
            case null -> "null";
            case CharSequence text -> "'" + text + "'";
            default -> value + " (" + value.getClass().getSimpleName() + ")";
        };
    }

    String name(String what, List<String> names, Object value) {
        if (value instanceof CharSequence text && names.contains(text.toString())) {
            return text.toString();
        }
        throw wrong("the name of a " + what + ", one of " + names, value);
    }

    ServerLevel level(Object value) {
        if (value instanceof ServerLevel level) {
            return level;
        }
        throw wrong("a dimension of the server, such as event.level", value);
    }

    ServerPlayer player(Object value) {
        if (value instanceof ServerPlayer player) {
            return player;
        }
        throw wrong("a player on the server, such as event.player", value);
    }

    /** A place in a loaded chunk. Nothing here may load or create chunks. */
    BlockPos pos(ServerLevel level, Object value) {
        BlockPos pos = switch (value) {
            case BlockPos given -> given;
            case LevelBlock block -> block.getPos();
            case Entity entity -> entity.blockPosition();
            case Position given -> BlockPos.containing(number(given.x()), number(given.y()), number(given.z()));
            case List<?> list when list.size() == 3 ->
                BlockPos.containing(number(list.get(0)), number(list.get(1)), number(list.get(2)));
            case null, default -> throw wrong("a place, such as event.block, a player or [x, y, z]", value);
        };
        // Not isLoaded, which is already true while a chunk is still being loaded. Asking would then wait for it.
        if (level.isOutsideBuildHeight(pos)
                || level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) == null) {
            throw error("The place " + pos.toShortString() + " is not loaded, or it is above or below the world");
        }
        return pos;
    }

    double number(Object value) {
        if (value instanceof Number number && Double.isFinite(number.doubleValue())) {
            return number.doubleValue();
        }
        throw wrong("a number", value);
    }

    double number(Object value, double least, double most) {
        double number = number(value);
        if (number < least || number > most) {
            throw error("Expected a number from " + (long) least + " to " + (long) most + ", but got " + number);
        }
        return number;
    }

    boolean yesOrNo(Object value) {
        if (value instanceof Boolean answer) {
            return answer;
        }
        throw wrong("true or false", value);
    }
}
