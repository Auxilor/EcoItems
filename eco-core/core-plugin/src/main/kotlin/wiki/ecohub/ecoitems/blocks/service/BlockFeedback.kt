package wiki.ecohub.ecoitems.blocks.service

import wiki.ecohub.ecoitems.core.world.center
import org.bukkit.GameMode
import org.bukkit.Material
import org.bukkit.Particle
import org.bukkit.SoundCategory
import org.bukkit.block.Block
import org.bukkit.entity.Player
import org.bukkit.event.block.Action
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.ItemStack

private const val BONEMEAL_PARTICLES = 12
private const val BONEMEAL_SPREAD = 0.3

/** Bone meal in the main hand, right-clicked on [block]. */
data class BoneMealUse(val item: ItemStack, val block: Block)

/** The bone meal use this event is, or null when it is anything else. */
fun PlayerInteractEvent.boneMealUse(): BoneMealUse? {
    val boneMeal = item?.takeIf { it.type == Material.BONE_MEAL }
    val block = clickedBlock
    val isMainHandClick = action == Action.RIGHT_CLICK_BLOCK && hand == EquipmentSlot.HAND

    return if (isMainHandClick && boneMeal != null && block != null) BoneMealUse(boneMeal, block) else null
}

/**
 * Takes one of [item] unless in creative, then swings the main hand. Spigot does not send the new amount
 * to the player when the click was cancelled, so the inventory is sent.
 */
fun Player.useOne(item: ItemStack) {
    if (gameMode != GameMode.CREATIVE) {
        item.amount -= 1
        updateInventory()
    }
    swingMainHand()
}

/** Vanilla's bonemeal feedback: happy villager particles and the bone meal sound. */
fun Block.showBonemealed() {
    world.spawnParticle(
        Particle.HAPPY_VILLAGER,
        center,
        BONEMEAL_PARTICLES,
        BONEMEAL_SPREAD,
        BONEMEAL_SPREAD,
        BONEMEAL_SPREAD
    )
    world.playSound(center, "minecraft:item.bone_meal.use", SoundCategory.BLOCKS, 1.0f, 1.0f)
}
