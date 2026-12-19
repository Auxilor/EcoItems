package wiki.ecohub.ecoitems.blocks.service

import wiki.ecohub.ecoitems.core.world.center
import wiki.ecohub.ecoitems.api.event.EcoBlockDropEvent
import wiki.ecohub.ecoitems.core.event.EventDispatcher
import wiki.ecohub.ecoitems.items.service.EcoItemService
import kotlin.random.Random
import org.bukkit.Location
import org.bukkit.block.Block
import org.bukkit.enchantments.Enchantment
import org.bukkit.entity.ExperienceOrb
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import wiki.ecohub.core.plugin.EcoPlugin
import wiki.ecohub.game.drop.DropQueue
import wiki.ecohub.game.drop.LibreforgeDrops
import wiki.ecohub.rules.trigger.DropCause
import wiki.ecohub.rules.trigger.DropContext

/** Where a drop happens and who causes it. */
data class DropSite(
    val location: Location,
    val tool: ItemStack?,
    val player: Player?,
    val block: Block? = null,
    val blockId: String? = null
)

/**
 * Rolls and delivers the drops of custom blocks, crops and furniture.
 *
 * In `deliver`: Player breaks go through libreforge's drop pipeline: the drop effects
 * (multiply_drops, cancel_drops, autosmelt, ...) and the block_item_drop
 * trigger never see custom blocks otherwise, since suppressing the
 * vanilla drop means BlockDropItemEvent never fires. The pipeline pushes
 * through a DropQueue, so telekinesis still applies.
 *
 * In `deliver`: eco's queue centers the location itself; hand it the corner.
 *
 * In `deliver`: Furniture isn't a block, so it stays out of the block drop pipeline -
 * a DropQueue still gives it telekinesis.
 *
 * In `canHarvest`: Environmental destruction (explosions, water) bypasses tool
 * requirements, like vanilla TNT mining.
 *
 * `rollDrops`: One roll of a drop table: the items it yields and the xp it grants.
 */
class BlockDropService(
    private val plugin: EcoPlugin,
    private val items: EcoItemService,
    private val blocks: () -> EcoBlockService,
    private val events: EventDispatcher
) {
    /**
     * Drops for a broken custom block, honoring tool/tier/silk/fortune.
     * Player breaks push through eco's DropQueue (telekinesis and the rest
     * of the eco series hook it); environmental breaks drop in-world.
     * Stackable blocks roll their drops once per stacked item; crops drop
     * by growth stage.
     *
     * Stacked blocks roll once per stacked item, but deliver as one break so
     * the drop pipeline runs (and its trigger fires) a single time.
     */
    fun dropItems(placed: PlacedBlock, worldBlock: Block, tool: ItemStack?, player: Player? = null) {
        val block = placed.block

        if (!canHarvest(block, tool)) {
            return
        }

        val site = DropSite(worldBlock.center, tool, player, worldBlock, block.id)
        val self = items.find(block.id)?.itemStack
        val crop = block.crop
        if (crop != null) {
            val mature = placed.orientation >= crop.stages.lastIndex
            spawnDrops(if (mature) crop.drops else crop.immatureDrops, self, site) {
                plugin.logger.warning("Crop ${block.id} drop '$it' is not a valid item")
            }
            return
        }

        spawnDrops(block.drops, self, site, placed.stackSize) {
            plugin.logger.warning("Block ${block.id} drop '$it' is not a valid item")
        }
    }

    /**
     * The drops for a break of [worldBlock] with [tool] that something other
     * than a player makes, such as a minion, rolled without dropping anything,
     * or null if it is not a custom block. A null [tool] ignores tool
     * requirements. Fires [EcoBlockDropEvent] with no player.
     */
    fun dropsFor(worldBlock: Block, tool: ItemStack?): List<ItemStack>? {
        val placed = blocks().at(worldBlock)

        return when {
            placed == null -> null
            !canHarvest(placed.block, tool) -> emptyList()
            else -> harvest(worldBlock, placed, tool)
        }
    }

    private fun harvest(worldBlock: Block, placed: PlacedBlock, tool: ItemStack?): List<ItemStack> {
        val block = placed.block
        val self = items.find(block.id)?.itemStack
        val crop = block.crop
        val rolls = if (crop != null) {
            val drops = if (placed.orientation >= crop.stages.lastIndex) crop.drops else crop.immatureDrops
            listOf(rollDrops(drops, self, tool) {})
        } else {
            (1..placed.stackSize).map { rollDrops(block.drops, self, tool) {} }
        }

        val event = EcoBlockDropEvent(
            worldBlock,
            block.id,
            null,
            tool,
            rolls.flatMap { it.first }.toMutableList(),
            rolls.sumOf { it.second }
        )
        return if (events.dispatch(event)) event.items else emptyList()
    }

    /** Shared drop pipeline for blocks and furniture; [pipeline] off keeps furniture out of block drops. */
    fun spawnDrops(
        drops: BlockDrops?,
        self: ItemStack?,
        site: DropSite,
        rolls: Int = 1,
        pipeline: Boolean = true,
        onInvalid: (String) -> Unit = {}
    ) {
        val dropped = mutableListOf<ItemStack>()
        var xp = 0

        repeat(rolls) {
            val rolled = rollDrops(drops, self, site.tool, onInvalid)
            dropped += rolled.first
            xp += rolled.second
        }

        if (site.block != null && site.blockId != null) {
            val event = EcoBlockDropEvent(site.block, site.blockId, site.player, site.tool, dropped, xp)
            if (!events.dispatch(event)) {
                return
            }
            deliver(event.items, event.xp, site, pipeline)
            return
        }

        deliver(dropped, xp, site, pipeline)
    }

    private fun deliver(dropped: List<ItemStack>, xp: Int, site: DropSite, pipeline: Boolean) {
        val player = site.player

        when {
            player != null && pipeline -> LibreforgeDrops.dropAll(
                dropped,
                DropCause.BLOCK,
                DropContext(player = player, block = site.block, tool = site.tool),
                site.location.block.location,
                xp
            )

            player != null -> DropQueue(player)
                .addItems(dropped)
                .addXP(xp)
                .setLocation(site.location.block.location)
                .push()

            else -> dropNaturally(dropped, xp, site)
        }
    }

    private fun dropNaturally(dropped: List<ItemStack>, xp: Int, site: DropSite) {
        val world = site.location.world
        if (world != null) {
            dropped.forEach { world.dropItemNaturally(site.location, it) }
            if (xp > 0) {
                world.spawn(site.location, ExperienceOrb::class.java).experience = xp
            }
        }
    }

    private fun rollDrops(
        drops: BlockDrops?,
        self: ItemStack?,
        tool: ItemStack?,
        onInvalid: (String) -> Unit
    ): Pair<List<ItemStack>, Int> {
        val silk = drops != null && drops.silkTouch &&
            tool != null && tool.containsEnchantment(Enchantment.SILK_TOUCH)

        return if (drops == null || silk) {
            listOfNotNull(self) to 0
        } else {
            val fortune = if (drops.fortune) tool?.getEnchantmentLevel(Enchantment.FORTUNE) ?: 0 else 0
            val rolled = drops.items.filter { Random.nextDouble() <= it.chance }.mapNotNull { drop ->
                rollItem(drop, fortune, onInvalid)
            }
            val xp = if (drops.xp.isEmpty()) 0 else drops.xp.random().coerceAtLeast(0)

            rolled to xp
        }
    }

    private fun rollItem(drop: BlockDropItem, fortune: Int, onInvalid: (String) -> Unit): ItemStack? {
        val stack = drop.toItemStack()
        if (stack == null) {
            onInvalid(drop.item)
        }

        return stack?.apply {
            val base = if (drop.amount.isEmpty()) 1 else drop.amount.random()
            val multiplier = if (fortune > 0) Random.nextInt(from = 1, until = fortune + 2) else 1
            amount = (base * multiplier).coerceIn(minimumValue = 1, maximumValue = maxStackSize)
        }
    }

    private fun canHarvest(block: EcoBlock, tool: ItemStack?): Boolean {
        val name = tool?.run { type.name }
        val minimum = block.minimumTier
        val tier = name?.let { toolName ->
            TIERS.entries.firstOrNull { toolName.startsWith(it.key.uppercase()) }?.value
        } ?: -1

        return when {
            block.correctTools.isEmpty() || name == null -> true
            block.correctTools.none { name.endsWith("_$it") || name == it } -> false
            minimum == null -> true
            else -> tier >= TIERS.getOrDefault(minimum, 0)
        }
    }

    private companion object {
        // Gold mines fast but harvests at wood tier, like vanilla.
        val TIERS = mapOf(
            "wooden" to 0, "golden" to 0, "stone" to 1,
            "iron" to 2, "diamond" to 3, "netherite" to 4
        )
    }
}
