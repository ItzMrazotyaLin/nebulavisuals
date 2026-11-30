#version 330 core

in vec2 vTexCoord;
out vec4 fragColor;

uniform float u_Time;
uniform vec2 u_Resolution;
uniform vec3 u_AccentColor;
uniform float u_LightMix;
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
    mat2 rot = mat2(0.80, -0.60, 0.60, 0.80);
    for (int i = 0; i < 5; i++) {
        v += amp * valueNoise(p);
        p = rot * p * 2.02 + vec2(11.7, 23.1);
        amp *= 0.5;
    }
    return v;
}

float softStars(vec2 uv, float scale, float density, float time, float seed) {
    vec2 gv = fract(uv * scale) - 0.5;
    vec2 id = floor(uv * scale);
    float acc = 0.0;
    for (int y = -1; y <= 1; y++) {
        for (int x = -1; x <= 1; x++) {
            vec2 off = vec2(float(x), float(y));
            vec2 rnd = hash22(id + off + seed);
            if (rnd.x > density) continue;
            vec2 p = off + (rnd - 0.5) * 0.72;
            float d = length(gv - p);
            float sz = mix(0.022, 0.055, pow(rnd.y, 2.2));
            float tw = 0.60 + 0.40 * sin(time * mix(0.8, 2.2, rnd.x) + rnd.y * 28.0);
            acc += (smoothstep(sz, 0.0, d) + exp(-d * 30.0) * 0.25) * tw * mix(0.3, 1.0, rnd.y);
        }
    }
    return acc;
}

void main() {
    float aspect = u_Resolution.x / max(u_Resolution.y, 1.0);
    vec2 uv = (vTexCoord - 0.5) * vec2(aspect, 1.0);

    vec3 acc = clamp(u_AccentColor, 0.0, 1.0);
    vec3 baseA = mix(vec3(0.022, 0.024, 0.038), acc * 0.12, 0.85);
    vec3 baseB = mix(vec3(0.042, 0.046, 0.074), acc * 0.26, 0.88);
    vec3 secondaryAcc = clamp(mix(acc, acc.brg * 0.85 + vec3(0.08, 0.12, 0.18), 0.28), 0.0, 1.0);

    vec2 q = vec2(fbm(uv * 1.6 + vec2(u_Time * 0.025, -u_Time * 0.015)),
                  fbm(uv * 1.6 + vec2(-u_Time * 0.018, u_Time * 0.022) + 5.2));
    vec2 r = vec2(fbm(uv * 2.3 + q * 1.45 + vec2(u_Time * 0.014, 1.7)),
                  fbm(uv * 2.1 + q * 1.35 + vec2(-u_Time * 0.019, 8.3)));
    float neb = fbm(uv * 1.9 + r * 1.2);

    vec3 col = mix(baseA, baseB, clamp(vTexCoord.y * 0.7 + 0.2, 0.0, 1.0));
    vec3 glowTint1 = clamp(acc * 0.55 + vec3(0.04, 0.04, 0.08), 0.0, 1.0);
    vec3 glowTint2 = clamp(secondaryAcc * 0.62 + vec3(0.05, 0.05, 0.09), 0.0, 1.0);

    col += glowTint1 * smoothstep(0.24, 0.88, neb) * 0.58;
    col += glowTint2 * smoothstep(0.42, 0.92, q.x * 0.6 + r.y * 0.4) * 0.44;

    float radial = length(uv / vec2(max(aspect * 0.7, 0.85), 0.78));
    col *= mix(1.06, 0.68, clamp(radial * 0.62, 0.0, 1.0));

    float stars = softStars(uv + vec2(u_Time * 0.002, 0.0), 11.0, 0.22, u_Time, 3.1) * 0.65
                + softStars(uv - vec2(0.0, u_Time * 0.0015), 6.5, 0.14, u_Time, 11.4) * 0.90;
    col += mix(vec3(0.88, 0.90, 1.0), clamp(acc * 0.65 + 0.38, 0.0, 1.0), 0.50) * stars;

    if (u_LightMix > 0.001) {
        vec3 bgWhite = vec3(0.95, 0.96, 0.98);
        float nebulaMask = smoothstep(0.18, 0.86, neb) * 0.85
                + smoothstep(0.32, 0.90, q.x * 0.6 + r.y * 0.4) * 0.38;
        vec3 nebulaCol = mix(acc * 0.85, secondaryAcc * 0.82, clamp(q.y * 0.7 + 0.3, 0.0, 1.0));
        vec3 colLight = mix(bgWhite, nebulaCol, clamp(nebulaMask * 0.65, 0.0, 0.75));
        vec3 particleTint = acc * 0.78;
        colLight = mix(colLight, particleTint, clamp(stars * 0.55, 0.0, 0.72));
        col = mix(col, colLight, clamp(u_LightMix, 0.0, 1.0));
    }

    float dither = (hash12(gl_FragCoord.xy + fract(u_Time)) - 0.5) / 255.0;
    fragColor = vec4(clamp(col + dither, 0.0, 1.0), u_Alpha);
}
