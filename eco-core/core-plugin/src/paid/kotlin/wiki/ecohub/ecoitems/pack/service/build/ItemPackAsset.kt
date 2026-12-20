package wiki.ecohub.ecoitems.pack.service.build

import wiki.ecohub.ecoitems.pack.integration.PackLocation

import wiki.ecohub.config.Config
import wiki.ecohub.config.toPlainValues
import wiki.ecohub.ecoitems.furniture.service.Furniture
import wiki.ecohub.ecoitems.furniture.service.FurnitureState
import wiki.ecohub.ecoitems.items.service.EcoItem

/**
 * A state's models: either explicit model locations or textures to generate
 * simple models from. Written as <state>-model(s) / <state>-texture(s).
 */
class StateModel(
    val locations: List<PackLocation>,
    val fromTextures: Boolean
) {
    companion object {
        fun parse(config: Config, state: String): Pair<StateModel?, String?> {
            val models = config.getStrings("$state-models")
                .ifEmpty { listOfNotNull(config.getStringOrNull("$state-model")) }
            val textures = config.getStrings("$state-textures")
                .ifEmpty { listOfNotNull(config.getStringOrNull("$state-texture")) }

            val (values, fromTextures) = when {
                models.isNotEmpty() -> models to false
                textures.isNotEmpty() -> textures to true
                else -> return null to null
            }

            val locations = values.map {
                PackLocation.parse(it) ?: return null to "$state value '$it' is not a valid location"
            }

            return StateModel(locations, fromTextures) to null
        }
    }
}

private val OWN_MODEL_KEYS = listOf("texture", "model", "definition")

/**
 * Whether an item's config gives it a complete look, so none is generated from
 * its block, crop or materials. A hand texture only does so in 3D.
 */
val EcoItem.hasOwnLook: Boolean
    get() = OWN_MODEL_KEYS.any { config.getSubsection("item").has(it) } ||
        ItemPackAsset.fromItem(this)?.handTexture?.is3D == true

/**
 * The pack-facing part of an item config: the base texture/model, optional
 * state models (pulling, blocking, ...), and the raw definition escape hatch.
 */
class ItemPackAsset(
    val id: String,
    val texture: PackLocation?,
    val textureParent: String,
    val model: PackLocation?,
    val definition: Config?,
    val states: Map<String, StateModel>,
    val isCrossbow: Boolean,
    val invalid: String?,
    /** Packed RGB dye tint for the base model, from a dyed_color component. */
    val dyeTint: Int? = null,
    val handTexture: HandTexture? = null
) {
    /** The model shown once thrown, which a 3D trident has without asking. */
    val throwingModelKey: String?
        get() = states["throwing"]?.run { locations.first().key } ?: handTexture?.thrownModelKey

    companion object {
        // The convenience state keys and how they compose is decided by
        // ItemDefinitionBuilder; this just parses them.
        private val STATES = listOf(
            "pulling", "charged", "firework", "blocking", "cast", "broken", "damaged", "throwing"
        )

        fun fromItem(item: EcoItem): ItemPackAsset? {
            val itemConfig = item.config.getSubsection("item")

            val texture = itemConfig.getStringOrNull("texture")
            val model = itemConfig.getStringOrNull("model")
            val definition = if (itemConfig.has("definition")) itemConfig.getSubsection("definition") else null

            val states = mutableMapOf<String, StateModel>()
            var invalid: String? = null

            for (state in STATES) {
                val (parsed, problem) = StateModel.parse(itemConfig, state)
                if (problem != null) {
                    invalid = invalid ?: problem
                }
                if (parsed != null) {
                    states[state] = parsed
                }
            }

            val hand = itemConfig.getStringOrNull("hand-texture")

            if (states.isEmpty() && listOfNotNull(texture, model, definition, hand).isEmpty()) {
                return null
            }

            val parsedTexture = texture?.let { PackLocation.parse(it) }
            val parsedModel = model?.let { PackLocation.parse(it) }
            val baseItem = item.itemStack.type.key.key
            val textureParent = itemConfig.getStringOrNull("texture-parent") ?: "generated"
            val handTexture = hand?.let { PackLocation.parse(it) }?.let {
                HandTexture(item.id.key, it, HandShape.forBase(baseItem), textureParent)
            }

            val dyeTint = (itemConfig.getSubsection("components").toPlainValues().let {
                it["minecraft:dyed_color"] ?: it["dyed_color"]
            } as? Number)?.toInt()

            invalid = when {
                texture != null && parsedTexture == null -> "texture '$texture' is not a valid location"
                model != null && parsedModel == null -> "model '$model' is not a valid location"
                hand != null && handTexture == null -> "hand-texture '$hand' is not a valid location"
                texture != null || model != null || definition != null || handTexture?.is3D == true -> invalid
                hand != null -> "hand-texture needs a base texture or model"
                else -> "state models need a base texture or model"
            }

            return ItemPackAsset(
                item.id.key,
                parsedTexture,
                textureParent,
                parsedModel,
                definition,
                states,
                baseItem == "crossbow",
                invalid,
                dyeTint,
                handTexture
            )
        }

        /** A furniture state's alternative look, as its own item asset. */
        fun fromFurnitureState(furniture: Furniture, state: FurnitureState): ItemPackAsset? {
            if (!state.hasAssets) {
                return null
            }

            val texture = state.config.getStringOrNull("texture")
            val model = state.config.getStringOrNull("model")

            val parsedTexture = texture?.let { PackLocation.parse(it) }
            val parsedModel = model?.let { PackLocation.parse(it) }

            val invalid = when {
                texture != null && parsedTexture == null -> "texture '$texture' is not a valid location"
                model != null && parsedModel == null -> "model '$model' is not a valid location"
                else -> null
            }

            return ItemPackAsset(
                "${furniture.id}_state_${state.name}",
                parsedTexture,
                state.config.getStringOrNull("texture-parent") ?: "generated",
                parsedModel,
                null,
                emptyMap(),
                false,
                invalid
            )
        }
    }
}
