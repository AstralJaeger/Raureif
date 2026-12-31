package io.github.astraljaeger.raureif.pictures;

import java.util.Arrays;
import java.util.List;

/** All scenes in their order. Those in the same world follow each other, because a new world takes time. */
final class Scenes {
    private static final List<Scene> ALL = List.of(
            new Scene("landscape", LandScenes::landscape),
            new Scene("hoarfrost", LandScenes::hoarfrost),
            new Scene("village", LandScenes::village),
            new Scene("bridge", LandScenes::bridge),
            new Scene("wall", MeadowScenes::wall),
            new Scene("greenhouse", MeadowScenes::greenhouse),
            new Scene("factory", MeadowScenes::factory));

    private Scenes() {}

    /** @param names with commas between them, or nothing for all */
    static List<Scene> named(String names) {
        if (names.isBlank()) {
            return ALL;
        }
        return Arrays.stream(names.split(","))
                .map(name -> ALL.stream()
                        .filter(scene -> scene.name().equals(name.strip()))
                        .findFirst()
                        .orElseThrow(() -> new IllegalArgumentException("There is no scene " + name)))
                .toList();
    }
}
