package dev.panini.math

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.tan

class PaniniMathTest {
    @Test
    fun `d zero equals rectilinear for any aspect and fov`() {
        val aspects = doubleArrayOf(4.0 / 3.0, 16.0 / 9.0, 2.0, 2.4)
        val fovs = doubleArrayOf(30.0, 70.0, 90.0, 110.0)
        val points = listOf(
            doubleArrayOf(0.0, 0.0),
            doubleArrayOf(1.0, 1.0),
            doubleArrayOf(-1.0, 1.0),
            doubleArrayOf(1.0, -1.0),
            doubleArrayOf(-1.0, -1.0),
            doubleArrayOf(0.37, -0.81),
        )

        for (aspect in aspects) {
            for (fovDegrees in fovs) {
                val fovY = Math.toRadians(fovDegrees)
                val extents = PaniniMath.planeExtents(0.0, aspect, fovY)
                val tanHalfFovY = tan(fovY / 2.0)

                for (point in points) {
                    val ndcX = point[0]
                    val ndcY = point[1]
                    val src = PaniniMath.inverse(
                        ndcX,
                        ndcY,
                        0.0,
                        extents[0],
                        extents[1],
                        aspect,
                        tanHalfFovY,
                    )
                    assertEquals(ndcX, src[0], 1e-9, "srcX for aspect=$aspect fov=$fovDegrees")
                    assertEquals(ndcY, src[1], 1e-9, "srcY for aspect=$aspect fov=$fovDegrees")
                }
            }
        }
    }

    @Test
    fun `d one center maps to center`() {
        val aspects = doubleArrayOf(4.0 / 3.0, 16.0 / 9.0, 2.0)
        val fovs = doubleArrayOf(30.0, 70.0, 110.0)

        for (aspect in aspects) {
            for (fovDegrees in fovs) {
                val fovY = Math.toRadians(fovDegrees)
                val extents = PaniniMath.planeExtents(1.0, aspect, fovY)
                val src = PaniniMath.inverse(
                    0.0,
                    0.0,
                    1.0,
                    extents[0],
                    extents[1],
                    aspect,
                    tan(fovY / 2.0),
                )
                assertEquals(0.0, src[0], 1e-12)
                assertEquals(0.0, src[1], 1e-12)
            }
        }
    }

    @Test
    fun `horizontal preserving corners map within source ndc`() {
        val aspects = doubleArrayOf(4.0 / 3.0, 16.0 / 9.0, 2.0, 2.4)
        val fovs = doubleArrayOf(30.0, 70.0, 90.0, 110.0)
        val cornerSigns = doubleArrayOf(-1.0, 1.0)

        for (d in doubleArrayOf(0.5, 1.0)) {
            for (aspect in aspects) {
                for (fovDegrees in fovs) {
                    val fovY = Math.toRadians(fovDegrees)
                    val extents = PaniniMath.planeExtents(d, aspect, fovY)
                    val tanHalfFovY = tan(fovY / 2.0)

                    for (cornerX in cornerSigns) {
                        for (cornerY in cornerSigns) {
                            val src = PaniniMath.inverse(
                                cornerX,
                                cornerY,
                                d,
                                extents[0],
                                extents[1],
                                aspect,
                                tanHalfFovY,
                            )
                            assertTrue(
                                abs(src[0]) <= 1.0 + 1e-8,
                                "corner srcX=${src[0]} for d=$d aspect=$aspect fov=$fovDegrees",
                            )
                            assertTrue(
                                abs(src[1]) <= 1.0 + 1e-8,
                                "corner srcY=${src[1]} for d=$d aspect=$aspect fov=$fovDegrees",
                            )
                        }
                    }
                }
            }
        }
    }

    @Test
    fun `forward then inverse round trips phi and theta`() {
        val aspect = 16.0 / 9.0
        val fovY = Math.toRadians(70.0)
        val tanHalfFovY = tan(fovY / 2.0)
        val phis = doubleArrayOf(-1.5, -0.75, 0.0, 0.4, 1.2, 1.5)
        val thetas = doubleArrayOf(-0.8, -0.2, 0.0, 0.35, 0.9)

        for (d in doubleArrayOf(0.0, 0.5, 1.0)) {
            val extents = PaniniMath.planeExtents(d, aspect, fovY)
            val hx = extents[0]
            val vy = extents[1]

            for (phi in phis) {
                for (theta in thetas) {
                    val plane = PaniniMath.forward(phi, theta, d)
                    val src = PaniniMath.inverse(
                        plane[0] / hx,
                        plane[1] / vy,
                        d,
                        hx,
                        vy,
                        aspect,
                        tanHalfFovY,
                    )

                    val phiBack = atan(src[0] * aspect * tanHalfFovY)
                    val thetaBack = atan(src[1] * cos(phiBack) * tanHalfFovY)

                    assertEquals(phi, phiBack, 1e-8, "phi for d=$d theta=$theta")
                    assertEquals(theta, thetaBack, 1e-8, "theta for d=$d phi=$phi")
                }
            }
        }
    }

    @Test
    fun `fitScale and planeExtents match contract numeric values`() {
        val aspect = 16.0 / 9.0
        val fovY = Math.toRadians(70.0)
        val tanHalfFovY = tan(fovY / 2.0)

        val fit = PaniniMath.fitScale(1.0, aspect, tanHalfFovY)
        val extents = PaniniMath.planeExtents(1.0, aspect, fovY)

        assertEquals(0.7701981696876534, fit, 1e-9)
        assertEquals(0.9587530032544285, extents[0], 1e-9)
        assertEquals(0.5392985643306161, extents[1], 1e-9)
        assertEquals(aspect * tanHalfFovY * fit, extents[0], 1e-12)
        assertEquals(tanHalfFovY * fit, extents[1], 1e-12)
    }

    @Test
    fun `edge phi 89 degrees is finite`() {
        val phi = Math.toRadians(89.0)
        val theta = 0.5
        val aspect = 16.0 / 9.0
        val fovY = Math.toRadians(70.0)
        val tanHalfFovY = tan(fovY / 2.0)

        for (d in doubleArrayOf(0.0, 0.5, 1.0)) {
            val plane = PaniniMath.forward(phi, theta, d)
            assertTrue(plane.all { it.isFinite() }, "forward non-finite for d=$d: ${plane.contentToString()}")

            val extents = PaniniMath.planeExtents(d, aspect, fovY)
            val src = PaniniMath.inverse(
                plane[0] / extents[0],
                plane[1] / extents[1],
                d,
                extents[0],
                extents[1],
                aspect,
                tanHalfFovY,
            )
            assertTrue(src.all { it.isFinite() }, "inverse non-finite for d=$d: ${src.contentToString()}")
        }
    }

    @Test
    fun `aspect 2 and fov 110 degrees stay finite`() {
        val aspect = 2.0
        val fovY = Math.toRadians(110.0)
        val tanHalfFovY = tan(fovY / 2.0)
        val fit = PaniniMath.fitScale(1.0, aspect, tanHalfFovY)
        val extents = PaniniMath.planeExtents(1.0, aspect, fovY)

        assertTrue(fit.isFinite() && fit > 0.0)
        assertTrue(extents.all { it.isFinite() && it > 0.0 }, "non-finite extents: ${extents.contentToString()}")

        val points = listOf(
            doubleArrayOf(0.0, 0.0),
            doubleArrayOf(1.0, 1.0),
            doubleArrayOf(-1.0, 1.0),
            doubleArrayOf(1.0, -1.0),
            doubleArrayOf(-1.0, -1.0),
        )
        for (point in points) {
            val src = PaniniMath.inverse(
                point[0],
                point[1],
                1.0,
                extents[0],
                extents[1],
                aspect,
                tanHalfFovY,
            )
            assertTrue(src.all { it.isFinite() }, "non-finite sample: ${src.contentToString()}")
            assertTrue(src.all { abs(it) <= 1.0 + 1e-8 }, "sample outside source: ${src.contentToString()}")
        }
    }
}
