package com.willfp.ecoitems.items.integration

import com.willfp.ecoitems.paintings.service.PaintingService
import com.willfp.ecoitems.sounds.service.SoundService

/**
 * Paintings, jukebox songs and instruments register through a generated datapack, which
 * only loads at server start - so a registry miss on one of our own entries
 * means a pending restart, not a config mistake.
 */
class PendingRegistrations(
    private val paintings: PaintingService,
    private val sounds: SoundService,
    private val freeVersion: Boolean
) {
    /** What a component error is waiting on, such as `painting 'sunset'`, or null for a real mistake. */
    fun describe(error: String): String? {
        if (freeVersion || "Failed to get element" !in error) {
            return null
        }

        val referenced = "ecoitems:([a-z0-9_]+)".toRegex().find(error)?.groupValues?.get(1) ?: return null

        return when {
            "painting/variant" in error && paintings.find(referenced) != null ->
                "painting '$referenced'"
            "jukebox_playable" in error && sounds.find(referenced)?.jukebox != null ->
                "jukebox song '$referenced'"
            "instrument" in error && sounds.find(referenced)?.instrument != null ->
                "instrument '$referenced'"
            else -> null
        }
    }
}
