package com.willfp.ecoitems.api.sound

interface SoundsManager {
    fun getSounds(): Collection<CustomSound>

    fun getSound(id: String): CustomSound?
}
