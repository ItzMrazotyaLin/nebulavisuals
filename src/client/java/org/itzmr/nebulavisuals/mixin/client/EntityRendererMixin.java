package org.itzmr.nebulavisuals.mixin.client;

import me.itzmr.nebulavisuals.module.utilities.StreamerModeModule;
import me.itzmr.nebulavisuals.render.visuals.DynamicLightsHelper;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.state.EntityRenderState;
import net.minecraft.entity.Entity;
import net.minecraft.text.Text;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Применяет динамическое освещение от {@code Dynamic Lights} к запекаемому полю {@code state.light}
 * внутри {@link EntityRenderer#updateRenderState} и {@link EntityRenderer#getLight} (архитектура 1.21.11).
 */
@Mixin(EntityRenderer.class)
public abstract class EntityRendererMixin<T extends Entity, S extends EntityRenderState> {

    @Inject(method = "getDisplayName", at = @At("RETURN"), cancellable = true, require = 0)
    private void nebulavisuals$spoofEntityDisplayName(T entity, CallbackInfoReturnable<Text> cir) {
        Text original = cir.getReturnValue();
        Text spoofed = StreamerModeModule.spoofText(original);
        if (spoofed != original) {
            cir.setReturnValue(spoofed);
        }
    }

    @Inject(method = "updateRenderState", at = @At("TAIL"), require = 0)
    private void nebulavisuals$applyDynamicLightToState(T entity, S state, float tickProgress, CallbackInfo ci) {
        if (entity == null || state == null) {
            return;
        }
        state.light = nebulavisuals$boostPackedLight(entity, tickProgress, state.light);
    }

    @Inject(method = "getLight", at = @At("RETURN"), cancellable = true, require = 0)
    private void nebulavisuals$applyDynamicLightToGetLight(
            T entity, float tickProgress, CallbackInfoReturnable<Integer> cir) {
        if (entity == null) {
            return;
        }
        int packed = cir.getReturnValueI();
        int boosted = nebulavisuals$boostPackedLight(entity, tickProgress, packed);
        if (boosted != packed) {
            cir.setReturnValue(boosted);
        }
    }

    @Unique
    private static int nebulavisuals$boostPackedLight(Entity entity, float tickProgress, int packed) {
        Vec3d eyePos = entity.getClientCameraPosVec(tickProgress);
        int dynEye = DynamicLightsHelper.computeLightAt(eyePos.x, eyePos.y, eyePos.z);
        Vec3d lerped = entity.getLerpedPos(tickProgress);
        int dynBody = DynamicLightsHelper.computeLightAt(lerped.x, lerped.y + entity.getHeight() * 0.5, lerped.z);
        int dynLight = Math.max(dynEye, dynBody);
        if (dynLight <= 0) {
            return packed;
        }
        int blockLight = LightmapTextureManager.getBlockLightCoordinates(packed);
        if (dynLight > blockLight) {
            int skyLight = LightmapTextureManager.getSkyLightCoordinates(packed);
            return LightmapTextureManager.pack(dynLight, skyLight);
        }
        return packed;
    }
}
