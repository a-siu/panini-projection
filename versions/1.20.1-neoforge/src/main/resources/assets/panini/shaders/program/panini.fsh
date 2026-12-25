#version 150

// Minecraft 1.20.1 PostChain effect shader. Mirrors the shared contract shader
// at assets/panini/shaders/panini.fsh using GLSL 150 (OpenGL 3.2 core) and the
// PostChain "texCoord" varying. Uniform contract is unchanged.
uniform sampler2D DiffuseSampler;
uniform float PaniniD;
uniform float PaniniHx;
uniform float PaniniVy;
uniform float PaniniAspect;
uniform float PaniniSrcTanHalfFovY;

in vec2 texCoord;
out vec4 fragColor;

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

    float sourceTanX = max(abs(PaniniAspect * PaniniSrcTanHalfFovY), 1e-6);
    float sourceTanY = max(abs(PaniniSrcTanHalfFovY), 1e-6);
    float cphiSafe = cphi;
    if (abs(cphiSafe) < 1e-6) {
        cphiSafe = 1e-6;
    }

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
