package io.github.astraljaeger.raureif.pictures;

import java.util.function.Consumer;

/**
 * One or more pictures of the same place.
 *
 * @param name for -Pscenes and the report
 * @param plan adds all steps. It must set the world, the date and the camera itself, because the scene before it may have failed.
 */
record Scene(String name, Consumer<Stage> plan) {
    void plan(Stage stage) {
        plan.accept(stage);
    }
}
