package wiki.ecohub.ecoitems

import wiki.ecohub.ecoitems.api.EcoItemsApi
import wiki.ecohub.ecoitems.blocks.integration.BlockComponents
import wiki.ecohub.ecoitems.blocks.integration.EcoBlockProvider
import wiki.ecohub.ecoitems.blocks.integration.PickBlockListener
import wiki.ecohub.ecoitems.commands.CommandServices
import wiki.ecohub.ecoitems.commands.ecoItemsCommand
import wiki.ecohub.ecoitems.core.api.EcoItemsServices
import wiki.ecohub.ecoitems.core.config.EcoItemsSettings
import wiki.ecohub.ecoitems.core.content.ContentComponents
import wiki.ecohub.ecoitems.core.error.LoadReport
import wiki.ecohub.ecoitems.core.event.BukkitEventDispatcher
import wiki.ecohub.ecoitems.core.lifecycle.PlayerTickers
import wiki.ecohub.ecoitems.core.placeholders.PlaceholderRegistrar
import wiki.ecohub.ecoitems.core.premium.PremiumFeatures
import wiki.ecohub.ecoitems.core.premium.PremiumNoticeListener
import wiki.ecohub.ecoitems.core.registry.CategoryOptions
import wiki.ecohub.ecoitems.core.registry.ConfigDrivenRegistry
import wiki.ecohub.ecoitems.core.registry.ConfigLoader
import wiki.ecohub.ecoitems.core.world.ChunkSweeps
import wiki.ecohub.ecoitems.core.worldguard.WorldGuardFlags
import wiki.ecohub.ecoitems.furniture.integration.FurnitureComponents
import wiki.ecohub.ecoitems.items.integration.BrokenTridentListener
import wiki.ecohub.ecoitems.items.integration.EcoItemFinder
import wiki.ecohub.ecoitems.items.integration.EcoItemTag
import wiki.ecohub.ecoitems.items.integration.ItemComponents
import wiki.ecohub.ecoitems.items.integration.ItemListener
import wiki.ecohub.ecoitems.items.integration.KeepWhenBrokenListener
import wiki.ecohub.ecoitems.items.service.BrokenItems
import wiki.ecohub.ecoitems.items.service.ItemRepairs
import wiki.ecohub.ecoitems.items.service.ItemUpdater
import wiki.ecohub.ecoitems.items.ui.ItemsDisplay
import wiki.ecohub.ecoitems.items.ui.ItemsMenu
import wiki.ecohub.ecoitems.libreforge.LibreforgeRegistrations
import wiki.ecohub.ecoitems.loots.integration.LootContributor
import wiki.ecohub.ecoitems.loots.integration.LootFishingListener
import wiki.ecohub.ecoitems.materials.integration.MaterialArgParser
import wiki.ecohub.ecoitems.materials.integration.MaterialFinder
import wiki.ecohub.ecoitems.materials.integration.MaterialPlaceholders
import wiki.ecohub.ecoitems.materials.integration.MaterialsListener
import wiki.ecohub.ecoitems.migration.service.Migrations
import wiki.ecohub.ecoitems.pack.service.PackFeature
import wiki.ecohub.ecoitems.pack.service.PackFeatureLoader
import wiki.ecohub.ecoitems.pack.service.PackServices
import wiki.ecohub.ecoitems.pack.service.PackStatus
import wiki.ecohub.ecoitems.paintings.integration.PaintingListener
import wiki.ecohub.ecoitems.rarity.integration.ArgParserRarity
import wiki.ecohub.ecoitems.rarity.integration.RarityLoader
import wiki.ecohub.ecoitems.rarity.service.Rarity
import wiki.ecohub.ecoitems.rarity.service.RarityService
import wiki.ecohub.ecoitems.rarity.ui.RarityDisplay
import org.bukkit.event.Listener
import org.bukkit.inventory.ItemStack
import org.bukkit.plugin.ServicePriority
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
    private val content = ContentComponents(this, premium, report, ::packFeature)

    private val catalog = ItemComponents(this, premium, report, rarities, content.paintings, content.sounds)
    private val items = catalog.items
    private val materials = catalog.materials

    private val blocks = BlockComponents(this, settings, items, sweeps, BukkitEventDispatcher)
    private val broken = BrokenItems(this, items)
    private val furniture = FurnitureComponents(this, items, blocks, tickers, worldGuard)

    private val updater = ItemUpdater(this, settings, items, catalog.materialItems)
    private val loots = content.loots
    private val migrations = Migrations(this)
    private val menu = ItemsMenu(this, items, ::packFeature)

    private val api = EcoItemsServices(rarities, catalog, blocks, furniture, content)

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
                glyphs = content.glyphs,
                huds = content.huds,
                sounds = content.sounds,
                paintings = content.paintings,
                tickers = tickers
            ),
            freeVersion
        ).load()
    }

    /**
     * WorldGuard locks its flag registry once it enables.
     */
    override fun handleLoad() {
        worldGuard.register()
    }

    override fun handleEnable() {
        guardBlocks(stopsPistons = true, onExplosion = blocks.physics::explode) { blocks.blocks.at(it) != null }

        Items.registerArgParser(ArgParserRarity(rarities))
        Items.registerArgParser(MaterialArgParser(items, materials, catalog.materialItems))
        Items.registerTag(EcoItemTag(this, items))

        LibreforgeRegistrations(premium, items, materials, catalog.materialItems).register()
        PlaceholderRegistrar(this).registerAll(listOf(MaterialPlaceholders(materials, freeVersion)))

        registerHolderProvider(EcoItemFinder(items).toHolderProvider())
        registerHolderProvider(MaterialFinder(items, materials, catalog.holders).toHolderProvider())

        Blocks.registerProvider(EcoBlockProvider(blocks.blocks, blocks.registrations))
        LibreforgeDrops.registerContributor(LootContributor(loots))

        migrations.ensureFolders()
        blocks.worldEdit.register()
        pack?.handleEnable()

        server.servicesManager.register(EcoItemsApi::class.java, api, this, ServicePriority.Normal)
    }

    /**
     * Item recipes register here, once every item has loaded, so ingredients naming other items resolve.
     *
     * eco has just cancelled every task; tickers are registered afresh below.
     */
    override fun handleReload() {
        tickers.clear()
        furniture.storage.persistAll()
        rarities.validate()
        catalog.recipes.registerAll(items.all())
        val packStatus = pack?.packStatus() ?: PackStatus.DISABLED
        blocks.reload(packStatus != PackStatus.DISABLED)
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
        content.soundRegistry,
        content.paintingRegistry,
        catalog.materialRegistry,
        catalog.registry,
        catalog.recipeRegistry,
        content.glyphRegistry,
        content.hudRegistry,
        content.lootRegistry,
        content.dialogRegistry
    )

    override fun loadListeners(): List<Listener> = listOf(
        ItemListener(items),
        updater,
        MaterialsListener(this, items, materials, catalog.modularItems, ItemRepairs(items, materials)),
        KeepWhenBrokenListener(broken),
        PaintingListener(content.paintings, items),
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
                materialItems = catalog.materialItems,
                dialogs = content.dialogs,
                furniture = furniture.furniture,
                glyphs = content.glyphs,
                huds = content.huds,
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
        EcoMetricsChart.SingleLine("total_rarities") { rarities.getRarities().size },
        EcoMetricsChart.SingleLine("total_recipes") { catalog.standaloneRecipes.size },
        EcoMetricsChart.SimplePie("rarity_enabled") { if (settings.rarityEnabled) "enabled" else "disabled" },
        EcoMetricsChart.SimplePie("discover_recipes") { if (settings.discoverRecipes) "enabled" else "disabled" },
        EcoMetricsChart.SimplePie("plugin_version") { if (freeVersion) "Free" else "Premium" },
        EcoMetricsChart.SimplePie("resource_pack") {
            when (pack?.packStatus() ?: PackStatus.DISABLED) {
                PackStatus.IN_USE -> "In Use"
                PackStatus.ENABLED -> "Enabled"
                PackStatus.DISABLED -> "Disabled"
            }
        }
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
}
