package com.willfp.ecoitems.pack.service

import org.bukkit.entity.Player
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

    /**
     * Toggles a HUD for a player; true/false = the HUD's new visibility,
     * null = no such HUD.
     */
    fun toggleHud(player: Player, id: String): Boolean? = null

    /**
     * The raw characters for a glyph, or null if no such glyph is loaded.
     */
    fun glyphChars(id: String): String? = null

    /**
     * Opens the glyph picker book for a player; false if they have no
     * usable glyphs.
     */
    fun openGlyphPicker(player: Player): Boolean = false
}
