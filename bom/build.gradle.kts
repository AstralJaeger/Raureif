import java.util.Properties

plugins {
    `java-platform`
    id("raureif.publishing")
}

version = "${property("bom_version")}+mc${property("minecraft_version")}"
description = "Aligns the versions of all Raureif artifacts."

// Every project with a mod_id is a mod and lands in the BOM, together with its API if it has one. Plain
// coordinates are used because Gradle cannot publish a project dependency on a project with two publications.
val artifacts = rootProject.subprojects.flatMap { mod ->
    val file = mod.projectDir.resolve("gradle.properties")
    val values = Properties().apply { if (file.exists()) file.inputStream().use(::load) }
    val id = values.getProperty("mod_id") ?: return@flatMap emptyList()
    // A Brücke follows the versions of the other mod, and nobody compiles against it.
    if (values.containsKey("other_mod")) return@flatMap emptyList()
    val full = "${values.getProperty("mod_version")}+mc${property("minecraft_version")}"
    val hasApi = mod.projectDir.resolve("src/api").exists()
    listOfNotNull("$group:$id:$full", "$group:$id-api:$full".takeIf { hasApi })
}

dependencies.constraints {
    artifacts.forEach { api(it) }
}

publishing.publications.register<MavenPublication>("bom") {
    from(components["javaPlatform"])
    artifactId = "raureif-bom"
    pom {
        name = "Raureif BOM"
        description = project.description
    }
}
