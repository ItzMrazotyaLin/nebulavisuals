package org.itzmr.nebulavisuals.mixin.client;

import me.itzmr.nebulavisuals.module.ModuleManager;
import me.itzmr.nebulavisuals.module.visuals.AtmosphereModule;
import net.minecraft.block.enums.CameraSubmersionType;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.render.fog.FogRenderer;
import net.minecraft.client.world.ClientWorld;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

/**
 * Миксин {@link FogRenderer}: настройка цвета (с плавным межкадровым {@code lerp}-сглаживанием)
 * и дальности атмосферного тумана модуля {@code Atmosphere}.
 */
@Mixin(FogRenderer.class)
public class FogRendererMixin {

    @Unique private static boolean nebulavisuals$hasSmoothedFog = false;
    @Unique private static float nebulavisuals$smoothR = 0.0f;
    @Unique private static float nebulavisuals$smoothG = 0.0f;
    @Unique private static float nebulavisuals$smoothB = 0.0f;
    @Unique private static long nebulavisuals$lastSmoothNs = 0L;

    @Inject(method = "getFogColor", at = @At("RETURN"), cancellable = true, require = 0)
    private void nebulavisuals$overrideFogColor(
            Camera camera,
            float tickProgress,
            ClientWorld world,
            int viewDistance,
            float skyDarkness,
            CallbackInfoReturnable<Vector4f> cir) {
        AtmosphereModule module = ModuleManager.getAtmosphereModule();
        if (module == null || !module.isCustomFogActive()) {
            nebulavisuals$hasSmoothedFog = false;
            return;
        }
        if (camera == null || camera.getSubmersionType() != CameraSubmersionType.NONE) {
            nebulavisuals$hasSmoothedFog = false;
            return;
        }

        int argb = module.resolveTargetFogColorArgb(camera, tickProgress);
        float targetR = ((argb >>> 16) & 0xFF) / 255.0f;
        float targetG = ((argb >>> 8) & 0xFF) / 255.0f;
        float targetB = (argb & 0xFF) / 255.0f;

        long now = System.nanoTime();
        if (!nebulavisuals$hasSmoothedFog) {
            nebulavisuals$smoothR = targetR;
            nebulavisuals$smoothG = targetG;
            nebulavisuals$smoothB = targetB;
            nebulavisuals$lastSmoothNs = now;
            nebulavisuals$hasSmoothedFog = true;
        } else {
            float dt = (now - nebulavisuals$lastSmoothNs) * 1.0e-9f;
            if (dt > 0.0005f) {
                float clampedDt = Math.min(dt, 0.05f);
                float blend = 1.0f - (float) Math.exp(-clampedDt * 7.5);
                nebulavisuals$smoothR += (targetR - nebulavisuals$smoothR) * blend;
                nebulavisuals$smoothG += (targetG - nebulavisuals$smoothG) * blend;
                nebulavisuals$smoothB += (targetB - nebulavisuals$smoothB) * blend;
                nebulavisuals$lastSmoothNs = now;
            }
        }

        Vector4f original = cir.getReturnValue();
        float a = original != null ? original.w : 1.0f;
        cir.setReturnValue(new Vector4f(nebulavisuals$smoothR, nebulavisuals$smoothG, nebulavisuals$smoothB, a));
    }

    @ModifyArgs(
            method = "applyFog(Lnet/minecraft/client/render/Camera;ILnet/minecraft/client/render/RenderTickCounter;FLnet/minecraft/client/world/ClientWorld;)Lorg/joml/Vector4f;",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/render/fog/FogRenderer;applyFog(Ljava/nio/ByteBuffer;ILorg/joml/Vector4f;FFFFFF)V"
            ),
            require = 0
    )
    private void nebulavisuals$scaleFogDistance(
            Args args,
            Camera camera,
            int viewDistance,
            RenderTickCounter renderTickCounter,
            float skyDarkness,
            ClientWorld world) {
        AtmosphereModule module = ModuleManager.getAtmosphereModule();
        if (module == null || !module.isCustomFogActive()) {
            return;
        }
        if (camera != null && camera.getSubmersionType() != CameraSubmersionType.NONE) {
            return;
        }

        float scale = module.resolveEffectiveFogDistance();
        if (Math.abs(scale - 1.0f) < 0.001f) {
            return;
        }

        // Индексы 3..8: environmentalStart, environmentalEnd, renderDistanceStart, renderDistanceEnd, skyEnd, cloudEnd
        for (int i = 3; i <= 8; i++) {
            float val = args.get(i);
            if (Math.abs(val) < 1.0e9f) {
                args.set(i, val * scale);
            }
        }
    }
}
