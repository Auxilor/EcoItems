package wiki.ecohub.ecoitems.furniture.service

import wiki.ecohub.ecoitems.core.world.bottomCenter
import wiki.ecohub.ecoitems.core.world.center
import wiki.ecohub.ecoitems.core.persistence.ItemKeys
import wiki.ecohub.ecoitems.furniture.model.FurnitureGeometry
import wiki.ecohub.ecoitems.items.service.EcoItem
import org.bukkit.Material
import org.bukkit.block.Block
import org.bukkit.block.data.type.Light as LightData
import org.bukkit.entity.ArmorStand
import org.bukkit.entity.Display
import org.bukkit.entity.Entity
import org.bukkit.entity.Interaction
import org.bukkit.entity.ItemDisplay
import org.bukkit.persistence.PersistentDataType
import org.bukkit.util.Transformation
import org.joml.Quaternionf
import org.joml.Vector3f

/** Spawns placed furniture: its display, hitboxes, seats, barriers and lights. */
class FurniturePlacer(private val service: FurnitureService) {
    /**
     * Spawns the furniture at the origin block. The caller has already
     * checked space and protection.
     *
     * Offsets (seats, hitboxes, lights) are relative to the block
     * bottom; the display itself spawns at the block center, since
     * item displays render their model centered on the entity.
     *
     * NONE-transform item displays render raw block geometry
     * rotated 180 on Y; correct it to align barrier/seat offsets.
     * Other transforms bake their own rotation - correcting those
     * too would double-rotate (e.g. imported FIXED furniture).
     *
     * displayYaw spins the look only, not collision or hitboxes.
     *
     * Markers have a zero-height hitbox: passengers sit at the
     * stand's exact position, clicks pass through to the
     * furniture, and nothing pokes out of the collision box.
     *
     * Back-references need the base uuid, which only exists after spawn.
     */
    fun place(item: EcoItem, furniture: Furniture, origin: Block, yaw: Float, pitch: Float): PlacedFurniture {
        val cells = PlacedCells(origin, furniture, yaw)
        val quirkYaw = if (furniture.transform == ItemDisplay.ItemDisplayTransform.NONE) yaw + 180f else yaw
        val frontYaw = quirkYaw + furniture.displayYaw.toFloat()

        val base = origin.world.spawn(origin.center, ItemDisplay::class.java) { display ->
            display.setItemStack(item.itemStack)
            display.setRotation(frontYaw, pitch)
            display.applyLook(furniture)
            cells.saveTo(display)
        }
        val interactions = spawnInteractions(furniture, origin, yaw)
        val seats = spawnSeats(furniture, origin, yaw, frontYaw)

        link(base, interactions, seats)
        cells.fill()

        val placed = PlacedFurniture(base, furniture.id, service)
        furniture.defaultState?.let { placed.setState(it) }
        return placed
    }

    private fun ItemDisplay.applyLook(furniture: Furniture) {
        itemDisplayTransform = furniture.transform
        billboard = furniture.billboard
        furniture.brightness?.let { brightness = Display.Brightness(it, FULL_SKY_LIGHT) }
        furniture.viewRange?.let { viewRange = it.toFloat() }
        isPersistent = true

        if (furniture.scale != null || furniture.translation != null) {
            val scale = furniture.scale ?: Triple(1.0, 1.0, 1.0)
            val translation = furniture.translation ?: Triple(0.0, 0.0, 0.0)
            transformation = Transformation(
                Vector3f(translation.first.toFloat(), translation.second.toFloat(), translation.third.toFloat()),
                Quaternionf(),
                Vector3f(scale.first.toFloat(), scale.second.toFloat(), scale.third.toFloat()),
                Quaternionf()
            )
        }

        persistentDataContainer.set(ItemKeys.furniture, PersistentDataType.STRING, furniture.id)
    }

    private fun spawnInteractions(furniture: Furniture, origin: Block, yaw: Float): List<Interaction> =
        furniture.hitboxes.map { hitbox ->
            val (x, z) = FurnitureGeometry.rotate(x = hitbox.x, z = hitbox.z, yaw = yaw)
            origin.world.spawn(
                origin.bottomCenter.add(x, hitbox.y, z),
                Interaction::class.java
            ) { interaction ->
                interaction.interactionWidth = hitbox.width.toFloat()
                interaction.interactionHeight = hitbox.height.toFloat()
                interaction.isPersistent = true
                interaction.persistentDataContainer.set(ItemKeys.furniture, PersistentDataType.STRING, furniture.id)
            }
        }

    private fun spawnSeats(furniture: Furniture, origin: Block, yaw: Float, frontYaw: Float): List<ArmorStand> =
        furniture.seats.map { seat ->
            val (x, z) = FurnitureGeometry.rotate(x = seat.x, z = seat.z, yaw = yaw)
            origin.world.spawn(
                origin.bottomCenter.add(x, seat.y + SIT_HEIGHT, z),
                ArmorStand::class.java
            ) { stand ->
                stand.isMarker = true
                stand.isVisible = false
                stand.isSmall = true
                stand.setGravity(false)
                stand.isInvulnerable = true
                stand.isSilent = true
                stand.isCollidable = false
                stand.isPersistent = true
                stand.setRotation(seat.yaw ?: frontYaw, 0f)
                stand.persistentDataContainer.set(ItemKeys.furniture, PersistentDataType.STRING, furniture.id)
            }
        }

    private fun link(base: ItemDisplay, interactions: List<Entity>, seats: List<Entity>) {
        (interactions + seats).forEach {
            it.persistentDataContainer.set(ItemKeys.furnitureBase, PersistentDataType.STRING, base.uniqueId.toString())
        }
        base.persistentDataContainer.set(
            ItemKeys.furnitureInteractions, PersistentDataType.STRING,
            interactions.joinToString(";") { it.uniqueId.toString() }
        )
        base.persistentDataContainer.set(
            ItemKeys.furnitureSeats, PersistentDataType.STRING,
            seats.joinToString(";") { it.uniqueId.toString() }
        )
    }

    companion object {
        // Seat offsets follow the convention imported setups use: y = 0 is
        // the natural sitting height on a chair-height cushion (~0.6 above
        // the block bottom), so imported seat vectors work verbatim.
        private const val SIT_HEIGHT = 0.6
        private const val FULL_SKY_LIGHT = 15

        fun placeLight(block: Block, level: Int) {
            if (!block.type.isAir && block.type != Material.LIGHT) {
                return
            }

            val data = Material.LIGHT.createBlockData() as LightData
            data.level = level
            block.blockData = data
        }
    }
}
