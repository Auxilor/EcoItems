package com.willfp.ecoitems.core.persistence

import java.util.UUID
import org.bukkit.NamespacedKey
import wiki.ecohub.core.platform.namespacedKeyOf

/** Every persistent data key EcoItems writes on items, entities, blocks and chunks, in one place. */
object ItemKeys {
    /** The id of the EcoItem a stack is. */
    val item: NamespacedKey = namespacedKeyOf("ecoitems", "item")

    /** The EcoWeapons key an item id was stored under before EcoItems replaced it. */
    val legacyItem: NamespacedKey = namespacedKeyOf("ecoweapons", "weapon")

    /** The config's display-name at build time, so updates can tell a config default from a player rename. */
    val baseDisplayName: NamespacedKey = namespacedKeyOf("ecoitems", "base-display-name")

    /** The config's lore at build time, so updates can tell config lore from lore another plugin added/changed. */
    val baseLore: NamespacedKey = namespacedKeyOf("ecoitems", "base-lore")

    /**
     * The config's lore at build time as components, so updates can compare exactly.
     *
     * [baseLore] holds the same lore as legacy strings, which cannot represent
     * everything a component can, so comparing against it reports lore as changed
     * when only its representation differs.
     */
    val baseLoreComponents: NamespacedKey = namespacedKeyOf("ecoitems", "base-lore-components")

    /**
     * The config's armor trim (material:pattern) at build time, so updates can tell a config trim
     * from an applied one.
     */
    val baseTrim: NamespacedKey = namespacedKeyOf("ecoitems", "base-trim")

    /** The id of the rarity set on a stack, overriding its configured rarity. */
    val rarity: NamespacedKey = namespacedKeyOf("ecoitems", "rarity")

    /** The id of the material a part is made from. */
    val partMaterial: NamespacedKey = namespacedKeyOf("ecoitems", "part_material")

    /** The materials of a modular item, as `slot=material` pairs. */
    val modularMaterials: NamespacedKey = namespacedKeyOf("ecoitems", "modular_materials")

    /** The lowest tier a modular item mines at, whatever its materials. */
    val minimumMiningTier: NamespacedKey = namespacedKeyOf("ecoitems", "minimum_mining_tier")

    /** Set on a projectile fired from a broken keep-when-broken item. */
    val firedFromBroken: NamespacedKey = namespacedKeyOf("ecoitems", "fired_from_broken")

    /** The transient attribute modifier that rescales mining speed on custom blocks. */
    val blockHardness: NamespacedKey = namespacedKeyOf("ecoitems", "block_hardness")

    /** Planted crop positions in a chunk. */
    val crops: NamespacedKey = namespacedKeyOf("ecoitems", "crops")

    /** Planted sapling positions in a chunk. */
    val saplings: NamespacedKey = namespacedKeyOf("ecoitems", "saplings")

    /** The furniture id on a placement's base display, hitboxes and seats. */
    val furniture: NamespacedKey = namespacedKeyOf("ecoitems", "furniture")

    /** The base display's uuid, on a placement's hitboxes and seats. */
    val furnitureBase: NamespacedKey = namespacedKeyOf("ecoitems", "furniture-base")

    val furnitureBarriers: NamespacedKey = namespacedKeyOf("ecoitems", "furniture-barriers")

    val furnitureLights: NamespacedKey = namespacedKeyOf("ecoitems", "furniture-lights")

    val furnitureSeats: NamespacedKey = namespacedKeyOf("ecoitems", "furniture-seats")

    val furnitureInteractions: NamespacedKey = namespacedKeyOf("ecoitems", "furniture-interactions")

    val furnitureState: NamespacedKey = namespacedKeyOf("ecoitems", "furniture-state")

    val furnitureDoorOpen: NamespacedKey = namespacedKeyOf("ecoitems", "furniture-door-open")

    /** Shared furniture storage contents. */
    val furnitureStorage: NamespacedKey = namespacedKeyOf("ecoitems", "furniture-storage")

    /** One player's personal furniture storage contents. */
    fun personalFurnitureStorage(player: UUID): NamespacedKey =
        namespacedKeyOf("ecoitems", "furniture-storage-$player")
}
