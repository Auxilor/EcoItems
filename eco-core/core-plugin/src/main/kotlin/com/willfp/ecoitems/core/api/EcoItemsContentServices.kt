package com.willfp.ecoitems.core.api

import com.willfp.ecoitems.api.EcoItemsContent
import com.willfp.ecoitems.api.dialog.DialogsManager
import com.willfp.ecoitems.api.glyph.GlyphsManager
import com.willfp.ecoitems.api.hud.HudsManager
import com.willfp.ecoitems.api.painting.PaintingsManager
import com.willfp.ecoitems.api.recipe.RecipesManager
import com.willfp.ecoitems.api.sound.SoundsManager
import com.willfp.ecoitems.core.content.ContentComponents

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
