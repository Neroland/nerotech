import dev.kikugie.stonecutter.build.StonecutterBuildExtension
import groovy.json.JsonOutput

// neoforge: full NeoForge userdev via ModDevGradle. Shares the common module's
// source directly (single copy -> no drift).
//
// 26.2 note: until NeoForge 26.2 is on the public Maven, self-build the 26.2.x
// branch (`./gradlew :neoforge:publishToMavenLocal`) and set neo_version_26.2 to
// the version it prints — mavenLocal() below resolves it.

plugins {
    id("net.neoforged.moddev")
    id("maven-publish")
}

val stonecutter = extensions.getByType<StonecutterBuildExtension>()
fun rootProp(name: String): String = rootProject.property(name).toString()
fun prop(name: String): String? = findProperty(name)?.toString()?.takeIf { it.isNotEmpty() }

// MC version comes from the Stonecutter node (e.g. :neoforge:26.1.2), not a global property.
val mc: String = stonecutter.current.version
val preComponents = stonecutter.eval(mc, "<1.20.5")
// A cell NeroEconomy has no build for compiles against a neighbouring line (neroeconomy_mc_* in gradle.properties).
val economyApiMc = rootProject.findProperty("neroeconomy_mc_neoforge_$mc")?.toString()?.takeIf { it.isNotEmpty() }
        ?: rootProject.findProperty("neroeconomy_mc_$mc")?.toString()?.takeIf { it.isNotEmpty() }
        ?: (if (!preComponents && mc.startsWith("1.20.")) "1.21.1" else mc)
// Minecraft before 26.1 ships obfuscated (NeoForge 1.21.x still runs Mojang-named in dev).
val legacyMc = mc.startsWith("1.")
// Minecraft range: 1.21.x cells are bounded to their API line (gradle.properties); 26.x keep [mc,).
val mcCeiling = prop("mc_ceiling_$mc")
val mcFloor = prop("mc_floor_$mc") ?: mc
val neoVersion = prop("neo_version_$mc")
val jeiVersion = prop("jei_version_$mc")
val emiFile = prop("emi_file_neoforge_$mc")
// Official EMI (dev.emi on the TerraformersMC maven) for lines the unofficial 26.x port does not cover (1.21.1).
val emiVersion = prop("emi_version_$mc")
val nerolandcoreVersion = prop("nerolandcore_version")
val neroeconomyVersion = rootProp("neroeconomy_version")

// This node's projectDir is <loader>/versions/<v>; the authoritative loader source +
// templates live in the BRANCH root (neoforge/). Resolve branch-root paths via the parent.
val branchDir = project.parent!!.projectDir

// Distinct, descriptive jar name per cell (the node project is named after the MC version, so the
// default jar would be "<mc>-<version>.jar" and COLLIDE with the fabric cell of the same version).
base { archivesName = "nerotech-neoforge-$mc" }

// Publish this cell's jar to Maven Local (~/.m2) so add-on Nero mods (NeroPower) can declare NeroTech
// a dependency in dev: `za.co.neroland.nerotech:nerotech-neoforge-<mc>:<version>`.
// Dependency-free POM on purpose — the consumer already resolves Minecraft + the loader + Core itself
// (see USING-CORE.md); NeroTech's jar only layers its classes on top.
// `./gradlew publishToMavenLocal` installs all nine cells. Mirrors Neroland Core's publishing setup.
publishing {
    publications {
        register<MavenPublication>("mod") {
            groupId = rootProp("mod_group_id")
            artifactId = "nerotech-neoforge-$mc"
            version = rootProp("mod_version")
            artifact(tasks.named("jar"))
        }
    }
    // Remote target so a fresh CI runner / clone (empty ~/.m2) can resolve NeroTech — GitHub Packages
    // Maven for the NeroTech repo. `publishToMavenLocal` still works for local dev; `publish` (or
    // publishModPublicationToGitHubPackagesRepository) pushes here. Auth: gradle props gpr.user/gpr.key,
    // else env GITHUB_ACTOR/GITHUB_TOKEN (both present in GitHub Actions). Lazy getOrNull() means a
    // build that doesn't touch this repo (e.g. a contributor with no token) won't fail at configuration.
    // Privacy (POPIA/GDPR): publishes only build artifacts + version strings, no personal data.
    repositories {
        maven {
            name = "GitHubPackages"
            url = uri("https://maven.pkg.github.com/Neroland/nerotech")
            credentials {
                username = providers.gradleProperty("gpr.user").orElse(providers.environmentVariable("GITHUB_ACTOR")).orNull
                password = providers.gradleProperty("gpr.key").orElse(providers.environmentVariable("GITHUB_TOKEN")).orNull
            }
        }
    }
}

repositories {
    mavenLocal() // resolves a self-built NeoForge 26.2 until the official jar drops
}

// Pull in the shared common source + resources.
sourceSets.main.get().java.srcDir(rootProject.extra["commonJava"]!!)
sourceSets.main.get().resources.srcDir(rootProject.extra["commonResources"]!!)
// compat/emi compiles only where an EMI API exists for this Minecraft line (the 26.x unofficial port, or official
// EMI on 1.21.1). The other 1.21.x lines have no EMI at all, so the plugin is left out of their jars.
if (jeiVersion == null && emiFile == null && emiVersion == null) {
    if (stonecutter.eval(mc, ">=1.21.2")) {
        // JeiSyncedRecipes imports no JEI: from 1.21.2 the loader's recipe-sync hook still feeds it on a line
        // with no recipe viewer (1.21.3, 26.1, 26.1.1), so only the JEI plugin classes are left out.
        sourceSets.main.get().java.exclude(Spec<FileTreeElement> { e ->
            e.path.startsWith("za/co/neroland/nerotech/compat/jei/") && e.name != "JeiSyncedRecipes.java"
        })
    } else {
        sourceSets.main.get().java.exclude("za/co/neroland/nerotech/compat/jei/**")
    }
}
if (emiFile == null && emiVersion == null) {
    sourceSets.main.get().java.exclude("za/co/neroland/nerotech/compat/emi/**")
}
// The access transformer opens the 26.x BlockEntityType constructor; 1.21.x goes through Core's BlockEntityTypeCompat.
if (legacyMc) {
    tasks.named<ProcessResources>("processResources") {
        exclude("META-INF/accesstransformer.cfg")
    }
}

// Plain-JVM unit tests (JUnit 5, no game bootstrap). The shared tests live in
// common/src/test/java (mirroring Core's layout) but — since `common` is not a Gradle
// project (see settings.gradle.kts) — they are WIRED here, in the neoforge nodes only:
// ModDevGradle cleanly exposes the modding classpath to extra source sets via
// addModdingDependenciesTo (below), which Loom/ForgeGradle have no equivalent for.
// Run with `gradlew :neoforge:<mc>:test`; `build`/`check` runs them automatically.
sourceSets.test.get().java.srcDir("${rootProject.projectDir}/common/src/test/java")

dependencies {
    testImplementation(platform("org.junit:junit-bom:6.1.3"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.named<Test>("test") {
    useJUnitPlatform()
}

dependencies {
    // Neroland Core — REQUIRED shared foundation (machine/energy framework, progression gates, data
    // erasure). Compile + dev-runtime classpath; NOT jar-in-jar — Core ships as its own mod and loads
    // BEFORE NeroTech (see the mods.toml dependency). Resolved from mavenLocal() (nerolandcore-neoforge-<mc>).
    implementation("za.co.neroland.nerolandcore:nerolandcore-neoforge-$mc:$nerolandcoreVersion")

    // NeroEconomy — OPTIONAL per-operation machine charges: compileOnly ONLY (never bundled or
    // required). Only compat/neroeconomy/NeroEconomyBridge imports it, behind isModLoaded("neroeconomy").
    if (neroeconomyVersion.isNotEmpty()) {
        compileOnly("za.co.neroland.neroeconomy:neroeconomy-neoforge-$economyApiMc:$neroeconomyVersion")
    }

    // Nerospace — OPTIONAL planet-trait interop (Stage H): compileOnly ONLY, so the runtime-guarded
    // compat/NerospacePlanetCompat (shared common source) compiles against the semver-stable
    // Nerospace: NO build dependency at all — compat/NerospacePlanetCompat resolves the
    // za.co.neroland.nerospace.api facade by pure reflection at runtime. neoforge.mods.toml lists
    // nerospace as optional (ordering AFTER); NeroTech builds and runs fully without it.

    // Sentry SDK embedded via NeoForge JarJar so players need no extra download (JarJar dedupes if
    // another mod also ships Sentry). Adds it to the compile classpath AND the mod jar.
    "jarJar"(implementation("io.sentry:sentry:8.64.0")!!)

    // JEI (optional recipe-viewer compat; the compat/jei plugin loads only when JEI is present). The API
    // is compile-time; the full NeoForge artifact is runtime-only (dev/test) so it is never published as a
    // hard dependency. Per-MC-version via jei_version_<mc> (BlameJared maven, inherited from the root).
    if (jeiVersion != null) {
        compileOnly("mezz.jei:jei-$mc-common-api:$jeiVersion")
        compileOnly("mezz.jei:jei-$mc-neoforge-api:$jeiVersion")
        runtimeOnly("mezz.jei:jei-$mc-neoforge:$jeiVersion")
    }

    // EMI (optional recipe-viewer compat; compat/emi loads only when EMI is present). EMI ships one jar per
    // loader with its API inside, so compile against the whole jar; it is never published as a dependency.
    // The dev client loads it only with -PwithEmi, so default runs keep the plain JEI setup. NeoForge finds the plugin through @EmiEntrypoint.
    if (emiFile != null) {
        compileOnly("curse.maven:emi-unofficial-port-unstable-1544558:$emiFile")
        if (project.hasProperty("withEmi")) {
            runtimeOnly("curse.maven:emi-unofficial-port-unstable-1544558:$emiFile")
        }
    }
    if (emiVersion != null) {
        compileOnly("dev.emi:emi-neoforge:$emiVersion:api")
        if (project.hasProperty("withEmi")) {
            runtimeOnly("dev.emi:emi-neoforge:$emiVersion")
        }
    }
}

// Expand neoforge.mods.toml from src/main/templates into a generated resources dir
// (same pattern as the repo-root build). The template is NOT under src/main/resources,
// so the IDE never copies a RAW (token-laden) mods.toml into bin/main;
// neoForge.ideSyncTask runs this on IDE sync so bin/main gets the EXPANDED manifest
// and Run & Debug works — values stay dynamic (from gradle.properties).
val generateModMetadata = tasks.register<ProcessResources>("generateModMetadata") {
    val legacyMixins = stonecutter.eval(mc, "<1.20.4")
    // NeoForge 26.2 deprecated the `logoFile` property in favour of `bannerFile` (wide banner) and
    // `iconFile` (square icon); 26.2+ shows a dev-only warning screen for any mod still using it, while
    // 26.1.2's FML only understands `logoFile`. Our logo is a square 256x256 PNG, so emit `iconFile` on
    // 26.2+ and keep `logoFile` on 26.1.2 — one template, correct metadata on every cell, no warning.
    val mcParts = mc.split('.').filter { it.isNotEmpty() }.map { it.toInt() }
    val squareIconKey = mcParts[0] > 26 || (mcParts[0] == 26 && (mcParts.size < 2 || mcParts[1] >= 2))
    val modLogoEntry = (if (squareIconKey) "iconFile" else "logoFile") + " = \"nerotech_logo.png\""

    val props = mapOf(
        "mod_id" to rootProp("mod_id"),
        "mod_version" to rootProp("mod_version"),
        "mod_name" to rootProp("mod_name"),
        "mod_authors" to rootProp("mod_authors"),
        "mod_license" to rootProp("mod_license"),
        "mod_logo_entry" to modLogoEntry,
        "minecraft_version_range" to (if (mcCeiling != null) "[$mcFloor,$mcCeiling)" else "[$mc,)"),
        // Floor the required Core version at what we compile against so Forge refuses to
        // load against a Core too old to have the APIs it references, instead of crashing
        // at registration.
        "nerolandcore_version_range" to "[$nerolandcoreVersion,2.0)",
    )
    inputs.properties(props)
    expand(props)
    from("$branchDir/src/main/templates")
    if (stonecutter.eval(mc, "<1.20.5")) {
        filesMatching("META-INF/neoforge.mods.toml") {
            name = "mods.toml"
            filter { line: String ->
                line.replace("type = \"required\"", "mandatory = true")
                        .replace("type = \"optional\"", "mandatory = false")
            }
            // NeoForge before 20.4 has no [[mixins]] table: the config is declared in the jar manifest instead.
            if (legacyMixins) {
                filter { line: String -> if (line == "[[mixins]]" || line == "config = \"nerotech-common.mixins.json\"") "" else line }
            }
        }
    }
    into(layout.buildDirectory.dir("generated/sources/modMetadata"))
}
sourceSets.main.get().resources.srcDir(generateModMetadata)

// Bundle the in-repo wiki/ pages as runtime classpath resources under assets/nerotech/wiki/ so the
// NeroLink `wiki` section (link.WikiLibrary) can serve them on the server. wiki/ stays the single
// source of truth; a generated index.json (slug + title per page) rides along, since classpath
// directory listing is unreliable across loaders.
val generateWikiResources = tasks.register<Copy>("generateWikiResources") {
    val wikiSrcDir = file("${rootProject.projectDir}/wiki")
    from(wikiSrcDir) {
        include("*.md")
        into("assets/nerotech/wiki")
    }
    into(layout.buildDirectory.dir("generated/sources/wiki"))
    doLast {
        val outDir = layout.buildDirectory.dir("generated/sources/wiki/assets/nerotech/wiki").get().asFile
        outDir.mkdirs()
        val entries = mutableListOf<Pair<String, String>>()
        (wikiSrcDir.listFiles() ?: emptyArray())
                .filter { it.isFile && it.name.endsWith(".md") }
                .sortedBy { it.name }
                .forEach { f ->
                    val slug = f.name.substring(0, f.name.length - 3)
                    var title = slug.replace('-', ' ')
                    for (line in f.readLines(Charsets.UTF_8)) {
                        val t = line.trim()
                        if (t.startsWith("# ")) {
                            title = t.substring(2).trim()
                            break
                        }
                        if (t.isNotEmpty()) {
                            break
                        }
                    }
                    entries += slug to title
                }
        val sb = StringBuilder("{\n  \"pages\": [\n")
        entries.forEachIndexed { i, e ->
            sb.append("    {\"slug\": ").append(JsonOutput.toJson(e.first))
                    .append(", \"title\": ").append(JsonOutput.toJson(e.second)).append("}")
                    .append(if (i < entries.size - 1) "," else "").append("\n")
        }
        sb.append("  ]\n}\n")
        File(outDir, "index.json").writeText(sb.toString(), Charsets.UTF_8)
    }
}
sourceSets.main.get().resources.srcDir(generateWikiResources)

if (stonecutter.eval(mc, "<1.20.4")) {
    tasks.named<Jar>("jar") {
        manifest.attributes(mapOf("MixinConfigs" to "nerotech-common.mixins.json"))
    }
}

// These NeoForge POMs (20.2, 20.3, 20.5) predate the ModDevGradle variants. The original userdev jar supplies
// the game patches and the original POM supplies dependencies for the compile and test classpaths.
if (mc in listOf("1.20.2", "1.20.3", "1.20.5")) {
    val legacyNeoVersion = neoVersion!!
    dependencies.components.withModule("net.neoforged:neoforge") {
        val details = this
        if (details.id.version == legacyNeoVersion) {
            details.withVariant("sources") {
                withDependencies { clear() }
            }
            details.addVariant("legacyModDevBundle") {
                withCapabilities { addCapability("net.neoforged", "neoforge-moddev-bundle", legacyNeoVersion) }
                withFiles { addFile("neoforge-$legacyNeoVersion-userdev.jar") }
            }
            listOf("compile", "runtime").forEach { pomVariant ->
                details.addVariant("legacyModDev-$pomVariant", pomVariant) {
                    withCapabilities {
                        removeCapability("net.neoforged", "neoforge")
                        addCapability("net.neoforged", "neoforge-dependencies", legacyNeoVersion)
                    }
                    withFiles { removeAllFiles() }
                }
            }
        }
    }
}

neoForge {
    // setVersion (NOT `version =`, which would set the Gradle project's version in Kotlin).
    setVersion(neoVersion)
    ideSyncTask(generateModMetadata)

    // Give the unit-test source set the same (de-obfuscated) Minecraft + NeoForge classpath as
    // main, so tests can construct game-typed objects (PollutionState/SavedData) without a
    // running server. testImplementation already extends implementation, which carries Core.
    addModdingDependenciesTo(sourceSets.test.get())

    // The access transformer opens the 26.x BlockEntityType constructor; 1.21.x builds its block-entity
    // types through Core's BlockEntityTypeCompat instead, so those cells need none.
    val at = rootProject.file("common/src/main/resources/META-INF/accesstransformer.cfg")
    if (at.exists() && !legacyMc) {
        accessTransformers.from(at.absolutePath)
    }

    runs {
        register("client") {
            client()
            gameDirectory.set(file("runs/client"))
        }
        register("server") {
            server()
            gameDirectory.set(file("runs/server"))
        }

        // Stop ModDevGradle from (re)generating absolute, machine-specific
        // "neoforge - Client/Server" entries into multiloader/.vscode/launch.json
        // on every Gradle/IDE sync. The committed relative configs
        // (${workspaceFolder} + preLaunchTask) are the source of truth.
        // Mirrors the root build's runs.configureEach { disableIdeRun() }.
        configureEach {
            disableIdeRun()
            // ModDevGradle run tasks IGNORE Gradle's `--debug-jvm` (unlike Fabric Loom), so VS Code
            // can't attach. Opt-in JDWP agent instead: the 'ML: Debug NeoForge ...' tasks pass
            // `-PnerotechDebug`, which makes the game JVM suspend listening on :5005 so the matching
            // 'Debug: NeoForge ...' attach config can connect. No effect on normal runs/builds.
            if (project.hasProperty("nerotechDebug")) {
                jvmArguments.add("-agentlib:jdwp=transport=dt_socket,server=y,suspend=y,address=*:5005")
            }
        }
    }

    mods {
        register(rootProp("mod_id")) {
            sourceSet(sourceSets.main.get())
        }
    }
}

// ecjCheck: run the Eclipse compiler (the SAME analyzer VS Code's Java extension uses) over the shared
// common + neoforge main sources, with the repo-root tools/ecj.prefs mirroring the IDE's diagnostic
// settings. Surfaces Problems-panel diagnostics (null analysis, unused members, unnecessary
// suppressions, ...) from the command line / gradle MCP. Warnings are reported in the log; the task only
// FAILS on real errors. The NeoForge module is analysed because its compile classpath resolves the full
// vanilla + NeoForge API (common alone is raw vanilla and won't resolve loader-facing references), and
// its main sourceSet already includes the common sources (srcDir above). Mirrors the repo-root ecjCheck.
val ecj by configurations.creating
dependencies {
    ecj("org.eclipse.jdt:ecj:+")
}
tasks.register<JavaExec>("ecjCheck") {
    group = "verification"
    description = "Run the Eclipse (IDE) analyzer over common + neoforge main sources and report its diagnostics."
    notCompatibleWithConfigurationCache("assembles the analysis classpath at execution time")
    dependsOn(tasks.named("compileJava"))
    classpath = ecj
    mainClass = "org.eclipse.jdt.internal.compiler.batch.Main"
    val exec = this
    doFirst {
        val main = sourceSets.main.get()
        val analysisCp = (main.compileClasspath.files + main.output.files)
                .filter { it.exists() }
                .joinToString(File.pathSeparator)
        val srcDirs = main.java.srcDirs.filter { it.exists() }.map { it.absolutePath }
        exec.args = listOf(
                "--release", "${project.extra["javaRelease"]}",
                "-proc:none",
                "-d", "none",
                "-properties", rootProject.file("tools/ecj.prefs").absolutePath,
                // No '-warn:' override — tools/ecj.prefs is the single source of truth for severities.
                // A CLI -warn:+token forces a category ON regardless of the prefs `ignore`, so the
                // framework-interop nullness categories would re-appear. nullanalysis=enabled in the
                // prefs already turns annotation-based analysis on for the genuine categories.
                "-annotationpath", "CLASSPATH",
                "-classpath", analysisCp,
        ) + srcDirs
    }
}
