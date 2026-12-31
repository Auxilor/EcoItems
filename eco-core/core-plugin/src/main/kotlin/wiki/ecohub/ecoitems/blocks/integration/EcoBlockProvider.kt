package wiki.ecohub.ecoitems.blocks.integration

import wiki.ecohub.ecoitems.blocks.service.EcoBlockRegistrations
import wiki.ecohub.ecoitems.blocks.service.EcoBlockService
import wiki.ecohub.game.block.BlockProvider
import wiki.ecohub.game.block.lookup.TestableBlock

/**
 * Load-order insurance: lookups for ecoitems:<id> made before our
 * category loads miss the registry and land here.
 */
class EcoBlockProvider(
    private val blocks: EcoBlockService,
    private val registrations: EcoBlockRegistrations
) : BlockProvider("ecoitems") {
    override fun provideForKey(key: String): TestableBlock? =
        blocks.getBlock(key)?.let { registrations.customBlock(it) }
}
