package com.willfp.ecoitems.dialogs.service

import com.willfp.ecoitems.core.registry.ConfigDrivenRegistry

/** Lookups over the loaded dialogs. */
class DialogService(private val registry: ConfigDrivenRegistry<EcoDialog>) {
    fun all(): Collection<EcoDialog> = registry.all()

    fun find(id: String?): EcoDialog? = registry.find(id)
}
