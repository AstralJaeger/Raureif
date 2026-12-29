package io.github.astraljaeger.raureif.hitze.platform;

import io.github.astraljaeger.raureif.hitze.api.ExposureDamageEvent;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/** Takes health from players in extreme heat and cold, by the same rules as the hunger of the game. */
final class ExposureDamage {
    static final ResourceKey<DamageType> HEAT = type("heat");
    static final ResourceKey<DamageType> COLD = type("cold");

    /** Half a heart. */
    private static final float AMOUNT = 1f;

    private ExposureDamage() {}

    private static ResourceKey<DamageType> type(String name) {
        return ResourceKey.create(
                Registries.DAMAGE_TYPE, ResourceLocation.fromNamespaceAndPath(HitzeMod.ID, name));
    }

    static void hurt(ServerPlayer player, boolean hot) {
        if (!HitzeConfig.DAMAGE.getAsBoolean()
                || !allows(player.level().getDifficulty(), player.getHealth())
                || !hot && isFreezingInPowderSnow(player)) {
            return;
        }
        if (!NeoForge.EVENT_BUS.post(new ExposureDamageEvent(player, hot)).isCanceled()) {
            player.hurt(player.damageSources().source(hot ? HEAT : COLD), AMOUNT);
        }
    }

    /** As for hunger, also for players with more hearts. On Peaceful, hunger does not exist. */
    static boolean allows(Difficulty difficulty, float health) {
        return switch (difficulty) {
            case PEACEFUL -> false;
            case EASY -> health > 10f;
            case NORMAL -> health > 1f;
            case HARD -> true;
        };
    }

    /** The game already takes health for the same reason. */
    private static boolean isFreezingInPowderSnow(ServerPlayer player) {
        return player.isFullyFrozen() && player.canFreeze();
    }

    /**
     * After losing health, a player is safe from weaker hits for half a second. That must not be a way to avoid the hits of
     * others. For the hunger of the game it is, so this is the only difference.
     */
    static void onDamage(LivingIncomingDamageEvent event) {
        DamageSource source = event.getSource();
        if (source.is(HEAT) || source.is(COLD)) {
            event.setInvulnerabilityTicks(0);
        }
    }
}
