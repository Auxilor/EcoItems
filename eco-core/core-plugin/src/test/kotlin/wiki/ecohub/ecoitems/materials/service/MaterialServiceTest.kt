package wiki.ecohub.ecoitems.materials.service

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

class MaterialServiceTest {
    private val stack = mockk<ItemStack>()
    private val copy = mockk<ItemStack>()
    private val iron = mockk<Material> {
        every { id } returns "iron"
        every { matches(any()) } returns false
        every { matches(stack) } returns true
    }
    private val registry = mockk<ConfigDrivenRegistry<Material>> {
        every { all() } returns listOf(iron)
        every { find(any()) } returns null
        every { find("iron") } returns iron
    }
    private val builder = mockk<MaterialItems>()
    private val service = spyk(MaterialService(registry) { builder })

    @Test
    fun `lists every material`() = assertEquals(listOf(iron), service.getMaterials().toList())

    @Test
    fun `finds a material by id`() = assertSame(iron, service.getMaterial("iron"))

    @Test
    fun `unknown material is null`() = assertNull(service.getMaterial("gold"))

    @Test
    fun `finds a material by item`() = assertSame(iron, service.getMaterial(stack))

    @Test
    fun `item without meta has no part`() {
        every { stack.itemMeta } returns null
        assertNull(service.getPartMaterial(stack))
    }

    @Test
    fun `item without meta is unbuilt`() {
        every { stack.itemMeta } returns null
        assertEquals(emptyMap<String, Material>(), service.getModularMaterials(stack))
    }

    @Test
    fun `item without meta has no tier`() {
        every { stack.itemMeta } returns null
        assertNull(service.getMiningTier(stack))
    }

    @Test
    fun `tier on no meta is a no-op`() {
        val bare = mockk<ItemStack>(relaxed = true) { every { itemMeta } returns null }
        service.setMiningTier(bare, "iron")
        verify { bare.itemMeta = null }
    }

    @Test
    fun `makes a part from a material`() {
        every { builder.madeFrom(stack, iron) } returns copy
        assertSame(copy, service.makeFrom(stack, iron))
    }

    @Test
    fun `unknown material copies item`() {
        every { stack.clone() } returns copy
        val gold = mockk<Material> { every { id } returns "gold" }
        assertSame(copy, service.makeFrom(stack, gold))
    }

    @Test
    fun `builds with known materials`() {
        val gold = mockk<Material> { every { id } returns "gold" }
        every { builder.builtFrom(stack, mapOf("head" to iron)) } returns copy
        assertSame(copy, service.buildFrom(stack, mapOf("head" to iron, "rod" to gold)))
    }
}
