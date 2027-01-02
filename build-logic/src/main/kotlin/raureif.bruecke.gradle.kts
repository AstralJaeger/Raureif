import net.neoforged.moddevgradle.internal.RunGameTask

// A Brücke: a mod of its own that connects Raureif with one other mod, if data is not enough. Its gradle.properties also has:
//   other_mod                  the other mod, as packtest/mods.txt calls it. The Brücke is compiled against exactly that file.
//   other_mod_libraries        optional: more lines of packtest/mods.txt that the other mod needs to start
//   other_mod_version_range    versions of the other mod that players may have. Without an upper end, see Guard in Kern.
//   other_mod_tested_version   the version in packtest/mods.txt, as the other mod itself writes it
//   kern_version_range         as for every mod that needs Kern
//   feature_mods               optional: Raureif mods whose API it uses. They are there when the game runs, but players do
//                              not have to install them. Each one also needs its <name>_version_range.
//   curseforge_required        only with a page at CurseForge: the end of the address of the other mod there
// Several names are separated by commas. All ranges can be used in the template of neoforge.mods.toml. The file of the other
// mod never gets into a jar or an artifact of ours.
plugins {
    id("raureif.mod")
}

repositories { modrinth() }

fun names(property: String) = findProperty(property)?.toString().orEmpty().split(",").map { it.trim() }.filter { it.isNotEmpty() }

val others = listOf(property("other_mod").toString()) + names("other_mod_libraries")
val allPinned = readPinnedMods(rootProject.file("packtest/mods.txt"))
val pinned = others.map { other ->
    allPinned.filter { it.project == other }.distinctBy { it.hash }.singleOrNull()
        ?: error("packtest/mods.txt must have exactly one file for $other")
}
val features = names("feature_mods")

val otherModFile = configurations.create("otherMod") {
    isCanBeConsumed = false
    isTransitive = false
}
val featureRuntime = configurations.create("featureRuntime") {
    isCanBeConsumed = false
    isCanBeResolved = false
}
// With -PoldestKern, also the oldest version of each of these mods that it accepts.
val own = modules().single { it.project == name }
val oldestFeatures = features.associateWith { if (hasProperty("oldestKern")) oldestToTest(own, it) else null }
pinned.forEach { dependencies.add(otherModFile.name, it.coordinates) }
configurations.runtimeClasspath { extendsFrom(otherModFile, featureRuntime) }
listOf(sourceSets.main.get(), sourceSets["gametest"]).forEach { sources ->
    configurations[sources.compileOnlyConfigurationName].extendsFrom(otherModFile)
    // The libraries that the other mod brings inside of its file, because its classes are made from them.
    dependencies.add(sources.compileOnlyConfigurationName, librariesInside(otherModFile))
    oldestFeatures.forEach { (feature, oldest) ->
        dependencies.add(
            sources.compileOnlyConfigurationName,
            oldest?.let { released(feature, "raureif_$feature-api", it) } ?: dependencies.project(":$feature", configuration = "apiOnly"),
        )
    }
}
oldestFeatures.forEach { (feature, oldest) ->
    dependencies.add(featureRuntime.name, oldest?.let { released(feature, "raureif_$feature", it) } ?: project(":$feature"))
}
// For tests that read files of the repository, such as the examples of the wiki.
neoForge.runs.configureEach { systemProperty("raureif.repository", rootDir.path) }

tasks.withType<JavaCompile>().configureEach { doFirst(objects.newInstance<CheckPinnedMods>(otherModFile, pinned)) }
tasks.withType<RunGameTask>().configureEach { doFirst(objects.newInstance<CheckPinnedMods>(otherModFile, pinned)) }
