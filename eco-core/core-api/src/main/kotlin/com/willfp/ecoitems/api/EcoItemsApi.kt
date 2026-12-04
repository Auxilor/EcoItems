package com.willfp.ecoitems.api

import com.willfp.ecoitems.api.item.EcoItemsManager
import com.willfp.ecoitems.api.loot.LootManager
import org.bukkit.Bukkit

/** EcoItems' public API, registered with Bukkit's services manager while EcoItems is enabled. */
interface EcoItemsApi {
    /** Every loaded item. */
    val items: EcoItemsManager

    /** Loot rolled outside the events EcoItems listens to. */
    val loot: LootManager

    companion object {
        @JvmStatic
        fun get(): EcoItemsApi =
            Bukkit.getServicesManager().load(EcoItemsApi::class.java) ?: error("EcoItems is not enabled")
    }
}
