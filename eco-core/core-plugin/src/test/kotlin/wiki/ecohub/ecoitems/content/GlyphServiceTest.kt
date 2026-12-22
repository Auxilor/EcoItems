package wiki.ecohub.ecoitems.content

import wiki.ecohub.ecoitems.core.registry.ConfigDrivenRegistry
import wiki.ecohub.ecoitems.glyphs.service.Glyph
import wiki.ecohub.ecoitems.glyphs.service.GlyphRenderer
import wiki.ecohub.ecoitems.glyphs.service.GlyphService
import io.mockk.every
import io.mockk.mockk
import org.bukkit.entity.Player
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class GlyphServiceTest {
    private val player = mockk<Player>()
    private val smile = mockk<Glyph> {
        every { id } returns "smile"
        every { permission } returns "glyphs.smile"
    }
    private val registry = mockk<ConfigDrivenRegistry<Glyph>> {
        every { all() } returns listOf(smile)
        every { find(any()) } returns null
        every { find("smile") } returns smile
    }
    private val renderer = mockk<GlyphRenderer> {
        every { chars("smile") } returns ""
        every { replace(":smile:", player) } returns ""
        every { openPicker(player) } returns true
    }
    private val paid = GlyphService(registry) { renderer }
    private val free = GlyphService(registry) { null }

    @Test
    fun `lists every glyph`() = assertEquals(listOf(smile), paid.getGlyphs().toList())

    @Test
    fun `finds a glyph by id`() = assertSame(smile, paid.getGlyph("smile"))

    @Test
    fun `unknown glyph is null`() = assertNull(paid.getGlyph("frown"))

    @Test
    fun `gives a glyph's characters`() = assertEquals("", paid.getCharacters(smile))

    @Test
    fun `free has no characters`() = assertNull(free.getCharacters(smile))

    @Test
    fun `replaces glyph placeholders`() = assertEquals("", paid.replaceGlyphs(":smile:", player))

    @Test
    fun `free leaves text alone`() = assertEquals(":smile:", free.replaceGlyphs(":smile:", player))

    @Test
    fun `checks the glyph permission`() {
        every { player.hasPermission("glyphs.smile") } returns false
        assertFalse(paid.hasPermission(player, smile))
    }

    @Test
    fun `no permission means anyone`() {
        val open = mockk<Glyph> { every { permission } returns "" }
        assertTrue(paid.hasPermission(player, open))
    }

    @Test
    fun `opens the picker`() = assertTrue(paid.openPicker(player))

    @Test
    fun `free has no picker`() = assertFalse(free.openPicker(player))
}
