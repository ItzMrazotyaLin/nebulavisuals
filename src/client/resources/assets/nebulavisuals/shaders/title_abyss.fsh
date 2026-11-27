#version 330 core

in vec2 vTexCoord;
out vec4 fragColor;

uniform float u_Time;
uniform vec2 u_Resolution;
uniform vec3 u_AccentColor;
uniform float u_Alpha;

float hash12(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

vec2 hash22(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * vec3(0.1031, 0.1030, 0.0973));
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.xx + p3.yz) * p3.zy);
}

float valueNoise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    vec2 u = f * f * (3.0 - 2.0 * f);
    return mix(
        mix(hash12(i), hash12(i + vec2(1.0, 0.0)), u.x),
        mix(hash12(i + vec2(0.0, 1.0)), hash12(i + vec2(1.0, 1.0)), u.x),
        u.y
    );
}

float dustLayer(vec2 uv, float scale, float density, float time, float seed) {
    vec2 gv = fract(uv * scale) - 0.5;
    vec2 id = floor(uv * scale);
    float acc = 0.0;
    for (int y = -1; y <= 1; y++) {
        for (int x = -1; x <= 1; x++) {
            vec2 off = vec2(float(x), float(y));
            vec2 rnd = hash22(id + off + seed);
            if (rnd.x > density) continue;
            float d = length(gv - (off + (rnd - 0.5) * 0.78));
            float sz = mix(0.012, 0.036, pow(rnd.y, 2.8));
            float pulse = 0.52 + 0.48 * sin(time * mix(0.6, 1.6, rnd.x) + rnd.y * 40.0);
            acc += smoothstep(sz, 0.0, d) * pulse * mix(0.22, 0.85, pow(rnd.y, 1.6));
        }
    }
    return acc;
}

void main() {
    float aspect = u_Resolution.x / max(u_Resolution.y, 1.0);
    vec2 uv = (vTexCoord - 0.5) * vec2(aspect, 1.0);

    // Минималистичный глубокий чёрно-фиолетовый космос
    vec3 abyssBlack = vec3(0.016, 0.012, 0.031);
    vec3 abyssViolet = vec3(0.052, 0.031, 0.098);
    float centerGlow = exp(-dot(uv * vec2(0.85, 1.15), uv * vec2(0.85, 1.15)) * 1.4);
    vec3 col = mix(abyssBlack, abyssViolet, centerGlow * 0.85);

    // Тончайшая звёздная пыль с медленным параллаксом
    float mist = valueNoise(uv * 2.5 + vec2(u_Time * 0.009, -u_Time * 0.007));
    col += mix(vec3(0.06, 0.03, 0.12), u_AccentColor * 0.14, 0.35) * smoothstep(0.35, 0.90, mist) * 0.45;

    vec2 p1 = uv + vec2(u_Time * 0.0014, u_Time * 0.0007);
    vec2 p2 = uv + vec2(u_Time * 0.0030, -u_Time * 0.0012);
    vec2 p3 = uv + vec2(u_Time * 0.0052, u_Time * 0.0018);

    float d1 = dustLayer(p1, 18.0, 0.34, u_Time, 1.7) * 0.42;
    float d2 = dustLayer(p2, 11.5, 0.24, u_Time, 8.3) * 0.65;
    float d3 = dustLayer(p3, 6.8, 0.14, u_Time, 15.9) * 0.85;

    vec3 dustTint = mix(vec3(0.76, 0.72, 0.92), clamp(u_AccentColor * 0.5 + 0.5, 0.0, 1.0), 0.24);
    col += dustTint * (d1 + d2 + d3);

    float dither = (hash12(gl_FragCoord.xy + fract(u_Time)) - 0.5) / 255.0;
    fragColor = vec4(clamp(col + dither, 0.0, 1.0), u_Alpha);
}
