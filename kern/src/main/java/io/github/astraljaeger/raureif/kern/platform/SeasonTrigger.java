package io.github.astraljaeger.raureif.kern.platform;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.astraljaeger.raureif.kern.api.Season;
import io.github.astraljaeger.raureif.kern.api.SeasonInfo;
import java.util.List;
import java.util.Optional;
import net.minecraft.advancements.critereon.ContextAwarePredicate;
import net.minecraft.advancements.critereon.EntityPredicate;
import net.minecraft.advancements.critereon.MinMaxBounds;
import net.minecraft.advancements.critereon.SimpleCriterionTrigger;
import net.minecraft.server.level.ServerPlayer;

/**
 * Lets advancements ask for the date. It fires right after a player has joined and when the date changes, so once per day. Players are
 * not asked for anything else, because the season is the same wherever they are.
 */
final class SeasonTrigger extends SimpleCriterionTrigger<SeasonTrigger.Conditions> {
    static final SeasonTrigger INSTANCE = new SeasonTrigger();

    private SeasonTrigger() {}

    void trigger(ServerPlayer player, SeasonInfo date) {
        trigger(player, conditions -> conditions.matches(date));
    }

    @Override
    public Codec<Conditions> codec() {
        return Conditions.CODEC;
    }

    /**
     * What is left out does not matter.
     *
     * @param day of the season, from 1 on
     */
    record Conditions(Optional<ContextAwarePredicate> player, Optional<Season> season, MinMaxBounds.Ints day)
            implements SimpleInstance {
        private static final Codec<MinMaxBounds.Ints> DAY = StrictCodec.of(
                MinMaxBounds.Ints.CODEC.validate(Conditions::checkDay), List.of("min", "max"));

        private static final Codec<Conditions> CODEC = StrictCodec.of(
                RecordCodecBuilder.create(instance -> instance.group(
                                EntityPredicate.ADVANCEMENT_CODEC
                                        .optionalFieldOf("player")
                                        .forGetter(Conditions::player),
                                StrictCodec.oneOf(Season.class)
                                        .optionalFieldOf("season")
                                        .forGetter(Conditions::season),
                                DAY.optionalFieldOf("day", MinMaxBounds.Ints.ANY).forGetter(Conditions::day))
                        .apply(instance, Conditions::new)),
                List.of("player", "season", "day"));

        /** Otherwise it would never match, without a message. */
        private static DataResult<MinMaxBounds.Ints> checkDay(MinMaxBounds.Ints day) {
            int first = day.min().orElse(1);
            int last = day.max().orElse(Integer.MAX_VALUE);
            return first >= 1 && first <= last
                    ? DataResult.success(day)
                    : DataResult.error(() -> "Days start at 1, and the lower one must come first: " + first + " to " + last);
        }

        private boolean matches(SeasonInfo date) {
            return (season.isEmpty() || season.get() == date.season()) && day.matches(date.dayOfSeason());
        }
    }
}
