package org.itzmr.nebulavisuals.mixin.client;

import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.GpuDevice;
import com.mojang.blaze3d.systems.RenderSystem;
import me.itzmr.nebulavisuals.config.ThemeManager;
import com.mojang.blaze3d.textures.AddressMode;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.TextureFormat;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.GlSampler;
import net.minecraft.client.gl.GpuSampler;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.SplashOverlay;
import net.minecraft.client.resource.metadata.TextureResourceMetadata;
import net.minecraft.client.texture.GlTexture;
import net.minecraft.client.texture.MipmapStrategy;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.texture.ReloadableTexture;
import net.minecraft.client.texture.TextureContents;
import net.minecraft.client.texture.TextureManager;
import net.minecraft.resource.ResourceManager;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.ColorHelper;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.opengl.EXTTextureFilterAnisotropic;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL33C;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.io.IOException;
import java.io.InputStream;
import java.util.OptionalDouble;

/**
 * Заменяет экран загрузки Mojang Studios ({@link SplashOverlay}) на фирменный экран загрузки
 * Nebula Visuals: тёмно-индиго фон {@code #1B183B}, квадратный логотип {@code 1:1}
 * {@code nebulavisuals:png/loading.png} ({@code 3000x3000}) с анизотропными мипмапами и
 * векторно-чётким круговым индикатором прогресса плотно под логотипом с общим центрированием.
 */
@Mixin(SplashOverlay.class)
public class SplashOverlayMixin {
    @Unique private static final int NEBULA_BG_ARGB = 0xFF1B183B;
    @Unique private static final String LOADING_RESOURCE_PATH = "/assets/nebulavisuals/png/loading.png";
    @Unique private static final Identifier NEBULA_LOADING_TEX = Identifier.of("nebulavisuals", "png/loading.png");
    @Unique private static final Identifier NEBULA_SPINNER_TEX = Identifier.of("nebulavisuals", "nebula_splash_spinner");

    // Визуальные границы непрозрачной части 3000x3000 в loading.png (top=696, bottom=1998)
    @Unique private static final float LOGO_VISUAL_TOP_FRAC = 0.232f;
    @Unique private static final float LOGO_VISUAL_BOTTOM_FRAC = 0.666f;

    @Unique private static NebulaSpinnerTexture spinnerTexture;
    @Unique private static int currentSpinnerTexPx = 0;
    @Unique private static float lastRenderedProgress = -1.0f;
    @Unique private static int lastSpinnerDrawSize = -1;

    @Shadow private float progress;
    @Shadow private long reloadCompleteTime;

    @Inject(method = "render", at = @At("TAIL"))
    private void nebulavisuals$invalidateBlurAfterSplash(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (this.reloadCompleteTime > -1L) {
            ThemeManager.invalidateBlur();
        }
    }

    @Inject(method = "init", at = @At("TAIL"))
    private static void nebulavisuals$registerLoadingLogo(TextureManager textureManager, CallbackInfo ci) {
        textureManager.registerTexture(NEBULA_LOADING_TEX, new NebulaLoadingTexture());
        ensureSpinnerRegistered(textureManager, 64);
    }

    @Inject(method = "method_35733", at = @At("HEAD"), cancellable = true)
    private static void nebulavisuals$overrideBrandBackground(CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(NEBULA_BG_ARGB);
    }

    @Redirect(
            method = "render",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/DrawContext;drawTexture(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/util/Identifier;IIFFIIIIIII)V",
                    ordinal = 0
            )
    )
    private void nebulavisuals$skipLeftMojangHalf(DrawContext context, RenderPipeline pipeline, Identifier sprite,
                                                  int x, int y, float u, float v,
                                                  int width, int height,
                                                  int regionWidth, int regionHeight,
                                                  int textureWidth, int textureHeight, int color) {
        // Левая половина логотипа Mojang отключена
    }

    @Redirect(
            method = "render",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/DrawContext;drawTexture(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/util/Identifier;IIFFIIIIIII)V",
                    ordinal = 1
            )
    )
    private void nebulavisuals$drawNebulaLoadingLogo(DrawContext context, RenderPipeline pipeline, Identifier sprite,
                                                     int x, int y, float u, float v,
                                                     int width, int height,
                                                     int regionWidth, int regionHeight,
                                                     int textureWidth, int textureHeight, int color) {
        int screenW = context.getScaledWindowWidth();
        int screenH = context.getScaledWindowHeight();

        // Строгий квадрат 1:1 для логотипа 3000x3000 с целыми координатами
        int logoSize = computeLogoSize(screenW, screenH);
        int logoX = (screenW - logoSize) / 2;
        int logoY = computeLogoY(screenH, logoSize);

        int tintedColor = (color & 0xFF000000) | 0x00FFFFFF;
        context.drawTexture(
                RenderPipelines.GUI_TEXTURED,
                NEBULA_LOADING_TEX,
                logoX, logoY,
                0.0f, 0.0f,
                logoSize, logoSize,
                logoSize, logoSize,
                tintedColor
        );
    }

    @Inject(method = "renderProgressBar", at = @At("HEAD"), cancellable = true)
    private void nebulavisuals$renderCircularProgress(DrawContext context,
                                                      int minX, int minY, int maxX, int maxY,
                                                      float opacity, CallbackInfo ci) {
        ci.cancel();

        float alpha = MathHelper.clamp(opacity, 0.0f, 1.0f);
        if (alpha <= 0.01f) {
            return;
        }

        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.getTextureManager() == null || client.getWindow() == null) {
            return;
        }

        int screenW = context.getScaledWindowWidth();
        int screenH = context.getScaledWindowHeight();
        int logoSize = computeLogoSize(screenW, screenH);
        int logoY = computeLogoY(screenH, logoSize);

        float ringRadius = logoSize * 0.068f;
        float strokeWidth = Math.max(1.8f, logoSize * 0.011f);
        float ringOuterRadius = ringRadius + strokeWidth * 0.5f;
        float gap = logoSize * 0.05f;
        float ringCenterY = logoY + logoSize * LOGO_VISUAL_BOTTOM_FRAC + gap + ringOuterRadius;

        float padPx = 2.0f;
        int drawSize = Math.max(12, Math.round((ringOuterRadius + padPx) * 2.0f));

        double guiScale = Math.max(1.0, client.getWindow().getScaleFactor());
        int texPx = Math.max(24, Math.min(512, (int) Math.round(drawSize * guiScale)));

        ensureSpinnerRegistered(client.getTextureManager(), texPx);
        if (spinnerTexture == null || spinnerTexture.getImage() == null) {
            return;
        }

        float clampedProgress = MathHelper.clamp(this.progress, 0.0f, 1.0f);
        if (lastRenderedProgress < 0.0f
                || lastSpinnerDrawSize != drawSize
                || Math.abs(clampedProgress - lastRenderedProgress) >= 0.002f) {
            redrawSpinnerImage(spinnerTexture.getImage(), texPx, clampedProgress, ringRadius, strokeWidth, drawSize);
            spinnerTexture.upload();
            lastRenderedProgress = clampedProgress;
            lastSpinnerDrawSize = drawSize;
        }

        int ringX = Math.round((screenW - drawSize) * 0.5f);
        int ringY = Math.round(ringCenterY - drawSize * 0.5f);

        context.drawTexture(
                RenderPipelines.GUI_TEXTURED,
                NEBULA_SPINNER_TEX,
                ringX, ringY,
                0.0f, 0.0f,
                drawSize, drawSize,
                drawSize, drawSize,
                ColorHelper.getWhite(alpha)
        );
    }

    @Unique
    private static int computeLogoSize(int screenW, int screenH) {
        return Math.max(72, Math.round(Math.min(screenW, screenH) * 0.34f));
    }

    @Unique
    private static int computeLogoY(int screenH, int logoSize) {
        float visualH = (LOGO_VISUAL_BOTTOM_FRAC - LOGO_VISUAL_TOP_FRAC) * logoSize;
        float ringRadius = logoSize * 0.068f;
        float strokeWidth = Math.max(1.8f, logoSize * 0.011f);
        float ringDiameter = (ringRadius + strokeWidth * 0.5f) * 2.0f;
        float gap = logoSize * 0.05f;
        float totalCompH = visualH + gap + ringDiameter;
        float compTopY = (screenH - totalCompH) * 0.5f;
        return Math.round(compTopY - LOGO_VISUAL_TOP_FRAC * logoSize);
    }

    @Unique
    private static void ensureSpinnerRegistered(TextureManager textureManager, int texPx) {
        if (spinnerTexture == null || spinnerTexture.getImage() == null || currentSpinnerTexPx != texPx) {
            if (spinnerTexture != null) {
                spinnerTexture.close();
            }
            spinnerTexture = new NebulaSpinnerTexture(texPx);
            currentSpinnerTexPx = texPx;
            lastRenderedProgress = -1.0f;
            lastSpinnerDrawSize = -1;
            textureManager.registerTexture(NEBULA_SPINNER_TEX, spinnerTexture);
        }
    }

    @Unique
    private static void redrawSpinnerImage(NativeImage image, int texPx, float progress,
                                           float ringRadius, float strokeWidth, int drawSize) {
        float center = texPx * 0.5f;
        float scale = (float) texPx / drawSize;
        float radius = ringRadius * scale;
        float halfStroke = (strokeWidth * 0.5f) * scale;
        // Узкое сглаживание (0.75 физического пикселя) для бритвенно чёткого векторного края без мыла
        float aaWidth = 0.75f;

        float sweep = progress * ((float) Math.PI * 2.0f);
        float startCapX = 0.0f;
        float startCapY = -radius;
        float endCapX = (float) Math.sin(sweep) * radius;
        float endCapY = -(float) Math.cos(sweep) * radius;

        for (int py = 0; py < texPx; py++) {
            float dy = (py + 0.5f) - center;
            for (int px = 0; px < texPx; px++) {
                float dx = (px + 0.5f) - center;
                float dist = (float) Math.hypot(dx, dy);
                float ringSdf = Math.abs(dist - radius) - halfStroke;
                float ringCov = MathHelper.clamp(0.5f - ringSdf / aaWidth, 0.0f, 1.0f);

                if (ringCov <= 0.001f && progress <= 0.001f) {
                    image.setColorArgb(px, py, 0);
                    continue;
                }

                float arcCov = 0.0f;
                if (progress >= 0.999f) {
                    arcCov = ringCov;
                } else if (progress > 0.001f) {
                    double angle = Math.atan2(dx, -dy);
                    if (angle < 0.0) {
                        angle += Math.PI * 2.0;
                    }
                    float bodyCov = angle <= sweep ? ringCov : 0.0f;
                    float cap1Sdf = (float) Math.hypot(dx - startCapX, dy - startCapY) - halfStroke;
                    float cap2Sdf = (float) Math.hypot(dx - endCapX, dy - endCapY) - halfStroke;
                    float cap1Cov = MathHelper.clamp(0.5f - cap1Sdf / aaWidth, 0.0f, 1.0f);
                    float cap2Cov = MathHelper.clamp(0.5f - cap2Sdf / aaWidth, 0.0f, 1.0f);
                    arcCov = Math.max(bodyCov, Math.max(cap1Cov, cap2Cov));
                }

                float fgAlpha = arcCov;
                float bgAlpha = ringCov * 0.16f;
                float combinedAlpha = fgAlpha + bgAlpha * (1.0f - fgAlpha);
                int a = MathHelper.clamp(Math.round(combinedAlpha * 255.0f), 0, 255);
                image.setColorArgb(px, py, a == 0 ? 0 : ColorHelper.getArgb(a, 255, 255, 255));
            }
        }
    }

    @Unique
    private static final class NebulaSpinnerTexture extends NativeImageBackedTexture {
        NebulaSpinnerTexture(int sizePx) {
            super(() -> "nebula_splash_spinner_" + sizePx, sizePx, sizePx, false);
            this.sampler = RenderSystem.getSamplerCache().get(
                    AddressMode.CLAMP_TO_EDGE,
                    AddressMode.CLAMP_TO_EDGE,
                    FilterMode.LINEAR,
                    FilterMode.LINEAR,
                    false
            );
        }
    }

    @Unique
    private static final class NebulaLoadingTexture extends ReloadableTexture {
        private GpuSampler customSampler;

        NebulaLoadingTexture() {
            super(NEBULA_LOADING_TEX);
        }

        @Override
        public void close() {
            if (this.customSampler != null) {
                if (this.sampler == this.customSampler) {
                    this.sampler = RenderSystem.getSamplerCache().get(FilterMode.LINEAR, true);
                }
                this.customSampler.close();
                this.customSampler = null;
            }
            super.close();
        }

        @Override
        public void reload(TextureContents contents) {
            super.reload(contents);

            GpuDevice device = RenderSystem.getDevice();
            int maxAniso = 1;
            if (GL.getCapabilities().GL_EXT_texture_filter_anisotropic) {
                float hwMax = GL11.glGetFloat(EXTTextureFilterAnisotropic.GL_MAX_TEXTURE_MAX_ANISOTROPY_EXT);
                maxAniso = Math.max(1, Math.min(16, Math.round(hwMax)));
            }

            if (this.customSampler != null) {
                this.customSampler.close();
            }
            this.customSampler = device.createSampler(
                    AddressMode.CLAMP_TO_EDGE,
                    AddressMode.CLAMP_TO_EDGE,
                    FilterMode.LINEAR,
                    FilterMode.LINEAR,
                    maxAniso,
                    OptionalDouble.empty()
            );
            if (this.customSampler instanceof GlSampler glSampler && !glSampler.isClosed()) {
                GL33C.glSamplerParameterf(glSampler.getSamplerId(), GL14.GL_TEXTURE_LOD_BIAS, -0.75f);
            }
            this.sampler = this.customSampler;
        }

        @Override
        protected void load(NativeImage image) {
            GpuDevice device = RenderSystem.getDevice();
            this.close();
            int w = Math.max(1, image.getWidth());
            int h = Math.max(1, image.getHeight());
            int mipLevels = Math.max(1, 32 - Integer.numberOfLeadingZeros(Math.min(w, h)));

            this.glTexture = device.createTexture(
                    this.getId()::toString,
                    5,
                    TextureFormat.RGBA8,
                    w, h, 1, mipLevels
            );
            this.glTextureView = device.createTextureView(this.glTexture);
            device.createCommandEncoder().writeToTexture(this.glTexture, image);

            if (this.glTexture instanceof GlTexture glTex && !glTex.isClosed()) {
                int prevTex = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
                GlStateManager._bindTexture(glTex.getGlId());
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_BASE_LEVEL, 0);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LEVEL, mipLevels - 1);
                GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR_MIPMAP_LINEAR);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
                GL11.glTexParameterf(GL11.GL_TEXTURE_2D, GL14.GL_TEXTURE_LOD_BIAS, -0.75f);
                if (GL.getCapabilities().GL_EXT_texture_filter_anisotropic) {
                    float maxAniso = GL11.glGetFloat(EXTTextureFilterAnisotropic.GL_MAX_TEXTURE_MAX_ANISOTROPY_EXT);
                    GL11.glTexParameterf(GL11.GL_TEXTURE_2D, EXTTextureFilterAnisotropic.GL_TEXTURE_MAX_ANISOTROPY_EXT, Math.min(16.0f, maxAniso));
                }
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
                GlStateManager._bindTexture(prevTex);
            }
        }

        @Override
        public TextureContents loadContents(ResourceManager manager) throws IOException {
            try (InputStream stream = SplashOverlayMixin.class.getResourceAsStream(LOADING_RESOURCE_PATH)) {
                if (stream != null) {
                    return new TextureContents(
                            NativeImage.read(stream),
                            new TextureResourceMetadata(true, true, MipmapStrategy.MEAN, 0.0f)
                    );
                }
            }
            return TextureContents.load(manager, NEBULA_LOADING_TEX);
        }
    }
}
