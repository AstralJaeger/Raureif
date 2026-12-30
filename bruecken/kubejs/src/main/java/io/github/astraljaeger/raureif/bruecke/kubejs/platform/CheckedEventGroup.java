package io.github.astraljaeger.raureif.bruecke.kubejs.platform;

import dev.latvian.mods.kubejs.event.EventGroupWrapper;
import dev.latvian.mods.kubejs.event.EventHandler;
import dev.latvian.mods.kubejs.script.ScriptType;
import dev.latvian.mods.rhino.BaseFunction;
import dev.latvian.mods.rhino.Context;
import dev.latvian.mods.rhino.Function;
import dev.latvian.mods.rhino.Scriptable;
import dev.latvian.mods.rhino.Undefined;
import java.util.List;

/**
 * What {@code RaureifEvents} is in a script. KubeJS says nothing if a name is null or the function is missing, and the script
 * then waits for ever.
 */
final class CheckedEventGroup extends EventGroupWrapper {
    private static final long serialVersionUID = 1;

    private final transient ScriptType scriptType;

    CheckedEventGroup(ScriptType scriptType) {
        super(scriptType, RaureifEvents.GROUP);
        this.scriptType = scriptType;
    }

    @Override
    public BaseFunction get(Object key) {
        BaseFunction found = super.get(key);
        return found instanceof EventHandler handler ? new Listen(handler) : found;
    }

    private final class Listen extends BaseFunction {
        private final EventHandler handler;

        private Listen(EventHandler handler) {
            this.handler = handler;
        }

        @Override
        public Object call(Context cx, Scriptable scope, Scriptable thisObj, Object[] args) {
            String problem = problem(args);
            if (problem == null) {
                return handler.call(cx, scope, thisObj, args);
            }
            scriptType.console.error(handler + problem); // finds the line by itself
            return null;
        }

        private String problem(Object[] args) {
            if (args.length == 0 || !(args[args.length - 1] instanceof Function)) {
                return " needs a function, such as event => { ... }, at the end";
            }
            if (args.length > 2) {
                return " takes a name and a function, not " + args.length + " values. Several names go into one list: ['a', 'b']";
            }
            if (args.length == 2) {
                if (isNothing(args[0])) {
                    return " got " + (args[0] == null ? "null" : "undefined") + " as a name. Leave it out to hear of all";
                }
                if (args[0] instanceof List<?> names && (names.isEmpty() || names.stream().anyMatch(Listen::isNothing))) {
                    return " got a list of names that is empty or has a gap";
                }
            }
            return null;
        }

        private static boolean isNothing(Object value) {
            return value == null || value instanceof Undefined;
        }
    }
}
