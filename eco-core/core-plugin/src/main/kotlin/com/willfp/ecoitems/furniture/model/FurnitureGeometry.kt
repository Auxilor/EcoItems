package com.willfp.ecoitems.furniture.model

import kotlin.math.cos
import kotlin.math.sin

/** Offsets of furniture parts around their origin block. */
object FurnitureGeometry {
    /**
     * Rotates an offset to match how the client rotates the display
     * model for the entity's yaw (verified in game - the 90/270 cases
     * are the ones that expose a wrong sign here).
     */
    fun rotate(x: Double, z: Double, yaw: Float): Pair<Double, Double> {
        val radians = Math.toRadians(yaw.toDouble())
        return (x * cos(radians) - z * sin(radians)) to (x * sin(radians) + z * cos(radians))
    }
}
