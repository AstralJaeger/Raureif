package io.github.astraljaeger.raureif.hitze.platform;

import io.github.astraljaeger.raureif.hitze.domain.PlayerExposure;
import io.github.astraljaeger.raureif.hitze.domain.Stage;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;

/**
 * What heat and cold do to a player, apart from the damage. Everything has an ID of its own and multiplies the value, so it
 * adds up with other mods, and nothing is ever saved. Public only because the mixin runs inside a class of the game.
 */
public final class ExposureEffects {
    private static final AttributeModifier SLOWER = new AttributeModifier(
            ResourceLocation.fromNamespaceAndPath(HitzeMod.ID, "cold"),
            -0.1,
            AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    private static final AttributeModifier SLOWER_MINING = new AttributeModifier(
            ResourceLocation.fromNamespaceAndPath(HitzeMod.ID, "exposure"),
            -0.2,
            AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    private static final float HUNGER_IN_THE_HEAT = 1.5f;

    private ExposureEffects() {}

    /** Can be called again without a change. */
    static void apply(ServerPlayer player, PlayerExposure exposure) {
        Stage stage = exposure.stage();
        set(player, Attributes.MOVEMENT_SPEED, SLOWER, !exposure.isHot() && stage.isAtLeast(Stage.STRONG));
        set(player, Attributes.BLOCK_BREAK_SPEED, SLOWER_MINING, stage.isAtLeast(Stage.SEVERE));
    }

    private static void set(
            ServerPlayer player, Holder<Attribute> attribute, AttributeModifier modifier, boolean wanted) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance == null || instance.hasModifier(modifier.id()) == wanted) {
            return;
        }
        if (wanted) {
            instance.addTransientModifier(modifier);
        } else {
            instance.removeModifier(modifier.id());
        }
    }

    /**
     * Called by the mixin whenever a player gets hungry from running, jumping, mining or fighting.
     *
     * @return the exhaustion that counts
     */
    public static float exhaustion(Player player, float exhaustion) {
        PlayerExposure exposure = player instanceof ServerPlayer ? player.getExistingDataOrNull(ExposureData.TYPE) : null;
        return exposure != null
                        && exposure.isHot()
                        && exposure.stage().isAtLeast(Stage.STRONG)
                        && Exposures.INSTANCE.affects((ServerPlayer) player)
                ? exhaustion * HUNGER_IN_THE_HEAT
                : exhaustion;
    }
}
