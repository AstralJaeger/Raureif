package io.github.astraljaeger.raureif.bruecke.kubejs.platform;

import dev.latvian.mods.kubejs.event.EventGroupRegistry;
import dev.latvian.mods.kubejs.plugin.KubeJSPlugin;
import dev.latvian.mods.kubejs.script.BindingRegistry;
import io.github.astraljaeger.raureif.kern.api.Guard;

/** What scripts can use. KubeJS makes one object of this class, and asks it again each time that scripts are loaded. */
public final class RaureifPlugin implements KubeJSPlugin {
    private static final Guard EVENTS = new Guard(BrueckeKubeJsMod.NAME, "RaureifEvents in scripts", () -> true);
    private static final Guard CHECKS = new Guard(BrueckeKubeJsMod.NAME, "reports of wrong arguments for RaureifEvents", () -> true);
    private static final Guard QUERIES = new Guard(BrueckeKubeJsMod.NAME, "Raureif in scripts", () -> true);

    @Override
    public void registerEvents(EventGroupRegistry registry) {
        EVENTS.run(() -> registry.register(RaureifEvents.GROUP));
    }

    /** Everything happens on the server. In other scripts, KubeJS itself says that the events do not belong there. */
    @Override
    public void registerBindings(BindingRegistry bindings) {
        if (bindings.type().isServer() && EVENTS.isOn()) {
            QUERIES.run(() -> bindings.add("Raureif", RaureifQueries.INSTANCE));
            // KubeJS has added its own of the same name, which stays if this one no longer works.
            CHECKS.run(() -> bindings.add(RaureifEvents.GROUP.name, new CheckedEventGroup(bindings.type())));
        }
    }
}
