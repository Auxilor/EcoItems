package wiki.ecohub.ecoitems.paintings.service

import wiki.ecohub.ecoitems.api.painting.Painting as ApiPainting
import java.util.Objects
import wiki.ecohub.config.Config
import wiki.ecohub.core.plugin.EcoPlugin
import wiki.ecohub.core.registry.KRegistrable

private val SIZE_RANGE = 1..16

class Painting(
    private val plugin: EcoPlugin,
    override val id: String,
    val config: Config
) : KRegistrable, ApiPainting {
    /**
     * The texture, a [ns:]path relative to textures/painting/, defaulting to
     * the painting's id. Also the registry asset id.
     */
    override val texture: String = config.getStringOrNull("texture") ?: id

    /** Size in blocks (each block is 16 texture pixels). */
    override val width: Int = (config.getIntOrNull("width") ?: 1).coerceIn(minimumValue = 1, maximumValue = 16)
    override val height: Int = (config.getIntOrNull("height") ?: 1).coerceIn(minimumValue = 1, maximumValue = 16)

    override val title: String? = config.getStringOrNull("title")
    override val author: String? = config.getStringOrNull("author")

    init {
        if (config.getIntOrNull("width") ?: 1 !in SIZE_RANGE || config.getIntOrNull("height") ?: 1 !in SIZE_RANGE) {
            plugin.logger.warning("Painting $id's size must be 1-16 blocks per side; clamped")
        }
    }

    override fun equals(other: Any?): Boolean {
        if (other !is Painting) {
            return false
        }

        return this.id == other.id
    }

    override fun hashCode(): Int = Objects.hash(this.id)

    override fun toString(): String = "Painting{$id}"
}
