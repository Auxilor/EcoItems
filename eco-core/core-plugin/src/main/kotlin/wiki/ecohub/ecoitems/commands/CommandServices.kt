package wiki.ecohub.ecoitems.commands

import wiki.ecohub.ecoitems.core.premium.PremiumFeatures
import wiki.ecohub.ecoitems.dialogs.service.DialogService
import wiki.ecohub.ecoitems.furniture.service.FurnitureService
import wiki.ecohub.ecoitems.glyphs.service.GlyphService
import wiki.ecohub.ecoitems.huds.service.HudService
import wiki.ecohub.ecoitems.items.service.EcoItemService
import wiki.ecohub.ecoitems.items.ui.ItemsMenu
import wiki.ecohub.ecoitems.materials.service.MaterialItems
import wiki.ecohub.ecoitems.materials.service.MaterialService
import wiki.ecohub.ecoitems.migration.service.Migrations
import wiki.ecohub.ecoitems.pack.service.PackFeature

/** What the /ecoitems subcommands call. */
data class CommandServices(
    val items: EcoItemService,
    val materials: MaterialService,
    val materialItems: MaterialItems,
    val dialogs: DialogService,
    val glyphs: GlyphService,
    val huds: HudService,
    val furniture: FurnitureService,
    val itemsMenu: ItemsMenu,
    val premium: PremiumFeatures,
    val migrations: Migrations,
    val pack: () -> PackFeature?
)
