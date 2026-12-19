package wiki.ecohub.ecoitems.pack.service

import wiki.ecohub.ecoitems.blocks.integration.PaperFlagAdvisor
import wiki.ecohub.ecoitems.blocks.service.BlockPlacements
import wiki.ecohub.ecoitems.blocks.service.BlockSoundState
import wiki.ecohub.ecoitems.blocks.service.EcoBlockService
import wiki.ecohub.ecoitems.core.lifecycle.PlayerTickers
import wiki.ecohub.ecoitems.glyphs.service.GlyphService
import wiki.ecohub.ecoitems.huds.service.HudService
import wiki.ecohub.ecoitems.items.service.EcoItemService
import wiki.ecohub.ecoitems.materials.service.MaterialService
import wiki.ecohub.ecoitems.materials.service.ModularItemService
import wiki.ecohub.ecoitems.paintings.service.PaintingService
import wiki.ecohub.ecoitems.sounds.service.SoundService
import java.io.File
import wiki.ecohub.core.plugin.EcoPlugin

/** Everything the paid build's pack system reads from the rest of the plugin. */
data class PackServices(
    val plugin: EcoPlugin,
    /** The plugin jar, for reading bundled resources. */
    val jar: File,
    val items: EcoItemService,
    val materials: MaterialService,
    val modularItems: ModularItemService,
    val blocks: EcoBlockService,
    val placements: BlockPlacements,
    val blockSounds: BlockSoundState,
    val paperFlags: PaperFlagAdvisor,
    val glyphs: GlyphService,
    val huds: HudService,
    val sounds: SoundService,
    val paintings: PaintingService,
    val tickers: PlayerTickers
)
