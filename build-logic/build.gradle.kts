plugins {
    `kotlin-dsl`
}

dependencies {
    implementation(libs.moddev.plugin)
    implementation(libs.cyclonedx.plugin)
    // The CycloneDX plugin asks for one with a known vulnerability.
    constraints { implementation(libs.guava) }
}

// The same as in raureif.mod.gradle.kts, for the plugins of Gradle.
tasks.register("buildTools") {
    description = "Lists the libraries that the build itself needs, for .github/scan.sh."
    val used = objects.setProperty<String>()
    listOf(buildscript.configurations["classpath"], configurations["runtimeClasspath"], configurations["kotlinCompilerClasspath"]).forEach { tools ->
        used.addAll(tools.incoming.artifacts.resolvedArtifacts.map { all -> all.map { it.id.componentIdentifier.displayName } })
    }
    val list = layout.buildDirectory.file("reports/tools/gradle.lockfile")
    inputs.property("used", used)
    outputs.file(list)
    doLast { list.get().asFile.writeText(used.get().sorted().joinToString("") { "$it=tools\n" } + "empty=\n") }
}
