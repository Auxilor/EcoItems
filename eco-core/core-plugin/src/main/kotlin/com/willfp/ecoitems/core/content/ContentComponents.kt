package com.willfp.ecoitems.core.content

import com.willfp.ecoitems.core.error.LoadReport
import com.willfp.ecoitems.core.premium.PremiumFeatures
import com.willfp.ecoitems.core.registry.CategoryOptions
import com.willfp.ecoitems.core.registry.ConfigDrivenRegistry
import com.willfp.ecoitems.core.registry.ConfigLoader
import com.willfp.ecoitems.dialogs.integration.EcoDialogLoader
import com.willfp.ecoitems.dialogs.service.DialogService
import com.willfp.ecoitems.glyphs.integration.GlyphLoader
import com.willfp.ecoitems.glyphs.service.GlyphRenderer
import com.willfp.ecoitems.glyphs.service.GlyphService
import com.willfp.ecoitems.huds.integration.HudLoader
import com.willfp.ecoitems.huds.service.HudPlayerState
import com.willfp.ecoitems.huds.service.HudService
import com.willfp.ecoitems.loots.integration.LootLoader
import com.willfp.ecoitems.loots.service.LootService
import com.willfp.ecoitems.pack.service.PackFeature
import com.willfp.ecoitems.paintings.integration.PaintingLoader
import com.willfp.ecoitems.paintings.service.PaintingService
import com.willfp.ecoitems.sounds.integration.SoundLoader
import com.willfp.ecoitems.sounds.service.SoundService
import wiki.ecohub.config.category.FoundConfig
import wiki.ecohub.core.plugin.EcoPlugin

/** Wires the sound, painting, glyph, HUD, loot and dialog registries and services, so the root stays small. */
class ContentComponents(
    private val plugin: EcoPlugin,
    premium: PremiumFeatures,
    private val report: LoadReport,
    private val pack: () -> PackFeature?
) {
    val soundRegistry = registry(id = "sound", directory = "sounds", loader = SoundLoader(plugin, premium))
    val sounds = SoundService(soundRegistry)
    val paintingRegistry = registry(id = "painting", directory = "paintings", loader = PaintingLoader(plugin, premium))
    val paintings = PaintingService(paintingRegistry)
    val glyphRegistry = registry(
        id = "glyph",
        directory = "glyphs",
        loader = GlyphLoader(plugin, premium),
        options = CategoryOptions(onBeforeReload = ::copyItemsGuiGlyph)
    )
    val glyphs = GlyphService(glyphRegistry, ::glyphRenderer)
    val hudRegistry = registry(id = "hud", directory = "huds", loader = HudLoader(plugin, premium))
    val huds = HudService(hudRegistry, ::hudState)
    val lootRegistry = registry(id = "loot", directory = "loots", loader = LootLoader(plugin))
    val loots = LootService(lootRegistry)
    val dialogRegistry = registry(id = "dialog", directory = "dialogs", loader = EcoDialogLoader(plugin))
    val dialogs = DialogService(dialogRegistry)

    private fun <T : Any> registry(
        id: String,
        directory: String,
        loader: ConfigLoader<T>,
        options: CategoryOptions = CategoryOptions()
    ): ConfigDrivenRegistry<T> = ConfigDrivenRegistry(id, directory, directory, loader, report, options)

    private fun glyphRenderer(): GlyphRenderer? = pack()?.glyphRenderer

    private fun hudState(): HudPlayerState? = pack()?.hudState

    private fun copyItemsGuiGlyph() {
        FoundConfig(name = "items_gui", directory = "glyphs", plugin = plugin).copy()
    }
}
