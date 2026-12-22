package wiki.ecohub.ecoitems.furniture.integration

import wiki.ecohub.ecoitems.blocks.service.useOne
import wiki.ecohub.ecoitems.core.world.center
import wiki.ecohub.ecoitems.api.event.FurnitureBreakEvent
import wiki.ecohub.ecoitems.api.event.FurniturePlaceEvent
import wiki.ecohub.ecoitems.core.content.ContentEvent
import wiki.ecohub.ecoitems.furniture.model.FurnitureGeometry
import wiki.ecohub.ecoitems.furniture.service.Furniture
import wiki.ecohub.ecoitems.furniture.service.FurniturePlacementRules
import wiki.ecohub.ecoitems.furniture.service.PlacedFurniture
import wiki.ecohub.ecoitems.items.service.EcoItem
import kotlin.math.roundToInt
import org.bukkit.Material
import org.bukkit.SoundCategory
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.entity.Player
import org.bukkit.event.Event
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.Action
import org.bukkit.event.block.BlockBreakEvent
import org.bukkit.event.block.BlockDamageEvent
import org.bukkit.event.block.BlockPlaceEvent
import org.bukkit.event.entity.EntityDamageByEntityEvent
import org.bukkit.event.player.PlayerInteractEntityEvent
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.ItemStack
import org.bukkit.util.BoundingBox
import wiki.ecohub.core.plugin.EcoPlugin
import wiki.ecohub.provider.protection.ExternalAntigriefService

private const val DEFAULT_PITCH = 0.8f

/**
 * `targetFor`: Where the furniture would go when placed against the clicked block, or
 * null when it can't go there. Interactable blocks open instead unless the player sneaks.
 *
 * In `place`: Player yaw directly makes the model front face the player. All
 * collision cells need to be free.
 *
 * `mutating`: True while dispatching our own synthetic place/break events on this
 * thread; per thread, as Folia regions dispatch them concurrently.
 */
class FurnitureListener(
    private val plugin: EcoPlugin,
    private val services: FurnitureListenerServices
) : Listener {
    private val furnitureService = services.furniture

    private val mutating = ThreadLocal.withInitial { false }

    private val interactions = FurnitureInteractions(services)

    /** The item placing a piece of furniture, what it places, and who places it with which hand. */
    private data class FurniturePlacement(
        val item: ItemStack,
        val ecoItem: EcoItem,
        val furniture: Furniture,
        val player: Player,
        val hand: EquipmentSlot
    )

    /**
     * Not ignoreCancelled: denied block use (custom blocks/furniture) still
     * allows item use, which is what placement is.
     */
    @EventHandler(priority = EventPriority.HIGH)
    fun onPlace(event: PlayerInteractEvent) {
        val isUsingItem = event.action == Action.RIGHT_CLICK_BLOCK &&
            event.hand == EquipmentSlot.HAND &&
            event.useItemInHand() != Event.Result.DENY
        val item = event.item?.takeIf { isUsingItem }
        val ecoItem = item?.let { services.items.itemOf(it) }
        val furniture = ecoItem?.furniture
        val placement = if (item != null && furniture != null) {
            FurniturePlacement(item, ecoItem, furniture, event.player, event.hand ?: EquipmentSlot.HAND)
        } else {
            null
        }
        val against = event.clickedBlock
        val target = if (placement != null && against != null) targetFor(event, placement.furniture, against) else null

        if (placement != null && against != null && target != null) {
            event.setCancelled(true)
            place(placement, target, against, event.blockFace)
        }
    }

    private fun targetFor(event: PlayerInteractEvent, furniture: Furniture, against: Block): Block? {
        val face = event.blockFace
        val opensInstead = !event.player.isSneaking && against.type.isInteractable &&
            services.blocks.blockAt(against) == null
        val isAllowedOnFace = when {
            face == BlockFace.UP -> furniture.floor
            face == BlockFace.DOWN -> furniture.ceiling
            else -> furniture.wall
        }
        val target = if (FurniturePlacementRules.isReplaceable(against)) against else against.getRelative(face)

        return target.takeIf { !opensInstead && isAllowedOnFace && FurniturePlacementRules.isReplaceable(it) }
    }

    private fun place(placement: FurniturePlacement, target: Block, against: Block, face: BlockFace) {
        val furniture = placement.furniture
        val player = placement.player
        val yaw = if (face == BlockFace.UP || face == BlockFace.DOWN) {
            FurniturePlacementRules.snapYaw(player.location.yaw, furniture.effectiveRotationStep)
        } else {
            FurniturePlacementRules.faceYaw(face)
        }
        val isBlocked = furniture.barriers.any { cell ->
            val (x, z) = FurnitureGeometry.rotate(x = cell.x.toDouble(), z = cell.z.toDouble(), yaw = yaw)
            val block = target.getRelative(x.roundToInt(), cell.y, z.roundToInt())
            !FurniturePlacementRules.isReplaceable(block) || player.boundingBox.overlaps(BoundingBox.of(block))
        }
        val isPermitted = !isBlocked &&
            ExternalAntigriefService.canPlaceBlock(player, target) &&
            services.placements.passesPlacementCooldown(player)
        val placeEvent = BlockPlaceEvent(target, target.state, against, placement.item, player, true, placement.hand)

        if (isPermitted) {
            dispatchSynthetic(placeEvent)
        }

        val isPlaced = isPermitted && !placeEvent.isCancelled && placeEvent.canBuild() &&
            services.events.dispatch(FurniturePlaceEvent(target, placement.ecoItem.id.key, player))

        if (isPlaced) {
            val placed = services.placer.place(placement.ecoItem, furniture, target, yaw, 0f)
            services.connections.update(placed)

            player.useOne(placement.item)
            furniture.effects.dispatch(ContentEvent.PLACE, player, target.center)
            playSound(target, furniture, furniture.sounds?.place ?: "minecraft:block.wood.place")
        }
    }

    private fun dispatchSynthetic(event: Event) {
        mutating.set(true)
        try {
            plugin.server.pluginManager.callEvent(event)
        } finally {
            mutating.set(false)
        }
    }

    /** Attacking the furniture (via its interaction hitbox) breaks it. */
    @EventHandler(ignoreCancelled = true)
    fun onAttack(event: EntityDamageByEntityEvent) {
        val placed = furnitureService.fromEntity(event.entity) ?: return
        event.isCancelled = true

        val player = event.damager as? Player ?: return
        placed.furniture?.run {
            effects.dispatch(
                if (player.isSneaking) ContentEvent.SHIFT_PUNCH else ContentEvent.PUNCH,
                player,
                placed.base.location
            )
        }
        breakFurniture(placed, player)
    }

    /**
     * Barriers are unbreakable in survival, so mining never progresses -
     * insta-break them when they belong to furniture. The break then lands
     * in onBarrierBreak below.
     */
    @EventHandler(ignoreCancelled = true)
    fun onBarrierDamage(event: BlockDamageEvent) {
        val placed = furnitureService.atBarrier(event.block) ?: return
        placed.furniture?.run {
            effects.dispatch(
                if (event.player.isSneaking) ContentEvent.SHIFT_PUNCH else ContentEvent.PUNCH,
                event.player,
                placed.base.location
            )
        }
        event.instaBreak = true
    }

    /** Breaking a collision barrier breaks the furniture. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    fun onBarrierBreak(event: BlockBreakEvent) {
        if (mutating.get()) {
            return
        }

        val placed = furnitureService.atBarrier(event.block) ?: return
        event.isCancelled = true
        breakFurniture(placed, event.player)
    }

    private fun breakFurniture(placed: PlacedFurniture, player: Player) {
        val block = placed.base.location.block

        if (!ExternalAntigriefService.canBreakBlock(player, block)) {
            return
        }

        val breakEvent = BlockBreakEvent(block, player)
        dispatchSynthetic(breakEvent)

        if (breakEvent.isCancelled || !services.events.dispatch(FurnitureBreakEvent(placed.base, placed.id, player))) {
            return
        }

        placed.furniture?.run { effects.dispatch(ContentEvent.BREAK, player, placed.base.location) }
        playSound(
            block,
            placed.furniture,
            placed.furniture?.sounds?.breakSound ?: "minecraft:block.wood.break"
        )
        placed.remove(player, drop = true)
    }

    @EventHandler
    fun onInteractEntity(event: PlayerInteractEntityEvent) {
        if (event.hand != EquipmentSlot.HAND) {
            return
        }

        val placed = furnitureService.fromEntity(event.rightClicked) ?: return
        event.setCancelled(true)
        interactions.interact(placed, event.player)
    }

    @EventHandler(ignoreCancelled = true)
    fun onInteractBarrier(event: PlayerInteractEvent) {
        val isRightClick = event.action == Action.RIGHT_CLICK_BLOCK && event.hand == EquipmentSlot.HAND
        val block = event.clickedBlock?.takeIf {
            isRightClick && it.type == Material.BARRIER && !event.player.isSneaking
        }
        val placed = block?.let { furnitureService.atBarrier(it) }

        if (placed != null) {
            event.setCancelled(true)
            interactions.interact(placed, event.player)
        }
    }

    private fun playSound(block: Block, furniture: Furniture?, sound: String) {
        block.world.playSound(
            block.center,
            services.sounds.remap(sound),
            SoundCategory.BLOCKS,
            furniture?.sounds?.run { volume.toFloat() } ?: 1.0f,
            furniture?.sounds?.run { pitch.toFloat() } ?: DEFAULT_PITCH
        )
    }
}
