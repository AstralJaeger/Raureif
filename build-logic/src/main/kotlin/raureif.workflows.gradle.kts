// What the workflows on GitHub ask the build: which mods there are, and whether a tag may be released.

/** Writes lines such as `mods=[...]`, which a workflow adds to its outputs. */
tasks.register<CiPlan>("ciPlan") {
    description = "Writes which mods the CI has to test, for .github/workflows/ci.yml."
    val all = project.modules()
    val mods = all.filter { "mod_id" in it.values }
    // Otherwise, one of them would take the place of the other, such as after somebody has copied a Brücke.
    require(mods.distinctBy { it.title }.size == mods.size) { "Two mods have the same mod_name" }
    // With their unit tests, because the job that builds everything else leaves out what needs a download of another mod.
    games = mods.associate { mod ->
        mod.title to if (mod.isBruecke) ":${mod.project}:build :${mod.project}:runGameTestServer"
        else ":${mod.project}:runGameTestServer -PwithoutBruecken"
    }
    oldest = mods.mapNotNull { mod -> project.oldestToTest(mod, "kern")?.let { mod to it } }.associate { (mod, kern) ->
        "${mod.title} with Kern ${kern.substringBefore('+')}" to
            ":${mod.project}:runGameTestServer -PoldestKern" + if (mod.isBruecke) "" else " -PwithoutBruecken"
    }
    plan = layout.buildDirectory.file("workflows/plan.txt")
}

tasks.register<CheckRelease>("checkRelease") {
    description = "Checks -Ptag=<tag> before a release, and writes its notes, for .github/workflows/release.yml."
    tag = providers.gradleProperty("tag")
    modules = project.modules()
    releases = project.releaseTags()
    changelog = layout.projectDirectory.file("CHANGELOG.md")
    notes = layout.buildDirectory.file("workflows/notes.md")
    curseForge = layout.buildDirectory.file("workflows/curseforge.json")
    plan = layout.buildDirectory.file("workflows/release.txt")
}

tasks.register<CurseForgeUploads>("curseForgeUploads") {
    description = "Writes what a release of each mod would send to CurseForge, for .github/curseforge-dry-run.sh."
    modules = project.modules()
    changelog = layout.projectDirectory.file("CHANGELOG.md")
    uploads = layout.buildDirectory.dir("workflows/curseforge")
}
