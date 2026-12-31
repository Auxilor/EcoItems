package wiki.ecohub.ecoitems.items.service

import wiki.ecohub.ecoitems.core.persistence.ItemKeys
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.trim.ArmorTrim
import org.bukkit.persistence.PersistentDataType
import wiki.ecohub.ui.text.toComponent
import wiki.ecohub.ui.text.toLegacy

/** Separator joining lore lines for [ItemKeys.baseLore]; lore lines never contain the null character. */
const val LORE_SEPARATOR = "\u0000"

/**
 * Round-trips through a component, so a hex colour read back from item meta (`§x§E§5...`)
 * matches the same colour as formatted from config (`§x§e§5...`).
 */
fun String.normalizeFormatting(): String = toComponent().toLegacy()

/**
 * True if the stack's name differs from the config name it was built with, e.g. a lookup `name:` or an anvil rename.
 */
@Suppress("DEPRECATION")
val ItemStack.isRenamed: Boolean
    get() {
        val meta = itemMeta ?: return false
        val baseline = meta.persistentDataContainer.get(ItemKeys.baseDisplayName, PersistentDataType.STRING)
            ?: return false
        return meta.hasDisplayName() && meta.displayName.normalizeFormatting() != baseline.normalizeFormatting()
    }

fun ArmorTrim.encoded(): String = "${material.key}:${pattern.key}"

fun List<Component>.encoded(): String =
    joinToString(LORE_SEPARATOR) { GsonComponentSerializer.gson().serialize(it) }
