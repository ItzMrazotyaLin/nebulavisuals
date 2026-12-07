package org.itzmr.nebulavisuals.mixin.client;

import me.itzmr.nebulavisuals.module.ModuleManager;
import me.itzmr.nebulavisuals.module.visuals.ItemGlowModule;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.feature.HeldItemFeatureRenderer;
import net.minecraft.client.render.entity.state.ArmedEntityRenderState;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.render.item.ItemRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Опционально применяет цвет контурного свечения {@link ItemGlowModule} к предметам в руках игроков от 3-го лица.
 */
@Mixin(HeldItemFeatureRenderer.class)
public class HeldItemFeatureRendererMixin {
    @Unique
    private boolean nebulavisuals$isPlayerEntity = false;
    @Unique
    private ItemStack nebulavisuals$currentStack = ItemStack.EMPTY;

    @Inject(
            method = "renderItem(Lnet/minecraft/client/render/entity/state/ArmedEntityRenderState;Lnet/minecraft/client/render/item/ItemRenderState;Lnet/minecraft/item/ItemStack;Lnet/minecraft/util/Arm;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;I)V",
            at = @At("HEAD"),
            require = 0
    )
    private void nebulavisuals$trackPlayerEntity(
            ArmedEntityRenderState entityState,
            ItemRenderState itemState,
            ItemStack stack,
            Arm arm,
            MatrixStack matrices,
            OrderedRenderCommandQueue queue,
            int light,
            CallbackInfo ci) {
        this.nebulavisuals$isPlayerEntity = entityState instanceof PlayerEntityRenderState;
        this.nebulavisuals$currentStack = stack != null ? stack : ItemStack.EMPTY;
    }

    @Inject(
            method = "renderItem(Lnet/minecraft/client/render/entity/state/ArmedEntityRenderState;Lnet/minecraft/client/render/item/ItemRenderState;Lnet/minecraft/item/ItemStack;Lnet/minecraft/util/Arm;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;I)V",
            at = @At("RETURN"),
            require = 0
    )
    private void nebulavisuals$clearPlayerEntity(
            ArmedEntityRenderState entityState,
            ItemRenderState itemState,
            ItemStack stack,
            Arm arm,
            MatrixStack matrices,
            OrderedRenderCommandQueue queue,
            int light,
            CallbackInfo ci) {
        this.nebulavisuals$isPlayerEntity = false;
        this.nebulavisuals$currentStack = ItemStack.EMPTY;
    }

    @ModifyArg(
            method = "renderItem(Lnet/minecraft/client/render/entity/state/ArmedEntityRenderState;Lnet/minecraft/client/render/item/ItemRenderState;Lnet/minecraft/item/ItemStack;Lnet/minecraft/util/Arm;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;I)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/render/item/ItemRenderState;render(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;III)V"
            ),
            index = 4,
            require = 0
    )
    private int nebulavisuals$applyThirdPersonItemGlowOutline(int outlineColor) {
        if (outlineColor != 0 || !this.nebulavisuals$isPlayerEntity) {
            return outlineColor;
        }
        ItemGlowModule module = ModuleManager.getItemGlowModule();
        if (module != null && module.isEnabled() && Boolean.TRUE.equals(module.thirdPerson.getValue())) {
            return module.resolveGlowArgb(this.nebulavisuals$currentStack);
        }
        return outlineColor;
    }
}
