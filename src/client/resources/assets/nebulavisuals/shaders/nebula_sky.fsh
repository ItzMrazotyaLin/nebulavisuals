#version 330 core

in vec2 v_Ndc;

uniform mat4 u_InvProj;
uniform mat3 u_InvViewRot;
uniform int u_SkyIndex; // 0=Golden Sunset, 1=Alpine Clear, 2=Crimson Twilight, 3=Nebula, 4=Aurora, 5=Starfall
uniform float u_Time;
uniform vec3 u_SunDir;
uniform vec3 u_MoonDir;
uniform float u_Rain;
uniform float u_Thunder;

out vec4 fragColor;

float hash11(float p) {
    p = fract(p * 0.1031);
    p *= p + 33.33;
    p *= p + p;
    return fract(p);
}

float hash31(vec3 p) {
    p = fract(p * 0.1031);
    p += dot(p, p.zyx + 31.32);
    return fract((p.x + p.y) * p.z);
}

vec3 hash33(vec3 p) {
    p = fract(p * vec3(0.1031, 0.1030, 0.0973));
    p += dot(p, p.yxz + 33.33);
    return fract((p.xxy + p.yxx) * p.zyx);
}

float noise3(vec3 p) {
    vec3 i = floor(p);
    vec3 f = fract(p);
    vec3 u = f * f * (3.0 - 2.0 * f);

    float n000 = hash31(i + vec3(0.0, 0.0, 0.0));
    float n100 = hash31(i + vec3(1.0, 0.0, 0.0));
    float n010 = hash31(i + vec3(0.0, 1.0, 0.0));
    float n110 = hash31(i + vec3(1.0, 1.0, 0.0));
    float n001 = hash31(i + vec3(0.0, 0.0, 1.0));
    float n101 = hash31(i + vec3(1.0, 0.0, 1.0));
    float n011 = hash31(i + vec3(0.0, 1.0, 1.0));
    float n111 = hash31(i + vec3(1.0, 1.0, 1.0));

    float nx00 = mix(n000, n100, u.x);
    float nx10 = mix(n010, n110, u.x);
    float nx01 = mix(n001, n101, u.x);
    float nx11 = mix(n011, n111, u.x);

    float nxy0 = mix(nx00, nx10, u.y);
    float nxy1 = mix(nx01, nx11, u.y);

    return mix(nxy0, nxy1, u.z);
}

float fbm3(vec3 p) {
    float sum = 0.0;
    float amp = 0.5;
    for (int i = 0; i < 3; i++) {
        sum += amp * noise3(p);
        p = p * 2.07 + vec3(9.2, -5.7, 11.3);
        amp *= 0.5;
    }
    return sum;
}

float fbm4(vec3 p) {
    float sum = 0.0;
    float amp = 0.5;
    for (int i = 0; i < 4; i++) {
        sum += amp * noise3(p);
        p = p * 2.03 + vec3(13.7, -7.3, 5.1);
        amp *= 0.5;
    }
    return sum;
}

vec3 starLayer(vec3 dir, float scale, float densityThreshold, float coreRadius, float haloStrength, float speed, bool multicolor) {
    vec3 p = dir * scale;
    vec3 id = floor(p);
    vec3 f = fract(p) - 0.5;

    vec3 rnd = hash33(id);
    if (rnd.x < densityThreshold) {
        return vec3(0.0);
    }

    vec3 jitter = (hash33(id + 17.31) - 0.5) * 0.40;
    float d = length(f - jitter);
    if (d > 0.27) {
        return vec3(0.0);
    }

    float core = pow(clamp(1.0 - d / coreRadius, 0.0, 1.0), 3.6);
    float halo = exp(-d * 17.0) * smoothstep(0.27, 0.0, d) * haloStrength;

    float phase = rnd.y * 6.2831853;
    float freq = 1.2 + rnd.z * 2.6;
    float twinkle = 0.62 + 0.38 * sin(u_Time * freq * speed + phase);

    vec3 starTint;
    if (multicolor) {
        vec3 palA = mix(vec3(0.58, 0.78, 1.0), vec3(1.0, 0.84, 0.56), rnd.y);
        vec3 palB = mix(vec3(0.95, 0.68, 1.0), vec3(0.56, 0.96, 0.90), rnd.z);
        starTint = mix(palA, palB, fract(rnd.x * 13.7));
    } else {
        starTint = mix(vec3(0.75, 0.87, 1.0), vec3(1.0, 0.95, 0.88), rnd.z);
    }
    float lum = (core + halo) * twinkle * (0.55 + 0.65 * fract(rnd.x * 23.17));
    return starTint * lum;
}

vec3 computeStarfield(vec3 dir, float intensity, float densityBoost, bool multicolor) {
    if (intensity <= 0.001) {
        return vec3(0.0);
    }
    float starFade = smoothstep(0.005, 0.22, dir.y);
    float shift = clamp(densityBoost, -0.08, 0.26);
    vec3 dustStars = starLayer(dir, 122.0, 0.64 - shift, 0.11, 0.14, 1.15, multicolor);
    vec3 brightStars = starLayer(dir, 46.0, 0.84 - shift * 0.6, 0.15, 0.52, 0.85, multicolor);
    return (dustStars * 0.75 + brightStars * 1.28) * intensity * starFade;
}

vec3 renderSunMoon(vec3 dir, vec3 sunDir, vec3 moonDir, float nightW, float twiW, float horizonClip, float weatherDim,
                   vec3 sunGlowCol, float sunHaloScale, float moonMask) {
    vec3 res = vec3(0.0);
    float sunAngleDist = acos(clamp(dot(dir, sunDir), -1.0, 1.0));
    float sunVis = smoothstep(-0.18, 0.02, sunDir.y) * horizonClip * weatherDim;
    float sunDisc = smoothstep(0.038, 0.031, sunAngleDist);
    float sunCorona = (exp(-sunAngleDist * 18.0) * 0.68 + exp(-sunAngleDist * 5.2) * 0.28) * sunHaloScale;
    res += (vec3(1.0, 0.97, 0.88) * sunDisc * 1.38 + sunGlowCol * sunCorona) * sunVis;

    float moonAngleDist = acos(clamp(dot(dir, moonDir), -1.0, 1.0));
    float moonVis = smoothstep(-0.15, 0.05, moonDir.y) * horizonClip * clamp(nightW + twiW * 0.45, 0.0, 1.0) * weatherDim;
    float moonDisc = smoothstep(0.031, 0.025, moonAngleDist);
    float moonHalo = exp(-moonAngleDist * 14.5) * 0.34;
    res += (vec3(0.95, 0.96, 1.0) * moonDisc + vec3(0.72, 0.80, 0.96) * moonHalo) * moonVis * moonMask;
    return res;
}

vec3 applyOvercastRain(vec3 baseSky, vec3 dir, float overcast, float thunder, float dayW, float twiW, bool cosmic) {
    if (overcast <= 0.001) {
        return baseSky;
    }
    float lum = (cosmic ? 0.14 : 0.22) + (cosmic ? 0.34 : 0.62) * (dayW + twiW * 0.50) - thunder * 0.12;
    float stormClouds = smoothstep(0.28, 0.74, fbm4(dir * 3.1 + vec3(u_Time * 0.014, 0.0, u_Time * 0.008)));
    vec3 stormBase = vec3(0.22, 0.25, 0.31) * lum;
    vec3 stormDark = vec3(0.12, 0.14, 0.19) * lum;
    vec3 overcastColor = mix(stormBase, stormDark, stormClouds * smoothstep(-0.04, 0.26, dir.y));
    return mix(baseSky, overcastColor, overcast * 0.91);
}

// =========================================================================
// 0. Golden Sunset: многослойные перистые облака (Cirrus) + янтарный горизонт
// =========================================================================
vec3 renderGoldenSunset(vec3 dir, vec3 sunDir, vec3 moonDir, float dayW, float nightW, float twiW,
                        float mornW, float eveW, float overcast, float thunder, float weatherDim, float horizonClip) {
    float up = clamp(dir.y, 0.0, 1.0);
    float horizonPow = pow(1.0 - up, 3.0);
    float midGlow = pow(1.0 - up, 1.5) * 0.24;
    float down = clamp(-dir.y, 0.0, 1.0);

    vec3 zenithCol =
        vec3(0.30, 0.54, 0.86) * mornW +
        vec3(0.18, 0.46, 0.84) * dayW +
        vec3(0.15, 0.11, 0.29) * eveW +
        vec3(0.03, 0.04, 0.11) * nightW;
    vec3 horizonCol =
        vec3(0.96, 0.68, 0.64) * mornW +
        vec3(0.87, 0.86, 0.77) * dayW +
        vec3(0.95, 0.47, 0.20) * eveW +
        vec3(0.16, 0.11, 0.23) * nightW;
    vec3 midBand = mix(vec3(0.56, 0.72, 0.90), vec3(0.58, 0.23, 0.34), eveW / max(0.001, twiW));

    vec3 upper = mix(zenithCol, horizonCol, clamp(horizonPow + midGlow, 0.0, 1.0));
    upper = mix(upper, midBand, twiW * smoothstep(0.05, 0.45, up) * smoothstep(0.88, 0.10, up) * 0.52);
    vec3 nadir = mix(horizonCol, zenithCol * 0.52, 0.72);
    vec3 sky = mix(upper, nadir, smoothstep(0.0, 0.65, down));

    float sunDot = clamp(dot(dir, sunDir), 0.0, 1.0);
    sky += vec3(1.0, 0.60, 0.30) * pow(sunDot, 4.0) * exp(-max(dir.y + 0.06, 0.0) * 5.0) * (mornW * 0.45 + eveW * 0.78 + dayW * 0.18);

    // Многослойные вытянутые перистые облака (Cirrus)
    float skyProj = max(dir.y, 0.06) + 0.12;
    vec2 cuv = dir.xz / skyProj;
    float warp = fbm3(vec3(cuv * 0.45 + vec2(u_Time * 0.008, 0.0), 1.3));
    vec2 cirrus1Uv = vec2(cuv.x * 0.38 + cuv.y * 0.18 + warp * 0.35 + u_Time * 0.012, cuv.y * 1.45 - cuv.x * 0.12);
    vec2 cirrus2Uv = vec2(cuv.x * 0.55 - cuv.y * 0.22 + warp * 0.42 + u_Time * 0.017, cuv.y * 2.15);

    float wisp1 = smoothstep(0.46, 0.76, fbm4(vec3(cirrus1Uv, 2.1)));
    float wisp2 = smoothstep(0.50, 0.80, fbm3(vec3(cirrus2Uv, 5.4)));
    float cirrusAlpha = clamp((wisp1 * 0.68 + wisp2 * 0.52) * smoothstep(-0.02, 0.18, dir.y), 0.0, 1.0);

    vec3 cirrusCol =
        vec3(1.0, 0.82, 0.78) * mornW +
        vec3(0.95, 0.94, 0.92) * dayW +
        vec3(0.98, 0.56, 0.28) * eveW +
        vec3(0.16, 0.14, 0.28) * nightW;
    cirrusCol = mix(cirrusCol, vec3(1.0, 0.78, 0.48), pow(sunDot, 2.5) * (eveW + mornW * 0.6) * 0.65);

    sky = mix(sky, cirrusCol, cirrusAlpha * 0.64);
    sky = applyOvercastRain(sky, dir, overcast, thunder, dayW, twiW, false);

    float starMask = clamp(nightW + eveW * 0.38 + mornW * 0.22, 0.0, 1.0) * weatherDim;
    vec3 stars = computeStarfield(dir, 0.75, 0.0, false) * starMask * (1.0 - cirrusAlpha * 0.80);
    vec3 cel = renderSunMoon(dir, sunDir, moonDir, nightW, twiW, horizonClip, weatherDim, vec3(1.0, 0.64, 0.26), 1.0, 1.0 - cirrusAlpha * 0.55);
    return sky + stars + cel;
}

// =========================================================================
// 1. Alpine Clear: чистое небо с пушистыми кучевыми облаками (FBM Cumulus)
// =========================================================================
vec3 renderAlpineClear(vec3 dir, vec3 sunDir, vec3 moonDir, float dayW, float nightW, float twiW,
                       float mornW, float eveW, float overcast, float thunder, float weatherDim, float horizonClip) {
    float up = clamp(dir.y, 0.0, 1.0);
    float horizonPow = pow(1.0 - up, 3.2);
    float rayleigh = pow(1.0 - up, 1.7) * 0.28;
    float down = clamp(-dir.y, 0.0, 1.0);

    vec3 zenithCol =
        vec3(0.28, 0.56, 0.92) * mornW +
        vec3(0.13, 0.45, 0.90) * dayW +
        vec3(0.17, 0.28, 0.60) * eveW +
        vec3(0.025, 0.055, 0.15) * nightW;
    vec3 horizonCol =
        vec3(0.94, 0.80, 0.74) * mornW +
        vec3(0.76, 0.90, 0.98) * dayW +
        vec3(0.94, 0.68, 0.42) * eveW +
        vec3(0.12, 0.15, 0.29) * nightW;

    vec3 upper = mix(zenithCol, horizonCol, clamp(horizonPow + rayleigh, 0.0, 1.0));
    vec3 nadir = mix(horizonCol, zenithCol * 0.55, 0.70);
    vec3 sky = mix(upper, nadir, smoothstep(0.0, 0.65, down));

    float sunDot = clamp(dot(dir, sunDir), 0.0, 1.0);
    sky += vec3(0.95, 0.92, 0.84) * pow(sunDot, 5.0) * (dayW * 0.16 + twiW * 0.35);

    // Пушистые кучевые облака (FBM Cumulus) с объёмной тенью снизу и серебристым краем
    float skyProj = max(dir.y, 0.055) + 0.15;
    vec2 cuv = dir.xz / skyProj;
    vec2 drift = vec2(u_Time * 0.010, u_Time * 0.004);
    float baseShape = fbm4(vec3(cuv * 0.65 + drift, 3.1));
    float puffDetail = fbm4(vec3(cuv * 1.65 + drift * 1.4, 7.2));
    float cumDens = smoothstep(0.50, 0.72, baseShape * 0.72 + puffDetail * 0.34);
    float cumAlpha = clamp(cumDens * (0.75 + 0.30 * puffDetail), 0.0, 1.0) * smoothstep(-0.01, 0.17, dir.y);

    // Освещённость верха кучевых облаков от солнца
    float edgeLight = smoothstep(0.50, 0.68, baseShape) * (1.0 - smoothstep(0.68, 0.88, baseShape));
    float silverLining = pow(sunDot, 6.0) * edgeLight * 0.55;
    vec3 cumTop =
        vec3(1.0, 0.88, 0.84) * mornW +
        vec3(0.98, 0.99, 1.0) * dayW +
        vec3(0.98, 0.66, 0.44) * eveW +
        vec3(0.14, 0.17, 0.30) * nightW;
    vec3 cumBase =
        vec3(0.66, 0.66, 0.78) * mornW +
        vec3(0.72, 0.80, 0.90) * dayW +
        vec3(0.42, 0.32, 0.46) * eveW +
        vec3(0.06, 0.08, 0.16) * nightW;
    float litFactor = clamp(smoothstep(0.45, 0.82, puffDetail) * 0.75 + 0.25 * sunDot, 0.0, 1.0);
    vec3 cumCol = mix(cumBase, cumTop, litFactor) + vec3(1.0, 0.95, 0.85) * silverLining * (dayW + twiW);

    sky = mix(sky, cumCol, cumAlpha * 0.82);
    sky = applyOvercastRain(sky, dir, overcast, thunder, dayW, twiW, false);

    float starMask = clamp(nightW + twiW * 0.28, 0.0, 1.0) * weatherDim;
    vec3 stars = computeStarfield(dir, 0.82, 0.0, false) * starMask * (1.0 - cumAlpha * 0.92);
    vec3 cel = renderSunMoon(dir, sunDir, moonDir, nightW, twiW, horizonClip, weatherDim, vec3(0.95, 0.88, 0.70), 0.95, 1.0 - cumAlpha * 0.75);
    return sky + stars + cel;
}

// =========================================================================
// 2. Crimson Twilight: драматичное сумеречное небо с контрастными грядами облаков
// =========================================================================
vec3 renderCrimsonTwilight(vec3 dir, vec3 sunDir, vec3 moonDir, float dayW, float nightW, float twiW,
                           float mornW, float eveW, float overcast, float thunder, float weatherDim, float horizonClip) {
    float up = clamp(dir.y, 0.0, 1.0);
    float horizonPow = pow(1.0 - up, 2.7);
    float down = clamp(-dir.y, 0.0, 1.0);

    vec3 zenithCol =
        vec3(0.24, 0.26, 0.56) * mornW +
        vec3(0.18, 0.29, 0.58) * dayW +
        vec3(0.11, 0.045, 0.19) * eveW +
        vec3(0.03, 0.015, 0.09) * nightW;
    vec3 horizonCol =
        vec3(0.90, 0.48, 0.62) * mornW +
        vec3(0.76, 0.62, 0.72) * dayW +
        vec3(0.88, 0.20, 0.36) * eveW +
        vec3(0.18, 0.06, 0.16) * nightW;
    vec3 bandCol = mix(vec3(0.56, 0.36, 0.62), vec3(0.46, 0.12, 0.28), eveW / max(0.001, twiW));

    vec3 upper = mix(zenithCol, horizonCol, clamp(horizonPow + 0.18 * (1.0 - up), 0.0, 1.0));
    upper = mix(upper, bandCol, smoothstep(0.08, 0.42, up) * smoothstep(0.85, 0.12, up) * (0.48 + 0.35 * twiW));
    vec3 nadir = mix(horizonCol, zenithCol * 0.50, 0.74);
    vec3 sky = mix(upper, nadir, smoothstep(0.0, 0.65, down));

    float sunDot = clamp(dot(dir, sunDir), 0.0, 1.0);
    sky += vec3(0.98, 0.28, 0.46) * pow(sunDot, 3.6) * exp(-max(dir.y + 0.05, 0.0) * 4.5) * (0.20 * dayW + 0.85 * eveW + 0.50 * mornW);

    // Контрастные слоистые гряды облаков (волновые полосы стратокумулуса)
    float skyProj = max(dir.y, 0.055) + 0.13;
    vec2 cuv = dir.xz / skyProj;
    float warp = fbm4(vec3(cuv * 0.52 + vec2(u_Time * 0.011, 0.0), 4.1));
    float ridgeWave = 0.5 + 0.5 * sin(cuv.y * 2.8 + cuv.x * 0.85 + warp * 5.2 - u_Time * 0.05);
    float fineBand = fbm3(vec3(cuv * 1.45 + vec2(u_Time * 0.016, -u_Time * 0.006), 8.6));
    float strata = smoothstep(0.36, 0.74, ridgeWave * 0.62 + fineBand * 0.44);
    float strataAlpha = strata * smoothstep(-0.02, 0.16, dir.y);

    vec3 darkRidge =
        vec3(0.24, 0.22, 0.38) * mornW +
        vec3(0.34, 0.36, 0.50) * dayW +
        vec3(0.14, 0.05, 0.14) * eveW +
        vec3(0.05, 0.025, 0.08) * nightW;
    vec3 backlitEdge =
        vec3(0.95, 0.50, 0.66) * mornW +
        vec3(0.84, 0.66, 0.76) * dayW +
        vec3(0.96, 0.30, 0.46) * eveW +
        vec3(0.22, 0.08, 0.20) * nightW;
    float rimGlow = clamp((1.0 - strata * 0.55) * (0.45 + 0.55 * pow(sunDot, 1.8) + (1.0 - up) * 0.35), 0.0, 1.0);
    vec3 ridgeCol = mix(darkRidge, backlitEdge, rimGlow * 0.82);

    sky = mix(sky, ridgeCol, strataAlpha * 0.86);
    sky = applyOvercastRain(sky, dir, overcast, thunder, dayW, twiW, false);

    float starMask = clamp(nightW + eveW * 0.48 + mornW * 0.25, 0.0, 1.0) * weatherDim;
    vec3 stars = computeStarfield(dir, 0.78, 0.0, false) * starMask * (1.0 - strataAlpha * 0.90);
    vec3 cel = renderSunMoon(dir, sunDir, moonDir, nightW, twiW, horizonClip, weatherDim, vec3(0.96, 0.28, 0.46), 1.02, 1.0 - strataAlpha * 0.72);
    return sky + stars + cel;
}

// =========================================================================
// 3. Nebula: объёмная многослойная космическая туманность со звёздными скоплениями
// =========================================================================
vec3 renderNebula(vec3 dir, vec3 sunDir, vec3 moonDir, float dayW, float nightW, float twiW,
                  float overcast, float thunder, float weatherDim, float horizonClip) {
    float up = clamp(dir.y, 0.0, 1.0);
    float horizonPow = pow(1.0 - up, 2.9);
    float down = clamp(-dir.y, 0.0, 1.0);

    vec3 nightBase = mix(vec3(0.025, 0.020, 0.085), vec3(0.085, 0.065, 0.21), horizonPow);
    vec3 dayBase = mix(vec3(0.055, 0.060, 0.165), vec3(0.145, 0.135, 0.30), horizonPow);
    vec3 baseSky = mix(mix(nightBase, mix(nightBase, vec3(0.12, 0.08, 0.24), horizonPow), twiW * 0.6), dayBase, dayW);
    baseSky = mix(baseSky, baseSky * 0.62, smoothstep(0.0, 0.65, down));

    float skyFade = smoothstep(-0.04, 0.22, dir.y);
    float cosmicVis = mix(1.0, 0.72, dayW) * weatherDim;
    float starVis = mix(1.0, 0.56, dayW) * weatherDim;

    // 3-слойная закрученная объёмная туманность
    vec3 flow = vec3(u_Time * 0.011, -u_Time * 0.005, u_Time * 0.008);
    vec3 q = dir * 2.1 + flow;
    float warp = fbm4(q);
    float layer1 = fbm4(q * 1.15 + vec3(warp * 1.45, -warp * 0.90, warp * 0.70));
    float layer2 = fbm4(q * 2.15 - vec3(warp * 0.80, warp * 1.25, -warp * 0.60));
    float layer3 = fbm3(q * 3.40 + vec3(layer1 * 0.95));

    vec3 bandNormal = normalize(vec3(0.35, 0.78, -0.52));
    float bandEnv = exp(-pow(abs(dot(dir, bandNormal)), 1.5) * 2.1) * 0.65 + 0.35;

    float c1 = smoothstep(0.34, 0.78, layer1) * bandEnv;
    float c2 = smoothstep(0.40, 0.84, layer2) * bandEnv;
    float c3 = smoothstep(0.46, 0.88, layer3) * bandEnv;
    float dustRift = smoothstep(0.46, 0.76, fbm3(q * 2.7 + vec3(layer2 * 1.1))) * bandEnv;

    vec3 colViolet = vec3(0.56, 0.24, 0.92);
    vec3 colTeal = vec3(0.18, 0.82, 0.78);
    vec3 colMagenta = vec3(0.92, 0.34, 0.72);
    vec3 nebula = (colViolet * c1 * 0.85 + colTeal * c2 * 0.88 + colMagenta * c3 * 0.62) * (1.0 - dustRift * 0.52) * skyFade;

    // Звёздные скопления внутри плотных ядер туманности
    float clusterMask = smoothstep(0.45, 0.85, c1 * 0.6 + c2 * 0.6);
    vec3 stars = computeStarfield(dir, 1.05 * starVis, 0.05, true);
    stars += starLayer(dir, 155.0, 0.66 - clusterMask * 0.20, 0.11, 0.14, 0.9, true) * clusterMask * starVis * 0.85;

    vec3 sky = baseSky + nebula * cosmicVis + stars;
    sky = applyOvercastRain(sky, dir, overcast, thunder, dayW, twiW, true);
    vec3 cel = renderSunMoon(dir, sunDir, moonDir, nightW, twiW, horizonClip, weatherDim, vec3(0.64, 0.56, 0.96), 0.55, 1.0);
    return sky + cel;
}

// =========================================================================
// 4. Aurora: звёздное космическое небо с переливающимися полосами северного сияния
// =========================================================================
vec3 renderAurora(vec3 dir, vec3 sunDir, vec3 moonDir, float dayW, float nightW, float twiW,
                  float overcast, float thunder, float weatherDim, float horizonClip) {
    float up = clamp(dir.y, 0.0, 1.0);
    float horizonPow = pow(1.0 - up, 3.0);
    float down = clamp(-dir.y, 0.0, 1.0);

    vec3 nightBase = mix(vec3(0.012, 0.032, 0.072), vec3(0.036, 0.110, 0.175), horizonPow);
    vec3 dayBase = mix(vec3(0.035, 0.082, 0.155), vec3(0.095, 0.205, 0.285), horizonPow);
    vec3 baseSky = mix(mix(nightBase, mix(nightBase, vec3(0.055, 0.135, 0.215), horizonPow), twiW * 0.55), dayBase, dayW);
    baseSky = mix(baseSky, baseSky * 0.60, smoothstep(0.0, 0.65, down));

    float starVis = mix(1.0, 0.52, dayW) * weatherDim;
    float auroraVis = mix(1.0, 0.58, dayW) * weatherDim;

    // 3 параллакс-слоя плавно изгибающихся и переливающихся лент северного сияния
    float elev = max(dir.y, 0.035);
    vec2 auraUv = dir.xz / (elev + 0.15);

    vec2 p1 = auraUv * 0.42;
    float w1 = fbm3(vec3(p1 * 1.30, u_Time * 0.055));
    float wave1 = sin(p1.x * 2.1 + p1.y * 0.85 + w1 * 4.5 + u_Time * 0.24);
    float curtain1 = exp(-abs(wave1) * 4.6);

    vec2 p2 = auraUv * 0.62 + vec2(3.7, -2.1);
    float w2 = fbm3(vec3(p2 * 1.15, u_Time * 0.045 + 4.2));
    float wave2 = sin(p2.x * 1.75 - p2.y * 1.15 + w2 * 4.0 - u_Time * 0.19);
    float curtain2 = exp(-abs(wave2) * 5.8) * 0.88;

    vec2 p3 = auraUv * 0.84 + vec2(-2.4, 4.9);
    float w3 = fbm3(vec3(p3 * 1.05, u_Time * 0.038 + 8.1));
    float wave3 = sin(p3.x * 1.45 + p3.y * 1.40 + w3 * 3.6 + u_Time * 0.15);
    float curtain3 = exp(-abs(wave3) * 7.2) * 0.65;

    float rays = 0.50 + 0.50 * noise3(vec3(auraUv * 3.8, u_Time * 0.14));
    float verticalEnv = smoothstep(0.012, 0.22, dir.y) * exp(-max(dir.y - 0.18, 0.0) * 1.50);

    vec3 colEmerald = vec3(0.14, 0.94, 0.68);
    vec3 colCyan = vec3(0.18, 0.76, 0.96);
    vec3 colViolet = vec3(0.64, 0.24, 0.98);

    float altMid = smoothstep(0.08, 0.46, dir.y);
    float altTop = smoothstep(0.26, 0.68, dir.y);
    vec3 tint1 = mix(colEmerald, mix(colCyan, colViolet, altTop), altMid);
    vec3 tint2 = mix(colCyan, colViolet, smoothstep(0.16, 0.58, dir.y));
    vec3 tint3 = mix(colEmerald * 0.85, colViolet, 0.55);

    vec3 aurora = (
        tint1 * curtain1 * 1.05 +
        tint2 * curtain2 * 0.85 +
        tint3 * curtain3 * 0.72
    ) * rays * verticalEnv * auroraVis;

    vec3 stars = computeStarfield(dir, 1.02 * starVis, 0.04, true);

    vec3 sky = baseSky + aurora + stars;
    sky = applyOvercastRain(sky, dir, overcast, thunder, dayW, twiW, true);
    vec3 cel = renderSunMoon(dir, sunDir, moonDir, nightW, twiW, horizonClip, weatherDim, vec3(0.32, 0.86, 0.82), 0.50, 1.0);
    return sky + cel;
}

// =========================================================================
// 5. Starfall: Млечный Путь, яркие мерцающие звёзды и падающие метеоры
// =========================================================================
vec3 computeMeteors(vec3 dir, float visibility) {
    if (visibility <= 0.01 || dir.y < 0.05) {
        return vec3(0.0);
    }
    vec3 meteorSum = vec3(0.0);
    for (int i = 0; i < 3; i++) {
        float fi = float(i);
        float cycle = 5.5 + fi * 2.3;
        float tSlot = u_Time / cycle + fi * 0.37;
        float seed = floor(tSlot);
        float localT = fract(tSlot);

        // Метеор летит в первые 22% цикла, остальное время пауза
        if (localT > 0.22) {
            continue;
        }
        float prog = localT / 0.22;

        float azStart = hash11(seed * 17.3 + fi * 3.1) * 6.2831853;
        float elStart = 0.26 + hash11(seed * 31.7 + fi * 5.7) * 0.48;
        vec3 startDir = normalize(vec3(cos(azStart) * cos(elStart), sin(elStart), sin(azStart) * cos(elStart)));

        vec3 tang = normalize(cross(startDir, vec3(0.0, 1.0, 0.0)));
        vec3 downSlope = normalize(cross(tang, startDir));
        float angleShift = (hash11(seed * 43.1 + fi) - 0.5) * 0.85;
        vec3 motionDir = normalize(tang * cos(angleShift) - downSlope * (0.45 + 0.35 * sin(angleShift)));

        vec3 headPos = normalize(startDir + motionDir * (prog * 0.42));
        vec3 toFrag = dir - headPos;
        float along = dot(toFrag, motionDir);
        float perp = length(toFrag - motionDir * along);

        // Светящийся хвост тянется позади headPos (along <= 0)
        float tailLen = 0.085;
        float inTail = smoothstep(-tailLen, 0.0, along) * (1.0 - smoothstep(0.0, 0.004, along));
        float tailFade = clamp(1.0 + along / tailLen, 0.0, 1.0);
        float coreLine = exp(-perp * 780.0) * inTail * pow(tailFade, 1.8);
        float headGlow = exp(-length(toFrag) * 320.0);

        float lifeAlpha = sin(prog * 3.14159265);
        vec3 mCol = mix(vec3(0.55, 0.80, 1.0), vec3(1.0, 0.96, 0.88), tailFade);
        meteorSum += mCol * (coreLine * 1.45 + headGlow * 1.15) * lifeAlpha;
    }
    return meteorSum * visibility;
}

vec3 renderStarfall(vec3 dir, vec3 sunDir, vec3 moonDir, float dayW, float nightW, float twiW,
                    float overcast, float thunder, float weatherDim, float horizonClip) {
    float up = clamp(dir.y, 0.0, 1.0);
    float horizonPow = pow(1.0 - up, 3.0);
    float down = clamp(-dir.y, 0.0, 1.0);

    vec3 nightBase = mix(vec3(0.014, 0.022, 0.068), vec3(0.045, 0.072, 0.165), horizonPow);
    vec3 dayBase = mix(vec3(0.038, 0.060, 0.145), vec3(0.105, 0.145, 0.275), horizonPow);
    vec3 baseSky = mix(nightBase, dayBase, dayW);
    baseSky = mix(baseSky, baseSky * 0.60, smoothstep(0.0, 0.65, down));

    float skyFade = smoothstep(-0.04, 0.22, dir.y);
    float cosmicVis = mix(1.0, 0.72, dayW) * weatherDim;
    float starVis = mix(1.0, 0.62, dayW) * weatherDim;

    // Полоса Млечного Пути с пылевым разломом
    vec3 galNormal = normalize(vec3(0.42, 0.68, -0.60));
    vec3 galU = normalize(cross(vec3(0.0, 1.0, 0.0), galNormal));
    vec3 galV = cross(galNormal, galU);
    float lat = dot(dir, galNormal);
    float diskEnv = exp(-lat * lat * 10.0);
    float coreAlign = smoothstep(-0.25, 1.0, dot(dir, normalize(galU * 0.85 + galV * 0.28)));
    float coreBulge = exp(-lat * lat * 30.0) * (0.28 + 0.90 * pow(coreAlign, 1.6));

    float cloudBase = fbm4(dir * 3.8 + vec3(u_Time * 0.003));
    float cloudFine = fbm4(dir * 7.2 + vec3(cloudBase * 1.3));
    float dustFbm = fbm4(dir * 6.5 + vec3(cloudBase * 1.8, cloudFine * 0.8, 0.0));
    float dustLane = smoothstep(0.42, 0.72, dustFbm) * exp(-lat * lat * 82.0);
    float trans = 1.0 - dustLane * 0.85;

    vec3 milkyWay = (
        vec3(0.32, 0.45, 0.86) * diskEnv * (0.42 + 0.78 * smoothstep(0.32, 0.78, cloudBase)) +
        vec3(0.92, 0.78, 0.62) * coreBulge * (0.55 + 0.65 * smoothstep(0.36, 0.82, cloudFine))
    ) * trans * skyFade * cosmicVis;

    vec3 stars = computeStarfield(dir, 1.15 * starVis, 0.12 + diskEnv * 0.12, true) * (0.40 + 0.60 * trans);
    stars += starLayer(dir, 175.0, 0.68 - diskEnv * 0.22, 0.10, 0.10, 0.95, true) * diskEnv * starVis * trans * 0.80;

    vec3 meteors = computeMeteors(dir, starVis);

    vec3 sky = baseSky + milkyWay + stars + meteors;
    sky = applyOvercastRain(sky, dir, overcast, thunder, dayW, twiW, true);
    vec3 cel = renderSunMoon(dir, sunDir, moonDir, nightW, twiW, horizonClip, weatherDim, vec3(0.62, 0.76, 1.0), 0.48, 1.0);
    return sky + cel;
}

void main() {
    vec4 viewPos = u_InvProj * vec4(v_Ndc, 1.0, 1.0);
    vec3 viewRay = normalize(viewPos.xyz / viewPos.w);
    vec3 dir = normalize(u_InvViewRot * viewRay);

    vec3 sunDir = normalize(u_SunDir);
    vec3 moonDir = normalize(u_MoonDir);
    float sunElev = sunDir.y;
    float dayW = smoothstep(0.05, 0.42, sunElev);
    float nightW = smoothstep(-0.07, -0.36, sunElev);
    float twiW = clamp(1.0 - dayW - nightW, 0.0, 1.0);
    float mornW = twiW * smoothstep(-0.18, 0.18, sunDir.x);
    float eveW = twiW * smoothstep(0.18, -0.18, sunDir.x);

    float overcast = clamp(u_Rain, 0.0, 1.0);
    float thunder = clamp(u_Thunder, 0.0, 1.0);
    float weatherDim = 1.0 - overcast * 0.92;
    float horizonClip = smoothstep(-0.04, 0.04, dir.y);

    vec3 finalColor;
    if (u_SkyIndex == 1) {
        finalColor = renderAlpineClear(dir, sunDir, moonDir, dayW, nightW, twiW, mornW, eveW, overcast, thunder, weatherDim, horizonClip);
    } else if (u_SkyIndex == 2) {
        finalColor = renderCrimsonTwilight(dir, sunDir, moonDir, dayW, nightW, twiW, mornW, eveW, overcast, thunder, weatherDim, horizonClip);
    } else if (u_SkyIndex == 3) {
        finalColor = renderNebula(dir, sunDir, moonDir, dayW, nightW, twiW, overcast, thunder, weatherDim, horizonClip);
    } else if (u_SkyIndex == 4) {
        finalColor = renderAurora(dir, sunDir, moonDir, dayW, nightW, twiW, overcast, thunder, weatherDim, horizonClip);
    } else if (u_SkyIndex == 5) {
        finalColor = renderStarfall(dir, sunDir, moonDir, dayW, nightW, twiW, overcast, thunder, weatherDim, horizonClip);
    } else {
        finalColor = renderGoldenSunset(dir, sunDir, moonDir, dayW, nightW, twiW, mornW, eveW, overcast, thunder, weatherDim, horizonClip);
    }

    finalColor = finalColor / (vec3(1.0) + max(finalColor - vec3(0.88), vec3(0.0)) * 0.45);
    fragColor = vec4(clamp(finalColor, 0.0, 1.0), 1.0);
}
