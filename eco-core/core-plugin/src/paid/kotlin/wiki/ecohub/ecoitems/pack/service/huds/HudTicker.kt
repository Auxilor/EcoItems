package wiki.ecohub.ecoitems.pack.service.huds

import wiki.ecohub.ecoitems.api.hud.HudType
import wiki.ecohub.ecoitems.core.lifecycle.PlayerTickers
import wiki.ecohub.ecoitems.huds.service.Hud
import wiki.ecohub.ecoitems.huds.service.HudService
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.math.roundToInt
import net.kyori.adventure.bossbar.BossBar
import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerQuitEvent
import wiki.ecohub.core.plugin.EcoPlugin
import wiki.ecohub.game.entity.runOwned
import wiki.ecohub.game.entity.toDispatcher
import wiki.ecohub.math.NumberUtils
import wiki.ecohub.rules.holder.EmptyProvidedHolder
import wiki.ecohub.ui.display.actionbar.PersistentActionBar
import wiki.ecohub.ui.display.actionbar.PersistentActionBars
import wiki.ecohub.ui.display.bossbar.PlayerBossBars
import wiki.ecohub.ui.display.bossbar.RegistrableBossBar
import wiki.ecohub.ui.placeholder.placeholderContext
import wiki.ecohub.ui.text.formatEco
import wiki.ecohub.ui.text.toComponent

/**
 * Re-sends visible boss bar HUDs on a 5-tick heartbeat; each HUD sends when its
 * own update-ticks interval is due. Action bar HUDs are eco persistent action
 * bars, re-rendered when their update-ticks interval is due.
 */
class HudTicker(
    private val plugin: EcoPlugin,
    private val huds: HudService,
    private val state: HudState,
    private val tickers: PlayerTickers
) {

    private val actionBars = CopyOnWriteArrayList<PersistentActionBar>()

    private val renderedActionBars = ConcurrentHashMap<UUID, RenderedActionBar>()

    // Heartbeat ticks so far, per player: on Folia each player ticks on the
    // thread that owns them, so there is no single heartbeat to count.
    private val counters = ConcurrentHashMap<UUID, Int>()

    /**
     * Tasks are cancelled by eco on reload, so this never stacks. Clear
     * anything shown for HUDs that may have changed or been removed.
     */
    fun start() {
        registerActionBars()

        for (player in Bukkit.getOnlinePlayers()) {
            player.runOwned(plugin) { hideAll(player) }
        }
        counters.clear()

        tickers.register(HEARTBEAT_TICKS.toLong()) { tick(it) }
    }

    /** Nothing can be scheduled once the plugin is shutting down, so then it all happens here. */
    fun stop(shuttingDown: Boolean = false) {
        unregisterActionBars()

        for (player in Bukkit.getOnlinePlayers()) {
            if (shuttingDown) hideAll(player) else player.runOwned(plugin) { hideAll(player) }
        }
    }

    private fun tick(player: Player) {
        val counter = counters.merge(player.uniqueId, HEARTBEAT_TICKS, Int::plus) ?: HEARTBEAT_TICKS

        tickBossBars(player, counter)
    }

    private fun registerActionBars() {
        unregisterActionBars()

        for (hud in huds.all()) {
            if (hud.type != HudType.ACTION_BAR) {
                continue
            }

            actionBars += PersistentActionBars.register(plugin, "hud_${hud.id}", hud.priority) {
                renderActionBar(it, hud)
            }
        }
    }

    private fun unregisterActionBars() {
        actionBars.forEach { it.unregister() }
        actionBars.clear()
        renderedActionBars.clear()
    }

    private fun renderActionBar(player: Player, hud: Hud): Component? {
        val isActive = state.activeActionBarHud(player)?.id == hud.id && isVisible(player, hud)
        val now = System.currentTimeMillis()
        val rendered = renderedActionBars[player.uniqueId]?.takeIf {
            it.hudId == hud.id && now - it.renderedAt < hud.updateTicks.coerceAtLeast(HEARTBEAT_TICKS) * TICK_MILLIS
        }

        return when {
            !isActive -> null
            rendered != null -> rendered.component
            else -> render(hud, player).also { component ->
                renderedActionBars[player.uniqueId] = RenderedActionBar(hud.id, component, now)
            }
        }
    }

    private fun tickBossBars(player: Player, counter: Int) {
        for (hud in huds.all()) {
            if (hud.type != HudType.BOSS_BAR) {
                continue
            }

            val visible = state.isBossBarVisible(player, hud) && isVisible(player, hud)
            val bar = PlayerBossBars.get(hud.bossBarId, player.uniqueId)?.bossBar

            when {
                visible && bar == null -> PlayerBossBars.register(
                    RegistrableBossBar(
                        hud.bossBarId,
                        BossBar.bossBar(
                            render(hud, player),
                            hud.bossBar.progress,
                            hud.bossBar.color,
                            hud.bossBar.overlay
                        ),
                        player.uniqueId
                    )
                )

                visible && bar != null && isDue(hud, counter) -> bar.name(render(hud, player))

                !visible && bar != null -> PlayerBossBars.remove(hud.bossBarId, player.uniqueId)
            }
        }
    }

    private fun render(hud: Hud, player: Player): Component {
        val text = rawText(hud, player).formatEco(placeholderContext(player = player))
        var component = text.toComponent()

        if (hud.textAscent != null) {
            component = component.font(Key.key("ecoitems", "hud/${hud.id}"))
        }

        return component
    }

    private fun rawText(hud: Hud, player: Player): String {
        val frames = hud.frames?.takeIf { it.frames.isNotEmpty() } ?: return hud.text

        val value = NumberUtils.evaluateExpression(frames.value, placeholderContext(player = player))
        val span = (frames.max - frames.min).takeIf { it > 0 } ?: 1.0
        val fraction = ((value - frames.min) / span).coerceIn(minimumValue = 0.0, maximumValue = 1.0)
        val frame = frames.frames[(fraction * (frames.frames.size - 1)).roundToInt()]

        return if ("%frame%" in hud.text) hud.text.replace(oldValue = "%frame%", newValue = frame) else frame
    }

    private fun isVisible(player: Player, hud: Hud): Boolean {
        if (hud.permission.isNotEmpty() && !player.hasPermission(hud.permission)) {
            return false
        }

        return hud.conditions.areMet(player.toDispatcher(), EmptyProvidedHolder)
    }

    private fun isDue(hud: Hud, counter: Int): Boolean =
        counter % hud.updateTicks.coerceAtLeast(HEARTBEAT_TICKS) < HEARTBEAT_TICKS

    private fun hideAll(player: Player) {
        renderedActionBars.remove(player.uniqueId)
    }

    inner class QuitListener : Listener {
        @EventHandler
        fun onQuit(event: PlayerQuitEvent) {
            hideAll(event.player)
            counters.remove(event.player.uniqueId)
        }
    }

    private class RenderedActionBar(
        val hudId: String,
        val component: Component,
        val renderedAt: Long
    )

    private companion object {
        const val HEARTBEAT_TICKS = 5
        const val TICK_MILLIS = 50L
    }
}
