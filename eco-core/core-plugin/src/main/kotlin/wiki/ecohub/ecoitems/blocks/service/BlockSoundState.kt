package wiki.ecohub.ecoitems.blocks.service

/**
 * Whether the built pack silences the vanilla wood sounds (for the custom
 * block sound system). Set by the paid pack build; stays false on free.
 */
class BlockSoundState {
    @Volatile
    var remapActive = false

    /**
     * The pack silences the vanilla wood events the note block backing
     * would play; configs written with those names get routed to the
     * replayable copies the pack defines instead.
     */
    fun remap(sound: String): String {
        if (!remapActive) {
            return sound
        }

        val plain = sound.removePrefix("minecraft:")
        return if (plain.startsWith("block.wood.")) {
            "ecoitems:required.wood.${plain.substringAfterLast('.')}"
        } else {
            sound
        }
    }
}
