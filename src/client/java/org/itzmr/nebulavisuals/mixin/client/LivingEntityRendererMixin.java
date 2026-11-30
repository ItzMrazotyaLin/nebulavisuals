package org.itzmr.nebulavisuals.mixin.client;

import me.itzmr.nebulavisuals.module.ModuleManager;
import me.itzmr.nebulavisuals.module.visuals.SelfNametagModule;
import me.itzmr.nebulavisuals.render.visuals.KillEffectsRenderer;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.model.EntityModel;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.client.render.state.CameraRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Показывает стандартный неймтег локального игрока (F5) при {@code SelfNametag},
 * отменяет ванильный поворот падения на бок ({@code deathTime}) и красный тинт урона
 * при активных 3D-эффектах модели {@code KillEffects}.
 */
@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin<T extends LivingEntity, S extends LivingEntityRenderState, M extends EntityModel<? super S>> {

    @Unique private float nebulavisuals$savedDeathTime = 0.0f;
    @Unique private boolean nebulavisuals$savedHurt = false;

    @Inject(method = "hasLabel(Lnet/minecraft/entity/LivingEntity;D)Z", at = @At("HEAD"), cancellable = true)
    private void nebulavisuals$showSelfNametag(T entity, double squaredDistance, CallbackInfoReturnable<Boolean> cir) {
        SelfNametagModule module = ModuleManager.getSelfNametagModule();
        if (module == null || !module.isEnabled()) {
            return;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        if (client != null
                && entity == client.player
                && !client.options.getPerspective().isFirstPerson()
                && !client.options.hudHidden) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "getOverlay", at = @At("HEAD"), cancellable = true, require = 0)
    private static void nebulavisuals$cancelDeathRedOverlay(
            LivingEntityRenderState state, float whiteOverlayProgress, CallbackInfoReturnable<Integer> cir) {
        if (state != null && state.deathTime > 0.0f && KillEffectsRenderer.shouldSuppressVanillaDeathFall(state)) {
            cir.setReturnValue(OverlayTexture.DEFAULT_UV);
        }
    }

    @Inject(
            method = "render(Lnet/minecraft/client/render/entity/state/LivingEntityRenderState;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;Lnet/minecraft/client/render/state/CameraRenderState;)V",
            at = @At("HEAD"),
            cancellable = true,
            require = 0
    )
    private void nebulavisuals$clearDeathHurtTintHead(
            S state, MatrixStack matrices, OrderedRenderCommandQueue queue, CameraRenderState cameraState, CallbackInfo ci) {
        this.nebulavisuals$savedHurt = false;
        if (state != null && state.deathTime > 0.0f && KillEffectsRenderer.shouldSuppressVanillaDeathFall(state)) {
            ci.cancel();
            return;
        }
        if (state != null && state.deathTime > 0.0f && state.hurt && KillEffectsRenderer.shouldSuppressVanillaDeathFall(state)) {
            this.nebulavisuals$savedHurt = true;
            state.hurt = false;
        }
    }

    @Inject(
            method = "render(Lnet/minecraft/client/render/entity/state/LivingEntityRenderState;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;Lnet/minecraft/client/render/state/CameraRenderState;)V",
            at = @At("RETURN"),
            require = 0
    )
    private void nebulavisuals$restoreDeathHurtTintReturn(
            S state, MatrixStack matrices, OrderedRenderCommandQueue queue, CameraRenderState cameraState, CallbackInfo ci) {
        if (state != null && this.nebulavisuals$savedHurt) {
            state.hurt = true;
            this.nebulavisuals$savedHurt = false;
        }
    }

    @Inject(method = "setupTransforms", at = @At("HEAD"), require = 0)
    private void nebulavisuals$suppressVanillaDeathFallHead(
            S state, MatrixStack matrices, float animationProgress, float bodyYaw, CallbackInfo ci) {
        this.nebulavisuals$savedDeathTime = 0.0f;
        if (state != null && state.deathTime > 0.0f && KillEffectsRenderer.shouldSuppressVanillaDeathFall(state)) {
            this.nebulavisuals$savedDeathTime = state.deathTime;
            state.deathTime = 0.0f;
        }
    }

    @Inject(method = "setupTransforms", at = @At("RETURN"), require = 0)
    private void nebulavisuals$restoreDeathTimeAfterTransforms(
            S state, MatrixStack matrices, float animationProgress, float bodyYaw, CallbackInfo ci) {
        if (state != null && this.nebulavisuals$savedDeathTime > 0.0f) {
            state.deathTime = this.nebulavisuals$savedDeathTime;
            this.nebulavisuals$savedDeathTime = 0.0f;
        }
    }
}
