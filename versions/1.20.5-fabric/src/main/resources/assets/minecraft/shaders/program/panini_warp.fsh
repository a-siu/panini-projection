#version 150

uniform sampler2D DiffuseSampler;
uniform float PaniniD;
uniform float PaniniHx;
uniform float PaniniVy;
uniform float PaniniAspect;
uniform float PaniniSrcTanHalfFovY;

in vec2 texCoord;
out vec4 fragColor;

// Fullscreen effect shader for Minecraft 1.20.5 (GLSL 150). Matches the shared
// Panini shader contract with GL bottom-left texture origin (no UV flips).
void main() {
    vec2 uv = clamp(texCoord, 0.0, 1.0);
    vec2 ndc = uv * 2.0 - 1.0;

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
    vec2 sourceUv = clamp(sourceNdc * 0.5 + 0.5, 0.0, 1.0);
    if (isnan(sourceUv.x) || isnan(sourceUv.y) || isinf(sourceUv.x) || isinf(sourceUv.y)) {
        sourceUv = vec2(0.5, 0.5);
    }

    fragColor = texture(DiffuseSampler, sourceUv);
}
