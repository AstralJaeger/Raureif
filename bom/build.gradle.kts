import java.util.Properties

plugins {
    `java-platform`
    id("raureif.publishing")
}

version = "${property("bom_version")}+mc${property("minecraft_version")}"
description = "Aligns the versions of all Raureif artifacts."

// Every project with a mod_id is a mod and lands in the BOM with its API. Plain coordinates are used
// because Gradle cannot publish a project dependency on a project with two publications.
val mods = rootProject.subprojects.mapNotNull { mod ->
    val file = mod.projectDir.resolve("gradle.properties")
    val values = Properties().apply { if (file.exists()) file.inputStream().use(::load) }
    values.getProperty("mod_id")?.let { it to values.getProperty("mod_version") }
}

dependencies.constraints {
    mods.forEach { (id, modVersion) ->
        val full = "$modVersion+mc${property("minecraft_version")}"
        api("$group:$id:$full")
        api("$group:$id-api:$full")
    }
}

publishing.publications.register<MavenPublication>("bom") {
    from(components["javaPlatform"])
    artifactId = "raureif-bom"
    pom {
        name = "Raureif BOM"
        description = project.description
    }
}
