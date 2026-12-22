package wiki.ecohub.ecoitems.pack.integration.plugins

import com.ticxo.modelengine.api.events.ModelRegistrationEvent
import com.ticxo.modelengine.api.generator.ModelGenerator
import wiki.ecohub.ecoitems.pack.integration.PackSettings
import wiki.ecohub.ecoitems.pack.service.build.PackFiles
import wiki.ecohub.ecoitems.pack.service.build.PluginPack
import org.bukkit.Bukkit
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import wiki.ecohub.core.plugin.EcoPlugin

/**
 * ModelEngine writes its pack to plugins/ModelEngine/resource pack/ (and a
 * zip beside it) every time it generates models.
 */
object ModelEnginePackSource : PluginPackSource {
    override val pluginName = "ModelEngine"

    override fun isEnabled(settings: PackSettings) = settings.importModelEngine

    override fun register(plugin: EcoPlugin, onRegenerated: () -> Unit) {
        plugin.eventManager.registerListener(GenerationListener(onRegenerated))
    }

    override fun read(): PluginPack? {
        val dataFolder = Bukkit.getPluginManager().getPlugin(pluginName)?.dataFolder

        return listOfNotNull(dataFolder?.resolve("resource pack"), dataFolder?.resolve("resource pack.zip"))
            .firstOrNull { it.exists() }
            ?.let { PluginPack(pluginName, it, PackFiles.read(it)) }
    }

    private class GenerationListener(private val onRegenerated: () -> Unit) : Listener {
        @EventHandler(priority = EventPriority.MONITOR)
        fun onGenerated(event: ModelRegistrationEvent) {
            if (event.phase == ModelGenerator.Phase.FINISHED) {
                onRegenerated()
            }
        }
    }
}
