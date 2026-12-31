package wiki.ecohub.ecoitems.content

import wiki.ecohub.ecoitems.core.registry.ConfigDrivenRegistry
import wiki.ecohub.ecoitems.huds.service.Hud
import wiki.ecohub.ecoitems.huds.service.HudPlayerState
import wiki.ecohub.ecoitems.huds.service.HudService
import io.mockk.every
import io.mockk.mockk
import org.bukkit.entity.Player
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class HudServiceTest {
    private val player = mockk<Player>()
    private val mana = mockk<Hud> { every { id } returns "mana" }
    private val registry = mockk<ConfigDrivenRegistry<Hud>> {
        every { all() } returns listOf(mana)
        every { find(any()) } returns null
        every { find("mana") } returns mana
    }
    private val state = mockk<HudPlayerState> {
        every { activeActionBarHud(player) } returns mana
        every { isVisible(player, mana) } returns true
        every { toggle(player, "mana") } returns false
    }
    private val paid = HudService(registry) { state }
    private val free = HudService(registry) { null }

    @Test
    fun `lists every hud`() = assertEquals(listOf(mana), paid.getHuds().toList())

    @Test
    fun `finds a hud by id`() = assertSame(mana, paid.getHud("mana"))

    @Test
    fun `unknown hud is null`() = assertNull(paid.getHud("health"))

    @Test
    fun `reads the action bar hud`() = assertSame(mana, paid.getActionBarHud(player))

    @Test
    fun `free has no action bar hud`() = assertNull(free.getActionBarHud(player))

    @Test
    fun `reads hud visibility`() = assertTrue(paid.isVisible(player, mana))

    @Test
    fun `unloaded hud is not visible`() {
        val other = mockk<Hud> { every { id } returns "health" }
        assertFalse(paid.isVisible(player, other))
    }

    @Test
    fun `free shows no huds`() = assertFalse(free.isVisible(player, mana))

    @Test
    fun `toggles a hud`() = assertEquals(false, paid.toggleHud(player, mana))

    @Test
    fun `free cannot toggle`() = assertNull(free.toggleHud(player, mana))
}
