package wiki.ecohub.ecoitems.loots.service

import wiki.ecohub.ecoitems.blocks.service.parseIntRange
import java.util.Objects
import java.util.concurrent.ConcurrentHashMap
import kotlin.random.Random
import org.bukkit.Material
import org.bukkit.World
import org.bukkit.block.Biome
import org.bukkit.block.Block
import org.bukkit.entity.Entity
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import wiki.ecohub.config.Config
import wiki.ecohub.config.ViolationContext
import wiki.ecohub.core.plugin.EcoPlugin
import wiki.ecohub.core.registry.KRegistrable
import wiki.ecohub.core.registry.keyOf
import wiki.ecohub.game.block.Blocks
import wiki.ecohub.game.block.lookup.EmptyTestableBlock
import wiki.ecohub.game.block.lookup.TestableBlock
import wiki.ecohub.game.entity.Entities
import wiki.ecohub.game.entity.lookup.EmptyTestableEntity
import wiki.ecohub.game.entity.lookup.TestableEntity
import wiki.ecohub.game.entity.toDispatcher
import wiki.ecohub.game.item.Items
import wiki.ecohub.game.item.lookup.EmptyTestableItem
import wiki.ecohub.game.item.lookup.TestableItem
import wiki.ecohub.rules.condition.Conditions
import wiki.ecohub.rules.holder.EmptyProvidedHolder

enum class LootType {
    BLOCK,
    MOB,
    FISHING;

    companion object {
        fun fromID(id: String): LootType? =
            entries.firstOrNull { it.name.equals(id, ignoreCase = true) }
    }
}

/**
 * Custom loot injected into vanilla gameplay: extra drops from breaking
 * vanilla blocks, killing mobs, or fishing.
 */
class Loot(
    private val plugin: EcoPlugin,
    override val id: String,
    val config: Config
) : KRegistrable {
    val type = LootType.fromID(config.getString("type")) ?: LootType.BLOCK.also {
        plugin.logger.warning("Loot $id has unknown type '${config.getString("type")}' (block, mob, or fishing)")
    }

    /** Block lookup strings or entity types this loot drops from (fishing ignores it). */
    val targets = config.getStrings("targets")
        .map { it.lowercase().removePrefix("minecraft:") }
        .toSet()

    // Only fully resolved target lists are cached: a plugin registering its
    // blocks or entities after the first roll should start matching, not stay
    // broken until the next reload. Each bad key warns once.
    private val warnedTargets: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private var cachedTargetBlocks: List<TestableBlock>? = null
    private var cachedTargetEntities: List<TestableEntity>? = null

    private fun targetBlocks(): List<TestableBlock> {
        cachedTargetBlocks?.let { return it }

        val compiled = targets.mapNotNull { target ->
            Blocks.lookup(target).takeUnless { found -> found is EmptyTestableBlock }
                ?: warnUnknownTarget(target = target, kind = "block")
        }

        return compiled.also { resolved ->
            if (resolved.size == targets.size) {
                cachedTargetBlocks = resolved
            }
        }
    }

    private fun targetEntities(): List<TestableEntity> {
        cachedTargetEntities?.let { return it }

        val compiled = targets.mapNotNull { target ->
            Entities.lookup(target).takeUnless { found -> found is EmptyTestableEntity }
                ?: warnUnknownTarget(target = target, kind = "entity")
        }

        return compiled.also { resolved ->
            if (resolved.size == targets.size) {
                cachedTargetEntities = resolved
            }
        }
    }

    private fun <T> warnUnknownTarget(target: String, kind: String): T? {
        if (warnedTargets.add(target)) {
            plugin.logger.warning("Loot $id has unknown $kind target '$target'")
        }
        return null
    }

    /** The chance for this loot to roll at all, 0-1. */
    val chance = config.getDoubleOrNull("chance") ?: 1.0

    /** Fortune on the tool multiplies amounts (block loot only). */
    val fortune = config.getBool("fortune")

    /** Looting on the killer's weapon adds to amounts, as for vanilla mob drops (mob loot only). */
    val looting = config.getBool("looting")

    val xp = parseIntRange(config.getString("xp"))

    /** Optional biome/world filters (empty = everywhere). */
    val biomes = config.getStrings("biomes")
        .map { it.lowercase().removePrefix("minecraft:") }
        .toSet()

    val worlds = config.getStrings("worlds").map { it.lowercase() }.toSet()

    val items = config.getSubsections("items").mapNotNull { drop ->
        val item = drop.getStringOrNull("item")
        if (item == null) {
            plugin.logger.warning("Loot $id has a drop with no item")
            null
        } else {
            LootItem(
                plugin,
                id,
                item,
                drop.getDoubleOrNull("chance") ?: 1.0,
                parseIntRange(drop.getStringOrNull("amount") ?: "1")
            )
        }
    }

    val conditions = Conditions.compile(
        config.getSubsections("conditions"),
        ViolationContext(plugin, "Loot ID $id")
    )

    init {
        if (targets.isEmpty() && type != LootType.FISHING) {
            plugin.logger.warning("Loot $id has no targets, so it will never drop")
        }
        if (items.isEmpty()) {
            plugin.logger.warning("Loot $id has no items")
        }
    }

    /** Whether this loot rolls successfully for one broken block. */
    fun rollsForBlock(block: Block, player: Player): Boolean {
        if (type != LootType.BLOCK || !Blocks.matchesAny(block, targetBlocks())) {
            return false
        }
        return rolls(block.world, block.biome, player)
    }

    /** Whether this loot rolls successfully for one killed entity. */
    fun rollsForEntity(entity: Entity, player: Player): Boolean {
        val location = entity.location
        val world = location.world
        val isTarget = type == LootType.MOB && targetEntities().any { it.matches(entity) }

        return isTarget && world != null && rolls(world, location.block.biome, player)
    }

    /** Whether this loot rolls successfully for one catch. */
    fun rollsForFishing(world: World, biome: Biome, player: Player): Boolean {
        if (type != LootType.FISHING) {
            return false
        }
        return rolls(world, biome, player)
    }

    private fun rolls(world: World, biome: Biome, player: Player): Boolean {
        val isInWorld = worlds.isEmpty() || world.name.lowercase() in worlds
        val isInBiome = biomes.isEmpty() || keyOf(biome).key in biomes

        return isInWorld && isInBiome && conditions.areMet(player.toDispatcher(), EmptyProvidedHolder) &&
            Random.nextDouble() < chance
    }

    override fun equals(other: Any?): Boolean {
        if (other !is Loot) {
            return false
        }

        return this.id == other.id
    }

    override fun hashCode(): Int = Objects.hash(this.id)

    override fun toString(): String = "Loot{$id}"
}

class LootItem(
    private val plugin: EcoPlugin,
    val lootId: String,
    val item: String,
    val chance: Double,
    val amount: IntRange
) {
    private var cached: TestableItem? = null
    private var warned = false

    /** A fresh stack of this drop, or null if the lookup is invalid. */
    fun toItemStack(): ItemStack? {
        val testable = cached ?: Items.lookup(item)
            .takeUnless { it is EmptyTestableItem }
            ?.also { cached = it }

        if (testable == null) {
            if (!warned) {
                warned = true
                plugin.logger.warning("Loot $lootId drop '$item' is not a valid item")
            }
            return null
        }

        return testable.getItem().takeIf { it.type != Material.AIR }
    }
}
