package wiki.ecohub.ecoitems.pack.service.glyphs

import wiki.ecohub.ecoitems.glyphs.service.Glyph
import wiki.ecohub.ecoitems.pack.integration.PackSettings
import java.util.regex.Matcher
import java.util.regex.Pattern
import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.TextReplacementConfig
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.ShadowColor
import net.kyori.adventure.text.format.TextColor
import org.bukkit.ChatColor
import org.bukkit.entity.Player
import wiki.ecohub.core.plugin.startup.Prerequisite
import wiki.ecohub.provider.PlaceholderProvider

// Text shadows can be coloured from 1.21.4. Before that there is no such method to call.
private val hasShadowColors = Prerequisite.hasVersion(major = 1, minor = 21, patch = 4).isMet

private fun Component.withoutShadow(): Component =
    if (hasShadowColors) shadowColor(ShadowColor.none()) else this

private const val HEX = 16
private const val RGB_DIGITS = 6

private fun legacyHex(rgb: Int): String = buildString {
    append("§x")
    for (char in rgb.toString(HEX).padStart(RGB_DIGITS, '0')) {
        append('§').append(char)
    }
}

/**
 * Replaces glyph placeholders (":heart:", "<3") and handles raw glyph
 * characters in text. Caches are rebuilt on reload; every replacement path
 * fast-exits when the text can't contain a glyph, since the placeholder
 * integration runs on all eco-formatted text.
 */
class GlyphText {
    private class Entry(
        val assigned: AssignedGlyph,
        val pattern: Pattern,
        val literals: List<String>
    )

    // Swapped on reload; read from async chat threads, and from every
    // region thread on Folia.
    @Volatile
    private var entries: List<Entry> = emptyList()

    @Volatile
    private var charToGlyph: Map<String, AssignedGlyph> = emptyMap()

    @Volatile
    private var unescapePattern: Pattern? = null

    @Volatile
    var assignments: Map<String, AssignedGlyph> = emptyMap()
        private set

    @Volatile
    var formatChat = true
        private set

    @Volatile
    var formatSigns = true
        private set

    @Volatile
    var tabComplete = true
        private set

    /**
     * Longest placeholders first so e.g. ":hearts:" wins over ":heart:".
     */
    fun reload(assignments: Map<String, AssignedGlyph>, settings: PackSettings) {
        this.assignments = assignments
        this.formatChat = settings.glyphsFormatChat
        this.formatSigns = settings.glyphsFormatSigns
        this.tabComplete = settings.glyphsTabComplete

        entries = assignments.values
            .asSequence()
            .filter { it.glyph.placeholders.isNotEmpty() }
            .sortedByDescending { it.glyph.placeholders.maxOf { placeholder -> placeholder.length } }
            .map { assigned ->
                val alternation = assigned.glyph.placeholders.joinToString("|") { Pattern.quote(it) }
                Entry(
                    assigned,
                    Pattern.compile("(?<!\\\\)(?:$alternation)"),
                    assigned.glyph.placeholders
                )
            }
            .toList()

        charToGlyph = buildMap {
            for (assigned in assignments.values) {
                for (frame in assigned.frames) {
                    this[String(Character.toChars(frame))] = assigned
                }
            }
        }

        unescapePattern = assignments.values
            .flatMap { it.glyph.placeholders }
            .takeIf { it.isNotEmpty() }
            ?.let { placeholders -> Pattern.compile("\\\\(${placeholders.joinToString("|") { Pattern.quote(it) }})") }
    }

    fun clear() {
        entries = emptyList()
        charToGlyph = emptyMap()
        unescapePattern = null
        assignments = emptyMap()
    }

    fun hasPermission(player: Player, glyph: Glyph): Boolean =
        glyph.permission.isEmpty() || player.hasPermission(glyph.permission)

    /** The raw (uncolored) characters for a glyph; animated glyphs need [legacyChars] to animate. */
    fun rawChars(assigned: AssignedGlyph): String = buildString {
        for ((index, frame) in assigned.frames.withIndex()) {
            appendCodePoint(frame)
            if (index < assigned.frames.lastIndex) {
                assigned.reset?.let { appendCodePoint(it) }
            }
        }
        val animation = assigned.glyph.animation
        if (animation != null && animation.offset != 0) {
            assigned.offsetChar?.let { appendCodePoint(it) }
        }
    }

    /** The legacy-format text for a glyph, with magic frame colors for animated ones. */
    fun legacyChars(assigned: AssignedGlyph, restore: String): String {
        val animation = assigned.glyph.animation
            ?: return if (assigned.glyph.colorable) {
                rawChars(assigned)
            } else {
                "§f${rawChars(assigned)}$restore"
            }

        return buildString {
            for ((index, frame) in assigned.frames.withIndex()) {
                append(legacyHex(GlyphColors.rgb(animation, index)))
                appendCodePoint(frame)
                if (index < assigned.frames.lastIndex) {
                    assigned.reset?.let { appendCodePoint(it) }
                }
            }
            if (animation.offset != 0) {
                assigned.offsetChar?.let { appendCodePoint(it) }
            }
            append(restore)
        }
    }

    private fun mightContain(text: String): Boolean {
        if (entries.isEmpty()) {
            return false
        }
        return entries.any { entry -> entry.literals.any { text.contains(it) } } ||
            charToGlyph.keys.any { text.contains(it) }
    }

    /**
     * Replaces placeholders in legacy-format text. With [checkPermissions],
     * unpermitted placeholders stay literal and unpermitted raw glyph
     * characters are stripped.
     *
     * Raw characters first, so freshly inserted glyphs aren't re-processed.
     */
    fun replaceLegacy(text: String, player: Player?, checkPermissions: Boolean): String {
        if (!mightContain(text)) {
            return text
        }

        val viewer = player?.takeIf { checkPermissions }
        var result = viewer?.let { stripUnpermittedChars(text, it) } ?: text

        for (entry in entries) {
            val isPresent = entry.literals.any { result.contains(it) }
            if (isPresent && (viewer == null || hasPermission(viewer, entry.assigned.glyph))) {
                result = replaceEntry(result, entry)
            }
        }

        return unescapePattern?.matcher(result)?.replaceAll("$1") ?: result
    }

    private fun stripUnpermittedChars(text: String, player: Player): String =
        charToGlyph.entries.fold(text) { result, (chars, assigned) ->
            if (result.contains(chars) && !hasPermission(player, assigned.glyph)) {
                result.replace(oldValue = chars, newValue = "")
            } else {
                result
            }
        }

    private fun replaceEntry(input: String, entry: Entry): String =
        entry.pattern.matcher(input).replaceAll { match ->
            val restore = ChatColor.getLastColors(input.substring(startIndex = 0, endIndex = match.start()))
                .ifEmpty { "§r" }
            Matcher.quoteReplacement(legacyChars(entry.assigned, restore))
        }

    /**
     * Replaces placeholders and handles raw glyph characters in a chat component (Paper).
     *
     * Raw characters first: unpermitted ones are re-fonted to
     * minecraft:random so they render scrambled.
     */
    fun replaceComponent(message: Component, player: Player): Component {
        var result = message

        for ((chars, assigned) in charToGlyph) {
            if (!hasPermission(player, assigned.glyph)) {
                result = result.replaceText(
                    TextReplacementConfig.builder()
                        .matchLiteral(chars)
                        .replacement(Component.text(chars).font(Key.key("minecraft", "random")))
                        .build()
                )
            }
        }

        for (entry in entries) {
            if (!hasPermission(player, entry.assigned.glyph)) {
                continue
            }
            result = result.replaceText(
                TextReplacementConfig.builder()
                    .match(entry.pattern)
                    .replacement(glyphComponent(entry.assigned))
                    .build()
            )
        }

        unescapePattern?.let { pattern ->
            result = result.replaceText(
                TextReplacementConfig.builder()
                    .match(pattern)
                    .replacement { match, _ -> Component.text(match.group(1)) }
                    .build()
            )
        }

        return result
    }

    /** A glyph as a component: white unless colorable, magic colors when animated. */
    internal fun glyphComponent(assigned: AssignedGlyph): Component {
        val animation = assigned.glyph.animation

        if (animation == null) {
            val text = Component.text(rawChars(assigned))
            return if (assigned.glyph.colorable) text else text.color(NamedTextColor.WHITE)
        }

        var component = Component.empty()
        for ((index, frame) in assigned.frames.withIndex()) {
            val framePart = Component.text(String(Character.toChars(frame)))
                .color(TextColor.color(GlyphColors.rgb(animation, index)))
                .withoutShadow()
            component = component.append(framePart)
            if (index < assigned.frames.lastIndex) {
                assigned.reset?.let { component = component.append(Component.text(String(Character.toChars(it)))) }
            }
        }
        if (animation.offset != 0) {
            assigned.offsetChar?.let { component = component.append(Component.text(String(Character.toChars(it)))) }
        }
        return component
    }

    inner class GlyphPlaceholderIntegration : PlaceholderProvider {
        /** Registration is handled by ExternalPlaceholderService.registerProvider. */
        override fun registerIntegration() = Unit

        override fun translate(text: String, player: Player?): String =
            replaceLegacy(text, player, checkPermissions = false)
    }
}
