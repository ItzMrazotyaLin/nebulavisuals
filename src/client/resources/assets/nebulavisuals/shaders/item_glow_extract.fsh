#version 330 core

uniform sampler2D uDepthTex;
uniform sampler2D uPrevMaskTex;
uniform int uHasPrevMask;

in vec2 vTexCoord;
out vec4 fragColor;

void main() {
    float depth = texture(uDepthTex, vTexCoord).r;
    float inCur = step(depth, 0.999995);
    if (uHasPrevMask == 1) {
        float inPrev = step(0.5, texture(uPrevMaskTex, vTexCoord).r);
        inCur = clamp(inCur - inPrev, 0.0, 1.0);
    }
    fragColor = vec4(inCur, inCur, inCur, 1.0);
}
