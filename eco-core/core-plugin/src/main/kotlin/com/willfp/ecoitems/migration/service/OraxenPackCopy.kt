package com.willfp.ecoitems.migration.service

import com.google.gson.GsonBuilder
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import java.io.File

/** Copies the Oraxen/Nexo pack folder and fills in generated equipment assets. */
internal class OraxenPackCopy(session: OraxenSession) {
    private val plugin = session.plugin
    private val dialect = session.dialect
    private val result = session.result
    private val source = session.source
    private val equipmentAssets = session.equipmentAssets

    fun copyPack() {
        val pack = source.resolve("pack")
        val target = plugin.dataFolder.resolve("pack")

        // Some setups keep external-pack folders at the source root instead
        // of under pack/external_packs - anything with an assets/ tree counts.
        val configDirs = setOf("items", "pack", "glyphs", "recipes", "messages", "sounds", "schematics")
        for (dir in source.listFiles().orEmpty()) {
            if (!dir.isDirectory || dir.name in configDirs || dir.name.startsWith("__")) continue
            val looseAssets = dir.resolve("assets")
            if (looseAssets.isDirectory) {
                result.assets += copyTree(looseAssets, target.resolve("assets"))
            }
        }

        if (!pack.isDirectory) {
            generateEquipment(target)
            return
        }

        when (dialect) {
            Dialect.ORAXEN -> {
                // Hybrid layout: the shortcut folders are minecraft-namespaced.
                for (root in listOf("textures", "models", "sounds", "font", "lang")) {
                    result.assets += copyTree(pack.resolve(root), target.resolve("assets/minecraft/$root"))
                }
                result.assets += copyTree(pack.resolve("assets"), target.resolve("assets"))
            }

            Dialect.NEXO -> {
                result.assets += copyTree(pack.resolve("assets"), target.resolve("assets"))
            }
        }

        // External packs holding the assets item configs reference get
        // flattened into the main pack (so generated models find their
        // files); standalone zips stay separate as imports.
        for (external in pack.resolve("external_packs").listFiles().orEmpty()) {
            val externalAssets = external.resolve("assets")
            when {
                externalAssets.isDirectory ->
                    result.assets += copyTree(externalAssets, target.resolve("assets"))

                external.isDirectory -> result.assets += copyTree(external, target.resolve("imports/${external.name}"))

                external.extension == "zip" -> {
                    val zipTarget = target.resolve("imports/${external.name}")
                    if (!zipTarget.exists() && !isJunk(external, pack)) {
                        external.copyTo(zipTarget)
                        result.assets++
                    }
                }
            }
        }

        generateEquipment(target)
    }

    /**
     * The source plugins generate the equipment assets for wearable armor at
     * pack build time from raw <set>_layer_1/2.png textures; without this,
     * equippable items reference equipment that doesn't exist and armor
     * renders invisible when worn.
     */
    private fun generateEquipment(target: File) {
        if (equipmentAssets.isEmpty()) {
            return
        }

        val assets = target.resolve("assets")
        val layerOnes = assets.walkTopDown()
            .filter { it.isFile && it.name.endsWith("_layer_1.png") }
            .toList()

        for (assetId in equipmentAssets.sorted()) {
            val namespace = assetId.substringBefore(':')
            val name = assetId.substringAfter(':').substringAfterLast('/')

            val definition = assets.resolve("$namespace/equipment/$name.json")
            if (definition.exists()) {
                continue
            }

            val layerOne = layerOnes.firstOrNull {
                it.name == "${name}_armor_layer_1.png" || it.name == "${name}_layer_1.png"
            }
            if (layerOne == null) {
                result.warn("Armor asset $assetId: no ${name}_layer_1.png texture found - the armor will be invisible when worn")
                continue
            }

            // The layer textures keep the namespace they were copied into.
            val textureNamespace = layerOne.relativeTo(assets).invariantSeparatorsPath.substringBefore('/')

            val humanoid = assets.resolve("$textureNamespace/textures/entity/equipment/humanoid/$name.png")
            humanoid.parentFile.mkdirs()
            layerOne.copyTo(humanoid, overwrite = true)
            result.assets++

            val layerTwo = File(layerOne.path.replace("_layer_1.png", "_layer_2.png"))
            if (layerTwo.exists()) {
                val leggings = assets.resolve("$textureNamespace/textures/entity/equipment/humanoid_leggings/$name.png")
                leggings.parentFile.mkdirs()
                layerTwo.copyTo(leggings, overwrite = true)
                result.assets++
            } else {
                result.warn("Armor asset $assetId: no ${name}_layer_2.png - leggings will render invisible")
            }

            val json = JsonObject()
            val layers = JsonObject()
            for (layerKey in listOf("humanoid", "humanoid_leggings")) {
                val entry = JsonObject()
                entry.addProperty("texture", "$textureNamespace:$name")
                val array = JsonArray()
                array.add(entry)
                layers.add(layerKey, array)
            }
            json.add("layers", layers)

            definition.parentFile.mkdirs()
            definition.writeText(
                GsonBuilder().setPrettyPrinting().create().toJson(json) + "\n"
            )
        }
    }
}
