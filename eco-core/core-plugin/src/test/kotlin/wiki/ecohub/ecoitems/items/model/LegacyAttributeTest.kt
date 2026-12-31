package wiki.ecohub.ecoitems.items.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class LegacyAttributeTest {
    private val totals = mapOf("base-damage" to 7.0, "base-attack-speed" to 1.6, "base-attack-range" to 4.5)

    @Test
    fun `converts every set option`() =
        assertEquals(3, LegacyAttribute.modifiers(configured = null, totalOf = totals::get).size)

    @Test
    fun `amount subtracts player base`() {
        val damage = LegacyAttribute.modifiers(configured = null, totalOf = totals::get).first()
        assertEquals(6.0, damage.modifier["amount"])
    }

    @Test
    fun `reuses the vanilla modifier id`() {
        val speed = LegacyAttribute.modifiers(configured = null, totalOf = totals::get)[1]
        assertEquals("minecraft:base_attack_speed", speed.modifier["id"])
    }

    @Test
    fun `skips unset options`() {
        val only = LegacyAttribute.modifiers(configured = null) { if (it == "base-damage") 2.0 else null }
        assertEquals(listOf("base-damage"), only.map { it.option })
    }

    @Test
    fun `skips configured attributes`() {
        val configured = listOf(mapOf("type" to "attack_damage"), mapOf("type" to "minecraft:attack_speed"))
        val left = LegacyAttribute.modifiers(configured = configured, totalOf = totals::get)
        assertEquals(listOf("base-attack-range"), left.map { it.option })
    }

    @Test
    fun `no options gives nothing`() =
        assertTrue(LegacyAttribute.modifiers(configured = null) { null }.isEmpty())
}
