package wiki.ecohub.ecoitems.migration.service

import java.io.File
import wiki.ecohub.core.plugin.EcoPlugin

/** What every step of one Oraxen/Nexo migration run shares. */
internal class OraxenSession(
    val plugin: EcoPlugin,
    val dialect: Dialect,
    val result: MigrationResult,
    val source: File,
    /** Equipment asset ids the converted items reference, generated after the pack is copied. */
    val equipmentAssets: MutableSet<String>
)
