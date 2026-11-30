package org.itzmr.nebulavisuals.mixin.client;

import me.itzmr.nebulavisuals.module.optimization.CullingHelper;
import me.itzmr.nebulavisuals.render.visuals.DynamicLightsHelper;
import me.itzmr.nebulavisuals.render.visuals.KillEffectsRenderer;
import net.minecraft.client.render.Frustum;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.entity.EntityRenderManager;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Максимально раннее отсечение рендера сущностей до проверки Frustum, bounding box,
 * подготовки матриц, модели и теней (EntityCulling), скрытие ванильной умирающей модели
 * в 3D-режимах {@code KillEffects}, а также динамическое освещение для {@code Dynamic Lights}.
 */
@Mixin(EntityRenderManager.class)
public class EntityRenderManagerMixin {

    @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true, require = 0)
    private <E extends Entity> void nebulavisuals$cullDistantEntitiesEarly(
            E entity, Frustum frustum, double x, double y, double z, CallbackInfoReturnable<Boolean> cir) {
        if (KillEffectsRenderer.shouldHideVanillaDeathEntity(entity)
                || CullingHelper.shouldCullEntity(entity, x, y, z)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "getLight", at = @At("RETURN"), cancellable = true, require = 0)
    private <E extends Entity> void nebulavisuals$applyDynamicEntityLight(
            E entity, float tickProgress, CallbackInfoReturnable<Integer> cir) {
        if (entity == null) {
            return;
        }
        Vec3d pos = entity.getClientCameraPosVec(tickProgress);
        int dynLight = DynamicLightsHelper.computeLightAt(pos.x, pos.y, pos.z);
        if (dynLight <= 0) {
            return;
        }
        int packed = cir.getReturnValueI();
        int blockLight = LightmapTextureManager.getBlockLightCoordinates(packed);
        if (dynLight > blockLight) {
            int skyLight = LightmapTextureManager.getSkyLightCoordinates(packed);
            cir.setReturnValue(LightmapTextureManager.pack(dynLight, skyLight));
        }
    }
}
