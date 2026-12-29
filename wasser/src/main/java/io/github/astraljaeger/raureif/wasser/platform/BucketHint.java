package io.github.astraljaeger.raureif.wasser.platform;

import java.util.Locale;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.codec.NeoForgeStreamCodecs;

/**
 * What a player should know who fills a bucket. The client decides whether to show it.
 *
 * @param percent of the water of this chunk that is left
 */
record BucketHint(Kind kind, int percent) implements CustomPacketPayload {
    enum Kind {
        /** Not much is left. */
        LOW,
        /** Nothing is left, but it comes back with time. */
        EMPTY,
        /** Nothing comes back until it rains. */
        DROUGHT
    }

    static final Type<BucketHint> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(WasserMod.ID, "bucket_hint"));

    static final StreamCodec<FriendlyByteBuf, BucketHint> STREAM_CODEC = StreamCodec.composite(
            NeoForgeStreamCodecs.enumCodec(Kind.class),
            BucketHint::kind,
            ByteBufCodecs.VAR_INT,
            BucketHint::percent,
            BucketHint::new);

    Component text() {
        return Component.translatable("message.raureif_wasser.bucket." + kind.name().toLowerCase(Locale.ROOT), percent);
    }

    @Override
    public Type<BucketHint> type() {
        return TYPE;
    }
}
