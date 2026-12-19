package wiki.ecohub.ecoitems.blocks.service

import wiki.ecohub.ecoitems.api.event.EcoBlockPlaceEvent
import wiki.ecohub.ecoitems.core.config.EcoItemsSettings
import wiki.ecohub.ecoitems.core.event.EventDispatcher
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import org.bukkit.Material
import org.bukkit.World
import org.bukkit.block.Block
import org.bukkit.block.data.BlockData
import org.bukkit.entity.Player
import org.bukkit.event.block.BlockPlaceEvent
import wiki.ecohub.core.plugin.EcoPlugin
import wiki.ecohub.provider.protection.ExternalAntigriefService

/** What every custom block, crop and furniture placement shares: the cooldown and the synthetic place event. */
class BlockPlacements(
    private val plugin: EcoPlugin,
    private val settings: EcoItemsSettings,
    private val events: EventDispatcher,
    private val active: () -> Boolean
) {
    private val globCache = ConcurrentHashMap<String, Regex>()

    // Per thread: on Folia regions place blocks concurrently, and the event
    // is dispatched on the thread that set the flag.
    private val dispatching = ThreadLocal.withInitial { false }

    // Vanilla paces held-down placement at 4 ticks; without this, a single
    // click can double-fire and place two blocks back to back.
    private val lastPlacement = ConcurrentHashMap<UUID, Long>()

    /** True while our own synthetic BlockPlaceEvent is being dispatched on this thread. */
    val placing: Boolean
        get() = dispatching.get()

    fun passesPlacementCooldown(player: Player): Boolean {
        val cooldown = settings.placeCooldownMillis ?: DEFAULT_COOLDOWN_MILLIS
        val now = System.currentTimeMillis()
        val passes = cooldown <= 0 || now - (lastPlacement[player.uniqueId] ?: 0) >= cooldown

        if (passes && cooldown > 0) {
            lastPlacement[player.uniqueId] = now
        }

        return passes
    }

    /**
     * Writes [data] at the event's block and calls [placeEvent], putting the old state
     * back if a listener refuses. Antigrief and the placement cooldown are checked first.
     * Returns whether the block was placed.
     */
    fun place(placeEvent: BlockPlaceEvent, data: BlockData, blockId: String): Boolean {
        val player = placeEvent.player
        val target = placeEvent.block
        val isAllowed = ExternalAntigriefService.canPlaceBlock(player, target) && passesPlacementCooldown(player)

        if (isAllowed) {
            target.setBlockData(data, false)
        }

        val isPlaced = isAllowed && callPlaceEvent(placeEvent, blockId)

        if (isAllowed && !isPlaced) {
            placeEvent.blockReplacedState.update(true, false)
        }

        return isPlaced
    }

    fun forget(player: Player) {
        lastPlacement.remove(player.uniqueId)
    }

    /**
     * Dispatches a synthetic place event with the placing flag held (so the
     * vanilla-place normalizer stands down), then EcoBlockPlaceEvent for [blockId];
     * true = the placement may stay.
     */
    fun callPlaceEvent(placeEvent: BlockPlaceEvent, blockId: String): Boolean {
        dispatching.set(true)
        try {
            plugin.server.pluginManager.callEvent(placeEvent)
        } finally {
            dispatching.set(false)
        }
        if (placeEvent.isCancelled || !placeEvent.canBuild()) {
            return false
        }
        return events.dispatch(EcoBlockPlaceEvent(placeEvent.block, blockId, placeEvent.player))
    }

    fun isReplaceable(block: Block): Boolean =
        block.type.isAir || block.isLiquid || REPLACEABLE.contains(block.type)

    private companion object {
        const val DEFAULT_COOLDOWN_MILLIS = 200

        val REPLACEABLE = setOf(
            Material.SHORT_GRASS, Material.TALL_GRASS, Material.FERN, Material.LARGE_FERN,
            Material.SEAGRASS, Material.TALL_SEAGRASS, Material.SNOW, Material.VINE,
            Material.DEAD_BUSH, Material.LIGHT, Material.FIRE, Material.SOUL_FIRE,
            Material.BUBBLE_COLUMN, Material.HANGING_ROOTS, Material.GLOW_LICHEN
        )
    }

    /** Whether custom blocks may be placed in a world (blocks.worlds globs, ! negates). */
    fun enabledIn(world: World): Boolean {
        val name = world.name.lowercase()
        val (negated, positive) = settings.blockWorlds.partition { it.startsWith("!") }
        val excluded = negated.any { matches(glob = it.substring(1), name = name) }
        return active() && !excluded && (positive.isEmpty() || positive.any { matches(glob = it, name = name) })
    }

    private fun matches(glob: String, name: String): Boolean = globCache
        .getOrPut(glob) {
            Regex(glob.lowercase().split("*").joinToString(".*") { Regex.escape(it) })
        }
        .matches(name)
}
