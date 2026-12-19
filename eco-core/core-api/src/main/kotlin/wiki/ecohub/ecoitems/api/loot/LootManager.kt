package wiki.ecohub.ecoitems.api.loot

import org.bukkit.Location
import org.bukkit.entity.Player

/** Rolls EcoItems loot on demand. */
interface LootManager {
    /**
     * Rolls `fishing` loot as a player fishing at [location] would. The first loot that
     * rolls and yields an item wins.
     *
     * @return The catch, or null to keep the vanilla one.
     */
    fun rollFishing(location: Location, player: Player): FishingRoll?
}
