import za.co.neroland.gradle.nerolandNode

// A MinecraftForge node (:forge:<mc>). Everything shared - ForgeGradle, JarJar, the legacy renamer, common/ source,
// Maven publishing, Neroland Core, Sentry, JEI/EMI, unit tests, mods.toml tokens, the wiki bundle, runs, ecjCheck -
// is za.co.neroland.forge; this file holds what NeroTech does differently.
plugins {
    id("za.co.neroland.forge")
}

val node = nerolandNode
val jeiVersion = node.prop("jei_version_${node.mc}")
val emiFile = node.prop("emi_file_neoforge_${node.mc}")
val emiVersion = node.prop("emi_version_${node.mc}")

// compat/emi compiles only where an EMI API exists for this line (the 26.x unofficial port, or official EMI on
// 1.21.1); compat/jei only where JEI does. From 1.21.2 JeiSyncedRecipes (no JEI import) stays: the loader's
// recipe-sync hook feeds it even on a line with no recipe viewer.
if (jeiVersion == null && emiFile == null && emiVersion == null) {
    if (node.eval(">=1.21.2")) {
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

dependencies {
    // NeroEconomy - OPTIONAL per-operation machine charges: compileOnly only (never bundled or required). Only
    // compat/neroeconomy/NeroEconomyBridge imports it, behind isModLoaded("neroeconomy"). Cells NeroEconomy has no
    // build for compile against a neighbouring line (neroeconomy_mc_* in gradle.properties).
    val neroeconomyVersion = rootProject.property("neroeconomy_version").toString()
    if (neroeconomyVersion.isNotEmpty()) {
        node.siblingCompileOnly("neroeconomy", neroeconomyVersion)
    }
}
