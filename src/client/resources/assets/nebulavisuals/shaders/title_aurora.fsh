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

float fbm(vec2 p) {
    float v = 0.0;
    float amp = 0.5;
    for (int i = 0; i < 4; i++) {
        v += amp * valueNoise(p);
        p = p * 2.05 + vec2(9.2, 4.7);
        amp *= 0.5;
    }
    return v;
}

float auroraRibbon(vec2 uv, float yCenter, float freq, float speed, float width, float phase) {
    float wave = sin(uv.x * freq + u_Time * speed + phase) * 0.11
               + sin(uv.x * (freq * 1.9) - u_Time * (speed * 0.7) + phase * 1.7) * 0.055;
    float n = (fbm(vec2(uv.x * 2.2 + u_Time * 0.06, uv.y * 1.4 + phase)) - 0.5) * 0.12;
    float d = uv.y - (yCenter + wave + n);
    float upwardTail = d > 0.0 ? exp(-d * (14.0 / width)) : exp(d * (34.0 / width));
    float shimmer = 0.65 + 0.35 * sin(uv.x * 7.5 + u_Time * 0.65 + n * 8.0);
    return upwardTail * shimmer;
}

float starField(vec2 uv, float scale, float density, float time, float seed) {
    vec2 gv = fract(uv * scale) - 0.5;
    vec2 id = floor(uv * scale);
    float acc = 0.0;
    for (int y = -1; y <= 1; y++) {
        for (int x = -1; x <= 1; x++) {
            vec2 off = vec2(float(x), float(y));
            vec2 rnd = hash22(id + off + seed);
            if (rnd.x > density) continue;
            float d = length(gv - (off + (rnd - 0.5) * 0.72));
            float sz = mix(0.016, 0.042, pow(rnd.y, 2.4));
            float tw = 0.58 + 0.42 * sin(time * mix(1.0, 2.4, rnd.x) + rnd.y * 31.0);
            acc += smoothstep(sz, 0.0, d) * tw * mix(0.3, 1.0, rnd.y);
        }
    }
    return acc;
}

void main() {
    float aspect = u_Resolution.x / max(u_Resolution.y, 1.0);
    vec2 uv = (vTexCoord - 0.5) * vec2(aspect, 1.0);

    // Ночное глубокое небо
    vec3 skyLow = vec3(0.028, 0.042, 0.072);
    vec3 skyHigh = vec3(0.020, 0.018, 0.055);
    vec3 col = mix(skyLow, skyHigh, smoothstep(-0.45, 0.50, uv.y));

    float r1 = auroraRibbon(uv, 0.06, 2.3, 0.28, 1.15, 0.4);
    float r2 = auroraRibbon(uv, 0.16, 3.1, -0.22, 1.35, 2.5);
    float r3 = auroraRibbon(uv, -0.05, 1.8, 0.18, 0.95, 4.1);

    vec3 emerald = vec3(0.10, 0.85, 0.64);
    vec3 cyanTeal = vec3(0.14, 0.68, 0.88);
    vec3 accentBand = mix(vec3(0.55, 0.30, 0.95), clamp(u_AccentColor * 0.9 + 0.1, 0.0, 1.0), 0.55);

    col += emerald * r1 * 0.36;
    col += cyanTeal * r2 * 0.28;
    col += accentBand * r3 * 0.24;

    float stars = starField(uv, 13.0, 0.20, u_Time, 4.7) * 0.65
                + starField(uv, 7.5, 0.14, u_Time, 12.2) * 0.85;
    col += vec3(0.84, 0.95, 1.0) * stars;

    float vig = length(uv / vec2(max(aspect * 0.72, 0.85), 0.78));
    col *= mix(1.04, 0.68, clamp(vig * 0.62, 0.0, 1.0));

    float dither = (hash12(gl_FragCoord.xy + fract(u_Time)) - 0.5) / 255.0;
    fragColor = vec4(clamp(col + dither, 0.0, 1.0), u_Alpha);
}
