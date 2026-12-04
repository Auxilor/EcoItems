package com.willfp.ecoitems.pack.service

import com.willfp.ecoitems.glyphs.service.GlyphRenderer
import com.willfp.ecoitems.huds.service.HudPlayerState
import org.bukkit.event.Listener
import org.bukkit.inventory.ItemStack

/**
 * The resource pack system, only present in paid builds.
 */
interface PackFeature {
    fun listeners(): List<Listener>

    /**
     * Whether the pack system is enabled in pack.yml. Read before the pack
     * reloads (custom blocks are gated on it), so it must not depend on
     * anything [handleReload] sets up.
     */
    fun isPackEnabled(): Boolean = false

    fun handleEnable() {}

    fun handleReload()

    fun handleDisable()

    fun decorateGuiTitle(title: String, glyphId: String?): String = title

    fun decorateGuiItem(item: ItemStack, model: String?): ItemStack = item

    /** Per-player HUD choices. */
    val hudState: HudPlayerState

    /** Glyph characters, text replacement and the picker. */
    val glyphRenderer: GlyphRenderer
}
