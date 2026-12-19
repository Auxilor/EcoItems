package wiki.ecohub.ecoitems.pack.service.delivery

import wiki.ecohub.ecoitems.pack.integration.PackSettings
import wiki.ecohub.ecoitems.pack.service.publish.PublishedPack
import java.util.UUID
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import wiki.ecohub.core.plugin.EcoPlugin
import wiki.ecohub.game.entity.runOwned
import wiki.ecohub.ui.text.formatEco

/**
 * Sends the published pack to players.
 */
class PackDelivery(private val plugin: EcoPlugin) {

    @Volatile
    var current: PublishedPack? = null
        private set

    @Volatile
    var settings: PackSettings? = null
        private set

    fun update(pack: PublishedPack?, settings: PackSettings) {
        this.current = pack
        this.settings = settings
    }

    fun clear() {
        this.current = null
    }

    fun send(player: Player) {
        val pack = current ?: return
        val settings = settings ?: return

        @Suppress("DEPRECATION")
        player.setResourcePack(
            PACK_ID,
            pack.url,
            pack.sha1Bytes,
            settings.prompt.formatEco(player),
            settings.required
        )
    }

    fun sendAll() {
        for (player in Bukkit.getOnlinePlayers()) {
            player.runOwned(plugin) { send(player) }
        }
    }

    private companion object {
        // A fixed id means re-sends replace the previous pack on the client
        // instead of stacking a second one.
        val PACK_ID: UUID = UUID.nameUUIDFromBytes("wiki.ecohub.ecoitems:pack".toByteArray())
    }
}
