import dev.kikugie.stonecutter.build.StonecutterBuildExtension
import groovy.json.JsonOutput
import net.fabricmc.loom.api.LoomGradleExtensionAPI

// fabric: Fabric Loom. De-obfuscated 26.x: NO `mappings` line. Shares the common
// module's source directly (single copy -> no drift).

plugins {
    // Two Loom flavours from the same plugin jar: `fabric-loom` for de-obfuscated 26.x (no mappings, no
    // remap) and `fabric-loom-remap` for obfuscated 1.21.x (Mojang mappings + remapJar to intermediary).
    // Neither is applied here; the node picks one below from its Minecraft version.
    id("net.fabricmc.fabric-loom") apply false
    id("net.fabricmc.fabric-loom-remap") apply false
    id("eclipse")   // for eclipse.synchronizationTasks (VS Code / Buildship import hook)
    id("maven-publish")
}

val stonecutter = extensions.getByType<StonecutterBuildExtension>()
fun rootProp(name: String): String = rootProject.property(name).toString()
fun prop(name: String): String? = findProperty(name)?.toString()?.takeIf { it.isNotEmpty() }

// MC version comes from the Stonecutter node (e.g. :fabric:26.1.2), not a global property.
val mc: String = stonecutter.current.version
val preComponents = stonecutter.eval(mc, "<1.20.5")
// A cell NeroEconomy has no build for compiles against a neighbouring line (neroeconomy_mc_* in gradle.properties).
val economyApiMc = rootProject.findProperty("neroeconomy_mc_fabric_$mc")?.toString()?.takeIf { it.isNotEmpty() }
        ?: rootProject.findProperty("neroeconomy_mc_$mc")?.toString()?.takeIf { it.isNotEmpty() }
        ?: (if (!preComponents && mc.startsWith("1.20.")) "1.21.1" else mc)
// Minecraft before 26.1 ships obfuscated, so those cells need mappings and a remapped jar.
val obfuscated = mc.startsWith("1.")
apply(plugin = if (obfuscated) "net.fabricmc.fabric-loom-remap" else "net.fabricmc.fabric-loom")
// Loom is applied above (not in the plugins block), so it has no generated accessors: reach it by type.
val loom = extensions.getByType<LoomGradleExtensionAPI>()
// Minecraft range: 1.21.x cells are bounded to their API line (gradle.properties); 26.x keep >=mc.
val mcCeiling = prop("mc_ceiling_$mc")
val mcFloor = prop("mc_floor_$mc") ?: mc
val minecraftRequirement = if (mcCeiling != null) ">=$mcFloor <$mcCeiling" else ">=$mc"
val fabricApi = prop("fabric_api_version_$mc")
val jeiVersion = prop("jei_version_$mc")
val emiFile = prop("emi_file_fabric_$mc")
// Official EMI (dev.emi on the TerraformersMC maven) for lines the unofficial 26.x port does not cover (1.21.1).
val emiVersion = prop("emi_version_$mc")
val nerolandcoreVersion = prop("nerolandcore_version")
val neroeconomyVersion = rootProp("neroeconomy_version")

// This node's projectDir is <loader>/versions/<v>; the authoritative loader source +
// resources live in the BRANCH root (fabric/). Resolve branch-root paths via the parent.
val branchDir = project.parent!!.projectDir

// Distinct, descriptive jar name per cell (the node project is named after the MC version, so the
// default jar would be "<mc>-<version>.jar" and COLLIDE with the neoforge cell of the same version).
base { archivesName = "nerotech-fabric-$mc" }

// Publish this cell's jar to Maven Local (~/.m2) so add-on Nero mods (NeroPower) can declare NeroTech
// a dependency in dev: `za.co.neroland.nerotech:nerotech-fabric-<mc>:<version>`.
// We publish the standard `jar` (carries the expanded fabric.mod.json), exactly as Core does: on
// de-obfuscated 26.x there is no intermediary remap, so this is a valid consumable mod jar in dev. The
// nested Sentry jar (only in remapJar) is unneeded for a dev dependency — Sentry is already on the consumer
// classpath. Dependency-free POM on purpose. 1.21.x consumers remap NeroTech with modImplementation, so
// those cells publish the intermediary `remapJar` instead.
// `./gradlew publishToMavenLocal` installs every cell. Mirrors Neroland Core's publishing setup.
publishing {
    publications {
        register<MavenPublication>("mod") {
            groupId = rootProp("mod_group_id")
            artifactId = "nerotech-fabric-$mc"
            version = rootProp("mod_version")
            artifact(tasks.named(if (obfuscated) "remapJar" else "jar"))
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

// Pull in the shared common source + resources.
sourceSets.main.get().java.srcDir(rootProject.extra["commonJava"]!!)
sourceSets.main.get().resources.srcDir(rootProject.extra["commonResources"]!!)
// compat/emi compiles only where an EMI API exists for this Minecraft line (the 26.x unofficial port, or official
// EMI on 1.21.1). The other 1.21.x lines have no EMI at all, so the plugin is left out of their jars (and
// fabric.mod.json does not list the emi entrypoint there; see recipe_viewer_entrypoints).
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

// Plain-JVM unit tests (JUnit 5, no game bootstrap) — the same shared tests the neoforge nodes run,
// so a regression is caught on every loader instead of only one. They live in common/src/test/java
// (mirroring Core's layout) but `common` is not a Gradle project (see settings.gradle.kts), so each
// loader node wires the source dir itself.
// Loom has no equivalent of ModDevGradle's `addModdingDependenciesTo`, so the test source set simply
// inherits main's resolved classpath (de-obfuscated Minecraft + fabric-api + Core). testImplementation
// already extends implementation, which carries Core; the extendsFrom below adds Loom's Minecraft.
// Run with `gradlew :fabric:<mc>:test`; `build`/`check` runs them automatically.
sourceSets.test.get().java.srcDir("${rootProject.projectDir}/common/src/test/java")
configurations["testCompileClasspath"].extendsFrom(configurations["compileClasspath"])
configurations["testRuntimeClasspath"].extendsFrom(configurations["runtimeClasspath"])

dependencies {
    testImplementation(platform("org.junit:junit-bom:6.1.3"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.named<Test>("test") {
    useJUnitPlatform()
}

dependencies {
    "minecraft"("com.mojang:minecraft:$mc")
    if (obfuscated) {
        // Obfuscated 1.21.x: Mojang's official names, remapped to intermediary on jar. Mod dependencies
        // (loader, Fabric API, Core) go through modImplementation so Loom remaps them.
        "mappings"(loom.officialMojangMappings())
        "modImplementation"("net.fabricmc:fabric-loader:${rootProp("fabric_loader_version")}")
        if (fabricApi != null) {
            "modImplementation"("net.fabricmc.fabric-api:fabric-api:$fabricApi")
        }
        "modImplementation"("za.co.neroland.nerolandcore:nerolandcore-fabric-$mc:$nerolandcoreVersion")
    } else {
        // NOTE: no `mappings` — de-obfuscated 26.x needs none (Fabric Loom 1.17+).
        implementation("net.fabricmc:fabric-loader:${rootProp("fabric_loader_version")}")
        if (fabricApi != null) {
            implementation("net.fabricmc.fabric-api:fabric-api:$fabricApi")
        }

        // Neroland Core — REQUIRED shared foundation (machine/energy framework, progression gates, data
        // erasure). Plain `implementation` (NOT `include`) — matching how fabric-api is declared here: this
        // de-obf 26.x Loom setup omits `mappings`, so there is no intermediary→named remap and Loom's
        // `modImplementation` configuration isn't available. Core's classes land on the compile + dev-runtime
        // classpath and Fabric Loader discovers it as a mod via its bundled fabric.mod.json. Resolved from
        // mavenLocal(). Core loads BEFORE NeroTech (see fabric.mod.json depends).
        implementation("za.co.neroland.nerolandcore:nerolandcore-fabric-$mc:$nerolandcoreVersion")
    }

    // NeroEconomy — OPTIONAL per-operation machine charges: compileOnly ONLY (never bundled or
    // required). Only compat/neroeconomy/NeroEconomyBridge imports it, behind isModLoaded("neroeconomy").
    if (neroeconomyVersion.isNotEmpty()) {
        // 1.21.x publishes an intermediary jar, so Loom must remap it (modCompileOnly).
        if (obfuscated) {
            "modCompileOnly"("za.co.neroland.neroeconomy:neroeconomy-fabric-$economyApiMc:$neroeconomyVersion")
        } else {
            compileOnly("za.co.neroland.neroeconomy:neroeconomy-fabric-$economyApiMc:$neroeconomyVersion")
        }
    }

    // Nerospace — OPTIONAL planet-trait interop (Stage H): compileOnly ONLY, so the runtime-guarded
    // compat/NerospacePlanetCompat (shared common source) compiles against the semver-stable
    // Nerospace: NO build dependency at all — compat/NerospacePlanetCompat resolves the
    // za.co.neroland.nerospace.api facade by pure reflection at runtime. fabric.mod.json only
    // `suggests` nerospace; NeroTech builds and runs fully without it.

    // Sentry SDK (telemetry/NeroTechTelemetry): compile against it + embed it as a jar-in-jar so the
    // shipped Fabric jar carries it. Counterpart to the NeoForge JarJar bundling.
    implementation("io.sentry:sentry:8.64.0")
    "include"("io.sentry:sentry:8.64.0")

    // JEI (optional recipe-viewer compat). The shared compat/jei plugin lives in `common` and uses ONLY
    // the loader-agnostic JEI common API; on Fabric it compiles against the common + fabric APIs and loads
    // against the Fabric JEI mod at dev runtime. JEI is a soft dependency (compile-time API only; the mod
    // is runtime-only). Same per-MC version as NeoForge (jei_version_<mc>, BlameJared maven from the root).
    if (jeiVersion != null && obfuscated) {
        // 1.21.x: JEI's Fabric artifacts are intermediary-named, so they go through Loom's remap. JEI published
        // no Fabric build for 1.21.4, so that cell compiles against the (Mojang-named) common API only
        // (jei_fabric_<mc>=false in gradle.properties).
        if (findProperty("jei_fabric_$mc")?.toString() != "false") {
            "modCompileOnly"("mezz.jei:jei-$mc-common-api-intermediary:$jeiVersion")
            "modCompileOnly"("mezz.jei:jei-$mc-fabric-api:$jeiVersion")
            "modRuntimeOnly"("mezz.jei:jei-$mc-fabric:$jeiVersion")
        } else {
            compileOnly("mezz.jei:jei-$mc-common-api:$jeiVersion")
        }
    } else if (jeiVersion != null) {
        compileOnly("mezz.jei:jei-$mc-common-api:$jeiVersion")
        compileOnly("mezz.jei:jei-$mc-fabric-api:$jeiVersion")
        runtimeOnly("mezz.jei:jei-$mc-fabric:$jeiVersion")
    }

    // EMI (optional recipe-viewer compat; compat/emi loads only when EMI is present). EMI ships one jar per
    // loader with its API inside, so compile against the whole jar; it is never published as a dependency.
    // The dev client loads it only with -PwithEmi, so default runs keep the plain JEI setup. EMI finds the plugin through the `emi` entrypoint in
    // fabric.mod.json.
    if (emiFile != null) {
        compileOnly("curse.maven:emi-unofficial-port-unstable-1544558:$emiFile")
        if (project.hasProperty("withEmi")) {
            runtimeOnly("curse.maven:emi-unofficial-port-unstable-1544558:$emiFile")
        }
    }
    if (emiVersion != null) {
        "modCompileOnly"("dev.emi:emi-fabric:$emiVersion:api")
        if (project.hasProperty("withEmi")) {
            "modRuntimeOnly"("dev.emi:emi-fabric:$emiVersion")
        }
    }
}

// Expand fabric.mod.json from src/main/templates into a generated resources dir.
// The template is NOT under src/main/resources, so the IDE never copies a RAW
// (token-laden) fabric.mod.json into bin/main. eclipse.synchronizationTasks runs
// this on VS Code/Buildship import, so bin/main gets the EXPANDED manifest and
// Run & Debug works — while values stay dynamic (sourced from gradle.properties).
val generateModMetadata = tasks.register<ProcessResources>("generateModMetadata") {
    val props = mapOf(
        "java_version" to project.extra["javaRelease"],
        "mod_id" to rootProp("mod_id"),
        "mod_version" to rootProp("mod_version"),
        "mod_name" to rootProp("mod_name"),
        "mod_authors" to rootProp("mod_authors"),
        "mod_license" to rootProp("mod_license"),
        "fabric_loader_version" to rootProp("fabric_loader_version"),
        "minecraft_version" to mc,
        "minecraft_requirement" to minecraftRequirement,
        // The EMI plugin exists only where an EMI API does (26.x, 1.21.1), so only those manifests name it.
        "recipe_viewer_entrypoints" to (if (jeiVersion != null) """,
    "jei_mod_plugin": ["za.co.neroland.nerotech.compat.jei.NeroTechJeiPlugin"]""" else "") + (if (emiFile != null || emiVersion != null) """,
    "emi": ["za.co.neroland.nerotech.compat.emi.NeroTechEmiPlugin"]""" else ""),
        // Floor the required Core version at what we compile against so the loader refuses to
        // run against a Core too old to have the APIs it references.
        "nerolandcore_version" to nerolandcoreVersion,
    )
    inputs.properties(props)
    expand(props)
    from("$branchDir/src/main/templates")
    into(layout.buildDirectory.dir("generated/sources/modMetadata"))
}
sourceSets.main.get().resources.srcDir(generateModMetadata)
eclipse.synchronizationTasks(generateModMetadata)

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
eclipse.synchronizationTasks(generateWikiResources)

// The access widener's namespace differs by era: 26.x is `official` (de-obfuscated), 1.21.x is `named`
// (Mojang mappings, remapped in remapJar). The 1.21.x file is swapped into the jar under the same name.
val awFile = if (obfuscated) file("$branchDir/src/main/accesswidener/legacy.accesswidener")
        else file("$branchDir/src/main/resources/nerotech.accesswidener")
if (obfuscated) {
    tasks.named<ProcessResources>("processResources") {
        exclude("nerotech.accesswidener")
        from(awFile) { rename { "nerotech.accesswidener" } }
    }
}

loom.apply {
    accessWidenerPath.set(awFile)

    runs {
        maybeCreate("client").apply {
            client()
            // Do NOT let Loom write Eclipse *.launch files — they embed absolute machine
            // paths. The committed .vscode/launch.json (relative ${workspaceFolder}) is the
            // single source of truth for run/debug.
            ideConfigGenerated(false)
            runDir("runs/client")
        }
        maybeCreate("server").apply {
            server()
            ideConfigGenerated(false)
            runDir("runs/server")
        }
    }
}

// Loom creates each run's `runDir` lazily on first launch, but VS Code opens the
// debug terminal in that cwd BEFORE the program starts — so a never-yet-run config
// fails with "Starting directory (cwd) ... does not exist". Pre-create the dirs so
// the cwd always exists. Wired into (a) the Fabric preLaunchTask `configureLaunch`
// (runs before each launch) and (b) eclipse.synchronizationTasks (fresh IDE import).
val createFabricRunDirs = tasks.register("createFabricRunDirs") {
    description = "Pre-create Loom run directories so the IDE debug-terminal cwd exists before first launch."
    doLast {
        file("runs/client").mkdirs()
        file("runs/server").mkdirs()
    }
}
eclipse.synchronizationTasks(createFabricRunDirs)
tasks.matching { it.name == "configureLaunch" }.configureEach { dependsOn(createFabricRunDirs) }

// ecjCheck: run the Eclipse compiler over common + fabric main sources, with the same prefs as VS Code.
val ecj by configurations.creating
dependencies {
    ecj("org.eclipse.jdt:ecj:+")
}
tasks.register<JavaExec>("ecjCheck") {
    group = "verification"
    description = "Run the Eclipse (IDE) analyzer over common + fabric main sources and report its diagnostics."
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
