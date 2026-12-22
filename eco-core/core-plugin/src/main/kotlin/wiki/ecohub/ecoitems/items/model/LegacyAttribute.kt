package wiki.ecohub.ecoitems.items.model

/**
 * A pre-components combat stat option, and the vanilla attribute modifier it
 * converts into. The base values are the player's own, which every attribute
 * modifier is applied on top of: https://minecraft.wiki/w/Attribute
 */
class LegacyAttribute private constructor(
    val option: String,
    val type: String,
    val modifierId: String,
    val playerBase: Double
) {
    companion object {
        private val ALL = listOf(
            LegacyAttribute(
                option = "base-damage",
                type = "minecraft:attack_damage",
                modifierId = "minecraft:base_attack_damage",
                playerBase = 1.0
            ),
            LegacyAttribute(
                option = "base-attack-speed",
                type = "minecraft:attack_speed",
                modifierId = "minecraft:base_attack_speed",
                playerBase = 4.0
            ),
            LegacyAttribute(
                option = "base-attack-range",
                type = "minecraft:entity_interaction_range",
                modifierId = "minecraft:base_entity_interaction_range",
                playerBase = 3.0
            )
        )

        /**
         * The legacy options an item sets, as attribute modifier entries. Legacy values are totals,
         * so the modifier is the total minus the player's base value, and it takes over the vanilla
         * modifier's id so it replaces the base item's own value rather than stacking on top of it.
         *
         * An option is skipped when [configured] (the attribute_modifiers component) already sets
         * that attribute, so a half-migrated config doesn't count its damage twice.
         */
        fun modifiers(configured: Any?, totalOf: (String) -> Double?): List<LegacyModifier> {
            val configuredTypes = (configured as? List<*>).orEmpty()
                .asSequence()
                .filterIsInstance<Map<*, *>>()
                .mapNotNull { it["type"]?.toString() }
                .map { if (":" in it) it else "minecraft:$it" }
                .toSet()

            return ALL
                .filter { it.type !in configuredTypes }
                .mapNotNull { attribute ->
                    totalOf(attribute.option)?.let { total -> attribute.modifier(total) }
                }
        }
    }

    private fun modifier(total: Double) = LegacyModifier(
        option,
        mapOf(
            "type" to type,
            "id" to modifierId,
            "amount" to total - playerBase,
            "operation" to "add_value",
            "slot" to "mainhand"
        )
    )
}

/** One converted legacy option and its attribute modifier entry. */
data class LegacyModifier(
    val option: String,
    val modifier: Map<String, Any>
)
