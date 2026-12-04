package com.willfp.ecoitems.sounds.service

import com.willfp.ecoitems.api.sound.CustomSound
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

class Sound(
    private val plugin: EcoPlugin,
    override val id: String,
    val config: Config
) : KRegistrable, CustomSound {
    /** The sound event key, e.g. for /playsound or the play_sound effect. */
    override val key: String = "ecoitems:$id"

    override val category: String? = config.getStringOrNull("category")
        ?.lowercase()
        // Bukkit calls it RECORDS; the client calls it record.
        ?.let { if (it == "records") "record" else it }
        ?.also {
            if (it !in CATEGORIES) {
                plugin.logger.warning("Sound $id has unknown category '$it', using master instead")
            }
        }
        ?.takeIf { it in CATEGORIES }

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

    override fun hashCode(): Int {
        return Objects.hash(this.id)
    }

    override fun toString(): String {
        return "Sound{$id}"
    }
}

/** Jukebox song registration for a sound - registered via the generated datapack. */
class JukeboxSong(sound: Sound, config: Config) {
    /** Shown in the disc tooltip and the jukebox now-playing popup. */
    val description: String = config.getStringOrNull("description")
        ?: sound.subtitle
        ?: "Music Disc"

    val lengthSeconds = config.getDoubleOrNull("length-seconds") ?: 120.0

    val comparatorOutput = (config.getIntOrNull("comparator-output") ?: 15).coerceIn(1, 15)

    /** (Optional) How far the song is audible, in blocks. */
    val range: Double? = config.getDoubleOrNull("range")
}

/** Goat horn instrument registration for a sound - registered via the generated datapack. */
class HornInstrument(plugin: EcoPlugin, sound: Sound, config: Config) {
    /** Shown in the horn tooltip. */
    val description: String = config.getStringOrNull("description")
        ?: sound.subtitle
        ?: "Goat Horn"

    /** How long the horn plays and stays on cooldown, in seconds. */
    val useDuration: Double = (config.getDoubleOrNull("use-duration") ?: 7.0).coerceAtLeast(0.0).let {
        // Before 26.3 the instrument codec rejects 0, which fails the whole pack.
        if (it == 0.0 && !Prerequisite.hasVersion(26, 3, 0).isMet) {
            plugin.logger.warning("Sound ${sound.id} has instrument use-duration 0, which needs 26.3+; using 0.05 instead")
            0.05
        } else {
            it
        }
    }

    /** How far the horn is audible, in blocks. */
    val range = config.getDoubleOrNull("range") ?: 256.0

    /** Durability lost per use, 26.3+. */
    val durabilityDamage: Int = (config.getIntOrNull("durability-damage") ?: 0).coerceAtLeast(0).let {
        if (it > 0 && !Prerequisite.hasVersion(26, 3, 0).isMet) {
            plugin.logger.warning("Sound ${sound.id} has instrument durability-damage, which needs 26.3+; it will be ignored")
            0
        } else {
            it
        }
    }
}

/** One file in a sound event, with the vanilla sounds.json options. */
class SoundEntry(name: String, config: Config?) {
    /** A [ns:]path location relative to sounds/, without extension. */
    val name: String = name.removeSuffix(".ogg").replace('\\', '/')

    val volume = config?.getDoubleOrNull("volume") ?: 1.0
    val pitch = config?.getDoubleOrNull("pitch") ?: 1.0
    val weight = config?.getIntOrNull("weight") ?: 1
    val stream = config?.getBoolOrNull("stream") ?: false
    val attenuationDistance = config?.getIntOrNull("attenuation-distance") ?: 16
    val preload = config?.getBoolOrNull("preload") ?: false

    /** Default entries collapse to the compact string form in sounds.json. */
    val isDefault: Boolean
        get() = volume == 1.0 && pitch == 1.0 && weight == 1 &&
            !stream && attenuationDistance == 16 && !preload
}
