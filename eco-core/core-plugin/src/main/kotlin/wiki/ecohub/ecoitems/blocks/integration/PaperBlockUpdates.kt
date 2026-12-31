package wiki.ecohub.ecoitems.blocks.integration

import java.io.File

/**
 * Paper can skip the block updates that normalize our hijacked blockstates.
 * The listeners cannot cover every path - since 1.20 the note block
 * instrument is recalculated by a shape update, which is never wrapped in
 * BlockPhysicsEvent - so the flags are the only complete fix.
 *
 * EcoItems never edits paper-global.yml itself - Paper's TOS prohibits
 * plugins from modifying server config - so this only reads the file to
 * decide whether to warn.
 */
object PaperBlockUpdates {
    const val NOTEBLOCK_FLAG = "disable-noteblock-updates"
    const val TRIPWIRE_FLAG = "disable-tripwire-updates"
    const val CHORUS_FLAG = "disable-chorus-plant-updates"
    const val MUSHROOM_FLAG = "disable-mushroom-block-updates"

    private val file = File("config/paper-global.yml")

    private val settingPattern = Regex(
        "^\\s*($NOTEBLOCK_FLAG|$TRIPWIRE_FLAG|$CHORUS_FLAG|$MUSHROOM_FLAG):\\s*(true|false)\\b.*$",
        RegexOption.IGNORE_CASE
    )

    /** Whether a flag is currently set to true in paper-global.yml. */
    fun isEnabled(flag: String): Boolean = blockUpdateSettings()[flag] == true

    private fun blockUpdateSettings(): Map<String, Boolean> {
        val lines = if (file.exists()) runCatching { file.readLines() }.getOrDefault(emptyList()) else emptyList()
        val header = lines.indexOfFirst { it.trim().startsWith("block-updates:") }
        val sectionIndent = lines.getOrNull(header)?.indentWidth() ?: 0

        return lines.asSequence()
            .drop(header + 1)
            .filterNot { it.isBlank() || it.trim().startsWith("#") }
            .takeWhile { header >= 0 && it.indentWidth() > sectionIndent }
            .mapNotNull { settingPattern.matchEntire(it)?.destructured }
            .associate { (name, value) -> name.lowercase() to value.equals("true", ignoreCase = true) }
    }

    private fun String.indentWidth(): Int = indexOfFirst { !it.isWhitespace() }
}
