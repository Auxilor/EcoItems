package wiki.ecohub.ecoitems.pack.service.huds

import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import org.bukkit.entity.Player
import wiki.ecohub.ecoitems.huds.service.Hud
import wiki.ecohub.math.NumberUtils
import wiki.ecohub.ui.placeholder.placeholderContext
import wiki.ecohub.ui.text.formatEco
import wiki.ecohub.ui.text.toComponent
import kotlin.math.roundToInt

internal fun render(hud: Hud, player: Player): Component {
    val text = rawText(hud, player).formatEco(placeholderContext(player = player))
    var component = text.toComponent()

    if (hud.textAscent != null) {
        component = component.font(Key.key("ecoitems", "hud/${hud.id}"))
    }

    return component
}

private fun rawText(hud: Hud, player: Player): String {
    val frames = hud.frames?.takeIf { it.frames.isNotEmpty() } ?: return hud.text

    val value = NumberUtils.evaluateExpression(frames.value, placeholderContext(player = player))
    val span = (frames.max - frames.min).takeIf { it > 0 } ?: 1.0
    val fraction = ((value - frames.min) / span).coerceIn(minimumValue = 0.0, maximumValue = 1.0)
    val frame = frames.frames[(fraction * (frames.frames.size - 1)).roundToInt()]

    return if ("%frame%" in hud.text) hud.text.replace(oldValue = "%frame%", newValue = frame) else frame
}
