package com.willfp.ecoitems

import com.willfp.ecoitems.blocks.BlockBreakSpeed
import com.willfp.ecoitems.blocks.BlockListener
import com.willfp.ecoitems.blocks.BlockPhysicsListener
import com.willfp.ecoitems.blocks.EcoBlocks
import com.willfp.ecoitems.blocks.PaperBlockListener
import com.willfp.ecoitems.blocks.SaplingGrowth
import com.willfp.ecoitems.commands.ecoItemsCommand
import com.willfp.ecoitems.crops.CropListener
import com.willfp.ecoitems.crops.CropTracker
import com.willfp.ecoitems.dialogs.Dialogs
import com.willfp.ecoitems.display.ItemsDisplay
import com.willfp.ecoitems.display.RarityDisplay
import com.willfp.ecoitems.furniture.FurnitureListener
import com.willfp.ecoitems.furniture.FurnitureStorageManager
import com.willfp.ecoitems.furniture.VehicleTicker
import com.willfp.ecoitems.glyphs.Glyphs
import com.willfp.ecoitems.huds.Huds
import com.willfp.ecoitems.items.BrokenTridentListener
import com.willfp.ecoitems.items.EcoItemFinder
import com.willfp.ecoitems.items.EcoItemTag
import com.willfp.ecoitems.items.EcoItems
import com.willfp.ecoitems.items.EcoItemsRecipes
import com.willfp.ecoitems.items.ItemListener
import com.willfp.ecoitems.items.ItemUpdater
import com.willfp.ecoitems.items.ItemsGUI
import com.willfp.ecoitems.items.KeepWhenBrokenListener
import com.willfp.ecoitems.items.WorkstationRecipePermissions
import com.willfp.ecoitems.libreforge.ConditionHasEcoItem
import com.willfp.ecoitems.libreforge.EffectRaiseMiningTier
import com.willfp.ecoitems.loots.LootContributor
import com.willfp.ecoitems.loots.LootFishingListener
import com.willfp.ecoitems.loots.Loots
import com.willfp.ecoitems.materials.MaterialArgParser
import com.willfp.ecoitems.materials.MaterialCountPlaceholder
import com.willfp.ecoitems.materials.MaterialFinder
import com.willfp.ecoitems.materials.Materials
import com.willfp.ecoitems.materials.MaterialsListener
import com.willfp.ecoitems.migration.Migrations
import com.willfp.ecoitems.pack.PackFeatures
import com.willfp.ecoitems.paintings.PaintingListener
import com.willfp.ecoitems.paintings.Paintings
import com.willfp.ecoitems.premium.PremiumFeatures
import com.willfp.ecoitems.rarity.ArgParserRarity
import com.willfp.ecoitems.rarity.Rarities
import com.willfp.ecoitems.sounds.Sounds
import com.willfp.ecoitems.util.ChunkSweeps
import com.willfp.ecoitems.util.PickBlockListener
import com.willfp.ecoitems.util.PlayerTickers
import com.willfp.ecoitems.util.WorldEditIntegration
import com.willfp.ecoitems.util.WorldGuardFlags
import org.bukkit.event.Listener
import wiki.ecohub.config.category.NativeConfigCategory
import wiki.ecohub.core.command.EcoCommand
import wiki.ecohub.core.plugin.EcoPlugin
import wiki.ecohub.game.block.Blocks
import wiki.ecohub.game.block.guard.guardBlocks
import wiki.ecohub.game.drop.LibreforgeDrops
import wiki.ecohub.game.item.Items
import wiki.ecohub.provider.metrics.EcoMetricsChart
import wiki.ecohub.rules.condition.Conditions
import wiki.ecohub.rules.effect.Effects
import wiki.ecohub.rules.holder.registerHolderProvider
import wiki.ecohub.ui.display.DisplayModule
import java.io.File

internal lateinit var plugin: EcoItemsPlugin
    private set

class EcoItemsPlugin : EcoPlugin() {
    init {
        plugin = this
    }

    /** The plugin jar, for reading bundled resources. */
    internal val jar: File
        get() = file

    override fun handleLoad() {
        // WorldGuard locks its flag registry once it enables.
        WorldGuardFlags.register()
    }

    override fun handleEnable() {
        guardBlocks(stopsPistons = true, onExplosion = BlockPhysicsListener::explode) { EcoBlocks.at(it) != null }

        Items.registerArgParser(ArgParserRarity)
        Items.registerArgParser(MaterialArgParser)
        Items.registerTag(EcoItemTag)

        Conditions.register(ConditionHasEcoItem)
        MaterialCountPlaceholder(this).register()
        Effects.register(EffectRaiseMiningTier)

        registerHolderProvider(EcoItemFinder.toHolderProvider())
        registerHolderProvider(MaterialFinder.toHolderProvider())

        Blocks.registerProvider(EcoBlocks.Provider)

        LibreforgeDrops.registerContributor(LootContributor)

        Migrations.ensureFolders(this)

        WorldEditIntegration.register()

        PackFeatures.instance?.handleEnable(this)
    }

    override fun handleReload() {
        // eco has just cancelled every task; tickers are registered afresh below.
        PlayerTickers.clear()
        FurnitureStorageManager.persistAll()
        EcoBlocks.reload(this)
        PackFeatures.instance?.handleReload(this)
        ItemsGUI.reload()
        ItemUpdater.updateOnlinePlayers()
        CropTracker.start()
        SaplingGrowth.start(this)
        VehicleTicker.start(this)
        PremiumFeatures.publish()
    }

    override fun handleDisable() {
        FurnitureStorageManager.persistAll(shuttingDown = true)
        PackFeatures.instance?.handleDisable(this)
    }

    override fun loadConfigCategories(): List<NativeConfigCategory> {
        // Sounds and paintings load before items so component warnings can
        // recognise references to entries pending datapack registration.
        return listOf(
            Rarities,
            Sounds,
            Paintings,
            Materials,
            EcoItems,
            EcoItemsRecipes,
            Glyphs,
            Huds,
            Loots,
            Dialogs
        )
    }

    override fun loadListeners(): List<Listener> {
        return listOf(
            ItemListener,
            ItemUpdater,
            MaterialsListener,
            KeepWhenBrokenListener,
            PaintingListener,
            BlockListener,
            BlockPhysicsListener,
            BlockBreakSpeed,
            SaplingGrowth,
            FurnitureListener,
            FurnitureStorageManager,
            CropListener,
            LootFishingListener,
            WorkstationRecipePermissions,
            PlayerTickers,
            ChunkSweeps,
            PremiumFeatures
        ) + listOfNotNull(
            PaperBlockListener.createIfSupported(),
            PickBlockListener.createIfSupported(),
            BrokenTridentListener.createIfSupported()
        ) +
            (PackFeatures.instance?.listeners(this) ?: emptyList())
    }

    override fun loadPluginCommands(): List<EcoCommand> {
        return listOf(
            ecoItemsCommand()
        )
    }

    override fun loadDisplayModules(): List<DisplayModule> {
        return listOf(
            ItemsDisplay,
            RarityDisplay
        )
    }

    override fun getCustomCharts() = listOf(
        EcoMetricsChart.SingleLine("total_items") { EcoItems.values().size },
        EcoMetricsChart.SingleLine("total_rarities") { Rarities.values().size },
        EcoMetricsChart.SingleLine("total_recipes") { EcoItemsRecipes.size },
        EcoMetricsChart.SimplePie("rarity_enabled") {
            if (configYml.getBool("rarity.enabled")) "enabled" else "disabled"
        },
        EcoMetricsChart.SimplePie("discover_recipes") {
            if (configYml.getBool("discover-recipes")) "enabled" else "disabled"
        },
        EcoMetricsChart.SimplePie("plugin_version") {
            if (BuildConfig.FREE_VERSION) "Free" else "Premium"
        }
    )
}
