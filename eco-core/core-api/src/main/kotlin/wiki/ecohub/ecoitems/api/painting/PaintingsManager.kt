package wiki.ecohub.ecoitems.api.painting

/** Looks up custom paintings. */
interface PaintingsManager {
    /** Every loaded painting. */
    fun getPaintings(): Collection<Painting>

    /** The painting with this id; null when none is loaded. */
    fun getPainting(id: String): Painting?
}
