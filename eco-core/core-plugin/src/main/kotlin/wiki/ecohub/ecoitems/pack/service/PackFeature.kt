package wiki.ecohub.ecoitems.pack.service

import wiki.ecohub.ecoitems.glyphs.service.GlyphRenderer
import wiki.ecohub.ecoitems.huds.service.HudPlayerState
import org.bukkit.event.Listener
import org.bukkit.inventory.ItemStack

/**
 * The resource pack system, only present in paid builds.
 */
interface PackFeature {
    fun listeners(): List<Listener>

    /**
     * Whether the pack system is enabled in pack.yml and a pack is being sent
     * to players. Read before the pack reloads (custom blocks are gated on it
     * not being [PackStatus.DISABLED]), so enabled or disabled must not depend
     * on anything [handleReload] sets up.
     */
    fun packStatus(): PackStatus = PackStatus.DISABLED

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
