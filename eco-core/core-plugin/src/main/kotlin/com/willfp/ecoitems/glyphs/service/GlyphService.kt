package com.willfp.ecoitems.glyphs.service

import com.willfp.ecoitems.core.registry.ConfigDrivenRegistry

/** Lookups over the loaded glyphs. */
class GlyphService(private val registry: ConfigDrivenRegistry<Glyph>) {
    fun all(): Collection<Glyph> = registry.all()
}
