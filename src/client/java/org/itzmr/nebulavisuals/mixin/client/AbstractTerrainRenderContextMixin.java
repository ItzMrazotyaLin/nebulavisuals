package org.itzmr.nebulavisuals.mixin.client;

import me.itzmr.nebulavisuals.module.ModuleManager;
import me.itzmr.nebulavisuals.module.visuals.AtmosphereModule;
import me.itzmr.nebulavisuals.render.visuals.AtmosphereTerrainHelper;
import net.fabricmc.fabric.impl.client.indigo.renderer.mesh.MutableQuadViewImpl;
import net.fabricmc.fabric.impl.client.indigo.renderer.render.AbstractTerrainRenderContext;
import net.fabricmc.fabric.impl.client.indigo.renderer.render.BlockRenderInfo;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Помечает вершины листвы и травы для эффекта ветра и тонирует земляную боковину {@code GRASS_BLOCK}
 * при запекании чанков через Fabric Indigo.
 */
@Mixin(AbstractTerrainRenderContext.class)
public class AbstractTerrainRenderContextMixin {

    @Shadow
    @Final
    protected BlockRenderInfo blockInfo;

    @Inject(
            method = "bufferQuad(Lnet/fabricmc/fabric/impl/client/indigo/renderer/mesh/MutableQuadViewImpl;)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/fabricmc/fabric/impl/client/indigo/renderer/render/AbstractTerrainRenderContext;shadeQuad(Lnet/fabricmc/fabric/impl/client/indigo/renderer/mesh/MutableQuadViewImpl;ZZZ)V",
                    shift = At.Shift.AFTER
            ),
            require = 0
    )
    private void nebulavisuals$tagAtmosphereQuad(MutableQuadViewImpl quad, CallbackInfo ci) {
        if (blockInfo == null || blockInfo.blockState == null) {
            return;
        }
        AtmosphereModule module = ModuleManager.getAtmosphereModule();
        if (module == null || !module.isEnabled()) {
            return;
        }

        if (AtmosphereTerrainHelper.shouldTintGrassSideQuad(module, blockInfo.blockState, quad.tintIndex(), quad.lightFace())) {
            int mode = module.resolveGrassSideTintMode();
            for (int i = 0; i < 4; i++) {
                quad.color(i, AtmosphereTerrainHelper.applyGrassSideTint(quad.color(i), mode));
            }
            return;
        }

        if (AtmosphereTerrainHelper.shouldTintUntintedLeavesQuad(module, blockInfo.blockState, quad.tintIndex())) {
            int mulRgb = AtmosphereTerrainHelper.resolveNormalizedLeavesTintRgb(module, blockInfo.blockPos);
            for (int i = 0; i < 4; i++) {
                quad.color(i, AtmosphereTerrainHelper.applyRgbMultiplier(quad.color(i), mulRgb));
            }
        }

        if (AtmosphereTerrainHelper.needsWindTagging(blockInfo.blockState)) {
            for (int i = 0; i < 4; i++) {
                int alphaByte = AtmosphereTerrainHelper.computeVertexAlphaByte(module, blockInfo.blockState, quad.y(i));
                if (alphaByte != AtmosphereTerrainHelper.ALPHA_NORMAL) {
                    quad.color(i, AtmosphereTerrainHelper.applyVertexAlpha(quad.color(i), alphaByte));
                }
            }
        }
    }
}
