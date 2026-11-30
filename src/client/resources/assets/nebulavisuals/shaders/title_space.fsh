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
    float a = hash12(i);
    float b = hash12(i + vec2(1.0, 0.0));
    float c = hash12(i + vec2(0.0, 1.0));
    float d = hash12(i + vec2(1.0, 1.0));
    return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
}

float fbm(vec2 p) {
    float v = 0.0;
    float amp = 0.5;
    mat2 rot = mat2(0.80, -0.60, 0.60, 0.80);
    for (int i = 0; i < 4; i++) {
        v += amp * valueNoise(p);
        p = rot * p * 2.04 + vec2(17.3, 9.1);
        amp *= 0.5;
    }
    return v;
}

vec3 starLayer(vec2 uv, float scale, float density, float time, float seedOffset) {
    vec2 gv = fract(uv * scale) - 0.5;
    vec2 id = floor(uv * scale);
    vec3 acc = vec3(0.0);

    for (int y = -1; y <= 1; y++) {
        for (int x = -1; x <= 1; x++) {
            vec2 offset = vec2(float(x), float(y));
            vec2 cell = id + offset;
            vec2 rnd = hash22(cell + seedOffset);
            if (rnd.x > density) {
                continue;
            }
            vec2 starPos = offset + (rnd - 0.5) * 0.72;
            float dist = length(gv - starPos);

            float size = mix(0.018, 0.048, pow(rnd.y, 2.6));
            float core = smoothstep(size, 0.0, dist);
            float halo = exp(-dist * (36.0 / max(size, 0.02))) * 0.35;

            float twinklePhase = rnd.x * 43.0 + rnd.y * 19.0;
            float twinkleSpeed = mix(1.1, 2.8, fract(rnd.x * 13.7));
            float twinkle = mix(0.55, 1.0, 0.5 + 0.5 * sin(time * twinkleSpeed + twinklePhase));

            float bright = mix(0.28, 1.15, pow(rnd.y, 1.8)) * twinkle;
            vec3 neutralStar = mix(vec3(0.86, 0.90, 1.0), vec3(1.0, 0.94, 0.98), fract(rnd.x * 7.3));
            vec3 tint = mix(neutralStar, clamp(u_AccentColor * 0.65 + 0.38, 0.0, 1.0), 0.42);

            acc += tint * (core + halo) * bright;
        }
    }
    return acc;
}

vec3 shootingStar(vec2 uv, float aspect, float time, float period, float phaseOffset, float slotId) {
    float shifted = time + phaseOffset;
    float cycle = floor(shifted / period);
    float localT = shifted - cycle * period;

    float life = 0.88;
    if (localT < 0.0 || localT > life) {
        return vec3(0.0);
    }

    vec2 r1 = hash22(vec2(cycle * 1.37 + slotId * 11.7, slotId * 3.13));
    vec2 r2 = hash22(vec2(cycle * 5.91 + 2.4, slotId * 7.41 + 1.9));

    // Пропуск ~15% циклов для естественной случайной периодичности
    if (r2.y < 0.15) {
        return vec3(0.0);
    }

    vec2 startPos = vec2(mix(-0.42 * aspect, 0.42 * aspect, r1.x), mix(-0.15, 0.45, r1.y));
    // Случайное направление (слева направо или справа налево по нисходящей траектории)
    float side = r2.x > 0.5 ? 1.0 : -1.0;
    float angle = (side > 0.0 ? -0.45 : -2.69) + (r2.y - 0.5) * 0.52;
    vec2 dir = vec2(cos(angle), sin(angle));

    float progress = localT / life;
    float travelDist = mix(0.28, 0.54, fract(r1.x * 5.3)) * progress;
    float envelope = sin(progress * 3.14159265);

    vec2 head = startPos + dir * travelDist;
    float tailLen = mix(0.11, 0.21, fract(r2.x * 3.7)) * (0.35 + 0.65 * envelope);
    vec2 tail = head - dir * tailLen;

    vec2 seg = head - tail;
    float segLenSq = max(dot(seg, seg), 1e-6);
    float t = clamp(dot(uv - tail, seg) / segLenSq, 0.0, 1.0);
    vec2 closest = tail + seg * t;
    float dist = length(uv - closest);

    float tailProfile = pow(t, 2.6);
    float lineCore = smoothstep(0.0022, 0.0002, dist) * tailProfile;
    float lineGlow = smoothstep(0.0110, 0.0005, dist) * tailProfile * 0.42;

    float headDist = length(uv - head);
    float headFlare = exp(-headDist * 260.0) * 1.15 + smoothstep(0.0065, 0.0, headDist) * 0.85;

    vec3 trailTint = mix(vec3(0.92, 0.94, 1.0), clamp(u_AccentColor * 0.85 + 0.22, 0.0, 1.0), 0.78);
    vec3 headTint = mix(vec3(1.0, 0.98, 1.0), clamp(u_AccentColor * 0.45 + 0.60, 0.0, 1.0), 0.42);
    vec3 starColor = trailTint * (lineCore * 1.45 + lineGlow * 1.2) + headTint * headFlare;
    return starColor * envelope;
}

void main() {
    float aspect = u_Resolution.x / max(u_Resolution.y, 1.0);
    vec2 uv = (vTexCoord - 0.5) * vec2(aspect, 1.0);

    // Глубокий космический фон, окрашенный выбранным Menu Accent
    vec3 accentDark = clamp(u_AccentColor, 0.0, 1.0);
    vec3 deepVoid = mix(vec3(0.022, 0.024, 0.038), accentDark * 0.11, 0.82);
    vec3 deepCosmos = mix(vec3(0.036, 0.038, 0.062), accentDark * 0.24, 0.86);
    vec3 nebulaTint = mix(accentDark * 0.48, accentDark.brg * 0.28 + accentDark * 0.26, 0.28);

    float gradMix = clamp(vTexCoord.y * 0.75 + (1.0 - abs(vTexCoord.x - 0.5) * 1.3) * 0.35, 0.0, 1.0);
    vec3 col = mix(deepVoid, deepCosmos, gradMix);

    // Мягкие дрейфующие туманности в оттенках Menu Accent
    float n1 = fbm(uv * 2.1 + vec2(u_Time * 0.018, -u_Time * 0.011));
    float n2 = fbm(uv * 3.4 + vec2(-u_Time * 0.012, u_Time * 0.016) + 4.7);
    float cloudMask = smoothstep(0.30, 0.85, n1 * 0.65 + n2 * 0.45);
    col += nebulaTint * cloudMask * 0.42;

    // Мягкое радиальное затемнение к краям экрана (виньетка)
    float radial = length(uv / vec2(max(aspect * 0.65, 0.8), 0.75));
    col *= mix(1.04, 0.72, clamp(radial * 0.65, 0.0, 1.0));

    // Слои мерцающих звёзд разной глубины и яркости
    vec2 drift1 = vec2(u_Time * 0.0022, u_Time * 0.0008);
    vec2 drift2 = vec2(u_Time * 0.0038, -u_Time * 0.0012);
    col += starLayer(uv + drift1, 14.0, 0.28, u_Time, 1.3) * 0.55;
    col += starLayer(uv + drift2, 9.0,  0.22, u_Time, 7.9) * 0.80;
    col += starLayer(uv + drift2 * 1.4, 5.2, 0.15, u_Time, 19.4) * 1.05;

    // Падающие звёзды в случайных направлениях и координатах с тонким затухающим хвостом
    col += shootingStar(uv, aspect, u_Time, 4.3, 0.7, 1.0);
    col += shootingStar(uv, aspect, u_Time, 5.9, 2.9, 2.0);
    col += shootingStar(uv, aspect, u_Time, 7.4, 5.1, 3.0);
    col += shootingStar(uv, aspect, u_Time, 9.1, 1.8, 4.0);

    // Светлый режим (Light + Adapt Background): чистый светлый фон с насыщенной акцентной туманностью и яркими звёздами
    if (u_LightMix > 0.001) {
        vec3 bgWhite = vec3(0.95, 0.96, 0.98);
        vec3 lightNebulaTint = mix(accentDark * 0.85, clamp(u_AccentColor, 0.0, 1.0) * 0.85, 0.65);
        float nebulaMask = clamp(cloudMask * 0.95 + (1.0 - gradMix) * 0.22, 0.0, 1.15);
        vec3 colLight = mix(bgWhite, lightNebulaTint, clamp(nebulaMask * 0.65, 0.0, 0.75));

        float lightStars = clamp(length(starLayer(uv + drift2, 9.0, 0.22, u_Time, 7.9)) * 0.55
                + length(starLayer(uv + drift2 * 1.4, 5.2, 0.15, u_Time, 19.4)) * 0.65, 0.0, 1.0);
        vec3 particleTint = clamp(u_AccentColor, 0.0, 1.0) * 0.78;
        colLight = mix(colLight, particleTint, clamp(lightStars * 0.55, 0.0, 0.70));

        float lightShoot = clamp(length(shootingStar(uv, aspect, u_Time, 4.3, 0.7, 1.0)) * 0.65
                + length(shootingStar(uv, aspect, u_Time, 5.9, 2.9, 2.0)) * 0.65, 0.0, 1.0);
        colLight = mix(colLight, clamp(u_AccentColor, 0.0, 1.0) * 0.85, clamp(lightShoot * 0.72, 0.0, 0.82));

        col = mix(col, colLight, clamp(u_LightMix, 0.0, 1.0));
    }

    // Лёгкий дитеринг против бандинга
    float dither = (hash12(gl_FragCoord.xy + fract(u_Time)) - 0.5) / 255.0;
    col = clamp(col + dither, 0.0, 1.0);

    fragColor = vec4(col, u_Alpha);
}
