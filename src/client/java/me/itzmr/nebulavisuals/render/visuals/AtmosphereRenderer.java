package me.itzmr.nebulavisuals.render.visuals;

import me.itzmr.nebulavisuals.module.ModuleManager;
import me.itzmr.nebulavisuals.module.visuals.AtmosphereModule;
import me.itzmr.nebulavisuals.render.engine2d.util.ColorUtil;
import me.itzmr.nebulavisuals.render.engine3d.BlendMode;
import me.itzmr.nebulavisuals.render.engine3d.Camera3D;
import me.itzmr.nebulavisuals.render.engine3d.RenderBatch3D;
import me.itzmr.nebulavisuals.render.engine3d.SphereBatch3D;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.LightType;
import org.joml.Vector3f;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Рендерер и тик-менеджер модуля {@link AtmosphereModule}:
 * <ul>
 *   <li>перестраивает меши чанков при смене неба, кастомной растительности, цвета, вариативности или ветра;</li>
 *   <li>при активных {@code Wind} и {@code Custom Foliage}: спавнит лёгкие падающие листья в цвет выбранной листвы.</li>
 * </ul>
 */
public final class AtmosphereRenderer {
    private static final int MAX_PARTICLES = 220;
    private static final long RELOAD_DEBOUNCE_NS = 100_000_000L;

    private static final boolean[] ACTIVE = new boolean[MAX_PARTICLES];
    private static final double[] POS_X = new double[MAX_PARTICLES];
    private static final double[] POS_Y = new double[MAX_PARTICLES];
    private static final double[] POS_Z = new double[MAX_PARTICLES];
    private static final float[] FALL_SPEED = new float[MAX_PARTICLES];
    private static final float[] SWAY_AMP = new float[MAX_PARTICLES];
    private static final float[] SWAY_FREQ = new float[MAX_PARTICLES];
    private static final float[] PHASE = new float[MAX_PARTICLES];
    private static final float[] ROT = new float[MAX_PARTICLES];
    private static final float[] ROT_SPEED = new float[MAX_PARTICLES];
    private static final float[] AGE = new float[MAX_PARTICLES];
    private static final float[] MAX_AGE = new float[MAX_PARTICLES];
    private static final float[] SIZE = new float[MAX_PARTICLES];
    private static final int[] COLOR = new int[MAX_PARTICLES];

    private static final BlockPos.Mutable PROBE_POS = new BlockPos.Mutable();
    private static final BlockPos.Mutable BELOW_POS = new BlockPos.Mutable();
    private static final BlockPos.Mutable GROUND_POS = new BlockPos.Mutable();
    private static final Vector3f CAM_RIGHT = new Vector3f();
    private static final Vector3f CAM_UP = new Vector3f();

    private static int nextSlot = 0;
    private static long lastRenderNs = 0L;
    private static ClientWorld lastWorld = null;

    // Состояние светил, погоды и времени суток
    private static volatile float sunDirX = 0.0f;
    private static volatile float sunDirY = 1.0f;
    private static volatile float sunDirZ = 0.0f;
    private static volatile float moonDirX = 0.0f;
    private static volatile float moonDirY = -1.0f;
    private static volatile float moonDirZ = 0.0f;
    private static volatile float rainStrength = 0.0f;
    private static volatile float thunderStrength = 0.0f;
    private static volatile float syncedGameTime = 0.0f;
    private static volatile float timeOfDayTicks = 6000.0f;

    // Перестройка чанков
    private static boolean hasAppliedChunkState = false;
    private static long lastChunkSignature = 0L;
    private static boolean pendingReload = false;
    private static long lastReloadNs = 0L;

    private AtmosphereRenderer() {}

    public static void updateWorldEnvironment(float sunAngle, float moonAngle,
                                              float rain, float thunder, float gameTime, float timeOfDay) {
        sunDirX = -MathHelper.sin(sunAngle);
        sunDirY = MathHelper.cos(sunAngle);
        sunDirZ = 0.0f;
        moonDirX = -MathHelper.sin(moonAngle);
        moonDirY = MathHelper.cos(moonAngle);
        moonDirZ = 0.0f;
        rainStrength = Math.clamp(rain, 0.0f, 1.0f);
        thunderStrength = Math.clamp(thunder, 0.0f, 1.0f);
        syncedGameTime = gameTime;
        timeOfDayTicks = timeOfDay;
    }

    public static float getSunDirX() { return sunDirX; }
    public static float getSunDirY() { return sunDirY; }
    public static float getSunDirZ() { return sunDirZ; }
    public static float getMoonDirX() { return moonDirX; }
    public static float getMoonDirY() { return moonDirY; }
    public static float getMoonDirZ() { return moonDirZ; }
    public static float getRainStrength() { return rainStrength; }
    public static float getThunderStrength() { return thunderStrength; }
    public static float getTimeOfDayTicks() { return timeOfDayTicks; }

    public static void onClientTick(MinecraftClient client) {
        if (client == null || client.world == null || client.player == null) {
            clearParticles();
            lastWorld = null;
            hasAppliedChunkState = false;
            pendingReload = false;
            return;
        }
        if (client.world != lastWorld) {
            clearParticles();
            lastWorld = client.world;
            hasAppliedChunkState = false;
            pendingReload = false;
        }

        AtmosphereModule module = ModuleManager.getAtmosphereModule();
        long signature = module != null ? module.computeChunkRebuildSignature() : 0L;

        if (!hasAppliedChunkState) {
            hasAppliedChunkState = true;
            lastChunkSignature = signature;
            if (signature != 0L && client.worldRenderer != null) {
                client.worldRenderer.reload();
                lastReloadNs = System.nanoTime();
            }
        } else if (signature != lastChunkSignature) {
            lastChunkSignature = signature;
            pendingReload = true;
        }

        if (pendingReload && client.worldRenderer != null) {
            long now = System.nanoTime();
            if (now - lastReloadNs >= RELOAD_DEBOUNCE_NS) {
                pendingReload = false;
                lastReloadNs = now;
                client.worldRenderer.reload();
            }
        }

        if (module == null || !module.isEnabled()) {
            clearParticles();
            return;
        }

        if (module.isLeafParticlesActive()) {
            spawnLeaves(client, module);
        } else {
            clearParticles();
        }
    }

    private static float computeCurrentWindIntensity() {
        float windCycle = syncedGameTime * (float) (Math.PI * 2.0);
        float gustWave = 0.45f + 0.55f * (0.65f * (float) Math.sin(windCycle * 152.0f)
                + 0.35f * (float) Math.sin(windCycle * 317.0f + 1.1f));
        float weatherBoost = 1.0f + rainStrength * 0.65f + thunderStrength * 0.35f;
        return Math.clamp(gustWave, 0.18f, 1.05f) * weatherBoost;
    }

    private static double computeCurrentWindAngle() {
        double windCycle = syncedGameTime * (Math.PI * 2.0);
        return 0.54 + 0.16 * Math.sin(windCycle * 38.0);
    }

    private static void spawnLeaves(MinecraftClient client, AtmosphereModule module) {
        double px = client.player.getX();
        double py = client.player.getY();
        double pz = client.player.getZ();

        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        for (int i = 0; i < 10; i++) {
            double rx = px + rnd.nextDouble(-17.0, 17.0);
            double ry = py + rnd.nextDouble(-2.0, 13.0);
            double rz = pz + rnd.nextDouble(-17.0, 17.0);
            int bx = MathHelper.floor(rx);
            int by = MathHelper.floor(ry);
            int bz = MathHelper.floor(rz);
            PROBE_POS.set(bx, by, bz);

            BlockState state = client.world.getBlockState(PROBE_POS);
            if (!state.isIn(BlockTags.LEAVES)) {
                continue;
            }
            BELOW_POS.set(bx, by - 1, bz);
            BlockState below = client.world.getBlockState(BELOW_POS);
            if (!below.isAir() && below.isOpaqueFullCube()) {
                continue;
            }
            if (rnd.nextFloat() > 0.50f) {
                continue;
            }

            int slot = nextSlot;
            nextSlot = (nextSlot + 1) % MAX_PARTICLES;

            ACTIVE[slot] = true;
            POS_X[slot] = bx + rnd.nextDouble(0.08, 0.92);
            POS_Y[slot] = by - rnd.nextDouble(0.04, 0.16);
            POS_Z[slot] = bz + rnd.nextDouble(0.08, 0.92);
            AGE[slot] = 0.0f;
            PHASE[slot] = (float) rnd.nextDouble(Math.PI * 2.0);
            ROT[slot] = (float) rnd.nextDouble(Math.PI * 2.0);
            FALL_SPEED[slot] = (float) rnd.nextDouble(0.34, 0.64);
            SWAY_AMP[slot] = (float) rnd.nextDouble(0.38, 0.78);
            SWAY_FREQ[slot] = (float) rnd.nextDouble(1.6, 2.8);
            ROT_SPEED[slot] = (rnd.nextBoolean() ? 1.0f : -1.0f) * (float) rnd.nextDouble(1.5, 3.4);
            MAX_AGE[slot] = (float) rnd.nextDouble(3.6, 5.8);
            SIZE[slot] = (float) rnd.nextDouble(0.052, 0.084);
            COLOR[slot] = module.resolveRandomLeafParticleColor();
        }
    }

    public static void onRender3D(WorldRenderContext context, SphereBatch3D spheres, RenderBatch3D batch3D) {
        MinecraftClient client = MinecraftClient.getInstance();
        AtmosphereModule module = ModuleManager.getAtmosphereModule();
        if (client == null || client.world == null || client.player == null || module == null || !module.isLeafParticlesActive()) {
            lastRenderNs = 0L;
            return;
        }

        long now = System.nanoTime();
        float dt = lastRenderNs == 0L ? 0.016f : Math.clamp((now - lastRenderNs) * 1e-9f, 0.0f, 0.05f);
        lastRenderNs = now;

        double windAngle = computeCurrentWindAngle();
        double dirX = Math.cos(windAngle);
        double dirZ = Math.sin(windAngle);
        float windIntensity = computeCurrentWindIntensity();

        renderLeaves(client, batch3D, dirX, dirZ, windIntensity, dt);
    }

    private static void renderLeaves(MinecraftClient client, RenderBatch3D batch3D,
                                     double dirX, double dirZ, float windIntensity, float dt) {
        double windSpeed = 1.55 * windIntensity;
        double windBaseX = dirX * windSpeed;
        double windBaseZ = dirZ * windSpeed;
        float windRotBoost = windIntensity * 1.65f;

        Camera3D.getRightVector(CAM_RIGHT);
        Camera3D.getUpVector(CAM_UP);

        for (int i = 0; i < MAX_PARTICLES; i++) {
            if (!ACTIVE[i]) {
                continue;
            }

            AGE[i] += dt;
            if (AGE[i] >= MAX_AGE[i]) {
                ACTIVE[i] = false;
                continue;
            }

            float t = AGE[i];
            float phase = PHASE[i];
            float freq = SWAY_FREQ[i];
            float amp = SWAY_AMP[i];

            double vx = Math.cos(t * freq + phase) * amp + windBaseX * 1.15;
            double vz = Math.sin(t * freq * 0.85 + phase) * amp + windBaseZ * 1.15;
            double vy = -FALL_SPEED[i] + Math.sin(t * 2.2 + phase) * 0.14;

            double nextX = POS_X[i] + vx * dt;
            double nextY = POS_Y[i] + vy * dt;
            double nextZ = POS_Z[i] + vz * dt;

            GROUND_POS.set(MathHelper.floor(nextX), MathHelper.floor(nextY - 0.04), MathHelper.floor(nextZ));
            BlockState below = client.world.getBlockState(GROUND_POS);
            if (!below.isAir() && below.isOpaqueFullCube()) {
                AGE[i] = Math.max(AGE[i], MAX_AGE[i] - 0.35f);
            } else {
                POS_X[i] = nextX;
                POS_Y[i] = nextY;
                POS_Z[i] = nextZ;
            }
            float spinDir = ROT_SPEED[i] >= 0.0f ? 1.0f : -1.0f;
            ROT[i] += (ROT_SPEED[i] + spinDir * windRotBoost) * dt;

            float progress = AGE[i] / Math.max(0.1f, MAX_AGE[i]);
            float fadeIn = Math.min(1.0f, AGE[i] / 0.35f);
            float fadeOut = Math.clamp((1.0f - progress) / 0.35f, 0.0f, 1.0f);
            float alpha = fadeIn * fadeOut;
            if (alpha <= 0.01f) {
                continue;
            }

            // Адаптируем яркость падающих листьев под освещённость мира (небо с учётом ночи + блок-свет рядом)
            GROUND_POS.set(MathHelper.floor(POS_X[i]), MathHelper.floor(POS_Y[i]), MathHelper.floor(POS_Z[i]));
            int skyLight = client.world.getLightLevel(LightType.SKY, GROUND_POS);
            int blockLight = Math.max(
                    client.world.getLightLevel(LightType.BLOCK, GROUND_POS),
                    DynamicLightsHelper.computeLightAt(POS_X[i], POS_Y[i], POS_Z[i])
            );
            float skyFactor = Math.max(0.0f, skyLight - client.world.getAmbientDarkness()) / 15.0f;
            float blockFactor = blockLight / 15.0f;
            float lightMult = MathHelper.clamp(Math.max(skyFactor, blockFactor), 0.18f, 1.0f);

            int baseColor = scaleRgb(COLOR[i], lightMult);
            int highlightColor = scaleRgb(ColorUtil.lerp(COLOR[i], 0xFFFFE4B5, 0.22f), lightMult);
            int edge = ColorUtil.withAlpha(baseColor, alpha * 0.90f);
            int center = ColorUtil.withAlpha(highlightColor, alpha * 0.94f);
            batch3D.drawBillboardLeaf(
                    POS_X[i], POS_Y[i], POS_Z[i],
                    SIZE[i], ROT[i],
                    CAM_RIGHT.x, CAM_RIGHT.y, CAM_RIGHT.z,
                    CAM_UP.x, CAM_UP.y, CAM_UP.z,
                    center, edge, BlendMode.ALPHA
            );
        }
    }

    private static int scaleRgb(int argb, float factor) {
        int a = (argb >>> 24) & 0xFF;
        int r = Math.min(255, Math.round(((argb >>> 16) & 0xFF) * factor));
        int g = Math.min(255, Math.round(((argb >>> 8) & 0xFF) * factor));
        int b = Math.min(255, Math.round((argb & 0xFF) * factor));
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    private static void clearParticles() {
        for (int i = 0; i < MAX_PARTICLES; i++) ACTIVE[i] = false;
    }
}
