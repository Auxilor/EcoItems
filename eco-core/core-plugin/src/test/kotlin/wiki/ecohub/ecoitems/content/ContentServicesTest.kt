package wiki.ecohub.ecoitems.content

import wiki.ecohub.ecoitems.core.registry.ConfigDrivenRegistry
import wiki.ecohub.ecoitems.paintings.service.Painting
import wiki.ecohub.ecoitems.paintings.service.PaintingService
import wiki.ecohub.ecoitems.sounds.service.Sound
import wiki.ecohub.ecoitems.sounds.service.SoundService
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Test

class ContentServicesTest {
    private fun <T : Any> registry(id: String, value: T) = mockk<ConfigDrivenRegistry<T>> {
        every { all() } returns listOf(value)
        every { find(any()) } returns null
        every { find(id) } returns value
    }

    @Test
    fun `painting lookups`() {
        val painting = mockk<Painting>()
        val service = PaintingService(registry("sunset", painting))
        assertEquals(listOf(painting), service.getPaintings().toList())
        assertSame(painting, service.getPainting("sunset"))
        assertNull(service.getPainting("sunrise"))
    }

    @Test
    fun `sound lookups`() {
        val sound = mockk<Sound>()
        val service = SoundService(registry("chime", sound))
        assertEquals(listOf(sound), service.getSounds().toList())
        assertSame(sound, service.getSound("chime"))
        assertNull(service.getSound("bell"))
    }
}
