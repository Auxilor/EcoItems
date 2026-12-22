package wiki.ecohub.ecoitems.content

import wiki.ecohub.ecoitems.api.dialog.Dialog
import wiki.ecohub.ecoitems.core.registry.ConfigDrivenRegistry
import wiki.ecohub.ecoitems.dialogs.service.DialogService
import wiki.ecohub.ecoitems.dialogs.service.EcoDialog
import io.mockk.every
import io.mockk.mockk
import org.bukkit.entity.Player
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DialogServiceTest {
    private val player = mockk<Player>()
    private val welcome = mockk<EcoDialog> {
        every { id } returns "welcome"
        every { open(player) } returns true
    }
    private val registry = mockk<ConfigDrivenRegistry<EcoDialog>> {
        every { all() } returns listOf(welcome)
        every { find(any()) } returns null
        every { find("welcome") } returns welcome
    }
    private val service = DialogService(registry)

    @Test
    fun `lists every dialog`() = assertEquals(listOf(welcome), service.getDialogs().toList())

    @Test
    fun `finds a dialog by id`() = assertSame(welcome, service.getDialog("welcome"))

    @Test
    fun `unknown dialog is null`() = assertNull(service.getDialog("goodbye"))

    @Test
    fun `opens a loaded dialog`() = assertTrue(service.openDialog(player, welcome))

    @Test
    fun `unloaded dialog does not open`() {
        val other = mockk<Dialog> { every { id } returns "goodbye" }
        assertFalse(service.openDialog(player, other))
    }
}
