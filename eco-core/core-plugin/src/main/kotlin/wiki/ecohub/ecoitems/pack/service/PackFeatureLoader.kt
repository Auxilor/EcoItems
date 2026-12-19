package wiki.ecohub.ecoitems.pack.service

/**
 * Finds the paid build's pack system. It lives in the paid source set, so free builds can't
 * reference it directly; it's looked up reflectively and handed its services.
 */
class PackFeatureLoader(
    private val services: PackServices,
    private val freeVersion: Boolean
) {
    fun load(): PackFeature? {
        if (freeVersion) {
            return null
        }

        return runCatching {
            Class.forName(IMPLEMENTATION)
                .getConstructor(PackServices::class.java)
                .newInstance(services) as PackFeature
        }.onFailure {
            services.plugin.logger.severe("Failed to load the resource pack system: $it")
        }.getOrNull()
    }

    private companion object {
        const val IMPLEMENTATION = "wiki.ecohub.ecoitems.pack.integration.EcoItemsPackFeature"
    }
}
