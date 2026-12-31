import net.neoforged.moddevgradle.internal.RunGameTask

// Pictures of the real game, made on GitHub. Like the run with all mods, this is not a mod that anybody gets: it has no version and
// no jar. Do not start it on a computer that somebody uses, because it opens the game and closes it again by itself.
plugins {
    id("raureif.all-mods")
}

repositories {
    mavenCentral()
}

dependencies {
    compileOnly(project(":kern", configuration = "apiOnly"))
    listOf("dunst", "wege", "wetter").forEach {
        compileOnly(rootProject.project(":$it").extensions.getByType<SourceSetContainer>()["scene"].output)
    }
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.launcher)
}

neoForge.runs {
    // Not called "client", so that `runClient` for all mods does not start it.
    register("pictures") {
        client()
        gameDirectory = layout.buildDirectory.dir("game")
        programArguments.addAll("--width", "1280", "--height", "720")
        jvmArgument("-Xmx4G")
        // -Pscenes=bridge,wall only takes those. -Pscout also takes the second best views, to choose from.
        systemProperty("raureif.pictures.scenes", providers.gradleProperty("scenes").getOrElse(""))
        systemProperty("raureif.pictures.scout", hasProperty("scout").toString())
        disableIdeRun()
    }
}

tasks.withType<RunGameTask>().configureEach {
    // The last one that is added runs first.
    doFirst(objects.newInstance<GameFiles>(layout.projectDirectory.dir("game"), gameDirectory))
    doFirst(objects.newInstance<FreshGameDirectory>(gameDirectory, layout.buildDirectory))
}

tasks.test { useJUnitPlatform() }
