package com.willfp.ecoitems.api.block

import org.bukkit.Location
import org.bukkit.block.Block

interface BlocksManager {
    fun getBlocks(): Collection<EcoBlock>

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
