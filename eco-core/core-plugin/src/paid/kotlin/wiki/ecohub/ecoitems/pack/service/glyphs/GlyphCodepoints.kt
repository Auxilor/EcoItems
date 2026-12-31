package wiki.ecohub.ecoitems.pack.service.glyphs

import wiki.ecohub.ecoitems.glyphs.service.Glyph
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import wiki.ecohub.config.readConfig
import wiki.ecohub.core.plugin.EcoPlugin

/**
 * A glyph with its assigned codepoints: one frame for static glyphs, several
 * (plus a reset and offset codepoint) for animated ones.
 */
class AssignedGlyph(
    val glyph: Glyph,
    val frames: List<Int>,
    val reset: Int?,
    val offsetChar: Int?
)

private const val HEX = 16

private const val STATIC_BASE = 0xA800
private const val ANIMATED_BASE = 0xE800

private const val ANIMATED_CAP = 0xF850

private const val ANIMATION_EXTRA_CODEPOINTS = 2

private const val HEX_DIGITS = 4

private fun Int.hex(): String = toString(HEX).uppercase().padStart(HEX_DIGITS, '0')

/**
 * Assigns stable codepoints to glyphs, persisted to glyph-codepoints.yml so
 * glyphs keep rendering in old chat/signs/lore across reloads and config
 * reordering. Assignments for deleted glyphs are kept, so re-adding a glyph
 * restores its old codepoint.
 *
 * `ANIMATED_CAP` is exclusive; shift chars live from there. A reset and an
 * offset codepoint follow an animation's frames (`ANIMATION_EXTRA_CODEPOINTS`).
 *
 * Auto assignments start off the 0xA410+ region imported packs commonly
 * auto-assign from, so imported explicit chars don't fight them. Existing
 * persisted assignments are unaffected (persisted always wins).
 */
object GlyphCodepoints {
    /**
     * Explicit chars always win and are never persisted. Auto-assigned
     * glyphs don't care which char they hold, so an explicit char evicts
     * any auto assignment sitting on it (common after migrations - other
     * plugins assign from the same private-use region).
     *
     * Codepoints used by imported packs' fonts: new assignments route
     * around them. Existing assignments are kept for stability, but a
     * collision means the imported pack's character wins in the merged
     * font, so warn about it.
     */
    fun assign(
        plugin: EcoPlugin,
        glyphs: Collection<Glyph>,
        reserved: Set<Int> = emptySet()
    ): Map<String, AssignedGlyph> {
        val file = plugin.dataFolder.resolve("glyph-codepoints.yml")
        val assigner = CodepointAssigner(plugin, reserved)

        if (file.exists()) {
            assigner.load(file)
        }

        val assigned = assigner.assignAll(glyphs)

        if (assigner.isDirty) {
            assigner.save(file)
        }

        return assigned
    }
}

/**
 * One run of codepoint assignment: the persisted assignments, the codepoints in
 * use, and whether anything changed that needs saving.
 *
 * `claimExplicit`: the glyph's id and codepoint, or null if another explicit glyph already holds it.
 *
 * In `assignAnimated`: a contiguous block of frames + reset + offset.
 */
private class CodepointAssigner(private val plugin: EcoPlugin, private val reserved: Set<Int>) {
    private val staticAssignments = sortedMapOf<String, Int>()
    private val animatedAssignments = sortedMapOf<String, IntRange>()
    private val used: MutableSet<Int> = ConcurrentHashMap.newKeySet()

    var isDirty = false
        private set

    fun load(file: File) {
        val config = file.readConfig()
        for (id in config.getSubsection("glyphs").getKeys(false)) {
            staticAssignments[id] = config.getString("glyphs.$id").toInt(HEX)
        }
        for (id in config.getSubsection("animations").getKeys(false)) {
            val (start, end) = config.getString("animations.$id").split("-")
            animatedAssignments[id] = start.toInt(HEX)..end.toInt(HEX)
        }
    }

    fun assignAll(glyphs: Collection<Glyph>): Map<String, AssignedGlyph> {
        used.addAll(staticAssignments.values)
        animatedAssignments.values.forEach { used.addAll(it) }

        val explicit = glyphs.mapNotNull { glyph ->
            glyph.configuredChar?.let { claimExplicit(glyph, it.codePointAt(0)) }
        }.toMap()

        used.addAll(reserved)

        return glyphs.sortedBy { it.id }.mapNotNull { glyph ->
            val animation = glyph.animation
            if (animation == null) assignStatic(glyph, explicit[glyph.id]) else assignAnimated(glyph, animation.frames)
        }.associateBy { it.glyph.id }
    }

    private fun claimExplicit(glyph: Glyph, codepoint: Int): Pair<String, Int>? {
        staticAssignments.remove(glyph.id)?.let { stale ->
            used.remove(stale)
            isDirty = true
        }

        for (holder in staticAssignments.filterValues { it == codepoint }.keys) {
            plugin.logger.info("Glyph ${glyph.id} has explicit char ${codepoint.hex()}; reassigning auto glyph $holder")
            staticAssignments.remove(holder)
            used.remove(codepoint)
            isDirty = true
        }
        for ((holder, range) in animatedAssignments.filterValues { codepoint in it }) {
            plugin.logger.info(
                "Glyph ${glyph.id} has explicit char ${codepoint.hex()}; reassigning animated glyph $holder"
            )
            animatedAssignments.remove(holder)
            used.removeAll(range.toSet())
            isDirty = true
        }

        val isFree = used.add(codepoint)
        if (!isFree) {
            plugin.logger.warning(
                "Glyph ${glyph.id} has char ${codepoint.hex()} which another glyph's explicit char " +
                    "already uses; skipping it"
            )
        }

        return if (isFree) glyph.id to codepoint else null
    }

    private fun assignStatic(glyph: Glyph, explicit: Int?): AssignedGlyph {
        val persisted = staticAssignments[glyph.id]
        val codepoint = explicit ?: persisted ?: nextFree(STATIC_BASE).also { fresh ->
            staticAssignments[glyph.id] = fresh
            used.add(fresh)
            isDirty = true
        }

        if (explicit != null || persisted != null) {
            warnIfReserved(glyph, listOf(codepoint))
        }

        return AssignedGlyph(glyph, listOf(codepoint), null, null)
    }

    private fun assignAnimated(glyph: Glyph, frameCount: Int): AssignedGlyph? {
        val needed = frameCount + ANIMATION_EXTRA_CODEPOINTS
        val persisted = animatedAssignments[glyph.id]?.takeIf { it.count() >= needed }
        val block = persisted ?: nextFreeBlock(needed)?.let { start -> claimBlock(glyph, start until start + needed) }

        if (persisted != null) {
            warnIfReserved(glyph, persisted)
        }
        if (block == null) {
            plugin.logger.warning("Ran out of codepoints for animated glyph ${glyph.id}; skipping it")
        }

        return block?.let { codepoints ->
            AssignedGlyph(
                glyph,
                (codepoints.first until codepoints.first + frameCount).toList(),
                reset = codepoints.first + frameCount,
                offsetChar = codepoints.first + frameCount + 1
            )
        }
    }

    private fun claimBlock(glyph: Glyph, fresh: IntRange): IntRange {
        animatedAssignments[glyph.id] = fresh
        used.addAll(fresh)
        isDirty = true
        return fresh
    }

    private fun warnIfReserved(glyph: Glyph, codepoints: Iterable<Int>) {
        codepoints.firstOrNull { it in reserved }?.let { collision ->
            plugin.logger.warning(
                "Glyph ${glyph.id} uses char ${collision.hex()}, which an imported pack's font also defines; " +
                    "the imported pack wins. Delete the glyph's entry in glyph-codepoints.yml " +
                    "(or change its char) to re-assign it."
            )
        }
    }

    private fun nextFree(from: Int): Int = generateSequence(from) { it + 1 }.first { it !in used }

    private fun nextFreeBlock(size: Int): Int? {
        var start: Int? = ANIMATED_BASE
        var found: Int? = null
        while (found == null && start != null && start + size <= ANIMATED_CAP) {
            val conflict = (start until start + size).firstOrNull { it in used }
            if (conflict == null) {
                found = start
            }
            start = conflict?.plus(1)
        }
        return found
    }

    fun save(file: File) {
        val builder = StringBuilder()
        builder.appendLine("# Managed by EcoItems. Stable codepoint assignments so glyphs keep")
        builder.appendLine("# rendering in old chat, signs, and lore across reloads.")
        builder.appendLine("# Deleting this file re-flows codepoints for auto-assigned glyphs.")
        builder.appendLine("glyphs:")
        for ((id, codepoint) in staticAssignments) {
            builder.appendLine("  $id: \"${codepoint.hex()}\"")
        }
        builder.appendLine("animations:")
        for ((id, block) in animatedAssignments) {
            builder.appendLine("  $id: \"${block.first.hex()}-${block.last.hex()}\"")
        }
        file.writeText(builder.toString())
    }
}
