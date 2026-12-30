package io.github.astraljaeger.raureif.bruecke.create.platform;

import io.github.astraljaeger.raureif.hitze.api.SurroundingsEvent;
import io.github.astraljaeger.raureif.kern.api.Guard;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

/** The part for Hitze: roofs and heat sources on contraptions. Only loaded if Hitze is installed. */
final class Shelter {
    static final Guard GUARD =
            new Guard(BrueckeCreateMod.NAME, "roofs and heat sources on contraptions", BrueckeCreateConfig.SHELTER);

    private Shelter() {}

    static void register() {
        NeoForge.EVENT_BUS.addListener((EntityJoinLevelEvent event) -> {
            if (!event.getLevel().isClientSide()) {
                // Also while the setting is off, or contraptions would be unknown when somebody switches it on.
                GUARD.keepUp(() -> Contraptions.onJoin(event.getEntity()));
            }
        });
        NeoForge.EVENT_BUS.addListener((SurroundingsEvent event) -> GUARD.run(() -> Contraptions.addTo(event)));
    }
}
