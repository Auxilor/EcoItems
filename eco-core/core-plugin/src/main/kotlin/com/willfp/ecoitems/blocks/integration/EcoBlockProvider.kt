package com.willfp.ecoitems.blocks.integration

import com.willfp.ecoitems.blocks.service.EcoBlockService
import wiki.ecohub.game.block.BlockProvider
import wiki.ecohub.game.block.lookup.TestableBlock

/**
 * Load-order insurance: lookups for ecoitems:<id> made before our
 * category loads miss the registry and land here.
 */
class EcoBlockProvider(private val blocks: EcoBlockService) : BlockProvider("ecoitems") {
    override fun provideForKey(key: String): TestableBlock? = blocks.find(key)?.let { blocks.customBlock(it) }
}
