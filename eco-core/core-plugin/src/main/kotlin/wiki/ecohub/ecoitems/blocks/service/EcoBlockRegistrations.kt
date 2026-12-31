package wiki.ecohub.ecoitems.blocks.service

import wiki.ecohub.game.lookup.LookupKey
import java.util.concurrent.ConcurrentHashMap
import org.bukkit.NamespacedKey
import org.bukkit.block.Block
import org.bukkit.inventory.ItemStack
import wiki.ecohub.core.plugin.EcoPlugin
import wiki.ecohub.game.block.Blocks
import wiki.ecohub.game.block.CustomBlock

/**
 * eco registration: ecoitems:<id> resolves in every plugin's block
 * lookups (libreforge filters, EcoSkills xp, ...).
 */
class EcoBlockRegistrations(
    private val plugin: EcoPlugin,
    private val blocks: EcoBlockService,
    private val dropsFor: (Block, ItemStack?) -> List<ItemStack>?
) {
    private val registeredKeys: MutableSet<NamespacedKey> = ConcurrentHashMap.newKeySet()

    /** Registers every loaded block with eco and removes the ones that are gone. */
    fun sync() {
        val stale = registeredKeys.toMutableSet()
        for (block in blocks.getBlocks()) {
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

    /** The eco view of [block], so any plugin can test, place and roll drops for it. */
    fun customBlock(block: EcoBlock): CustomBlock =
        @LookupKey("ecoitems:<id>")
        CustomBlock(
            plugin.namespacedKeyFactory.create(block.id),
            { test -> blocks.blockAt(test)?.let { it.block.id == block.id } == true },
            { location -> blocks.place(block, location) },
            block.hardness.toFloat()
        ) { worldBlock, tool -> dropsFor(worldBlock, tool) }
}
