// Coordinates, POM metadata and target repositories for everything the suite publishes. Signatures are made by the release
// workflow, in a job that runs nothing of this repository, so no build ever sees the key.
plugins {
    `maven-publish`
}

group = "io.github.astraljaeger.raureif"

val repoUrl = "https://github.com/AstralJaeger/Raureif"

publishing {
    publications.withType<MavenPublication>().configureEach {
        pom {
            url = repoUrl
            licenses {
                license {
                    name = "Apache-2.0"
                    url = "https://www.apache.org/licenses/LICENSE-2.0.txt"
                }
            }
            developers {
                developer {
                    id = "AstralJaeger"
                    url = "https://github.com/AstralJaeger"
                }
            }
            scm {
                url = repoUrl
                connection = "scm:git:https://github.com/AstralJaeger/Raureif.git"
                developerConnection = "scm:git:ssh://git@github.com/AstralJaeger/Raureif.git"
            }
        }
    }
    repositories {
        // Local folder with everything that a release publishes.
        maven {
            name = "staging"
            url = uri(layout.buildDirectory.dir("staging"))
        }
        maven {
            name = "gitHubPackages"
            url = uri("https://maven.pkg.github.com/AstralJaeger/Raureif")
            credentials(PasswordCredentials::class)
        }
    }
}

// Each release starts from an empty folder, so old versions never end up in it.
val cleanStaging = tasks.register<Delete>("cleanStaging") {
    delete(layout.buildDirectory.dir("staging"))
}
tasks.withType<PublishToMavenRepository>().configureEach {
    mustRunAfter(cleanStaging)
}

val checkStaging = tasks.register<CheckStaging>("checkStaging") {
    description = "Checks that the files of a release only have what belongs there."
    dependsOn(cleanStaging, "publishAllPublicationsToStagingRepository")
    staging = layout.buildDirectory.dir("staging")
}

tasks.register("stageRelease") {
    group = "publishing"
    description = "Puts all files of a release into build/staging, and checks them."
    dependsOn(checkStaging)
}
// Not only when somebody releases it.
tasks.named("check") { dependsOn(checkStaging) }

