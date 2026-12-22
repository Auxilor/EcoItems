package wiki.ecohub.ecoitems.pack.service.huds

import wiki.ecohub.ecoitems.api.hud.HudType
import wiki.ecohub.ecoitems.huds.service.Hud
import wiki.ecohub.ecoitems.huds.service.HudPlayerState
import wiki.ecohub.ecoitems.huds.service.HudService
import org.bukkit.entity.Player
import wiki.ecohub.core.platform.namespacedKeyOf
import wiki.ecohub.data.PersistentDataKey
import wiki.ecohub.data.PersistentDataKeyType
import wiki.ecohub.game.entity.player.profile

/**
 * Per-player HUD choices, persisted through eco profiles.
 *
 * Action bar HUDs occupy a single slot per player; boss bar HUDs stack, each
 * independently toggleable against its enabled-by-default value.
 */
class HudState(private val huds: HudService) : HudPlayerState {

    private val actionBarKey = PersistentDataKey(
        namespacedKeyOf(namespace = "ecoitems", key = "hud_actionbar"),
        PersistentDataKeyType.STRING,
        DEFAULT
    )

    private val enabledKey = PersistentDataKey(
        namespacedKeyOf(namespace = "ecoitems", key = "hud_enabled"),
        PersistentDataKeyType.STRING_LIST,
        emptyList()
    )

    private val disabledKey = PersistentDataKey(
        namespacedKeyOf(namespace = "ecoitems", key = "hud_disabled"),
        PersistentDataKeyType.STRING_LIST,
        emptyList()
    )

    /** The HUD [player] chose, or the default one if the chosen HUD no longer exists. */
    override fun activeActionBarHud(player: Player): Hud? {
        return when (val id = player.profile.read(actionBarKey)) {
            NONE -> null
            DEFAULT -> defaultActionBarHud()
            else -> huds.find(id)?.takeIf { it.type == HudType.ACTION_BAR }
                ?: defaultActionBarHud()
        }
    }

    fun isBossBarVisible(player: Player, hud: Hud): Boolean {
        return when {
            hud.id in player.profile.read(enabledKey) -> true
            hud.id in player.profile.read(disabledKey) -> false
            else -> hud.enabledByDefault
        }
    }

    override fun isVisible(player: Player, hud: Hud): Boolean = when (hud.type) {
        HudType.ACTION_BAR -> activeActionBarHud(player)?.id == hud.id
        HudType.BOSS_BAR -> isBossBarVisible(player, hud)
    }

    override fun toggle(player: Player, id: String): Boolean? {
        val hud = huds.find(id) ?: return null

        return when (hud.type) {
            HudType.ACTION_BAR -> {
                val showing = activeActionBarHud(player)?.id == hud.id
                player.profile.write(actionBarKey, if (showing) NONE else hud.id)
                !showing
            }

            HudType.BOSS_BAR -> {
                val visible = isBossBarVisible(player, hud)

                val enabled = player.profile.read(enabledKey).toMutableList().apply { remove(hud.id) }
                val disabled = player.profile.read(disabledKey).toMutableList().apply { remove(hud.id) }
                if (visible) disabled.add(hud.id) else enabled.add(hud.id)

                player.profile.write(enabledKey, enabled)
                player.profile.write(disabledKey, disabled)
                !visible
            }
        }
    }

    private fun defaultActionBarHud(): Hud? =
        huds.all().firstOrNull { it.type == HudType.ACTION_BAR && it.enabledByDefault }

    private companion object {
        const val DEFAULT = "_default"
        const val NONE = "_none"
    }
}
