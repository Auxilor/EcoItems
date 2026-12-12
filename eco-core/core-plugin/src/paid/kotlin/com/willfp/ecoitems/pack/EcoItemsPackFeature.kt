package com.willfp.ecoitems.pack

import com.willfp.eco.core.datapack.Datapacks
import com.willfp.eco.core.integrations.placeholder.PlaceholderManager
import com.willfp.eco.core.items.Items
import com.willfp.ecoitems.EcoItemsPlugin
import com.willfp.ecoitems.blocks.BlockBacking
import com.willfp.ecoitems.blocks.BlockSoundState
import com.willfp.ecoitems.blocks.EcoBlocks
import com.willfp.ecoitems.glyphs.Glyphs
import com.willfp.ecoitems.huds.Huds
import com.willfp.ecoitems.items.EcoItems
import com.willfp.ecoitems.pack.blocks.BlockSoundsListener
import com.willfp.ecoitems.pack.delivery.PackDelivery
import com.willfp.ecoitems.pack.delivery.PackListener
import com.willfp.ecoitems.pack.glyphs.GlyphCodepoints
import com.willfp.ecoitems.pack.glyphs.GlyphListeners
import com.willfp.ecoitems.pack.glyphs.GlyphPicker
import com.willfp.ecoitems.pack.glyphs.GlyphPlaceholder
import com.willfp.ecoitems.pack.glyphs.GlyphTabCompletions
import com.willfp.ecoitems.pack.glyphs.GlyphText
import com.willfp.ecoitems.pack.glyphs.ShiftChars
import com.willfp.ecoitems.pack.glyphs.ShiftPlaceholder
import com.willfp.ecoitems.pack.huds.HudState
import com.willfp.ecoitems.pack.huds.HudTicker
import com.willfp.ecoitems.pack.plugins.PluginPacks
import com.willfp.ecoitems.pack.publisher.ExternalPublisher
import com.willfp.ecoitems.pack.publisher.HostedPublisher
import com.willfp.ecoitems.pack.publisher.PackPublisher
import com.willfp.ecoitems.pack.publisher.S3Publisher
import com.willfp.ecoitems.pack.publisher.SelfHostedPublisher
import com.willfp.ecoitems.sounds.Sounds
import org.bukkit.entity.Player
import org.bukkit.event.Listener
import org.bukkit.inventory.ItemStack

object EcoItemsPackFeature : PackFeature {
    private var packYml: PackYml? = null
    private var publisher: PackPublisher? = null
    private var datapackRegistered = false

    override fun listeners(plugin: EcoItemsPlugin): List<Listener> =
        listOf(PackListener, HudTicker.QuitListener, BlockSoundsListener) + GlyphListeners.listeners()

    fun isPackEnabled(plugin: EcoItemsPlugin): Boolean = packYml(plugin).getBool("enabled")

    fun settings(plugin: EcoItemsPlugin) = PackSettings(packYml(plugin))

    private fun packYml(plugin: EcoItemsPlugin) = packYml ?: PackYml(plugin).also { packYml = it }

    override fun packStatus(plugin: EcoItemsPlugin): PackStatus = when {
        !isPackEnabled(plugin) -> PackStatus.DISABLED
        PackDelivery.current != null && isPackSent(plugin) -> PackStatus.IN_USE
        else -> PackStatus.ENABLED
    }

    private fun isPackSent(plugin: EcoItemsPlugin): Boolean =
        settings(plugin).run { sendOnJoin || sendOnReload }

    override fun handleEnable(plugin: EcoItemsPlugin) {
        PlaceholderManager.addIntegration(GlyphText.GlyphPlaceholderIntegration)
        PlaceholderManager.registerPlaceholder(GlyphPlaceholder)
        PlaceholderManager.registerPlaceholder(ShiftPlaceholder)
        ThrownTridentModels.register(plugin)
        PluginPacks.register(plugin)
    }

    override fun handleReload(plugin: EcoItemsPlugin) {
        registerDatapack(plugin)

        if (settings(plugin).enabled) {
            HudTicker.start(plugin)
        }

        rebuildPack(plugin)
    }

    /** Rebuilds and delivers the pack, without reloading anything else. */
    fun rebuildPack(plugin: EcoItemsPlugin) {
        val settings = settings(plugin)

        PackDefaults.ensure(plugin, settings.defaultAssets)

        if (!settings.enabled) {
            shutdownPublisher()
            PackDelivery.clear()
            GlyphText.clear()
            HudTicker.stop(plugin)
            BlockSoundState.remapActive = false
            return
        }

        EcoBlocks.recommendPaperFlags(plugin)

        val pluginPacks = PluginPacks.read(plugin, settings)
        val imports = PackImports.load(plugin, pluginPacks)

        val glyphs = GlyphCodepoints.assign(plugin, Glyphs.values(), imports.fontCodepoints)
        GlyphText.reload(glyphs, settings)
        GlyphTabCompletions.refresh(plugin)

        BlockSoundState.remapActive = settings.customBlockSounds &&
            EcoBlocks.values().any { it.backing == BlockBacking.NOTEBLOCK }

        val stateAssets = EcoItems.values().mapNotNull { it.furniture }.flatMap { furniture ->
            furniture.stateModels.mapNotNull { ItemPackAsset.fromFurnitureState(furniture, it) }
        }
        val assets = EcoItems.values().mapNotNull { ItemPackAsset.fromItem(it) } + stateAssets
        ThrownTridentModels.update(assets)
        val pack = PackBuilder.build(plugin, settings, assets, glyphs.values, Sounds.values(), Huds.values(), imports)
        PluginPacks.markBuilt(pluginPacks)

        val published = resolvePublisher(plugin, settings)?.publish(pack)
        PackDelivery.update(published, settings)

        if (published != null && settings.sendOnReload) {
            PackDelivery.sendAll()
        }
    }

    override fun handleDisable(plugin: EcoItemsPlugin) {
        shutdownPublisher()
        HudTicker.stop(plugin, shuttingDown = true)
    }

    override fun toggleHud(player: Player, id: String): Boolean? {
        return HudState.toggle(player, id)
    }

    override fun glyphChars(id: String): String? {
        val assigned = GlyphText.assignments[id] ?: return null
        return GlyphText.rawChars(assigned)
    }

    override fun openGlyphPicker(player: Player): Boolean {
        return GlyphPicker.open(player)
    }

    override fun decorateGuiTitle(plugin: EcoItemsPlugin, title: String, glyphId: String?): String {
        if (glyphId == null) return title

        val assigned = GlyphText.assignments[glyphId]
        if (assigned == null) {
            plugin.logger.warning("GUI background glyph '$glyphId' is not loaded; using the plain title")
            return title
        }

        return ShiftChars.shift(-9) +
            GlyphText.legacyChars(assigned, restore = "§r") +
            ShiftChars.shift(-161) +
            title
    }

    override fun decorateGuiItem(
        plugin: EcoItemsPlugin,
        item: ItemStack,
        model: String?
    ): ItemStack {
        if (model == null) return item

        val result = Items.withComponents(item, mapOf("minecraft:item_model" to model))

        for (error in result.errors) {
            plugin.logger.warning("Invalid GUI item model '$model': $error")
        }

        return result.item
    }

    private fun resolvePublisher(plugin: EcoItemsPlugin, settings: PackSettings): PackPublisher? {
        // The self-hosted server is reused across reloads (unless rebound) so
        // in-flight downloads survive; everything else is stateless.
        val current = publisher
        if (current is SelfHostedPublisher &&
            settings.mode == DeliveryMode.SELF_HOSTED &&
            current.bind == settings.selfHostedBind &&
            current.port == settings.selfHostedPort &&
            current.publicUrl == settings.selfHostedPublicUrl
        ) {
            return current
        }

        shutdownPublisher()

        val created = when (settings.mode) {
            DeliveryMode.HOSTED -> HostedPublisher(plugin, settings.hostedUrl)
            DeliveryMode.SELF_HOSTED -> SelfHostedPublisher(
                plugin,
                settings.selfHostedBind,
                settings.selfHostedPort,
                settings.selfHostedPublicUrl
            )
            DeliveryMode.EXTERNAL -> ExternalPublisher(plugin, settings.externalDirectory, settings.externalUrl)
            DeliveryMode.S3 -> S3Publisher(
                plugin,
                settings.s3Endpoint,
                settings.s3Region,
                settings.s3Bucket,
                settings.s3AccessKey,
                settings.s3SecretKey,
                settings.s3PublicUrl,
                settings.s3PublicRead,
                settings.s3PathStyle
            )
            DeliveryMode.NONE -> null
        }

        publisher = created
        return created
    }

    /**
     * Registered on the first reload rather than on enable, so the first build already sees
     * the loaded sounds and paintings instead of writing an empty pack.
     */
    private fun registerDatapack(plugin: EcoItemsPlugin) {
        if (datapackRegistered) return
        datapackRegistered = true

        // Only once the replacement is installed: if the new pack fails validation, the legacy one
        // is the only copy of this content left on disk.
        if (Datapacks.register(plugin, EcoItemsDatapack(plugin)).succeeded()) {
            LegacyDatapack.remove(plugin)
        }
    }

    private fun shutdownPublisher() {
        publisher?.shutdown()
        publisher = null
    }
}
