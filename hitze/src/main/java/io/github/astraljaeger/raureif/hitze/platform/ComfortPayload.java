package io.github.astraljaeger.raureif.hitze.platform;

import io.github.astraljaeger.raureif.hitze.api.ComfortRange;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.codec.NeoForgeStreamCodecs;

/**
 * Tells a client which temperatures its player can stand, in whole degrees. Both are 0 unless heat and cold matter to the
 * player now.
 */
record ComfortPayload(State state, byte coldest, byte hottest) implements CustomPacketPayload {
    enum State {
        /** Nobody feels heat and cold on this server, so linings do nothing. */
        OFF,
        /** Others can feel them, but not this player now, such as in Creative. */
        NOT_NOW,
        COUNTS
    }

    static final Type<ComfortPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(HitzeMod.ID, "comfort"));

    static final StreamCodec<FriendlyByteBuf, ComfortPayload> STREAM_CODEC = StreamCodec.composite(
            NeoForgeStreamCodecs.enumCodec(State.class),
            ComfortPayload::state,
            ByteBufCodecs.BYTE,
            ComfortPayload::coldest,
            ByteBufCodecs.BYTE,
            ComfortPayload::hottest,
            ComfortPayload::new);

    static final ComfortPayload OFF = new ComfortPayload(State.OFF, (byte) 0, (byte) 0);

    /** Also what a client assumes as long as it has not been told anything. */
    static final ComfortPayload NONE = new ComfortPayload(State.NOT_NOW, (byte) 0, (byte) 0);

    static ComfortPayload of(ComfortRange range) {
        return new ComfortPayload(State.COUNTS, (byte) WarmthTexts.coldest(range), (byte) WarmthTexts.hottest(range));
    }

    /** Whether heat and cold matter to the player now. Otherwise the client shows no degrees. */
    boolean counts() {
        return state == State.COUNTS;
    }

    boolean isOff() {
        return state == State.OFF;
    }

    @Override
    public Type<ComfortPayload> type() {
        return TYPE;
    }
}
