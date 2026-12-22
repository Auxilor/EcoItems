package wiki.ecohub.ecoitems.api.sound

/** A sound event added by the resource pack. */
interface CustomSound {
    /** The sound's id. */
    val id: String

    /** The sound event key to play, `ecoitems:<id>`. */
    val key: String

    /** The sound category; null for the default. */
    val category: String?

    /** The subtitle shown when the sound plays; null for none. */
    val subtitle: String?
}
