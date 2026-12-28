package io.github.astraljaeger.raureif.wetter.platform;

import com.mojang.logging.LogUtils;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.block.SpreadingSnowyDirtBlock;
import net.minecraft.world.level.chunk.LevelChunk;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/** Finds out which mixins for snow and ice on the ground are in place. */
public final class GroundMixinPlugin extends OptionalMixinPlugin {
    /** What does not work if a mixin is missing. */
    enum Part {
        SNOW("Snow will lie and melt as in the normal game, because another mod has changed ServerLevel.tickPrecipitation."),
        GRASS("Snow will be only one layer deep, because another mod has changed SpreadingSnowyDirtBlock.canBeGrass."
                + " Grass would die below deeper snow."),
        SPAWNING("No mobs will spawn on deep snow, because another mod has changed NaturalSpawner."),
        ICE("Water will freeze as in the normal game, because another mod has changed ServerLevel.tickPrecipitation."),
        POSITIONS("Water will freeze as in the normal game, because another mod has changed LevelChunk.setBlockState.");

        private final String warning;

        Part(String warning) {
            this.warning = warning;
        }

        /** The library puts most of these mixins in place later, so this looks for what they need. */
        boolean isIn(ClassNode target) {
            return switch (this) {
                // Both, or snow would come from the game and from Wetter.
                case SNOW -> calls(target, "tickPrecipitation", "raureif_wetter$weatherGround")
                        && calls(target, "tickPrecipitation", "shouldSnow")
                        && has(target, "raureif_wetter$placeSnow");
                case GRASS -> calls(target, "canBeGrass", "raureif_wetter$keepGrass");
                // Both, or mobs would spawn inside the snow.
                case SPAWNING -> calls(target, "isValidSpawnPostitionForType", "getSpawnAABB")
                        && has(target, "raureif_wetter$findRoom")
                        && calls(target, "spawnCategoryForPosition", "moveTo")
                        && has(target, "raureif_wetter$standOnSnow");
                // Needs the next one too, or ice of players could thaw.
                case ICE -> calls(target, "tickPrecipitation", "raureif_wetter$weatherGround")
                        && calls(target, "tickPrecipitation", "shouldFreeze")
                        && has(target, "raureif_wetter$freezeWater");
                case POSITIONS -> calls(target, "setBlockState", "raureif_wetter$trackIce");
            };
        }
    }

    /**
     * Never changed, only replaced. Complete once the game has loaded the classes, which is long before a world runs. The
     * checks below make sure of it.
     */
    private static volatile Set<Part> applied = Set.of();

    static boolean isInPlace(Part part) {
        return applied.contains(part);
    }

    /** Loads the classes, which is enough to apply the mixins. */
    static void load() {
        for (Class<?> target : List.of(
                ServerLevel.class, SpreadingSnowyDirtBlock.class, NaturalSpawner.class, LevelChunk.class)) {
            target.getName();
        }
    }

    static void warnIfMissing() {
        load();
        for (String warning : warnings(applied)) {
            LogUtils.getLogger().warn(warning);
        }
    }

    static List<String> warnings(Set<Part> applied) {
        boolean snow = applied.contains(Part.SNOW);
        return Stream.of(Part.values())
                .filter(part -> !applied.contains(part))
                // These do not matter without snow.
                .filter(part -> snow || part != Part.GRASS && part != Part.SPAWNING)
                .map(part -> part.warning)
                .toList();
    }

    @Override
    public void postApply(String targetName, ClassNode target, String mixinName, IMixinInfo mixin) {
        synchronized (GroundMixinPlugin.class) {
            Set<Part> all = EnumSet.noneOf(Part.class);
            all.addAll(applied);
            for (Part part : Part.values()) {
                if (part.isIn(target)) {
                    all.add(part);
                }
            }
            applied = Set.copyOf(all);
        }
    }
}
