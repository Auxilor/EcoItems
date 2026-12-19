package wiki.ecohub.ecoitems.paintings.service

import wiki.ecohub.ecoitems.api.painting.PaintingsManager
import wiki.ecohub.ecoitems.core.registry.ConfigDrivenRegistry

/** Lookups over the loaded paintings. */
class PaintingService(private val registry: ConfigDrivenRegistry<Painting>) : PaintingsManager {
    fun all(): Collection<Painting> = registry.all()

    fun find(id: String?): Painting? = registry.find(id)

    override fun getPaintings(): Collection<Painting> = all()

    override fun getPainting(id: String): Painting? = find(id)
}
