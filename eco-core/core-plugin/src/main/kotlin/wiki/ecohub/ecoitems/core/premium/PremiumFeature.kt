package wiki.ecohub.ecoitems.core.premium

/** A feature that only works on the paid version of EcoItems. */
enum class PremiumFeature(val displayName: String) {
    ITEM_LIMIT("Items over the free limit of ${PremiumFeatures.FREE_LIMIT}"),
    RECIPE_LIMIT("Recipes over the free limit of ${PremiumFeatures.FREE_LIMIT}"),
    TEXTURES("Item textures and models"),
    FURNITURE_STATES("Furniture state models"),
    SOUNDS("Custom sounds"),
    PAINTINGS("Custom paintings"),
    GLYPHS("Glyphs"),
    HUDS("HUDs"),
    MATERIALS("Materials"),
    PARTS("Parts"),
    MODULAR_ITEMS("Modular items"),
    KEEP_WHEN_BROKEN("Keep when broken"),
    RAISE_MINING_TIER("The raise_mining_tier effect")
}
