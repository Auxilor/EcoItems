package wiki.ecohub.ecoitems.items.service

import wiki.ecohub.ecoitems.api.item.EcoItem as ApiEcoItem
import wiki.ecohub.ecoitems.core.registry.ConfigDrivenRegistry
import io.mockk.every
import io.mockk.mockk
import io.mockk.spyk
import io.mockk.verify
import org.bukkit.inventory.ItemStack
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Test

class EcoItemServiceTest {
    private val ruby = mockk<EcoItem>()
    private val registry = mockk<ConfigDrivenRegistry<EcoItem>> {
        every { all() } returns listOf(ruby)
        every { find(any()) } returns null
        every { find("ruby") } returns ruby
    }
    private val service = EcoItemService(registry)

    @Test
    fun `lists every item`() = assertEquals(listOf(ruby), service.getItems().toList())

    @Test
    fun `finds an item by id`() = assertSame(ruby, service.getItem("ruby"))

    @Test
    fun `unknown id is null`() = assertNull(service.getItem("sapphire"))

    @Test
    fun `finds an item by stack`() {
        val stack = mockk<ItemStack>()
        val spy = spyk(service) { every { itemOf(stack) } returns ruby }
        assertSame(ruby, spy.getItem(stack))
    }

    @Test
    fun `creates an amount of an item`() {
        val stack = mockk<ItemStack>(relaxed = true)
        val item = mockk<ApiEcoItem> { every { itemStack } returns stack }
        assertSame(stack, service.createItem(item, 5))
        verify { stack.amount = 5 }
    }
}
