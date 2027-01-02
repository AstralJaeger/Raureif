package io.github.astraljaeger.raureif.warte.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.api.SeasonInfo;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/** Shows the season and the day, and nothing else. */
final class CalendarItem extends Item {
    CalendarItem(Properties properties) {
        super(properties);
    }

    /** @param date null while Raureif is switched off, and on a client that has just joined */
    private static Component date(@Nullable SeasonInfo date) {
        return date == null
                ? Component.translatable("item.raureif_warte.calendar.blank")
                : Component.translatable(
                        "item.raureif_warte.calendar.date",
                        Component.translatable("season.raureif_kern." + date.season().name().toLowerCase(Locale.ROOT)),
                        date.dayOfSeason());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(date(ClimateApi.get().clientSeason()).copy().withStyle(ChatFormatting.GRAY));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (level instanceof ServerLevel server) {
            player.displayClientMessage(date(ClimateApi.get().season(server)), true);
        }
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
    }

    /** Which of its pictures it shows: 0 without a date, then one more for each season. */
    static float picture() {
        SeasonInfo date = ClimateApi.get().clientSeason();
        return date == null ? 0 : date.season().ordinal() + 1;
    }
}
