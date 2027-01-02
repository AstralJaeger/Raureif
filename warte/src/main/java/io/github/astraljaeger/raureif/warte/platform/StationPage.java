package io.github.astraljaeger.raureif.warte.platform;

import io.github.astraljaeger.raureif.kern.api.Forecast;
import io.github.astraljaeger.raureif.warte.domain.Days;
import io.github.astraljaeger.raureif.warte.domain.Distance;
import io.github.astraljaeger.raureif.warte.domain.Reach;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * What a player sees on a station, as it was at the click. So nothing has to be sent afterwards, and a client has nothing to send back.
 *
 * @param days three pictures: today, tomorrow and the day after
 * @param sight how far it sees
 */
record StationPage(List<Day> days, List<Component> sight, boolean hasBarometer, boolean hasSignal) implements CustomPacketPayload {
    static final Type<StationPage> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(WarteMod.ID, "page"));

    private static final StreamCodec<RegistryFriendlyByteBuf, List<Component>> LINES =
            ComponentSerialization.STREAM_CODEC.apply(ByteBufCodecs.list());

    /**
     * @param picture a sprite
     * @param usual the one to show if a resource pack or another mod has no such picture
     * @param isHazy whether the station does not see all of this day
     * @param passesBy whether what the picture shows does not come here
     * @param hasMore whether there is more than the picture shows
     */
    record Day(
            ResourceLocation picture,
            ResourceLocation usual,
            boolean isHazy,
            boolean passesBy,
            boolean hasMore,
            List<Component> lines) {
        private static final StreamCodec<RegistryFriendlyByteBuf, Day> STREAM_CODEC = StreamCodec.composite(
                ResourceLocation.STREAM_CODEC, Day::picture,
                ResourceLocation.STREAM_CODEC, Day::usual,
                ByteBufCodecs.BOOL, Day::isHazy,
                ByteBufCodecs.BOOL, Day::passesBy,
                ByteBufCodecs.BOOL, Day::hasMore,
                LINES, Day::lines,
                Day::new);

        private static Day plain(String picture, boolean isHazy, Component... lines) {
            return new Day(sprite(picture), sprite(picture), isHazy, false, false, List.of(lines));
        }
    }

    static final StreamCodec<RegistryFriendlyByteBuf, StationPage> STREAM_CODEC = StreamCodec.composite(
            Day.STREAM_CODEC.apply(ByteBufCodecs.list(Days.SHOWN)), StationPage::days,
            LINES, StationPage::sight,
            ByteBufCodecs.BOOL, StationPage::hasBarometer,
            ByteBufCodecs.BOOL, StationPage::hasSignal,
            StationPage::new);

    @Override
    public Type<StationPage> type() {
        return TYPE;
    }

    static void show(ServerPlayer player, StationReading reading) {
        // Machines of other mods click too. Their players have no connection that one could ask for the channel.
        if (!player.isFakePlayer() && player.connection.hasChannel(TYPE)) {
            PacketDistributor.sendToPlayer(player, of(reading));
        }
    }

    private static Component text(String key, Object... arguments) {
        return Component.translatable("screen.raureif_warte." + key, arguments);
    }

    private static String key(Enum<?> value) {
        return value.name().toLowerCase(Locale.ROOT);
    }

    private static ResourceLocation sprite(String name) {
        return ResourceLocation.fromNamespaceAndPath(WarteMod.ID, "sky/" + name);
    }

    static StationPage of(StationReading reading) {
        if (reading.status() != StationReading.Status.WATCHING) {
            String why = key(reading.status());
            Day blind = Day.plain(why, false, text("blind." + why));
            return new StationPage(
                    List.of(blind, blind, blind),
                    List.of(text(reading.hasBarometer() ? "has_barometer" : "barometer")),
                    reading.hasBarometer(),
                    false);
        }
        return new StationPage(
                reading.days().stream().map(day -> day(reading, day)).toList(), sight(reading), reading.hasBarometer(), reading.hasSignal());
    }

    private static Day day(StationReading reading, StationReading.Day day) {
        boolean isHazy = day.sight() == Days.Sight.PART;
        if (day.shares().isEmpty()) {
            return switch (day.sight()) {
                case WHOLE -> Day.plain("calm", false, text("calm"));
                case PART -> Day.plain("calm", true, text("calm_so_far"), text("part"));
                case NONE -> Day.plain("fogged", false, text("fog"), limit(reading));
            };
        }
        List<Component> lines = new ArrayList<>();
        boolean isUnsure = false;
        for (StationReading.Share each : day.shares()) {
            Component line = line(each);
            if (!lines.contains(line)) {
                lines.add(line);
            }
            isUnsure |= each.outlook().distance() == Distance.LATER;
        }
        if (isUnsure) {
            lines.add(text("unsure"));
        }
        if (isHazy) {
            lines.add(text("part"));
        }
        StationReading.Outlook first = day.shares().getFirst().outlook();
        ResourceLocation usual = sprite(kind(first.kind()));
        ResourceLocation id = first.id();
        return new Day(
                id == null ? usual : sprite(id.getNamespace() + "/" + id.getPath()),
                usual,
                isHazy,
                !first.reachesHere(),
                day.shares().size() > 1,
                lines);
    }

    private static Component line(StationReading.Share share) {
        StationReading.Outlook outlook = share.outlook();
        if (outlook.distance() != Distance.LATER) {
            String when = !outlook.reachesHere() ? "elsewhere" : share.goesOn() ? "goes_on" : key(outlook.distance());
            return text("outlook." + when, outlook.name());
        }
        Component what = text("later." + (share.goesOn() ? "goes_on" : kind(outlook.kind())));
        return outlook.reachesHere() ? what : what.copy().append(" ").append(text("passes_by"));
    }

    private static String kind(Forecast.Kind kind) {
        return switch (kind) {
            case COLD -> "cold";
            case HEAT -> "heat";
            default -> "storm";
        };
    }

    /** Why it does not see farther. */
    private static Component limit(StationReading reading) {
        return text(!reading.isFarthest() ? "learning" : reading.hasBarometer() ? "farthest" : "barometer");
    }

    private static List<Component> sight(StationReading reading) {
        Component reach = text("reach", text("reach." + reach(reading.reach())));
        return reading.isFarthest() && reading.hasBarometer() ? List.of(reach) : List.of(reach, limit(reading));
    }

    /** In words, and never more than it is. */
    private static String reach(long ticks) {
        long days = ticks / Reach.DAY;
        return days >= 3 ? "three_days" : days == 2 ? "two_days" : days == 1 ? "a_day" : ticks >= Reach.DAY / 2 ? "half_a_day" : "less";
    }
}
