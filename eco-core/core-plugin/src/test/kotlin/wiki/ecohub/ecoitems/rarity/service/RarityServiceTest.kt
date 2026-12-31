package wiki.ecohub.ecoitems.rarity.service

import wiki.ecohub.ecoitems.core.config.EcoItemsSettings
import wiki.ecohub.ecoitems.core.registry.ConfigDrivenRegistry
import io.mockk.every
import io.mockk.mockk
import io.mockk.spyk
import io.mockk.verify
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.ItemMeta
import org.bukkit.persistence.PersistentDataContainer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Test

class RarityServiceTest {
    private val rare = mockk<Rarity> { every { id } returns "rare" }
    private val registry = mockk<ConfigDrivenRegistry<Rarity>> {
        every { all() } returns listOf(rare)
        every { find(any()) } returns null
        every { find("rare") } returns rare
    }
    private val settings = mockk<EcoItemsSettings> { every { defaultRarity } returns "rare" }
    private val service = RarityService(mockk(), settings, registry) { null }

    @Test
    fun `lists every rarity`() = assertEquals(listOf(rare), service.getRarities().toList())

    @Test
    fun `finds a rarity by id`() = assertSame(rare, service.getRarity("rare"))

    @Test
    fun `unknown rarity is null`() = assertNull(service.getRarity("mythic"))

    @Test
    fun `default comes from settings`() = assertSame(rare, service.getDefaultRarity())

    @Test
    fun `rarity of an item`() {
        val item = mockk<ItemStack>()
        val rarities = spyk(service) { every { rarityOf(item) } returns rare }
        assertSame(rare, rarities.getRarity(item))
    }

    private val container = mockk<PersistentDataContainer>()
    private val meta = mockk<ItemMeta> { every { persistentDataContainer } returns container }
    private val stack = mockk<ItemStack>(relaxed = true) { every { itemMeta } returns meta }
    private val spy = spyk(service) { every { setStoredRarity(any(), any()) } returns Unit }

    @Test
    fun `stores a rarity on an item`() {
        spy.setRarity(stack, rare)
        verify { spy.setStoredRarity(container, rare) }
        verify { stack.itemMeta = meta }
    }

    @Test
    fun `null rarity clears it`() {
        spy.setRarity(stack, null)
        verify { spy.setStoredRarity(container, null) }
    }
}
