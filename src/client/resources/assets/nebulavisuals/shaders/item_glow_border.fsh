#version 330 core

uniform sampler2D uMaskTex;
uniform vec2 uTexelSize;
uniform float uRadiusPx;
uniform vec4 uColor;
uniform float uIntensity;

in vec2 vTexCoord;
out vec4 fragColor;

void main() {
    float center = texture(uMaskTex, vTexCoord).r;
    if (center >= 0.5) {
        discard;
    }

    int rad = clamp(int(ceil(uRadiusPx)), 1, 12);
    float limitSq = (uRadiusPx + 0.35) * (uRadiusPx + 0.35);
    bool hit = false;
    for (int dy = -rad; dy <= rad && !hit; dy++) {
        for (int dx = -rad; dx <= rad; dx++) {
            float dSq = float(dx * dx + dy * dy);
            if (dSq <= limitSq) {
                if (texture(uMaskTex, vTexCoord + vec2(dx, dy) * uTexelSize).r >= 0.5) {
                    hit = true;
                    break;
                }
            }
        }
    }
    if (!hit) {
        discard;
    }

    float alpha = clamp(uIntensity, 0.2, 1.0) * uColor.a;
    fragColor = vec4(uColor.rgb, alpha);
}
