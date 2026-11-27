package org.itzmr.nebulavisuals.mixin.client;

import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * Позволяет вызывать защищённый метод {@code LivingEntityRenderer#scale}
 * для точного масштаба любого моба или игрока в {@code KillEffectsRenderer}.
 */
@Mixin(LivingEntityRenderer.class)
public interface LivingEntityRendererAccessor<S extends LivingEntityRenderState> {
    @Invoker("scale")
    void nebulavisuals$invokeScale(S state, MatrixStack matrices);
}
