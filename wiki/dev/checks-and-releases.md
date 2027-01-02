# Checks on GitHub and releases

[Developer wiki](README.md)

## Checks

`ci.yml` runs for each pull request, for each change of `main`, and before each release. All of its jobs run at the same time, each on a computer of its own, and `All checks` sums them up. That is the only one that the rules for branches ask for. In an emergency, an administrator can merge a pull request although it is red. Nobody can push to `main` directly.

| Job | What it runs |
| --- | --- |
| Plan | Asks the build for all mods, with `ciPlan`, and puts Minecraft and NeoForge into the cache if they are not there yet |
| Build, unit tests, wiki and API | `build -PwithoutBruecken`, then `.github/curseforge-dry-run.sh` and `checkApi` |
| Kern, Wetter and so on | `:<mod>:runGameTestServer`, one job for each mod and each Brücke |
| Hitze with Kern 0.1.0 and so on | The same with the oldest Kern that the mod accepts. There is none as long as that is the Kern in this repository. |
| All mods together | `:together:runGameTestServer` |
| Real mods | `:packtest:run<Set>`, one job for each set in `packtest/mods.txt`, and `:packtest:runPack` for the [test pack](test-pack.md). That one also fails if the pack cannot be published. |

- **At night,** `nightly.yml` runs all mods together in a random order. The name of the run has the seed. Start it by hand with that number to repeat it, or use `-PtestSeed`.
- **The cache only has Minecraft, NeoForge and libraries.** Only the job Plan writes it, before it looks at anything of other mods. Those are downloaded each time.
- **`checkApi` compares the API of each mod with its last release.** It fails if something is gone that other mods may use, unless the version says so: 0.2.0 after 0.1.x, or 2.0.0 after 1.x. What is marked with `@ApiStatus.Experimental` may change at any time, and is only listed. It needs the tags of the repository.
- **GitHub is slower than most computers of developers.** Tests must not depend on how fast something is. Wait for what must happen, as `TestChunks` does, and use a clock of your own where time matters.
- **All actions are pinned to a full hash.** Nothing gets secrets except the last jobs of a release, and nothing else gets a right to write except the jobs that publish pictures, website and wiki on `main`.
- **A pull request brings its own checks.** So before you merge one of somebody else, look first at what it changes in `.github/`, `build-logic/`, `gradle/` and all files of Gradle, whatever `All checks` says.

`website.yml` builds the [website and this wiki](texts.md), if something in them has changed.

`.github/repository/setup.sh` has the labels, rules for branches and tags, and other settings of the repository. It lists what is different on GitHub, and only changes it with `--apply`.

## Releasing

Only the maintainer does this. It is here so that it is no secret.

1. Set `mod_version` in `<mod>/gradle.properties`, or `bruecken/<name>/gradle.properties`, run `./gradlew updateWiki` and add a changelog entry.
2. Merge, then push one tag, and wait until it is released before you push the next. It looks like `kern/v0.1.0-alpha.1+mc1.21.1`, or `bruecke-create/v0.1.0-alpha.1+mc1.21.1` for a Brücke, whose changelog entry is called `bruecke-create` too.
   A feature mod that uses something new in Kern's API must raise the lower end of its `kern_version_range`, and a Brücke also those of the feature mods whose API it uses. The CI tests each mod with the Kern in this repository, and from the second release of Kern on also with the oldest one in the range: `:<mod>:runGameTestServer -PoldestKern`.
3. Raise `bom_version` in `bom/gradle.properties`, then tag `bom/v...` the same way, after all mod versions it lists are published. The Brücken are not in it.
4. Run `rpt/take-releases.sh` and raise `rpt/version.txt`, so that the [test pack](test-pack.md) gets the new versions.

The workflow first checks the tag, the changelog, and whether everything that the mod needs is released: Kern comes first and the BOM last. `./gradlew checkRelease -Ptag=<tag>` does the same on your computer. Then all checks run, also next to the real mods. Only after that, the files are built again without any cache. The build stops if a jar has something in it that does not belong there, such as a test. `.github/scan.sh` then looks for known vulnerabilities in the files and in the tools that have built them, and stops at "high". Before the files are signed and published, GitHub asks the maintainer, once for "Sign" and "CurseForge" together. If something fails on the way, "Re-run failed jobs" goes on from there. If something in the repository has to change first, delete the tag, because other checks look for the files of every tag.

Versions with `-alpha` go to the releases on GitHub and to GitHub Packages. If only the last step for GitHub Packages failed halfway, delete that version there before you run it again, because it takes no file twice. All other versions are also uploaded to Maven Central, where you publish them with a click in the [portal](https://central.sonatype.com/publishing/deployments).

Every jar has a CycloneDX SBOM (`-cyclonedx.json`). Every file on Maven Central and in the releases on GitHub has a GPG signature next to it (`.asc`). Only alphas may be without one, if there is no key yet. Files in GitHub Packages have none. For the files in the releases on GitHub, GitHub also states from which commit and workflow they come.

[CONTRIBUTING.md](../../CONTRIBUTING.md#check-a-file) says how anybody can check a file.

### CurseForge

All versions of a mod with a `curseforge_id` in its `gradle.properties` also go to CurseForge, as alpha, beta or release. That is never so for the BOM. Kern and the other mod of a Brücke are sent as required, and the mods in `feature_mods` and `curseforge_optional` as optional. It is exactly the jar from the release on GitHub, and the job checks its attestation first. `.github/curseforge-dry-run.sh` shows what would be sent, without a token, and tries what can go wrong.

The job "CurseForge" waits until the release on GitHub is there. If it fails, that release stays as it is. The last lines of the job say which of these it is:

- **CurseForge did not take the file:** correct the cause, then "Re-run failed jobs". If it is in the texts or numbers of the mod, it needs a new version, because a tag always sends the same.
- **Nobody knows whether it has arrived,** such as after a lost connection: look at the files of the project at [authors.curseforge.com](https://authors.curseforge.com). If it is there, you are done. If not, run the job again and write `upload again` into the comment when you approve it. Without these words, it sends nothing.
- **It has worked before:** a second try sends nothing.

*Why it does not simply ask CurseForge:* its API for uploads has no documented way to list the files of a project. So the job looks at what its own earlier tries for this tag have done. It does not know about files that somebody has uploaded by hand, or about runs that were deleted.

*Why it starts together with "Sign" and then waits:* GitHub asks again for each job of an environment that begins later. A single click is only enough for jobs that wait at the same time.

## One-time setup

Run `.github/repository/setup.sh --apply` first. It creates the environment `release`, whose secrets only the tags of releases can use. For CurseForge, create a token at [authors.curseforge.com](https://authors.curseforge.com/#/settings/api-tokens) and store it there as `CURSEFORGE_TOKEN`. An alpha needs nothing else.

1. For betas and releases, create a signing key that is only used for Raureif, and publish its public half. A new key also needs its fingerprint [above](../../CONTRIBUTING.md#check-a-file).

   ```sh
   gpg --quick-generate-key "Raureif Releases" rsa4096 sign 3y
   gpg --keyserver keyserver.ubuntu.com --send-keys <fingerprint>
   gpg --armor --export-secret-keys <fingerprint> | gh secret set SIGNING_KEY --env release
   gh secret set SIGNING_PASSWORD --env release
   ```
2. For Maven Central, register the namespace `io.github.astraljaeger` and create a user token in the [portal](https://central.sonatype.com). Store it as `CENTRAL_USERNAME` and `CENTRAL_PASSWORD` in the same environment.
