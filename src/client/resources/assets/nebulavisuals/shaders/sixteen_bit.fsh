#version 330 core

in vec2 vTexCoord;
out vec4 fragColor;

uniform sampler2D uScreenTex;
uniform vec2 uResolution;
uniform float uPixelSize;

// Классическая 16-цветная палитра EGA / VGA Windows 3.0 / 3.1
const vec3 WIN31_PALETTE[16] = vec3[16](
    vec3(0.0, 0.0, 0.0),          // 0: Black
    vec3(0.502, 0.0, 0.0),        // 1: Maroon
    vec3(0.0, 0.502, 0.0),        // 2: Green
    vec3(0.502, 0.502, 0.0),      // 3: Olive
    vec3(0.0, 0.0, 0.502),        // 4: Navy
    vec3(0.502, 0.0, 0.502),      // 5: Purple
    vec3(0.0, 0.502, 0.502),      // 6: Teal
    vec3(0.753, 0.753, 0.753),    // 7: Silver (Light Gray)
    vec3(0.502, 0.502, 0.502),    // 8: Dark Gray
    vec3(1.0, 0.0, 0.0),          // 9: Red
    vec3(0.0, 1.0, 0.0),          // 10: Lime
    vec3(1.0, 1.0, 0.0),          // 11: Yellow
    vec3(0.0, 0.0, 1.0),          // 12: Blue
    vec3(1.0, 0.0, 1.0),          // 13: Magenta / Fuchsia
    vec3(0.0, 1.0, 1.0),          // 14: Cyan / Aqua
    vec3(1.0, 1.0, 1.0)           // 15: White
);

float bayer4x4(ivec2 cell) {
    int x = cell.x & 3;
    int y = cell.y & 3;
    int idx = (y << 2) | x;
    const float m[16] = float[16](
         0.0 / 16.0,  8.0 / 16.0,  2.0 / 16.0, 10.0 / 16.0,
        12.0 / 16.0,  4.0 / 16.0, 14.0 / 16.0,  6.0 / 16.0,
         3.0 / 16.0, 11.0 / 16.0,  1.0 / 16.0,  9.0 / 16.0,
        15.0 / 16.0,  7.0 / 16.0, 13.0 / 16.0,  5.0 / 16.0
    );
    return m[idx] - 0.5;
}

void main() {
    float stepPx = max(1.0, uPixelSize);
    vec2 virtualRes = max(vec2(64.0), floor(uResolution / stepPx));
    ivec2 pixelCell = ivec2(floor(vTexCoord * virtualRes));
    vec2 snappedUv = (vec2(pixelCell) + 0.5) / virtualRes;
    snappedUv = clamp(snappedUv, vec2(0.0005), vec2(0.9995));

    vec4 src = texture(uScreenTex, snappedUv);
    float dither = bayer4x4(pixelCell) * 0.34;
    vec3 target = clamp(src.rgb + vec3(dither), 0.0, 1.0);

    vec3 bestColor = WIN31_PALETTE[0];
    float bestDist = 1e9;
    for (int i = 0; i < 16; i++) {
        vec3 diff = target - WIN31_PALETTE[i];
        // Восприятие яркости ближе к человеческому зрению (Rec.601 weights)
        float dist = dot(diff * diff, vec3(0.299, 0.587, 0.114)) + dot(diff * diff, vec3(0.18));
        if (dist < bestDist) {
            bestDist = dist;
            bestColor = WIN31_PALETTE[i];
        }
    }

    fragColor = vec4(bestColor, src.a);
}
