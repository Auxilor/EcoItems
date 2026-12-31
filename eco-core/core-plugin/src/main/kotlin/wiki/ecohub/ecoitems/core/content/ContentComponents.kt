package wiki.ecohub.ecoitems.core.content

import wiki.ecohub.ecoitems.core.error.LoadReport
import wiki.ecohub.ecoitems.core.premium.PremiumFeatures
import wiki.ecohub.ecoitems.core.registry.CategoryOptions
import wiki.ecohub.ecoitems.core.registry.ConfigDrivenRegistry
import wiki.ecohub.ecoitems.core.registry.ConfigLoader
import wiki.ecohub.ecoitems.dialogs.integration.EcoDialogLoader
import wiki.ecohub.ecoitems.dialogs.service.DialogService
import wiki.ecohub.ecoitems.glyphs.integration.GlyphLoader
import wiki.ecohub.ecoitems.glyphs.service.GlyphRenderer
import wiki.ecohub.ecoitems.glyphs.service.GlyphService
import wiki.ecohub.ecoitems.huds.integration.HudLoader
import wiki.ecohub.ecoitems.huds.service.HudPlayerState
import wiki.ecohub.ecoitems.huds.service.HudService
import wiki.ecohub.ecoitems.loots.integration.LootLoader
import wiki.ecohub.ecoitems.loots.service.LootService
import wiki.ecohub.ecoitems.pack.service.PackFeature
import wiki.ecohub.ecoitems.paintings.integration.PaintingLoader
import wiki.ecohub.ecoitems.paintings.service.PaintingService
import wiki.ecohub.ecoitems.sounds.integration.SoundLoader
import wiki.ecohub.ecoitems.sounds.service.SoundService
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
