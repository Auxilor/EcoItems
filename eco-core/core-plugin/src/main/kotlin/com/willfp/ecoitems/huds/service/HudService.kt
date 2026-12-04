package com.willfp.ecoitems.huds.service

import com.willfp.ecoitems.core.registry.ConfigDrivenRegistry

/** Lookups over the loaded huds. */
class HudService(private val registry: ConfigDrivenRegistry<Hud>) {
    fun all(): Collection<Hud> = registry.all()

    fun find(id: String?): Hud? = registry.find(id)
}
