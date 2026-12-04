package com.willfp.ecoitems.huds.service

import com.willfp.ecoitems.api.hud.Hud as ApiHud
import com.willfp.ecoitems.api.hud.HudType
import java.util.Objects
import net.kyori.adventure.bossbar.BossBar
import wiki.ecohub.config.Config
import wiki.ecohub.config.ViolationContext
import wiki.ecohub.core.plugin.EcoPlugin
import wiki.ecohub.core.registry.KRegistrable
import wiki.ecohub.rules.condition.Conditions
import wiki.ecohub.ui.display.bossbar.PlayerBossBars
import wiki.ecohub.ui.display.bossbar.bossBarColorOf
import wiki.ecohub.ui.display.bossbar.bossBarOverlayOf

/** The HUD type named [id], such as `action-bar`; null for an unknown name. */
fun hudTypeOf(id: String): HudType? =
    HudType.entries.firstOrNull { it.name.equals(id.replace(oldChar = '-', newChar = '_'), ignoreCase = true) }

class Hud(
    plugin: EcoPlugin,
    override val id: String,
    val config: Config
) : KRegistrable, ApiHud {
    override val text: String = config.getString("text")

    override val type: HudType = hudTypeOf(config.getString("type").ifEmpty { "action-bar" })
        ?: HudType.ACTION_BAR.also {
            plugin.logger.warning("HUD $id has unknown type '${config.getString("type")}', using action-bar")
        }

    /** When set, dynamic text renders at this ascent via the ecoitems:hud/<id> font. */
    val textAscent: Int? = config.getIntOrNull("text-ascent")

    override val updateTicks: Int = config.getIntOrNull("update-ticks") ?: 40

    override val priority: Int = config.getIntOrNull("priority") ?: 100

    override val enabledByDefault: Boolean = config.getBool("enabled-by-default")

    /** Empty = visible to everyone. */
    override val permission: String = config.getString("permission")

    val conditions = Conditions.compile(
        config.getSubsections("conditions"),
        ViolationContext(plugin, "HUD ID $id")
    )

    val bossBar = BossBarOptions(plugin, id, config.getSubsection("boss-bar"))

    /** The ID this HUD's boss bar is shown to players under. */
    val bossBarId = "ecoitems:hud_$id"

    /** Value-driven frame bars (mana/thirst-style); null for plain text HUDs. */
    val frames = if (config.has("frames")) {
        HudFrames(plugin, id, this, config.getSubsection("frames"))
    } else {
        null
    }

    override fun equals(other: Any?): Boolean {
        if (other !is Hud) {
            return false
        }

        return this.id == other.id
    }

    override fun hashCode(): Int {
        return Objects.hash(this.id)
    }

    override fun toString(): String {
        return "Hud{$id}"
    }

    override fun onRemove() {
        PlayerBossBars.remove(bossBarId)
    }
}

/**
 * Picks one frame by where a numeric value sits between min and max - the
 * classic image bar (each frame is usually a single :glyph:). The HUD's
 * `text` becomes a template: `%frame%` marks where the frame renders, and an
 * empty text shows the frame alone.
 */
class HudFrames(private val plugin: EcoPlugin, hudId: String, hud: Hud, config: Config) {
    /** A placeholder/math expression evaluated per player, e.g. "%libreforge_points_mana%". */
    val value: String = config.getString("value")

    val min = config.getDoubleOrNull("min") ?: 0.0
    val max = config.getDoubleOrNull("max") ?: 100.0

    /** Rendered lines, lowest value first. */
    val frames: List<String> = config.getStrings("frames")

    init {
        if (frames.isEmpty()) {
            plugin.logger.warning("HUD $hudId has a frames: section with no frames list")
        }
        if (max <= min) {
            plugin.logger.warning("HUD $hudId frames: max must be greater than min")
        }
        if (hud.text.isNotEmpty() && "%frame%" !in hud.text) {
            plugin.logger.warning("HUD $hudId has frames but its text has no %frame% placeholder; text will be ignored")
        }
    }
}

class BossBarOptions(plugin: EcoPlugin, id: String, config: Config) {
    val color: BossBar.Color = config.getStringOrNull("color")?.let { configured ->
        bossBarColorOf(configured)
            ?: BossBar.Color.WHITE.also {
                plugin.logger.warning("HUD $id has unknown boss-bar color '$configured', using white")
            }
    } ?: BossBar.Color.WHITE

    val overlay: BossBar.Overlay = config.getStringOrNull("style")?.let { configured ->
        bossBarOverlayOf(configured)
            ?: BossBar.Overlay.PROGRESS.also {
                plugin.logger.warning("HUD $id has unknown boss-bar style '$configured', using progress")
            }
    } ?: BossBar.Overlay.PROGRESS

    val progress: Float = (config.getDoubleOrNull("progress") ?: 1.0).toFloat().coerceIn(0f, 1f)
}
