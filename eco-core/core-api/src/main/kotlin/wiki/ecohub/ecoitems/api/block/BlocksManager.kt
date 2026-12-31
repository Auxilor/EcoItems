package wiki.ecohub.ecoitems.api.block

import org.bukkit.Location
import org.bukkit.block.Block

/** Looks up EcoItems custom blocks. */
interface BlocksManager {
    /** Every loaded custom block. */
    fun getBlocks(): Collection<EcoBlock>

    /** The custom block with this id; null when none is loaded. */
    fun getBlock(id: String): EcoBlock?

    /** The custom block [block] is; null for any other block. */
    fun getBlockAt(block: Block): EcoBlock?

    /**
     * Sets [location] to [block], facing its default way, as eco's `ecoitems:<id>` block placement does.
     * Fires no event.
     *
     * @return The placed block; null when [block] is not loaded.
     */
    fun placeBlock(block: EcoBlock, location: Location): Block?
}
