package me.itzmr.nebulavisuals.render.engine2d.screen;

import me.itzmr.nebulavisuals.config.ClientSettings;
import me.itzmr.nebulavisuals.config.LocalizationManager;
import me.itzmr.nebulavisuals.config.LocalizationManager.TitleShaderPreset;
import me.itzmr.nebulavisuals.render.engine2d.shader.ShaderProgram;
import me.itzmr.nebulavisuals.render.engine2d.util.GlStateTracker;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.GlTexture;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.system.MemoryStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.FloatBuffer;
import java.util.EnumMap;
import java.util.Map;

/**
 * Общий рендерер полноэкранных космических GLSL-фонов для главного меню и вспомогательных экранов
 * с поддержкой 4 пресетов и плавного crossfade-перехода (~0.6 сек).
 */
public final class NebulaSpaceBackground {
    private static final Logger LOGGER = LoggerFactory.getLogger("NebulaSpaceBackground");
    private static final float CROSSFADE_DURATION_SEC = 0.60f;
    private static final GlStateTracker STATE = new GlStateTracker();
    private static final long START_TIME_NS = System.nanoTime();

    private static final Map<TitleShaderPreset, ShaderProgram> SHADERS = new EnumMap<>(TitleShaderPreset.class);
    private static int quadVao = 0;
    private static int quadVbo = 0;
    private static int targetFbo = 0;
    private static boolean initAttempted = false;

    private static TitleShaderPreset activePreset = null;
    private static TitleShaderPreset previousPreset = null;
    private static float crossfadeProgress = 1.0f;
    private static long lastFrameNs = 0L;
    private static float smoothAccentR = -1.0f;
    private static float smoothAccentG = -1.0f;
    private static float smoothAccentB = -1.0f;
    private static float smoothLightMix = -1.0f;

    private NebulaSpaceBackground() {}

    public static boolean draw(MinecraftClient client, int framebufferWidth, int framebufferHeight) {
        if (client == null || client.getWindow() == null || client.getFramebuffer() == null) {
            return false;
        }
        if (!(client.getFramebuffer().getColorAttachment() instanceof GlTexture glTexture) || glTexture.isClosed()) {
            return false;
        }
        int colorTex = glTexture.getGlId();
        if (colorTex <= 0 || !GL11.glIsTexture(colorTex)) {
            return false;
        }

        ensureResources();
        if (SHADERS.isEmpty() || quadVao == 0 || targetFbo == 0) {
            return false;
        }

        TitleShaderPreset desired = LocalizationManager.getTitleShaderPreset();
        long nowNs = System.nanoTime();
        float dt = lastFrameNs == 0L ? 0.0f : Math.clamp((nowNs - lastFrameNs) / 1_000_000_000.0f, 0.0f, 0.05f);
        lastFrameNs = nowNs;

        if (activePreset == null) {
            activePreset = desired;
            previousPreset = desired;
            crossfadeProgress = 1.0f;
        } else if (desired != activePreset) {
            previousPreset = activePreset;
            activePreset = desired;
            crossfadeProgress = 0.0f;
        }

        if (crossfadeProgress < 1.0f) {
            crossfadeProgress = Math.min(1.0f, crossfadeProgress + dt / CROSSFADE_DURATION_SEC);
        }

        ShaderProgram currShader = SHADERS.getOrDefault(activePreset, SHADERS.get(TitleShaderPreset.STARFALL));
        ShaderProgram prevShader = SHADERS.get(previousPreset);
        if (currShader == null) {
            return false;
        }

        int fbW = Math.max(1, framebufferWidth);
        int fbH = Math.max(1, framebufferHeight);
        float timeSec = (float) ((nowNs - START_TIME_NS) / 1_000_000_000.0);
        int accent = NebulaUiHelper.getMenuAccent();
        float targetR = ((accent >> 16) & 0xFF) / 255.0f;
        float targetG = ((accent >> 8) & 0xFF) / 255.0f;
        float targetB = (accent & 0xFF) / 255.0f;
        float targetLight = LocalizationManager.isLightMenuBackground() ? 1.0f : 0.0f;
        if (smoothAccentR < 0.0f) {
            smoothAccentR = targetR;
            smoothAccentG = targetG;
            smoothAccentB = targetB;
            smoothLightMix = targetLight;
        } else {
            float lerp = 1.0f - (float) Math.exp(-8.0f * Math.max(0.0f, dt));
            float lightLerp = 1.0f - (float) Math.exp(-12.0f * Math.max(0.0f, dt));
            smoothAccentR += (targetR - smoothAccentR) * lerp;
            smoothAccentG += (targetG - smoothAccentG) * lerp;
            smoothAccentB += (targetB - smoothAccentB) * lerp;
            if (smoothLightMix < 0.0f) {
                smoothLightMix = targetLight;
            } else {
                smoothLightMix += (targetLight - smoothLightMix) * lightLerp;
            }
        }
        float accentR = smoothAccentR;
        float accentG = smoothAccentG;
        float accentB = smoothAccentB;
        float lightMix = Math.clamp(smoothLightMix, 0.0f, 1.0f);

        STATE.push();
        try {
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, targetFbo);
            GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, colorTex, 0);
            GL11.glViewport(0, 0, fbW, fbH);

            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
            GL11.glDisable(GL11.GL_STENCIL_TEST);
            GL11.glDepthMask(false);
            GL11.glColorMask(true, true, true, true);

            GL30.glBindVertexArray(quadVao);

            boolean blendingCrossfade = crossfadeProgress < 0.999f && prevShader != null && prevShader != currShader;
            if (blendingCrossfade) {
                GL11.glDisable(GL11.GL_BLEND);
                drawPass(prevShader, timeSec, fbW, fbH, accentR, accentG, accentB, lightMix, 1.0f);

                float t = crossfadeProgress;
                float smoothAlpha = t * t * (3.0f - 2.0f * t);
                GL11.glEnable(GL11.GL_BLEND);
                GL14.glBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
                drawPass(currShader, timeSec, fbW, fbH, accentR, accentG, accentB, lightMix, smoothAlpha);
            } else {
                GL11.glDisable(GL11.GL_BLEND);
                drawPass(currShader, timeSec, fbW, fbH, accentR, accentG, accentB, lightMix, 1.0f);
            }

            GL30.glBindVertexArray(0);
            return true;
        } catch (Throwable t) {
            LOGGER.error("Failed to render space shader background", t);
            return false;
        } finally {
            STATE.pop();
        }
    }

    private static void drawPass(ShaderProgram program, float timeSec, int fbW, int fbH,
                                 float accentR, float accentG, float accentB, float lightMix, float alpha) {
        program.bind();
        program.setUniform1f("u_Time", timeSec);
        program.setUniform2f("u_Resolution", (float) fbW, (float) fbH);
        program.setUniform3f("u_AccentColor", accentR, accentG, accentB);
        program.setUniform1f("u_LightMix", lightMix);
        program.setUniform1f("u_Alpha", alpha);
        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 6);
        program.unbind();
    }

    private static void ensureResources() {
        if (initAttempted) {
            return;
        }
        initAttempted = true;
        STATE.push();
        try {
            for (TitleShaderPreset preset : TitleShaderPreset.values()) {
                try {
                    SHADERS.put(preset, ShaderProgram.fromResources(
                            "/assets/nebulavisuals/shaders/fullscreen.vsh",
                            preset.fragmentPath
                    ));
                } catch (Throwable t) {
                    LOGGER.error("Failed to compile title shader {}", preset.fragmentPath, t);
                }
            }
            targetFbo = GL30.glGenFramebuffers();
            quadVao = GL30.glGenVertexArrays();
            quadVbo = GL15.glGenBuffers();

            GL30.glBindVertexArray(quadVao);
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, quadVbo);
            try (MemoryStack stack = MemoryStack.stackPush()) {
                FloatBuffer vertices = stack.floats(
                        -1.0f, -1.0f, 0.0f, 0.0f,
                         1.0f, -1.0f, 1.0f, 0.0f,
                         1.0f,  1.0f, 1.0f, 1.0f,
                        -1.0f, -1.0f, 0.0f, 0.0f,
                         1.0f,  1.0f, 1.0f, 1.0f,
                        -1.0f,  1.0f, 0.0f, 1.0f
                );
                GL15.glBufferData(GL15.GL_ARRAY_BUFFER, vertices, GL15.GL_STATIC_DRAW);
            }
            GL20.glEnableVertexAttribArray(0);
            GL20.glVertexAttribPointer(0, 2, GL11.GL_FLOAT, false, 4 * Float.BYTES, 0);
            GL20.glEnableVertexAttribArray(1);
            GL20.glVertexAttribPointer(1, 2, GL11.GL_FLOAT, false, 4 * Float.BYTES, 2 * Float.BYTES);
            GL30.glBindVertexArray(0);
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, 0);
        } catch (Throwable t) {
            LOGGER.error("Failed to init title shaders", t);
        } finally {
            STATE.pop();
        }
    }
}
