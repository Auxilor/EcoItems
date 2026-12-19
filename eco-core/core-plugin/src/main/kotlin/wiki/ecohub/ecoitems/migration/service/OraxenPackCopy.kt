package wiki.ecohub.ecoitems.migration.service

import com.google.gson.GsonBuilder
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import java.io.File

private val CONFIG_DIRS = setOf("items", "pack", "glyphs", "recipes", "messages", "sounds", "schematics")

/**
 * Copies the Oraxen/Nexo pack folder and fills in generated equipment assets.
 *
 * `copyLooseAssets`: Some setups keep external-pack folders at the source root instead
 * of under pack/external_packs - anything with an assets/ tree counts.
 *
 * In `copyPackFolder`: Hybrid layout: the shortcut folders are minecraft-namespaced.
 * External packs holding the assets item configs reference get flattened into the
 * main pack (so generated models find their files); standalone zips stay separate
 * as imports.
 *
 * `generateEquipment`: The source plugins generate the equipment assets for wearable
 * armor at pack build time from raw <set>_layer_1/2.png textures; without this,
 * equippable items reference equipment that doesn't exist and armor renders
 * invisible when worn. The layer textures keep the namespace they were copied into.
 */
internal class OraxenPackCopy(session: OraxenSession) {
    private val plugin = session.plugin
    private val dialect = session.dialect
    private val result = session.result
    private val source = session.source
    private val equipmentAssets = session.equipmentAssets

    /**
     * Some setups keep external-pack folders at the source root instead
     * of under pack/external_packs - anything with an assets/ tree counts.
     *
     * Hybrid layout: the shortcut folders are minecraft-namespaced.
     *
     * External packs holding the assets item configs reference get
     * flattened into the main pack (so generated models find their
     * files); standalone zips stay separate as imports.
     */
    fun copyPack() {
        val pack = source.resolve("pack")
        val target = plugin.dataFolder.resolve("pack")

        copyLooseAssets(target)

        if (pack.isDirectory) {
            copyPackFolder(pack, target)
        }

        generateEquipment(target)
    }

    private fun copyLooseAssets(target: File) {
        val looseDirs = source.listFiles().orEmpty().filter { dir ->
            dir.isDirectory && dir.name !in CONFIG_DIRS && !dir.name.startsWith("__")
        }

        for (dir in looseDirs) {
            val looseAssets = dir.resolve("assets")
            if (looseAssets.isDirectory) {
                result.assets += copyTree(from = looseAssets, to = target.resolve("assets"))
            }
        }
    }

    private fun copyPackFolder(pack: File, target: File) {
        if (dialect == Dialect.ORAXEN) {
            for (root in listOf("textures", "models", "sounds", "font", "lang")) {
                result.assets += copyTree(from = pack.resolve(root), to = target.resolve("assets/minecraft/$root"))
            }
        }
        result.assets += copyTree(from = pack.resolve("assets"), to = target.resolve("assets"))

        for (external in pack.resolve("external_packs").listFiles().orEmpty()) {
            copyExternal(external, pack, target)
        }
    }

    private fun copyExternal(external: File, pack: File, target: File) {
        val externalAssets = external.resolve("assets")
        val zipTarget = target.resolve("imports/${external.name}")

        when {
            externalAssets.isDirectory -> {
                result.assets += copyTree(from = externalAssets, to = target.resolve("assets"))
            }

            external.isDirectory -> {
                result.assets += copyTree(from = external, to = zipTarget)
            }

            external.extension == "zip" && !zipTarget.exists() && !isJunk(file = external, root = pack) -> {
                external.copyTo(zipTarget)
                result.assets++
            }

            else -> Unit
        }
    }

    private fun generateEquipment(target: File) {
        val assets = target.resolve("assets")
        val layerOnes = if (equipmentAssets.isEmpty()) {
            emptyList()
        } else {
            assets.walkTopDown().filter { it.isFile && it.name.endsWith("_layer_1.png") }.toList()
        }

        for (assetId in equipmentAssets.sorted()) {
            generateEquipment(assetId, assets, layerOnes)
        }
    }

    private fun generateEquipment(assetId: String, assets: File, layerOnes: List<File>) {
        val namespace = assetId.substringBefore(':')
        val name = assetId.substringAfter(':').substringAfterLast('/')
        val definition = assets.resolve("$namespace/equipment/$name.json")
        val layerOne = if (definition.exists()) {
            null
        } else {
            layerOnes.firstOrNull { it.name == "${name}_armor_layer_1.png" || it.name == "${name}_layer_1.png" }
        }

        if (!definition.exists() && layerOne == null) {
            result.warn(
                "Armor asset $assetId: no ${name}_layer_1.png texture found - the armor will be invisible when worn"
            )
        }

        if (layerOne != null) {
            val textureNamespace = layerOne.relativeTo(assets).invariantSeparatorsPath.substringBefore('/')
            copyLayers(assetId, name, layerOne, assets.resolve("$textureNamespace/textures/entity/equipment"))
            writeDefinition(definition, "$textureNamespace:$name")
        }
    }

    private fun copyLayers(assetId: String, name: String, layerOne: File, equipment: File) {
        val humanoid = equipment.resolve("humanoid/$name.png")
        humanoid.parentFile.mkdirs()
        layerOne.copyTo(humanoid, overwrite = true)
        result.assets++

        val layerTwo = File(layerOne.path.replace(oldValue = "_layer_1.png", newValue = "_layer_2.png"))
        if (layerTwo.exists()) {
            val leggings = equipment.resolve("humanoid_leggings/$name.png")
            leggings.parentFile.mkdirs()
            layerTwo.copyTo(leggings, overwrite = true)
            result.assets++
        } else {
            result.warn("Armor asset $assetId: no ${name}_layer_2.png - leggings will render invisible")
        }
    }

    private fun writeDefinition(definition: File, texture: String) {
        val layers = JsonObject()
        for (layerKey in listOf("humanoid", "humanoid_leggings")) {
            val entry = JsonObject()
            entry.addProperty("texture", texture)
            layers.add(layerKey, JsonArray().apply { add(entry) })
        }
        val json = JsonObject()
        json.add("layers", layers)

        definition.parentFile.mkdirs()
        definition.writeText(GsonBuilder().setPrettyPrinting().create().toJson(json) + "\n")
    }
}
