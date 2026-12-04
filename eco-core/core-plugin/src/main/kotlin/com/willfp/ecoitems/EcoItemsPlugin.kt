package com.willfp.ecoitems

import com.willfp.ecoitems.api.EcoItemsApi
import com.willfp.ecoitems.api.item.EcoItemsManager
import com.willfp.ecoitems.api.loot.LootManager
import com.willfp.ecoitems.blocks.integration.BlockComponents
import com.willfp.ecoitems.blocks.integration.EcoBlockProvider
import com.willfp.ecoitems.blocks.integration.PickBlockListener
import com.willfp.ecoitems.commands.CommandServices
import com.willfp.ecoitems.commands.ecoItemsCommand
import com.willfp.ecoitems.core.config.EcoItemsSettings
import com.willfp.ecoitems.core.error.LoadReport
import com.willfp.ecoitems.core.event.BukkitEventDispatcher
import com.willfp.ecoitems.core.lifecycle.PlayerTickers
import com.willfp.ecoitems.core.placeholders.PlaceholderRegistrar
import com.willfp.ecoitems.core.premium.PremiumFeatures
import com.willfp.ecoitems.core.premium.PremiumNoticeListener
import com.willfp.ecoitems.core.registry.CategoryOptions
import com.willfp.ecoitems.core.registry.ConfigDrivenRegistry
import com.willfp.ecoitems.core.registry.ConfigLoader
import com.willfp.ecoitems.core.world.ChunkSweeps
import com.willfp.ecoitems.core.worldguard.WorldGuardFlags
import com.willfp.ecoitems.dialogs.integration.EcoDialogLoader
import com.willfp.ecoitems.dialogs.service.DialogService
import com.willfp.ecoitems.furniture.integration.FurnitureComponents
import com.willfp.ecoitems.glyphs.integration.GlyphLoader
import com.willfp.ecoitems.glyphs.service.GlyphService
import com.willfp.ecoitems.huds.integration.HudLoader
import com.willfp.ecoitems.huds.service.HudService
import com.willfp.ecoitems.items.integration.BrokenTridentListener
import com.willfp.ecoitems.items.integration.EcoItemFinder
import com.willfp.ecoitems.items.integration.EcoItemTag
import com.willfp.ecoitems.items.integration.ItemComponents
import com.willfp.ecoitems.items.integration.ItemListener
import com.willfp.ecoitems.items.integration.KeepWhenBrokenListener
import com.willfp.ecoitems.items.service.BrokenItems
import com.willfp.ecoitems.items.service.ItemRepairs
import com.willfp.ecoitems.items.service.ItemUpdater
import com.willfp.ecoitems.items.ui.ItemsDisplay
import com.willfp.ecoitems.items.ui.ItemsMenu
import com.willfp.ecoitems.libreforge.LibreforgeRegistrations
import com.willfp.ecoitems.loots.integration.LootContributor
import com.willfp.ecoitems.loots.integration.LootFishingListener
import com.willfp.ecoitems.loots.integration.LootLoader
import com.willfp.ecoitems.loots.service.LootService
import com.willfp.ecoitems.materials.integration.MaterialArgParser
import com.willfp.ecoitems.materials.integration.MaterialFinder
import com.willfp.ecoitems.materials.integration.MaterialPlaceholders
import com.willfp.ecoitems.materials.integration.MaterialsListener
import com.willfp.ecoitems.migration.service.Migrations
import com.willfp.ecoitems.pack.service.PackFeature
import com.willfp.ecoitems.pack.service.PackFeatureLoader
import com.willfp.ecoitems.pack.service.PackServices
import com.willfp.ecoitems.paintings.integration.PaintingListener
import com.willfp.ecoitems.paintings.integration.PaintingLoader
import com.willfp.ecoitems.paintings.service.PaintingService
import com.willfp.ecoitems.rarity.integration.ArgParserRarity
import com.willfp.ecoitems.rarity.integration.RarityLoader
import com.willfp.ecoitems.rarity.service.Rarity
import com.willfp.ecoitems.rarity.service.RarityService
import com.willfp.ecoitems.rarity.ui.RarityDisplay
import com.willfp.ecoitems.sounds.integration.SoundLoader
import com.willfp.ecoitems.sounds.service.SoundService
import org.bukkit.event.Listener
import org.bukkit.inventory.ItemStack
import org.bukkit.plugin.ServicePriority
import wiki.ecohub.config.category.FoundConfig
import wiki.ecohub.config.category.NativeConfigCategory
import wiki.ecohub.core.command.EcoCommand
import wiki.ecohub.core.plugin.EcoPlugin
import wiki.ecohub.game.block.Blocks
import wiki.ecohub.game.block.guard.guardBlocks
import wiki.ecohub.game.drop.LibreforgeDrops
import wiki.ecohub.game.item.Items
import wiki.ecohub.provider.metrics.EcoMetricsChart
import wiki.ecohub.rules.holder.registerHolderProvider
import wiki.ecohub.ui.display.DisplayModule

/** Composition root: wiring only. */
class EcoItemsPlugin : EcoPlugin() {
    private val report = LoadReport().apply { quiet = true }
    private val freeVersion = BuildConfig.FREE_VERSION
    private val settings = EcoItemsSettings(this)
    private val premium = PremiumFeatures(this, freeVersion)
    private val tickers = PlayerTickers(this)
    private val sweeps = ChunkSweeps(this)
    private val worldGuard = WorldGuardFlags(this)

    private val rarityRegistry: ConfigDrivenRegistry<Rarity> = registry(
        id = "rarity",
        directory = "rarities",
        loader = RarityLoader(this, ::rarityService),
        options = CategoryOptions(onBeforeReload = ::invalidateRarities)
    )
    private val rarities: RarityService = RarityService(this, settings, rarityRegistry, ::configuredRarity)
    private val soundRegistry = registry(id = "sound", directory = "sounds", loader = SoundLoader(this, premium))
    private val sounds = SoundService(soundRegistry)
    private val paintingRegistry =
        registry(id = "painting", directory = "paintings", loader = PaintingLoader(this, premium))
    private val paintings = PaintingService(paintingRegistry)

    private val catalog = ItemComponents(this, premium, report, rarities, paintings, sounds)
    private val items = catalog.items
    private val materials = catalog.materials

    private val glyphRegistry = registry(
        id = "glyph",
        directory = "glyphs",
        loader = GlyphLoader(this, premium),
        options = CategoryOptions(onBeforeReload = ::copyItemsGuiGlyph)
    )
    private val glyphs = GlyphService(glyphRegistry)
    private val hudRegistry = registry(id = "hud", directory = "huds", loader = HudLoader(this, premium))
    private val huds = HudService(hudRegistry)
    private val lootRegistry = registry(id = "loot", directory = "loots", loader = LootLoader(this))
    private val dialogRegistry = registry(id = "dialog", directory = "dialogs", loader = EcoDialogLoader(this))

    private val blocks = BlockComponents(this, settings, items, sweeps, BukkitEventDispatcher)
    private val broken = BrokenItems(this, items)
    private val furniture = FurnitureComponents(this, items, blocks, tickers, worldGuard)

    private val updater = ItemUpdater(this, settings, items, materials)
    private val loots = LootService(lootRegistry)
    private val migrations = Migrations(this)
    private val menu = ItemsMenu(this, items, ::packFeature)

    private val api = object : EcoItemsApi {
        override val items: EcoItemsManager = this@EcoItemsPlugin.items
        override val loot: LootManager = loots
    }

    private val pack: PackFeature? by lazy {
        PackFeatureLoader(
            PackServices(
                plugin = this,
                jar = file,
                items = items,
                materials = materials,
                modularItems = catalog.modularItems,
                blocks = blocks.blocks,
                placements = blocks.placements,
                blockSounds = blocks.sounds,
                paperFlags = blocks.paperFlags,
                glyphs = glyphs,
                huds = huds,
                sounds = sounds,
                paintings = paintings,
                tickers = tickers
            ),
            freeVersion
        ).load()
    }

    override fun handleLoad() {
        // WorldGuard locks its flag registry once it enables.
        worldGuard.register()
    }

    override fun handleEnable() {
        guardBlocks(stopsPistons = true, onExplosion = blocks.physics::explode) { blocks.blocks.at(it) != null }

        Items.registerArgParser(ArgParserRarity(rarities))
        Items.registerArgParser(MaterialArgParser(items, materials))
        Items.registerTag(EcoItemTag(this, items))

        LibreforgeRegistrations(premium, items, materials).register()
        PlaceholderRegistrar(this).registerAll(listOf(MaterialPlaceholders(materials, freeVersion)))

        registerHolderProvider(EcoItemFinder(items).toHolderProvider())
        registerHolderProvider(MaterialFinder(items, materials, catalog.holders).toHolderProvider())

        Blocks.registerProvider(EcoBlockProvider(blocks.blocks))
        LibreforgeDrops.registerContributor(LootContributor(loots))

        migrations.ensureFolders()
        blocks.worldEdit.register()
        pack?.handleEnable()

        server.servicesManager.register(EcoItemsApi::class.java, api, this, ServicePriority.Normal)
    }

    /** Item recipes register here, once every item has loaded, so ingredients naming other items resolve. */
    override fun handleReload() {
        // eco has just cancelled every task; tickers are registered afresh below.
        tickers.clear()
        furniture.storage.persistAll()
        rarities.validate()
        catalog.recipes.registerAll(items.all())
        blocks.blocks.reload(pack?.isPackEnabled() == true)
        pack?.handleReload()
        menu.reload()
        updater.updateOnlinePlayers()
        blocks.crops.start()
        blocks.saplings.start()
        furniture.vehicles.start()
        premium.publish()

        if (!report.quiet) {
            logger.info(report.summary())
        }
        report.reset()
    }

    override fun handleAfterLoad() {
        report.quiet = false
    }

    override fun handleDisable() {
        furniture.storage.persistAll(shuttingDown = true)
        pack?.handleDisable()
    }

    // Sounds and paintings load before items so component warnings can
    // recognise references to entries pending datapack registration.
    override fun loadConfigCategories(): List<NativeConfigCategory> = listOf(
        rarityRegistry,
        soundRegistry,
        paintingRegistry,
        catalog.materialRegistry,
        catalog.registry,
        catalog.recipeRegistry,
        glyphRegistry,
        hudRegistry,
        lootRegistry,
        dialogRegistry
    )

    override fun loadListeners(): List<Listener> = listOf(
        ItemListener(items),
        updater,
        MaterialsListener(this, items, materials, catalog.modularItems, ItemRepairs(items, materials)),
        KeepWhenBrokenListener(broken),
        PaintingListener(paintings, items),
        LootFishingListener(loots),
        catalog.permissions,
        tickers,
        sweeps,
        PremiumNoticeListener(premium)
    ) + blocks.listeners(broken, worldGuard) + furniture.listeners() + listOfNotNull(
        PickBlockListener.createIfSupported(blocks.blocks, items, furniture.furniture),
        BrokenTridentListener.createIfSupported(broken)
    ) + pack?.listeners().orEmpty()

    override fun loadPluginCommands(): List<EcoCommand> = listOf(
        ecoItemsCommand(
            CommandServices(
                items = items,
                materials = materials,
                dialogs = DialogService(dialogRegistry),
                furniture = furniture.furniture,
                glyphs = glyphs,
                huds = huds,
                itemsMenu = menu,
                premium = premium,
                migrations = migrations,
                pack = ::packFeature
            )
        )
    )

    override fun loadDisplayModules(): List<DisplayModule> = listOf(
        ItemsDisplay(this, items),
        RarityDisplay(this, settings, rarities)
    )

    override fun getCustomCharts() = listOf(
        EcoMetricsChart.SingleLine("total_items") { items.all().size },
        EcoMetricsChart.SingleLine("total_rarities") { rarities.all().size },
        EcoMetricsChart.SingleLine("total_recipes") { catalog.standaloneRecipes.size },
        EcoMetricsChart.SimplePie("rarity_enabled") { if (settings.rarityEnabled) "enabled" else "disabled" },
        EcoMetricsChart.SimplePie("discover_recipes") { if (settings.discoverRecipes) "enabled" else "disabled" },
        EcoMetricsChart.SimplePie("plugin_version") { if (freeVersion) "Free" else "Premium" }
    )

    private fun <T : Any> registry(
        id: String,
        directory: String,
        loader: ConfigLoader<T>,
        options: CategoryOptions = CategoryOptions()
    ): ConfigDrivenRegistry<T> = ConfigDrivenRegistry(id, directory, directory, loader, report, options)

    private fun rarityService(): RarityService = rarities

    private fun invalidateRarities() {
        rarities.invalidate()
    }

    private fun configuredRarity(item: ItemStack): Rarity? = catalog.items.itemOf(item)?.rarity

    private fun packFeature(): PackFeature? = pack

    private fun copyItemsGuiGlyph() {
        FoundConfig(name = "items_gui", directory = "glyphs", plugin = this).copy()
    }
}
