package wiki.ecohub.ecoitems.migration.service

import org.bukkit.configuration.ConfigurationSection
import kotlin.math.ceil

private const val SECONDS_PER_MINUTE = 60.0
private const val DEFAULT_ATTENUATION_DISTANCE = 16
private val NUMBER = Regex("""(-?\d+(?:\.\d+)?)[fFdD]?""")
private val DURATION = Regex("""(\d+(?:\.\d+)?)\s*(seconds?|secs?|s|minutes?|mins?|m)?""", RegexOption.IGNORE_CASE)

/** Reads a number that may be written as text with a type suffix, e.g. `1.5f`. */
internal fun ConfigurationSection.getNumber(key: String): Double? {
    val text = getString(key).orEmpty().trim()
    return NUMBER.matchEntire(text)?.run { groupValues[1].toDouble() }
}

/** Reads a length in seconds that may be written with a unit, e.g. `180s` or `3 minutes`. */
internal fun ConfigurationSection.getSeconds(key: String): Double? {
    val text = getString(key).orEmpty().trim()

    return DURATION.matchEntire(text)?.run {
        val isMinutes = groupValues[2].startsWith(prefix = "m", ignoreCase = true)
        groupValues[1].toDouble() * if (isMinutes) SECONDS_PER_MINUTE else 1.0
    }
}

/** The options of a sound that differ from the vanilla defaults, under their EcoItems names. */
internal fun readSoundOptions(sound: ConfigurationSection): Map<String, Any> {
    val distance = sound.getNumber("attenuation_distance") ?: sound.getNumber("range")?.takeIf { it > 0 }

    return buildMap {
        sound.getNumber("volume")?.takeIf { it != 1.0 }?.let { put("volume", it) }
        sound.getNumber("pitch")?.takeIf { it != 1.0 }?.let { put("pitch", it) }
        sound.getNumber("weight")?.takeIf { it > 1.0 }?.let { put("weight", it.toInt()) }
        distance?.let { ceil(it).toInt().coerceAtLeast(1) }
            ?.takeIf { it != DEFAULT_ATTENUATION_DISTANCE }
            ?.let { put("attenuation-distance", it) }

        for (option in listOf("stream", "preload")) {
            if (sound.getBoolean(option)) {
                put(option, true)
            }
        }
    }
}
