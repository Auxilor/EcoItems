package wiki.ecohub.ecoitems.blocks.service

import java.io.File
import wiki.ecohub.config.readConfig
import wiki.ecohub.core.plugin.EcoPlugin

/**
 * Assigns each block a stable variation (or one per orientation for
 * directional blocks), persisted to block-variations.yml. World blocks store
 * their identity as the blockstate itself, so an assignment must never change
 * once a block has been placed with it - assignments for deleted blocks are
 * kept so re-adding a block restores its old states.
 */
class BlockVariations(private val plugin: EcoPlugin) {
    /**
     * Explicit variations win over everything and are never persisted;
     * a persisted entry under the same id is kept for if the explicit
     * key is later removed.
     *
     * Persisted assignments are reused when they still fit the block's
     * orientation count; otherwise (e.g. directional type changed) the
     * block is reassigned.
     */
    fun assign(blocks: Collection<EcoBlock>): Map<String, List<Int>> {
        val file = plugin.dataFolder.resolve("block-variations.yml")
        val persisted = load(file)
        val assignments = mutableMapOf<String, List<Int>>()
        var dirty = false

        for (backing in BlockBacking.entries) {
            val forBacking = blocks.filter { it.backing == backing }
            val stored = persisted.getValue(backing)

            if (forBacking.isNotEmpty() || stored.isNotEmpty()) {
                dirty = BackingAssigner(backing, stored, assignments).assign(forBacking) || dirty
            }
        }

        if (dirty) {
            save(file, persisted)
        }

        return assignments
    }

    private fun load(file: File): Map<BlockBacking, MutableMap<String, List<Int>>> {
        val persisted = BlockBacking.entries.associateWith { sortedMapOf<String, List<Int>>() }
        val config = file.takeIf { it.exists() }?.readConfig()

        for (backing in BlockBacking.entries) {
            for (id in config?.run { getSubsection(backing.id).getKeys(false) }.orEmpty()) {
                val variations = config?.getString("${backing.id}.$id").orEmpty()
                    .split(",")
                    .mapNotNull { it.trim().toIntOrNull() }
                if (variations.isNotEmpty()) {
                    persisted.getValue(backing)[id] = variations
                }
            }
        }

        return persisted
    }

    private fun save(file: File, persisted: Map<BlockBacking, Map<String, List<Int>>>) {
        val lines = mutableListOf(
            "# Blockstate assignments. The state IS the block's identity in the world,",
            "# so entries must not be edited or removed once blocks have been placed.",
            ""
        )
        for (backing in BlockBacking.entries) {
            lines += "${backing.id}:"
            for ((id, variations) in persisted.getValue(backing)) {
                lines += "  $id: \"${variations.joinToString(",")}\""
            }
        }
        file.writeText(lines.joinToString("\n") + "\n")
    }

    /** Assignment for one backing: the states in use, and the cursor auto-assignment counts up from. */
    private inner class BackingAssigner(
        private val backing: BlockBacking,
        private val stored: MutableMap<String, List<Int>>,
        private val assignments: MutableMap<String, List<Int>>
    ) {
        private val used = stored.values.flatten().toMutableSet()
        private var next = backing.variations.first
        private var isDirty = false

        /** Assigns every block; true when a stored assignment changed. */
        fun assign(blocks: List<EcoBlock>): Boolean {
            val remaining = blocks.filterNot { block ->
                block.configuredVariation?.let { claimExplicit(block, it) } == true
            }

            for (block in remaining.sortedBy { it.id }) {
                assignAuto(block)
            }

            return isDirty
        }

        private fun claimExplicit(block: EcoBlock, explicit: Int): Boolean {
            val span = explicit until explicit + block.orientations.size
            val ownStored = stored[block.id].orEmpty().toSet()
            val outOfRange = span.any { it !in backing.variations || backing.isReserved(it) }
            val collision = span.any { it in used && it !in ownStored }
            val isClaimed = !outOfRange && !collision

            if (isClaimed) {
                assignments[block.id] = span.toList()
                used.addAll(span)
            } else {
                plugin.logger.warning(
                    "Block ${block.id} has variation $explicit, which is " +
                        (if (outOfRange) "not an assignable state for ${backing.id}" else "already in use") +
                        "; assigning automatically instead"
                )
            }

            return isClaimed
        }

        private fun assignAuto(block: EcoBlock) {
            val existing = stored[block.id]
            val isReusable = existing != null && existing.size == block.orientations.size &&
                existing.all { it in backing.variations }
            val assigned = if (isReusable) null else nextFree(block.orientations.size)

            when {
                isReusable -> {
                    assignments[block.id] = existing
                }

                assigned == null -> {
                    plugin.logger.warning(
                        "Out of ${backing.id} states! Block ${block.id} cannot be assigned " +
                            "(${backing.variations.count { !backing.isReserved(it) }} available per backing)."
                    )
                }

                else -> {
                    if (existing != null) {
                        plugin.logger.warning(
                            "Block ${block.id} changed shape (was ${existing.size} states, " +
                                "now ${block.orientations.size}); reassigned - already-placed blocks of it will break"
                        )
                    }
                    assignments[block.id] = assigned
                    stored[block.id] = assigned
                    isDirty = true
                }
            }
        }

        private fun nextFree(count: Int): List<Int>? {
            val result = mutableListOf<Int>()
            var isExhausted = false

            while (!isExhausted && result.size < count) {
                while (next in used || backing.isReserved(next)) {
                    next++
                }
                isExhausted = next > backing.variations.last
                if (!isExhausted) {
                    result += next
                    used += next
                    next++
                }
            }

            return result.takeUnless { isExhausted }
        }
    }
}
