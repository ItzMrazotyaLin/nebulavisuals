#version 330 core

uniform sampler2D uScreenTex;
uniform float uSaturation;

in vec2 vTexCoord;
out vec4 fragColor;

void main() {
    vec4 color = texture(uScreenTex, vTexCoord);
    float luma = dot(color.rgb, vec3(0.2126, 0.7152, 0.0722));
    vec3 res = mix(vec3(luma), color.rgb, uSaturation);
    fragColor = vec4(clamp(res, 0.0, 1.0), color.a);
}
