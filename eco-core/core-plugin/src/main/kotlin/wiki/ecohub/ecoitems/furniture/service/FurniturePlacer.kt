package wiki.ecohub.ecoitems.furniture.service

import wiki.ecohub.ecoitems.core.world.bottomCenter
import wiki.ecohub.ecoitems.core.world.center
import wiki.ecohub.ecoitems.core.persistence.ItemKeys
import wiki.ecohub.ecoitems.furniture.model.FurnitureGeometry
import wiki.ecohub.ecoitems.items.service.EcoItem
import kotlin.math.roundToInt
import org.bukkit.Material
import org.bukkit.block.Block
import org.bukkit.block.data.type.Light as LightData
import org.bukkit.entity.ArmorStand
import org.bukkit.entity.Display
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
        val world = origin.world
        val center = origin.bottomCenter
        val displayLocation = origin.center

        val barrierCells = furniture.barriers.map { cell ->
            val (x, z) = FurnitureGeometry.rotate(x = cell.x.toDouble(), z = cell.z.toDouble(), yaw = yaw)
            origin.getRelative(x.roundToInt(), cell.y, z.roundToInt())
        }
        val lightCells = furniture.lights.map { light ->
            val (x, z) = FurnitureGeometry.rotate(x = light.x.toDouble(), z = light.z.toDouble(), yaw = yaw)
            origin.getRelative(x.roundToInt(), light.y, z.roundToInt()) to light.level
        }

        val quirkYaw = if (furniture.transform == ItemDisplay.ItemDisplayTransform.NONE) yaw + 180f else yaw
        val frontYaw = quirkYaw + furniture.displayYaw.toFloat()

        val base = world.spawn(displayLocation, ItemDisplay::class.java) { display ->
            display.setItemStack(item.itemStack)
            display.itemDisplayTransform = furniture.transform
            display.billboard = furniture.billboard
            furniture.brightness?.let { display.brightness = Display.Brightness(it, 15) }
            furniture.viewRange?.let { display.viewRange = it.toFloat() }
            display.isPersistent = true
            display.setRotation(frontYaw, pitch)

            if (furniture.scale != null || furniture.translation != null) {
                val scale = furniture.scale ?: Triple(1.0, 1.0, 1.0)
                val translation = furniture.translation ?: Triple(0.0, 0.0, 0.0)
                display.transformation = Transformation(
                    Vector3f(translation.first.toFloat(), translation.second.toFloat(), translation.third.toFloat()),
                    Quaternionf(),
                    Vector3f(scale.first.toFloat(), scale.second.toFloat(), scale.third.toFloat()),
                    Quaternionf()
                )
            }

            val pdc = display.persistentDataContainer
            pdc.set(ItemKeys.furniture, PersistentDataType.STRING, furniture.id)
            pdc.set(ItemKeys.furnitureBarriers, PersistentDataType.STRING, barrierCells.joinToString(";") {
                "${it.x - origin.x},${it.y - origin.y},${it.z - origin.z}"
            })
            pdc.set(ItemKeys.furnitureLights, PersistentDataType.STRING, lightCells.joinToString(";") {
                "${it.first.x - origin.x},${it.first.y - origin.y},${it.first.z - origin.z}"
            })
        }

        val interactions = furniture.hitboxes.map { hitbox ->
            val (x, z) = FurnitureGeometry.rotate(x = hitbox.x, z = hitbox.z, yaw = yaw)
            world.spawn(
                center.clone().add(x, hitbox.y, z),
                Interaction::class.java
            ) { interaction ->
                interaction.interactionWidth = hitbox.width.toFloat()
                interaction.interactionHeight = hitbox.height.toFloat()
                interaction.isPersistent = true
                interaction.persistentDataContainer.set(ItemKeys.furniture, PersistentDataType.STRING, furniture.id)
            }
        }

        val seats = furniture.seats.map { seat ->
            val (x, z) = FurnitureGeometry.rotate(x = seat.x, z = seat.z, yaw = yaw)
            world.spawn(
                center.clone().add(x, seat.y + SIT_HEIGHT, z),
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

        for (cell in barrierCells) {
            cell.type = Material.BARRIER
        }
        for ((cell, level) in lightCells) {
            placeLight(cell, level)
        }

        val placed = PlacedFurniture(base, furniture.id, service)
        furniture.defaultState?.let { placed.setState(it) }
        return placed
    }

    companion object {
        // Seat offsets follow the convention imported setups use: y = 0 is
        // the natural sitting height on a chair-height cushion (~0.6 above
        // the block bottom), so imported seat vectors work verbatim.
        private const val SIT_HEIGHT = 0.6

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
