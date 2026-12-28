package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.wetter.domain.EventNotice;
import io.github.astraljaeger.raureif.wetter.domain.WeatherEvent;
import java.util.Optional;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.codec.NeoForgeStreamCodecs;

/** Tells a client which event to show, or that there is none any more. */
record EventPayload(Optional<EventNotice> notice) implements CustomPacketPayload {
    static final Type<EventPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(WetterMod.ID, "event"));

    static final StreamCodec<FriendlyByteBuf, EventPayload> STREAM_CODEC = StreamCodec.composite(
                    NeoForgeStreamCodecs.<FriendlyByteBuf, WeatherEvent>enumCodec(WeatherEvent.class),
                    EventNotice::type,
                    ByteBufCodecs.VAR_LONG,
                    EventNotice::start,
                    ByteBufCodecs.VAR_LONG,
                    EventNotice::end,
                    EventNotice::new)
            .apply(ByteBufCodecs::optional)
            .map(EventPayload::new, EventPayload::notice);

    @Override
    public Type<EventPayload> type() {
        return TYPE;
    }
}
