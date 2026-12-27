// Coordinates, POM metadata, signing and target repositories for everything the suite publishes.
plugins {
    `maven-publish`
    signing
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
        // Local folder that becomes the Maven Central bundle and the GitHub release files.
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

// Keys come from ORG_GRADLE_PROJECT_signingKey and ORG_GRADLE_PROJECT_signingPassword.
// Local builds work unsigned; -Prelease makes a missing key an error.
val signingKey = providers.gradleProperty("signingKey").orNull
val isRelease = providers.gradleProperty("release").isPresent

signing {
    isRequired = isRelease
    if (!signingKey.isNullOrBlank()) {
        useInMemoryPgpKeys(signingKey, providers.gradleProperty("signingPassword").orNull)
    }
    if (isRelease || !signingKey.isNullOrBlank()) {
        sign(publishing.publications)
    }
}

// Each release starts from an empty folder, so old versions never end up in a bundle.
val cleanStaging = tasks.register<Delete>("cleanStaging") {
    delete(layout.buildDirectory.dir("staging"))
}
tasks.withType<PublishToMavenRepository>().configureEach {
    mustRunAfter(cleanStaging)
}

tasks.register<Zip>("centralBundle") {
    group = "publishing"
    description = "Builds the bundle that is uploaded to Maven Central."
    dependsOn(cleanStaging, "publishAllPublicationsToStagingRepository")
    from(layout.buildDirectory.dir("staging")) {
        exclude("**/maven-metadata.xml*")
    }
    archiveFileName = "central-bundle.zip"
    destinationDirectory = layout.buildDirectory.dir("central")
}

tasks.register("printVersion") {
    description = "Prints the full version, used by the release workflow to check the tag."
    val fullVersion = provider { project.version.toString() }
    doLast { println(fullVersion.get()) }
}
