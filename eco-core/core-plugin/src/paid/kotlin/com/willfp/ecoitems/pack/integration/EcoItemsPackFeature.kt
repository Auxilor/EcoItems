package com.willfp.ecoitems.pack.integration

import com.willfp.ecoitems.blocks.service.BlockBacking
import com.willfp.ecoitems.pack.service.PackFeature
import com.willfp.ecoitems.pack.service.PackServices
import com.willfp.ecoitems.pack.service.build.ItemPackAsset
import com.willfp.ecoitems.pack.service.build.PackBuilder
import com.willfp.ecoitems.pack.service.build.PackImports
import com.willfp.ecoitems.pack.service.datapack.EcoItemsDatapack
import com.willfp.ecoitems.pack.service.datapack.LegacyDatapack
import com.willfp.ecoitems.pack.service.delivery.PackDelivery
import com.willfp.ecoitems.pack.service.glyphs.GlyphCodepoints
import com.willfp.ecoitems.pack.service.glyphs.GlyphText
import com.willfp.ecoitems.pack.service.glyphs.ShiftChars
import com.willfp.ecoitems.pack.service.huds.HudState
import com.willfp.ecoitems.pack.service.huds.HudTicker
import com.willfp.ecoitems.pack.service.publish.ExternalPublisher
import com.willfp.ecoitems.pack.service.publish.HostedPublisher
import com.willfp.ecoitems.pack.service.publish.PackPublisher
import com.willfp.ecoitems.pack.service.publish.S3Publisher
import com.willfp.ecoitems.pack.service.publish.SelfHostedPublisher
import com.willfp.ecoitems.pack.ui.GlyphPicker
import org.bukkit.entity.Player
import org.bukkit.event.Listener
import org.bukkit.inventory.ItemStack
import wiki.ecohub.game.item.withComponents
import wiki.ecohub.modules.datapack.Datapacks
import wiki.ecohub.provider.ExternalPlaceholderService
import wiki.ecohub.ui.placeholder.PlaceholderManager

class EcoItemsPackFeature(private val services: PackServices) : PackFeature {
    private val plugin = services.plugin
    private val text = GlyphText()
    private val delivery = PackDelivery(plugin)
    private val hudState = HudState(services.huds)
    private val hudTicker = HudTicker(plugin, services.huds, hudState, services.tickers)
    private val tridents = TridentListener(plugin, services.items)
    private val tabCompletions = GlyphTabCompletions(plugin, text)
    private val picker = GlyphPicker(plugin, text)
    private val builder = PackBuilder(services, text)

    private var packYml: PackYml? = null
    private var publisher: PackPublisher? = null
    private var datapackRegistered = false

    override fun listeners(): List<Listener> = listOf(
        PackListener(plugin, delivery),
        hudTicker.QuitListener(),
        tridents,
        BlockSoundsListener(plugin, services.blocks, services.placements, services.blockSounds)
    ) + GlyphListeners.listeners(text, tabCompletions)

    override fun isPackEnabled(): Boolean = packYml().getBool("enabled")

    override fun handleEnable() {
        ExternalPlaceholderService.registerProvider(text.GlyphPlaceholderIntegration())
        PlaceholderManager.registerPlaceholder(GlyphPlaceholder(plugin, text))
        PlaceholderManager.registerPlaceholder(ShiftPlaceholder(plugin))
    }

    override fun handleReload() {
        registerDatapack()

        val settings = PackSettings(packYml())

        PackDefaults.ensure(plugin, services.jar, settings.defaultAssets)

        if (!settings.enabled) {
            shutdownPublisher()
            delivery.clear()
            text.clear()
            hudTicker.stop()
            services.blockSounds.remapActive = false
            return
        }

        hudTicker.start()

        services.paperFlags.recommend()

        val imports = PackImports.load(plugin)

        val glyphs = GlyphCodepoints.assign(plugin, services.glyphs.all(), imports.fontCodepoints)
        text.reload(glyphs, settings)
        tabCompletions.refresh()

        services.blockSounds.remapActive = settings.customBlockSounds &&
            services.blocks.all().any { it.backing == BlockBacking.NOTEBLOCK }

        val items = services.items.all()
        val stateAssets = items.mapNotNull { it.furniture }.flatMap { furniture ->
            furniture.stateModels.mapNotNull { ItemPackAsset.fromFurnitureState(furniture, it) }
        }
        val assets = items.mapNotNull { ItemPackAsset.fromItem(it) } + stateAssets
        tridents.update(assets)
        val pack = builder.build(settings, assets, glyphs.values, imports)

        val published = resolvePublisher(settings)?.publish(pack)
        delivery.update(published, settings)

        if (published != null && settings.sendOnReload) {
            delivery.sendAll()
        }
    }

    override fun handleDisable() {
        shutdownPublisher()
        hudTicker.stop(shuttingDown = true)
    }

    override fun toggleHud(player: Player, id: String): Boolean? = hudState.toggle(player, id)

    override fun glyphChars(id: String): String? {
        val assigned = text.assignments[id] ?: return null
        return text.rawChars(assigned)
    }

    override fun openGlyphPicker(player: Player): Boolean = picker.open(player)

    override fun decorateGuiTitle(title: String, glyphId: String?): String {
        if (glyphId == null) return title

        val assigned = text.assignments[glyphId]
        if (assigned == null) {
            plugin.logger.warning("GUI background glyph '$glyphId' is not loaded; using the plain title")
            return title
        }

        return ShiftChars.shift(-9) +
            text.legacyChars(assigned, restore = "§r") +
            ShiftChars.shift(-161) +
            title
    }

    override fun decorateGuiItem(item: ItemStack, model: String?): ItemStack {
        if (model == null) return item

        val result = item.withComponents(mapOf("minecraft:item_model" to model))

        for (error in result.errors) {
            plugin.logger.warning("Invalid GUI item model '$model': $error")
        }

        return result.item
    }

    private fun resolvePublisher(settings: PackSettings): PackPublisher? {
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

    private fun packYml(): PackYml = packYml ?: PackYml(plugin).also { packYml = it }

    /**
     * Registered on the first reload rather than on enable, so the first build already sees
     * the loaded sounds and paintings instead of writing an empty pack.
     */
    private fun registerDatapack() {
        if (datapackRegistered) return
        datapackRegistered = true

        // Only once the replacement is installed: if the new pack fails validation, the legacy one
        // is the only copy of this content left on disk.
        if (Datapacks.register(
                plugin,
                EcoItemsDatapack(plugin, services.paintings, services.sounds, ::isPackEnabled)
            ).succeeded()) {
            LegacyDatapack.remove(plugin)
        }
    }

    private fun shutdownPublisher() {
        publisher?.shutdown()
        publisher = null
    }
}
