import net.neoforged.moddevgradle.internal.RunGameTask
import org.cyclonedx.gradle.CyclonedxDirectTask

// One Raureif mod. Layers are separate source sets, so the compiler enforces them:
//   domain  plain Java, without Minecraft on its classpath (DOM-1)
//   api     public interfaces and events, published as its own artifact (API-2)
//   main    application and platform code; the mod jar holds all three
// A mod that sets kern_version_range is a feature mod: it compiles against Kern's API only (DOM-2).
// With tested_together_with, its game tests run a second time next to other feature mods.
plugins {
    `java-library`
    id("net.neoforged.moddev")
    id("org.cyclonedx.bom")
    id("raureif.publishing")
}

fun prop(name: String) = providers.gradleProperty(name).orNull
    ?: findProperty(name)?.toString()
    ?: error("Property '$name' is missing in ${project.path}")

val modId = prop("mod_id")
val modName = prop("mod_name")
val modVersion = prop("mod_version")
val modDescription = prop("mod_description")
val minecraftVersion = prop("minecraft_version")
val kernVersionRange = findProperty("kern_version_range")?.toString()
val testedTogetherWith = findProperty("tested_together_with")?.toString()
// A mod without a public API publishes no API artifact.
val hasApi = file("src/api").exists()

version = "$modVersion+mc$minecraftVersion"
description = modDescription
base.archivesName = modId

java {
    toolchain.languageVersion = JavaLanguageVersion.of(21)
    withSourcesJar()
    withJavadocJar()
}

val main = sourceSets.main.get()
val domain = sourceSets.create("domain")
val api = sourceSets.create("api")
val gametest = sourceSets.create("gametest")

val libs = versionCatalogs.named("libs")
fun lib(alias: String) = libs.findLibrary(alias).get()

repositories {
    mavenCentral()
}

dependencies {
    implementation(domain.output)
    implementation(api.output)

    add(gametest.implementationConfigurationName, main.output)
    add(gametest.implementationConfigurationName, domain.output)
    add(gametest.implementationConfigurationName, api.output)

    testImplementation(platform(lib("junit-bom")))
    testImplementation(lib("junit-jupiter"))
    testRuntimeOnly(lib("junit-launcher"))
}

if (kernVersionRange != null) {
    // Kern itself is only there when the game runs, so unit tests and the published POM do not see it.
    val kernRuntime = configurations.create("kernRuntime") {
        isCanBeConsumed = false
        isCanBeResolved = false
    }
    configurations.runtimeClasspath { extendsFrom(kernRuntime) }
    dependencies {
        listOf(api, main, gametest).forEach {
            add(it.compileOnlyConfigurationName, project(":kern", configuration = "apiOnly"))
        }
        add(kernRuntime.name, project(":kern"))
    }
}

// Has no code. Its classpath is that of the usual run plus the jars of the other mods, so nothing can compile against them.
val together = testedTogetherWith?.let { others ->
    sourceSets.create("together") {
        configurations[runtimeClasspathConfigurationName].extendsFrom(configurations.runtimeClasspath.get())
        dependencies {
            others.split(",").forEach { add(runtimeOnlyConfigurationName, project(":$it")) }
        }
        runtimeClasspath += main.output
    }
}

neoForge {
    version = prop("neo_version")
    parchment {
        minecraftVersion = prop("parchment_minecraft_version")
        mappingsVersion = prop("parchment_mappings_version")
    }

    addModdingDependenciesTo(api)
    addModdingDependenciesTo(gametest)
    together?.let { addModdingDependenciesTo(it) }

    runs {
        register("client") { client() }
        register("server") {
            server()
            programArgument("--nogui")
        }
        register("gameTestServer") { type = "gameTestServer" }
        if (together != null) {
            register("gameTestServerTogether") {
                type = "gameTestServer"
                sourceSet = together
                // The mods that must be there, so that the run cannot pass without them.
                systemProperty("raureif.testedTogetherWith", testedTogetherWith)
            }
        }
        named { it.startsWith("gameTestServer") }.configureEach {
            gameDirectory = layout.buildDirectory.dir("gameTestRuns/$name")
            // An IDE would start the game without Gradle, and so without a fresh directory. So would the launch scripts below.
            disableIdeRun()
        }
        configureEach {
            systemProperty("neoforge.enabledGameTestNamespaces", modId)
            // For the tests that compare files such as the presets with the mods.
            systemProperty("raureif.repository", rootDir.path)
        }
    }

    mods {
        register(modId) {
            sourceSet(main)
            sourceSet(domain)
            sourceSet(api)
            sourceSet(gametest)
        }
    }
}

val generateModMetadata = tasks.register<ProcessResources>("generateModMetadata") {
    val values = listOfNotNull(
        "mod_id" to modId,
        "mod_name" to modName,
        "mod_version" to modVersion,
        "mod_description" to modDescription,
        "neo_version" to prop("neo_version"),
        "minecraft_version_range" to prop("minecraft_version_range"),
        "loader_version_range" to prop("loader_version_range"),
        kernVersionRange?.let { "kern_version_range" to it },
    ).toMap()
    inputs.properties(values)
    expand(values)
    from("src/main/templates")
    into(layout.buildDirectory.dir("generated/sources/modMetadata"))
}
main.resources.srcDir(generateModMetadata)
neoForge.ideSyncTask(generateModMetadata)

val licenseFile = rootProject.layout.projectDirectory.file("LICENSE")

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.compilerArgs.add("-Xlint:all,-processing,-classfile,-serial,-this-escape")
}

tasks.withType<Javadoc>().configureEach {
    (options as StandardJavadocDocletOptions).apply {
        encoding = "UTF-8"
        addBooleanOption("Xdoclint:all,-missing", true)
        addBooleanOption("notimestamp", true)
    }
}

tasks.withType<Jar>().configureEach {
    from(licenseFile)
    manifest.attributes(
        "Specification-Title" to modName,
        "Implementation-Title" to modName,
        "Implementation-Version" to project.version.toString(),
    )
}

tasks.jar {
    from(domain.output, api.output)
}

tasks.named<Jar>("sourcesJar") {
    from(domain.allSource, api.allSource)
}

tasks.javadoc {
    source(domain.allJava, api.allJava)
}

val apiJar = tasks.register<Jar>("apiJar") {
    archiveBaseName = "$modId-api"
    from(api.output)
}
val apiSourcesJar = tasks.register<Jar>("apiSourcesJar") {
    archiveBaseName = "$modId-api"
    archiveClassifier = "sources"
    from(api.allSource)
}
val apiJavadoc = tasks.register<Javadoc>("apiJavadoc") {
    source(api.allJava)
    classpath = api.compileClasspath
    destinationDir = layout.buildDirectory.dir("docs/apiJavadoc").get().asFile
}
val apiJavadocJar = tasks.register<Jar>("apiJavadocJar") {
    archiveBaseName = "$modId-api"
    archiveClassifier = "javadoc"
    from(apiJavadoc)
}
if (hasApi) {
    tasks.assemble { dependsOn(apiJar) }
    // What feature mods compile against.
    val apiOnly = configurations.create("apiOnly") {
        isCanBeConsumed = true
        isCanBeResolved = false
    }
    artifacts.add(apiOnly.name, apiJar)
}

tasks.test {
    useJUnitPlatform()
}

tasks.withType<RunGameTask>().named { it.startsWith("runGameTestServer") }.configureEach {
    doFirst(objects.newInstance<FreshGameDirectory>(gameDirectory, layout.buildDirectory))
}
tasks.named { it.startsWith("createGameTestServer") && it.endsWith("LaunchScript") }.configureEach { enabled = false }

if (together != null) {
    tasks.named("runGameTestServer") { dependsOn("runGameTestServerTogether") }
}

// The SBOM lists what a user has to trust besides our own code: the loader, and anything bundled.
// Game libraries that Minecraft itself ships are left out.
val sbomClasspath = configurations.create("sbomClasspath") {
    isCanBeConsumed = false
    isCanBeResolved = true
}
dependencies {
    add(sbomClasspath.name, "net.neoforged:neoforge:${prop("neo_version")}:universal") { isTransitive = false }
}

fun CyclonedxDirectTask.describe(artifact: String) {
    componentGroup = project.group.toString()
    componentName = artifact
    componentVersion = project.version.toString()
    includeConfigs = listOf(sbomClasspath.name)
    failOnUnresolvedDependencies = true
    jsonOutput = layout.buildDirectory.file("reports/sbom/$artifact.cdx.json")
    xmlOutput.convention(null as RegularFile?)
}
val modSbom = tasks.named<CyclonedxDirectTask>("cyclonedxDirectBom") { describe(modId) }
val apiSbom = tasks.register<CyclonedxDirectTask>("cyclonedxApiBom") { describe("$modId-api") }

publishing.publications {
    register<MavenPublication>("mod") {
        artifactId = modId
        artifact(tasks.jar)
        artifact(tasks.named("sourcesJar"))
        artifact(tasks.named("javadocJar"))
        artifact(modSbom.flatMap { it.jsonOutput }) {
            classifier = "cyclonedx"
            extension = "json"
            builtBy(modSbom)
        }
        pom {
            name = modName
            description = modDescription
        }
    }
    if (hasApi) {
        register<MavenPublication>("api") {
            artifactId = "$modId-api"
            artifact(apiJar)
            artifact(apiSourcesJar)
            artifact(apiJavadocJar)
            artifact(apiSbom.flatMap { it.jsonOutput }) {
                classifier = "cyclonedx"
                extension = "json"
                builtBy(apiSbom)
            }
            pom {
                name = "$modName API"
                description = "Public API of $modName."
                url = "https://github.com/AstralJaeger/Raureif/blob/main/wiki/api/getting-started.md"
            }
        }
    }
}
