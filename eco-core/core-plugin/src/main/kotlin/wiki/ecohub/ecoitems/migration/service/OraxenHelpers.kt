package wiki.ecohub.ecoitems.migration.service

import org.bukkit.configuration.ConfigurationSection
import org.bukkit.configuration.file.YamlConfiguration

// Stateless conversions shared by the Oraxen and Nexo migration steps.

/**
 * Positional texture-list ordering for parent models where a Nexo/Oraxen
 * dialect gives `textures:` as a plain list instead of a keyed map.
 * Only includes parents we have confirmed real-world ordering for -
 * unlisted parents with a list-form `textures:` are left for the model
 * fallback rather than guessed at and silently mismatched. Nexo's
 * cube_column list order is [top, sides].
 */
internal val LIST_TEXTURE_KEYS = mapOf(
    "cube_all" to listOf("all"),
    "cross" to listOf("cross"),
    "cube_column" to listOf("end", "side")
)

private const val HEX = 16
private const val RGB_PARTS = 3
private const val RED_SHIFT = 16
private const val GREEN_SHIFT = 8
/**
 * Nexo/Oraxen key a pillar's shared top-and-bottom texture as vanilla's
 * `end` (from block/cube_column); our generated block models key faces
 * top/bottom/side, so split `end` across both faces - the same path
 * twice - and move the parent to the equivalent cube_bottom_top.
 */
internal fun normalizeTextureKeys(textures: Map<String, String>): Map<String, String> {
    val end = textures["end"] ?: return textures

    val normalized = linkedMapOf(
        "top" to (textures["top"] ?: end),
        "bottom" to (textures["bottom"] ?: end)
    )

    for ((key, texture) in textures) {
        if (key !in normalized && key != "end") {
            normalized[key] = texture
        }
    }

    return normalized
}

internal fun normalizeTextureParent(parent: String?, textures: Map<String, String>): String? =
    if (parent == "cube_column" && "end" in textures) "cube_bottom_top" else parent

/** Oraxen forks vary between snake_case and kebab-case keys. */
internal fun ConfigurationSection.any(key: String): Any? =
    get(key) ?: get(key.replace(oldValue = "_", newValue = "-"))

internal fun ConfigurationSection.anyString(key: String): String? = any(key)?.toString()

internal fun ConfigurationSection.anySection(key: String): ConfigurationSection? =
    any(key) as? ConfigurationSection

/** Parse an Oraxen color ("r, g, b" or "#rrggbb") into packed RGB. */
internal fun parseDyeColor(raw: String): Int? {
    val trimmed = raw.trim()
    val parts = trimmed.split(",").mapNotNull { it.trim().toIntOrNull() }
    val isRgb = parts.size == RGB_PARTS && trimmed.split(",").size == RGB_PARTS

    return when {
        trimmed.startsWith("#") -> trimmed.removePrefix("#").toIntOrNull(HEX)
        isRgb -> parts[0] shl RED_SHIFT or (parts[1] shl GREEN_SHIFT) or parts[2]
        else -> null
    }
}

internal fun convertLoot(dialect: Dialect, loot: Map<*, *>): Map<String, Any>? {
    val item = loot[dialect.itemRef]?.let { "ecoitems:$it" }
        ?: loot["minecraft_type"]?.run { toString().lowercase() }
        ?: return null

    val converted = mutableMapOf<String, Any>("item" to item)
    loot["probability"]?.let { converted["chance"] = it }
    loot["max_amount"]?.let { converted["amount"] = "1-$it" }
    return converted
}

internal fun convertBlockSounds(sounds: ConfigurationSection, out: YamlConfiguration, root: String) {
    for ((theirs, ours) in mapOf(
        "place_sound" to "place", "break_sound" to "break",
        "hit_sound" to "hit", "step_sound" to "step", "fall_sound" to "fall"
    )) {
        sounds.anyString(theirs)?.let { out["$root.sounds.$ours"] = it }
    }
    if (sounds.contains("volume")) {
        out["$root.sounds.volume"] = sounds.getDouble("volume")
    }
    if (sounds.contains("pitch")) {
        out["$root.sounds.pitch"] = sounds.getDouble("pitch")
    }
}

/**
 * Oraxen's generated assets live in the minecraft namespace (its hybrid
 * pack/textures + pack/models folders); Nexo refs are already namespaced.
 */
internal fun assetRef(raw: String): String {
    val path = raw.removeSuffix(".png").removeSuffix(".json").replace(oldValue = "\\", newValue = "/")
    return if (":" in path) path else "minecraft:$path"
}

internal fun textureList(pack: ConfigurationSection, vararg keys: String): List<String> =
    keys.firstNotNullOfOrNull { key ->
        if (pack.isList(key)) pack.getStringList(key) else pack.getString(key)?.let { listOf(it) }
    }.orEmpty()

/** ConfigurationSections nested in values -> plain maps for out.set(). */
internal fun plain(value: Any?): Any? = when (value) {
    is ConfigurationSection -> value.getKeys(false).associateWith { plain(value.get(it)) }
    is Map<*, *> -> value.entries.associate { (key, entry) -> key?.toString().orEmpty() to plain(entry) }
    is List<*> -> value.map { plain(it) }
    else -> value
}
