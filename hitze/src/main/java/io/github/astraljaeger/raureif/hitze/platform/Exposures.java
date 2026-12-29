package io.github.astraljaeger.raureif.hitze.platform;

import io.github.astraljaeger.raureif.hitze.api.ComfortRange;
import io.github.astraljaeger.raureif.hitze.api.ExposureStage;
import io.github.astraljaeger.raureif.hitze.api.ExposureStageChangedEvent;
import io.github.astraljaeger.raureif.hitze.domain.PlayerExposure;
import io.github.astraljaeger.raureif.hitze.domain.Stage;
import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Keeps the exposure of all players up to date. It looks once per second at each of them, and in every tick whether somebody
 * must not be affected any more.
 */
final class Exposures {
    static final Exposures INSTANCE = new Exposures(ClimateApi.get());

    /** Of a bottle with nothing but water. */
    private static final float WATER_BOTTLE = 25f;

    private final ClimateApi climate;
    private final Surroundings surroundings;

    Exposures(ClimateApi climate) {
        this.climate = climate;
        surroundings = new Surroundings(climate);
    }

    /** The only place that decides whether players feel anything in this game. Only for the server, see {@link ClientComfort}. */
    boolean isOn() {
        return climate.isActive()
                && switch (HitzeConfig.MODE.get()) {
                    case AUTO -> !OtherTemperatureMods.isAnyInstalled();
                    case ON -> true;
                    case OFF -> false;
                };
    }

    /** Whether heat and cold matter to a player. Machines of other mods can act as players, but feel nothing. */
    boolean affects(ServerPlayer player) {
        return isOn() && player.isAlive() && !player.isFakePlayer() && player.gameMode.isSurvival();
    }

    Surroundings surroundings() {
        return surroundings;
    }

    void onPlayerTick(PlayerTickEvent.Post event) {
        // Machines feel nothing, and have no connection to ask or to tell something.
        if (!(event.getEntity() instanceof ServerPlayer player) || player.isFakePlayer()) {
            return;
        }
        if (climate.isActive()) {
            tick(player);
        } else {
            // Saved data must stay as it is while Raureif is off, but the client has to know it.
            ExposureSync.INSTANCE.update(player, ComfortPayload.OFF);
        }
    }

    private void tick(ServerPlayer player) {
        // The game still ticks a player who watches the credits after the End, and copies this body afterwards.
        if (player.isRemoved()) {
            return;
        }
        if (!affects(player)) {
            clear(player);
            ExposureSync.INSTANCE.update(player, isOn() ? ComfortPayload.NONE : ComfortPayload.OFF);
        } else {
            boolean isStep = (player.tickCount + player.getId()) % PlayerExposure.TICKS_PER_STEP == 0;
            // A client that still believes that Hitze is off must not wait for the next step.
            if (isStep || ExposureSync.INSTANCE.isToldOff(player)) {
                ComfortRange range = Surroundings.comfortRange(player);
                ExposureSync.INSTANCE.update(player, ComfortPayload.of(range));
                if (isStep && player.serverLevel().tickRateManager().runsNormally()) {
                    advance(player, range);
                }
            }
        }
        ExposureSync.INSTANCE.update(player);
    }

    private void advance(ServerPlayer player, ComfortRange range) {
        PlayerExposure exposure = player.getData(ExposureData.TYPE);
        Stage before = exposure.stage();
        boolean hot = exposure.isHot();
        float discomfort = exposure.protectedTicks() > 0 ? 0f : surroundings.discomfort(player, range);
        float danger = discomfort == 0
                ? 0f
                : climate.dangerousOffset(player.serverLevel(), player.blockPosition());
        exposure.advance(discomfort, danger, (float) HitzeConfig.RATE.getAsDouble());
        ExposureEffects.apply(player, exposure);
        reach(player, before, exposure, hot);
        // Last, because it can end everything. A listener may have done so already.
        if (exposure.isHarmDue()) {
            ExposureDamage.hurt(player, exposure.isHot());
        }
    }

    /** At once, and not only with the next look at the player. */
    void clear(ServerPlayer player) {
        PlayerExposure exposure = player.getExistingDataOrNull(ExposureData.TYPE);
        if (exposure == null || exposure.isClear()) {
            return;
        }
        Stage before = exposure.stage();
        boolean hot = exposure.isHot();
        exposure.clear();
        ExposureEffects.apply(player, exposure);
        report(player, before, exposure, hot);
    }

    /** By heat, cold or what helps against them. Only that counts for advancements. */
    private static void reach(ServerPlayer player, Stage before, PlayerExposure exposure, boolean wasHot) {
        Stage now = exposure.stage();
        boolean hot = isHot(now, exposure, wasHot);
        report(player, before, exposure, wasHot);
        ExposureTrigger.INSTANCE.trigger(player, publicStage(before), publicStage(now), hot);
    }

    private static void report(ServerPlayer player, Stage before, PlayerExposure exposure, boolean wasHot) {
        Stage now = exposure.stage();
        if (now != before) {
            NeoForge.EVENT_BUS.post(new ExposureStageChangedEvent(
                    player, publicStage(before), publicStage(now), isHot(now, exposure, wasHot)));
        }
    }

    /** Somebody who is comfortable again is neither hot nor cold, so what was before counts. */
    private static boolean isHot(Stage now, PlayerExposure exposure, boolean wasHot) {
        return now == Stage.COMFORTABLE ? wasHot : exposure.isHot();
    }

    static ExposureStage publicStage(Stage stage) {
        return ExposureStage.valueOf(stage.name());
    }

    // Must be the last to listen, because others can still prevent both.

    void onDeath(LivingDeathEvent event) {
        clearNow(event.getEntity());
    }

    void onGameModeChange(PlayerEvent.PlayerChangeGameModeEvent event) {
        if (!event.getNewGameMode().isSurvival()) {
            clearNow(event.getEntity());
        }
    }

    private void clearNow(LivingEntity entity) {
        if (entity instanceof ServerPlayer player && climate.isActive()) {
            clear(player);
        }
    }

    void onDrink(LivingEntityUseItemEvent.Finish event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !isWaterBottle(event.getItem()) || !affects(player)) {
            return;
        }
        PlayerExposure exposure = player.getExistingDataOrNull(ExposureData.TYPE);
        if (exposure != null && exposure.isHot()) {
            Stage before = exposure.stage();
            exposure.coolDown(WATER_BOTTLE);
            ExposureEffects.apply(player, exposure);
            reach(player, before, exposure, true);
        }
    }

    private static boolean isWaterBottle(ItemStack stack) {
        return stack.is(Items.POTION)
                && stack.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY)
                        .is(Potions.WATER);
    }
}
