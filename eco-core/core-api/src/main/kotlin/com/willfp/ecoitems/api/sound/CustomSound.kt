package com.willfp.ecoitems.api.sound

/** A sound event added by the resource pack. */
interface CustomSound {
    val id: String

    /** The sound event key to play, `ecoitems:<id>`. */
    val key: String

    /** The sound category; null for the default. */
    val category: String?

    val subtitle: String?
}
