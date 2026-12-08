package com.willfp.ecoitems.pack.plugins

import com.ticxo.modelengine.api.events.ModelRegistrationEvent
import com.ticxo.modelengine.api.generator.ModelGenerator
import com.willfp.ecoitems.EcoItemsPlugin
import com.willfp.ecoitems.pack.PackFiles
import com.willfp.ecoitems.pack.PackSettings
import org.bukkit.Bukkit
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener

/**
 * ModelEngine writes its pack to plugins/ModelEngine/resource pack/ (and a
 * zip beside it) every time it generates models.
 */
object ModelEnginePackSource : PluginPackSource {
    override val pluginName = "ModelEngine"

    override fun isEnabled(settings: PackSettings) = settings.importModelEngine

    override fun register(plugin: EcoItemsPlugin) {
        plugin.eventManager.registerListener(GenerationListener(plugin))
    }

    override fun read(): PluginPack? {
        val dataFolder = Bukkit.getPluginManager().getPlugin(pluginName)?.dataFolder

        return listOfNotNull(dataFolder?.resolve("resource pack"), dataFolder?.resolve("resource pack.zip"))
            .firstOrNull { it.exists() }
            ?.let { PluginPack(pluginName, it, PackFiles.read(it)) }
    }

    private class GenerationListener(private val plugin: EcoItemsPlugin) : Listener {
        @EventHandler(priority = EventPriority.MONITOR)
        fun onGenerated(event: ModelRegistrationEvent) {
            if (event.phase == ModelGenerator.Phase.FINISHED) {
                PluginPacks.requestRebuild(plugin, ModelEnginePackSource)
            }
        }
    }
}
