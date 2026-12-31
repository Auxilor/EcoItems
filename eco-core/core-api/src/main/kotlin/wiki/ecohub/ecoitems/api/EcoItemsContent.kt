package wiki.ecohub.ecoitems.api

import wiki.ecohub.ecoitems.api.dialog.DialogsManager
import wiki.ecohub.ecoitems.api.glyph.GlyphsManager
import wiki.ecohub.ecoitems.api.hud.HudsManager
import wiki.ecohub.ecoitems.api.painting.PaintingsManager
import wiki.ecohub.ecoitems.api.recipe.RecipesManager
import wiki.ecohub.ecoitems.api.sound.SoundsManager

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
