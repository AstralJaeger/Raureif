package io.github.astraljaeger.raureif.kern.platform;

import io.github.astraljaeger.raureif.kern.domain.CalendarDate;
import io.github.astraljaeger.raureif.kern.domain.Season;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.codec.NeoForgeStreamCodecs;

/** Tells a client the current date. */
record CalendarPayload(CalendarDate date) implements CustomPacketPayload {
    static final Type<CalendarPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(KernMod.ID, "calendar"));

    static final StreamCodec<FriendlyByteBuf, CalendarPayload> STREAM_CODEC = StreamCodec.composite(
                    ByteBufCodecs.VAR_LONG,
                    CalendarDate::year,
                    NeoForgeStreamCodecs.<FriendlyByteBuf, Season>enumCodec(Season.class),
                    CalendarDate::season,
                    ByteBufCodecs.VAR_INT,
                    CalendarDate::dayOfSeason,
                    ByteBufCodecs.VAR_INT,
                    CalendarDate::seasonLength,
                    CalendarDate::new)
            .map(CalendarPayload::new, CalendarPayload::date);

    @Override
    public Type<CalendarPayload> type() {
        return TYPE;
    }
}
