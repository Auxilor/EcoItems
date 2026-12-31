package wiki.ecohub.ecoitems.loots.service

import wiki.ecohub.ecoitems.api.loot.FishingRoll
import wiki.ecohub.ecoitems.api.loot.LootManager
import wiki.ecohub.ecoitems.core.registry.ConfigDrivenRegistry
import kotlin.math.roundToInt
import kotlin.random.Random
import org.bukkit.Location
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack

/** Lookups over the loaded loot tables, and rolling them. */
class LootService(private val registry: ConfigDrivenRegistry<Loot>) : LootManager {
    fun all(): Collection<Loot> = registry.all()

    /**
     * Rolls `fishing` loot as a player fishing at [location] would; for catches that never fire a
     * `PlayerFishEvent`, such as a fishing minion's. The first loot that rolls and yields an item wins.
     *
     * @return The catch, or null to keep the vanilla one.
     */
    override fun rollFishing(location: Location, player: Player): FishingRoll? {
        val world = location.world ?: return null
        val biome = location.block.biome

        return all().asSequence()
            .filter { it.rollsForFishing(world, biome, player) }
            .firstNotNullOfOrNull { loot ->
                rollItems(loot).firstOrNull()?.let { item ->
                    FishingRoll(item, if (loot.xp.isEmpty()) 0 else loot.xp.random().coerceAtLeast(0))
                }
            }
    }

    /**
     * One roll of [loot]'s items, with [fortune] multiplying their amounts and [looting] adding up to its level to
     * each, as vanilla does.
     */
    fun rollItems(loot: Loot, fortune: Int = 0, looting: Int = 0): List<ItemStack> = loot.items
        .filter { Random.nextDouble() <= it.chance }
        .mapNotNull { drop ->
            drop.toItemStack()?.apply {
                var rolled = (if (drop.amount.isEmpty()) 1 else drop.amount.random()).coerceAtMost(maxStackSize)
                if (fortune > 0) {
                    rolled *= Random.nextInt(from = 1, until = fortune + 2)
                }
                if (looting > 0) {
                    rolled += (looting * Random.nextFloat()).roundToInt()
                }
                amount = rolled.coerceIn(minimumValue = 1, maximumValue = maxStackSize)
            }
        }
}
