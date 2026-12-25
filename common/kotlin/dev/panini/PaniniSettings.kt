package dev.panini

import dev.panini.math.PaniniMath
import kotlin.math.tan

/**
 * Shader-ready Panini values for the current output aspect and world FOV.
 *
 * [d] is the screen-clamped projection parameter; [hx] and [vy] are the
 * horizontal-preserving Panini plane half-extents in right/up direction;
 * [srcTanHalfFovY] is the unchanged source perspective tan(vertical FOV/2).
 */
data class PlaneData(
    val d: Double,
    val hx: Double,
    val vy: Double,
    val aspect: Double,
    val srcTanHalfFovY: Double,
    val verticalCompression: Double = 0.0,
)

/**
 * Screen-space Panini configuration.
 *
 * [d] is clamped to [MIN_D]..[MAX_D] at construction because the fullscreen
 * screen pass supports rectilinear (0) through standard Panini (1). Non-finite
 * values fall back to [PaniniMath.DEFAULT_D].
 */
class PaniniSettings @JvmOverloads constructor(
    val enabled: Boolean = true,
    d: Double = PaniniMath.DEFAULT_D,
    val verticalCompression: Double = 0.0,
) {
    /** Effective Panini d parameter, clamped to the supported screen range. */
    val d: Double = if (d.isFinite()) d.coerceIn(MIN_D, MAX_D) else PaniniMath.DEFAULT_D

    /**
     * Compute the Panini plane and source-FOV values to upload to the shader.
     * Horizontal-preserving mode keeps the source perspective FOV unchanged.
     */
    fun planeData(aspect: Double, worldFovRadians: Double): PlaneData {
        val tanHalfFovY = tan(worldFovRadians / 2.0)
        val fit = PaniniMath.fitScale(d, aspect, tanHalfFovY)
        return PlaneData(
            d = d,
            hx = fit * aspect * tanHalfFovY,
            vy = fit * tanHalfFovY,
            aspect = aspect,
            srcTanHalfFovY = tanHalfFovY,
            verticalCompression = verticalCompression,
        )
    }

    fun copy(
        enabled: Boolean = this.enabled,
        d: Double = this.d,
        verticalCompression: Double = this.verticalCompression,
    ): PaniniSettings = PaniniSettings(enabled, d, verticalCompression)

    operator fun component1(): Boolean = enabled
    operator fun component2(): Double = d
    operator fun component3(): Double = verticalCompression

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PaniniSettings) return false
        return enabled == other.enabled &&
            d == other.d &&
            verticalCompression == other.verticalCompression
    }

    override fun hashCode(): Int {
        var result = enabled.hashCode()
        result = 31 * result + d.hashCode()
        result = 31 * result + verticalCompression.hashCode()
        return result
    }

    override fun toString(): String =
        "PaniniSettings(enabled=$enabled, d=$d, verticalCompression=$verticalCompression)"

    private companion object {
        const val MIN_D = 0.0
        const val MAX_D = 1.0
    }
}
