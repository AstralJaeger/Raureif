package io.github.astraljaeger.raureif.pictures;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

/** All scenes in their order. Those in the same world follow each other, because a new world takes time. */
final class Scenes {
    /** How the names of all scenes begin that need Create. The workflow on GitHub also goes by this. */
    private static final String CREATE = "create-";

    private static final List<Scene> ALL = List.of(
            new Scene("landscape", LandScenes::landscape),
            new Scene("hoarfrost", LandScenes::hoarfrost),
            new Scene("village", LandScenes::village),
            new Scene("bridge", LandScenes::bridge),
            new Scene("wall", MeadowScenes::wall),
            new Scene("greenhouse", MeadowScenes::greenhouse),
            new Scene("heater", MeadowScenes::heater),
            new Scene("rain", MeadowScenes::rain),
            new Scene("cats", MeadowScenes::cats),
            new Scene("cats-real", MeadowScenes::realCats),
            new Scene("heater-menu", MeadowScenes::heaterMenu),
            new Scene("electric", MeadowScenes::electric),
            new Scene("station", MeadowScenes::station),
            new Scene("factory", MeadowScenes::factory),
            new Scene("recipes", RecipeScenes::usual),
            new Scene(CREATE + "workshop", CreateScenes::workshop),
            new Scene(CREATE + "goggles", CreateScenes::goggles),
            new Scene(CREATE + "tooltip", CreateScenes::tooltip),
            new Scene(CREATE + "recipes", RecipeScenes::withCreate));

    /** Only taken if somebody names it, for a title picture with shaders. */
    private static final Scene FOREST_VILLAGE = new Scene("forest-village", LandScenes::forestVillage);

    private Scenes() {}

    /**
     * @param names with commas between them, or nothing for all
     * @param hasCreate Only what belongs to the game with Create, or to the one without it. The other game takes the others.
     */
    static List<Scene> named(String names, boolean hasCreate) {
        return named(names).filter(scene -> scene.name().startsWith(CREATE) == hasCreate).toList();
    }

    private static Stream<Scene> named(String names) {
        if (names.isBlank()) {
            return ALL.stream();
        }
        return Arrays.stream(names.split(","))
                .map(name -> Stream.concat(ALL.stream(), Stream.of(FOREST_VILLAGE))
                        .filter(scene -> scene.name().equals(name.strip()))
                        .findFirst()
                        .orElseThrow(() -> new IllegalArgumentException("There is no scene " + name)));
    }
}
