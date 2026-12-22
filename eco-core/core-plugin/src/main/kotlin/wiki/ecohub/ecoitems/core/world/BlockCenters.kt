package wiki.ecohub.ecoitems.core.world

import org.bukkit.Location
import org.bukkit.block.Block

private const val HALF_BLOCK = 0.5

/** The middle of this block. A new location each call. */
val Block.center: Location
    get() = location.add(HALF_BLOCK, HALF_BLOCK, HALF_BLOCK)

/** The middle of this block's floor. A new location each call. */
val Block.bottomCenter: Location
    get() = location.add(HALF_BLOCK, 0.0, HALF_BLOCK)
