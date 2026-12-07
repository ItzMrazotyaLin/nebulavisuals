#version 330 core

uniform sampler2D uTex;
uniform vec2 uDirection;

in vec2 vTexCoord;
out vec4 fragColor;

void main() {
    float sum = texture(uTex, vTexCoord).r * 0.227027;
    sum += texture(uTex, vTexCoord + uDirection * 1.0).r * 0.1945946;
    sum += texture(uTex, vTexCoord - uDirection * 1.0).r * 0.1945946;
    sum += texture(uTex, vTexCoord + uDirection * 2.0).r * 0.1216216;
    sum += texture(uTex, vTexCoord - uDirection * 2.0).r * 0.1216216;
    sum += texture(uTex, vTexCoord + uDirection * 3.0).r * 0.054054;
    sum += texture(uTex, vTexCoord - uDirection * 3.0).r * 0.054054;
    sum += texture(uTex, vTexCoord + uDirection * 4.0).r * 0.016216;
    sum += texture(uTex, vTexCoord - uDirection * 4.0).r * 0.016216;
    fragColor = vec4(sum, sum, sum, 1.0);
}
