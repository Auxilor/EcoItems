package wiki.ecohub.ecoitems.core.error

/**
 * Counts what every loader did so a single startup summary can report it.
 * Loaders never print the summary themselves.
 */
class LoadReport {
    /**
     * True during eco's preliminary reload, which runs before other plugins have
     * registered their custom blocks and items, so its results are not real.
     */
    @Volatile
    var quiet: Boolean = false

    @Volatile
    private var loaded = emptyMap<String, Int>()

    fun recordLoaded(category: String, count: Int) {
        loaded = loaded + (category to count)
    }

    fun reset() {
        loaded = emptyMap()
    }

    /** One line, e.g. `Loaded 15 minion types, 10 upgrades`. */
    fun summary(): String {
        val counts = loaded.entries.joinToString(", ") { "${it.value} ${it.key}" }
        return if (counts.isBlank()) "Loaded nothing" else "Loaded $counts"
    }
}
