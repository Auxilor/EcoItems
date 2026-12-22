package wiki.ecohub.ecoitems.core.world

import org.bukkit.Bukkit
import org.bukkit.Chunk
import org.bukkit.NamespacedKey
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.world.ChunkLoadEvent
import org.bukkit.event.world.ChunkUnloadEvent
import wiki.ecohub.core.platform.Platform
import wiki.ecohub.core.plugin.EcoPlugin
import java.util.concurrent.ConcurrentHashMap

/**
 * Periodic sweeps over the loaded chunks that carry a PDC key (crops,
 * saplings).
 *
 * Off Folia one timer walks every loaded chunk. On Folia no thread may walk
 * every world's chunks, so chunks carrying a swept key are tracked as they
 * load, and each sweep ticks them on the region that owns them.
 *
 * `seed`: Chunks loaded before the first sweep started never fire a load event
 * we see. Folia may refuse to list them off their region; if it does,
 * they are picked up the next time they load, and growth time keeps
 * accruing meanwhile.
 */
class ChunkSweeps(private val plugin: EcoPlugin) : Listener {
    private val tracked = ConcurrentHashMap<NamespacedKey, MutableSet<Chunk>>()

    /**
     * Ticks every loaded chunk carrying [key] each [interval] ticks. eco
     * cancels plugin tasks on reload, so this never stacks.
     */
    fun start(key: NamespacedKey, interval: Long, tick: (Chunk) -> Unit) {
        if (Platform.current.isFolia) {
            if (tracked.putIfAbsent(key, ConcurrentHashMap.newKeySet()) == null) {
                seed(key)
            }
            plugin.scheduler.global().runTimer(interval, interval) { sweepTracked(key, tick) }
        } else {
            plugin.scheduler.global().runTimer(interval, interval) {
                Bukkit.getWorlds().flatMap { it.loadedChunks.asIterable() }.forEach(tick)
            }
        }
    }

    private fun sweepTracked(key: NamespacedKey, tick: (Chunk) -> Unit) {
        val chunks = setFor(key)
        chunks.removeIf { Bukkit.getWorld(it.world.uid) == null }

        for (chunk in chunks) {
            chunk.runIfLoaded { tick(chunk) }
        }
    }

    /** Marks a chunk as carrying [key], so Folia sweeps it. */
    fun track(key: NamespacedKey, chunk: Chunk) {
        if (Platform.current.isFolia) {
            setFor(key) += chunk
        }
    }

    private fun seed(key: NamespacedKey) {
        val loaded = Bukkit.getWorlds().flatMap { world ->
            runCatching { world.loadedChunks.toList() }.getOrDefault(emptyList())
        }

        for (chunk in loaded) {
            chunk.runIfLoaded {
                if (chunk.persistentDataContainer.has(key)) {
                    track(key, chunk)
                }
            }
        }
    }

    private fun Chunk.runIfLoaded(block: () -> Unit) {
        plugin.scheduler.atChunk(world, chunkX = x, chunkZ = z).run {
            if (isLoaded) {
                block()
            }
        }
    }

    @EventHandler
    fun onLoad(event: ChunkLoadEvent) {
        if (!Platform.current.isFolia) {
            return
        }

        val pdc = event.chunk.persistentDataContainer
        for (key in tracked.keys) {
            if (pdc.has(key)) {
                setFor(key) += event.chunk
            }
        }
    }

    @EventHandler
    fun onUnload(event: ChunkUnloadEvent) {
        if (!Platform.current.isFolia) {
            return
        }

        for (set in tracked.values) {
            set -= event.chunk
        }
    }

    private fun setFor(key: NamespacedKey): MutableSet<Chunk> =
        tracked.computeIfAbsent(key) { ConcurrentHashMap.newKeySet() }
}
