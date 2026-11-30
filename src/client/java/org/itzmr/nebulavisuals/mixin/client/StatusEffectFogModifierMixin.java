package org.itzmr.nebulavisuals.mixin.client;

import me.itzmr.nebulavisuals.module.ModuleManager;
import me.itzmr.nebulavisuals.module.utilities.NoRenderModule;
import net.minecraft.block.enums.CameraSubmersionType;
import net.minecraft.client.render.fog.StatusEffectFogModifier;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Отключает туман и затемнение экрана от эффектов Слепоты (Blindness) и Тьмы (Darkness)
 * при активном {@code NoRender -> No Effects}.
 */
@Mixin(StatusEffectFogModifier.class)
public abstract class StatusEffectFogModifierMixin {

    @Inject(method = "shouldApply", at = @At("HEAD"), cancellable = true, require = 0)
    private void nebulavisuals$disableBlindnessDarknessFog(
            CameraSubmersionType submersionType, Entity cameraEntity, CallbackInfoReturnable<Boolean> cir) {
        NoRenderModule module = ModuleManager.getNoRenderModule();
        if (module != null && module.shouldCancelEffects()) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "applyDarknessModifier", at = @At("HEAD"), cancellable = true, require = 0)
    private void nebulavisuals$disableDarknessScreenFactor(
            LivingEntity cameraEntity, float darkness, float tickProgress, CallbackInfoReturnable<Float> cir) {
        NoRenderModule module = ModuleManager.getNoRenderModule();
        if (module != null && module.shouldCancelEffects()) {
            cir.setReturnValue(darkness);
        }
    }
}
