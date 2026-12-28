package wiki.ecohub.ecoitems.pack.integration

import wiki.ecohub.ecoitems.blocks.service.BlockBacking
import wiki.ecohub.ecoitems.pack.integration.plugins.PluginPacks
import wiki.ecohub.ecoitems.pack.service.PackFeature
import wiki.ecohub.ecoitems.pack.service.PackServices
import wiki.ecohub.ecoitems.pack.service.PackStatus
import wiki.ecohub.ecoitems.pack.service.build.ItemPackAsset
import wiki.ecohub.ecoitems.pack.service.build.PackBuilder
import wiki.ecohub.ecoitems.pack.service.build.PackImports
import wiki.ecohub.ecoitems.pack.service.datapack.EcoItemsDatapack
import wiki.ecohub.ecoitems.pack.service.datapack.LegacyDatapack
import wiki.ecohub.ecoitems.pack.service.delivery.PackDelivery
import wiki.ecohub.ecoitems.pack.service.glyphs.GlyphCodepoints
import wiki.ecohub.ecoitems.pack.service.glyphs.GlyphText
import wiki.ecohub.ecoitems.pack.service.glyphs.PackGlyphRenderer
import wiki.ecohub.ecoitems.pack.service.glyphs.ShiftChars
import wiki.ecohub.ecoitems.pack.service.huds.HudState
import wiki.ecohub.ecoitems.pack.service.huds.HudTicker
import wiki.ecohub.ecoitems.pack.ui.GlyphPicker
import org.bukkit.event.Listener
import org.bukkit.inventory.ItemStack
import wiki.ecohub.core.plugin.startup.Prerequisite
import wiki.ecohub.game.item.withComponents
import wiki.ecohub.modules.datapack.registry.Datapacks
import wiki.ecohub.provider.ExternalPlaceholderService
import wiki.ecohub.ui.placeholder.PlaceholderManager

private const val GUI_GLYPH_SHIFT = -9
private const val GUI_TITLE_SHIFT = -161

/**
 * In `registerDatapack`: Registered on the first reload rather than on enable, so the first build already sees
 * the loaded sounds and paintings instead of writing an empty pack.
 *
 * In `registerDatapack`: Only once the replacement is installed: if the new pack fails validation, the legacy one
 * is the only copy of this content left on disk.
 */
class EcoItemsPackFeature(private val services: PackServices) : PackFeature {
    private val plugin = services.plugin
    private val text = GlyphText()
    private val delivery = PackDelivery(plugin)
    override val hudState = HudState(services.huds)
    private val hudTicker = HudTicker(plugin, services.huds, hudState, services.tickers)
    private val tridents = ThrownTridentModels(plugin, services.items)
    private val pluginPacks = PluginPacks(plugin, ::settings, ::rebuildPack)
    private val tabCompletions = GlyphTabCompletions(plugin, text)
    private val picker = GlyphPicker(plugin, text)
    override val glyphRenderer = PackGlyphRenderer(text, picker)
    private val builder = PackBuilder(services, text)

    private val packYml by lazy { PackYml(plugin) }
    private val publishers = PackPublishers(plugin)
    private var datapackRegistered = false

    override fun listeners(): List<Listener> = listOf(
        PackListener(plugin, delivery),
        hudTicker.QuitListener(),
        BlockSoundsListener(plugin, services.blocks, services.placements, services.blockSounds)
    ) + GlyphListeners.listeners(text, tabCompletions)

    /** Whether the pack system is enabled in pack.yml. */
    fun isPackEnabled(): Boolean = packYml.getBool("enabled")

    override fun packStatus(): PackStatus = when {
        !isPackEnabled() -> PackStatus.DISABLED
        delivery.current != null && settings().run { sendOnJoin || sendOnReload } -> PackStatus.IN_USE
        else -> PackStatus.ENABLED
    }

    private fun settings(): PackSettings = PackSettings(packYml)

    override fun handleEnable() {
        ExternalPlaceholderService.registerProvider(text.GlyphPlaceholderIntegration())
        PlaceholderManager.registerPlaceholder(GlyphPlaceholder(plugin, text))
        PlaceholderManager.registerPlaceholder(ShiftPlaceholder(plugin))
        tridents.register()
        pluginPacks.register()
    }

    override fun handleReload() {
        registerDatapack()

        if (settings().enabled) {
            hudTicker.start()
        }

        rebuildPack()
    }

    private fun rebuildPack() {
        val settings = settings()

        PackDefaults.ensure(plugin, services.jar, settings.defaultAssets)

        if (!settings.enabled) {
            publishers.shutdown()
            delivery.clear()
            text.clear()
            hudTicker.stop()
            services.blockSounds.remapActive = false
            return
        }

        services.paperFlags.recommend()

        val packs = pluginPacks.read(settings)
        val imports = PackImports.load(plugin, packs)

        val glyphs = GlyphCodepoints.assign(plugin, services.glyphs.all(), imports.fontCodepoints)
        text.reload(glyphs, settings)
        tabCompletions.refresh()

        services.blockSounds.remapActive = settings.customBlockSounds &&
            services.blocks.getBlocks().any { it.backing == BlockBacking.NOTEBLOCK }

        val items = services.items.all()
        val stateAssets = items.mapNotNull { it.furniture }.flatMap { furniture ->
            furniture.stateModels.mapNotNull { ItemPackAsset.fromFurnitureState(furniture, it) }
        }
        val assets = items.mapNotNull { ItemPackAsset.fromItem(it) } + stateAssets
        tridents.update(assets)
        val pack = builder.build(settings, assets, glyphs.values, imports)
        pluginPacks.markBuilt(packs)

        val published = publishers.resolve(settings)?.publish(pack)
        delivery.update(published, settings)

        if (published != null && settings.sendOnReload) {
            delivery.sendAll()
        }
    }

    override fun handleDisable() {
        publishers.shutdown()
        hudTicker.stop(shuttingDown = true)
    }

    override fun decorateGuiTitle(title: String, glyphId: String?): String {
        val assigned = glyphId?.let { text.assignments[it] }

        if (glyphId != null && assigned == null) {
            plugin.logger.warning("GUI background glyph '$glyphId' is not loaded; using the plain title")
        }

        return if (assigned == null) {
            title
        } else {
            ShiftChars.shift(GUI_GLYPH_SHIFT) +
                text.legacyChars(assigned, restore = "§r") +
                ShiftChars.shift(GUI_TITLE_SHIFT) +
                title
        }
    }

    override fun decorateGuiItem(item: ItemStack, model: String?): ItemStack {
        val hasItemModel = Prerequisite.hasVersion(major = 1, minor = 21, patch = 2).isMet
        if (model == null || !hasItemModel) return item

        val result = item.withComponents(mapOf("minecraft:item_model" to model))

        for (error in result.errors) {
            plugin.logger.warning("Invalid GUI item model '$model': $error")
        }

        return result.item
    }

    private fun registerDatapack() {
        if (datapackRegistered) return
        datapackRegistered = true

        if (Datapacks.register(
                plugin,
                EcoItemsDatapack(plugin, services.paintings, services.sounds, ::isPackEnabled)
            ).succeeded()) {
            LegacyDatapack.remove(plugin)
        }
    }
}
