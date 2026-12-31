package wiki.ecohub.ecoitems.migration.service

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class OraxenHelpersTest {
    @Test
    fun `parses hex dye colours`() = assertEquals(0xFF8000, parseDyeColor("#ff8000"))

    @Test
    fun `parses rgb dye colours`() = assertEquals(0x010203, parseDyeColor(" 1, 2, 3 "))

    @Test
    fun `rejects two part colours`() = assertNull(parseDyeColor("1, 2"))

    @Test
    fun `rejects non numeric colours`() = assertNull(parseDyeColor("red, 2, 3"))

    @Test
    fun `end splits to top and bottom`() = assertEquals(
        mapOf("top" to "a:end", "bottom" to "a:end", "side" to "a:side"),
        normalizeTextureKeys(mapOf("end" to "a:end", "side" to "a:side"))
    )

    @Test
    fun `explicit top beats end`() = assertEquals(
        "a:top",
        normalizeTextureKeys(mapOf("end" to "a:end", "top" to "a:top"))["top"]
    )

    @Test
    fun `no end leaves keys alone`() {
        val textures = mapOf("all" to "a:all")
        assertEquals(textures, normalizeTextureKeys(textures))
    }

    @Test
    fun `column end gets bottom top`() = assertEquals(
        "cube_bottom_top",
        normalizeTextureParent(parent = "cube_column", textures = mapOf("end" to "a:end"))
    )

    @Test
    fun `other parents are kept`() =
        assertEquals("cube_all", normalizeTextureParent(parent = "cube_all", textures = emptyMap()))

    @Test
    fun `asset ref gets minecraft`() =
        assertEquals("minecraft:item/ruby", assetRef("item\\ruby.png"))

    @Test
    fun `asset ref keeps namespace`() = assertEquals("nexo:item/ruby", assetRef("nexo:item/ruby"))

    @Test
    fun `loot names our item`() = assertEquals(
        mapOf("item" to "ecoitems:ruby", "chance" to 0.5, "amount" to "1-3"),
        convertLoot(Dialect.NEXO, mapOf("nexo_item" to "ruby", "probability" to 0.5, "max_amount" to 3))
    )

    @Test
    fun `loot falls back to vanilla`() = assertEquals(
        mapOf<String, Any>("item" to "diamond"),
        convertLoot(Dialect.ORAXEN, mapOf("minecraft_type" to "DIAMOND"))
    )

    @Test
    fun `loot without item is null`() = assertNull(convertLoot(Dialect.ORAXEN, mapOf("probability" to 1.0)))

    @Test
    fun `plain flattens nested maps`() = assertEquals(
        mapOf("a" to listOf(mapOf("1" to "x"))),
        plain(mapOf("a" to listOf(mapOf(1 to "x"))))
    )

    @Test
    fun `strips asset suffix`() =
        assertEquals("block/ruby", stripAssetPath("block\\ruby.png"))
}
