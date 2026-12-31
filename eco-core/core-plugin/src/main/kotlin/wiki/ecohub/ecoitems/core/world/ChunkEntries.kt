package wiki.ecohub.ecoitems.core.world

import org.bukkit.Chunk
import org.bukkit.NamespacedKey
import org.bukkit.block.Block
import org.bukkit.persistence.PersistentDataType

private const val COORDINATES = 3
private const val MILLIS_PER_SECOND = 1000L

/** One parsed entry: its raw text, the block it marks, and when its timer last started. */
data class TimedEntry(val raw: String, val block: Block, val since: Long)

/**
 * Block positions stored in a chunk's PDC under one key as ";"-joined
 * "x,y,z|epochSec" entries, each holding the time its timer last started.
 */
class ChunkEntries(private val key: NamespacedKey) {
    fun add(block: Block) {
        mutate(block.chunk) { entries -> entries.filterNot { it.startsWith(prefix(block)) } + stamp(block) }
    }

    fun remove(block: Block) {
        mutate(block.chunk) { entries -> entries.filterNot { it.startsWith(prefix(block)) } }
    }

    /**
     * Runs [tick] over every entry in the chunk: it returns the entry to keep,
     * or null to drop it. Unreadable entries are dropped; the chunk is only
     * written when something changed.
     */
    fun tick(chunk: Chunk, tick: (TimedEntry) -> String?) {
        val raw = chunk.persistentDataContainer.get(key, PersistentDataType.STRING)
        val entries = raw?.split(";").orEmpty()
        val updated = entries.mapNotNull { entry -> parse(chunk, entry)?.let(tick) }

        if (raw != null && updated != entries) {
            write(chunk, updated)
        }
    }

    /** A fresh entry for the block, its timer starting now. */
    fun stamp(block: Block): String = "${prefix(block)}${now()}"

    fun now(): Long = System.currentTimeMillis() / MILLIS_PER_SECOND

    private fun parse(chunk: Chunk, entry: String): TimedEntry? {
        val parts = entry.split("|", limit = 2).takeIf { it.size == 2 }
        val coords = parts?.run {
            first().split(",").mapNotNull { it.toIntOrNull() }.takeIf { it.size == COORDINATES }
        }
        val since = parts?.run { last().toLongOrNull() }

        return if (coords != null && since != null) {
            val (x, y, z) = coords
            TimedEntry(entry, chunk.world.getBlockAt(x, y, z), since)
        } else {
            null
        }
    }

    private fun mutate(chunk: Chunk, transform: (List<String>) -> List<String>) {
        val raw = chunk.persistentDataContainer.get(key, PersistentDataType.STRING)
        val entries = raw?.split(";").orEmpty().filter { it.isNotBlank() }
        write(chunk, transform(entries))
    }

    private fun write(chunk: Chunk, entries: List<String>) {
        if (entries.isEmpty()) {
            chunk.persistentDataContainer.remove(key)
        } else {
            chunk.persistentDataContainer.set(key, PersistentDataType.STRING, entries.joinToString(";"))
        }
    }

    private fun prefix(block: Block) = "${block.x},${block.y},${block.z}|"
}
