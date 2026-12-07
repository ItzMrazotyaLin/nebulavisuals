#version 330 core

uniform sampler2D uMaskTex;
uniform sampler2D uGlowTex;
uniform vec4 uColor;
uniform float uIntensity;

in vec2 vTexCoord;
out vec4 fragColor;

void main() {
    float origMask = texture(uMaskTex, vTexCoord).r;
    float blurMask = texture(uGlowTex, vTexCoord).r;
    // Только внешний контур вокруг границ предмета без перекрытия его собственной текстуры
    float edge = max(0.0, blurMask) * (1.0 - step(0.5, origMask));
    float alpha = clamp(pow(edge, 0.78) * uIntensity * 1.45, 0.0, 1.0) * uColor.a;
    fragColor = vec4(uColor.rgb * alpha, 0.0);
}
