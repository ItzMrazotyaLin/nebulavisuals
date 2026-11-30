package me.itzmr.nebulavisuals.render.visuals;

import me.itzmr.nebulavisuals.config.ClientSettings;
import me.itzmr.nebulavisuals.module.ModuleManager;
import me.itzmr.nebulavisuals.module.visuals.KillEffectsModule;
import me.itzmr.nebulavisuals.render.engine2d.util.ColorUtil;
import me.itzmr.nebulavisuals.render.engine3d.BlendMode;
import me.itzmr.nebulavisuals.render.engine3d.Camera3D;
import me.itzmr.nebulavisuals.render.engine3d.RenderBatch3D;
import me.itzmr.nebulavisuals.render.engine3d.SphereBatch3D;
import me.itzmr.nebulavisuals.util.EntityVisibilityUtil;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.render.entity.EntityRenderManager;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.model.EntityModel;
import net.minecraft.client.render.entity.model.EntityModelLayer;
import net.minecraft.client.render.entity.model.EntityModelLayers;
import net.minecraft.client.render.entity.model.LoadedEntityModels;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.state.EntityRenderState;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.util.DefaultSkinHelper;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerSkinType;
import net.minecraft.entity.player.SkinTextures;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.ColorHelper;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.shape.VoxelShape;
import org.itzmr.nebulavisuals.mixin.client.LivingEntityRendererAccessor;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 3D-рендерер модуля {@link KillEffectsModule}:
 * поддерживает как 4 эффекта на модели погибшего игрока (с реальным скином) или моба
 * ({@code Fall & Fade}, {@code Ragdoll Launch}, {@code Ascension}, {@code Shatter / Shrink}),
 * так и все 5 классических 3D-эффектов ({@code Lightning}, {@code Particles Burst},
 * {@code Soul Rise}, {@code Helix Vortex}, {@code Shockwave Nova}).
 */
public final class KillEffectsRenderer {
    private static final double TRIGGER_RANGE_SQ = 64.0 * 64.0;
    private static final int MAX_CORPSES = 24;
    private static final EntityModelLayer PLAYER_SLIM_LAYER =
            new EntityModelLayer(Identifier.ofVanilla("player_slim"), "main");

    // --- Анимации моделей игроков / мобов ---
    private static final List<CorpseEffect> CORPSES = new ArrayList<>();
    private static final List<PoofSuppressZone> POOF_ZONES = new ArrayList<>();
    private static final Set<Integer> DEAD_TRACKED = new HashSet<>();
    private static final Random RANDOM = new Random();

    private record PoofSuppressZone(double x, double minY, double maxY, double z, long expireNs) {}

    private static ClientWorld lastWorld = null;
    private static int tickCounter = 0;
    private static long lastFrameTimeNs = 0L;

    private static LoadedEntityModels cachedEntityModels = null;
    private static PlayerEntityModel wideModel = null;
    private static PlayerEntityModel slimModel = null;

    // --- Soul Rise ---
    private static final int MAX_SOULS = 24;
    private static final float SOUL_DURATION = 1.45f;
    private static final boolean[] SOUL_ACTIVE = new boolean[MAX_SOULS];
    private static final double[] SOUL_X = new double[MAX_SOULS];
    private static final double[] SOUL_Y = new double[MAX_SOULS];
    private static final double[] SOUL_Z = new double[MAX_SOULS];
    private static final float[] SOUL_HEIGHT = new float[MAX_SOULS];
    private static final long[] SOUL_START_NS = new long[MAX_SOULS];
    private static int nextSoulSlot = 0;

    // --- Lightning ---
    private static final int MAX_BOLTS = 16;
    private static final int BOLT_MAIN_SEGMENTS = 10;
    private static final int BOLT_BRANCH_SEGMENTS = 6;
    private static final int BOLT_TOTAL_SEGMENTS = BOLT_MAIN_SEGMENTS + BOLT_BRANCH_SEGMENTS;
    private static final float BOLT_DURATION = 0.62f;
    private static final boolean[] BOLT_ACTIVE = new boolean[MAX_BOLTS];
    private static final double[] BOLT_BASE_X = new double[MAX_BOLTS];
    private static final double[] BOLT_BASE_Y = new double[MAX_BOLTS];
    private static final double[] BOLT_BASE_Z = new double[MAX_BOLTS];
    private static final long[] BOLT_START_NS = new long[MAX_BOLTS];
    private static final double[] SEG_X1 = new double[MAX_BOLTS * BOLT_TOTAL_SEGMENTS];
    private static final double[] SEG_Y1 = new double[MAX_BOLTS * BOLT_TOTAL_SEGMENTS];
    private static final double[] SEG_Z1 = new double[MAX_BOLTS * BOLT_TOTAL_SEGMENTS];
    private static final double[] SEG_X2 = new double[MAX_BOLTS * BOLT_TOTAL_SEGMENTS];
    private static final double[] SEG_Y2 = new double[MAX_BOLTS * BOLT_TOTAL_SEGMENTS];
    private static final double[] SEG_Z2 = new double[MAX_BOLTS * BOLT_TOTAL_SEGMENTS];
    private static int nextBoltSlot = 0;

    // --- Particles Burst (+ Shatter sparks) ---
    private static final int MAX_BURST_PARTICLES = 640;
    private static final boolean[] PARTICLE_ACTIVE = new boolean[MAX_BURST_PARTICLES];
    private static final double[] PARTICLE_X = new double[MAX_BURST_PARTICLES];
    private static final double[] PARTICLE_Y = new double[MAX_BURST_PARTICLES];
    private static final double[] PARTICLE_Z = new double[MAX_BURST_PARTICLES];
    private static final float[] PARTICLE_VX = new float[MAX_BURST_PARTICLES];
    private static final float[] PARTICLE_VY = new float[MAX_BURST_PARTICLES];
    private static final float[] PARTICLE_VZ = new float[MAX_BURST_PARTICLES];
    private static final float[] PARTICLE_AGE = new float[MAX_BURST_PARTICLES];
    private static final float[] PARTICLE_MAX_AGE = new float[MAX_BURST_PARTICLES];
    private static final float[] PARTICLE_RADIUS = new float[MAX_BURST_PARTICLES];
    private static final boolean[] PARTICLE_CORE_WHITE = new boolean[MAX_BURST_PARTICLES];
    private static int nextParticleSlot = 0;

    // --- Helix Vortex ---
    private static final int MAX_HELIX = 24;
    private static final float HELIX_DURATION = 1.45f;
    private static final boolean[] HELIX_ACTIVE = new boolean[MAX_HELIX];
    private static final double[] HELIX_X = new double[MAX_HELIX];
    private static final double[] HELIX_Y = new double[MAX_HELIX];
    private static final double[] HELIX_Z = new double[MAX_HELIX];
    private static final float[] HELIX_HEIGHT = new float[MAX_HELIX];
    private static final long[] HELIX_START_NS = new long[MAX_HELIX];
    private static int nextHelixSlot = 0;

    // --- Shockwave Nova ---
    private static final int MAX_NOVAS = 16;
    private static final float NOVA_DURATION = 1.15f;
    private static final boolean[] NOVA_ACTIVE = new boolean[MAX_NOVAS];
    private static final double[] NOVA_X = new double[MAX_NOVAS];
    private static final double[] NOVA_Y = new double[MAX_NOVAS];
    private static final double[] NOVA_Z = new double[MAX_NOVAS];
    private static final long[] NOVA_START_NS = new long[MAX_NOVAS];
    private static int nextNovaSlot = 0;

    private KillEffectsRenderer() {}

    public static boolean shouldSuppressVanillaDeathFall(LivingEntityRenderState state) {
        KillEffectsModule module = ModuleManager.getKillEffectsModule();
        if (module == null || !module.isEnabled() || !module.isCorpseModelMode()) {
            return false;
        }
        if (Boolean.TRUE.equals(module.onlyPlayers.getValue()) && !(state instanceof PlayerEntityRenderState)) {
            return false;
        }
        return true;
    }

    /**
     * Полностью скрывает ванильную умирающую сущность (модель, тень и тинт) для 3D-режимов с моделью.
     */
    public static boolean shouldHideVanillaDeathEntity(Entity entity) {
        if (!(entity instanceof LivingEntity living)) {
            return false;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.player == null || entity == client.player || living.isSpectator()) {
            return false;
        }
        KillEffectsModule module = ModuleManager.getKillEffectsModule();
        if (module == null || !module.isEnabled() || !module.isCorpseModelMode()) {
            return false;
        }
        if (Boolean.TRUE.equals(module.onlyPlayers.getValue()) && !(living instanceof PlayerEntity)) {
            return false;
        }
        if (!living.isDead() && living.deathTime <= 0 && living.getHealth() > 0.0f) {
            return false;
        }
        if (!EntityVisibilityUtil.canRenderVisualsOn(living)) {
            return false;
        }
        if (living.squaredDistanceTo(client.player) <= TRIGGER_RANGE_SQ && DEAD_TRACKED.add(living.getId())) {
            triggerEffect(client, living, module.mode.getValue(), System.nanoTime());
        }
        return true;
    }

    /**
     * Подавляет ванильные частицы смерти {@code ParticleTypes.POOF} рядом с погибшей сущностью в 3D-режимах модели.
     */
    public static boolean shouldSuppressPoofParticle(double px, double py, double pz) {
        KillEffectsModule module = ModuleManager.getKillEffectsModule();
        if (module == null || !module.isEnabled() || !module.isCorpseModelMode()) {
            return false;
        }
        long now = System.nanoTime();
        Iterator<PoofSuppressZone> it = POOF_ZONES.iterator();
        while (it.hasNext()) {
            PoofSuppressZone z = it.next();
            if (now >= z.expireNs) {
                it.remove();
                continue;
            }
            double clampedY = MathHelper.clamp(py, z.minY, z.maxY);
            double dx = px - z.x;
            double dy = py - clampedY;
            double dz = pz - z.z;
            if (dx * dx + dy * dy + dz * dz <= 2.25) {
                return true;
            }
        }
        MinecraftClient client = MinecraftClient.getInstance();
        if (client != null && client.world != null && !DEAD_TRACKED.isEmpty()) {
            boolean onlyPlayers = Boolean.TRUE.equals(module.onlyPlayers.getValue());
            for (Integer id : DEAD_TRACKED) {
                Entity e = client.world.getEntityById(id);
                if (e instanceof LivingEntity living && (!onlyPlayers || living instanceof PlayerEntity)) {
                    double clampedY = MathHelper.clamp(py, living.getY(), living.getY() + Math.max(0.8, living.getHeight()));
                    double dx = px - living.getX();
                    double dy = py - clampedY;
                    double dz = pz - living.getZ();
                    if (dx * dx + dy * dy + dz * dz <= 2.25) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    public static void onClientTick(MinecraftClient client) {
        if (client == null || client.world == null || client.player == null) {
            clearAll();
            lastWorld = null;
            return;
        }
        if (client.world != lastWorld) {
            clearAll();
            lastWorld = client.world;
        }

        KillEffectsModule module = ModuleManager.getKillEffectsModule();
        if (module == null || !module.isEnabled()) {
            DEAD_TRACKED.clear();
            return;
        }

        tickCounter++;
        boolean onlyPlayers = module.onlyPlayers.getValue();
        String mode = module.mode.getValue();
        long now = System.nanoTime();

        for (Entity entity : client.world.getEntities()) {
            if (!(entity instanceof LivingEntity living) || entity == client.player || living.isSpectator()) {
                continue;
            }
            if (!EntityVisibilityUtil.canRenderVisualsOn(living)) {
                continue;
            }
            if (onlyPlayers && !(living instanceof PlayerEntity)) {
                continue;
            }
            if (living.squaredDistanceTo(client.player) > TRIGGER_RANGE_SQ) {
                continue;
            }

            if (!living.isAlive() || living.getHealth() <= 0.0f || living.deathTime > 0) {
                if (DEAD_TRACKED.add(living.getId())) {
                    triggerEffect(client, living, mode, now);
                }
            } else {
                DEAD_TRACKED.remove(living.getId());
            }
        }

        if ((tickCounter & 31) == 0 && !DEAD_TRACKED.isEmpty()) {
            Iterator<Integer> it = DEAD_TRACKED.iterator();
            while (it.hasNext()) {
                Entity entity = client.world.getEntityById(it.next());
                if (entity == null || (entity.isAlive() && entity instanceof LivingEntity living
                        && living.deathTime == 0 && living.getHealth() > 0.0f)) {
                    it.remove();
                }
            }
        }
    }

    private static void triggerEffect(MinecraftClient client, LivingEntity victim, String mode, long now) {
        double x = victim.getX();
        double y = victim.getY();
        double z = victim.getZ();
        float h = Math.max(0.8f, victim.getHeight());

        switch (mode) {
            case KillEffectsModule.MODE_LIGHTNING -> spawnLightning(x, y, z, now);
            case KillEffectsModule.MODE_PARTICLES_BURST -> spawnBurst(x, y + h * 0.52f, z, 42);
            case KillEffectsModule.MODE_HELIX_VORTEX -> spawnHelix(x, y, z, h, now);
            case KillEffectsModule.MODE_SHOCKWAVE_NOVA -> spawnNova(x, y, z, now);
            default -> spawnCorpseEffect(client, victim, mode, now);
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void spawnCorpseEffect(MinecraftClient client, LivingEntity victim, String mode, long nowNs) {
        if (CORPSES.size() >= MAX_CORPSES) {
            CORPSES.remove(0);
        }

        ensurePlayerModels(client);

        EntityRenderManager renderManager = client.getEntityRenderDispatcher();
        LivingEntityRenderer<?, ?, ?> capturedRenderer = null;
        LivingEntityRenderState capturedState = null;
        EntityModel<?> capturedModel = null;
        Identifier capturedTexture = null;
        boolean isPlayer = victim instanceof PlayerEntity;

        if (renderManager != null) {
            EntityRenderer<?, ?> rawRenderer = renderManager.getRenderer(victim);
            if (rawRenderer instanceof LivingEntityRenderer livingRenderer) {
                try {
                    EntityRenderState rawState = ((EntityRenderer) livingRenderer).getAndUpdateRenderState(victim, 1.0f);
                    if (rawState instanceof LivingEntityRenderState livingState) {
                        livingState.deathTime = 0.0f;
                        livingState.hurt = false;
                        livingState.age = 0.0f;
                        capturedRenderer = livingRenderer;
                        capturedState = livingState;
                        capturedTexture = ((LivingEntityRenderer) livingRenderer).getTexture(livingState);
                        capturedModel = (EntityModel<?>) livingRenderer.getModel();
                    }
                } catch (Exception ignored) {
                }
            }
        }

        if (isPlayer) {
            PlayerEntity player = (PlayerEntity) victim;
            SkinTextures skin = resolvePlayerSkin(client, player);
            capturedTexture = skin.body().texturePath();
            boolean slim = skin.model() == PlayerSkinType.SLIM;

            PlayerEntityRenderState pState = (capturedState instanceof PlayerEntityRenderState existing)
                    ? existing
                    : new PlayerEntityRenderState();
            pState.skinTextures = skin;
            pState.age = 0.0f;
            pState.deathTime = 0.0f;
            pState.hurt = false;
            pState.spectator = false;
            pState.sneaking = false;
            pState.capeVisible = false;
            pState.bodyYaw = victim.bodyYaw;
            pState.relativeHeadYaw = MathHelper.wrapDegrees(victim.headYaw - victim.bodyYaw);
            pState.pitch = victim.getPitch();
            pState.limbSwingAnimationProgress = 0.35f;
            pState.limbSwingAmplitude = MathHelper.clamp(victim.limbAnimator.getSpeed(), 0.0f, 1.0f);
            // Если по какой-то причине стейт создавался вручную — включаем все внешние слои скина
            if (!(capturedState instanceof PlayerEntityRenderState)) {
                pState.hatVisible = true;
                pState.jacketVisible = true;
                pState.leftPantsLegVisible = true;
                pState.rightPantsLegVisible = true;
                pState.leftSleeveVisible = true;
                pState.rightSleeveVisible = true;
            }
            capturedState = pState;
            capturedModel = slim ? slimModel : wideModel;
        }

        if (capturedModel == null || capturedState == null || capturedTexture == null) {
            SkinTextures fallbackSkin = DefaultSkinHelper.getSkinTextures(victim.getUuid());
            capturedTexture = fallbackSkin.body().texturePath();
            boolean slim = fallbackSkin.model() == PlayerSkinType.SLIM;
            PlayerEntityRenderState fallbackState = new PlayerEntityRenderState();
            fallbackState.skinTextures = fallbackSkin;
            fallbackState.hatVisible = true;
            fallbackState.jacketVisible = true;
            fallbackState.leftPantsLegVisible = true;
            fallbackState.rightPantsLegVisible = true;
            fallbackState.leftSleeveVisible = true;
            fallbackState.rightSleeveVisible = true;
            fallbackState.bodyYaw = victim.bodyYaw;
            fallbackState.relativeHeadYaw = MathHelper.wrapDegrees(victim.headYaw - victim.bodyYaw);
            fallbackState.pitch = victim.getPitch();
            fallbackState.baseScale = victim.getScale();
            capturedState = fallbackState;
            capturedModel = slim ? slimModel : wideModel;
            isPlayer = true;
        }

        double dx = victim.getX() - client.player.getX();
        double dz = victim.getZ() - client.player.getZ();
        double len = Math.sqrt(dx * dx + dz * dz);
        if (len < 1.0e-4) {
            float rad = (float) Math.toRadians(victim.bodyYaw);
            dx = Math.sin(rad);
            dz = -Math.cos(rad);
        } else {
            dx /= len;
            dz /= len;
        }

        float duration = switch (mode) {
            case KillEffectsModule.MODE_SOUL_RISE -> 1.75f;
            case KillEffectsModule.MODE_SHATTER_SHRINK -> 1.25f;
            default -> 1.80f;
        };

        int accentRgb = ClientSettings.getAccentColor() & 0x00FFFFFF;
        float centerOffset = Math.max(0.45f, victim.getHeight() * 0.5f);
        float dirSign = RANDOM.nextBoolean() ? 1.0f : -1.0f;
        float seed = RANDOM.nextFloat() * 0.45f + 0.80f;

        CorpseEffect effect = new CorpseEffect(
                victim.getX(), victim.getY(), victim.getZ(),
                dx, dz,
                victim.bodyYaw, centerOffset,
                capturedRenderer, capturedModel, capturedState, capturedTexture, isPlayer,
                mode, dirSign, seed, accentRgb, nowNs, duration
        );

        if (KillEffectsModule.MODE_SOUL_RISE.equals(mode)) {
            effect.vx = dx * 0.25;
            effect.vy = 0.65;
            effect.vz = dz * 0.25;
            effect.angVelYaw = dirSign * 26.0f;
            spawnAuraBeam(victim.getX(), victim.getY(), victim.getZ(), Math.max(0.9f, victim.getHeight()), nowNs);
        } else if (KillEffectsModule.MODE_SHATTER_SHRINK.equals(mode)) {
            effect.angVelYaw = dirSign * 220.0f;
        } else {
            // Реалистичный импульс Ragdoll Launch от удара + случайный разброс и крутящий момент
            double hSpeed = 3.8 + RANDOM.nextDouble() * 1.9;
            effect.vx = dx * hSpeed + (RANDOM.nextDouble() - 0.5) * 1.2;
            effect.vy = 4.3 + RANDOM.nextDouble() * 1.6;
            effect.vz = dz * hSpeed + (RANDOM.nextDouble() - 0.5) * 1.2;
            effect.angVelYaw = dirSign * (240.0f + RANDOM.nextFloat() * 160.0f);
            effect.angVelPitch = (320.0f + RANDOM.nextFloat() * 180.0f) * seed;
            effect.angVelRoll = dirSign * (260.0f + RANDOM.nextFloat() * 150.0f);
        }

        CORPSES.add(effect);
        if (POOF_ZONES.size() >= MAX_CORPSES * 2) {
            POOF_ZONES.remove(0);
        }
        POOF_ZONES.add(new PoofSuppressZone(
                victim.getX(),
                victim.getY(),
                victim.getY() + Math.max(0.8f, victim.getHeight()),
                victim.getZ(),
                nowNs + 2_500_000_000L
        ));
    }

    private static void spawnAuraBeam(double x, double y, double z, float height, long nowNs) {
        spawnSoulRise(x, y, z, height, nowNs);
    }

    private static SkinTextures resolvePlayerSkin(MinecraftClient client, PlayerEntity player) {
        if (client.getNetworkHandler() != null) {
            PlayerListEntry entry = client.getNetworkHandler().getPlayerListEntry(player.getUuid());
            if (entry != null) {
                return entry.getSkinTextures();
            }
        }
        if (player instanceof AbstractClientPlayerEntity acp) {
            return acp.getSkin();
        }
        return DefaultSkinHelper.getSkinTextures(player.getUuid());
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void onEndMainRender(WorldRenderContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.world == null) {
            CORPSES.clear();
            return;
        }
        if (CORPSES.isEmpty()) {
            return;
        }

        ensurePlayerModels(client);
        long now = System.nanoTime();
        Iterator<CorpseEffect> it = CORPSES.iterator();
        while (it.hasNext()) {
            CorpseEffect c = it.next();
            if ((now - c.startNs) * 1.0e-9f >= c.durationSec) {
                it.remove();
            }
        }
        if (CORPSES.isEmpty()) {
            return;
        }

        MatrixStack matrices = context.matrices() != null ? context.matrices() : new MatrixStack();
        VertexConsumerProvider.Immediate consumers = client.getBufferBuilders().getEntityVertexConsumers();

        for (CorpseEffect c : CORPSES) {
            if (c.model == null || c.renderState == null || c.texture == null) {
                continue;
            }
            float elapsed = (now - c.startNs) * 1.0e-9f;
            float t = MathHelper.clamp(elapsed / c.durationSec, 0.0f, 1.0f);
            if (t >= 1.0f) continue;

            float stepDt = c.lastStepNs == 0L ? 0.0f : MathHelper.clamp((now - c.lastStepNs) * 1.0e-9f, 0.0f, 0.05f);
            c.lastStepNs = now;

            float alpha = 1.0f;
            float scale = 1.0f;
            int tintRgb = 0xFFFFFF;
            float pivotCenterY = c.centerOffset;
            double renderX = c.x;
            double renderY = c.y;
            double renderZ = c.z;

            if (KillEffectsModule.MODE_SOUL_RISE.equals(c.mode)) {
                if (stepDt > 0.0f) {
                    c.vy += 3.1 * stepDt;
                    c.y += c.vy * stepDt;
                    c.x += c.vx * stepDt * (1.0 - t * 0.6);
                    c.z += c.vz * stepDt * (1.0 - t * 0.6);
                    c.extraYaw += c.angVelYaw * stepDt;
                }
                double sway = Math.sin(elapsed * 3.2) * 0.14;
                renderX = c.x - c.knockZ * sway;
                renderZ = c.z + c.knockX * sway;
                renderY = c.y;
                c.pitchTilt = -10.0f * (1.0f - (float) Math.pow(1.0f - t, 2.0));
                c.rollTilt = (float) (Math.sin(elapsed * 2.5) * 4.5);
                float fadeIn = MathHelper.clamp(t / 0.12f, 0.0f, 1.0f);
                float fadeOut = t < 0.35f ? 1.0f : 1.0f - (t - 0.35f) / 0.65f;
                alpha = 0.82f * fadeIn * (fadeOut * fadeOut);
                tintRgb = ColorUtil.lerp(0xFFFFFFFF, 0xFF000000 | c.accentRgb, 0.28f) & 0x00FFFFFF;
            } else if (KillEffectsModule.MODE_SHATTER_SHRINK.equals(c.mode)) {
                if (stepDt > 0.0f) {
                    c.angVelYaw += 1180.0f * stepDt;
                    c.extraYaw += c.angVelYaw * stepDt;
                    c.pitchTilt = MathHelper.sin(elapsed * 14.0f) * 16.0f * t;
                }
                float shrinkCurve = t * t;
                scale = Math.max(0.02f, 1.0f - shrinkCurve * 0.96f);
                float wobbleR = 0.12f * (float) Math.sin(t * Math.PI) * (1.0f - t * 0.4f);
                double wobbleAng = Math.toRadians(c.extraYaw);
                renderX = c.x + Math.cos(wobbleAng) * wobbleR;
                renderZ = c.z + Math.sin(wobbleAng) * wobbleR;
                renderY = c.y + 0.22 * (1.0f - scale);
                alpha = 1.0f - t * t;
                tintRgb = ColorUtil.lerp(0xFFFFFFFF, 0xFF000000 | c.accentRgb, 0.48f * t) & 0x00FFFFFF;
                if (!c.shattered && t >= 0.84f) {
                    c.shattered = true;
                    spawnBurst(renderX, renderY + c.centerOffset * scale, renderZ, 30);
                }
            } else {
                // Полноценная баллистическая физика Ragdoll Launch с гравитацией и коллизиями с блоками
                if (stepDt > 0.0f) {
                    stepRagdollPhysics(client.world, c, stepDt);
                }
                renderX = c.x;
                renderY = c.y;
                renderZ = c.z;
                float fade = t < 0.50f ? 1.0f : 1.0f - (t - 0.50f) / 0.50f;
                alpha = fade * fade;
            }

            int alphaByte = MathHelper.clamp(Math.round(alpha * 255.0f), 0, 255);
            if (alphaByte <= 2) continue;

            int argb = ColorHelper.getArgb(
                    alphaByte,
                    (tintRgb >> 16) & 0xFF,
                    (tintRgb >> 8) & 0xFF,
                    tintRgb & 0xFF
            );

            // Реальное освещение мира (block light + sky light с учётом текущего времени суток / Atmosphere)
            BlockPos lightPos = BlockPos.ofFloored(renderX, renderY + Math.max(0.25, c.centerOffset * 0.65), renderZ);
            int packedLight = WorldRenderer.getLightmapCoordinates(client.world, lightPos);
            if (KillEffectsModule.MODE_SOUL_RISE.equals(c.mode)) {
                int blockL = Math.max(6, LightmapTextureManager.getBlockLightCoordinates(packedLight));
                int skyL = LightmapTextureManager.getSkyLightCoordinates(packedLight);
                packedLight = LightmapTextureManager.pack(blockL, skyL);
            }

            c.model.resetTransforms();
            ((EntityModel) c.model).setAngles(c.renderState);
            if (c.isPlayer && c.model instanceof PlayerEntityModel pModel) {
                applyPlayerCorpsePose(pModel, c.mode, t);
            }

            matrices.push();
            matrices.translate(
                    Camera3D.relX(renderX),
                    Camera3D.relY(renderY),
                    Camera3D.relZ(renderZ)
            );
            if (pivotCenterY != 0.0f) {
                matrices.translate(0.0f, pivotCenterY, 0.0f);
            }
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180.0f - c.bodyYaw + c.extraYaw));
            if (c.pitchTilt != 0.0f) {
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(c.pitchTilt));
            }
            if (c.rollTilt != 0.0f) {
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(c.rollTilt));
            }
            if (pivotCenterY != 0.0f) {
                matrices.translate(0.0f, -pivotCenterY, 0.0f);
            }

            float entityBaseScale = c.renderState.baseScale;
            matrices.scale(entityBaseScale * scale, entityBaseScale * scale, entityBaseScale * scale);
            if (c.renderer != null) {
                try {
                    ((LivingEntityRendererAccessor) c.renderer).nebulavisuals$invokeScale(c.renderState, matrices);
                } catch (Exception ignored) {
                    if (c.isPlayer) {
                        matrices.scale(0.9375f, 0.9375f, 0.9375f);
                    }
                }
            } else if (c.isPlayer) {
                matrices.scale(0.9375f, 0.9375f, 0.9375f);
            }
            matrices.scale(-1.0f, -1.0f, 1.0f);
            matrices.translate(0.0f, -1.501f, 0.0f);

            RenderLayer layer = RenderLayers.entityTranslucent(c.texture);
            c.model.render(
                    matrices,
                    consumers.getBuffer(layer),
                    packedLight,
                    OverlayTexture.DEFAULT_UV,
                    argb
            );
            consumers.draw(layer);
            matrices.pop();
        }
    }

    private static void stepRagdollPhysics(ClientWorld world, CorpseEffect c, float dt) {
        c.vy -= 18.0 * dt;
        double airDrag = Math.exp(-0.95 * dt);
        c.vx *= airDrag;
        c.vz *= airDrag;

        double nx = c.x + c.vx * dt;
        if (collidesAt(world, nx, c.y + 0.08, c.z)) {
            c.vx = -c.vx * 0.45;
            c.angVelYaw = -c.angVelYaw * 0.6f;
        } else {
            c.x = nx;
        }

        double nz = c.z + c.vz * dt;
        if (collidesAt(world, c.x, c.y + 0.08, nz)) {
            c.vz = -c.vz * 0.45;
            c.angVelYaw = -c.angVelYaw * 0.6f;
        } else {
            c.z = nz;
        }

        double ny = c.y + c.vy * dt;
        if (collidesAt(world, c.x, ny, c.z)) {
            if (c.vy < -1.8) {
                c.vy = -c.vy * 0.34;
                c.vx *= 0.72;
                c.vz *= 0.72;
                c.angVelPitch *= 0.65f;
                c.angVelRoll *= 0.65f;
            } else {
                c.vy = 0.0;
                double groundFriction = Math.exp(-8.5 * dt);
                c.vx *= groundFriction;
                c.vz *= groundFriction;
                float spinDecay = (float) Math.exp(-8.5 * dt);
                c.angVelYaw *= spinDecay;
                c.angVelPitch *= spinDecay;
                c.angVelRoll *= spinDecay;
            }
        } else {
            c.y = ny;
        }

        c.extraYaw += c.angVelYaw * dt;
        c.pitchTilt += c.angVelPitch * dt;
        c.rollTilt += c.angVelRoll * dt;
    }

    private static boolean collidesAt(ClientWorld world, double x, double y, double z) {
        if (world == null) {
            return false;
        }
        double halfW = 0.26;
        double height = 0.52;
        Box probeBox = new Box(x - halfW, y, z - halfW, x + halfW, y + height, z + halfW);
        int minX = MathHelper.floor(probeBox.minX);
        int maxX = MathHelper.floor(probeBox.maxX);
        int minY = MathHelper.floor(probeBox.minY);
        int maxY = MathHelper.floor(probeBox.maxY);
        int minZ = MathHelper.floor(probeBox.minZ);
        int maxZ = MathHelper.floor(probeBox.maxZ);
        BlockPos.Mutable pos = new BlockPos.Mutable();

        for (int bx = minX; bx <= maxX; bx++) {
            for (int by = minY; by <= maxY; by++) {
                for (int bz = minZ; bz <= maxZ; bz++) {
                    pos.set(bx, by, bz);
                    BlockState state = world.getBlockState(pos);
                    if (state.isAir()) {
                        continue;
                    }
                    VoxelShape shape = state.getCollisionShape(world, pos);
                    if (!shape.isEmpty() && shape.getBoundingBox().offset(bx, by, bz).intersects(probeBox)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static void applyPlayerCorpsePose(PlayerEntityModel model, String mode, float t) {
        if (KillEffectsModule.MODE_SOUL_RISE.equals(mode)) {
            float spread = 0.25f + 0.15f * MathHelper.sin(t * (float) Math.PI);
            model.rightArm.roll += spread;
            model.rightSleeve.roll = model.rightArm.roll;
            model.leftArm.roll -= spread;
            model.leftSleeve.roll = model.leftArm.roll;
            model.head.pitch = -0.25f;
            model.hat.pitch = -0.25f;
        } else if (KillEffectsModule.MODE_RAGDOLL_LAUNCH.equals(mode)) {
            float flail = MathHelper.sin(t * 14.0f) * 0.45f;
            model.rightArm.pitch = -0.85f + flail;
            model.rightSleeve.pitch = model.rightArm.pitch;
            model.leftArm.pitch = -0.65f - flail;
            model.leftSleeve.pitch = model.leftArm.pitch;
            model.rightLeg.pitch = 0.35f - flail * 0.6f;
            model.rightPants.pitch = model.rightLeg.pitch;
            model.leftLeg.pitch = -0.25f + flail * 0.6f;
            model.leftPants.pitch = model.leftLeg.pitch;
        }
    }

    private static void ensurePlayerModels(MinecraftClient client) {
        LoadedEntityModels loaded = client.getLoadedEntityModels();
        if (loaded == null) return;
        if (loaded != cachedEntityModels || wideModel == null || slimModel == null) {
            cachedEntityModels = loaded;
            wideModel = new PlayerEntityModel(loaded.getModelPart(EntityModelLayers.PLAYER), false);
            slimModel = new PlayerEntityModel(loaded.getModelPart(PLAYER_SLIM_LAYER), true);
        }
    }

    public static void onRender3D(WorldRenderContext context, SphereBatch3D spheres, RenderBatch3D batch3D) {
        KillEffectsModule module = ModuleManager.getKillEffectsModule();
        if (module == null || !module.isEnabled()) {
            lastFrameTimeNs = 0L;
            return;
        }

        long now = System.nanoTime();
        float dt = lastFrameTimeNs == 0L ? 0.016f : Math.clamp((now - lastFrameTimeNs) * 1e-9f, 0.0f, 0.05f);
        lastFrameTimeNs = now;

        int accent = ClientSettings.getAccentColor();
        int accentBright = ColorUtil.lerp(accent, 0xFFFFFFFF, 0.65f);

        renderSouls(spheres, batch3D, now, accent, accentBright);
        renderBolts(spheres, batch3D, now, accent, accentBright);
        renderBurstParticles(spheres, dt, accent, accentBright);
        renderHelices(spheres, batch3D, now, accent, accentBright);
        renderNovas(spheres, batch3D, now, accent, accentBright);
    }

    private static void spawnSoulRise(double x, double y, double z, float height, long now) {
        int slot = nextSoulSlot;
        nextSoulSlot = (nextSoulSlot + 1) % MAX_SOULS;
        SOUL_ACTIVE[slot] = true;
        SOUL_X[slot] = x;
        SOUL_Y[slot] = y;
        SOUL_Z[slot] = z;
        SOUL_HEIGHT[slot] = height;
        SOUL_START_NS[slot] = now;
    }

    private static void spawnLightning(double x, double y, double z, long now) {
        int slot = nextBoltSlot;
        nextBoltSlot = (nextBoltSlot + 1) % MAX_BOLTS;
        BOLT_ACTIVE[slot] = true;
        BOLT_BASE_X[slot] = x;
        BOLT_BASE_Y[slot] = y;
        BOLT_BASE_Z[slot] = z;
        BOLT_START_NS[slot] = now;

        ThreadLocalRandom rng = ThreadLocalRandom.current();
        int baseSeg = slot * BOLT_TOTAL_SEGMENTS;
        double topHeight = 18.0;

        double prevX = x + rng.nextDouble(-1.3, 1.3);
        double prevY = y + topHeight;
        double prevZ = z + rng.nextDouble(-1.3, 1.3);

        int branchIdx = 0;
        for (int s = 0; s < BOLT_MAIN_SEGMENTS; s++) {
            float progress = (float) (s + 1) / BOLT_MAIN_SEGMENTS;
            double nextY = y + topHeight * (1.0 - progress);
            double jitter = (s == BOLT_MAIN_SEGMENTS - 1) ? 0.0 : (1.0 - progress * 0.40) * 0.92;
            double nextX = x + (s == BOLT_MAIN_SEGMENTS - 1 ? 0.0 : rng.nextDouble(-jitter, jitter));
            double nextZ = z + (s == BOLT_MAIN_SEGMENTS - 1 ? 0.0 : rng.nextDouble(-jitter, jitter));

            int idx = baseSeg + s;
            SEG_X1[idx] = prevX;
            SEG_Y1[idx] = prevY;
            SEG_Z1[idx] = prevZ;
            SEG_X2[idx] = nextX;
            SEG_Y2[idx] = nextY;
            SEG_Z2[idx] = nextZ;

            if ((s == 2 || s == 5 || s == 7) && branchIdx < 3) {
                double bX1 = nextX;
                double bY1 = nextY;
                double bZ1 = nextZ;
                double dirX = rng.nextDouble(-1.4, 1.4);
                double dirZ = rng.nextDouble(-1.4, 1.4);
                for (int bs = 0; bs < 2; bs++) {
                    double bX2 = bX1 + dirX * (0.70 - bs * 0.15) + rng.nextDouble(-0.35, 0.35);
                    double bY2 = bY1 - rng.nextDouble(0.95, 1.75);
                    double bZ2 = bZ1 + dirZ * (0.70 - bs * 0.15) + rng.nextDouble(-0.35, 0.35);
                    int bSeg = baseSeg + BOLT_MAIN_SEGMENTS + branchIdx * 2 + bs;
                    SEG_X1[bSeg] = bX1;
                    SEG_Y1[bSeg] = bY1;
                    SEG_Z1[bSeg] = bZ1;
                    SEG_X2[bSeg] = bX2;
                    SEG_Y2[bSeg] = bY2;
                    SEG_Z2[bSeg] = bZ2;
                    bX1 = bX2;
                    bY1 = bY2;
                    bZ1 = bZ2;
                }
                branchIdx++;
            }

            prevX = nextX;
            prevY = nextY;
            prevZ = nextZ;
        }
    }

    private static void spawnBurst(double x, double y, double z, int count) {
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        for (int i = 0; i < count; i++) {
            int slot = nextParticleSlot;
            nextParticleSlot = (nextParticleSlot + 1) % MAX_BURST_PARTICLES;

            double theta = rng.nextDouble(0.0, Math.PI * 2.0);
            double phi = Math.acos(rng.nextDouble(-0.75, 1.0));
            float speed = (float) rng.nextDouble(2.6, 6.4);

            PARTICLE_ACTIVE[slot] = true;
            PARTICLE_X[slot] = x;
            PARTICLE_Y[slot] = y;
            PARTICLE_Z[slot] = z;
            PARTICLE_VX[slot] = (float) (Math.sin(phi) * Math.cos(theta) * speed);
            PARTICLE_VY[slot] = (float) (Math.cos(phi) * speed + 1.8f);
            PARTICLE_VZ[slot] = (float) (Math.sin(phi) * Math.sin(theta) * speed);
            PARTICLE_AGE[slot] = 0.0f;
            PARTICLE_MAX_AGE[slot] = (float) rng.nextDouble(0.75, 1.25);
            PARTICLE_RADIUS[slot] = (float) rng.nextDouble(0.055, 0.115);
            PARTICLE_CORE_WHITE[slot] = (i & 2) == 0;
        }
    }

    private static void spawnHelix(double x, double y, double z, float height, long now) {
        int slot = nextHelixSlot;
        nextHelixSlot = (nextHelixSlot + 1) % MAX_HELIX;
        HELIX_ACTIVE[slot] = true;
        HELIX_X[slot] = x;
        HELIX_Y[slot] = y;
        HELIX_Z[slot] = z;
        HELIX_HEIGHT[slot] = height;
        HELIX_START_NS[slot] = now;
    }

    private static void spawnNova(double x, double y, double z, long now) {
        int slot = nextNovaSlot;
        nextNovaSlot = (nextNovaSlot + 1) % MAX_NOVAS;
        NOVA_ACTIVE[slot] = true;
        NOVA_X[slot] = x;
        NOVA_Y[slot] = y;
        NOVA_Z[slot] = z;
        NOVA_START_NS[slot] = now;
    }

    private static void renderSouls(SphereBatch3D spheres, RenderBatch3D batch3D, long now, int accent, int accentBright) {
        for (int i = 0; i < MAX_SOULS; i++) {
            if (!SOUL_ACTIVE[i]) {
                continue;
            }
            float elapsed = (now - SOUL_START_NS[i]) * 1e-9f;
            if (elapsed < 0.0f || elapsed >= SOUL_DURATION) {
                SOUL_ACTIVE[i] = false;
                continue;
            }

            float t = elapsed / SOUL_DURATION;
            float fade = t < 0.14f ? (t / 0.14f) : (1.0f - (t - 0.14f) / 0.86f);
            fade = Math.clamp(fade, 0.0f, 1.0f);
            float ease = 1.0f - (float) Math.pow(1.0f - t, 2.2);

            double x = SOUL_X[i];
            double baseY = SOUL_Y[i];
            double z = SOUL_Z[i];
            float climb = ease * (SOUL_HEIGHT[i] + 2.2f);
            double y = baseY + climb;

            float beamRadius = 0.34f + 0.16f * (1.0f - t);
            batch3D.drawVerticalGlowRing(
                    x, baseY + 0.02, z,
                    beamRadius,
                    2.6f + climb * 0.6f,
                    ColorUtil.withAlpha(accent, fade * 0.42f),
                    ColorUtil.withAlpha(accent, 0.0f),
                    28,
                    BlendMode.ADDITIVE
            );
            batch3D.drawVerticalGlowRing(
                    x, baseY + 0.02, z,
                    beamRadius * 0.55f,
                    2.0f + climb * 0.5f,
                    ColorUtil.withAlpha(accentBright, fade * 0.46f),
                    ColorUtil.withAlpha(accent, 0.0f),
                    24,
                    BlendMode.ADDITIVE
            );

            for (int ringIdx = 0; ringIdx < 3; ringIdx++) {
                float rt = Math.clamp((t - ringIdx * 0.14f) / 0.72f, 0.0f, 1.0f);
                if (rt <= 0.0f || rt >= 1.0f) {
                    continue;
                }
                float rAlpha = (1.0f - rt) * fade;
                float ringR = 0.36f + rt * (0.58f + ringIdx * 0.12f);
                double ry = baseY + climb * (0.55 + ringIdx * 0.22);
                float rot = t * 4.5f + ringIdx * 1.1f;

                batch3D.drawHaloRing(
                        x, ry, z,
                        ringR, 0.14f,
                        ColorUtil.withAlpha(accent, rAlpha * 0.65f),
                        ColorUtil.withAlpha(accent, 0.0f),
                        32, rot, BlendMode.ADDITIVE
                );
                batch3D.drawCircleOutline(x, ry, z, ringR, ColorUtil.withAlpha(accentBright, rAlpha * 0.92f), 32, rot, 2.0f, BlendMode.ADDITIVE);
            }

            for (int k = 0; k < 7; k++) {
                float orbProgress = Math.max(0.0f, t - k * 0.042f);
                double angle = orbProgress * Math.PI * 5.6 + k * 0.90;
                double orbitR = 0.48 * (1.0 - k * 0.06);
                double oy = y - k * 0.18;
                double ox = x + Math.cos(angle) * orbitR;
                double oz = z + Math.sin(angle) * orbitR;
                float orbSize = (0.085f - k * 0.008f) * (0.45f + 0.55f * fade);
                int orbColor = ColorUtil.lerp(accentBright, accent, k / 6.0f);
                spheres.drawSphere(ox, oy, oz, orbSize, ColorUtil.withAlpha(orbColor, fade * 0.95f), 1.8f, BlendMode.ADDITIVE);
            }
        }
    }

    private static void renderBolts(SphereBatch3D spheres, RenderBatch3D batch3D, long now, int accent, int accentBright) {
        for (int i = 0; i < MAX_BOLTS; i++) {
            if (!BOLT_ACTIVE[i]) {
                continue;
            }
            float elapsed = (now - BOLT_START_NS[i]) * 1e-9f;
            if (elapsed < 0.0f || elapsed >= BOLT_DURATION) {
                BOLT_ACTIVE[i] = false;
                continue;
            }

            float t = elapsed / BOLT_DURATION;
            float fade = (float) Math.pow(1.0f - t, 1.55);
            float flicker = 0.78f + 0.22f * (float) Math.sin(elapsed * 105.0f);
            float alpha = Math.clamp(fade * flicker, 0.0f, 1.0f);

            int auraColor = ColorUtil.withAlpha(accent, alpha * 0.26f);
            int glowColor = ColorUtil.withAlpha(accent, alpha * 0.72f);
            int coreColor = ColorUtil.withAlpha(0xFFFFFFFF, alpha);

            int baseSeg = i * BOLT_TOTAL_SEGMENTS;
            for (int s = 0; s < BOLT_MAIN_SEGMENTS; s++) {
                int idx = baseSeg + s;
                batch3D.drawLine(SEG_X1[idx], SEG_Y1[idx], SEG_Z1[idx], SEG_X2[idx], SEG_Y2[idx], SEG_Z2[idx], auraColor, auraColor, 10.5f, BlendMode.ADDITIVE);
                batch3D.drawLine(SEG_X1[idx], SEG_Y1[idx], SEG_Z1[idx], SEG_X2[idx], SEG_Y2[idx], SEG_Z2[idx], glowColor, glowColor, 5.4f, BlendMode.ADDITIVE);
                batch3D.drawLine(SEG_X1[idx], SEG_Y1[idx], SEG_Z1[idx], SEG_X2[idx], SEG_Y2[idx], SEG_Z2[idx], coreColor, coreColor, 2.2f, BlendMode.ADDITIVE);
            }
            for (int b = BOLT_MAIN_SEGMENTS; b < BOLT_TOTAL_SEGMENTS; b++) {
                int idx = baseSeg + b;
                batch3D.drawLine(SEG_X1[idx], SEG_Y1[idx], SEG_Z1[idx], SEG_X2[idx], SEG_Y2[idx], SEG_Z2[idx], ColorUtil.withAlpha(accent, alpha * 0.45f), ColorUtil.withAlpha(accent, alpha * 0.16f), 4.8f, BlendMode.ADDITIVE);
                batch3D.drawLine(SEG_X1[idx], SEG_Y1[idx], SEG_Z1[idx], SEG_X2[idx], SEG_Y2[idx], SEG_Z2[idx], ColorUtil.withAlpha(0xFFFFFFFF, alpha * 0.92f), ColorUtil.withAlpha(accentBright, alpha * 0.45f), 1.7f, BlendMode.ADDITIVE);
            }

            double bx = BOLT_BASE_X[i];
            double by = BOLT_BASE_Y[i] + 0.03;
            double bz = BOLT_BASE_Z[i];
            float waveRadius = 0.28f + (1.0f - (1.0f - t) * (1.0f - t)) * 2.55f;
            batch3D.drawHaloRing(bx, by, bz, waveRadius, 0.24f, ColorUtil.withAlpha(accent, alpha * 0.78f), ColorUtil.withAlpha(accent, 0.0f), 40, 0.0f, BlendMode.ADDITIVE);
            batch3D.drawCircleOutline(bx, by + 0.002, bz, waveRadius, ColorUtil.withAlpha(0xFFFFFFFF, alpha * 0.88f), 40, 2.2f, BlendMode.ADDITIVE);
            if (t < 0.42f) {
                float flashScale = 1.0f - (t / 0.42f);
                spheres.drawSphere(bx, by + 0.16, bz, 0.56f * flashScale, ColorUtil.withAlpha(0xFFFFFFFF, flashScale * 0.95f), 2.2f, BlendMode.ADDITIVE);
            }
        }
    }

    private static void renderBurstParticles(SphereBatch3D spheres, float dt, int accent, int accentBright) {
        float drag = (float) Math.pow(0.24, dt);
        for (int i = 0; i < MAX_BURST_PARTICLES; i++) {
            if (!PARTICLE_ACTIVE[i]) {
                continue;
            }
            float age = PARTICLE_AGE[i] + dt;
            float maxAge = PARTICLE_MAX_AGE[i];
            if (age >= maxAge) {
                PARTICLE_ACTIVE[i] = false;
                continue;
            }
            PARTICLE_AGE[i] = age;

            PARTICLE_VY[i] -= 6.8f * dt;
            PARTICLE_VX[i] *= drag;
            PARTICLE_VY[i] *= drag;
            PARTICLE_VZ[i] *= drag;

            PARTICLE_X[i] += PARTICLE_VX[i] * dt;
            PARTICLE_Y[i] += PARTICLE_VY[i] * dt;
            PARTICLE_Z[i] += PARTICLE_VZ[i] * dt;

            float t = age / maxAge;
            float fade = 1.0f - (t * t);
            int startCol = PARTICLE_CORE_WHITE[i] ? 0xFFFFFFFF : accentBright;
            int color = ColorUtil.lerp(startCol, accent, Math.min(1.0f, t * 1.3f));
            spheres.drawSphere(
                    PARTICLE_X[i], PARTICLE_Y[i], PARTICLE_Z[i],
                    PARTICLE_RADIUS[i] * (0.45f + 0.60f * (1.0f - t)),
                    ColorUtil.withAlpha(color, fade * 0.98f),
                    1.9f,
                    BlendMode.ADDITIVE
            );
        }
    }

    private static void renderHelices(SphereBatch3D spheres, RenderBatch3D batch3D, long now, int accent, int accentBright) {
        final int steps = 28;
        final double totalHeight = 3.1;
        final double turns = Math.PI * 5.0;

        for (int i = 0; i < MAX_HELIX; i++) {
            if (!HELIX_ACTIVE[i]) {
                continue;
            }
            float elapsed = (now - HELIX_START_NS[i]) * 1e-9f;
            if (elapsed < 0.0f || elapsed >= HELIX_DURATION) {
                HELIX_ACTIVE[i] = false;
                continue;
            }

            float t = elapsed / HELIX_DURATION;
            float fade = t < 0.12f ? (t / 0.12f) : (1.0f - (t - 0.12f) / 0.88f);
            fade = Math.clamp(fade, 0.0f, 1.0f);

            double x = HELIX_X[i];
            double y = HELIX_Y[i] + 0.04;
            double z = HELIX_Z[i];
            float headFraction = Math.min(1.0f, t * 1.35f);
            double spinOffset = t * Math.PI * 3.5;

            int visibleSteps = Math.max(2, Math.round(steps * headFraction));
            double prevAx = x, prevAy = y, prevAz = z;
            double prevBx = x, prevAy2 = y, prevBz = z;
            boolean hasPrev = false;

            for (int s = 0; s <= visibleSteps; s++) {
                float frac = (float) s / steps;
                double radius = 0.62 * (1.0 - frac * 0.25);
                double angle = frac * turns + spinOffset;
                double py = y + frac * totalHeight;

                double ax = x + Math.cos(angle) * radius;
                double az = z + Math.sin(angle) * radius;
                double bx = x - Math.cos(angle) * radius;
                double bz = z - Math.sin(angle) * radius;

                if (hasPrev) {
                    float segFade = fade * (0.35f + 0.65f * (1.0f - Math.abs(headFraction - frac)));
                    int glowA = ColorUtil.withAlpha(accent, segFade * 0.45f);
                    int coreA = ColorUtil.withAlpha(accentBright, segFade * 0.95f);
                    int glowB = ColorUtil.withAlpha(accentBright, segFade * 0.45f);
                    int coreB = ColorUtil.withAlpha(0xFFFFFFFF, segFade * 0.90f);

                    batch3D.drawLine(prevAx, prevAy, prevAz, ax, py, az, glowA, glowA, 5.2f, BlendMode.ADDITIVE);
                    batch3D.drawLine(prevAx, prevAy, prevAz, ax, py, az, coreA, coreA, 2.0f, BlendMode.ADDITIVE);

                    batch3D.drawLine(prevBx, prevAy2, prevBz, bx, py, bz, glowB, glowB, 5.2f, BlendMode.ADDITIVE);
                    batch3D.drawLine(prevBx, prevAy2, prevBz, bx, py, bz, coreB, coreB, 2.0f, BlendMode.ADDITIVE);

                    if ((s & 3) == 0) {
                        int linkCol = ColorUtil.withAlpha(accent, segFade * 0.42f);
                        batch3D.drawLine(ax, py, az, bx, py, bz, linkCol, linkCol, 1.6f, BlendMode.ADDITIVE);
                    }
                }

                prevAx = ax;
                prevAy = py;
                prevAz = az;
                prevBx = bx;
                prevAy2 = py;
                prevBz = bz;
                hasPrev = true;
            }

            spheres.drawSphere(prevAx, prevAy, prevAz, 0.11f * fade, ColorUtil.withAlpha(0xFFFFFFFF, fade), 2.0f, BlendMode.ADDITIVE);
            spheres.drawSphere(prevBx, prevAy2, prevBz, 0.11f * fade, ColorUtil.withAlpha(accentBright, fade), 2.0f, BlendMode.ADDITIVE);
            batch3D.drawHaloRing(x, y, z, 0.58f + t * 0.35f, 0.16f, ColorUtil.withAlpha(accent, fade * 0.55f), ColorUtil.withAlpha(accent, 0.0f), 32, (float) spinOffset, BlendMode.ADDITIVE);
        }
    }

    private static void renderNovas(SphereBatch3D spheres, RenderBatch3D batch3D, long now, int accent, int accentBright) {
        for (int i = 0; i < MAX_NOVAS; i++) {
            if (!NOVA_ACTIVE[i]) {
                continue;
            }
            float elapsed = (now - NOVA_START_NS[i]) * 1e-9f;
            if (elapsed < 0.0f || elapsed >= NOVA_DURATION) {
                NOVA_ACTIVE[i] = false;
                continue;
            }

            float t = elapsed / NOVA_DURATION;
            float ease = 1.0f - (float) Math.pow(1.0f - t, 3.0);
            float fade = (float) Math.pow(1.0f - t, 1.45);

            double x = NOVA_X[i];
            double y = NOVA_Y[i] + 0.03;
            double z = NOVA_Z[i];

            float waveRadius = 0.25f + ease * 3.6f;
            batch3D.drawHaloRing(x, y, z, waveRadius, 0.34f, ColorUtil.withAlpha(accent, fade * 0.85f), ColorUtil.withAlpha(accent, 0.0f), 48, 0.0f, BlendMode.ADDITIVE);
            batch3D.drawRing(x, y + 0.002, z, Math.max(0.05f, waveRadius - 0.14f), waveRadius, ColorUtil.withAlpha(accent, 0.0f), ColorUtil.withAlpha(accentBright, fade * 0.92f), 48, 0.0f, BlendMode.ADDITIVE);
            batch3D.drawCircleOutline(x, y + 0.003, z, waveRadius, ColorUtil.withAlpha(0xFFFFFFFF, fade * 0.95f), 48, 2.4f, BlendMode.ADDITIVE);

            if (t > 0.14f) {
                float t2 = (t - 0.14f) / 0.86f;
                float ease2 = 1.0f - (float) Math.pow(1.0f - t2, 2.6);
                float fade2 = (1.0f - t2);
                float wave2 = 0.20f + ease2 * 2.4f;
                batch3D.drawHaloRing(x, y + 0.004, z, wave2, 0.20f, ColorUtil.withAlpha(accentBright, fade2 * 0.65f), ColorUtil.withAlpha(accent, 0.0f), 40, 0.0f, BlendMode.ADDITIVE);
                batch3D.drawCircleOutline(x, y + 0.005, z, wave2, ColorUtil.withAlpha(accentBright, fade2 * 0.80f), 40, 1.8f, BlendMode.ADDITIVE);
            }

            float beamRadius = 0.42f * (1.0f - t * 0.55f);
            float beamAlpha = (float) Math.pow(1.0f - t, 1.8);
            batch3D.drawVerticalGlowRing(x, y, z, beamRadius, 7.2f * (1.0f - t * 0.25f), ColorUtil.withAlpha(accent, beamAlpha * 0.68f), ColorUtil.withAlpha(accent, 0.0f), 32, BlendMode.ADDITIVE);
            batch3D.drawVerticalGlowRing(x, y, z, beamRadius * 0.42f, 6.4f * (1.0f - t * 0.25f), ColorUtil.withAlpha(0xFFFFFFFF, beamAlpha * 0.72f), ColorUtil.withAlpha(accentBright, 0.0f), 24, BlendMode.ADDITIVE);

            if (t < 0.35f) {
                float flash = 1.0f - (t / 0.35f);
                spheres.drawSphere(x, y + 0.22, z, 0.55f * flash, ColorUtil.withAlpha(0xFFFFFFFF, flash), 2.2f, BlendMode.ADDITIVE);
            }
        }
    }

    private static void clearAll() {
        DEAD_TRACKED.clear();
        CORPSES.clear();
        POOF_ZONES.clear();
        for (int i = 0; i < MAX_SOULS; i++) SOUL_ACTIVE[i] = false;
        for (int i = 0; i < MAX_BOLTS; i++) BOLT_ACTIVE[i] = false;
        for (int i = 0; i < MAX_BURST_PARTICLES; i++) PARTICLE_ACTIVE[i] = false;
        for (int i = 0; i < MAX_HELIX; i++) HELIX_ACTIVE[i] = false;
        for (int i = 0; i < MAX_NOVAS; i++) NOVA_ACTIVE[i] = false;
    }

    private static final class CorpseEffect {
        double x;
        double y;
        double z;
        double vx;
        double vy;
        double vz;
        final double knockX;
        final double knockZ;
        final float bodyYaw;
        final float centerOffset;
        final LivingEntityRenderer<?, ?, ?> renderer;
        final EntityModel<?> model;
        final LivingEntityRenderState renderState;
        final Identifier texture;
        final boolean isPlayer;
        final String mode;
        final float fallDir;
        final float speedSeed;
        final int accentRgb;
        final long startNs;
        final float durationSec;
        long lastStepNs = 0L;
        float extraYaw = 0.0f;
        float pitchTilt = 0.0f;
        float rollTilt = 0.0f;
        float angVelYaw = 0.0f;
        float angVelPitch = 0.0f;
        float angVelRoll = 0.0f;
        boolean shattered = false;

        CorpseEffect(double x, double y, double z, double knockX, double knockZ,
                     float bodyYaw, float centerOffset,
                     LivingEntityRenderer<?, ?, ?> renderer, EntityModel<?> model,
                     LivingEntityRenderState renderState, Identifier texture, boolean isPlayer,
                     String mode, float fallDir, float speedSeed, int accentRgb,
                     long startNs, float durationSec) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.knockX = knockX;
            this.knockZ = knockZ;
            this.bodyYaw = bodyYaw;
            this.centerOffset = centerOffset;
            this.renderer = renderer;
            this.model = model;
            this.renderState = renderState;
            this.texture = texture;
            this.isPlayer = isPlayer;
            this.mode = mode;
            this.fallDir = fallDir;
            this.speedSeed = speedSeed;
            this.accentRgb = accentRgb;
            this.startNs = startNs;
            this.durationSec = durationSec;
        }
    }
}
