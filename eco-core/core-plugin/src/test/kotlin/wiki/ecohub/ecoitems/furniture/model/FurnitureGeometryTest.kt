package wiki.ecohub.ecoitems.furniture.model

import kotlin.math.abs
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class FurnitureGeometryTest {
    private fun assertNear(expected: Pair<Double, Double>, actual: Pair<Double, Double>) =
        assertTrue(abs(expected.first - actual.first) < EPSILON && abs(expected.second - actual.second) < EPSILON)

    @Test
    fun `zero yaw keeps the offset`() =
        assertNear(expected = 1.0 to 2.0, actual = FurnitureGeometry.rotate(x = 1.0, z = 2.0, yaw = 0f))

    @Test
    fun `quarter turn rotates x to z`() =
        assertNear(expected = 0.0 to 1.0, actual = FurnitureGeometry.rotate(x = 1.0, z = 0.0, yaw = 90f))

    @Test
    fun `half turn negates the offset`() =
        assertNear(expected = -1.0 to -2.0, actual = FurnitureGeometry.rotate(x = 1.0, z = 2.0, yaw = 180f))

    @Test
    fun `three quarters maps x to -z`() =
        assertNear(expected = 0.0 to -1.0, actual = FurnitureGeometry.rotate(x = 1.0, z = 0.0, yaw = 270f))

    private companion object {
        const val EPSILON = 1e-9
    }
}
