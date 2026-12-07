package org.itzmr.nebulavisuals.mixin.client;

import com.mojang.blaze3d.systems.RenderSystem;
import me.itzmr.nebulavisuals.module.ModuleManager;
import me.itzmr.nebulavisuals.module.optimization.UnfocusModeModule;
import me.itzmr.nebulavisuals.module.utilities.NoRenderModule;
import me.itzmr.nebulavisuals.render.engine2d.GameRendererAccess;
import me.itzmr.nebulavisuals.render.engine2d.screen.ViewModelEditorScreen;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;
import org.objectweb.asm.Opcodes;
import me.itzmr.nebulavisuals.module.utilities.ZoomModule;
import me.itzmr.nebulavisuals.render.hud.ArmorRenderer;
import me.itzmr.nebulavisuals.render.hud.CooldownsRenderer;
import me.itzmr.nebulavisuals.render.hud.HudEditor;
import me.itzmr.nebulavisuals.render.hud.KeystrokesRenderer;
import me.itzmr.nebulavisuals.render.hud.NotificationsRenderer;
import me.itzmr.nebulavisuals.render.hud.PotionsRenderer;
import me.itzmr.nebulavisuals.render.hud.TargetHudRenderer;
import me.itzmr.nebulavisuals.render.hud.WatermarkRenderer;
import me.itzmr.nebulavisuals.render.visuals.ArmorDurabilityRenderer;
import me.itzmr.nebulavisuals.render.visuals.AtmosphereSaturationRenderer;
import me.itzmr.nebulavisuals.render.visuals.MotionBlurRenderer;
import me.itzmr.nebulavisuals.render.visuals.SixteenBitRenderer;
import me.itzmr.nebulavisuals.render.visuals.TntTimerRenderer;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.Perspective;
import net.minecraft.client.render.BufferBuilderStorage;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.render.command.RenderDispatcher;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.entry.RegistryEntry;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Рендерит кастомный HUD (Watermark, TargetHUD и оверлеи HudEditor) сразу после завершения GuiRenderer.render(...),
 * чтобы DrawContext / GuiRenderState не перекрывал наш прямой 2D-батчер и KawaseBlur.
 */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin implements GameRendererAccess {
    @Shadow @Final private MinecraftClient client;
    @Shadow @Final private RenderDispatcher entityRenderDispatcher;
    @Shadow @Final private BufferBuilderStorage buffers;
    @Shadow @Final private Camera camera;

    @Shadow public abstract Matrix4f getBasicProjectionMatrix(float fovDegrees);
    @Shadow protected abstract float getFov(Camera camera, float tickProgress, boolean changingFov);

    @Override
    public void nebulavisuals$flushHandCommands() {
        if (this.entityRenderDispatcher != null) {
            this.entityRenderDispatcher.render();
        }
        if (this.buffers != null && this.buffers.getEntityVertexConsumers() != null) {
            this.buffers.getEntityVertexConsumers().draw();
        }
    }

    @Inject(method = "renderHand", at = @At("HEAD"), require = 0)
    private void nebulavisuals$prepareHandCaptureAndProjection(float tickProgress, boolean sleeping, Matrix4f positionMatrix, CallbackInfo ci) {
        if (ViewModelEditorScreen.getActiveEditor() != null && this.camera != null) {
            ViewModelEditorScreen.beginFrameCapture();
            ViewModelEditorScreen.captureHandProjectionMatrix(
                    this.getBasicProjectionMatrix(this.getFov(this.camera, tickProgress, false))
            );
        }
    }

    @Redirect(
            method = "renderHand",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/option/Perspective;isFirstPerson()Z"
            ),
            require = 0
    )
    private boolean nebulavisuals$forceFirstPersonInViewModelEditor(Perspective perspective) {
        if (ViewModelEditorScreen.getActiveEditor() != null) {
            return true;
        }
        return perspective.isFirstPerson();
    }

    @Inject(
            method = "render",
            at = @At("HEAD"),
            require = 0
    )
    private void nebulavisuals$applyRetroLagPacing(RenderTickCounter tickCounter, boolean tick, CallbackInfo ci) {
        SixteenBitRenderer.applyLagSimulation(this.client);
    }

    @Inject(
            method = "render",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/render/fog/FogRenderer;rotate()V",
                    shift = At.Shift.AFTER
            )
    )
    private void nebulavisuals$renderMotionBlurAfterWorld(RenderTickCounter tickCounter, boolean tick, CallbackInfo ci) {
        MotionBlurRenderer.render(this.client);
        AtmosphereSaturationRenderer.render(this.client);
        SixteenBitRenderer.render(this.client);
    }

    @Inject(
            method = "render",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/render/GuiRenderer;render(Lcom/mojang/blaze3d/buffers/GpuBufferSlice;)V"
            )
    )
    private void nebulavisuals$renderLayeredHudGlassBeforeGui(RenderTickCounter tickCounter, boolean tick, CallbackInfo ci) {
        if (this.client == null || this.client.player == null || this.client.world == null) {
            return;
        }
        if (this.client.currentScreen instanceof ViewModelEditorScreen) {
            return;
        }
        CooldownsRenderer.renderGlassBackgrounds(this.client);
        ArmorRenderer.renderGlassBackgrounds(this.client);
        PotionsRenderer.renderGlassBackgrounds(this.client);
    }

    @Inject(
            method = "render",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/render/GuiRenderer;render(Lcom/mojang/blaze3d/buffers/GpuBufferSlice;)V",
                    shift = At.Shift.AFTER
            )
    )
    private void nebulavisuals$renderCustomHud(RenderTickCounter tickCounter, boolean tick, CallbackInfo ci) {
        if (this.client == null || this.client.player == null || this.client.world == null) {
            return;
        }
        if (this.client.currentScreen instanceof ViewModelEditorScreen) {
            return;
        }
        HudEditor.beginFrame(this.client);
        me.itzmr.nebulavisuals.render.visuals.PredictionsRenderer.renderFlightBadgeOverlay(this.client);
        TntTimerRenderer.renderOverlays(this.client);
        ArmorDurabilityRenderer.renderOverlays(this.client);
        me.itzmr.nebulavisuals.render.hud.CrosshairRenderer.render(this.client);
        WatermarkRenderer.render(this.client);
        TargetHudRenderer.render(this.client);
        KeystrokesRenderer.render(this.client);
        NotificationsRenderer.render(this.client);
        HudEditor.renderStandaloneOverlays(this.client);
    }

    @Inject(method = "tiltViewWhenHurt", at = @At("HEAD"), cancellable = true)
    private void nebulavisuals$cancelHurtCam(MatrixStack matrices, float tickDelta, CallbackInfo ci) {
        NoRenderModule module = ModuleManager.getNoRenderModule();
        if (module != null && module.shouldCancelHurtCam()) {
            ci.cancel();
        }
    }

    @Inject(method = "showFloatingItem", at = @At("HEAD"), cancellable = true)
    private void nebulavisuals$cancelTotemPopAnimation(ItemStack floatingItem, CallbackInfo ci) {
        NoRenderModule module = ModuleManager.getNoRenderModule();
        if (module != null && module.shouldCancelTotem()) {
            ci.cancel();
        }
    }

    @Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
    private void nebulavisuals$applyZoomFov(
            Camera camera, float tickProgress, boolean changingFov, CallbackInfoReturnable<Float> cir) {
        if (!changingFov) {
            return;
        }
        ZoomModule zoom = ModuleManager.getZoomModule();
        if (zoom == null) {
            return;
        }
        float factor = zoom.updateAndGetZoomFactor();
        if (factor > 1.001f) {
            cir.setReturnValue(Math.max(4.0f, cir.getReturnValueF() / factor));
        }
    }

    @Inject(method = "renderWorld", at = @At("HEAD"), cancellable = true, require = 0)
    private void nebulavisuals$skipMinimizedWorldRender(RenderTickCounter tickCounter, CallbackInfo ci) {
        UnfocusModeModule module = ModuleManager.getUnfocusModeModule();
        if (module == null || !module.isEnabled() || !module.skipWorldRender.getValue()) {
            return;
        }
        if (this.client != null && this.client.getWindow() != null) {
            long handle = this.client.getWindow().getHandle();
            if (handle != 0L && GLFW.glfwGetWindowAttrib(handle, GLFW.GLFW_ICONIFIED) == GLFW.GLFW_TRUE) {
                ci.cancel();
            }
        }
    }

    @Redirect(
            method = {"tick", "renderWorld"},
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/network/ClientPlayerEntity;getEffectFadeFactor(Lnet/minecraft/registry/entry/RegistryEntry;F)F"
            ),
            require = 0
    )
    private float nebulavisuals$cancelNauseaWobble(
            ClientPlayerEntity player, RegistryEntry<StatusEffect> effect, float tickDelta) {
        NoRenderModule noRender = ModuleManager.getNoRenderModule();
        if (noRender != null && noRender.shouldCancelEffects() && StatusEffects.NAUSEA.equals(effect)) {
            return 0.0f;
        }
        return player.getEffectFadeFactor(effect, tickDelta);
    }

    @Redirect(
            method = {"tick", "renderWorld"},
            at = @At(
                    value = "FIELD",
                    target = "Lnet/minecraft/client/network/ClientPlayerEntity;nauseaIntensity:F",
                    opcode = Opcodes.GETFIELD
            ),
            require = 0
    )
    private float nebulavisuals$cancelPortalShakeIntensity(ClientPlayerEntity player) {
        NoRenderModule noRender = ModuleManager.getNoRenderModule();
        if (noRender != null && noRender.shouldCancelPortalShake()) {
            return 0.0f;
        }
        return player.nauseaIntensity;
    }

    @Redirect(
            method = "renderWorld",
            at = @At(
                    value = "FIELD",
                    target = "Lnet/minecraft/client/network/ClientPlayerEntity;lastNauseaIntensity:F",
                    opcode = Opcodes.GETFIELD
            ),
            require = 0
    )
    private float nebulavisuals$cancelPortalShakeLastIntensity(ClientPlayerEntity player) {
        NoRenderModule noRender = ModuleManager.getNoRenderModule();
        if (noRender != null && noRender.shouldCancelPortalShake()) {
            return 0.0f;
        }
        return player.lastNauseaIntensity;
    }

    @Inject(method = "getSkyDarkness", at = @At("HEAD"), cancellable = true, require = 0)
    private void nebulavisuals$cancelDarknessSkyEffect(float tickProgress, CallbackInfoReturnable<Float> cir) {
        NoRenderModule noRender = ModuleManager.getNoRenderModule();
        if (noRender != null && noRender.shouldCancelEffects()) {
            cir.setReturnValue(0.0f);
        }
    }
}
