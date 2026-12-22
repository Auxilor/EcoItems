package wiki.ecohub.ecoitems.pack.integration

import wiki.ecohub.ecoitems.core.world.center
import wiki.ecohub.ecoitems.blocks.service.BlockPlacements
import wiki.ecohub.ecoitems.blocks.service.BlockSoundState
import wiki.ecohub.ecoitems.blocks.service.EcoBlockService
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import org.bukkit.GameEvent
import org.bukkit.Material
import org.bukkit.SoundCategory
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.BlockBreakEvent
import org.bukkit.event.block.BlockDamageAbortEvent
import org.bukkit.event.block.BlockDamageEvent
import org.bukkit.event.block.BlockPlaceEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.event.world.GenericGameEvent
import wiki.ecohub.core.plugin.EcoPlugin
import wiki.ecohub.core.scheduler.EcoTask

private const val FALL_VOLUME = 0.5
private const val STEP_VOLUME = 0.15
private const val FALL_PITCH = 0.75
private const val HIT_INTERVAL_TICKS = 4L
private const val HIT_VOLUME = 0.25
private const val HIT_PITCH = 0.5

/**
 * The pack silences block.wood.* (the sounds the note block backing would
 * trigger client-side), so the server replays them: vanilla wood blocks get
 * the replayable copies, custom blocks get their configured sounds. Only
 * active when the pack was built with the silence entries.
 */
class BlockSoundsListener(
    private val plugin: EcoPlugin,
    private val blocks: EcoBlockService,
    private val placements: BlockPlacements,
    private val sounds: BlockSoundState
) : Listener {
    private val woodPlaceSound = Material.OAK_PLANKS.createBlockData().soundGroup.placeSound
    private val hitLoops = ConcurrentHashMap<UUID, EcoTask>()

    /**
     * Players only: mobs stepping everywhere would be a lot of lookups.
     */
    @EventHandler(ignoreCancelled = true)
    fun onStepOrFall(event: GenericGameEvent) {
        val isStepOrFall = event.event == GameEvent.STEP || event.event == GameEvent.HIT_GROUND
        if (sounds.remapActive && isStepOrFall && event.entity is Player) {
            val block = event.location.block.let {
                if (it.type.isAir) it.getRelative(BlockFace.DOWN) else it
            }
            val fall = event.event == GameEvent.HIT_GROUND

            footstepSound(block, fall)?.let { sound ->
                play(
                    block = block,
                    sound = sound,
                    volume = if (fall) FALL_VOLUME else STEP_VOLUME,
                    pitch = if (fall) FALL_PITCH else 1.0
                )
            }
        }
    }

    private fun footstepSound(block: Block, fall: Boolean): String? {
        val placed = blocks.blockAt(block)
        val custom = placed?.block?.sounds?.run { if (fall) this.fall else step }
        val wood = if (fall) "minecraft:block.wood.fall" else "minecraft:block.wood.step"

        return if (placed == null) {
            wood.takeIf { isWood(block) }
        } else {
            custom ?: wood.takeIf { placed.block.backing.material == Material.NOTE_BLOCK }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onVanillaWoodPlace(event: BlockPlaceEvent) {
        if (!sounds.remapActive || placements.placing) return
        val block = event.blockPlaced
        if (blocks.blockAt(block) != null || !isWood(block)) return

        play(block = block, sound = "minecraft:block.wood.place", volume = 1.0, pitch = 0.8)
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onVanillaWoodBreak(event: BlockBreakEvent) {
        if (!sounds.remapActive) return
        val block = event.block
        if (blocks.blockAt(block) != null || !isWood(block)) return

        play(block = block, sound = "minecraft:block.wood.break", volume = 1.0, pitch = 0.8)
    }

    /** The client's mining hit loop is silenced too - replay it. */
    @EventHandler(ignoreCancelled = true)
    fun onStartMining(event: BlockDamageEvent) {
        val block = event.block
        val placed = blocks.blockAt(block)
        val sound = when {
            !sounds.remapActive || event.instaBreak -> null
            placed != null -> placed.block.sounds?.hit
                ?: "minecraft:block.wood.hit".takeIf { placed.block.backing.material == Material.NOTE_BLOCK }
            else -> "minecraft:block.wood.hit".takeIf { isWood(block) }
        }

        if (sound != null) {
            stopHitLoop(event.player)
            hitLoops[event.player.uniqueId] =
                plugin.scheduler.atLocation(block.location).runTimer(HIT_INTERVAL_TICKS, HIT_INTERVAL_TICKS) {
                    play(block = block, sound = sound, volume = HIT_VOLUME, pitch = HIT_PITCH)
                }
        }
    }

    @EventHandler
    fun onAbortMining(event: BlockDamageAbortEvent) {
        stopHitLoop(event.player)
    }

    @EventHandler(priority = EventPriority.MONITOR)
    fun onBreakBlock(event: BlockBreakEvent) {
        stopHitLoop(event.player)
    }

    @EventHandler
    fun onQuit(event: PlayerQuitEvent) {
        stopHitLoop(event.player)
    }

    private fun stopHitLoop(player: Player) {
        hitLoops.remove(player.uniqueId)?.cancel()
    }

    private fun isWood(block: Block): Boolean =
        block.type != Material.NOTE_BLOCK &&
            block.blockData.soundGroup.placeSound == woodPlaceSound

    private fun play(block: Block, sound: String, volume: Double, pitch: Double) {
        block.world.playSound(
            block.center,
            sounds.remap(sound),
            SoundCategory.BLOCKS,
            volume.toFloat(),
            pitch.toFloat()
        )
    }
}
