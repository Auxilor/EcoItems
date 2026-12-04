package com.willfp.ecoitems.blocks.service

import com.willfp.ecoitems.api.event.EcoBlockDropEvent
import com.willfp.ecoitems.core.event.EventDispatcher
import com.willfp.ecoitems.items.service.EcoItemService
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

/** Rolls and delivers the drops of custom blocks, crops and furniture. */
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
     */
    fun dropItems(placed: PlacedBlock, worldBlock: Block, tool: ItemStack?, player: Player? = null) {
        val block = placed.block

        if (!canHarvest(block, tool)) {
            return
        }

        val site = DropSite(worldBlock.location.add(0.5, 0.5, 0.5), tool, player, worldBlock, block.id)
        val self = items.find(block.id)?.itemStack
        val crop = block.crop
        if (crop != null) {
            val mature = placed.orientation >= crop.stages.lastIndex
            spawnDrops(if (mature) crop.drops else crop.immatureDrops, self, site) {
                plugin.logger.warning("Crop ${block.id} drop '$it' is not a valid item")
            }
            return
        }

        // Stacked blocks roll once per stacked item, but deliver as one break so
        // the drop pipeline runs (and its trigger fires) a single time.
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
        val placed = blocks().at(worldBlock) ?: return null
        val block = placed.block

        if (!canHarvest(block, tool)) {
            return emptyList()
        }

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

        // Player breaks go through libreforge's drop pipeline: the drop effects
        // (multiply_drops, cancel_drops, autosmelt, ...) and the block_item_drop
        // trigger never see custom blocks otherwise, since suppressing the
        // vanilla drop means BlockDropItemEvent never fires. The pipeline pushes
        // through a DropQueue, so telekinesis still applies.
        if (player != null && pipeline) {
            LibreforgeDrops.dropAll(
                dropped,
                DropCause.BLOCK,
                DropContext(player = player, block = site.block, tool = site.tool),
                // eco's queue centers the location itself; hand it the corner.
                site.location.block.location,
                xp
            )
            return
        }

        // Furniture isn't a block, so it stays out of the block drop pipeline -
        // a DropQueue still gives it telekinesis.
        if (player != null) {
            DropQueue(player)
                .addItems(dropped)
                .addXP(xp)
                .setLocation(site.location.block.location)
                .push()
            return
        }

        val world = site.location.world ?: return
        dropped.forEach { world.dropItemNaturally(site.location, it) }
        if (xp > 0) {
            world.spawn(site.location, ExperienceOrb::class.java).experience = xp
        }
    }

    /** One roll of a drop table: the items it yields and the xp it grants. */
    private fun rollDrops(
        drops: BlockDrops?,
        self: ItemStack?,
        tool: ItemStack?,
        onInvalid: (String) -> Unit
    ): Pair<List<ItemStack>, Int> {
        val silk = drops != null && drops.silkTouch &&
            tool != null && tool.containsEnchantment(Enchantment.SILK_TOUCH)

        if (drops == null || silk) {
            return listOfNotNull(self) to 0
        }

        val fortune = if (drops.fortune) tool?.getEnchantmentLevel(Enchantment.FORTUNE) ?: 0 else 0
        val rolled = drops.items.filter { Random.nextDouble() <= it.chance }.mapNotNull { drop ->
            val stack = drop.toItemStack()
            if (stack == null) {
                onInvalid(drop.item)
            }
            stack?.apply {
                var amount = if (drop.amount.isEmpty()) 1 else drop.amount.random()
                if (fortune > 0) {
                    amount *= Random.nextInt(1, fortune + 2)
                }
                this.amount = amount.coerceIn(1, maxStackSize)
            }
        }

        val xp = if (drops.xp.isEmpty()) 0 else drops.xp.random().coerceAtLeast(0)
        return rolled to xp
    }

    private fun canHarvest(block: EcoBlock, tool: ItemStack?): Boolean {
        if (block.correctTools.isEmpty()) {
            return true
        }

        // Environmental destruction (explosions, water) bypasses tool
        // requirements, like vanilla TNT mining.
        val name = tool?.type?.name ?: return true
        if (block.correctTools.none { name.endsWith("_$it") || name == it }) {
            return false
        }

        val minimum = block.minimumTier ?: return true
        val tier = TIERS.entries.firstOrNull { name.startsWith(it.key.uppercase()) }?.value ?: -1
        return tier >= (TIERS[minimum] ?: 0)
    }

    private companion object {
        // Gold mines fast but harvests at wood tier, like vanilla.
        val TIERS = mapOf(
            "wooden" to 0, "golden" to 0, "stone" to 1,
            "iron" to 2, "diamond" to 3, "netherite" to 4
        )
    }
}
