package wiki.ecohub.ecoitems.blocks.model

import org.bukkit.Instrument
import org.bukkit.Material
import org.bukkit.block.Block

/** The instrument vanilla gives a note block from what sits around it. */
object NoteInstruments {
    /** Mob heads above a note block make it play their sound instead. */
    val HEAD_MATERIALS = setOf(
        "SKELETON_SKULL", "WITHER_SKELETON_SKULL", "ZOMBIE_HEAD", "CREEPER_HEAD",
        "DRAGON_HEAD", "PIGLIN_HEAD", "PLAYER_HEAD"
    ).mapNotNull { Material.getMaterial(it) }.toSet()

    /**
     * SoundGroup wrappers don't guarantee equals; compare by place sound.
     */
    fun instrumentFor(below: Block): Instrument {
        MATERIAL_INSTRUMENTS[below.type]?.let { return it }

        return when (below.blockData.soundGroup.placeSound) {
            wood -> Instrument.BASS_GUITAR
            stone -> Instrument.BASS_DRUM
            sand -> Instrument.SNARE_DRUM
            glass -> Instrument.STICKS
            else -> Instrument.PIANO
        }
    }

    private val wood = Material.OAK_PLANKS.createBlockData().soundGroup.placeSound
    private val stone = Material.STONE.createBlockData().soundGroup.placeSound
    private val sand = Material.SAND.createBlockData().soundGroup.placeSound
    private val glass = Material.GLASS.createBlockData().soundGroup.placeSound

    private val COPPER_INSTRUMENTS: Map<Material, Instrument> = listOf(
        "" to "TRUMPET",
        "EXPOSED_" to "TRUMPET_EXPOSED",
        "WEATHERED_" to "TRUMPET_WEATHERED",
        "OXIDIZED_" to "TRUMPET_OXIDIZED"
    ).mapNotNull { (oxidation, name) ->
        // Trumpets only exist on newer server versions than we compile against.
        runCatching { Instrument.valueOf(name) }.getOrNull()?.let { oxidation to it }
    }.flatMap { (oxidation, instrument) ->
        listOf("", "WAXED_").flatMap { waxed ->
            // Per the wiki: only these five block types, and nothing else copper.
            listOf(
                if (oxidation.isEmpty()) "COPPER_BLOCK" else "COPPER",
                "CHISELED_COPPER",
                "CUT_COPPER",
                "CUT_COPPER_SLAB",
                "CUT_COPPER_STAIRS"
            ).mapNotNull { base ->
                Material.getMaterial("$waxed$oxidation$base")?.let { it to instrument }
            }
        }
    }.toMap()

    private val MATERIAL_INSTRUMENTS = COPPER_INSTRUMENTS + mapOf(
        Material.GOLD_BLOCK to Instrument.BELL,
        Material.CLAY to Instrument.FLUTE,
        Material.PACKED_ICE to Instrument.CHIME,
        Material.BONE_BLOCK to Instrument.XYLOPHONE,
        Material.IRON_BLOCK to Instrument.IRON_XYLOPHONE,
        Material.SOUL_SAND to Instrument.COW_BELL,
        Material.PUMPKIN to Instrument.DIDGERIDOO,
        Material.EMERALD_BLOCK to Instrument.BIT,
        Material.HAY_BLOCK to Instrument.BANJO,
        Material.GLOWSTONE to Instrument.PLING
    ) + Material.entries.filter { it.name.endsWith("_WOOL") }.associateWith { Instrument.GUITAR }
}
