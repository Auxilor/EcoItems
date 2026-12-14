package com.willfp.ecoitems.sounds.service

import com.willfp.ecoitems.api.sound.SoundsManager
import com.willfp.ecoitems.core.registry.ConfigDrivenRegistry

/** Lookups over the loaded sounds. */
class SoundService(private val registry: ConfigDrivenRegistry<Sound>) : SoundsManager {
    fun all(): Collection<Sound> = registry.all()

    fun find(id: String?): Sound? = registry.find(id)

    override fun getSounds(): Collection<Sound> = all()

    override fun getSound(id: String): Sound? = find(id)
}
