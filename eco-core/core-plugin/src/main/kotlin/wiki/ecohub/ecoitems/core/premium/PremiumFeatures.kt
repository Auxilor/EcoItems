package wiki.ecohub.ecoitems.core.premium

import org.bukkit.command.CommandSender
import org.bukkit.entity.Player
import wiki.ecohub.core.plugin.EcoPlugin
import java.util.concurrent.ConcurrentHashMap

/**
 * Collects the premium features a free server has configured during a reload, then reports them
 * once: a grouped list in the console when it changes, and a short notice to admins in game.
 */
class PremiumFeatures(
    private val plugin: EcoPlugin,
    /** True on the free build, where every premium feature is locked. */
    val freeVersion: Boolean
) {
    private val pending = ConcurrentHashMap<PremiumFeature, MutableSet<String>>()

    @Volatile
    private var configured: Map<PremiumFeature, Set<String>> = emptyMap()

    /** On the free version, records that [id] uses [feature] so the next [publish] lists it. */
    fun report(feature: PremiumFeature, id: String) {
        if (freeVersion) {
            pending.computeIfAbsent(feature) { ConcurrentHashMap.newKeySet() }.add(id)
        }
    }

    /** True on the free version, after reporting that [id] uses [feature]. */
    fun isLocked(feature: PremiumFeature, id: String): Boolean {
        report(feature, id)
        return freeVersion
    }

    /** Ends a reload: logs what was recorded since the last one, unless it is the same list as before. */
    fun publish() {
        val previous = configured
        configured = pending.toSortedMap().mapValues { (_, ids) -> ids.sorted().toSet() }
        pending.clear()

        if (configured != previous) {
            logList()
        }
    }

    /** Tells [sender] which premium features are configured but turned off, if any. */
    fun notify(sender: CommandSender) {
        if (configured.isEmpty() || !sender.hasPermission(NOTICE_PERMISSION)) {
            return
        }
        if (sender !is Player) {
            logList()
            return
        }
        sender.sendMessage(
            plugin.langYml.getMessage("premium-features-disabled")
                .replace(oldValue = "%features%", newValue = configured.keys.joinToString { it.displayName })
        )
    }

    private fun logList() {
        if (configured.isEmpty()) {
            return
        }
        plugin.logger.warning("These configured features need the paid version of EcoItems and are turned off:")
        for ((feature, ids) in configured) {
            val shown = ids.take(SHOWN_IDS).joinToString()
            val more = if (ids.size > SHOWN_IDS) " and ${ids.size - SHOWN_IDS} more" else ""
            plugin.logger.warning("- ${feature.displayName} (${ids.size}): $shown$more")
        }
        plugin.logger.warning("Purchase the full version of EcoItems to use them!")
    }

    companion object {
        const val FREE_LIMIT = 10

        private const val NOTICE_PERMISSION = "ecoitems.premiumnotice"

        private const val SHOWN_IDS = 10
    }
}
