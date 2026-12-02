import za.co.neroland.gradle.nerolandNode

// A Fabric node (:fabric:<mc>). Everything shared - Loom (loom-remap on obfuscated lines), common/ source, Maven
// publishing, Neroland Core, Sentry, JEI/EMI, unit tests, fabric.mod.json tokens, the wiki bundle, the access
// widener, runs, ecjCheck - is za.co.neroland.fabric; this file holds what NeroTech does differently.
plugins {
    id("za.co.neroland.fabric")
}

val node = nerolandNode
val jeiVersion = node.prop("jei_version_${node.mc}")
val emiFile = node.prop("emi_file_fabric_${node.mc}")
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

// The recipe-viewer plugins are listed only where their API exists (JEI where jei_version_<mc> is set, EMI on 26.x
// and 1.21.1).
node.tokens["recipe_viewer_entrypoints"] = (if (jeiVersion != null) """,
    "jei_mod_plugin": ["za.co.neroland.nerotech.compat.jei.NeroTechJeiPlugin"]""" else "") + (if (emiFile != null || emiVersion != null) """,
    "emi": ["za.co.neroland.nerotech.compat.emi.NeroTechEmiPlugin"]""" else "")
