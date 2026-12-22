package wiki.ecohub.ecoitems.migration.service

import org.bukkit.configuration.ConfigurationSection
import org.bukkit.configuration.file.YamlConfiguration

/** Item-level texture/model for plain items and furniture (first texture wins). */
internal fun applyItemResource(namespace: String, resource: ConfigurationSection?, out: YamlConfiguration) {
    resource ?: return
    val modelPath = resource.getString("model_path")
    val texture = resource.getStringList("textures").firstOrNull() ?: resource.getString("texture")
    when {
        modelPath != null -> out.set("item.model", "$namespace:${stripAssetPath(modelPath)}")
        texture != null -> out.set("item.texture", "$namespace:${stripAssetPath(texture)}")
    }
}

internal fun stripAssetPath(path: String): String =
    path.removeSuffix(".png").removeSuffix(".json").replace(oldValue = "\\", newValue = "/")
