package me.itzmr.nebulavisuals.render.visuals;

import me.itzmr.nebulavisuals.config.ClientSettings;
import me.itzmr.nebulavisuals.module.ModuleManager;
import me.itzmr.nebulavisuals.module.visuals.WorldParticleModule;
import me.itzmr.nebulavisuals.render.engine2d.util.ColorUtil;
import me.itzmr.nebulavisuals.render.engine3d.BlendMode;
import me.itzmr.nebulavisuals.render.engine3d.Camera3D;
import me.itzmr.nebulavisuals.render.engine3d.RenderBatch3D;
import me.itzmr.nebulavisuals.render.engine3d.SphereBatch3D;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.MathHelper;
import org.joml.Vector3f;

import java.awt.Color;
import java.util.Random;

/**
 * 3D-рендерер модуля {@link WorldParticleModule}:
 * поддерживает 5 атмосферных стилей ({@code Fireflies}, {@code Snowflakes}, {@code Stars},
 * {@code Sparks}, {@code Petals}) в радиусе до {@code 60} блоков от игрока с режимами {@code Accent} и {@code Rainbow}.
 */
public final class WorldParticleRenderer {
    private static final int MAX_PARTICLES = 1500;
    private static final double MAX_RADIUS = 60.0;
    private static final double SPAWN_MAX_RADIUS = 58.5;
    private static final double MAX_RADIUS_SQ = MAX_RADIUS * MAX_RADIUS;

    private static final boolean[] ACTIVE = new boolean[MAX_PARTICLES];
    private static final double[] PX = new double[MAX_PARTICLES];
    private static final double[] PY = new double[MAX_PARTICLES];
    private static final double[] PZ = new double[MAX_PARTICLES];
    private static final double[] PREV_X = new double[MAX_PARTICLES];
    private static final double[] PREV_Y = new double[MAX_PARTICLES];
    private static final double[] PREV_Z = new double[MAX_PARTICLES];
    private static final double[] VX = new double[MAX_PARTICLES];
    private static final double[] VY = new double[MAX_PARTICLES];
    private static final double[] VZ = new double[MAX_PARTICLES];
    private static final float[] AGE = new float[MAX_PARTICLES];
    private static final float[] MAX_AGE = new float[MAX_PARTICLES];
    private static final float[] PHASE = new float[MAX_PARTICLES];
    private static final float[] SCALE = new float[MAX_PARTICLES];
    private static final float[] SPIN = new float[MAX_PARTICLES];
    private static final int[] COLOR_INDEX = new int[MAX_PARTICLES];

    private static final Vector3f CAM_RIGHT = new Vector3f();
    private static final Vector3f CAM_UP = new Vector3f();
    private static final Random RANDOM = new Random();

    private static ClientWorld lastWorld = null;
    private static String lastType = "";

    private WorldParticleRenderer() {}

    public static void onClientTick(MinecraftClient client) {
        if (client == null || client.world == null || client.player == null) {
            clearPool();
            lastWorld = null;
            return;
        }
        if (client.world != lastWorld) {
            clearPool();
            lastWorld = client.world;
        }

        WorldParticleModule module = ModuleManager.getWorldParticleModule();
        if (module == null || !module.isEnabled()) {
            clearPool();
            return;
        }

        String type = module.particleType.getValue();
        if (!type.equals(lastType)) {
            clearPool();
            lastType = type;
        }

        int targetAmount = MathHelper.clamp((int) Math.round(module.amount.getValue()), 50, MAX_PARTICLES);
        double playerX = client.player.getX();
        double playerY = client.player.getY();
        double playerZ = client.player.getZ();

        final float dt = 0.05f;
        for (int i = 0; i < MAX_PARTICLES; i++) {
            if (i >= targetAmount) {
                ACTIVE[i] = false;
                continue;
            }
            if (!ACTIVE[i] || AGE[i] >= MAX_AGE[i]) {
                respawnParticle(i, playerX, playerY, playerZ, type, !ACTIVE[i]);
                continue;
            }

            double dx = PX[i] - playerX;
            double dy = PY[i] - playerY;
            double dz = PZ[i] - playerZ;
            if (dx * dx + dy * dy + dz * dz > MAX_RADIUS_SQ) {
                respawnParticle(i, playerX, playerY, playerZ, type, false);
                continue;
            }

            PREV_X[i] = PX[i];
            PREV_Y[i] = PY[i];
            PREV_Z[i] = PZ[i];

            float t = AGE[i] + PHASE[i];
            switch (type) {
                case WorldParticleModule.TYPE_SNOWFLAKES -> {
                    double swayX = Math.sin(t * 1.45) * 0.25;
                    double swayZ = Math.cos(t * 1.15) * 0.25;
                    PX[i] += (VX[i] + swayX) * dt;
                    PY[i] += VY[i] * dt;
                    PZ[i] += (VZ[i] + swayZ) * dt;
                }
                case WorldParticleModule.TYPE_STARS -> {
                    PX[i] += VX[i] * dt + Math.sin(t * 0.9) * 0.008;
                    PY[i] += VY[i] * dt + Math.cos(t * 0.7) * 0.006;
                    PZ[i] += VZ[i] * dt + Math.cos(t * 0.9) * 0.008;
                }
                case WorldParticleModule.TYPE_SPARKS -> {
                    VX[i] += (RANDOM.nextDouble() - 0.5) * 0.35 * dt;
                    VZ[i] += (RANDOM.nextDouble() - 0.5) * 0.35 * dt;
                    PX[i] += VX[i] * dt;
                    PY[i] += VY[i] * dt;
                    PZ[i] += VZ[i] * dt;
                }
                case WorldParticleModule.TYPE_PETALS -> {
                    double flutterX = Math.sin(t * 2.1) * 0.65;
                    double flutterZ = Math.cos(t * 1.75) * 0.55;
                    PX[i] += (VX[i] + flutterX) * dt;
                    PY[i] += (VY[i] + Math.sin(t * 3.0) * 0.12) * dt;
                    PZ[i] += (VZ[i] + flutterZ) * dt;
                }
                default -> { // Fireflies
                    VX[i] += Math.sin(t * 1.8 + i) * 0.45 * dt;
                    VY[i] += Math.cos(t * 1.4 + i * 0.3) * 0.32 * dt;
                    VZ[i] += Math.cos(t * 1.6 + i * 0.7) * 0.45 * dt;
                    VX[i] *= 0.97;
                    VY[i] *= 0.96;
                    VZ[i] *= 0.97;
                    PX[i] += VX[i] * dt;
                    PY[i] += VY[i] * dt;
                    PZ[i] += VZ[i] * dt;
                }
            }

            AGE[i] += dt;

            double ndx = PX[i] - playerX;
            double ndy = PY[i] - playerY;
            double ndz = PZ[i] - playerZ;
            if (ndx * ndx + ndy * ndy + ndz * ndz > MAX_RADIUS_SQ) {
                respawnParticle(i, playerX, playerY, playerZ, type, false);
            }
        }
    }

    public static void onRender3D(WorldRenderContext context, SphereBatch3D spheres, RenderBatch3D batch3D) {
        MinecraftClient client = MinecraftClient.getInstance();
        WorldParticleModule module = ModuleManager.getWorldParticleModule();
        if (client == null || client.world == null || client.player == null || module == null || !module.isEnabled()) {
            return;
        }

        long now = System.nanoTime();
        float globalTimeSec = now * 1.0e-9f;
        float tickDelta = client.getRenderTickCounter().getTickProgress(false);

        String type = module.particleType.getValue();
        boolean rainbowMode = WorldParticleModule.COLOR_RAINBOW.equals(module.colorMode.getValue());
        int accent = ClientSettings.getAccentColor();
        int targetAmount = MathHelper.clamp((int) Math.round(module.amount.getValue()), 50, MAX_PARTICLES);
        float sizeMult = module.size.getValue().floatValue();

        double playerX = client.player.getX();
        double playerY = client.player.getY();
        double playerZ = client.player.getZ();

        Camera3D.getRightVector(CAM_RIGHT);
        Camera3D.getUpVector(CAM_UP);

        for (int i = 0; i < targetAmount; i++) {
            if (!ACTIVE[i]) continue;

            double x = MathHelper.lerp(tickDelta, PREV_X[i], PX[i]);
            double y = MathHelper.lerp(tickDelta, PREV_Y[i], PY[i]);
            double z = MathHelper.lerp(tickDelta, PREV_Z[i], PZ[i]);

            double dx = x - playerX;
            double dy = y - playerY;
            double dz = z - playerZ;
            double distSq = dx * dx + dy * dy + dz * dz;
            if (distSq > MAX_RADIUS_SQ) continue;

            float lifeFrac = MathHelper.clamp(AGE[i] / MAX_AGE[i], 0.0f, 1.0f);
            float fadeIn = MathHelper.clamp(lifeFrac / 0.14f, 0.0f, 1.0f);
            float fadeOut = MathHelper.clamp((1.0f - lifeFrac) / 0.20f, 0.0f, 1.0f);
            double dist = Math.sqrt(distSq);
            float distFade = dist <= 46.0 ? 1.0f : (float) MathHelper.clamp((MAX_RADIUS - dist) / (MAX_RADIUS - 46.0), 0.0, 1.0);
            float alpha = fadeIn * fadeOut * distFade;
            if (alpha <= 0.02f) continue;

            int baseColor = resolveColor(rainbowMode, accent, globalTimeSec, PHASE[i], COLOR_INDEX[i]);
            float timeSec = globalTimeSec + PHASE[i];
            float pScale = SCALE[i] * sizeMult;

            switch (type) {
                case WorldParticleModule.TYPE_SNOWFLAKES -> renderSnowflake(spheres, batch3D, x, y, z, pScale, alpha, baseColor, timeSec * SPIN[i]);
                case WorldParticleModule.TYPE_STARS -> renderStar(spheres, batch3D, x, y, z, pScale, alpha, baseColor, globalTimeSec, PHASE[i], SPIN[i]);
                case WorldParticleModule.TYPE_SPARKS -> renderSpark(spheres, batch3D, x, y, z, PREV_X[i], PREV_Y[i], PREV_Z[i], pScale, alpha, baseColor, timeSec);
                case WorldParticleModule.TYPE_PETALS -> renderPetal(batch3D, x, y, z, pScale, alpha, baseColor, timeSec * SPIN[i], PHASE[i]);
                default -> renderFirefly(spheres, x, y, z, pScale, alpha, baseColor, timeSec);
            }
        }
    }

    private static void renderFirefly(SphereBatch3D spheres, double x, double y, double z, float scale, float alpha, int color, float time) {
        float pulse = 0.65f + 0.35f * MathHelper.sin(time * 3.4f);
        int halo = ColorUtil.withAlpha(color, Math.round(alpha * pulse * 105.0f));
        int core = ColorUtil.withAlpha(ColorUtil.lerp(color, 0xFFFFFFFF, 0.55f), Math.round(alpha * pulse * 235.0f));
        spheres.drawSphere(x, y, z, 0.11f * scale, halo, 1.0f, BlendMode.ADDITIVE);
        spheres.drawSphere(x, y, z, 0.042f * scale, core, 1.0f, BlendMode.ADDITIVE);
    }

    private static void renderSnowflake(SphereBatch3D spheres, RenderBatch3D batch3D, double x, double y, double z,
                                        float scale, float alpha, int color, float angle) {
        float r = 0.13f * scale;
        int lineCol = ColorUtil.withAlpha(color, Math.round(alpha * 195.0f));
        int glowCol = ColorUtil.withAlpha(0xFFFFFFFF, Math.round(alpha * 130.0f));
        float ca = MathHelper.cos(angle);
        float sa = MathHelper.sin(angle);
        float tilt = MathHelper.sin(angle * 0.45f) * 0.35f;

        for (int arm = 0; arm < 3; arm++) {
            double armAng = arm * (Math.PI / 3.0) + angle;
            double ax = Math.cos(armAng) * r;
            double ay = Math.sin(armAng) * r * Math.cos(tilt);
            double az = Math.sin(armAng) * r * Math.sin(tilt);
            batch3D.drawLine(x - ax, y - ay, z - az, x + ax, y + ay, z + az, lineCol, lineCol, 1.5f, BlendMode.ADDITIVE);
        }
        double diag = r * 0.45 * ca;
        double diagZ = r * 0.45 * sa;
        batch3D.drawLine(x - diag, y, z - diagZ, x + diag, y, z + diagZ, lineCol, lineCol, 1.3f, BlendMode.ADDITIVE);
        spheres.drawSphere(x, y, z, 0.032f * scale, glowCol, 0.9f, BlendMode.ADDITIVE);
    }

    /**
     * Аккуратная 4-лучевая искрящаяся звезда в плоскости билборда к камере:
     * 4 острых треугольных луча с градиентом прозрачности + мягкий радиальный ореол в центре.
     */
    private static void renderStar(SphereBatch3D spheres, RenderBatch3D batch3D, double x, double y, double z,
                                   float scale, float alpha, int color, float globalTime, float phase, float spin) {
        float twinkle = 0.42f + 0.58f * (0.5f + 0.5f * MathHelper.sin(globalTime * 4.4f + phase * 2.0f));
        float rayLen = 0.21f * scale * (0.72f + 0.42f * twinkle);
        float baseHalfW = 0.036f * scale * (0.78f + 0.32f * twinkle);

        int centerCol = ColorUtil.withAlpha(ColorUtil.lerp(color, 0xFFFFFFFF, 0.72f), Math.round(alpha * twinkle * 245.0f));
        int shoulderCol = ColorUtil.withAlpha(color, Math.round(alpha * twinkle * 115.0f));
        int tipCol = ColorUtil.withAlpha(color, 0);

        // Мягкое радиальное свечение и искрящееся ядро в центре
        spheres.drawSphere(x, y, z, 0.095f * scale * (0.85f + 0.25f * twinkle),
                ColorUtil.withAlpha(color, Math.round(alpha * twinkle * 68.0f)), 1.0f, BlendMode.ADDITIVE);
        spheres.drawSphere(x, y, z, 0.030f * scale * (0.85f + 0.30f * twinkle),
                centerCol, 1.2f, BlendMode.ADDITIVE);

        float rot = phase * 0.5f + globalTime * spin * 0.22f;
        float cosR = MathHelper.cos(rot);
        float sinR = MathHelper.sin(rot);

        // Локальные оси билборда U (вправо) и V (вверх) в мировых координатах
        double ux = CAM_RIGHT.x * cosR + CAM_UP.x * sinR;
        double uy = CAM_RIGHT.y * cosR + CAM_UP.y * sinR;
        double uz = CAM_RIGHT.z * cosR + CAM_UP.z * sinR;

        double vx = -CAM_RIGHT.x * sinR + CAM_UP.x * cosR;
        double vy = -CAM_RIGHT.y * sinR + CAM_UP.y * cosR;
        double vz = -CAM_RIGHT.z * sinR + CAM_UP.z * cosR;

        // 4 луча: (+U, +V, -U, -V) -> для каждого строим пару острых треугольников от центра к кончику
        drawStarRay(batch3D, x, y, z, ux, uy, uz, vx, vy, vz, rayLen, baseHalfW, centerCol, shoulderCol, tipCol);
        drawStarRay(batch3D, x, y, z, -ux, -uy, -uz, -vx, -vy, -vz, rayLen, baseHalfW, centerCol, shoulderCol, tipCol);
        drawStarRay(batch3D, x, y, z, vx, vy, vz, -ux, -uy, -uz, rayLen, baseHalfW, centerCol, shoulderCol, tipCol);
        drawStarRay(batch3D, x, y, z, -vx, -vy, -vz, ux, uy, uz, rayLen, baseHalfW, centerCol, shoulderCol, tipCol);
    }

    private static void drawStarRay(RenderBatch3D batch3D,
                                    double cx, double cy, double cz,
                                    double dx, double dy, double dz,
                                    double px, double py, double pz,
                                    float len, float halfW,
                                    int centerCol, int shoulderCol, int tipCol) {
        double tipX = cx + dx * len;
        double tipY = cy + dy * len;
        double tipZ = cz + dz * len;

        double midDist = len * 0.14;
        double mx = cx + dx * midDist;
        double my = cy + dy * midDist;
        double mz = cz + dz * midDist;

        double s1x = mx + px * halfW;
        double s1y = my + py * halfW;
        double s1z = mz + pz * halfW;

        double s2x = mx - px * halfW;
        double s2y = my - py * halfW;
        double s2z = mz - pz * halfW;

        batch3D.drawTriangle(cx, cy, cz, s1x, s1y, s1z, tipX, tipY, tipZ, centerCol, shoulderCol, tipCol, BlendMode.ADDITIVE);
        batch3D.drawTriangle(cx, cy, cz, tipX, tipY, tipZ, s2x, s2y, s2z, centerCol, tipCol, shoulderCol, BlendMode.ADDITIVE);
    }

    private static void renderSpark(SphereBatch3D spheres, RenderBatch3D batch3D,
                                    double x, double y, double z,
                                    double px, double py, double pz,
                                    float scale, float alpha, int color, float time) {
        float flicker = 0.72f + 0.28f * MathHelper.sin(time * 12.0f);
        int bright = ColorUtil.withAlpha(ColorUtil.lerp(color, 0xFFFFFFFF, 0.45f), Math.round(alpha * flicker * 240.0f));
        int trail = ColorUtil.withAlpha(color, Math.round(alpha * flicker * 155.0f));
        double tx = x - (x - px) * 2.4;
        double ty = y - (y - py) * 2.4 - 0.08 * scale;
        double tz = z - (z - pz) * 2.4;
        batch3D.drawLine(tx, ty, tz, x, y, z, ColorUtil.withAlpha(color, 0), trail, 2.0f, BlendMode.ADDITIVE);
        spheres.drawSphere(x, y, z, 0.045f * scale, bright, 1.0f, BlendMode.ADDITIVE);
    }

    private static void renderPetal(RenderBatch3D batch3D, double x, double y, double z,
                                    float scale, float alpha, int color, float spin, float phase) {
        float w = 0.095f * scale;
        float h = 0.06f * scale;
        float ca = MathHelper.cos(spin);
        float sa = MathHelper.sin(spin);
        float pitch = MathHelper.sin(spin * 0.7f + phase) * 0.65f;
        float cp = MathHelper.cos(pitch);
        float sp = MathHelper.sin(pitch);

        int mainCol = ColorUtil.withAlpha(color, Math.round(alpha * 205.0f));
        int tipCol = ColorUtil.withAlpha(ColorUtil.lerp(color, 0xFFFFFFFF, 0.38f), Math.round(alpha * 225.0f));

        double x1 = ca * w;
        double y1 = sp * w;
        double z1 = sa * w * cp;

        double x2 = -sa * h;
        double y2 = cp * h * 0.6;
        double z2 = ca * h;

        batch3D.drawQuad(
                x + x1, y + y1, z + z1,
                x + x2, y + y2, z + z2,
                x - x1, y - y1, z - z1,
                x - x2, y - y2, z - z2,
                tipCol, mainCol, mainCol, mainCol,
                BlendMode.ALPHA
        );
    }

    private static int resolveColor(boolean rainbowMode, int accent, float globalTimeSec, float phase, int index) {
        if (rainbowMode) {
            float hue = (globalTimeSec * 0.16f + phase * 0.15915494f + index * 0.035f) % 1.0f;
            if (hue < 0.0f) hue += 1.0f;
            return Color.HSBtoRGB(hue, 0.88f, 1.0f);
        }
        float mix = (index % 3) * 0.16f;
        return ColorUtil.lerp(accent, 0xFFFFFFFF, mix);
    }

    private static void respawnParticle(int i, double px, double py, double pz, String type, boolean initialFill) {
        double u = RANDOM.nextDouble();
        double dist = 2.5 + Math.pow(u, 0.72) * (SPAWN_MAX_RADIUS - 2.5);
        double theta = RANDOM.nextDouble() * Math.PI * 2.0;
        double verticalSpan = switch (type) {
            case WorldParticleModule.TYPE_SNOWFLAKES, WorldParticleModule.TYPE_PETALS -> RANDOM.nextDouble() * 34.0 - 10.0;
            case WorldParticleModule.TYPE_STARS -> RANDOM.nextDouble() * 36.0 - 4.0;
            default -> RANDOM.nextDouble() * 24.0 - 7.0;
        };

        double dy = MathHelper.clamp(verticalSpan, -SPAWN_MAX_RADIUS * 0.85, SPAWN_MAX_RADIUS * 0.85);
        double maxHoriz = Math.sqrt(Math.max(1.0, SPAWN_MAX_RADIUS * SPAWN_MAX_RADIUS - dy * dy));
        double horiz = Math.min(dist, maxHoriz);

        double x = px + Math.cos(theta) * horiz;
        double y = py + dy;
        double z = pz + Math.sin(theta) * horiz;

        PX[i] = PREV_X[i] = x;
        PY[i] = PREV_Y[i] = y;
        PZ[i] = PREV_Z[i] = z;

        switch (type) {
            case WorldParticleModule.TYPE_SNOWFLAKES -> {
                VX[i] = (RANDOM.nextDouble() - 0.5) * 0.35;
                VY[i] = -(0.55 + RANDOM.nextDouble() * 0.65);
                VZ[i] = (RANDOM.nextDouble() - 0.5) * 0.35;
                MAX_AGE[i] = 7.0f + RANDOM.nextFloat() * 5.0f;
            }
            case WorldParticleModule.TYPE_STARS -> {
                VX[i] = (RANDOM.nextDouble() - 0.5) * 0.08;
                VY[i] = (RANDOM.nextDouble() - 0.5) * 0.06;
                VZ[i] = (RANDOM.nextDouble() - 0.5) * 0.08;
                MAX_AGE[i] = 6.0f + RANDOM.nextFloat() * 6.0f;
            }
            case WorldParticleModule.TYPE_SPARKS -> {
                VX[i] = (RANDOM.nextDouble() - 0.5) * 0.55;
                VY[i] = 0.55 + RANDOM.nextDouble() * 0.95;
                VZ[i] = (RANDOM.nextDouble() - 0.5) * 0.55;
                MAX_AGE[i] = 3.5f + RANDOM.nextFloat() * 3.5f;
            }
            case WorldParticleModule.TYPE_PETALS -> {
                VX[i] = 0.18 + (RANDOM.nextDouble() - 0.5) * 0.55;
                VY[i] = -(0.28 + RANDOM.nextDouble() * 0.36);
                VZ[i] = 0.12 + (RANDOM.nextDouble() - 0.5) * 0.55;
                MAX_AGE[i] = 6.5f + RANDOM.nextFloat() * 5.0f;
            }
            default -> { // Fireflies
                VX[i] = (RANDOM.nextDouble() - 0.5) * 0.45;
                VY[i] = (RANDOM.nextDouble() - 0.5) * 0.25;
                VZ[i] = (RANDOM.nextDouble() - 0.5) * 0.45;
                MAX_AGE[i] = 5.5f + RANDOM.nextFloat() * 5.0f;
            }
        }

        AGE[i] = initialFill ? RANDOM.nextFloat() * MAX_AGE[i] * 0.85f : 0.0f;
        PHASE[i] = RANDOM.nextFloat() * (float) (Math.PI * 2.0);
        SCALE[i] = 0.72f + RANDOM.nextFloat() * 0.58f;
        SPIN[i] = (RANDOM.nextBoolean() ? 1.0f : -1.0f) * (0.9f + RANDOM.nextFloat() * 1.4f);
        COLOR_INDEX[i] = RANDOM.nextInt(12);
        ACTIVE[i] = true;
    }

    private static void clearPool() {
        for (int i = 0; i < MAX_PARTICLES; i++) {
            ACTIVE[i] = false;
        }
        lastType = "";
    }
}
