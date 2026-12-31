package wiki.ecohub.ecoitems.api.sound

/** Looks up custom sounds. */
interface SoundsManager {
    /** Every loaded sound. */
    fun getSounds(): Collection<CustomSound>

    /** The sound with this id; null when none is loaded. */
    fun getSound(id: String): CustomSound?
}
