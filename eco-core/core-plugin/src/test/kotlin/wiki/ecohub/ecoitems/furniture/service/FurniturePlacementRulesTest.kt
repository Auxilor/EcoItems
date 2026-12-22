package wiki.ecohub.ecoitems.furniture.service

import org.bukkit.block.BlockFace
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class FurniturePlacementRulesTest {
    @Test
    fun `step zero only normalises`() =
        assertEquals(350f, FurniturePlacementRules.snapYaw(yaw = -10f, step = 0))

    @Test
    fun `snaps to the nearest step`() =
        assertEquals(90f, FurniturePlacementRules.snapYaw(yaw = 100f, step = 45))

    @Test
    fun `snap wraps 360 to zero`() =
        assertEquals(0f, FurniturePlacementRules.snapYaw(yaw = 359f, step = 90))

    @Test
    fun `north faces 180`() = assertEquals(180f, FurniturePlacementRules.faceYaw(BlockFace.NORTH))

    @Test
    fun `east faces 270`() = assertEquals(270f, FurniturePlacementRules.faceYaw(BlockFace.EAST))

    @Test
    fun `west faces 90`() = assertEquals(90f, FurniturePlacementRules.faceYaw(BlockFace.WEST))

    @Test
    fun `up faces zero`() = assertEquals(0f, FurniturePlacementRules.faceYaw(BlockFace.UP))
}
