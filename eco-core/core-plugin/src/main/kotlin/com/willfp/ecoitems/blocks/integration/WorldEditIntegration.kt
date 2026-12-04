package com.willfp.ecoitems.blocks.integration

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
import com.willfp.ecoitems.blocks.service.EcoBlockService
import java.io.File
import java.util.stream.Stream
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.Tag
import wiki.ecohub.core.platform.Platform
import wiki.ecohub.core.plugin.EcoPlugin
import wiki.ecohub.game.world.isReachable

/**
 * WorldEdit/FAWE support: `ecoitems:<id>` resolves in block patterns
 * (`//set ecoitems:ruby_block`), and schematics can be pasted (used by
 * saplings). Only [Hook] touches WorldEdit types, so nothing classloads
 * without the plugin present.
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

        return runCatching { Hook.paste(file, location, requireSpace) }.getOrElse {
            plugin.logger.warning("Could not paste ${file.name}: $it")
            false
        }
    }

    /** The schematic's size as (width, height, length), or null unreadable. */
    fun schematicSize(file: File): Triple<Int, Int, Int>? {
        if (!present) {
            return null
        }

        return runCatching { Hook.size(file) }.getOrNull()
    }

    private object Hook {
        fun register(blocks: EcoBlockService) {
            WorldEdit.getInstance().blockFactory.register(Parser(blocks))
        }

        fun paste(file: File, location: Location, requireSpace: Boolean): Boolean {
            val clipboard = load(file) ?: return false

            // On Folia a paste may only write chunks this thread owns; one
            // straddling a region border waits for a later attempt.
            if (!ownsFootprint(clipboard, location)) {
                return false
            }

            if (requireSpace && !fits(clipboard, location)) {
                return false
            }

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
            return true
        }

        fun size(file: File): Triple<Int, Int, Int>? {
            val clipboard = load(file) ?: return null
            val dimensions = clipboard.dimensions
            return Triple(dimensions.x(), dimensions.y(), dimensions.z())
        }

        /** Whether this thread owns every chunk the paste would write. */
        private fun ownsFootprint(clipboard: Clipboard, location: Location): Boolean {
            if (!Platform.current.isFolia) {
                return true
            }

            val world = location.world ?: return false
            val origin = clipboard.origin
            val min = clipboard.region.minimumPoint
            val max = clipboard.region.maximumPoint

            val minX = (location.blockX + min.x() - origin.x()) shr 4
            val maxX = (location.blockX + max.x() - origin.x()) shr 4
            val minZ = (location.blockZ + min.z() - origin.z()) shr 4
            val maxZ = (location.blockZ + max.z() - origin.z()) shr 4

            for (chunkX in minX..maxX) {
                for (chunkZ in minZ..maxZ) {
                    if (!Location(world, (chunkX shl 4).toDouble(), 0.0, (chunkZ shl 4).toDouble()).isReachable()) {
                        return false
                    }
                }
            }

            return true
        }

        /** Every non-air clipboard block must land on something replaceable. */
        private fun fits(
            clipboard: Clipboard,
            location: Location
        ): Boolean {
            val origin = clipboard.origin
            val world = location.world ?: return false

            for (point in clipboard.region) {
                if (clipboard.getBlock(point).blockType.material.isAir) {
                    continue
                }

                val target = world.getBlockAt(
                    location.blockX + point.x() - origin.x(),
                    location.blockY + point.y() - origin.y(),
                    location.blockZ + point.z() - origin.z()
                )

                val replaceable = target.type.isAir ||
                    target.isLiquid ||
                    Tag.LEAVES.isTagged(target.type) ||
                    Tag.REPLACEABLE.isTagged(target.type)
                if (!replaceable) {
                    return false
                }
            }

            return true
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
                val id = input.removePrefix("ecoitems:")
                if (id == input) {
                    return null
                }

                val block = blocks.getBlock(id.lowercase()) ?: return null
                val data = blocks.blockData(block) ?: return null

                return BukkitAdapter.adapt(data).toBaseBlock()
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
