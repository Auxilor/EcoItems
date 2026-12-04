package com.willfp.ecoitems.api.item

interface EcoItemsManager {
    fun getItems(): Collection<EcoItem>

    /** The item with this id (without the `ecoitems:` namespace). */
    fun getItem(id: String): EcoItem?
}
