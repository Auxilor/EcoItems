package wiki.ecohub.ecoitems.pack.service.datapack

import com.google.gson.GsonBuilder
import com.google.gson.JsonObject
import wiki.ecohub.ecoitems.pack.integration.PackLocation
import wiki.ecohub.ecoitems.paintings.service.Painting
import wiki.ecohub.ecoitems.paintings.service.PaintingService
import wiki.ecohub.ecoitems.sounds.service.HornInstrument
import wiki.ecohub.ecoitems.sounds.service.JukeboxSong
import wiki.ecohub.ecoitems.sounds.service.Sound
import wiki.ecohub.ecoitems.sounds.service.SoundService
import java.io.File
import java.util.Properties
import org.bukkit.Bukkit
import org.bukkit.NamespacedKey
import wiki.ecohub.core.plugin.EcoPlugin
import wiki.ecohub.modules.datapack.handle.DatapackContributor
import wiki.ecohub.modules.datapack.handle.DatapackDraft
import wiki.ecohub.ui.text.formatEco

/**
 * Contributes painting variants, jukebox songs and instruments to the EcoItems datapack.
 *
 * Both live in data-driven registries that only load at server start, so eco
 * writes the pack and logs a restart notice rather than applying them live.
 * Everything that isn't the JSON itself - paths, pack formats, ordering,
 * change detection, validation, cleanup - belongs to eco's datapack layer.
 *
 * The sorting below is redundant (eco canonicalises regardless) but keeps the
 * emitted order readable.
 *
 * In `jukeboxJson`: Always the inline form: a plain string would reference the
 * server's sound_event registry, which doesn't know pack sounds.
 */
class EcoItemsDatapack(
    private val plugin: EcoPlugin,
    private val paintings: PaintingService,
    private val sounds: SoundService,
    private val packEnabled: () -> Boolean
) : DatapackContributor {
    private val gson = GsonBuilder().disableHtmlEscaping().create()

    /**
     * Paintings and jukebox songs are part of the pack; with it off, the
     * pack is emitted empty rather than holding content nothing serves.
     */
    override fun contribute(draft: DatapackDraft) {
        if (packEnabled()) {
            contributePaintings(draft)
            contributeSounds(draft)
        }
    }

    private fun contributePaintings(draft: DatapackDraft) {
        for (painting in paintings.all().sortedBy { it.id }) {
            val json = paintingJson(painting)
            val key = json?.let { key(painting.id) }

            if (json != null && key != null) {
                draft.put("painting_variant", key, json)
            }
        }
    }

    private fun contributeSounds(draft: DatapackDraft) {
        val sorted = sounds.all().sortedBy { it.id }

        for (sound in sorted) {
            val jukebox = sound.jukebox
            val key = jukebox?.let { key(sound.id) }

            if (jukebox != null && key != null) {
                draft.put("jukebox_song", key, jukeboxJson(sound, jukebox))
            }
        }

        for (sound in sorted) {
            val instrument = sound.instrument
            val key = instrument?.let { key(sound.id) }

            if (instrument != null && key != null) {
                draft.put("instrument", key, instrumentJson(sound, instrument))
            }
        }
    }

    private fun paintingJson(painting: Painting): String? {
        val location = PackLocation.parse(painting.texture)
        val texturePath = location?.let { "pack/assets/${it.namespace}/textures/painting/${it.path}.png" }
        val textureExists = texturePath?.let { plugin.dataFolder.resolve(it).exists() } == true
        val isMissing = location != null && location.namespace != "minecraft" && !textureExists

        if (location == null) {
            plugin.logger.warning(
                "Skipping painting ${painting.id}: texture '${painting.texture}' is not a valid location"
            )
        } else if (isMissing) {
            plugin.logger.warning(
                "Skipping painting ${painting.id}: texture file ${texturePath.orEmpty()} does not exist"
            )
        }

        return if (location != null && !isMissing) paintingJson(painting, location) else null
    }

    private fun paintingJson(painting: Painting, location: PackLocation): String {
        val json = JsonObject()
        json.addProperty("asset_id", location.key)
        json.addProperty("width", painting.width)
        json.addProperty("height", painting.height)
        painting.title?.let { json.add("title", text(it)) }
        painting.author?.let { json.add("author", text(it)) }

        return gson.toJson(json)
    }

    private fun jukeboxJson(sound: Sound, jukebox: JukeboxSong): String {
        val json = JsonObject()

        val event = JsonObject()
        event.addProperty("sound_id", sound.key)
        jukebox.range?.let { event.addProperty("range", it) }
        json.add("sound_event", event)

        json.add("description", text(jukebox.description))
        json.addProperty("length_in_seconds", jukebox.lengthSeconds)
        json.addProperty("comparator_output", jukebox.comparatorOutput)

        return gson.toJson(json)
    }

    private fun instrumentJson(sound: Sound, instrument: HornInstrument): String {
        val json = JsonObject()

        val event = JsonObject()
        event.addProperty("sound_id", sound.key)
        json.add("sound_event", event)

        json.addProperty("use_duration", instrument.useDuration)
        json.addProperty("range", instrument.range)
        if (instrument.durabilityDamage > 0) {
            json.addProperty("durability_damage", instrument.durabilityDamage)
        }
        json.add("description", text(instrument.description))

        return gson.toJson(json)
    }

    private fun key(id: String): NamespacedKey? =
        runCatching { plugin.namespacedKeyFactory.create(id) }.getOrElse {
            plugin.logger.warning("Skipping $id: not a valid registry ID (use lowercase letters, digits, _, - and .)")
            null
        }

    private fun text(value: String): JsonObject = JsonObject().apply {
        addProperty("text", value.formatEco())
    }
}

/**
 * The pre-eco datapack, written straight into `datapacks/ecoitems`.
 *
 * Eco writes to `datapacks/eco_ecoitems` instead, so the old directory has to
 * go: left in place it stays enabled and defines the same painting variant and
 * jukebox song IDs, and pack order silently decides which wins.
 *
 * `levelFolder`: The server only scans `<world container>/<level-name>/datapacks`.
 * Resolving through Bukkit.getWorlds() is wrong on setups where the first
 * world's folder is dimension-nested (world/dimensions/minecraft/overworld).
 */
object LegacyDatapack {
    private const val NAME = "ecoitems"

    /**
     * Delete the legacy pack, if it's there. Idempotent.
     *
     * Only ours: a pack that doesn't hold ecoitems data isn't one we wrote.
     */
    fun remove(plugin: EcoPlugin) {
        val datapack = levelFolder().resolve("datapacks/$NAME")

        if (!datapack.resolve("data/ecoitems").isDirectory) {
            return
        }

        if (datapack.deleteRecursively()) {
            plugin.logger.info("Removed the legacy EcoItems datapack; its content now lives in eco_ecoitems")
        } else {
            plugin.logger.warning(
                "Could not remove the legacy EcoItems datapack at ${datapack.path}; " +
                    "delete it by hand, or it will define the same IDs as eco_ecoitems"
            )
        }
    }

    private fun levelFolder(): File {
        val properties = Properties()
        val serverProperties = File("server.properties")
        if (serverProperties.exists()) {
            serverProperties.inputStream().use(properties::load)
        }

        return File(Bukkit.getWorldContainer(), properties.getProperty("level-name", "world"))
    }
}
