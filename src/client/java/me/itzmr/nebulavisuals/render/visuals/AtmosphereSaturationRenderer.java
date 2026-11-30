package me.itzmr.nebulavisuals.render.visuals;

import com.mojang.blaze3d.systems.RenderSystem;
import me.itzmr.nebulavisuals.module.ModuleManager;
import me.itzmr.nebulavisuals.module.visuals.AtmosphereModule;
import me.itzmr.nebulavisuals.render.engine2d.shader.ShaderProgram;
import me.itzmr.nebulavisuals.render.engine2d.util.GlStateTracker;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.GlTexture;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL33;
import org.lwjgl.system.MemoryStack;

import java.nio.FloatBuffer;

/**
 * Лёгкий полноэкранный пост-шейдер насыщенности цвета ({@code Saturation})
 * для модуля {@link AtmosphereModule}, применяемый строго поверх 3D-мира до HUD и GUI.
 */
public final class AtmosphereSaturationRenderer {
    private static final GlStateTracker STATE_TRACKER = new GlStateTracker();

    private static ShaderProgram shader;
    private static int quadVao = 0;
    private static int quadVbo = 0;
    private static int nearestSampler = 0;

    private static int copyFbo = 0;
    private static int copyTex = 0;
    private static int mainReadFbo = 0;
    private static int mainDrawFbo = 0;
    private static int boundMainTexId = 0;

    private static int bufWidth = 0;
    private static int bufHeight = 0;
    private static boolean initialized = false;
    private static boolean initFailed = false;

    private AtmosphereSaturationRenderer() {}

    public static void render(MinecraftClient client) {
        if (initFailed || !RenderSystem.isOnRenderThread() || client == null || client.getWindow() == null || client.world == null) {
            return;
        }
        AtmosphereModule module = ModuleManager.getAtmosphereModule();
        if (module == null || !module.isEnabled() || !Boolean.TRUE.equals(module.customSaturation.getValue())) {
            return;
        }

        float sat = Math.clamp(module.saturation.getValue().floatValue(), 0.0f, 2.0f);
        if (Math.abs(sat - 1.0f) < 0.002f) {
            return;
        }

        if (client.getFramebuffer() == null
                || !(client.getFramebuffer().getColorAttachment() instanceof GlTexture colorGlTex)
                || colorGlTex.isClosed()) {
            return;
        }

        int mainColorTex = colorGlTex.getGlId();
        int winW = client.getWindow().getFramebufferWidth();
        int winH = client.getWindow().getFramebufferHeight();
        int texW = colorGlTex.getWidth(0);
        int texH = colorGlTex.getHeight(0);
        int fbW = texW > 0 ? texW : winW;
        int fbH = texH > 0 ? texH : winH;
        if (mainColorTex <= 0 || fbW <= 0 || fbH <= 0 || !GL11.glIsTexture(mainColorTex)) {
            return;
        }

        if (!initialized) {
            initGlResources();
        }
        if (initFailed || shader == null || quadVao == 0) {
            return;
        }

        STATE_TRACKER.push();
        try {
            boolean resized = ensureBufferSize(fbW, fbH);

            GL11.glDisable(GL11.GL_BLEND);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
            GL11.glDisable(GL11.GL_STENCIL_TEST);
            GL11.glDisable(GL11.GL_COLOR_LOGIC_OP);
            GL11.glDepthMask(false);
            GL11.glColorMask(true, true, true, true);

            if (resized || boundMainTexId != mainColorTex) {
                GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, mainReadFbo);
                GL30.glFramebufferTexture2D(GL30.GL_READ_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, mainColorTex, 0);
                GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, mainDrawFbo);
                GL30.glFramebufferTexture2D(GL30.GL_DRAW_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, mainColorTex, 0);
                boundMainTexId = mainColorTex;
            } else {
                GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, mainReadFbo);
                GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, mainDrawFbo);
            }

            if (GL30.glCheckFramebufferStatus(GL30.GL_READ_FRAMEBUFFER) != GL30.GL_FRAMEBUFFER_COMPLETE
                    || GL30.glCheckFramebufferStatus(GL30.GL_DRAW_FRAMEBUFFER) != GL30.GL_FRAMEBUFFER_COMPLETE) {
                boundMainTexId = 0;
                return;
            }

            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, mainReadFbo);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, copyFbo);
            GL30.glBlitFramebuffer(0, 0, fbW, fbH, 0, 0, fbW, fbH, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);

            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, mainDrawFbo);
            GL11.glViewport(0, 0, fbW, fbH);

            shader.bind();
            shader.setUniform1i("uScreenTex", 0);
            shader.setUniform1f("uSaturation", sat);

            GL13.glActiveTexture(GL13.GL_TEXTURE0);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, copyTex);
            GL33.glBindSampler(0, nearestSampler);

            GL30.glBindVertexArray(quadVao);
            GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 6);
            GL30.glBindVertexArray(0);
        } finally {
            STATE_TRACKER.pop();
        }
    }

    private static void initGlResources() {
        initialized = true;
        try {
            shader = ShaderProgram.fromResources(
                    "/assets/nebulavisuals/shaders/atmosphere_saturation.vsh",
                    "/assets/nebulavisuals/shaders/atmosphere_saturation.fsh"
            );
        } catch (Throwable t) {
            initFailed = true;
            shader = null;
            return;
        }

        nearestSampler = GL33.glGenSamplers();
        GL33.glSamplerParameteri(nearestSampler, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
        GL33.glSamplerParameteri(nearestSampler, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        GL33.glSamplerParameteri(nearestSampler, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL33.glSamplerParameteri(nearestSampler, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);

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
        GL20.glVertexAttribPointer(0, 2, GL11.GL_FLOAT, false, 4 * Float.BYTES, 0L);
        GL20.glEnableVertexAttribArray(1);
        GL20.glVertexAttribPointer(1, 2, GL11.GL_FLOAT, false, 4 * Float.BYTES, 2L * Float.BYTES);

        GL30.glBindVertexArray(0);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, 0);

        mainReadFbo = GL30.glGenFramebuffers();
        mainDrawFbo = GL30.glGenFramebuffers();
    }

    private static boolean ensureBufferSize(int w, int h) {
        if (copyFbo != 0 && copyTex != 0 && bufWidth == w && bufHeight == h) {
            return false;
        }
        if (copyTex != 0) {
            GL11.glDeleteTextures(copyTex);
        }
        if (copyFbo != 0) {
            GL30.glDeleteFramebuffers(copyFbo);
        }

        bufWidth = w;
        bufHeight = h;

        copyFbo = GL30.glGenFramebuffers();
        copyTex = GL11.glGenTextures();
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, copyTex);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, w, h, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, 0L);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);

        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, copyFbo);
        GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, copyTex, 0);
        return true;
    }
}
