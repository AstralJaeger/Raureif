package io.github.astraljaeger.raureif.hitze.example;

import io.github.astraljaeger.raureif.hitze.api.ComfortRangeEvent;
import io.github.astraljaeger.raureif.hitze.api.ExposureApi;
import io.github.astraljaeger.raureif.hitze.api.ExposureDamageEvent;
import io.github.astraljaeger.raureif.hitze.api.ExposureStage;
import io.github.astraljaeger.raureif.hitze.api.ExposureStageChangedEvent;
import io.github.astraljaeger.raureif.hitze.api.SurroundingsEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;

/** The example in the wiki, and nothing else, so that a test proves that it works. */
// In the constructor of your mod, if Hitze is loaded: NeoForge.EVENT_BUS.register(ExposureExample.class);
public final class ExposureExample {
    /** A hint above the hotbar when the cold begins to slow a player down. */
    @SubscribeEvent
    public static void onStageChanged(ExposureStageChangedEvent event) {
        if (!event.isHot()
                && event.getPrevious() == ExposureStage.NOTICEABLE
                && event.getCurrent() == ExposureStage.STRONG) {
            event.getPlayer().displayClientMessage(Component.literal("Find some warmth!"), true);
        }
    }

    /** Somebody who holds a blaze rod loses no health to the cold. */
    @SubscribeEvent
    public static void onDamage(ExposureDamageEvent event) {
        if (!event.isHot() && event.getPlayer().isHolding(Items.BLAZE_ROD)) {
            event.setCanceled(true);
        }
    }

    /** A suit that protects better the more energy it has. If it only needs some, the data map can do that without code. */
    @SubscribeEvent
    public static void onComfortRange(ComfortRangeEvent event) {
        ItemStack suit = event.getPlayer().getItemBySlot(EquipmentSlot.CHEST);
        IEnergyStorage energy = suit.getCapability(Capabilities.EnergyStorage.ITEM);
        if (energy != null && energy.getMaxEnergyStored() > 0) {
            float charge = (float) energy.getEnergyStored() / energy.getMaxEnergyStored();
            event.addColdProtection(34 * charge);
            event.addHeatProtection(28 * charge);
        }
    }

    /** An umbrella, here a large leaf. Whoever holds it has a roof above, also an animal that carries one. */
    @SubscribeEvent
    public static void onSurroundings(SurroundingsEvent event) {
        if (event.getEntity().isHolding(Items.BIG_DRIPLEAF)) {
            event.addRoof();
        }
    }

    /** For a thermometer: how far a player is from comfort, from 0 to 15. */
    public static int needle(ServerPlayer player) {
        return Math.round(Math.abs(ExposureApi.get().exposure(player)) / 100 * 15);
    }
}
