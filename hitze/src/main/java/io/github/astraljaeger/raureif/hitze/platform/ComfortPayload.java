package io.github.astraljaeger.raureif.hitze.platform;

import io.github.astraljaeger.raureif.hitze.api.ComfortRange;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Tells a client which temperatures its player can stand, in whole degrees.
 *
 * @param counts whether heat and cold matter to the player now. Otherwise the client shows nothing about protection, and the
 *     other two are 0.
 */
record ComfortPayload(boolean counts, byte coldest, byte hottest) implements CustomPacketPayload {
    static final Type<ComfortPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(HitzeMod.ID, "comfort"));

    static final StreamCodec<FriendlyByteBuf, ComfortPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL,
            ComfortPayload::counts,
            ByteBufCodecs.BYTE,
            ComfortPayload::coldest,
            ByteBufCodecs.BYTE,
            ComfortPayload::hottest,
            ComfortPayload::new);

    /** What a client assumes as long as it has not been told anything. */
    static final ComfortPayload NONE = new ComfortPayload(false, (byte) 0, (byte) 0);

    static ComfortPayload of(ComfortRange range) {
        return new ComfortPayload(true, (byte) WarmthTexts.coldest(range), (byte) WarmthTexts.hottest(range));
    }

    @Override
    public Type<ComfortPayload> type() {
        return TYPE;
    }
}
