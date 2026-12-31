package wiki.ecohub.ecoitems.pack.integration

import wiki.ecohub.ecoitems.pack.service.glyphs.GlyphText
import io.papermc.paper.event.player.AsyncChatEvent
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.SignChangeEvent
import org.bukkit.event.player.AsyncPlayerChatEvent
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent
import wiki.ecohub.core.plugin.EcoPlugin
import wiki.ecohub.core.plugin.startup.Prerequisite

private const val SIGN_LINES = 4
/** The chat/sign/tab-complete surfaces; the right chat listener per platform. */
object GlyphListeners {
    val isPaper: Boolean = Prerequisite.HAS_PAPER.isMet

    fun listeners(text: GlyphText, tabCompletions: GlyphTabCompletions): List<Listener> = listOf(
        if (isPaper) PaperGlyphChatListener(text) else SpigotGlyphChatListener(text),
        GlyphSignListener(text),
        tabCompletions
    )
}

class PaperGlyphChatListener(private val text: GlyphText) : Listener {
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    fun onChat(event: AsyncChatEvent) {
        if (!text.formatChat) {
            return
        }

        event.message(text.replaceComponent(event.message(), event.player))
    }
}

class SpigotGlyphChatListener(private val text: GlyphText) : Listener {
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    fun onChat(event: AsyncPlayerChatEvent) {
        if (!text.formatChat) {
            return
        }

        event.message = text.replaceLegacy(event.message, event.player, checkPermissions = true)
    }
}

class GlyphSignListener(private val text: GlyphText) : Listener {
    @EventHandler(ignoreCancelled = true)
    fun onSignChange(event: SignChangeEvent) {
        if (!text.formatSigns) {
            return
        }

        for (index in 0 until SIGN_LINES) {
            val line = event.getLine(index) ?: continue
            @Suppress("DEPRECATION")
            event.setLine(index, text.replaceLegacy(line, event.player, checkPermissions = true))
        }
    }
}

/** Per-player chat completions for glyph placeholders (e.g. typing ":hea" completes ":heart:"). */
class GlyphTabCompletions(
    private val plugin: EcoPlugin,
    private val text: GlyphText
) : Listener {
    private val sent = ConcurrentHashMap<UUID, List<String>>()

    @EventHandler
    fun onJoin(event: PlayerJoinEvent) {
        send(event.player)
    }

    @EventHandler
    fun onQuit(event: PlayerQuitEvent) {
        sent.remove(event.player.uniqueId)
    }

    fun refresh() {
        for (player in Bukkit.getOnlinePlayers()) {
            plugin.scheduler.onEntity(player).run { send(player) }
        }
    }

    private fun send(player: Player) {
        sent.remove(player.uniqueId)?.let { player.removeCustomChatCompletions(it) }

        if (!text.tabComplete) {
            return
        }

        val completions = text.assignments.values
            .filter { it.glyph.tabComplete && text.hasPermission(player, it.glyph) }
            .flatMap { it.glyph.placeholders }

        if (completions.isNotEmpty()) {
            player.addCustomChatCompletions(completions)
            sent[player.uniqueId] = completions
        }
    }
}
