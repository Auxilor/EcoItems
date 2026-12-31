package wiki.ecohub.ecoitems.blocks.integration

import com.sk89q.worldedit.WorldEdit
import com.sk89q.worldedit.bukkit.BukkitAdapter
import com.sk89q.worldedit.extension.input.ParserContext
import com.sk89q.worldedit.extent.clipboard.Clipboard
import com.sk89q.worldedit.extent.clipboard.io.ClipboardFormats
import com.sk89q.worldedit.function.operation.Operations
import com.sk89q.worldedit.internal.registry.InputParser
import com.sk89q.worldedit.math.BlockVector3
import com.sk89q.worldedit.session.ClipboardHolder
import com.sk89q.worldedit.world.block.BaseBlock
import wiki.ecohub.ecoitems.blocks.service.EcoBlockService
import java.io.File
import java.util.stream.Stream
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.Tag
import wiki.ecohub.core.platform.Platform
import wiki.ecohub.core.plugin.EcoPlugin
import wiki.ecohub.game.world.isReachable

private const val CHUNK_SHIFT = 4

/**
 * WorldEdit/FAWE support: `ecoitems:<id>` resolves in block patterns
 * (`//set ecoitems:ruby_block`), and schematics can be pasted (used by
 * saplings). Only [Hook] touches WorldEdit types, so nothing classloads
 * without the plugin present.
 *
 * In `Hook.paste`: on Folia a paste may only write chunks this thread owns
 * (`ownsFootprint`); one straddling a region border waits for a later attempt.
 * With `requireSpace`, every non-air clipboard block must land on something
 * replaceable (`fits`).
 */
class WorldEditIntegration(
    private val plugin: EcoPlugin,
    private val blocks: EcoBlockService
) {
    val present: Boolean by lazy {
        Bukkit.getPluginManager().getPlugin("WorldEdit") != null ||
            Bukkit.getPluginManager().getPlugin("FastAsyncWorldEdit") != null
    }

    fun register() {
        if (!present) {
            return
        }

        runCatching { Hook.register(blocks) }.onFailure {
            plugin.logger.warning("Could not hook into WorldEdit: $it")
        }
    }

    /**
     * Pastes a .schem at a location (air skipped). With [requireSpace], the
     * paste only happens when every non-air block lands on something
     * replaceable (air, plants, leaves); false when blocked or failed.
     */
    fun pasteSchematic(file: File, location: Location, requireSpace: Boolean = false): Boolean {
        if (!present) {
            return false
        }

        return runCatching { Hook.paste(file, location, requireSpace) }.getOrElse { error ->
            plugin.logger.warning("Could not paste ${file.name}: $error")
            false
        }
    }

    private object Hook {
        fun register(blocks: EcoBlockService) {
            WorldEdit.getInstance().blockFactory.register(Parser(blocks))
        }

        fun paste(file: File, location: Location, requireSpace: Boolean): Boolean {
            val clipboard = load(file)
            val canPaste = clipboard != null &&
                ownsFootprint(clipboard, location) &&
                (!requireSpace || fits(clipboard, location))

            if (canPaste) {
                write(clipboard, location)
            }

            return canPaste
        }

        private fun write(clipboard: Clipboard, location: Location) {
            WorldEdit.getInstance().newEditSessionBuilder()
                .world(BukkitAdapter.adapt(location.world))
                .build()
                .use { session ->
                    Operations.complete(
                        ClipboardHolder(clipboard)
                            .createPaste(session)
                            .to(
                                BlockVector3.at(
                                    location.blockX, location.blockY, location.blockZ
                                )
                            )
                            .ignoreAirBlocks(true)
                            .build()
                    )
                }
        }

        private fun ownsFootprint(clipboard: Clipboard, location: Location): Boolean {
            val world = location.world
            val origin = clipboard.origin
            val min = clipboard.region.minimumPoint
            val max = clipboard.region.maximumPoint

            val minX = location.blockX + min.x() - origin.x() shr CHUNK_SHIFT
            val maxX = location.blockX + max.x() - origin.x() shr CHUNK_SHIFT
            val minZ = location.blockZ + min.z() - origin.z() shr CHUNK_SHIFT
            val maxZ = location.blockZ + max.z() - origin.z() shr CHUNK_SHIFT

            return when {
                !Platform.current.isFolia -> true
                world == null -> false
                else -> (minX..maxX).all { chunkX ->
                    (minZ..maxZ).all { chunkZ ->
                        Location(
                            world,
                            (chunkX shl CHUNK_SHIFT).toDouble(),
                            0.0,
                            (chunkZ shl CHUNK_SHIFT).toDouble()
                        ).isReachable()
                    }
                }
            }
        }

        private fun fits(clipboard: Clipboard, location: Location): Boolean {
            val origin = clipboard.origin
            val world = location.world

            return world != null && clipboard.region
                .filterNot { clipboard.getBlock(it).blockType.material.isAir }
                .all { point ->
                    val target = world.getBlockAt(
                        location.blockX + point.x() - origin.x(),
                        location.blockY + point.y() - origin.y(),
                        location.blockZ + point.z() - origin.z()
                    )

                    target.type.isAir ||
                        target.isLiquid ||
                        Tag.LEAVES.isTagged(target.type) ||
                        Tag.REPLACEABLE.isTagged(target.type)
                }
        }

        private fun load(file: File): Clipboard? {
            val format = ClipboardFormats.findByFile(file) ?: return null
            return file.inputStream().use { stream ->
                format.getReader(stream).use { it.read() }
            }
        }

        private class Parser(private val blocks: EcoBlockService) : InputParser<BaseBlock>(WorldEdit.getInstance()) {
            override fun parseFromInput(
                input: String,
                context: ParserContext
            ): BaseBlock? {
                val id = input.removePrefix("ecoitems:").takeIf { it != input }
                val data = id?.let { blocks.getBlock(it.lowercase()) }?.let { blocks.blockData(it) }

                return data?.let { BukkitAdapter.adapt(it).toBaseBlock() }
            }

            override fun getSuggestions(
                input: String,
                context: ParserContext
            ): Stream<String> =
                blocks.getBlocks()
                    .map { "ecoitems:${it.id}" }
                    .filter { it.startsWith(input) }
                    .stream()
        }
    }
}
