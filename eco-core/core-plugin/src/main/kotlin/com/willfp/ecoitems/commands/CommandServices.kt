package com.willfp.ecoitems.commands

import com.willfp.ecoitems.core.premium.PremiumFeatures
import com.willfp.ecoitems.dialogs.service.DialogService
import com.willfp.ecoitems.furniture.service.FurnitureService
import com.willfp.ecoitems.glyphs.service.GlyphService
import com.willfp.ecoitems.huds.service.HudService
import com.willfp.ecoitems.items.service.EcoItemService
import com.willfp.ecoitems.items.ui.ItemsMenu
import com.willfp.ecoitems.materials.service.MaterialItems
import com.willfp.ecoitems.materials.service.MaterialService
import com.willfp.ecoitems.migration.service.Migrations
import com.willfp.ecoitems.pack.service.PackFeature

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
