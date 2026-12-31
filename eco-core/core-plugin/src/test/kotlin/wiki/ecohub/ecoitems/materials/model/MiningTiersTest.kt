package wiki.ecohub.ecoitems.materials.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MiningTiersTest {
    @Test
    fun `iron is a known tier`() = assertTrue(MiningTiers.isKnown("iron"))

    @Test
    fun `gold is not a known tier`() = assertFalse(MiningTiers.isKnown("gold"))

    @Test
    fun `higher picks the higher tier`() =
        assertEquals("diamond", MiningTiers.higher(first = "stone", second = "diamond"))

    @Test
    fun `higher ignores a missing tier`() =
        assertEquals("iron", MiningTiers.higher(first = null, second = "iron"))

    @Test
    fun `unknown loses to known`() =
        assertEquals("wooden", MiningTiers.higher(first = "gold", second = "wooden"))

    @Test
    fun `no tiers gives null`() = assertNull(MiningTiers.higher(first = null, second = null))
}
