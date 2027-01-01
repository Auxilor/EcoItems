package wiki.ecohub.ecoitems.loots.service

import wiki.ecohub.ecoitems.core.registry.ConfigDrivenRegistry
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.Runs
import io.mockk.slot
import org.bukkit.Location
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class LootServiceTest {
    private val loot = mockk<Loot>()
    private val registry = mockk<ConfigDrivenRegistry<Loot>> { every { all() } returns listOf(loot) }
    private val service = LootService(registry)
    private val player = mockk<Player>()

    @Test
    fun `lists the registry's loot`() = assertEquals(listOf(loot), service.all().toList())

    @Test
    fun `no world rolls nothing`() {
        val location = mockk<Location> { every { world } returns null }
        assertNull(service.rollFishing(location, player))
    }

    @Test
    fun `looting adds up to its level`() = assertEquals(setOf(2, 3, 4, 5), amounts(looting = 3))

    @Test
    fun `no looting keeps the amount`() = assertEquals(setOf(2), amounts(looting = 0))

    @Test
    fun `huge amounts stay one stack`() {
        val huge = Int.MAX_VALUE..Int.MAX_VALUE
        assertEquals(setOf(64), amounts(base = huge, looting = 3))
        assertEquals(setOf(64), amounts(base = huge, fortune = 3))
    }

    private fun amounts(base: IntRange = 2..2, fortune: Int = 0, looting: Int = 0): Set<Int> {
        val rolled = slot<Int>()
        val stack = mockk<ItemStack> {
            every { maxStackSize } returns 64
            every { amount = capture(rolled) } just Runs
        }
        every { loot.items } returns listOf(
            mockk {
                every { chance } returns 1.0
                every { amount } returns base
                every { toItemStack() } returns stack
            }
        )

        return List(ROLLS) {
            service.rollItems(loot, fortune, looting)
            rolled.captured
        }.toSet()
    }

    private companion object {
        const val ROLLS = 500
    }
}
