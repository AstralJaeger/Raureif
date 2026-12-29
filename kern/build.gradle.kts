plugins {
    id("raureif.mod")
}

// The settings files for skyblock and underground packs, ready for the folder defaultconfigs. As a part of the publication,
// they are signed and get into the GitHub release like everything else.
val presetsZip = tasks.register<Zip>("presetsZip") {
    from(rootProject.layout.projectDirectory.dir("presets"))
    from(rootProject.layout.projectDirectory.file("LICENSE"))
    archiveBaseName = "raureif_kern"
    archiveClassifier = "presets"
    destinationDirectory = layout.buildDirectory.dir("presets")
}
tasks.assemble { dependsOn(presetsZip) }
publishing.publications.named<MavenPublication>("mod") { artifact(presetsZip) }
