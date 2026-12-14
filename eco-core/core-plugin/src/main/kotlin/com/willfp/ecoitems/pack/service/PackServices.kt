package com.willfp.ecoitems.pack.service

import com.willfp.ecoitems.blocks.integration.PaperFlagAdvisor
import com.willfp.ecoitems.blocks.service.BlockPlacements
import com.willfp.ecoitems.blocks.service.BlockSoundState
import com.willfp.ecoitems.blocks.service.EcoBlockService
import com.willfp.ecoitems.core.lifecycle.PlayerTickers
import com.willfp.ecoitems.glyphs.service.GlyphService
import com.willfp.ecoitems.huds.service.HudService
import com.willfp.ecoitems.items.service.EcoItemService
import com.willfp.ecoitems.materials.service.MaterialService
import com.willfp.ecoitems.materials.service.ModularItemService
import com.willfp.ecoitems.paintings.service.PaintingService
import com.willfp.ecoitems.sounds.service.SoundService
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
