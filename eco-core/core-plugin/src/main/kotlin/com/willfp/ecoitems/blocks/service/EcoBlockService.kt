package com.willfp.ecoitems.blocks.service

import com.willfp.ecoitems.core.config.EcoItemsSettings
import com.willfp.ecoitems.items.service.EcoItemService
import java.util.EnumMap
import java.util.concurrent.ConcurrentHashMap
import org.bukkit.Location
import org.bukkit.NamespacedKey
import org.bukkit.World
import org.bukkit.block.Block
import org.bukkit.block.data.BlockData
import org.bukkit.inventory.ItemStack
import wiki.ecohub.core.plugin.EcoPlugin
import wiki.ecohub.game.block.Blocks
import wiki.ecohub.game.block.CustomBlock

/** A custom block as found in the world. */
data class PlacedBlock(val block: EcoBlock, val orientation: Int) {
    /** How many stacked items this state represents (1 for plain blocks). */
    val stackSize: Int
        get() = if (block.stackable != null) orientation + 1 else 1
}

/**
 * The runtime block registry, rebuilt on every reload from items with a
 * `block:` section. A world block's identity is derived purely from its
 * blockstate: backing material -> variation math -> this registry.
 */
class EcoBlockService(
    private val plugin: EcoPlugin,
    private val settings: EcoItemsSettings,
    private val items: EcoItemService,
    private val variations: BlockVariations,
    private val dropsFor: (Block, ItemStack?) -> List<ItemStack>?
) {
    // Swapped whole on reload and read from every region thread on Folia.
    @Volatile
    private var byVariation = emptyMap<BlockBacking, Map<Int, PlacedBlock>>()

    @Volatile
    private var byId = mapOf<String, EcoBlock>()

    @Volatile
    private var assignments = mapOf<String, List<Int>>()

    private val registeredKeys: MutableSet<NamespacedKey> = ConcurrentHashMap.newKeySet()

    private val globCache = ConcurrentHashMap<String, Regex>()

    /**
     * Custom blocks exist only when the resource pack does: their textures
     * come from it, and without it hijacking blockstates would change vanilla
     * behaviour (note block redstone, string, mushrooms) in exchange for
     * nothing. With the pack off EcoItems leaves world blocks alone entirely.
     */
    @Volatile
    var active = false
        private set

    fun reload(packEnabled: Boolean) {
        active = packEnabled
        if (!active) {
            clear()
            return
        }

        val blocks = items.all().flatMap { listOfNotNull(it.block, it.crop?.block) }
        assignments = variations.assign(blocks)

        byId = blocks.filter { it.id in assignments }.associateBy { it.id }

        for (block in byId.values) {
            val target = block.stripsTo ?: continue
            if (target !in byId) {
                plugin.logger.warning("Block ${block.id} strips-to unknown block '$target'")
            }
        }

        val variationMaps = EnumMap<BlockBacking, MutableMap<Int, PlacedBlock>>(BlockBacking::class.java)
        for (block in byId.values) {
            val map = variationMaps.getOrPut(block.backing) { mutableMapOf() }
            for ((orientation, variation) in assignments.getValue(block.id).withIndex()) {
                map[variation] = PlacedBlock(block, orientation)
            }
        }
        byVariation = variationMaps

        registerCustomBlocks()
    }

    /**
     * eco registration: ecoitems:<id> resolves in every plugin's block
     * lookups (libreforge filters, EcoSkills xp, ...).
     */
    private fun registerCustomBlocks() {
        val stale = registeredKeys.toMutableSet()
        for (block in byId.values) {
            val key = plugin.namespacedKeyFactory.create(block.id)
            customBlock(block).register()
            registeredKeys += key
            stale -= key
        }
        for (key in stale) {
            Blocks.removeCustom(key)
            registeredKeys -= key
        }
    }

    /** Drops the registry, so nothing in the world reads back as custom. */
    private fun clear() {
        byId = emptyMap()
        byVariation = emptyMap()
        assignments = emptyMap()

        for (key in registeredKeys) {
            Blocks.removeCustom(key)
        }
        registeredKeys.clear()
    }

    fun all(): Collection<EcoBlock> = byId.values

    fun find(id: String?): EcoBlock? = id?.let { byId[it] }

    /** Whether custom blocks may be placed in a world (blocks.worlds globs, ! negates). */
    fun enabledIn(world: World): Boolean {
        if (!active) {
            return false
        }

        val patterns = settings.blockWorlds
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
    fun at(block: Block?): PlacedBlock? {
        if (block == null) return null
        val backing = BlockBacking.byMaterial(block.type) ?: return null
        val variation = backing.variationOf(block.blockData) ?: return null
        return lookup(backing, variation)
    }

    /** The custom block a backing variation is assigned to, if any. */
    fun lookup(backing: BlockBacking, variation: Int): PlacedBlock? =
        byVariation[backing]?.get(variation)

    /** The blockstate for a block's orientation, or null if unassigned. */
    fun blockData(block: EcoBlock, orientation: Int = 0): BlockData? {
        val assigned = assignments[block.id] ?: return null
        val variation = assigned.getOrNull(orientation) ?: assigned.first()
        return block.backing.createBlockData(variation)
    }

    /** The assigned variations for a block (one per orientation). */
    fun variations(block: EcoBlock): List<Int> = assignments[block.id].orEmpty()

    fun place(block: EcoBlock, location: Location, orientation: Int = 0): Block {
        val worldBlock = location.block
        blockData(block, orientation)?.let { worldBlock.blockData = it }
        return worldBlock
    }

    /** The eco view of [block], so any plugin can test, place and roll drops for it. */
    fun customBlock(block: EcoBlock): CustomBlock =
        CustomBlock(
            plugin.namespacedKeyFactory.create(block.id),
            { test -> at(test)?.block?.id == block.id },
            { location -> place(block, location) },
            block.hardness.toFloat()
        ) { worldBlock, tool -> dropsFor(worldBlock, tool) }
}
