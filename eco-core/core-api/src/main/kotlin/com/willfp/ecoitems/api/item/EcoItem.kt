package com.willfp.ecoitems.api.item

import org.bukkit.NamespacedKey
import org.bukkit.inventory.ItemStack

interface EcoItem {
    /** The item's key, `ecoitems:<id>`. */
    val id: NamespacedKey

    /** A fresh copy of the item. */
    val itemStack: ItemStack
}
