package wiki.ecohub.ecoitems.huds.service

import wiki.ecohub.ecoitems.api.hud.Hud as ApiHud
import wiki.ecohub.ecoitems.api.hud.HudsManager
import wiki.ecohub.ecoitems.core.registry.ConfigDrivenRegistry
import org.bukkit.entity.Player

/** Lookups over the loaded huds, and each player's HUD choices. */
class HudService(
    private val registry: ConfigDrivenRegistry<Hud>,
    private val state: () -> HudPlayerState?
) : HudsManager {
    fun all(): Collection<Hud> = registry.all()

    fun find(id: String?): Hud? = registry.find(id)

    override fun getHuds(): Collection<Hud> = all()

    override fun getHud(id: String): Hud? = find(id)

    override fun getActionBarHud(player: Player): Hud? = state()?.activeActionBarHud(player)

    override fun isVisible(player: Player, hud: ApiHud): Boolean {
        val loaded = find(hud.id) ?: return false
        return state()?.isVisible(player, loaded) == true
    }

    override fun toggleHud(player: Player, hud: ApiHud): Boolean? = state()?.toggle(player, hud.id)
}
