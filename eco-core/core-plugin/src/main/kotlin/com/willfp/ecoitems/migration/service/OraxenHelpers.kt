package com.willfp.ecoitems.migration.service

import org.bukkit.configuration.ConfigurationSection
import org.bukkit.configuration.file.YamlConfiguration

// Stateless conversions shared by the Oraxen and Nexo migration steps.

/**
 * Positional texture-list ordering for parent models where a Nexo/Oraxen
 * dialect gives `textures:` as a plain list instead of a keyed map.
 * Only includes parents we have confirmed real-world ordering for -
 * unlisted parents with a list-form `textures:` are left for the model
 * fallback rather than guessed at and silently mismatched.
 */
internal val LIST_TEXTURE_KEYS = mapOf(
    "cube_all" to listOf("all"),
    "cross" to listOf("cross"),
    "cube_column" to listOf("end", "side") // Nexo list order: [top, sides]
)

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
    get(key) ?: get(key.replace("_", "-"))

internal fun ConfigurationSection.anyString(key: String): String? = any(key)?.toString()

internal fun ConfigurationSection.anySection(key: String): ConfigurationSection? =
    (any(key) as? ConfigurationSection)

/** Parse an Oraxen color ("r, g, b" or "#rrggbb") into packed RGB. */
internal fun parseDyeColor(raw: String): Int? {
    val s = raw.trim()
    if (s.startsWith("#")) return s.removePrefix("#").toIntOrNull(16)
    val parts = s.split(",").map { it.trim().toIntOrNull() ?: return null }
    if (parts.size != 3) return null
    val (r, g, b) = parts
    return (r shl 16) or (g shl 8) or b
}

internal fun convertLoot(dialect: Dialect, loot: Map<*, *>): Map<String, Any>? {
    val item = loot[dialect.itemRef]?.toString()?.let { "ecoitems:$it" }
        ?: loot["minecraft_type"]?.toString()?.lowercase()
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
        sounds.anyString(theirs)?.let { out.set("$root.sounds.$ours", it) }
    }
    if (sounds.contains("volume")) out.set("$root.sounds.volume", sounds.getDouble("volume"))
    if (sounds.contains("pitch")) out.set("$root.sounds.pitch", sounds.getDouble("pitch"))
}

/**
 * Oraxen's generated assets live in the minecraft namespace (its hybrid
 * pack/textures + pack/models folders); Nexo refs are already namespaced.
 */
internal fun assetRef(raw: String): String {
    val path = raw.removeSuffix(".png").removeSuffix(".json").replace("\\", "/")
    return if (":" in path) path else "minecraft:$path"
}

internal fun textureList(pack: ConfigurationSection, vararg keys: String): List<String> {
    for (key in keys) {
        if (pack.isList(key)) return pack.getStringList(key)
        pack.getString(key)?.let { return listOf(it) }
    }
    return emptyList()
}

/** ConfigurationSections nested in values -> plain maps for out.set(). */
internal fun plain(value: Any?): Any? = when (value) {
    is ConfigurationSection -> value.getKeys(false).associateWith { plain(value.get(it)) }
    is Map<*, *> -> value.entries.associate { it.key.toString() to plain(it.value) }
    is List<*> -> value.map { plain(it) }
    else -> value
}
