#version 330 core

uniform sampler2D DiffuseSampler;
uniform float PaniniD;
uniform float PaniniHx;
uniform float PaniniVy;
uniform float PaniniAspect;
uniform float PaniniSrcTanHalfFovY;

// Fullscreen-quad UV in [0,1]. The default expects OpenGL's bottom-left origin
// (v=0 at the bottom), matching Minecraft's post-processing targets.
in vec2 texCoord;
out vec4 fragColor;

// Y-convention switches for targets whose quad/texture orientation differs.
// By default both are 0: texCoord has v=0 at the bottom (y up in NDC), and the
// source world target has the same bottom-left texture origin, so neither the
// output quad nor source UV needs flipping. Set PANINI_FLIP_QUAD_Y to 1 if the
// vertex shader supplies top-left UVs (v=0 at the top), and independently set
// PANINI_FLIP_SOURCE_Y to 1 if the source texture is stored top-down. Never
// flip both ends just because the projection is y-up in NDC.
#ifndef PANINI_FLIP_QUAD_Y
#define PANINI_FLIP_QUAD_Y 0
#endif
#ifndef PANINI_FLIP_SOURCE_Y
#define PANINI_FLIP_SOURCE_Y 0
#endif

void main() {
    vec2 uv = texCoord;
#if PANINI_FLIP_QUAD_Y
    uv.y = 1.0 - uv.y;
#endif
    // Contract NDC: x right, y up. After the optional flip above, uv has a
    // bottom-left origin so this conversion is direct.
    vec2 ndc = clamp(uv, 0.0, 1.0) * 2.0 - 1.0;

    float d = clamp(PaniniD, 0.0, 1.0);
    float dPlusOne = d + 1.0;
    float h = ndc.x * PaniniHx;
    float v = ndc.y * PaniniVy;

    float a = abs(h) / dPlusOne;
    float k = a * a;
    float delta = max(1.0 + k * (1.0 - d * d), 0.0);
    float cphi = (-k * d + sqrt(delta)) / (k + 1.0);
    float sinv = (d + cphi) / dPlusOne;

    float phi = atan(sinv * h, cphi);
    float theta = atan(sinv * v);

    // Guard degenerate FOV/aspect values and the cphi denominator so extreme
    // uniforms cannot turn the sample into NaN or inf.
    float sourceTanX = max(abs(PaniniAspect * PaniniSrcTanHalfFovY), 1e-6);
    float sourceTanY = max(abs(PaniniSrcTanHalfFovY), 1e-6);
    float cphiSafe = cphi;
    if (abs(cphiSafe) < 1e-6) {
        cphiSafe = 1e-6;
    }

    // Source perspective NDC has the same x-right, y-up convention.
    vec2 sourceNdc = vec2(
        tan(phi) / sourceTanX,
        tan(theta) / (cphiSafe * sourceTanY)
    );
    vec2 sourceUv = sourceNdc * 0.5 + 0.5;
#if PANINI_FLIP_SOURCE_Y
    sourceUv.y = 1.0 - sourceUv.y;
#endif
    sourceUv = clamp(sourceUv, 0.0, 1.0);
    if (isnan(sourceUv.x) || isnan(sourceUv.y) ||
        isinf(sourceUv.x) || isinf(sourceUv.y)) {
        sourceUv = vec2(0.5, 0.5);
    }

    fragColor = texture(DiffuseSampler, sourceUv);
}
