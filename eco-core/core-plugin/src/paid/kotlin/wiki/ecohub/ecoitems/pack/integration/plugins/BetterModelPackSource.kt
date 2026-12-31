package wiki.ecohub.ecoitems.pack.integration.plugins

import wiki.ecohub.ecoitems.pack.integration.PackSettings
import wiki.ecohub.ecoitems.pack.service.build.PackFiles
import wiki.ecohub.ecoitems.pack.service.build.PluginPack
import java.io.File
import kr.toxicity.model.api.BetterModel
import kr.toxicity.model.api.BetterModelConfig
import kr.toxicity.model.api.BetterModelPlatform
import kr.toxicity.model.api.pack.PackResult
import wiki.ecohub.core.plugin.EcoPlugin

/**
 * BetterModel hands over its built pack when a reload ends, which also covers
 * `pack-type: none`. Before the first reload is seen, the pack is read from
 * its build folder or zip instead.
 */
object BetterModelPackSource : PluginPackSource {
    override val pluginName = "BetterModel"

    @Volatile
    private var lastBuild: Map<String, ByteArray>? = null

    override fun isEnabled(settings: PackSettings) = settings.importBetterModel

    override fun register(plugin: EcoPlugin, onRegenerated: () -> Unit) {
        BetterModel.platform().addReloadEndHandler { result ->
            if (result is BetterModelPlatform.ReloadResult.Success) {
                lastBuild = filesOf(result.packResult())
                onRegenerated()
            }
        }
    }

    override fun read(): PluginPack? {
        val location = buildOutput()

        return PluginPack(pluginName, location, lastBuild ?: location?.let { PackFiles.read(it) } ?: return null)
    }

    private fun buildOutput(): File? {
        val config = BetterModel.config()
        val pluginsFolder = BetterModel.platform().dataFolder().parentFile

        val output = when (config.packType()) {
            BetterModelConfig.PackType.FOLDER -> pluginsFolder.resolve(config.buildFolderLocation())
            BetterModelConfig.PackType.ZIP -> pluginsFolder.resolve("${config.buildFolderLocation()}.zip")
            BetterModelConfig.PackType.NONE -> null
        }

        return output?.takeIf { it.exists() }
    }

    private fun filesOf(pack: PackResult): Map<String, ByteArray> {
        val files = pack.stream().toList().associate { it.path().path() to it.bytes() }

        if ("pack.mcmeta" in files) {
            return files
        }

        return files + ("pack.mcmeta" to pack.meta().toJson().toString().encodeToByteArray())
    }
}
