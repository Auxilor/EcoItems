package wiki.ecohub.ecoitems.core.api

import wiki.ecohub.ecoitems.api.EcoItemsContent
import wiki.ecohub.ecoitems.api.dialog.DialogsManager
import wiki.ecohub.ecoitems.api.glyph.GlyphsManager
import wiki.ecohub.ecoitems.api.hud.HudsManager
import wiki.ecohub.ecoitems.api.painting.PaintingsManager
import wiki.ecohub.ecoitems.api.recipe.RecipesManager
import wiki.ecohub.ecoitems.api.sound.SoundsManager
import wiki.ecohub.ecoitems.core.content.ContentComponents

/** The content part of the API. */
class EcoItemsContentServices(
    contentComponents: ContentComponents,
    override val recipes: RecipesManager
) : EcoItemsContent {
    override val glyphs: GlyphsManager = contentComponents.glyphs
    override val huds: HudsManager = contentComponents.huds
    override val paintings: PaintingsManager = contentComponents.paintings
    override val sounds: SoundsManager = contentComponents.sounds
    override val dialogs: DialogsManager = contentComponents.dialogs
}
