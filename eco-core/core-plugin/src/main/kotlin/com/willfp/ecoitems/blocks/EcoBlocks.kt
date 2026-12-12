package com.willfp.ecoitems.blocks

import com.willfp.eco.core.blocks.Blocks
import com.willfp.eco.core.blocks.CustomBlock
import com.willfp.eco.core.blocks.TestableBlock
import com.willfp.eco.core.blocks.provider.BlockProvider
import com.willfp.ecoitems.EcoItemsPlugin
import com.willfp.ecoitems.items.EcoItems
import com.willfp.ecoitems.pack.PackFeatures
import com.willfp.ecoitems.pack.PackStatus
import com.willfp.ecoitems.plugin as ecoItemsPlugin
import org.bukkit.Location
import org.bukkit.NamespacedKey
import org.bukkit.World
import org.bukkit.block.Block
import org.bukkit.block.data.BlockData
import java.util.EnumMap
import java.util.concurrent.ConcurrentHashMap

/**
 * The runtime block registry, rebuilt on every reload from items with a
 * `block:` section. A world block's identity is derived purely from its
 * blockstate: backing material -> variation math -> this registry.
 */
object EcoBlocks {
    /** A custom block as found in the world. */
    data class Placed(val block: EcoBlock, val orientation: Int) {
        /** How many stacked items this state represents (1 for plain blocks). */
        val stackSize: Int
            get() = if (block.stackable != null) orientation + 1 else 1
    }

    // Swapped whole on reload and read from every region thread on Folia.
    @Volatile
    private var byVariation = mapOf<BlockBacking, Map<Int, Placed>>()

    @Volatile
    private var byId = mapOf<String, EcoBlock>()

    @Volatile
    private var assignments = mapOf<String, List<Int>>()
    private val registeredKeys = mutableSetOf<NamespacedKey>()

    /**
     * Custom blocks exist only when the resource pack does: their textures
     * come from it, and without it hijacking blockstates would change vanilla
     * behaviour (note block redstone, string, mushrooms) in exchange for
     * nothing. With the pack off EcoItems leaves world blocks alone entirely.
     */
    @Volatile
    var active = false
        private set

    fun reload(plugin: EcoItemsPlugin) {
        active = PackFeatures.instance?.packStatus(plugin) ?: PackStatus.DISABLED != PackStatus.DISABLED
        if (!active) {
            clear()
            return
        }

        val blocks = EcoItems.values().flatMap { listOfNotNull(it.block, it.crop?.block) }
        assignments = BlockVariations.assign(plugin, blocks)

        byId = blocks.filter { it.id in assignments }.associateBy { it.id }

        for (block in byId.values) {
            val target = block.stripsTo ?: continue
            if (target !in byId) {
                plugin.logger.warning("Block ${block.id} strips-to unknown block '$target'")
            }
        }

        val variationMaps = EnumMap<BlockBacking, MutableMap<Int, Placed>>(BlockBacking::class.java)
        for (block in byId.values) {
            val map = variationMaps.getOrPut(block.backing) { mutableMapOf() }
            for ((orientation, variation) in assignments.getValue(block.id).withIndex()) {
                map[variation] = Placed(block, orientation)
            }
        }
        byVariation = variationMaps

        // eco registration: ecoitems:<id> resolves in every plugin's block
        // lookups (libreforge filters, EcoSkills xp, ...).
        val stale = registeredKeys.toMutableSet()
        for (block in byId.values) {
            val key = plugin.namespacedKeyFactory.create(block.id)
            customBlock(block).register()
            registeredKeys += key
            stale -= key
        }
        for (key in stale) {
            Blocks.removeCustomBlock(key)
            registeredKeys -= key
        }
    }

    /** Drops the registry, so nothing in the world reads back as custom. */
    private fun clear() {
        byId = emptyMap()
        byVariation = emptyMap()
        assignments = emptyMap()

        for (key in registeredKeys) {
            Blocks.removeCustomBlock(key)
        }
        registeredKeys.clear()
    }

    fun values(): Collection<EcoBlock> = byId.values

    operator fun get(id: String): EcoBlock? = byId[id]

    private val globCache = ConcurrentHashMap<String, Regex>()

    /** Whether custom blocks may be placed in a world (blocks.worlds globs, ! negates). */
    fun enabledIn(world: World): Boolean {
        if (!active) {
            return false
        }

        val patterns = ecoItemsPlugin.configYml.getStrings("blocks.worlds")
        if (patterns.isEmpty()) {
            return true
        }

        val name = world.name.lowercase()
        fun matches(glob: String): Boolean = globCache
            .getOrPut(glob) {
                Regex(glob.lowercase().split("*").joinToString(".*") { Regex.escape(it) })
            }
            .matches(name)

        if (patterns.filter { it.startsWith("!") }.any { matches(it.substring(1)) }) {
            return false
        }

        val positive = patterns.filterNot { it.startsWith("!") }
        return positive.isEmpty() || positive.any { matches(it) }
    }

    /** The custom block at a world block, or null for vanilla blocks. */
    fun at(block: Block?): Placed? {
        if (block == null) return null
        val backing = BlockBacking.byMaterial(block.type) ?: return null
        val variation = backing.variationOf(block.blockData) ?: return null
        return lookup(backing, variation)
    }

    /** The custom block a backing variation is assigned to, if any. */
    fun lookup(backing: BlockBacking, variation: Int): Placed? =
        byVariation[backing]?.get(variation)

    /** The blockstate for a block's orientation, or null if unassigned. */
    fun blockData(block: EcoBlock, orientation: Int = 0): BlockData? {
        val variations = assignments[block.id] ?: return null
        val variation = variations.getOrNull(orientation) ?: variations.first()
        return block.backing.createBlockData(variation)
    }

    /** The assigned variations for a block (one per orientation). */
    fun variations(block: EcoBlock): List<Int> = assignments[block.id].orEmpty()

    fun place(block: EcoBlock, location: Location, orientation: Int = 0): Block {
        val worldBlock = location.block
        blockData(block, orientation)?.let { worldBlock.blockData = it }
        return worldBlock
    }

    private var recommendedPaperFlags = false

    /**
     * Paper can skip the block updates that would normalize our states.
     * The listener fallback cannot cover shape updates, so without these
     * flags a custom block loses its texture when the block above or below
     * it changes. EcoItems never edits paper-global.yml itself - that's
     * against Paper's TOS - it only warns so the server owner can set it.
     *
     * Only worth recommending with the resource pack enabled: the flags cost
     * vanilla behaviour server-wide (disable-noteblock-updates also stops
     * vanilla note blocks responding to redstone and being tuned), which buys
     * nothing when there are no custom textures to protect.
     */
    fun recommendPaperFlags(plugin: EcoItemsPlugin) {
        val blocks = values()
        if (recommendedPaperFlags || blocks.isEmpty()) {
            return
        }
        recommendedPaperFlags = true

        val flags = mapOf(
            BlockBacking.NOTEBLOCK to PaperBlockUpdates.NOTEBLOCK_FLAG,
            BlockBacking.STRINGBLOCK to PaperBlockUpdates.TRIPWIRE_FLAG,
            BlockBacking.CHORUS to PaperBlockUpdates.CHORUS_FLAG
        ) + BlockBacking.mushrooms.associateWith { PaperBlockUpdates.MUSHROOM_FLAG }

        val wanted = blocks.map { it.backing }.toSet()
            .mapNotNull { flags[it] }
            .distinct()
            .filterNot { PaperBlockUpdates.isEnabled(it) }

        if (wanted.isEmpty()) {
            return
        }

        plugin.logger.warning(
            "Custom blocks lose their textures without the Paper block-updates flags: set " +
                wanted.joinToString(", ") + " to true under block-updates in " +
                "config/paper-global.yml and restart the server." +
                if (PaperBlockUpdates.NOTEBLOCK_FLAG in wanted) {
                    " Note that ${PaperBlockUpdates.NOTEBLOCK_FLAG} also stops vanilla " +
                        "note blocks responding to redstone and being tuned."
                } else {
                    ""
                }
        )
    }

    /**
     * Load-order insurance: lookups for ecoitems:<id> made before our
     * category loads miss the registry and land here.
     */
    object Provider : BlockProvider("ecoitems") {
        override fun provideForKey(key: String): TestableBlock? {
            return byId[key]?.let { customBlock(it) }
        }
    }

    /** The eco view of [block], so any plugin can test, place and roll drops for it. */
    private fun customBlock(block: EcoBlock): CustomBlock =
        CustomBlock(
            ecoItemsPlugin.namespacedKeyFactory.create(block.id),
            { test -> at(test)?.block?.id == block.id },
            { location -> place(block, location) },
            block.hardness.toFloat()
        ) { worldBlock, tool -> BlockListener.dropsFor(worldBlock, tool) }
}
