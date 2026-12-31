package wiki.ecohub.ecoitems.pack.service.build

import wiki.ecohub.ecoitems.pack.integration.PackLocation

/**
 * A separate look for an item while it is held, from its hand-texture.
 *
 * Tridents and shields are drawn in 3D, with textures laid out like the
 * vanilla entity textures. Everything else is a flat sprite.
 */
class HandTexture(
    itemId: String,
    val texture: PackLocation,
    shape: HandShape,
    flatParent: String
) {
    val held: HandModel = HandModel(
        PackLocation(namespace = "ecoitems", path = "hand/held/$itemId"),
        shape.heldParent ?: flatParent
    )

    val using: HandModel? = shape.usingParent?.let {
        HandModel(PackLocation(namespace = "ecoitems", path = "hand/using/$itemId"), it)
    }

    val models: List<HandModel> = listOfNotNull(held, using)

    val is3D: Boolean = using != null

    val thrownModelKey: String? = held.location.key.takeIf { shape == HandShape.TRIDENT }
}

class HandModel(
    val location: PackLocation,
    val parent: String
)

enum class HandShape(
    val heldParent: String?,
    val usingParent: String? = null
) {
    TRIDENT("ecoitems:item/template_trident_in_hand", "ecoitems:item/template_trident_throwing"),
    SHIELD("ecoitems:item/template_shield", "ecoitems:item/template_shield_blocking"),
    SPEAR("minecraft:item/spear_in_hand"),
    FLAT(null);

    companion object {
        fun forBase(baseItem: String): HandShape = when {
            baseItem == "trident" -> TRIDENT
            baseItem == "shield" -> SHIELD
            baseItem.endsWith("_spear") -> SPEAR
            else -> FLAT
        }
    }
}
