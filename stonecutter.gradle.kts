import groovy.json.JsonOutput
import groovy.json.JsonSlurper
import za.co.neroland.gradle.findPython
import za.co.neroland.gradle.jsonMap
import za.co.neroland.gradle.pyenvRoot
import za.co.neroland.gradle.pythonCandidates
import za.co.neroland.gradle.runPythonTool

// Stonecutter controller: the root project's build script (Stonecutter repoints rootProject.buildFileName here).
// The shared node configuration (Java release per line, repositories, common/ processing and renames, resource
// overlays, legacy datapack rewrites, Eclipse projects, syncModels/genAssets) is za.co.neroland.controller; this
// file holds what NeroTech does differently.
plugins {
    id("za.co.neroland.controller")
}

// The version checked out in the IDE / used by a plain `build`. Switch with the generated
// `stonecutterSwitchTo<v>` tasks (or the IDE button). A string LITERAL: Stonecutter rewrites it in place on switch.
stonecutter active "26.4.1"

neroland {
    dependsOnCore = true
    // NeroEconomy (optional, compileOnly): mavenLocal() or its GitHub Packages repository.
    sibling("neroeconomy")
    wikiResources = true
    testLoaders = setOf("neoforge", "forge", "fabric")
    // NeoForge mods.toml uses `mandatory` below 1.20.5.
    legacyDependencyBelow = "1.20.5"
    // The access transformer opens the 26.x BlockEntityType constructor; 1.21.x goes through Core's
    // BlockEntityTypeCompat instead.
    accessTransformer = { !it.startsWith("1.") }
    forgeJarJarMetadataSplit = false
    fabricLegacyAccessWidener = { "legacy.accesswidener" }
    legacyItemModels = false
    legacyLootMatchTool = false
    legacyAdvancementBackgrounds = true
    genAssetsScripts = listOf("tools/gen_textures.py")
    legacyRecipes {
        unlocks = false
        // input_a / input_b: the collider recipes (nerotech:collider); catalyst: process recipes.
        ingredientKeys += listOf("input_a", "input_b", "catalyst")
        // 0.8.0 process recipes: items[].ingredient.
        transform { json, toLegacy ->
            val items = json["items"]
            if (items is List<*>) {
                json["items"] = items.map { e ->
                    if (e is Map<*, *> && e["ingredient"] != null) LinkedHashMap(jsonMap(e)).apply { put("ingredient", toLegacy(e["ingredient"])) } else e
                }
            }
        }
    }

    // Mechanical renames for older lines, applied after Neroland Core's baseline.
    rename("1.20.5", """\bprotected (List<ItemStack> getDrops|boolean isRandomlyTicking|void randomTick)\(""", "public \$1(")
    rename("1.20.5", """\bItem\.TooltipContext context\b""", "net.minecraft.world.level.Level context")
    rename("1.20.3", """\bTransparentBlock\b""", "GlassBlock")
    rename("1.20.2", """\bIngredient\.CODEC(?=\.encodeStart\(this\.ops, ingredient\))""", "za.co.neroland.nerotech.recipe.LegacyRecipeData.INGREDIENT")
    rename("1.20.5", """\bprotected (BlockState rotate|BlockState mirror|RenderShape getRenderShape|BlockState updateShape|void onRemove|void onPlace|void tick|void neighborChanged|void entityInside|VoxelShape getShape|VoxelShape getCollisionShape|float getDestroyProgress|boolean hasAnalogOutputSignal|int getAnalogOutputSignal|void renderWidget)\(""", "public \$1(")
    rename("1.20.5", """\b(c|out)\.vertex\(pose,""", "\$1.vertex(pose.pose(),")
    rename("1.20.5", """\.normal\(pose,""", ".normal(pose.normal(),")
    rename("1.20.5", """\bItemStack\.isSameItemSameComponents\(""", "ItemStack.isSameItemSameTags(")
    rename("1.20.5", """\bMath\.clamp\(""", "net.minecraft.util.Mth.clamp(")
    rename("1.20.5", """\bIngredient\.CODEC(?=\.(?:fieldOf\("(?:ingredient|input_a|input_b)"\)|optionalFieldOf\("catalyst"\)))""", "LegacyRecipeData.INGREDIENT")
    rename("1.20.5", """\bItemStack\.STRICT_CODEC(?=\.fieldOf\("result"\))""", "LegacyRecipeData.RESULT")
    rename("1.20.5", """((?:CountedIngredient|ChanceResult)\.CODEC)\.listOf\(0, (MAX_ITEMS|MAX_RESULTS)\)""", "LegacyRecipeData.list(\$1, \$2)")
    rename("1.20.5", """getResultItem\(net\.minecraft\.core\.HolderLookup\.Provider registries\)""", "getResultItem(net.minecraft.core.RegistryAccess registries)")
    rename("1.20.5", """assemble\(((?:Process|Collider)RecipeInput input), net\.minecraft\.core\.HolderLookup\.Provider registries\)""", "assemble(\$1, net.minecraft.core.RegistryAccess registries)")
    rename("1.20.5", """void saveAdditional\(((?:net\.minecraft\.nbt\.)?CompoundTag \w+), (?:net\.minecraft\.core\.)?HolderLookup\.Provider registries\)""", "void saveAdditional(\$1)")
    rename("1.20.5", """protected void loadAdditional\(((?:net\.minecraft\.nbt\.)?CompoundTag \w+), (?:net\.minecraft\.core\.)?HolderLookup\.Provider registries\)""", "public void load(\$1)")
    rename("1.20.5", """super\.saveAdditional\((\w+), registries\)""", "super.saveAdditional(\$1)")
    rename("1.20.5", """super\.loadAdditional\((\w+), registries\)""", "super.load(\$1)")
    rename("1.20.5", """(ValueInput|ValueOutput)\.of\((\w+), registries\)""", "\$1.of(\$2, null)")
    rename("1.20.5", """CompoundTag getUpdateTag\(HolderLookup\.Provider registries\)""", "CompoundTag getUpdateTag()")
    rename("1.20.5", """super\.getUpdateTag\(registries\)""", "super.getUpdateTag()")
    rename("1.20.5", """getUpdateTag\(level\.registryAccess\(\)\)""", "getUpdateTag()")
    rename("1.20.5", """saveCustomOnly\(registries\)""", "saveWithoutMetadata()")
    rename("1.20.5", """\bItemStack\.OPTIONAL_CODEC\b""", "ItemStack.CODEC")
    rename("1.20.2", """\bAdvancementHolder\b""", "Advancement")
    rename("1.20.2", """(\.getAdvancements\(\)|\bmanager)\.get\((step\.advancement\(\)|advancement)\)""", "\$1.getAdvancement(\$2)")
    rename("1.20.5", """(context\.getItemInHand\(\)|\b(?!components\b)\w+)\.get\(((?:ModDataComponents|ToolsContent|ExtractionContent|FactoryContent)\.[A-Z_]+)\.get\(\)\)""", "\$2.read(\$1)")
    rename("1.20.5", """(context\.getItemInHand\(\)|\b\w+)\.set\(((?:ModDataComponents|ToolsContent|ExtractionContent|FactoryContent)\.[A-Z_]+)\.get\(\),\s*""", "\$2.write(\$1, ")
    rename("1.20.5", """\b(\w+)\.remove\(((?:ModDataComponents|ToolsContent|ExtractionContent|FactoryContent)\.[A-Z_]+)\.get\(\)\)""", "\$2.clear(\$1)")
    rename("1.20.5", """\bItemStack\.isSameItemSameComponents\(""", "ItemStack.isSameItemSameTags(")
    rename("1.20.5", """\.getOrThrow\(\)""", ".result().orElseThrow()")
    rename("1.21", """import net\.minecraft\.world\.item\.crafting\.SingleRecipeInput;""", "import net.minecraft.world.SimpleContainer;")
    rename("1.21", """\bSingleRecipeInput\b(?=\s+\w+\s*=|\()""", "SimpleContainer")
    rename("1.21", """(\.getRecipeFor\([^;\r\n]*, )(this\.(?:lastRecipe|cachedRecipe|cached))\)""", "\$1\$2 == null ? null : \$2.id())")
    // 1.21.2 made blocks/items carry their registry key in their Properties (mandatory .setId(key)); before
    // it the method does not exist and the id comes from registration alone.
    rename("1.21.2", """\.setId\(key\)""", "")
    // Block-entity renderers: 26.1 moved CameraRenderState into state.level; 1.21.11 split RenderType's
    // factories out into rendertype.RenderTypes (same methods).
    rename("26.1", """import net\.minecraft\.client\.renderer\.state\.level\.CameraRenderState;""", "import net.minecraft.client.renderer.state.CameraRenderState;")
    rename("1.21.11", """import net\.minecraft\.client\.renderer\.rendertype\.(RenderTypes|RenderType);""", "import net.minecraft.client.renderer.RenderType;")
    rename("1.21.11", """\bRenderTypes\.entityCutout\(""", "RenderType.entityCutout(")
    // Before 1.21.9 there is no render-state API (extract a state, then submit geometry). The renderers run
    // on look-alikes in client.render.legacy instead, adapted to the old renderer by LegacyBlockEntityRenderer.
    rename("1.21.9", """import net\.minecraft\.client\.renderer\.(?:[a-z]+\.)*(SubmitNodeCollector|CameraRenderState|BlockEntityRenderer|BlockEntityRenderState|ModelFeatureRenderer|ItemStackRenderState);""", "import za.co.neroland.nerotech.client.render.legacy.\$1;")
    // GUI: 26.1 renamed the container-screen label hook and the GuiGraphics draw calls this codebase makes
    // on its `extractor` receiver (same arguments). The other extract* hooks are //? blocks in the screens.
    rename("26.1", """\bextractLabels\(""", "renderLabels(")
    rename("26.1", """\bextractor\.text\(""", "extractor.drawString(")
    rename("26.1", """\bextractor\.centeredText\(""", "extractor.drawCenteredString(")
    rename("26.1", """\b(extractor|g)\.item\(""", "\$1.renderItem(")
    // 1.21.2 added Level.recipeAccess(); before it the server level's recipe manager is getRecipeManager().
    rename("1.21.2", """\.recipeAccess\(\)""", ".getRecipeManager()")
    rename("1.20.5", """((?:\.getRecipeFor\([^;\r\n]*\.id\(\)\)))(?=;)""", "\$1.map(com.mojang.datafixers.util.Pair::getSecond)")
    rename("1.20.2", """import net\.minecraft\.world\.item\.crafting\.RecipeHolder;""", "import za.co.neroland.nerotech.recipe.LegacyRecipeHolder;")
    rename("1.20.2", """\bRecipeHolder\b""", "LegacyRecipeHolder")
    rename("1.20.2", """(\.getRecipeFor\((?:RecipeType\.CRAFTING, input, serverLevel|RecipeType\.SMELTING, input, level)\))(?=;)""", "\$1.map(LegacyRecipeHolder::of)")
    rename("1.20.2", """(\.map\(com\.mojang\.datafixers\.util\.Pair::getSecond\))(?=;)""", "\$1.map(LegacyRecipeHolder::of)")
    rename("1.20.2", """((?:srv\.getRecipeManager\(\)|manager)\.getRecipes\(\))(?=\)\s*\{)""", "LegacyRecipeHolder.wrapAll(\$1)")
    // 1.21.2 renamed the build-height bounds: getMinBuildHeight() -> getMinY(), and getMaxY() is the highest
    // buildable Y (the old exclusive getMaxBuildHeight() minus one).
    rename("1.21.2", """\blevel\.getMinY\(\)""", "level.getMinBuildHeight()")
    rename("1.21.2", """\blevel\.getMaxY\(\)""", "(level.getMaxBuildHeight() - 1)")
    // 1.21.5 introduced DataComponentGetter; before it block entities read implicit components through
    // the inherited (protected) BlockEntity.DataComponentInput, which needs no import (same get(type)).
    rename("1.21.5", """import net\.minecraft\.core\.component\.DataComponentGetter;""", "")
    rename("1.21.5", """\bDataComponentGetter\b""", "DataComponentInput")
    // JEI 19 (Minecraft 1.21.1) names its recipe-type class mezz.jei.api.recipe.RecipeType (IRecipeType from
    // JEI 20 on). Fully qualified, because Minecraft has a RecipeType too.
    rename("1.21.2", """import mezz\.jei\.api\.recipe\.types\.IRecipeType;""", "")
    rename("1.21.2", """\bIRecipeType\b""", "mezz.jei.api.recipe.RecipeType")
}

@Suppress("UNCHECKED_CAST")
fun jsonMapOrNull(v: Any?): MutableMap<String, Any?>? = v as? MutableMap<String, Any?>

fun rewriteLegacyJava17Resources(project: Project, destinationDir: File) {
    val jsonReader = JsonSlurper()
    project.fileTree(destinationDir).matching {
        include("data/nerotech/advancements/**/*.json")
    }.forEach { file ->
        val advancement = jsonMap(jsonReader.parse(file))
        val icon = jsonMapOrNull(jsonMapOrNull(advancement["display"])?.get("icon"))
        if (icon?.get("id") != null) {
            icon["item"] = icon.remove("id")
        }
        jsonMapOrNull(advancement["criteria"])?.values?.forEach { c ->
            val criterion = jsonMap(c)
            if (criterion["trigger"] == "minecraft:inventory_changed") {
                (jsonMap(criterion["conditions"])["items"] as? List<*>)?.forEach { p ->
                    val predicate = jsonMap(p)
                    if (predicate["items"] is String) {
                        val item = predicate.remove("items") as String
                        if (item.startsWith("#")) {
                            predicate["tag"] = item.substring(1)
                        } else {
                            predicate["items"] = listOf(item)
                        }
                    }
                }
            }
        }
        file.writeText(JsonOutput.toJson(advancement), Charsets.UTF_8)
    }
    val veinTag = File(destinationDir, "data/nerotech/tags/blocks/power_drill/vein.json")
    if (veinTag.isFile) {
        val tag = jsonMap(jsonReader.parse(veinTag))
        tag["values"] = (tag["values"] as List<*>).flatMap { entry ->
            if (entry == "#c:ores") listOf(
                    linkedMapOf<String, Any?>("id" to "#c:ores", "required" to false),
                    linkedMapOf<String, Any?>("id" to "#forge:ores", "required" to false)
            ) else listOf(entry)
        }
        veinTag.writeText(JsonOutput.toJson(tag), Charsets.UTF_8)
    }
}

// 1.20-1.20.4: NeroTech's legacy mining-tool mixin and the pre-1.20.5 advancement / vein-tag shapes.
subprojects {
    if (name in listOf("1.20", "1.20.1", "1.20.2", "1.20.3", "1.20.4")) {
        tasks.withType<ProcessResources>().matching { it.name == "processResources" }.configureEach {
            val pr = this
            filesMatching("nerotech-common.mixins.json") {
                filter { line: String -> line.replace("\"mixins\": []", "\"mixins\": [\"LegacyMiningToolMixin\"]") }
            }
            doLast {
                rewriteLegacyJava17Resources(project, pr.destinationDir)
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Re-render the PULSE .mcmeta animations for the MULTILOADER (machine fronts + the fusion plasma BER sprite):
// `./gradlew genAnim` (tools/gen_animations.py --multiloader). genAssets already writes finished strips for the
// textures it paints; this pass animates raw ones and leaves finished strips alone, so it is idempotent. Needs Pillow. Override Python with -PpythonCmd=.
// ---------------------------------------------------------------------------
tasks.register("genAnim") {
    group = "nerotech"
    description = "Rebuild PULSE animation strips + .mcmeta on the machine fronts (idempotent)."
    val repoRoot = rootProject.projectDir
    val pythonOverride = providers.gradleProperty("pythonCmd").orNull
    val pyenv = pyenvRoot()
    doLast {
        val python = findPython(pythonCandidates(pythonOverride, pyenv), repoRoot)
                ?: throw GradleException("genAnim: no Python found; set -PpythonCmd=<path>. pyenv root: $pyenv")
        runPythonTool(python, listOf("tools/gen_animations.py", "--multiloader"), repoRoot, "gen_animations.py")
    }
}
