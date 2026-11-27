package me.itzmr.nebulavisuals.render.visuals;

import me.itzmr.nebulavisuals.config.ClientSettings;
import me.itzmr.nebulavisuals.module.ModuleManager;
import me.itzmr.nebulavisuals.module.visuals.TargetEspModule;
import me.itzmr.nebulavisuals.render.engine2d.util.ColorUtil;
import me.itzmr.nebulavisuals.render.engine3d.BlendMode;
import me.itzmr.nebulavisuals.render.engine3d.Camera3D;
import me.itzmr.nebulavisuals.render.engine3d.RenderBatch3D;
import me.itzmr.nebulavisuals.render.engine3d.SphereBatch3D;
import me.itzmr.nebulavisuals.render.hud.TargetHudRenderer;
import me.itzmr.nebulavisuals.util.EntityVisibilityUtil;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Vec3d;

import java.util.UUID;

/**
 * Высокопроизводительный 3D-рендерер модуля {@link TargetEspModule}
 * с режимами Orbs, Ring, Spirals, Halo и Frame без аллокаций в кадре.
 */
public final class TargetEspRenderer {
    private static final float TWO_PI = (float) (Math.PI * 2.0);
    private static final float PI = (float) Math.PI;
    private static final int ORB_COUNT = 4;
    private static final int ORB_TRAIL_STEPS = 8;
    private static final int SPIRAL_POINTS = 48;

    private static final double[] SPIRAL_XS = new double[SPIRAL_POINTS];
    private static final double[] SPIRAL_YS = new double[SPIRAL_POINTS];
    private static final double[] SPIRAL_ZS = new double[SPIRAL_POINTS];
    private static final int[] SPIRAL_COLORS = new int[SPIRAL_POINTS];
    private static final float[] SPIRAL_WIDTHS = new float[SPIRAL_POINTS];

    private static long lastTimeNs = 0L;
    private static float animTime = 0.0f;
    private static float fadeAlpha = 0.0f;
    private static float hurtAnim = 0.0f;

    private static double cachedX = 0.0;
    private static double cachedY = 0.0;
    private static double cachedZ = 0.0;
    private static float cachedWidth = 0.6f;
    private static float cachedHeight = 1.8f;
    private static UUID lastTargetUuid = null;

    private TargetEspRenderer() {}

    public static void onRender3D(WorldRenderContext context, SphereBatch3D spheres, RenderBatch3D batch3D) {
        MinecraftClient client = MinecraftClient.getInstance();
        TargetEspModule module = ModuleManager.getTargetEspModule();
        if (client == null || client.world == null || client.player == null) {
            fadeAlpha = 0.0f;
            hurtAnim = 0.0f;
            lastTimeNs = 0L;
            return;
        }

        long now = System.nanoTime();
        float dt = lastTimeNs == 0L ? 0.016f : Math.clamp((now - lastTimeNs) * 1e-9f, 0.0f, 0.05f);
        lastTimeNs = now;

        boolean enabled = module != null && module.isEnabled();
        PlayerEntity target = enabled ? TargetHudRenderer.resolveTarget(client, module.onlyInCombat.getValue()) : null;
        if (target != null && !EntityVisibilityUtil.canRenderVisualsOn(target)) {
            target = null;
        }
        if (target == null && lastTargetUuid != null) {
            PlayerEntity prev = client.world.getPlayerByUuid(lastTargetUuid);
            if (prev != null && !EntityVisibilityUtil.canRenderVisualsOn(prev)) {
                fadeAlpha = 0.0f;
                hurtAnim = 0.0f;
                lastTargetUuid = null;
                return;
            }
        }

        if (target != null) {
            lastTargetUuid = target.getUuid();
            Vec3d pos = target.getLerpedPos(Camera3D.getTickProgress());
            cachedX = pos.x;
            cachedY = pos.y;
            cachedZ = pos.z;
            cachedWidth = target.getWidth();
            cachedHeight = target.getHeight();
            fadeAlpha += (1.0f - fadeAlpha) * Math.min(1.0f, dt * 11.0f);

            float targetHurt = target.hurtTime > 0
                    ? Math.clamp(target.hurtTime / (float) Math.max(1, target.maxHurtTime), 0.0f, 1.0f)
                    : 0.0f;
            float hurtRate = targetHurt > hurtAnim ? 24.0f : 10.0f;
            hurtAnim += (targetHurt - hurtAnim) * Math.min(1.0f, dt * hurtRate);
        } else {
            fadeAlpha += (0.0f - fadeAlpha) * Math.min(1.0f, dt * 9.0f);
            hurtAnim += (0.0f - hurtAnim) * Math.min(1.0f, dt * 10.0f);
        }

        if (fadeAlpha <= 0.005f || cachedHeight <= 0.0f || module == null) {
            if (fadeAlpha <= 0.005f) {
                lastTargetUuid = null;
            }
            return;
        }

        float speed = module.speed.getValue().floatValue();
        float size = module.size.getValue().floatValue();
        animTime += dt * speed;

        float eased = 1.0f - (float) Math.pow(1.0f - fadeAlpha, 3.0);
        float scaleAnim = 0.65f + 0.35f * eased;

        int accent = ClientSettings.getAccentColor();
        int accentBright = ColorUtil.lerp(accent, 0xFFFFFFFF, 0.38f);
        int accentSecondary = ClientSettings.getAccentHoverColor();

        switch (module.mode.getValue()) {
            case "Ring" -> renderRingMode(batch3D, scaleAnim, size, accent, accentBright);
            case "Spirals" -> renderSpiralsMode(batch3D, scaleAnim, size, accent, accentBright, accentSecondary);
            case "Halo" -> renderHaloMode(batch3D, scaleAnim, size, accent, accentBright, accentSecondary);
            case "Frame" -> renderFrameMode(batch3D, scaleAnim, size, accent, accentBright);
            case "Satellites" -> renderSatellitesMode(spheres, batch3D, scaleAnim, size, accent, accentBright, accentSecondary);
            case "Gyroscope" -> renderGyroscopeMode(batch3D, scaleAnim, size, accent, accentBright, accentSecondary);
            case "Shockwave" -> renderShockwaveMode(batch3D, scaleAnim, size, accent, accentBright, accentSecondary);
            case "Phantom Box" -> renderPhantomBoxMode(spheres, batch3D, scaleAnim, size, accent, accentBright, accentSecondary);
            default -> renderOrbsMode(spheres, scaleAnim, size, accent, accentBright, accentSecondary);
        }
    }

    private static void renderOrbsMode(SphereBatch3D spheres, float scaleAnim, float size,
                                       int accent, int accentBright, int accentSecondary) {
        float orbitRadius = Math.max(0.45f, cachedWidth * 0.88f) * size * scaleAnim;
        double baseY = cachedY + cachedHeight * 0.52;
        double ampY = cachedHeight * 0.36;

        float baseAngle = animTime * 2.25f;
        float baseWave = animTime * 2.8f;

        for (int i = 0; i < ORB_COUNT; i++) {
            float phaseOffset = i * (TWO_PI / ORB_COUNT);
            float waveOffset = i * 1.5707964f;

            for (int t = 0; t < ORB_TRAIL_STEPS; t++) {
                float u = 1.0f - (t / (float) ORB_TRAIL_STEPS);
                float lag = t * 0.055f;

                float angle = baseAngle + phaseOffset - lag * 2.25f;
                double ox = cachedX + Math.cos(angle) * orbitRadius;
                double oz = cachedZ + Math.sin(angle) * orbitRadius;
                double oy = baseY + Math.sin(baseWave + waveOffset - lag * 2.8f) * ampY;

                float radius;
                float alpha;
                float glow;
                int orbColor;

                if (t == 0) {
                    radius = 0.068f * size * scaleAnim;
                    alpha = fadeAlpha * 0.95f;
                    glow = 1.0f;
                    orbColor = ColorUtil.lerp(accent, accentBright, 0.45f);
                } else {
                    radius = 0.058f * size * scaleAnim * (0.28f + 0.72f * u);
                    alpha = fadeAlpha * (u * u) * 0.55f;
                    glow = 0.9f;
                    orbColor = ColorUtil.lerp(accentSecondary, accentBright, u * 0.65f);
                }

                spheres.drawSphere(
                        ox, oy, oz,
                        radius,
                        ColorUtil.withAlpha(orbColor, alpha),
                        glow,
                        BlendMode.ADDITIVE
                );
            }
        }
    }

    private static void renderRingMode(RenderBatch3D batch3D, float scaleAnim, float size,
                                       int accent, int accentBright) {
        double scanHeight = Math.max(0.35, cachedHeight - 0.16);
        float scanPhase = animTime * 2.5f;
        double scan = 0.5 + 0.5 * Math.sin(scanPhase);
        double ringY = cachedY + 0.08 + scan * scanHeight;

        float pulse = 1.0f + 0.05f * (float) Math.sin(animTime * 4.5f);
        float radius = Math.max(0.44f, cachedWidth * 0.84f) * size * scaleAnim * pulse;

        // Узкий вертикальный градиентный шлейф (не более 0.15 - 0.22 блока), тянущийся за направлением скана
        float maxGlowHeight = Math.clamp(0.16f * size, 0.14f, 0.22f) * scaleAnim;
        float glowHeight = -(float) Math.cos(scanPhase) * maxGlowHeight;

        if (Math.abs(glowHeight) > 0.01f) {
            batch3D.drawVerticalGlowRing(
                    cachedX, ringY, cachedZ,
                    radius,
                    glowHeight,
                    ColorUtil.withAlpha(accent, fadeAlpha * 0.55f),
                    ColorUtil.withAlpha(accent, 0.0f),
                    64,
                    BlendMode.ADDITIVE
            );
        }

        // Один чёткий тонкий горизонтальный контур без дублирующего кольца
        batch3D.drawCircleOutline(
                cachedX, ringY, cachedZ,
                radius,
                ColorUtil.withAlpha(accentBright, fadeAlpha * 0.95f),
                64,
                2.0f,
                BlendMode.ADDITIVE
        );
    }

    private static void renderSpiralsMode(RenderBatch3D batch3D, float scaleAnim, float size,
                                          int accent, int accentBright, int accentSecondary) {
        float radius = Math.max(0.45f, cachedWidth * 0.86f) * size * scaleAnim;
        double minY = cachedY + 0.10;
        double ampY = Math.max(0.30, cachedHeight - 0.22);
        float headPhase = animTime * 2.8f;

        for (int h = 0; h < 2; h++) {
            float phaseShift = h * PI;
            for (int i = 0; i < SPIRAL_POINTS; i++) {
                float u = i / (float) (SPIRAL_POINTS - 1); // 0 = хвост, 1 = голова ленты
                float tau = headPhase - (1.0f - u) * 3.2f;
                float angle = tau + phaseShift;

                SPIRAL_XS[i] = cachedX + Math.cos(angle) * radius;
                SPIRAL_ZS[i] = cachedZ + Math.sin(angle) * radius;
                SPIRAL_YS[i] = minY + (0.5 + 0.5 * Math.sin(tau * 0.85f + phaseShift)) * ampY;

                float tailFade = u * u;
                int baseColor = ColorUtil.lerp(accentSecondary, u > 0.8f ? accentBright : accent, u);
                SPIRAL_COLORS[i] = ColorUtil.withAlpha(baseColor, fadeAlpha * tailFade * 0.92f);
                SPIRAL_WIDTHS[i] = (0.008f + 0.052f * u) * size * scaleAnim;
            }

            batch3D.drawTrail(SPIRAL_XS, SPIRAL_YS, SPIRAL_ZS, SPIRAL_COLORS, SPIRAL_WIDTHS, SPIRAL_POINTS, BlendMode.ADDITIVE);
        }
    }

    private static void renderHaloMode(RenderBatch3D batch3D, float scaleAnim, float size,
                                       int accent, int accentBright, int accentSecondary) {
        // Размещаем ауру строго под ногами цели (tickDelta-интерполированный Y + 0.04 без перекрытия корпуса/головы)
        double haloY = cachedY + 0.04 + 0.015 * Math.sin(animTime * 2.6f);
        float pulse = 1.0f + 0.07f * (float) Math.sin(animTime * 3.0f);
        float innerRadius = Math.max(0.42f, cachedWidth * 0.78f) * size * scaleAnim * pulse;

        // Мягкое наземное свечение-подложка и чёткий внутренний контур вокруг ног цели
        batch3D.drawHaloRing(
                cachedX, haloY - 0.004, cachedZ,
                innerRadius,
                0.14f * size,
                ColorUtil.withAlpha(accent, fadeAlpha * 0.42f),
                ColorUtil.withAlpha(accent, 0.0f),
                56,
                BlendMode.ADDITIVE
        );
        batch3D.drawRing(
                cachedX, haloY, cachedZ,
                Math.max(0.05f, innerRadius - 0.04f * size),
                innerRadius,
                ColorUtil.withAlpha(accent, 0.0f),
                ColorUtil.withAlpha(accentBright, fadeAlpha * 0.85f),
                56,
                BlendMode.ADDITIVE
        );
        batch3D.drawCircleOutline(
                cachedX, haloY + 0.002, cachedZ,
                innerRadius,
                ColorUtil.withAlpha(accentBright, fadeAlpha * 0.95f),
                56,
                1.8f,
                BlendMode.ADDITIVE
        );

        // Внешняя вращающаяся корона из 6 сегментов у земли
        int arcCount = 6;
        float step = TWO_PI / arcCount;
        float sweep = step * 0.56f;
        float rot = animTime * 1.45f;
        float outerRadius = innerRadius * 1.18f;
        int arcBandInner = ColorUtil.withAlpha(accentSecondary, 0.0f);
        int arcBandOuter = ColorUtil.withAlpha(accent, fadeAlpha * 0.68f);
        int arcLineColor = ColorUtil.withAlpha(accentBright, fadeAlpha * 0.9f);

        for (int i = 0; i < arcCount; i++) {
            float start = rot + i * step;
            batch3D.drawArcRing(
                    cachedX, haloY + 0.006, cachedZ,
                    Math.max(0.05f, outerRadius - 0.035f * size),
                    outerRadius,
                    start,
                    sweep,
                    arcBandInner,
                    arcBandOuter,
                    10,
                    BlendMode.ADDITIVE
            );
            batch3D.drawArcOutline(
                    cachedX, haloY + 0.008, cachedZ,
                    outerRadius,
                    start,
                    sweep,
                    arcLineColor,
                    10,
                    1.6f,
                    BlendMode.ADDITIVE
            );
        }
    }

    private static void renderFrameMode(RenderBatch3D batch3D, float scaleAnim, float size,
                                        int accent, int accentBright) {
        float compressXZ = 1.0f - hurtAnim * 0.16f;
        double compressY = hurtAnim * 0.08 * cachedHeight;

        double halfW = Math.max(0.32f, cachedWidth * 0.62f) * size * scaleAnim * compressXZ;
        double minX = cachedX - halfW;
        double maxX = cachedX + halfW;
        double minZ = cachedZ - halfW;
        double maxZ = cachedZ + halfW;
        double minY = cachedY + compressY;
        double maxY = cachedY + cachedHeight * (0.85 + 0.15 * scaleAnim) - compressY;

        double armXZ = halfW * 0.36;
        double armY = Math.min(0.28, (maxY - minY) * 0.22);

        int baseColor = ColorUtil.lerp(accent, accentBright, 0.25f + 0.75f * hurtAnim);
        int lineColor = ColorUtil.withAlpha(baseColor, fadeAlpha * 0.95f);
        float lineWidth = 2.0f + hurtAnim * 0.8f;

        drawCornerBracket(batch3D, minX, minY, minZ, +armXZ, +armY, +armXZ, lineColor, lineWidth);
        drawCornerBracket(batch3D, maxX, minY, minZ, -armXZ, +armY, +armXZ, lineColor, lineWidth);
        drawCornerBracket(batch3D, minX, minY, maxZ, +armXZ, +armY, -armXZ, lineColor, lineWidth);
        drawCornerBracket(batch3D, maxX, minY, maxZ, -armXZ, +armY, -armXZ, lineColor, lineWidth);

        drawCornerBracket(batch3D, minX, maxY, minZ, +armXZ, -armY, +armXZ, lineColor, lineWidth);
        drawCornerBracket(batch3D, maxX, maxY, minZ, -armXZ, -armY, +armXZ, lineColor, lineWidth);
        drawCornerBracket(batch3D, minX, maxY, maxZ, +armXZ, -armY, -armXZ, lineColor, lineWidth);
        drawCornerBracket(batch3D, maxX, maxY, maxZ, -armXZ, -armY, -armXZ, lineColor, lineWidth);
    }

    private static void drawCornerBracket(RenderBatch3D batch3D,
                                          double x, double y, double z,
                                          double dx, double dy, double dz,
                                          int argb, float lineWidth) {
        batch3D.drawLine(x, y, z, x + dx, y, z, argb, argb, lineWidth, BlendMode.ADDITIVE);
        batch3D.drawLine(x, y, z, x, y + dy, z, argb, argb, lineWidth, BlendMode.ADDITIVE);
        batch3D.drawLine(x, y, z, x, y, z + dz, argb, argb, lineWidth, BlendMode.ADDITIVE);
    }

    private static void renderGyroscopeMode(RenderBatch3D batch3D, float scaleAnim, float size,
                                            int accent, int accentBright, int accentSecondary) {
        double centerY = cachedY + cachedHeight * 0.54;
        float baseR = Math.max(0.48f, cachedWidth * 0.92f) * size * scaleAnim;
        int ringCount = 3;
        int segments = 56;

        for (int r = 0; r < ringCount; r++) {
            float radius = baseR * (0.94f + r * 0.08f);
            float rotX = animTime * (r == 0 ? 1.55f : (r == 1 ? -1.15f : 0.85f)) + r * 1.05f;
            float rotY = animTime * (r == 1 ? 1.75f : -1.25f) + r * 2.1f;
            float rotZ = animTime * (r == 2 ? 1.45f : 0.65f) + r * 0.7f;

            float cx = (float) Math.cos(rotX), sx = (float) Math.sin(rotX);
            float cy = (float) Math.cos(rotY), sy = (float) Math.sin(rotY);
            float cz = (float) Math.cos(rotZ), sz = (float) Math.sin(rotZ);

            int ringTint = (r == 0) ? accentBright : (r == 1 ? accent : accentSecondary);
            float spinPhase = animTime * 3.0f + r * 2.1f;

            double prevX = 0, prevY = 0, prevZ = 0;
            int prevGlow = 0, prevCore = 0;

            for (int i = 0; i <= segments; i++) {
                float theta = (i / (float) segments) * TWO_PI;
                float px = (float) Math.cos(theta) * radius;
                float py = 0.0f;
                float pz = (float) Math.sin(theta) * radius;

                // Rotate X
                float y1 = py * cx - pz * sx;
                float z1 = py * sx + pz * cx;
                // Rotate Y
                float x2 = px * cy + z1 * sy;
                float z2 = -px * sy + z1 * cy;
                // Rotate Z
                float x3 = x2 * cz - y1 * sz;
                float y3 = x2 * sz + y1 * cz;

                double wx = cachedX + x3;
                double wy = centerY + y3;
                double wz = cachedZ + z2;

                float wave = 0.35f + 0.65f * (0.5f + 0.5f * (float) Math.sin(theta * 2.0f - spinPhase));
                int glowCol = ColorUtil.withAlpha(ringTint, fadeAlpha * wave * 0.42f);
                int coreCol = ColorUtil.withAlpha(ColorUtil.lerp(ringTint, 0xFFFFFFFF, wave * 0.55f), fadeAlpha * wave * 0.96f);

                if (i > 0) {
                    batch3D.drawLine(prevX, prevY, prevZ, wx, wy, wz, prevGlow, glowCol, 4.4f, BlendMode.ADDITIVE);
                    batch3D.drawLine(prevX, prevY, prevZ, wx, wy, wz, prevCore, coreCol, 1.9f, BlendMode.ADDITIVE);
                }
                prevX = wx;
                prevY = wy;
                prevZ = wz;
                prevGlow = glowCol;
                prevCore = coreCol;
            }
        }
    }

    private static void renderShockwaveMode(RenderBatch3D batch3D, float scaleAnim, float size,
                                            int accent, int accentBright, int accentSecondary) {
        int waveCount = 3;
        float baseRadius = Math.max(0.42f, cachedWidth * 0.78f) * size * scaleAnim;
        float cycleSpeed = 0.58f;

        for (int i = 0; i < waveCount; i++) {
            float raw = (animTime * cycleSpeed + i / (float) waveCount) % 1.0f;
            float ease = 1.0f - (float) Math.pow(1.0f - raw, 1.8);
            float fade = (raw < 0.14f)
                    ? (raw / 0.14f)
                    : (float) Math.pow(1.0f - (raw - 0.14f) / 0.86f, 1.45);
            fade = Math.clamp(fade, 0.0f, 1.0f);

            double waveY = cachedY + 0.08 + raw * (cachedHeight * 0.94);
            float radius = baseRadius * (0.72f + ease * 0.68f);
            int ringColor = ColorUtil.lerp(accent, i % 2 == 0 ? accentBright : accentSecondary, ease * 0.55f);

            batch3D.drawVerticalGlowRing(
                    cachedX, waveY, cachedZ,
                    radius,
                    -0.18f * size * scaleAnim,
                    ColorUtil.withAlpha(ringColor, fadeAlpha * fade * 0.48f),
                    ColorUtil.withAlpha(ringColor, 0.0f),
                    56,
                    BlendMode.ADDITIVE
            );
            batch3D.drawHaloRing(
                    cachedX, waveY, cachedZ,
                    radius,
                    0.12f * size * scaleAnim,
                    ColorUtil.withAlpha(ringColor, fadeAlpha * fade * 0.45f),
                    ColorUtil.withAlpha(ringColor, 0.0f),
                    56,
                    BlendMode.ADDITIVE
            );
            batch3D.drawCircleOutline(
                    cachedX, waveY, cachedZ,
                    radius,
                    ColorUtil.withAlpha(ColorUtil.lerp(ringColor, 0xFFFFFFFF, 0.45f), fadeAlpha * fade * 0.95f),
                    56,
                    2.2f * (0.65f + 0.35f * fade),
                    BlendMode.ADDITIVE
            );
        }
    }

    private static void renderPhantomBoxMode(SphereBatch3D spheres, RenderBatch3D batch3D,
                                             float scaleAnim, float size,
                                             int accent, int accentBright, int accentSecondary) {
        float breath = 0.045f * (float) Math.sin(animTime * 3.4f);
        float pulseScale = 1.0f + breath - hurtAnim * 0.20f;
        double hurtY = hurtAnim * 0.10 * cachedHeight;

        double halfW = Math.max(0.35f, cachedWidth * 0.68f) * size * scaleAnim * pulseScale;
        double minX = cachedX - halfW;
        double maxX = cachedX + halfW;
        double minZ = cachedZ - halfW;
        double maxZ = cachedZ + halfW;
        double minY = cachedY + hurtY * 0.6;
        double maxY = cachedY + cachedHeight * (0.86 + 0.14 * scaleAnim) + (breath - hurtAnim * 0.14) * cachedHeight;

        double armXZ = halfW * (0.34 + hurtAnim * 0.08);
        double armY = Math.min(0.32, (maxY - minY) * (0.21 + hurtAnim * 0.05));

        int mainCol = ColorUtil.lerp(accent, accentBright, 0.30f + 0.70f * hurtAnim);
        int glowCol = ColorUtil.withAlpha(accentSecondary, fadeAlpha * (0.34f + 0.25f * hurtAnim));
        int coreCol = ColorUtil.withAlpha(mainCol, fadeAlpha * 0.96f);
        float glowW = 4.8f + hurtAnim * 1.4f;
        float coreW = 2.0f + hurtAnim * 0.9f;

        double[][] corners = {
                {minX, minY, minZ, +1, +1, +1},
                {maxX, minY, minZ, -1, +1, +1},
                {minX, minY, maxZ, +1, +1, -1},
                {maxX, minY, maxZ, -1, +1, -1},
                {minX, maxY, minZ, +1, -1, +1},
                {maxX, maxY, minZ, -1, -1, +1},
                {minX, maxY, maxZ, +1, -1, -1},
                {maxX, maxY, maxZ, -1, -1, -1}
        };

        for (double[] c : corners) {
            double x = c[0], y = c[1], z = c[2];
            double dx = c[3] * armXZ, dy = c[4] * armY, dz = c[5] * armXZ;
            drawCornerBracket(batch3D, x, y, z, dx, dy, dz, glowCol, glowW);
            drawCornerBracket(batch3D, x, y, z, dx, dy, dz, coreCol, coreW);
            spheres.drawSphere(x, y, z, (0.022f + 0.012f * hurtAnim) * size * scaleAnim,
                    ColorUtil.withAlpha(accentBright, fadeAlpha * 0.85f), 1.0f, BlendMode.ADDITIVE);
        }
    }

    private static void renderSatellitesMode(SphereBatch3D spheres, RenderBatch3D batch3D,
                                             float scaleAnim, float size,
                                             int accent, int accentBright, int accentSecondary) {
        int count = 4;
        float orbitR = Math.max(0.50f, cachedWidth * 0.95f) * size * scaleAnim;
        double centerY = cachedY + cachedHeight * 0.54;
        float speedBase = animTime * 2.65f;

        for (int s = 0; s < count; s++) {
            float yawOffset = s * (PI * 0.5f) + animTime * 0.45f;
            float tilt = (s % 2 == 0 ? 0.52f : -0.52f) + (s >= 2 ? 0.24f : -0.18f);
            float cosTilt = (float) Math.cos(tilt);
            float sinTilt = (float) Math.sin(tilt);
            float cosYaw = (float) Math.cos(yawOffset);
            float sinYaw = (float) Math.sin(yawOffset);
            float dir = (s % 2 == 0) ? 1.0f : -1.0f;

            for (int i = 0; i < SPIRAL_POINTS; i++) {
                float u = i / (float) (SPIRAL_POINTS - 1);
                float theta = (speedBase * dir + s * 1.3f) - (1.0f - u) * 2.5f * dir;
                float lx = (float) Math.cos(theta) * orbitR;
                float lz = (float) Math.sin(theta) * orbitR;
                // Наклон по локальному X, затем поворот вокруг Y
                float ty = lz * sinTilt;
                float tz = lz * cosTilt;
                double wx = cachedX + (lx * cosYaw - tz * sinYaw);
                double wz = cachedZ + (lx * sinYaw + tz * cosYaw);
                double wy = centerY + ty;

                SPIRAL_XS[i] = wx;
                SPIRAL_YS[i] = wy;
                SPIRAL_ZS[i] = wz;
                int col = ColorUtil.lerp(accentSecondary, u > 0.78f ? accentBright : accent, u);
                SPIRAL_COLORS[i] = ColorUtil.withAlpha(col, fadeAlpha * (u * u) * 0.88f);
                SPIRAL_WIDTHS[i] = (0.006f + 0.036f * u) * size * scaleAnim;
            }

            batch3D.drawTrail(SPIRAL_XS, SPIRAL_YS, SPIRAL_ZS, SPIRAL_COLORS, SPIRAL_WIDTHS, SPIRAL_POINTS, BlendMode.ADDITIVE);

            double hx = SPIRAL_XS[SPIRAL_POINTS - 1];
            double hy = SPIRAL_YS[SPIRAL_POINTS - 1];
            double hz = SPIRAL_ZS[SPIRAL_POINTS - 1];
            spheres.drawSphere(hx, hy, hz, 0.056f * size * scaleAnim, ColorUtil.withAlpha(accentBright, fadeAlpha * 0.96f), 1.0f, BlendMode.ADDITIVE);
        }
    }
}
