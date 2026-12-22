package wiki.ecohub.ecoitems.recipes.service

import wiki.ecohub.ecoitems.core.registry.ConfigDrivenRegistry
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RecipeServiceTest {
    private val recipe = StandaloneRecipe(
        id = "ruby_block",
        result = "ecoitems:ruby_block",
        giveAmount = 2,
        recipe = List(size = 9) { "ecoitems:ruby" },
        permission = null,
        shapeless = false
    )
    private val registry = mockk<ConfigDrivenRegistry<StandaloneRecipe>> {
        every { all() } returns listOf(recipe)
        every { find(any()) } returns null
        every { find("ruby_block") } returns recipe
    }
    private val registrar = mockk<StandaloneRecipeRegistrar> {
        every { isRegistered(any()) } returns false
        every { isRegistered("ruby_block") } returns true
    }
    private val service = RecipeService(registry, registrar)

    @Test
    fun `lists every recipe`() = assertEquals(listOf(recipe), service.getRecipes().toList())

    @Test
    fun `finds a recipe by id`() = assertSame(recipe, service.getRecipe("ruby_block"))

    @Test
    fun `unknown recipe is null`() = assertNull(service.getRecipe("sapphire_block"))

    @Test
    fun `registered recipe is known`() = assertTrue(service.isRegistered(recipe))

    @Test
    fun `failed recipe is not known`() = assertFalse(service.isRegistered(recipe.copy(id = "other")))

    @Test
    fun `recipe exposes its config`() {
        assertEquals("ecoitems:ruby_block", recipe.result)
        assertEquals(2, recipe.giveAmount)
        assertEquals(9, recipe.recipe.size)
        assertNull(recipe.permission)
        assertFalse(recipe.shapeless)
    }
}
