package com.willfp.ecoitems.api

import com.willfp.ecoitems.api.block.BlocksManager
import com.willfp.ecoitems.api.furniture.FurnitureManager
import com.willfp.ecoitems.api.item.EcoItemsManager
import com.willfp.ecoitems.api.loot.LootManager
import com.willfp.ecoitems.api.material.MaterialsManager
import com.willfp.ecoitems.api.rarity.RaritiesManager
import org.bukkit.Bukkit

/** EcoItems' public API, registered with Bukkit's services manager while EcoItems is enabled. */
interface EcoItemsApi {
    /** Every loaded item, and which item a stack is. */
    val items: EcoItemsManager

    /** Every rarity, and the rarity of an item. */
    val rarities: RaritiesManager

    /** Every material, and the materials on part and modular items. */
    val materials: MaterialsManager

    /** Every custom block, and custom blocks in the world. */
    val blocks: BlocksManager

    /** Placed furniture. */
    val furniture: FurnitureManager

    /** Loot rolled outside the events EcoItems listens to. */
    val loot: LootManager

    /** Glyphs, HUDs, paintings, sounds, dialogs and standalone recipes. */
    val content: EcoItemsContent

    /** Access to the registered API. */
    companion object {
        /**
         * Gets the API from Bukkit's services manager.
         *
         * @return The API.
         * @throws IllegalStateException When EcoItems is not enabled.
         */
        @JvmStatic
        fun get(): EcoItemsApi =
            Bukkit.getServicesManager().load(EcoItemsApi::class.java) ?: error("EcoItems is not enabled")
    }
}
