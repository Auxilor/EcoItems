package com.willfp.ecoitems.api

import com.willfp.ecoitems.api.dialog.DialogsManager
import com.willfp.ecoitems.api.glyph.GlyphsManager
import com.willfp.ecoitems.api.hud.HudsManager
import com.willfp.ecoitems.api.painting.PaintingsManager
import com.willfp.ecoitems.api.recipe.RecipesManager
import com.willfp.ecoitems.api.sound.SoundsManager

/** The content EcoItems loads besides items, blocks and furniture. */
interface EcoItemsContent {
    /** Every glyph. */
    val glyphs: GlyphsManager

    /** Every HUD. */
    val huds: HudsManager

    /** Every custom painting. */
    val paintings: PaintingsManager

    /** Every custom sound. */
    val sounds: SoundsManager

    /** Every dialog, and opening them. */
    val dialogs: DialogsManager

    /** Every standalone recipe. */
    val recipes: RecipesManager
}
