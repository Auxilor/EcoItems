package wiki.ecohub.ecoitems.blocks.service

import wiki.ecohub.ecoitems.api.block.BlocksManager
import wiki.ecohub.ecoitems.api.block.EcoBlock as ApiEcoBlock
import wiki.ecohub.ecoitems.items.service.EcoItemService
import java.util.EnumMap
import org.bukkit.Location
import org.bukkit.block.Block
import org.bukkit.block.data.BlockData
import wiki.ecohub.core.plugin.EcoPlugin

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
 *
 * `clear`: Drops the registry, so nothing in the world reads back as custom.
 */
class EcoBlockService(
    private val plugin: EcoPlugin,
    private val items: EcoItemService,
    private val variations: BlockVariations
) : BlocksManager {
    // Swapped whole on reload and read from every region thread on Folia.
    @Volatile
    private var byVariation = emptyMap<BlockBacking, Map<Int, PlacedBlock>>()

    @Volatile
    private var byId = emptyMap<String, EcoBlock>()

    @Volatile
    private var assignments = emptyMap<String, List<Int>>()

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
    }

    private fun clear() {
        byId = emptyMap()
        byVariation = emptyMap()
        assignments = emptyMap()
    }

    /** The custom block at a world block, or null for vanilla blocks. */
    fun blockAt(block: Block?): PlacedBlock? {
        val backing = block?.let { BlockBacking.byMaterial(it.type) }
        val variation = block?.let { backing?.variationOf(it.blockData) }
        return variation?.let { lookup(checkNotNull(backing), it) }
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

    override fun getBlocks(): Collection<EcoBlock> = byId.values

    override fun getBlock(id: String): EcoBlock? = byId[id]

    override fun getBlockAt(block: Block): EcoBlock? = blockAt(block)?.block

    override fun placeBlock(block: ApiEcoBlock, location: Location): Block? =
        getBlock(block.id)?.let { place(it, location) }
}
