package wiki.ecohub.ecoitems.huds.service

import org.bukkit.entity.Player

/** Per-player HUD choices, kept by the resource pack system (paid builds). */
interface HudPlayerState {
    fun activeActionBarHud(player: Player): Hud?

    fun isVisible(player: Player, hud: Hud): Boolean

    /** The HUD's new visibility, or null if [id] isn't a HUD. */
    fun toggle(player: Player, id: String): Boolean?
}
