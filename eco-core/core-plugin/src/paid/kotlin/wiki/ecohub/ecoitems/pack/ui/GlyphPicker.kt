package wiki.ecohub.ecoitems.pack.ui

import wiki.ecohub.ecoitems.pack.service.glyphs.GlyphText
import net.kyori.adventure.inventory.Book
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.ClickEvent
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.entity.Player
import wiki.ecohub.core.plugin.EcoPlugin
import wiki.ecohub.game.entity.player.asAudience
import wiki.ecohub.ui.text.formatEco
import wiki.ecohub.ui.text.toComponent

/**
 * The glyph picker: a virtual book of every glyph the player may use.
 * Clicking a glyph copies its chat placeholder (or the raw character) to
 * the clipboard - books can't fill the chat box, so paste it instead.
 */
class GlyphPicker(
    private val plugin: EcoPlugin,
    private val text: GlyphText
) {

    /**
     * Opens the book; false if the player has no usable glyphs.
     *
     * The shared renderer keeps non-colorable glyphs white (book text
     * is black by default) and animated glyphs animating; colorable
     * glyphs get white too - there's no surrounding text to tint them.
     */
    fun open(player: Player): Boolean {
        val usable = text.assignments.values.asSequence()
            .filter { it.glyph.showInPicker }
            .filter { it.glyph.permission.isEmpty() || player.hasPermission(it.glyph.permission) }
            .sortedBy { it.glyph.id }
            .toList()

        if (usable.isEmpty()) {
            return false
        }

        val hoverFormat = plugin.langYml.getString("messages.glyph-picker-hover")

        val entries = usable.map { assigned ->
            val glyph = assigned.glyph
            val copyText = glyph.placeholders.firstOrNull() ?: text.rawChars(assigned)

            val hover = hoverFormat
                .replace(oldValue = "%glyph%", newValue = glyph.id)
                .replace(
                    oldValue = "%placeholder%",
                    newValue = glyph.placeholders.joinToString(" ").ifEmpty { glyph.id }
                )
                .formatEco()
                .split("\\n")
                .joinToString("\n")
                .toComponent()

            text.glyphComponent(assigned)
                .colorIfAbsent(NamedTextColor.WHITE)
                .hoverEvent(hover)
                .clickEvent(ClickEvent.copyToClipboard(copyText))
        }

        val pages = entries.asSequence()
            .chunked(PER_LINE)
            .map { line ->
                line.fold(Component.empty() as Component) { acc, entry ->
                    acc.append(entry).append(Component.text(" "))
                }
            }
            .chunked(LINES_PER_PAGE)
            .map { lines ->
                lines.fold(Component.empty() as Component) { acc, line ->
                    acc.append(line).append(Component.newline())
                }
            }
            .toList()

        val title = plugin.langYml.getString("messages.glyph-picker-title").formatEco().toComponent()
        player.asAudience().openBook(Book.book(title, Component.text("EcoItems"), pages))
        return true
    }

    private companion object {
        const val PER_LINE = 5
        const val LINES_PER_PAGE = 8
    }
}
