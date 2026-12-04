package com.willfp.ecoitems.sounds.service

import com.willfp.ecoitems.core.registry.ConfigDrivenRegistry

/** Lookups over the loaded sounds. */
class SoundService(private val registry: ConfigDrivenRegistry<Sound>) {
    fun all(): Collection<Sound> = registry.all()

    fun find(id: String?): Sound? = registry.find(id)
}
