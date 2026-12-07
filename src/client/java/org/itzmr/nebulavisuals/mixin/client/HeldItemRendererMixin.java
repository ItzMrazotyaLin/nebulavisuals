package org.itzmr.nebulavisuals.mixin.client;

import com.mojang.blaze3d.systems.RenderSystem;
import me.itzmr.nebulavisuals.module.ModuleManager;
import me.itzmr.nebulavisuals.module.visuals.AnimationsModule;
import me.itzmr.nebulavisuals.module.visuals.ViewModelModule;
import me.itzmr.nebulavisuals.render.engine2d.GameRendererAccess;
import me.itzmr.nebulavisuals.render.engine2d.screen.ViewModelEditorScreen;
import me.itzmr.nebulavisuals.render.visuals.DynamicLightsHelper;
import me.itzmr.nebulavisuals.render.visuals.ItemGlowRenderer;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.render.item.ItemRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;
import net.minecraft.util.math.MathHelper;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Миксин {@link HeldItemRenderer}:
 * <ul>
 *   <li>смещения и масштаб {@code ViewModel} обеих рук + предпросмотр для {@link ViewModelEditorScreen};</li>
 *   <li>режим {@code Swap Hands} с жёсткой санитацией границ;</li>
 *   <li>динамическое освещение рук от {@code Dynamic Lights} и покомпонентный контур для {@code ItemGlow} / редактора.</li>
 * </ul>
 */
@Mixin(HeldItemRenderer.class)
public abstract class HeldItemRendererMixin {

    @Shadow private ItemStack mainHand;
    @Shadow private ItemStack offHand;
    @Shadow private float equipProgressMainHand;
    @Shadow private float lastEquipProgressMainHand;
    @Shadow private float equipProgressOffHand;
    @Shadow private float lastEquipProgressOffHand;

    @Unique private boolean nebulavisuals$viewModelTranslated = false;
    @Unique private Hand nebulavisuals$activeCaptureHand = null;
    @Unique private Arm nebulavisuals$activeCaptureArm = null;

    @Unique private boolean nebulavisuals$savedEditorState = false;
    @Unique private ItemStack nebulavisuals$oldMainHand = ItemStack.EMPTY;
    @Unique private ItemStack nebulavisuals$oldOffHand = ItemStack.EMPTY;
    @Unique private float nebulavisuals$oldEquipMain;
    @Unique private float nebulavisuals$oldLastEquipMain;
    @Unique private float nebulavisuals$oldEquipOff;
    @Unique private float nebulavisuals$oldLastEquipOff;
    @Unique private float nebulavisuals$oldRenderPitch;
    @Unique private float nebulavisuals$oldLastRenderPitch;
    @Unique private float nebulavisuals$oldRenderYaw;
    @Unique private float nebulavisuals$oldLastRenderYaw;

    @ModifyVariable(
            method = "renderItem(FLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;Lnet/minecraft/client/network/ClientPlayerEntity;I)V",
            at = @At("HEAD"),
            argsOnly = true,
            ordinal = 0,
            require = 0
    )
    private int nebulavisuals$applyDynamicLightToFirstPersonHands(
            int light,
            float tickProgress,
            MatrixStack matrices,
            OrderedRenderCommandQueue orderedRenderCommandQueue,
            ClientPlayerEntity player) {
        if (player == null) {
            return light;
        }
        int dynLight = DynamicLightsHelper.computeLightAt(player.getX(), player.getEyeY(), player.getZ());
        if (dynLight <= 0) {
            return light;
        }
        int blockLight = LightmapTextureManager.getBlockLightCoordinates(light);
        if (dynLight > blockLight) {
            int skyLight = LightmapTextureManager.getSkyLightCoordinates(light);
            return LightmapTextureManager.pack(dynLight, skyLight);
        }
        return light;
    }

    @Inject(
            method = "renderItem(FLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;Lnet/minecraft/client/network/ClientPlayerEntity;I)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void nebulavisuals$beforeRenderFirstPersonItem(
            float tickProgress,
            MatrixStack matrices,
            OrderedRenderCommandQueue orderedRenderCommandQueue,
            ClientPlayerEntity player,
            int light,
            CallbackInfo ci) {
        this.nebulavisuals$savedEditorState = false;

        ViewModelEditorScreen editor = ViewModelEditorScreen.getActiveEditor();
        if (AnimationsModule.shouldHideFirstPersonHand() && editor == null) {
            ci.cancel();
            return;
        }

        ItemGlowRenderer.beginFirstPersonFrame();

        if (editor != null && player != null) {
            this.nebulavisuals$oldMainHand = this.mainHand;
            this.nebulavisuals$oldOffHand = this.offHand;
            this.nebulavisuals$oldEquipMain = this.equipProgressMainHand;
            this.nebulavisuals$oldLastEquipMain = this.lastEquipProgressMainHand;
            this.nebulavisuals$oldEquipOff = this.equipProgressOffHand;
            this.nebulavisuals$oldLastEquipOff = this.lastEquipProgressOffHand;
            this.nebulavisuals$oldRenderPitch = player.renderPitch;
            this.nebulavisuals$oldLastRenderPitch = player.lastRenderPitch;
            this.nebulavisuals$oldRenderYaw = player.renderYaw;
            this.nebulavisuals$oldLastRenderYaw = player.lastRenderYaw;
            this.nebulavisuals$savedEditorState = true;

            boolean mainIsRight = player.getMainArm() == Arm.RIGHT;
            if (this.mainHand == null || this.mainHand.isEmpty()) {
                this.mainHand = new ItemStack(mainIsRight ? Items.DIAMOND_SWORD : Items.TOTEM_OF_UNDYING);
            }
            if (this.offHand == null || this.offHand.isEmpty()) {
                this.offHand = new ItemStack(mainIsRight ? Items.TOTEM_OF_UNDYING : Items.DIAMOND_SWORD);
            }
            this.equipProgressMainHand = 1.0f;
            this.lastEquipProgressMainHand = 1.0f;
            this.equipProgressOffHand = 1.0f;
            this.lastEquipProgressOffHand = 1.0f;

            float pitch = player.getPitch(tickProgress);
            float yaw = player.getYaw(tickProgress);
            player.renderPitch = pitch;
            player.lastRenderPitch = pitch;
            player.renderYaw = yaw;
            player.lastRenderYaw = yaw;
        }
    }

    @Inject(
            method = "renderItem(FLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;Lnet/minecraft/client/network/ClientPlayerEntity;I)V",
            at = @At("RETURN")
    )
    private void nebulavisuals$afterRenderFirstPersonItem(
            float tickProgress,
            MatrixStack matrices,
            OrderedRenderCommandQueue orderedRenderCommandQueue,
            ClientPlayerEntity player,
            int light,
            CallbackInfo ci) {
        if (this.nebulavisuals$savedEditorState) {
            if (player != null) {
                player.renderPitch = this.nebulavisuals$oldRenderPitch;
                player.lastRenderPitch = this.nebulavisuals$oldLastRenderPitch;
                player.renderYaw = this.nebulavisuals$oldRenderYaw;
                player.lastRenderYaw = this.nebulavisuals$oldLastRenderYaw;
            }
            this.mainHand = this.nebulavisuals$oldMainHand;
            this.offHand = this.nebulavisuals$oldOffHand;
            this.equipProgressMainHand = this.nebulavisuals$oldEquipMain;
            this.lastEquipProgressMainHand = this.nebulavisuals$oldLastEquipMain;
            this.equipProgressOffHand = this.nebulavisuals$oldEquipOff;
            this.lastEquipProgressOffHand = this.nebulavisuals$oldLastEquipOff;
            this.nebulavisuals$savedEditorState = false;
        }
    }

    @Redirect(
            method = "renderFirstPersonItem",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/network/AbstractClientPlayerEntity;getMainArm()Lnet/minecraft/util/Arm;"
            ),
            require = 0
    )
    private Arm nebulavisuals$swapVisualMainArm(AbstractClientPlayerEntity player) {
        Arm base = player.getMainArm();
        ViewModelModule module = ModuleManager.getViewModelModule();
        if (module != null && module.isEnabled() && Boolean.TRUE.equals(module.swapHands.getValue())) {
            return base.getOpposite();
        }
        return base;
    }

    @Inject(method = "renderFirstPersonItem", at = @At("HEAD"))
    private void nebulavisuals$captureRenderContext(
            AbstractClientPlayerEntity player,
            float tickProgress,
            float pitch,
            Hand hand,
            float swingProgress,
            ItemStack item,
            float equipProgress,
            MatrixStack matrices,
            OrderedRenderCommandQueue orderedRenderCommandQueue,
            int light,
            CallbackInfo ci) {
        this.nebulavisuals$viewModelTranslated = false;
        this.nebulavisuals$activeCaptureHand = hand;
        this.nebulavisuals$activeCaptureArm = nebulavisuals$resolveVisualArm(player, hand);
    }

    @Inject(method = "renderFirstPersonItem", at = @At("RETURN"))
    private void nebulavisuals$clearRenderContext(
            AbstractClientPlayerEntity player,
            float tickProgress,
            float pitch,
            Hand hand,
            float swingProgress,
            ItemStack item,
            float equipProgress,
            MatrixStack matrices,
            OrderedRenderCommandQueue orderedRenderCommandQueue,
            int light,
            CallbackInfo ci) {
        this.nebulavisuals$viewModelTranslated = false;
        this.nebulavisuals$activeCaptureHand = null;
        this.nebulavisuals$activeCaptureArm = null;
    }

    @Inject(
            method = "renderFirstPersonItem",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/render/item/HeldItemRenderer;renderArmHoldingItem(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;IFFLnet/minecraft/util/Arm;)V",
                    shift = At.Shift.AFTER
            ),
            require = 0
    )
    private void nebulavisuals$afterRenderBareArm(
            AbstractClientPlayerEntity player,
            float tickProgress,
            float pitch,
            Hand hand,
            float swingProgress,
            ItemStack item,
            float equipProgress,
            MatrixStack matrices,
            OrderedRenderCommandQueue orderedRenderCommandQueue,
            int light,
            CallbackInfo ci) {
        if (ItemGlowRenderer.isFirstPersonPipelineNeeded() && player != null && !player.getOffHandStack().isEmpty()) {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc != null && mc.gameRenderer instanceof GameRendererAccess access) {
                access.nebulavisuals$flushHandCommands();
                ItemGlowRenderer.recordExcludedMask(mc);
            }
        }
    }

    @Inject(
            method = "renderFirstPersonItem",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/render/item/HeldItemRenderer;swingArm(FLnet/minecraft/client/util/math/MatrixStack;ILnet/minecraft/util/Arm;)V"
            )
    )
    private void nebulavisuals$applyViewModelBeforeSwing(
            AbstractClientPlayerEntity player,
            float tickProgress,
            float pitch,
            Hand hand,
            float swingProgress,
            ItemStack item,
            float equipProgress,
            MatrixStack matrices,
            OrderedRenderCommandQueue orderedRenderCommandQueue,
            int light,
            CallbackInfo ci) {
        nebulavisuals$applyViewModelTranslationIfNeeded(player, hand, matrices);
    }

    @Unique
    private Arm nebulavisuals$resolveVisualArm(AbstractClientPlayerEntity player, Hand hand) {
        Arm base = hand == Hand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite();
        ViewModelModule module = ModuleManager.getViewModelModule();
        if (module != null && module.isEnabled() && Boolean.TRUE.equals(module.swapHands.getValue())) {
            return base.getOpposite();
        }
        return base;
    }

    @Unique
    private void nebulavisuals$applyViewModelTranslationIfNeeded(
            AbstractClientPlayerEntity player, Hand hand, MatrixStack matrices) {
        if (this.nebulavisuals$viewModelTranslated || player == null) {
            return;
        }
        ViewModelEditorScreen editor = ViewModelEditorScreen.getActiveEditor();
        ViewModelModule module = ModuleManager.getViewModelModule();
        boolean active = editor != null || (module != null && module.isEnabled());
        if (!active) {
            return;
        }

        boolean isMainHand = hand == Hand.MAIN_HAND;
        Arm visualArm = nebulavisuals$resolveVisualArm(player, hand);
        float side = visualArm == Arm.RIGHT ? 1.0f : -1.0f;

        float x = editor != null
                ? (isMainHand ? editor.getEffectiveMainX() : editor.getEffectiveOffX())
                : (isMainHand ? module.getMainHandX() : module.getOffHandX());
        float y = editor != null
                ? (isMainHand ? editor.getEffectiveMainY() : editor.getEffectiveOffY())
                : (isMainHand ? module.getMainHandY() : module.getOffHandY());

        if (!Float.isFinite(x)) x = 0.0f;
        if (!Float.isFinite(y)) y = 0.0f;
        x = MathHelper.clamp(x, ViewModelModule.MIN_OFFSET_X, ViewModelModule.MAX_OFFSET_X);
        y = MathHelper.clamp(y, ViewModelModule.MIN_OFFSET_Y, ViewModelModule.MAX_OFFSET_Y);

        matrices.translate(x * side, y, 0.0f);
        this.nebulavisuals$viewModelTranslated = true;

        if (editor != null) {
            Matrix4f unrotatedMv = new Matrix4f(RenderSystem.getModelViewStack()).mul(matrices.peek().getPositionMatrix());
            ViewModelEditorScreen.captureHandTranslationAxis(hand, visualArm, unrotatedMv);
        }
    }

    @Inject(
            method = "renderFirstPersonItem",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/render/item/HeldItemRenderer;renderItem(Lnet/minecraft/entity/LivingEntity;Lnet/minecraft/item/ItemStack;Lnet/minecraft/item/ItemDisplayContext;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;I)V"
            )
    )
    private void nebulavisuals$applyViewModelScaleAndCaptureBounds(
            AbstractClientPlayerEntity player,
            float tickProgress,
            float pitch,
            Hand hand,
            float swingProgress,
            ItemStack item,
            float equipProgress,
            MatrixStack matrices,
            OrderedRenderCommandQueue orderedRenderCommandQueue,
            int light,
            CallbackInfo ci) {
        if (item == null || item.isEmpty() || player == null) {
            return;
        }
        ViewModelEditorScreen editor = ViewModelEditorScreen.getActiveEditor();
        ViewModelModule module = ModuleManager.getViewModelModule();
        boolean active = editor != null || (module != null && module.isEnabled());
        if (!active) {
            return;
        }

        nebulavisuals$applyViewModelTranslationIfNeeded(player, hand, matrices);

        boolean isMainHand = hand == Hand.MAIN_HAND;
        float scale = editor != null
                ? (isMainHand ? editor.getEffectiveMainScale() : editor.getEffectiveOffScale())
                : (isMainHand ? module.getMainHandScale() : module.getOffHandScale());
        if (!Float.isFinite(scale)) {
            scale = 1.0f;
        }
        scale = MathHelper.clamp(scale, ViewModelModule.MIN_SCALE, ViewModelModule.MAX_SCALE);

        if (Math.abs(scale - 1.0f) > 1e-4f) {
            matrices.translate(0.0f, -0.15f, 0.0f);
            matrices.scale(scale, scale, scale);
            matrices.translate(0.0f, 0.15f, 0.0f);
        }
    }

    @Redirect(
            method = "renderItem(Lnet/minecraft/entity/LivingEntity;Lnet/minecraft/item/ItemStack;Lnet/minecraft/item/ItemDisplayContext;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;I)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/render/item/ItemRenderState;render(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;III)V"
            ),
            require = 0
    )
    private void nebulavisuals$captureModelBoundsAndRender(
            ItemRenderState state,
            MatrixStack matrices,
            OrderedRenderCommandQueue queue,
            int light,
            int overlay,
            int outlineColor) {
        ViewModelEditorScreen editor = ViewModelEditorScreen.getActiveEditor();
        if (editor != null && this.nebulavisuals$activeCaptureHand != null && !state.isEmpty()) {
            Matrix4f itemMv = new Matrix4f(RenderSystem.getModelViewStack()).mul(matrices.peek().getPositionMatrix());
            ViewModelEditorScreen.captureHandModelBounds(
                    this.nebulavisuals$activeCaptureHand,
                    this.nebulavisuals$activeCaptureArm,
                    state,
                    itemMv
            );
        }
        state.render(matrices, queue, light, overlay, outlineColor);
    }

    @Inject(
            method = "renderFirstPersonItem",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/render/item/HeldItemRenderer;renderItem(Lnet/minecraft/entity/LivingEntity;Lnet/minecraft/item/ItemStack;Lnet/minecraft/item/ItemDisplayContext;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;I)V",
                    shift = At.Shift.AFTER
            )
    )
    private void nebulavisuals$renderPerHandContourGlow(
            AbstractClientPlayerEntity player,
            float tickProgress,
            float pitch,
            Hand hand,
            float swingProgress,
            ItemStack item,
            float equipProgress,
            MatrixStack matrices,
            OrderedRenderCommandQueue orderedRenderCommandQueue,
            int light,
            CallbackInfo ci) {
        if (item == null || item.isEmpty() || !ItemGlowRenderer.isFirstPersonPipelineNeeded()) {
            return;
        }
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc != null && mc.gameRenderer instanceof GameRendererAccess access) {
            access.nebulavisuals$flushHandCommands();
            ItemGlowRenderer.renderHandContour(mc, hand, item);
        }
    }
}
