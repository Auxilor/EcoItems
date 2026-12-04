package com.willfp.ecoitems.paintings.service

import com.willfp.ecoitems.api.painting.Painting as ApiPainting
import java.util.Objects
import wiki.ecohub.config.Config
import wiki.ecohub.core.plugin.EcoPlugin
import wiki.ecohub.core.registry.KRegistrable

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
    override val width: Int = (config.getIntOrNull("width") ?: 1).coerceIn(1, 16)
    override val height: Int = (config.getIntOrNull("height") ?: 1).coerceIn(1, 16)

    override val title: String? = config.getStringOrNull("title")
    override val author: String? = config.getStringOrNull("author")

    init {
        if ((config.getIntOrNull("width") ?: 1) !in 1..16 || (config.getIntOrNull("height") ?: 1) !in 1..16) {
            plugin.logger.warning("Painting $id's size must be 1-16 blocks per side; clamped")
        }
    }

    override fun equals(other: Any?): Boolean {
        if (other !is Painting) {
            return false
        }

        return this.id == other.id
    }

    override fun hashCode(): Int {
        return Objects.hash(this.id)
    }

    override fun toString(): String {
        return "Painting{$id}"
    }
}
