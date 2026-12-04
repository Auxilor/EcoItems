package com.willfp.ecoitems.api.dialog

/** A configured dialog screen (Paper 1.21.7 and later). */
interface Dialog {
    val id: String

    /** The title, formatted. */
    val title: String

    /** The body lines, formatted. */
    val body: List<String>

    val canCloseWithEscape: Boolean
}
