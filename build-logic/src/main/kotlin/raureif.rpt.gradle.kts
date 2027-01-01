import org.apache.tools.ant.filters.ReplaceTokens

// Everything below https://raureif.astraljaeger.dev/rpt/ except for the page: the modpack "Raureif: Public Test", and the zips that
// people download once. See wiki/dev/test-pack.md. The test of the pack is in raureif.packtest.gradle.kts.

val folder = layout.projectDirectory.dir("rpt")
val updater = packUpdaterFile()
val pinnedUpdater = packUpdater()

val rptPack = tasks.register<TestPack>("rptPack") {
    description = "Writes the files that the launcher of each player compares its pack with. Fails if one of our mods is not released."
    fromRepository(layout.projectDirectory, project)
    pack = layout.buildDirectory.dir("rpt/pack")
}

val texts = mapOf(
    "address" to TestPack.ADDRESS,
    "minecraft" to providers.gradleProperty("minecraft_version").get(),
    "neoforge" to providers.gradleProperty("neo_version").get(),
)
val zips = TestPack.ZIPS.map { (kind, file) ->
    tasks.register<Zip>("rpt${kind.replaceFirstChar(Char::uppercase)}") {
        description = "Packs $file."
        archiveFileName = file
        destinationDirectory = layout.buildDirectory.dir("rpt/zips")
        isPreserveFileTimestamps = false
        isReproducibleFileOrder = true
        filteringCharset = "UTF-8"
        inputs.property("texts", texts)
        doFirst(objects.newInstance<CheckPinnedMods>(updater, listOf(pinnedUpdater)))
        from(folder.dir(kind)) {
            filter<ReplaceTokens>("tokens" to texts)
            if (kind == "server") eachFile { if (name.endsWith(".sh")) permissions { unix("755") } }
        }
        // Prism names the folder of the game like this.
        into(if (kind == "prism") "minecraft" else "") {
            from(updater) { rename("(.+)", pinnedUpdater.file) }
            from(folder.file("packwiz-installer-LICENSE.txt"))
        }
        if (kind == "prism") from(layout.projectDirectory.file("logo/icon.png")) { rename("(.+)", "raureif.png") }
    }
}

val shortYear = tasks.register<Zip>("rptShortYear") {
    description = "Packs ${TestPack.SHORT_YEAR}."
    archiveFileName = TestPack.SHORT_YEAR
    destinationDirectory = layout.buildDirectory.dir("rpt/zips")
    isPreserveFileTimestamps = false
    isReproducibleFileOrder = true
    from(layout.projectDirectory.dir("presets/evening")) { into("serverconfig") }
}

tasks.register<Sync>("rpt") {
    group = "documentation"
    description = "Makes the modpack \"Raureif: Public Test\" for the website."
    from(rptPack)
    from(zips, shortYear)
    into(layout.buildDirectory.dir("rpt/site"))
}
