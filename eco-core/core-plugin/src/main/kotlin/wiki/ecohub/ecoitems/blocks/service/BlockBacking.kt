package wiki.ecohub.ecoitems.blocks.service

import org.bukkit.Instrument
import org.bukkit.Material
import org.bukkit.Note
import org.bukkit.block.BlockFace
import org.bukkit.block.data.BlockData
import org.bukkit.block.data.MultipleFacing
import org.bukkit.block.data.type.NoteBlock
import org.bukkit.block.data.type.Tripwire

private const val NOTE_STATE_OFFSET = 26
private const val NOTES = 25
private const val POWERED_OFFSET = 400
private val POWERED_VANILLA_STATES = 374..398

private val sixFacesInBitOrder =
    listOf(BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST, BlockFace.UP, BlockFace.DOWN)

private val tripwireFlagsInBitOrder =
    listOf(BlockFace.EAST, BlockFace.WEST, BlockFace.SOUTH, BlockFace.NORTH).map { faceBit(it) } + listOf(
        TripwireBit({ it.isAttached }, { data, on -> data.isAttached = on }),
        TripwireBit({ it.isDisarmed }, { data, on -> data.isDisarmed = on }),
        TripwireBit({ it.isPowered }, { data, on -> data.isPowered = on })
    )

/**
 * The vanilla blocks custom blocks hijack. Each backing maps a "variation"
 * number to one unused blockstate permutation - the state itself is the
 * block's identity, so no per-location storage is needed. The state math
 * matches what the migration tools import from, so worlds and configs
 * carry over exactly.
 *
 * Deprecated Instrument type ids are used on purpose: they are the vanilla state values.
 *
 * Chorus and mushroom blocks pack N/S/E/W/U/D into bits 0 to 5. Tripwires pack the
 * E/W/S/N faces then attached, disarmed and powered into bits 0 to 6.
 */
@Suppress("DEPRECATION")
enum class BlockBacking(
    val material: Material,
    val variations: IntRange,
    /** Solid backings survive water flow; the rest wash away with drops. */
    val solid: Boolean,
    /** The backing's vanilla hardness, for rescaling break speed. */
    val vanillaHardness: Double
) {
    /**
     * instrument (16) x note (25) x powered (2). Variation + 26 skips the
     * states a fresh vanilla note block can occupy; the modulo wrap above
     * raw state 799 makes imported tail variations (774/775) ambiguous, so
     * we stop at 773.
     */
    NOTEBLOCK(Material.NOTE_BLOCK, variations = 0..773, solid = true, vanillaHardness = 0.8) {
        override fun createBlockData(variation: Int): BlockData {
            val raw = variation + NOTE_STATE_OFFSET
            return (material.createBlockData() as NoteBlock).apply {
                instrument = checkNotNull(Instrument.getByType((raw % POWERED_OFFSET / NOTES).toByte()))
                note = Note(raw % NOTES)
                isPowered = raw >= POWERED_OFFSET
            }
        }

        override fun variationOf(data: BlockData): Int? =
            (data as? NoteBlock)?.let { noteBlock ->
                val powered = if (noteBlock.isPowered) POWERED_OFFSET else 0
                val raw = noteBlock.instrument.type * NOTES + noteBlock.note.id + powered
                (raw - NOTE_STATE_OFFSET).takeIf { it in variations }
            }

        /**
         * Redstone powers vanilla note blocks, which moves them from raw
         * 0..24 (harp, unpowered, tuned by punching) to 400..424 - inside the
         * variation space. Never hand those states out, or a powered vanilla
         * note block would read back as a custom block.
         */
        override fun isReserved(variation: Int) = variation in POWERED_VANILLA_STATES
    },

    /**
     * Seven boolean properties packed into a 7-bit code. Code 0 (a plain
     * placed string) stays vanilla.
     */
    STRINGBLOCK(Material.TRIPWIRE, variations = 1..127, solid = false, vanillaHardness = 0.0) {
        override fun createBlockData(variation: Int): BlockData =
            (material.createBlockData() as Tripwire).apply {
                tripwireFlagsInBitOrder.forEachIndexed { bit, flag -> flag.write(this, variation and (1 shl bit) != 0) }
            }

        override fun variationOf(data: BlockData): Int? =
            (data as? Tripwire)?.let { tripwire ->
                packBits(tripwireFlagsInBitOrder.map { it.read(tripwire) }).takeIf { it in variations }
            }
    },

    /**
     * Six connection faces packed into a 6-bit code. Code 0 (an isolated
     * plant) stays vanilla.
     */
    CHORUS(Material.CHORUS_PLANT, variations = 1..63, solid = false, vanillaHardness = 0.4) {
        override fun createBlockData(variation: Int): BlockData = sixFaceData(material, variation)

        override fun variationOf(data: BlockData): Int? =
            sixFaceCode(data)?.takeIf { it in variations }
    },

    /**
     * Six face booleans packed like chorus. Code 63 (all faces on - the state
     * a player-placed mushroom block gets) stays vanilla. Mushroom states
     * never recalculate from neighbors, so no physics suppression is needed;
     * the catch is worldgen, which builds giant mushrooms from assorted face
     * combinations. Grown mushrooms are normalized away from assigned states,
     * but generation in mushroom-heavy biomes can still collide.
     */
    MUSHROOM(Material.BROWN_MUSHROOM_BLOCK, variations = 0..62, solid = true, vanillaHardness = 0.2) {
        override fun createBlockData(variation: Int): BlockData = sixFaceData(material, variation)

        override fun variationOf(data: BlockData): Int? =
            sixFaceCode(data)?.takeIf { it in variations }
    },

    MUSHROOM_RED(Material.RED_MUSHROOM_BLOCK, variations = 0..62, solid = true, vanillaHardness = 0.2) {
        override fun createBlockData(variation: Int): BlockData = sixFaceData(material, variation)

        override fun variationOf(data: BlockData): Int? =
            sixFaceCode(data)?.takeIf { it in variations }
    },

    MUSHROOM_STEM(Material.MUSHROOM_STEM, variations = 0..62, solid = true, vanillaHardness = 0.2) {
        override fun createBlockData(variation: Int): BlockData = sixFaceData(material, variation)

        override fun variationOf(data: BlockData): Int? =
            sixFaceCode(data)?.takeIf { it in variations }
    };

    /** The blockstate for a variation. */
    abstract fun createBlockData(variation: Int): BlockData

    /** The variation a blockstate encodes, or null if it's a vanilla state. */
    abstract fun variationOf(data: BlockData): Int?

    /**
     * Whether a variation is held back for states vanilla blocks can reach on
     * their own. Reserved variations are never newly assigned, but ones
     * already persisted from before they were reserved still resolve, so
     * placed blocks keep working.
     */
    open fun isReserved(variation: Int): Boolean = false

    /** The yml section name, also used in block-variations.yml. */
    val id = name.lowercase()

    companion object {
        /** The backings that hijack mushroom blocks (worldgen collides, see [MUSHROOM]). */
        val mushrooms = setOf(MUSHROOM, MUSHROOM_RED, MUSHROOM_STEM)

        fun byMaterial(material: Material): BlockBacking? =
            entries.firstOrNull { it.material == material }

        fun parse(value: String): BlockBacking? = when (value.lowercase()) {
            "", "noteblock", "note_block" -> NOTEBLOCK
            "stringblock", "string_block", "string", "tripwire" -> STRINGBLOCK
            "chorus", "chorusblock", "chorus_block" -> CHORUS
            "mushroom", "brown_mushroom", "mushroom_brown" -> MUSHROOM
            "red_mushroom", "mushroom_red" -> MUSHROOM_RED
            "mushroom_stem", "stem" -> MUSHROOM_STEM
            else -> null
        }
    }
}

private fun sixFaceData(material: Material, code: Int): BlockData =
    (material.createBlockData() as MultipleFacing).apply {
        sixFacesInBitOrder.forEachIndexed { bit, face -> setFace(face, code and (1 shl bit) != 0) }
    }

private fun sixFaceCode(data: BlockData): Int? =
    (data as? MultipleFacing)?.let { facing -> packBits(sixFacesInBitOrder.map { facing.hasFace(it) }) }

private fun packBits(flags: List<Boolean>): Int =
    flags.withIndex().sumOf { (bit, isSet) -> if (isSet) 1 shl bit else 0 }

/** One tripwire state flag: reads it from, and writes it to, the block data. */
private class TripwireBit(val read: (Tripwire) -> Boolean, val write: (Tripwire, Boolean) -> Unit)

private fun faceBit(face: BlockFace) = TripwireBit({ it.hasFace(face) }, { data, on -> data.setFace(face, on) })
