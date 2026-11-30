package me.itzmr.nebulavisuals.render.visuals;

import com.mojang.blaze3d.systems.RenderSystem;
import me.itzmr.nebulavisuals.module.ModuleManager;
import me.itzmr.nebulavisuals.module.visuals.SixteenBitModule;
import me.itzmr.nebulavisuals.render.engine2d.screen.ClickGuiScreen;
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
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.locks.LockSupport;

/**
 * Пост-процессинг рендерер ретро-модуля {@link SixteenBitModule}:
 * <ul>
 *   <li>Квантует экран игры в классическую 16-цветную EGA/VGA палитру Windows 3.0 / 3.1
 *       с упорядоченным дизерингом Байера 4x4 и пониженным виртуальным разрешением;</li>
 *   <li>При включённой настройке {@code Lag Simulation} имитирует рваный фреймрейт старого ПК
 *       (~8–14 FPS с редкими микрофризами).</li>
 * </ul>
 */
public final class SixteenBitRenderer {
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

    private static long nextAllowedFrameNs = 0L;

    private SixteenBitRenderer() {}

    /**
     * Эмулирует низкий и рваный FPS (~8–14 FPS + редкие микрофризы) вне меню ClickGUI.
     */
    public static void applyLagSimulation(MinecraftClient client) {
        SixteenBitModule module = ModuleManager.getSixteenBitModule();
        if (module == null || !module.isEnabled() || !Boolean.TRUE.equals(module.lagSimulation.getValue())) {
            nextAllowedFrameNs = 0L;
            return;
        }
        if (client == null || client.world == null || client.player == null
                || client.currentScreen instanceof ClickGuiScreen) {
            nextAllowedFrameNs = 0L;
            return;
        }
        long now = System.nanoTime();
        if (nextAllowedFrameNs != 0L && now < nextAllowedFrameNs) {
            long waitNs = Math.min(nextAllowedFrameNs - now, 280_000_000L);
            if (waitNs > 500_000L) {
                LockSupport.parkNanos(waitNs);
            }
            now = System.nanoTime();
        }

        // Рваный фреймтайм: обычно 72..125 мс (8..14 FPS), с вероятностью 12% — микрофриз 175..260 мс
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        long frameDelayMs = rng.nextFloat() < 0.12f
                ? rng.nextLong(175L, 260L)
                : rng.nextLong(72L, 126L);
        nextAllowedFrameNs = now + frameDelayMs * 1_000_000L;
    }

    public static void render(MinecraftClient client) {
        if (!RenderSystem.isOnRenderThread() || client == null || client.getWindow() == null || client.world == null) {
            return;
        }
        SixteenBitModule module = ModuleManager.getSixteenBitModule();
        if (module == null || !module.isEnabled()) {
            return;
        }
        if (client.getFramebuffer() == null
                || !(client.getFramebuffer().getColorAttachment() instanceof GlTexture colorGlTex)) {
            return;
        }

        int mainColorTex = colorGlTex.getGlId();
        int winW = client.getWindow().getFramebufferWidth();
        int winH = client.getWindow().getFramebufferHeight();
        int texW = colorGlTex.getWidth(0);
        int texH = colorGlTex.getHeight(0);
        int fbW = texW > 0 ? texW : winW;
        int fbH = texH > 0 ? texH : winH;
        if (mainColorTex <= 0 || fbW <= 0 || fbH <= 0) {
            return;
        }

        if (!initialized) {
            initGlResources();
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

            // На F11/ресайзе перепривязываем mainColorTex даже если OpenGL переиспользовал прежний GL ID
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

            // 1. Быстрая копия текущего буфера мира в copyFbo
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, mainReadFbo);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, copyFbo);
            GL30.glBlitFramebuffer(0, 0, fbW, fbH, 0, 0, fbW, fbH, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);

            // 2. Проход пост-процессинга Windows 3.1 VGA 16-color dithering обратно в буфер мира (до HUD/GUI)
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, mainDrawFbo);
            GL11.glViewport(0, 0, fbW, fbH);

            // Лёгкое понижение виртуального разрешения до ~240–280px по вертикали (стиль VGA 1992 года)
            float pixelSize = Math.max(2.0f, fbH / 260.0f);

            shader.bind();
            shader.setUniform1i("uScreenTex", 0);
            shader.setUniform2f("uResolution", fbW, fbH);
            shader.setUniform1f("uPixelSize", pixelSize);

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
        shader = ShaderProgram.fromResources(
                "/assets/nebulavisuals/shaders/sixteen_bit.vsh",
                "/assets/nebulavisuals/shaders/sixteen_bit.fsh"
        );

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
        initialized = true;
    }

    private static boolean ensureBufferSize(int width, int height) {
        if (copyFbo != 0 && bufWidth == width && bufHeight == height) {
            return false;
        }
        if (copyTex != 0) {
            GL11.glDeleteTextures(copyTex);
        }
        if (copyFbo != 0) {
            GL30.glDeleteFramebuffers(copyFbo);
        }

        bufWidth = width;
        bufHeight = height;

        copyTex = GL11.glGenTextures();
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, copyTex);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, width, height, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, 0L);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);

        copyFbo = GL30.glGenFramebuffers();
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, copyFbo);
        GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, copyTex, 0);
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
        return true;
    }
}
