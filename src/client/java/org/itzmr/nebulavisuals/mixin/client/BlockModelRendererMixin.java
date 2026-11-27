package org.itzmr.nebulavisuals.mixin.client;

import me.itzmr.nebulavisuals.module.ModuleManager;
import me.itzmr.nebulavisuals.module.visuals.AtmosphereModule;
import me.itzmr.nebulavisuals.render.visuals.AtmosphereTerrainHelper;
import net.minecraft.block.BlockState;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.block.BlockModelRenderer;
import net.minecraft.client.render.model.BakedQuad;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.BlockRenderView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Помечает вершины листвы и травы на ванильном пути {@link BlockModelRenderer} (без Indigo)
 * для эффекта ветра и тонирования боковины {@code GRASS_BLOCK}.
 */
@Mixin(BlockModelRenderer.class)
public class BlockModelRendererMixin {

    @Redirect(
            method = "renderQuad",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/render/VertexConsumer;quad(Lnet/minecraft/client/util/math/MatrixStack$Entry;Lnet/minecraft/client/render/model/BakedQuad;[FFFFF[II)V"
            ),
            require = 0
    )
    private void nebulavisuals$wrapAtmosphereQuadConsumer(
            VertexConsumer instance,
            MatrixStack.Entry matrixEntry,
            BakedQuad quad,
            float[] brightnesses,
            float red,
            float green,
            float blue,
            float alpha,
            int[] lights,
            int overlay,
            BlockRenderView world,
            BlockState state,
            BlockPos pos,
            VertexConsumer originalConsumer,
            MatrixStack.Entry originalEntry,
            BakedQuad originalQuad,
            @Coerce Object lightmapCache,
            int i) {
        AtmosphereModule module = ModuleManager.getAtmosphereModule();
        float outR = red;
        float outG = green;
        float outB = blue;
        if (AtmosphereTerrainHelper.shouldTintGrassSideQuad(module, state, quad.tintIndex(), quad.face())) {
            int mode = module.resolveGrassSideTintMode();
            outR *= AtmosphereTerrainHelper.getGrassSideMulR(mode);
            outG *= AtmosphereTerrainHelper.getGrassSideMulG(mode);
            outB *= AtmosphereTerrainHelper.getGrassSideMulB(mode);
        } else if (AtmosphereTerrainHelper.shouldTintUntintedLeavesQuad(module, state, quad.tintIndex())) {
            int mulRgb = AtmosphereTerrainHelper.resolveNormalizedLeavesTintRgb(module, pos);
            outR *= ((mulRgb >>> 16) & 0xFF) / 255.0f;
            outG *= ((mulRgb >>> 8) & 0xFF) / 255.0f;
            outB *= (mulRgb & 0xFF) / 255.0f;
        }
        VertexConsumer target = AtmosphereTerrainHelper.wrapForQuad(instance, state, quad);
        target.quad(matrixEntry, quad, brightnesses, outR, outG, outB, alpha, lights, overlay);
    }
}
