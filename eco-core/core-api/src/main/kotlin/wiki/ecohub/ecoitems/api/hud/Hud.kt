package wiki.ecohub.ecoitems.api.hud

/** Text drawn on the action bar or a boss bar while its conditions are met. */
interface Hud {
    /** The HUD's id. */
    val id: String

    /** The text, with placeholders and colour codes. */
    val text: String

    /** Where the HUD is drawn. */
    val type: HudType

    /** Ticks between redraws. */
    val updateTicks: Int

    /** HUDs with a higher priority win when several share the action bar. */
    val priority: Int

    /** Whether players see the HUD before they toggle it. */
    val enabledByDefault: Boolean

    /** The permission needed to see it; empty for none. */
    val permission: String
}
