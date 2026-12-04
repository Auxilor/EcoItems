package com.willfp.ecoitems.api.hud

/** Text drawn on the action bar or a boss bar while its conditions are met. */
interface Hud {
    val id: String

    /** The text, with placeholders and colour codes. */
    val text: String

    val type: HudType

    /** Ticks between redraws. */
    val updateTicks: Int

    /** HUDs with a higher priority win when several share the action bar. */
    val priority: Int

    val enabledByDefault: Boolean

    /** The permission needed to see it; empty for none. */
    val permission: String
}
