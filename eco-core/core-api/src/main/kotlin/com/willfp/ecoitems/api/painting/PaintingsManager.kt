package com.willfp.ecoitems.api.painting

interface PaintingsManager {
    fun getPaintings(): Collection<Painting>

    fun getPainting(id: String): Painting?
}
