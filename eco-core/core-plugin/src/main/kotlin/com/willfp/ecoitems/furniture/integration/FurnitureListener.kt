package com.willfp.ecoitems.furniture.integration

import com.willfp.ecoitems.api.event.FurnitureBreakEvent
import com.willfp.ecoitems.api.event.FurniturePlaceEvent
import com.willfp.ecoitems.core.content.ContentEvent
import com.willfp.ecoitems.core.worldguard.WorldGuardFlags
import com.willfp.ecoitems.furniture.model.FurnitureGeometry
import com.willfp.ecoitems.furniture.service.Furniture
import com.willfp.ecoitems.furniture.service.FurniturePlacementRules
import com.willfp.ecoitems.furniture.service.PlacedFurniture
import kotlin.math.roundToInt
import org.bukkit.GameMode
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
import org.bukkit.util.BoundingBox
import wiki.ecohub.core.plugin.EcoPlugin
import wiki.ecohub.provider.protection.ExternalAntigriefService

class FurnitureListener(
    private val plugin: EcoPlugin,
    private val services: FurnitureListenerServices
) : Listener {
    private val furnitureService = services.furniture

    /**
     * True while dispatching our own synthetic place/break events on this
     * thread; per thread, as Folia regions dispatch them concurrently.
     */
    private val mutating = ThreadLocal.withInitial { false }

    // Not ignoreCancelled: denied block use (custom blocks/furniture) still
    // allows item use, which is what placement is.
    @EventHandler(priority = EventPriority.HIGH)
    fun onPlace(event: PlayerInteractEvent) {
        if (event.action != Action.RIGHT_CLICK_BLOCK || event.hand != EquipmentSlot.HAND) {
            return
        }
        if (event.useItemInHand() == Event.Result.DENY) {
            return
        }

        val item = event.item ?: return
        val ecoItem = services.items.itemOf(item) ?: return
        val furniture = ecoItem.furniture ?: return
        val against = event.clickedBlock ?: return
        val player = event.player

        if (!player.isSneaking && against.type.isInteractable &&
            services.blocks.at(against) == null
        ) {
            return
        }

        val face = event.blockFace
        val allowed = when (face) {
            BlockFace.UP -> furniture.floor
            BlockFace.DOWN -> furniture.ceiling
            else -> furniture.wall
        }
        if (!allowed) {
            return
        }

        val target = if (FurniturePlacementRules.isReplaceable(against)) against else against.getRelative(face)
        if (!FurniturePlacementRules.isReplaceable(target)) {
            return
        }

        event.setCancelled(true)

        val yaw = when (face) {
            // Player yaw directly makes the model front face the player.
            BlockFace.UP, BlockFace.DOWN ->
                FurniturePlacementRules.snapYaw(player.location.yaw, furniture.effectiveRotationStep)
            else -> FurniturePlacementRules.faceYaw(face)
        }

        // All collision cells need to be free.
        val origin = target
        val blocked = furniture.barriers.any { cell ->
            val (x, z) = FurnitureGeometry.rotate(cell.x.toDouble(), cell.z.toDouble(), yaw)
            val block = origin.getRelative(x.roundToInt(), cell.y, z.roundToInt())
            !FurniturePlacementRules.isReplaceable(block) || player.boundingBox.overlaps(BoundingBox.of(block))
        }
        if (blocked) {
            return
        }

        if (!ExternalAntigriefService.canPlaceBlock(player, target)) {
            return
        }

        if (!services.placements.passesPlacementCooldown(player)) {
            return
        }

        val placeEvent = BlockPlaceEvent(target, target.state, against, item, player, true, event.hand!!)
        mutating.set(true)
        try {
            plugin.server.pluginManager.callEvent(placeEvent)
        } finally {
            mutating.set(false)
        }
        val placeAllowed = !placeEvent.isCancelled && placeEvent.canBuild() &&
            services.events.dispatch(FurniturePlaceEvent(origin, ecoItem.id.key, player))
        if (!placeAllowed) {
            return
        }

        val placed = services.placer.place(ecoItem, furniture, origin, yaw, 0f)
        services.connections.update(placed)

        if (player.gameMode != GameMode.CREATIVE) {
            item.amount -= 1
        }
        player.swingMainHand()
        furniture.effects.dispatch(ContentEvent.PLACE, player, origin.location.add(0.5, 0.5, 0.5))
        playSound(origin, furniture, furniture.sounds?.place ?: "minecraft:block.wood.place")
    }

    /** Attacking the furniture (via its interaction hitbox) breaks it. */
    @EventHandler(ignoreCancelled = true)
    fun onAttack(event: EntityDamageByEntityEvent) {
        val placed = furnitureService.fromEntity(event.entity) ?: return
        event.isCancelled = true

        val player = event.damager as? Player ?: return
        placed.furniture?.effects?.dispatch(
            if (player.isSneaking) ContentEvent.SHIFT_PUNCH else ContentEvent.PUNCH,
            player,
            placed.base.location
        )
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
        placed.furniture?.effects?.dispatch(
            if (event.player.isSneaking) ContentEvent.SHIFT_PUNCH else ContentEvent.PUNCH,
            event.player,
            placed.base.location
        )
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
        mutating.set(true)
        try {
            plugin.server.pluginManager.callEvent(breakEvent)
        } finally {
            mutating.set(false)
        }
        if (breakEvent.isCancelled || !services.events.dispatch(FurnitureBreakEvent(placed.base, placed.id, player))) {
            return
        }

        placed.furniture?.effects?.dispatch(ContentEvent.BREAK, player, placed.base.location)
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
        handleInteract(placed, event.player)
    }

    @EventHandler(ignoreCancelled = true)
    fun onInteractBarrier(event: PlayerInteractEvent) {
        if (event.action != Action.RIGHT_CLICK_BLOCK || event.hand != EquipmentSlot.HAND) {
            return
        }

        val block = event.clickedBlock ?: return
        if (block.type != Material.BARRIER || event.player.isSneaking) {
            return
        }

        val placed = furnitureService.atBarrier(block) ?: return
        event.setCancelled(true)
        handleInteract(placed, event.player)
    }

    private fun handleInteract(placed: PlacedFurniture, player: Player) {
        if (!services.worldGuard.test(player, placed.base.location, WorldGuardFlags.FURNITURE_INTERACT)) {
            return
        }

        val effects = placed.furniture?.effects

        if (player.isSneaking) {
            effects?.dispatch(ContentEvent.SHIFT_RIGHT_CLICK, player, placed.base.location)
            return
        }

        effects?.dispatch(ContentEvent.RIGHT_CLICK, player, placed.base.location)

        placed.furniture?.door?.let { door ->
            placed.toggleDoor(door)
            return
        }

        placed.furniture?.storage?.let { storage ->
            if (services.worldGuard.test(player, placed.base.location, WorldGuardFlags.FURNITURE_STORAGE)) {
                services.storage.openStorage(placed, storage, player)
            }
            return
        }

        if (!services.worldGuard.test(player, placed.base.location, WorldGuardFlags.FURNITURE_SIT)) {
            return
        }

        if (placed.sit(player)) {
            effects?.dispatch(ContentEvent.SIT, player, placed.base.location)
            return
        }

        val furniture = placed.furniture
        if (furniture?.toggleableLights == true) {
            placed.toggleLights()
        }

        if (furniture != null && furniture.states.isNotEmpty() && furniture.cycleStatesOnClick) {
            placed.cycleState()
        }
    }

    private fun playSound(block: Block, furniture: Furniture?, sound: String) {
        block.world.playSound(
            block.location.add(0.5, 0.5, 0.5),
            services.sounds.remap(sound),
            SoundCategory.BLOCKS,
            furniture?.sounds?.volume?.toFloat() ?: 1.0f,
            furniture?.sounds?.pitch?.toFloat() ?: 0.8f
        )
    }
}
