package wiki.ecohub.ecoitems.core.persistence

import java.util.UUID
import org.bukkit.NamespacedKey
import wiki.ecohub.core.platform.namespacedKeyOf

/** Every persistent data key EcoItems writes on items, entities, blocks and chunks, in one place. */
object ItemKeys {
    /** The id of the EcoItem a stack is. */
    val item: NamespacedKey = namespacedKeyOf(namespace = "ecoitems", key = "item")

    /** The EcoWeapons key an item id was stored under before EcoItems replaced it. */
    val legacyItem: NamespacedKey = namespacedKeyOf(namespace = "ecoweapons", key = "weapon")

    /** The config's display-name at build time, so updates can tell a config default from a player rename. */
    val baseDisplayName: NamespacedKey = namespacedKeyOf(namespace = "ecoitems", key = "base-display-name")

    /** The config's lore at build time, so updates can tell config lore from lore another plugin added/changed. */
    val baseLore: NamespacedKey = namespacedKeyOf(namespace = "ecoitems", key = "base-lore")

    /**
     * The config's lore at build time as components, so updates can compare exactly.
     *
     * [baseLore] holds the same lore as legacy strings, which cannot represent
     * everything a component can, so comparing against it reports lore as changed
     * when only its representation differs.
     */
    val baseLoreComponents: NamespacedKey = namespacedKeyOf(namespace = "ecoitems", key = "base-lore-components")

    /**
     * The config's armor trim (material:pattern) at build time, so updates can tell a config trim
     * from an applied one.
     */
    val baseTrim: NamespacedKey = namespacedKeyOf(namespace = "ecoitems", key = "base-trim")

    /** The id of the rarity set on a stack, overriding its configured rarity. */
    val rarity: NamespacedKey = namespacedKeyOf(namespace = "ecoitems", key = "rarity")

    /** The id of the material a part is made from. */
    val partMaterial: NamespacedKey = namespacedKeyOf(namespace = "ecoitems", key = "part_material")

    /** The materials of a modular item, as `slot=material` pairs. */
    val modularMaterials: NamespacedKey = namespacedKeyOf(namespace = "ecoitems", key = "modular_materials")

    /** The lowest tier a modular item mines at, whatever its materials. */
    val minimumMiningTier: NamespacedKey = namespacedKeyOf(namespace = "ecoitems", key = "minimum_mining_tier")

    /** Set on a projectile fired from a broken keep-when-broken item. */
    val firedFromBroken: NamespacedKey = namespacedKeyOf(namespace = "ecoitems", key = "fired_from_broken")

    /** The transient attribute modifier that rescales mining speed on custom blocks. */
    val blockHardness: NamespacedKey = namespacedKeyOf(namespace = "ecoitems", key = "block_hardness")

    /** Planted crop positions in a chunk. */
    val crops: NamespacedKey = namespacedKeyOf(namespace = "ecoitems", key = "crops")

    /** Planted sapling positions in a chunk. */
    val saplings: NamespacedKey = namespacedKeyOf(namespace = "ecoitems", key = "saplings")

    /** The furniture id on a placement's base display, hitboxes and seats. */
    val furniture: NamespacedKey = namespacedKeyOf(namespace = "ecoitems", key = "furniture")

    /** The base display's uuid, on a placement's hitboxes and seats. */
    val furnitureBase: NamespacedKey = namespacedKeyOf(namespace = "ecoitems", key = "furniture-base")

    val furnitureBarriers: NamespacedKey = namespacedKeyOf(namespace = "ecoitems", key = "furniture-barriers")

    val furnitureLights: NamespacedKey = namespacedKeyOf(namespace = "ecoitems", key = "furniture-lights")

    val furnitureSeats: NamespacedKey = namespacedKeyOf(namespace = "ecoitems", key = "furniture-seats")

    val furnitureInteractions: NamespacedKey = namespacedKeyOf(namespace = "ecoitems", key = "furniture-interactions")

    val furnitureState: NamespacedKey = namespacedKeyOf(namespace = "ecoitems", key = "furniture-state")

    val furnitureDoorOpen: NamespacedKey = namespacedKeyOf(namespace = "ecoitems", key = "furniture-door-open")

    /** Shared furniture storage contents. */
    val furnitureStorage: NamespacedKey = namespacedKeyOf(namespace = "ecoitems", key = "furniture-storage")

    /** One player's personal furniture storage contents. */
    fun personalFurnitureStorage(player: UUID): NamespacedKey =
        namespacedKeyOf(namespace = "ecoitems", key = "furniture-storage-$player")
}
