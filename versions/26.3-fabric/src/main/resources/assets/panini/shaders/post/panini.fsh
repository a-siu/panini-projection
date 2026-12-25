#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D DiffuseSampler;

layout(std140) uniform PaniniConfig {
    float PaniniD;
    float PaniniHx;
    float PaniniVy;
    float PaniniAspect;
    float PaniniSrcTanHalfFovY;
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

void main() {
    // screentriangle.vsh supplies bottom-left texCoord (v=0 at bottom), so
    // texCoord*2-1 is x-right, y-up NDC and matches the common shader contract.
    vec2 ndc = clamp(texCoord, 0.0, 1.0) * 2.0 - 1.0;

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
    float cphiSafe = abs(cphi) < 1e-6 ? 1e-6 : cphi;

    vec2 sourceNdc = vec2(
        tan(phi) / sourceTanX,
        tan(theta) / (cphiSafe * sourceTanY)
    );
    vec2 sourceUv = clamp(sourceNdc * 0.5 + 0.5, 0.0, 1.0);
    if (isnan(sourceUv.x) || isnan(sourceUv.y) ||
        isinf(sourceUv.x) || isinf(sourceUv.y)) {
        sourceUv = vec2(0.5, 0.5);
    }

    fragColor = texture(DiffuseSampler, sourceUv);
}
