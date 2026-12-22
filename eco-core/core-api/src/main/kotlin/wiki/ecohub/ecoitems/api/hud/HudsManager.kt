package wiki.ecohub.ecoitems.api.hud

import org.bukkit.entity.Player

/** Looks up HUDs and toggles them per player. */
interface HudsManager {
    /** Every loaded HUD. */
    fun getHuds(): Collection<Hud>

    /** The HUD with this id; null when none is loaded. */
    fun getHud(id: String): Hud?

    /** The action bar HUD [player] sees; null when they chose none, or on the free version. */
    fun getActionBarHud(player: Player): Hud?

    /** Whether [player] sees [hud], ignoring its conditions and permission; false on the free version. */
    fun isVisible(player: Player, hud: Hud): Boolean

    /**
     * Shows or hides [hud] for [player] and saves the choice, as `/ecoitems hud toggle` does. Fires no event.
     *
     * @return The HUD's new visibility; null when [hud] is not loaded, or on the free version.
     */
    fun toggleHud(player: Player, hud: Hud): Boolean?
}
