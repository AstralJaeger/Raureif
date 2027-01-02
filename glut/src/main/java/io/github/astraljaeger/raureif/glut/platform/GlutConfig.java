package io.github.astraljaeger.raureif.glut.platform;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Server settings, stored in the config folder. A copy in a world's serverconfig folder overrides them there. */
final class GlutConfig {
    static final ModConfigSpec.IntValue FLOW;
    static final ModConfigSpec.BooleanValue FREEZES;
    static final ModConfigSpec SPEC;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        builder.push("rainwater");
        FLOW = builder.comment(
                        "Thousandths of a bucket that go through all connected bamboo pipes together in each tick. With 25, that is",
                        "a bucket every 2 seconds.")
                .defineInRange("pipeFlow", 25, 1, 1_000);
        FREEZES = builder.comment(
                        "The top layer of a rain reservoir, and sprinklers, under the open sky freeze where it is 0 °C or colder by day. Nothing is",
                        "lost, but nobody can take that water until it is warmer. Straw, heat and roofs help.")
                .define("freezes", true);
        builder.pop();
        SPEC = builder.build();
    }

    private GlutConfig() {}
}
