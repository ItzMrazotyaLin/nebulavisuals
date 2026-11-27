package org.itzmr.nebulavisuals.mixin.client;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.textures.GpuTextureView;
import me.itzmr.nebulavisuals.module.visuals.CustomEnchantModule;
import me.itzmr.nebulavisuals.render.visuals.CustomEnchantGlintHelper;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.RenderSetup;
import org.joml.Vector4fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.HashMap;
import java.util.Map;

/**
 * Перехватывает {@link RenderLayer#draw} для слоёв перелива зачарования ({@link RenderPipelines#GLINT}):
 * подставляет обесцвеченную текстуру блика и цвет модуля {@link CustomEnchantModule}
 * для брони, предметов в руках и предметов в инвентаре (включая режим {@code Static} в {@code AnimationsCulling}).
 */
@Mixin(RenderLayer.class)
public abstract class RenderLayerMixin {
    @Shadow
    public abstract RenderPipeline getRenderPipeline();

    @ModifyArg(
            method = "draw(Lnet/minecraft/client/render/BuiltBuffer;)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gl/DynamicUniforms;write(Lorg/joml/Matrix4fc;Lorg/joml/Vector4fc;Lorg/joml/Vector3fc;Lorg/joml/Matrix4fc;)Lcom/mojang/blaze3d/buffers/GpuBufferSlice;"
            ),
            index = 1,
            require = 0
    )
    private Vector4fc nebulavisuals$tintGlintColorModulator(Vector4fc originalColor) {
        if (this.getRenderPipeline() == RenderPipelines.GLINT && CustomEnchantModule.shouldOverrideGlint()) {
            float alpha = originalColor != null ? originalColor.w() : 1.0f;
            return CustomEnchantModule.createGlintColorModulator(alpha);
        }
        return originalColor;
    }

    @Redirect(
            method = "draw(Lnet/minecraft/client/render/BuiltBuffer;)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/render/RenderSetup;resolveTextures()Ljava/util/Map;"
            ),
            require = 0
    )
    private Map<String, RenderSetup.Texture> nebulavisuals$swapGrayscaleGlintTexture(RenderSetup setup) {
        Map<String, RenderSetup.Texture> resolved = setup.resolveTextures();
        if (this.getRenderPipeline() != RenderPipelines.GLINT || !CustomEnchantModule.shouldOverrideGlint()) {
            return resolved;
        }
        RenderSetup.Texture sampler0 = resolved.get("Sampler0");
        if (sampler0 == null) {
            return resolved;
        }
        boolean armorEntityGlint = (Object) this == RenderLayers.armorEntityGlint();
        GpuTextureView grayView = CustomEnchantGlintHelper.getGrayscaleGlintView(armorEntityGlint);
        if (grayView == null) {
            return resolved;
        }
        Map<String, RenderSetup.Texture> copy = new HashMap<>(resolved);
        copy.put("Sampler0", new RenderSetup.Texture(grayView, sampler0.sampler()));
        return copy;
    }
}
