package wiki.ecohub.ecoitems.blocks.integration

import wiki.ecohub.ecoitems.blocks.service.BlockBacking
import wiki.ecohub.ecoitems.blocks.service.EcoBlockService
import java.util.concurrent.atomic.AtomicBoolean
import wiki.ecohub.core.plugin.EcoPlugin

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
class PaperFlagAdvisor(
    private val plugin: EcoPlugin,
    private val blocks: EcoBlockService
) {
    private val recommended = AtomicBoolean(false)

    fun recommend() {
        val loaded = blocks.getBlocks()
        if (loaded.isEmpty() || !recommended.compareAndSet(false, true)) {
            return
        }

        val flags = mapOf(
            BlockBacking.NOTEBLOCK to PaperBlockUpdates.NOTEBLOCK_FLAG,
            BlockBacking.STRINGBLOCK to PaperBlockUpdates.TRIPWIRE_FLAG,
            BlockBacking.CHORUS to PaperBlockUpdates.CHORUS_FLAG
        ) + BlockBacking.mushrooms.associateWith { PaperBlockUpdates.MUSHROOM_FLAG }

        val wanted = loaded.asSequence()
            .mapNotNull { flags[it.backing] }
            .distinct()
            .filterNot { PaperBlockUpdates.isEnabled(it) }
            .toList()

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
}
