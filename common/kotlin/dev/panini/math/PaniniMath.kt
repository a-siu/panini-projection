package dev.panini.math

import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Pure Kotlin/JVM Panini projection math. No Minecraft dependencies.
 *
 * Plane coordinates use [h] pointing right and [v] pointing up. Angles [phi]
 * (azimuth) and [theta] (elevation) are in radians.
 */
object PaniniMath {
    /** Default Panini d parameter. */
    const val DEFAULT_D = 1.0

    /** Fit-scale for horizontal-preserving Panini from d, aspect A, tan(vertical FOV/2). */
    @JvmStatic
    fun fitScale(d: Double, aspect: Double, tanHalfFovY: Double): Double {
        val tx = aspect * tanHalfFovY
        val cosPhiIn = 1.0 / sqrt(1.0 + tx * tx)
        return (d + 1.0) * cosPhiIn / (d + cosPhiIn)
    }

    /** Panini plane half-extents [hx right, vy up] for horizontal-preserving mode. */
    @JvmStatic
    fun planeExtents(d: Double, aspect: Double, fovYRadians: Double): DoubleArray {
        val ty = tan(fovYRadians / 2.0)
        val f = fitScale(d, aspect, ty)
        return doubleArrayOf(f * aspect * ty, f * ty)
    }

    /** Output ndc -> source perspective ndc (returned as [srcNdcX, srcNdcY]); inverse Panini map. */
    @JvmStatic
    fun inverse(
        ndcX: Double,
        ndcY: Double,
        d: Double,
        hx: Double,
        vy: Double,
        aspect: Double,
        srcTanHalfFovY: Double,
    ): DoubleArray {
        val h = ndcX * hx
        val v = ndcY * vy
        val a = abs(h) / (d + 1.0)
        val k = a * a
        val delta = 1.0 + k * (1.0 - d * d)
        val cphi = (-k * d + sqrt(max(delta, 0.0))) / (k + 1.0)
        val sinv = (d + cphi) / (d + 1.0)
        val phi = atan2(sinv * h, cphi)
        val theta = atan(sinv * v)
        val srcX = tan(phi) / (aspect * srcTanHalfFovY)
        val srcY = tan(theta) / (cphi * srcTanHalfFovY)
        return doubleArrayOf(srcX, srcY)
    }

    /**
     * Forward Panini map from azimuth [phi] and elevation [theta] to plane
     * coordinates [h, v]. Useful for round-trip verification and CPU-side tests.
     */
    @JvmStatic
    fun forward(phi: Double, theta: Double, d: Double): DoubleArray {
        val scale = (d + 1.0) / (d + cos(phi))
        return doubleArrayOf(scale * sin(phi), scale * tan(theta))
    }
}
