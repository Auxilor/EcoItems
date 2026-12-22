package wiki.ecohub.ecoitems.sounds.service

import wiki.ecohub.ecoitems.api.sound.CustomSound
import java.util.Objects
import wiki.ecohub.config.Config
import wiki.ecohub.core.plugin.EcoPlugin
import wiki.ecohub.core.plugin.startup.Prerequisite
import wiki.ecohub.core.registry.KRegistrable

// The categories the client accepts in sounds.json.
private val CATEGORIES = setOf(
    "master", "music", "record", "weather", "block",
    "hostile", "neutral", "player", "ambient", "voice"
)

private const val MAX_COMPARATOR_OUTPUT = 15

class Sound(
    private val plugin: EcoPlugin,
    override val id: String,
    val config: Config
) : KRegistrable, CustomSound {
    /** The sound event key, e.g. for /playsound or the play_sound effect. */
    override val key: String = "ecoitems:$id"

    override val category: String? = config.getStringOrNull("category")?.let { raw ->
        // Bukkit calls it RECORDS; the client calls it record.
        val category = raw.lowercase().let { if (it == "records") "record" else it }
        if (category !in CATEGORIES) {
            plugin.logger.warning("Sound $id has unknown category '$category', using master instead")
        }
        category.takeIf { it in CATEGORIES }
    }

    override val subtitle: String? = config.getStringOrNull("subtitle")

    /** When set, this sound is registered as a jukebox song (needs a restart). */
    val jukebox: JukeboxSong? = if (config.has("jukebox")) {
        JukeboxSong(this, config.getSubsection("jukebox"))
    } else {
        null
    }

    /** When set, this sound is registered as a goat horn instrument (needs a restart). */
    val instrument: HornInstrument? = if (config.has("instrument")) {
        HornInstrument(plugin, this, config.getSubsection("instrument"))
    } else {
        null
    }

    val entries: List<SoundEntry> = when {
        // A list of sections with per-entry options...
        config.getSubsections("sounds").isNotEmpty() ->
            config.getSubsections("sounds").map { SoundEntry(it.getString("sound"), it) }

        // ...or a plain list of file names...
        config.getStrings("sounds").isNotEmpty() ->
            config.getStrings("sounds").map { SoundEntry(it, null) }

        // ...or a single file name.
        else -> listOfNotNull(config.getStringOrNull("sound")?.let { SoundEntry(it, null) })
    }

    init {
        if (entries.isEmpty()) {
            plugin.logger.warning("Sound $id has no sound files; set sound or sounds in its config")
        }
    }

    override fun equals(other: Any?): Boolean {
        if (other !is Sound) {
            return false
        }

        return this.id == other.id
    }

    override fun hashCode(): Int = Objects.hash(this.id)

    override fun toString(): String = "Sound{$id}"
}

/** Jukebox song registration for a sound - registered via the generated datapack. */
class JukeboxSong(sound: Sound, config: Config) {
    /** Shown in the disc tooltip and the jukebox now-playing popup. */
    val description: String = config.getStringOrNull("description")
        ?: sound.subtitle
        ?: "Music Disc"

    val lengthSeconds = config.getDoubleOrNull("length-seconds") ?: 120.0

    val comparatorOutput = (config.getIntOrNull("comparator-output") ?: MAX_COMPARATOR_OUTPUT)
        .coerceIn(minimumValue = 1, maximumValue = MAX_COMPARATOR_OUTPUT)

    /** (Optional) How far the song is audible, in blocks. */
    val range: Double? = config.getDoubleOrNull("range")
}

private const val DEFAULT_USE_DURATION = 7.0
private const val LEGACY_MIN_USE_DURATION = 0.05
private const val DEFAULT_RANGE = 256.0
private const val INSTRUMENT_CODEC_MAJOR = 26
private const val INSTRUMENT_CODEC_MINOR = 3

private fun hasInstrumentCodec(): Boolean =
    Prerequisite.hasVersion(major = INSTRUMENT_CODEC_MAJOR, minor = INSTRUMENT_CODEC_MINOR, patch = 0).isMet

/** Goat horn instrument registration for a sound - registered via the generated datapack. */
class HornInstrument(plugin: EcoPlugin, sound: Sound, config: Config) {
    /** Shown in the horn tooltip. */
    val description: String = config.getStringOrNull("description")
        ?: sound.subtitle
        ?: "Goat Horn"

    /** How long the horn plays and stays on cooldown, in seconds. */
    val useDuration: Double = (config.getDoubleOrNull("use-duration") ?: DEFAULT_USE_DURATION).coerceAtLeast(0.0)
        .let { duration ->
            // Before 26.3 the instrument codec rejects 0, which fails the whole pack.
            if (duration == 0.0 && !hasInstrumentCodec()) {
                plugin.logger.warning(
                    "Sound ${sound.id} has instrument use-duration 0, which needs 26.3+; " +
                        "using $LEGACY_MIN_USE_DURATION instead"
                )
                LEGACY_MIN_USE_DURATION
            } else {
                duration
            }
        }

    /** How far the horn is audible, in blocks. */
    val range = config.getDoubleOrNull("range") ?: DEFAULT_RANGE

    /** Durability lost per use, 26.3+. */
    val durabilityDamage: Int = (config.getIntOrNull("durability-damage") ?: 0).coerceAtLeast(0)
        .let { damage ->
            if (damage > 0 && !hasInstrumentCodec()) {
                plugin.logger.warning(
                    "Sound ${sound.id} has instrument durability-damage, which needs 26.3+; it will be ignored"
                )
                0
            } else {
                damage
            }
        }
}

/** One file in a sound event, with the vanilla sounds.json options. */
class SoundEntry(name: String, config: Config?) {
    /** A [ns:]path location relative to sounds/, without extension. */
    val name: String = name.removeSuffix(".ogg").replace(oldChar = '\\', newChar = '/')

    val volume = config?.getDoubleOrNull("volume") ?: 1.0
    val pitch = config?.getDoubleOrNull("pitch") ?: 1.0
    val weight = config?.getIntOrNull("weight") ?: 1
    val stream = config?.getBoolOrNull("stream") == true
    val attenuationDistance = config?.getIntOrNull("attenuation-distance") ?: 16
    val preload = config?.getBoolOrNull("preload") == true

    /** Default entries collapse to the compact string form in sounds.json. */
    val isDefault: Boolean
        get() = volume == 1.0 && pitch == 1.0 && weight == 1 &&
            !stream && attenuationDistance == 16 && !preload
}
