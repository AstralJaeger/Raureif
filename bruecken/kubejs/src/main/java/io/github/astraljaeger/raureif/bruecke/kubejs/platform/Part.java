package io.github.astraljaeger.raureif.bruecke.kubejs.platform;

import io.github.astraljaeger.raureif.kern.api.Guard;
import java.util.function.Consumer;
import net.neoforged.bus.api.Event;
import net.neoforged.neoforge.common.NeoForge;

/**
 * The events of one Raureif mod for scripts. Switches itself off if KubeJS has changed. Errors of scripts never get here,
 * because KubeJS catches them. There is no setting: without a script, nothing happens.
 */
final class Part {
    private final Guard guard;

    Part(String name) {
        guard = new Guard(BrueckeKubeJsMod.NAME, name, () -> true);
    }

    boolean isOn() {
        return guard.isOn();
    }

    /** Only once in the life of the game. Scripts come and go with each world and each {@code /reload}, this does not. */
    <E extends Event> void listen(Class<E> type, Consumer<E> pass) {
        NeoForge.EVENT_BUS.addListener(type, event -> guard.run(() -> pass.accept(event)));
    }
}
