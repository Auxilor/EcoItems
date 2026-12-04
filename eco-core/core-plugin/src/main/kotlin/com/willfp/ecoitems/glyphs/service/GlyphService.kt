package com.willfp.ecoitems.glyphs.service

import com.willfp.ecoitems.api.glyph.Glyph as ApiGlyph
import com.willfp.ecoitems.api.glyph.GlyphsManager
import com.willfp.ecoitems.core.registry.ConfigDrivenRegistry
import org.bukkit.entity.Player

/** Lookups over the loaded glyphs, and glyph text. */
class GlyphService(
    private val registry: ConfigDrivenRegistry<Glyph>,
    private val renderer: () -> GlyphRenderer?
) : GlyphsManager {
    fun all(): Collection<Glyph> = registry.all()

    override fun getGlyphs(): Collection<Glyph> = all()

    override fun getGlyph(id: String): Glyph? = registry.find(id)

    override fun getCharacters(glyph: ApiGlyph): String? = renderer()?.chars(glyph.id)

    override fun replaceGlyphs(text: String, player: Player?): String = renderer()?.replace(text, player) ?: text

    override fun hasPermission(player: Player, glyph: ApiGlyph): Boolean =
        glyph.permission.isEmpty() || player.hasPermission(glyph.permission)

    override fun openPicker(player: Player): Boolean = renderer()?.openPicker(player) == true
}
