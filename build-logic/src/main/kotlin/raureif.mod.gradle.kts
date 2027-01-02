import java.util.Properties
import net.neoforged.moddevgradle.internal.RunGameTask
import org.cyclonedx.gradle.CyclonedxDirectTask

// One Raureif mod. Layers are separate source sets, so the compiler enforces them:
//   domain  plain Java, without Minecraft on its classpath (DOM-1)
//   api     public interfaces and events, published as its own artifact (API-2)
//   main    application and platform code; the mod jar holds all three
// A mod that sets kern_version_range is a feature mod: it compiles against Kern's API only (DOM-2).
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
// A mod without a public API publishes no API artifact.
val hasApi = file("src/api").exists()

// Its own, without those of the root project.
val ownProperties = Properties().apply { file("gradle.properties").inputStream().use(::load) }
    .map { (name, value) -> name.toString() to value.toString() }.toMap()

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
// What only this mod can say or do when the project "pictures" takes a picture. In no jar and in no other run.
val scene = if (file("src/scene").exists()) sourceSets.create("scene") else null

val libs = versionCatalogs.named("libs")
fun lib(alias: String) = libs.findLibrary(alias).get()

repositories {
    mavenCentral()
}
releasedFiles()

dependencies {
    implementation(domain.output)
    implementation(api.output)

    add(gametest.implementationConfigurationName, main.output)
    add(gametest.implementationConfigurationName, domain.output)
    add(gametest.implementationConfigurationName, api.output)

    if (scene != null) {
        listOf(main, domain, api).forEach { add(scene.implementationConfigurationName, it.output) }
    }

    // What the run with all mods asks of the tests of each mod. It is not there in the runs of a single mod.
    add(gametest.compileOnlyConfigurationName, project(":together")) { isTransitive = false }

    // Only for the parts of an API that do not need the game.
    testImplementation(api.output)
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
    // With -PoldestKern, the released file of the oldest version in the range takes the place of the one from here.
    val oldestKern = if (hasProperty("oldestKern")) oldestToTest(modules().single { it.project == name }, "kern") else null
    dependencies {
        listOfNotNull(api, main, gametest, scene).forEach {
            add(
                it.compileOnlyConfigurationName,
                oldestKern?.let { version -> released("kern", "raureif_kern-api", version) } ?: project(":kern", configuration = "apiOnly"),
            )
        }
        add(kernRuntime.name, oldestKern?.let { released("kern", "raureif_kern", it) } ?: project(":kern"))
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
    scene?.let(::addModdingDependenciesTo)

    runs {
        register("client") { client() }
        register("server") {
            server()
            programArgument("--nogui")
        }
        register("gameTestServer") { type = "gameTestServer" }
        named { it.startsWith("gameTestServer") }.configureEach {
            gameDirectory = layout.buildDirectory.dir("gameTestRuns/$name")
            // An IDE would start the game without Gradle, and so without a fresh directory. So would the launch scripts below.
            disableIdeRun()
        }
        configureEach {
            systemProperty("neoforge.enabledGameTestNamespaces", modId)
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
        "website" to Markdown.WEBSITE,
    ).toMap() + ownProperties.filterKeys { it.endsWith("_version_range") || it.endsWith("_tested_version") }
    inputs.properties(values)
    filteringCharset = "UTF-8"
    expand(values)
    from("src/main/templates")
    into(layout.buildDirectory.dir("generated/sources/modMetadata"))
}
main.resources.srcDir(generateModMetadata)
neoForge.ideSyncTask(generateModMetadata)

// Also for game tests, so a mod without it fails everywhere.
tasks.processResources {
    from(rootProject.layout.projectDirectory.file("logo/icon.png"))
    doLast(objects.newInstance<HasIcon>("icon.png"))
}

// Whoever passes a changed version on, has to pass the notice on too. So it keeps our name and the link.
val licenseFiles = rootProject.layout.projectDirectory.files("LICENSE", "NOTICE")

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
    from(licenseFiles)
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

    val japicmp = configurations.create("japicmp") { isCanBeConsumed = false }
    dependencies.add(japicmp.name, lib("japicmp"))
    // Not a part of `check`, because it needs the tags and downloads the last release.
    tasks.register<CheckApi>("checkApi") {
        group = "verification"
        description = "Compares the public API with that of the last release."
        val last = lastRelease(project.name)
        tool.from(japicmp)
        if (last != null) {
            oldVersion = last
            old.from(configurations.detachedConfiguration(dependencies.create(released(project.name, "$modId-api", last))))
        }
        new.from(apiJar)
        newVersion = project.version.toString()
        report = layout.buildDirectory.file("reports/api/${project.name}.md")
    }
}

tasks.test {
    useJUnitPlatform()
}

tasks.named<CheckStaging>("checkStaging") {
    modId = prop("mod_id")
    fun folders(sets: List<SourceSet>) = sets.flatMap { listOf(it.output, it.allSource.sourceDirectories) }
    own.from(folders(listOf(main, domain, api)))
    tests.from(folders(listOfNotNull(gametest, scene, sourceSets.test.get())))
}

// Nothing of them is in a release, but who controls them controls the release. All mods use the same. The libraries of Minecraft
// are not in it, because players have those of their launcher. Has the name and the form of a file that every scanner knows.
tasks.register("buildTools") {
    description = "Lists the libraries that build and test a mod, for .github/scan.sh."
    val used = objects.setProperty<String>()
    listOfNotNull("japicmp".takeIf { hasApi }, "testRuntimeClasspath", "neoFormRuntimeTool", "neoFormRuntimeExternalTools").forEach { name ->
        val tools = configurations[name].incoming.artifacts.resolvedArtifacts
        used.addAll(tools.map { all -> all.map { it.id.componentIdentifier.displayName } })
    }
    val list = layout.buildDirectory.file("reports/tools/gradle.lockfile")
    inputs.property("used", used)
    outputs.file(list)
    doLast { list.get().asFile.writeText(used.get().sorted().joinToString("") { "$it=tools\n" } + "empty=\n") }
}

tasks.withType<RunGameTask>().named { it.startsWith("runGameTestServer") }.configureEach {
    doFirst(objects.newInstance<FreshGameDirectory>(gameDirectory, layout.buildDirectory))
}
tasks.named { it.startsWith("createGameTestServer") && it.endsWith("LaunchScript") }.configureEach { enabled = false }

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
                url = "${Markdown.DEVELOPER_WIKI}/Getting-started-with-the-API"
            }
        }
    }
}
