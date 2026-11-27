package me.itzmr.nebulavisuals.render.visuals;

import me.itzmr.nebulavisuals.module.ModuleManager;
import me.itzmr.nebulavisuals.module.visuals.AtmosphereModule;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.model.BakedQuad;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

/**
 * Потокобезопасные хелперы модуля {@link AtmosphereModule} для построителей меша чанков:
 * пометка вершин листвы и травы для ветра и мягкое тонирование земляной боковины {@link Blocks#GRASS_BLOCK}.
 */
public final class AtmosphereTerrainHelper {
    public static final int ALPHA_NORMAL = 255;
    public static final int ALPHA_WIND = 254;

    // Прохладный тёмный сине-графитовый тон (~0.72 яркости) для космоса / Dark Green / Deep Teal
    private static final float COOL_MUL_R = 0.65f;
    private static final float COOL_MUL_G = 0.70f;
    private static final float COOL_MUL_B = 0.81f;

    // Тёплый оранжево-янтарный тон для обычных небес / Orange / Red
    private static final float WARM_MUL_R = 1.00f;
    private static final float WARM_MUL_G = 0.90f;
    private static final float WARM_MUL_B = 0.76f;

    private static final ThreadLocal<WindVertexConsumer> WIND_CONSUMER =
            ThreadLocal.withInitial(WindVertexConsumer::new);

    private AtmosphereTerrainHelper() {}

    public static boolean needsWindTagging(BlockState state) {
        if (state == null) {
            return false;
        }
        AtmosphereModule module = ModuleManager.getAtmosphereModule();
        return module != null
                && module.isWindActive()
                && AtmosphereModule.isSwayingFoliage(state);
    }

    public static boolean shouldTintGrassSideQuad(AtmosphereModule module, BlockState state, int tintIndex, Direction face) {
        if (module == null || state == null || tintIndex != -1 || face == null) {
            return false;
        }
        if (module.resolveGrassSideTintMode() <= 0) {
            return false;
        }
        if (state.isOf(net.minecraft.block.Blocks.GRASS_BLOCK)) {
            return face != Direction.UP;
        }
        return state.isOf(net.minecraft.block.Blocks.DIRT)
                || state.isOf(net.minecraft.block.Blocks.COARSE_DIRT)
                || state.isOf(net.minecraft.block.Blocks.ROOTED_DIRT)
                || state.isOf(net.minecraft.block.Blocks.FARMLAND)
                || state.isOf(net.minecraft.block.Blocks.MYCELIUM)
                || state.isOf(net.minecraft.block.Blocks.PODZOL)
                || state.isOf(net.minecraft.block.Blocks.DIRT_PATH)
                || state.isOf(net.minecraft.block.Blocks.MUD);
    }

    public static float getGrassSideMulR(int mode) {
        return mode == 1 ? COOL_MUL_R : (mode == 2 ? WARM_MUL_R : 1.0f);
    }

    public static float getGrassSideMulG(int mode) {
        return mode == 1 ? COOL_MUL_G : (mode == 2 ? WARM_MUL_G : 1.0f);
    }

    public static float getGrassSideMulB(int mode) {
        return mode == 1 ? COOL_MUL_B : (mode == 2 ? WARM_MUL_B : 1.0f);
    }

    public static int applyGrassSideTint(int argb, int mode) {
        if (mode <= 0) {
            return argb;
        }
        int r = Math.clamp(Math.round(((argb >>> 16) & 0xFF) * getGrassSideMulR(mode)), 0, 255);
        int g = Math.clamp(Math.round(((argb >>> 8) & 0xFF) * getGrassSideMulG(mode)), 0, 255);
        int b = Math.clamp(Math.round((argb & 0xFF) * getGrassSideMulB(mode)), 0, 255);
        return (argb & 0xFF000000) | (r << 16) | (g << 8) | b;
    }

    /**
     * Возвращает {@code true} для блоков листвы ({@link BlockTags#LEAVES}), не имеющих {@code tintIndex}
     * (например, {@code AZALEA_LEAVES}, {@code FLOWERING_AZALEA_LEAVES}, {@code CHERRY_LEAVES}),
     * чтобы перекрашивать их вертексным множителем выбранной палитры {@link AtmosphereModule}.
     */
    public static boolean shouldTintUntintedLeavesQuad(AtmosphereModule module, BlockState state, int tintIndex) {
        return module != null
                && state != null
                && tintIndex == -1
                && module.isFoliageOverrideActive()
                && state.isIn(BlockTags.LEAVES);
    }

    public static int resolveNormalizedLeavesTintRgb(AtmosphereModule module, BlockPos pos) {
        int x = pos != null ? pos.getX() : 0;
        int y = pos != null ? pos.getY() : 0;
        int z = pos != null ? pos.getZ() : 0;
        int rgb = module.resolveFoliageClusterColorRgb(x, y, z);
        float r = ((rgb >>> 16) & 0xFF) / 255.0f;
        float g = ((rgb >>> 8) & 0xFF) / 255.0f;
        float b = (rgb & 0xFF) / 255.0f;
        float maxC = Math.max(r, Math.max(g, b));
        if (maxC > 0.01f) {
            r /= maxC;
            g /= maxC;
            b /= maxC;
        } else {
            r = 1.0f;
            g = 1.0f;
            b = 1.0f;
        }
        int ir = Math.clamp(Math.round(r * 255.0f), 0, 255);
        int ig = Math.clamp(Math.round(g * 255.0f), 0, 255);
        int ib = Math.clamp(Math.round(b * 255.0f), 0, 255);
        return (ir << 16) | (ig << 8) | ib;
    }

    public static int applyRgbMultiplier(int argb, int mulRgb) {
        float mr = ((mulRgb >>> 16) & 0xFF) / 255.0f;
        float mg = ((mulRgb >>> 8) & 0xFF) / 255.0f;
        float mb = (mulRgb & 0xFF) / 255.0f;
        int r = Math.clamp(Math.round(((argb >>> 16) & 0xFF) * mr), 0, 255);
        int g = Math.clamp(Math.round(((argb >>> 8) & 0xFF) * mg), 0, 255);
        int b = Math.clamp(Math.round((argb & 0xFF) * mb), 0, 255);
        return (argb & 0xFF000000) | (r << 16) | (g << 8) | b;
    }

    public static int computeVertexAlphaByte(AtmosphereModule module, BlockState state, float localY) {
        if (module == null || state == null || !module.isWindActive()) {
            return ALPHA_NORMAL;
        }
        if (AtmosphereModule.isSwayingFoliage(state) && AtmosphereModule.shouldSwayVertex(state, localY)) {
            return ALPHA_WIND;
        }
        return ALPHA_NORMAL;
    }

    public static int applyVertexAlpha(int argb, int alphaByte) {
        return (alphaByte << 24) | (argb & 0x00FFFFFF);
    }

    public static VertexConsumer wrapForQuad(VertexConsumer delegate, BlockState state, BakedQuad quad) {
        AtmosphereModule module = ModuleManager.getAtmosphereModule();
        if (module == null || !needsWindTagging(state)) {
            return delegate;
        }
        WindVertexConsumer consumer = WIND_CONSUMER.get();
        consumer.begin(delegate, module, state, quad);
        return consumer;
    }

    private static final class WindVertexConsumer implements VertexConsumer {
        private VertexConsumer delegate;
        private AtmosphereModule module;
        private BlockState state;
        private BakedQuad quad;
        private int vertexIndex;

        void begin(VertexConsumer delegate, AtmosphereModule module, BlockState state, BakedQuad quad) {
            this.delegate = delegate;
            this.module = module;
            this.state = state;
            this.quad = quad;
            this.vertexIndex = 0;
        }

        @Override
        public VertexConsumer vertex(float x, float y, float z) {
            return delegate.vertex(x, y, z);
        }

        @Override
        public VertexConsumer color(int red, int green, int blue, int alpha) {
            return delegate.color(red, green, blue, alpha);
        }

        @Override
        public VertexConsumer color(int argb) {
            return delegate.color(argb);
        }

        @Override
        public VertexConsumer texture(float u, float v) {
            return delegate.texture(u, v);
        }

        @Override
        public VertexConsumer overlay(int u, int v) {
            return delegate.overlay(u, v);
        }

        @Override
        public VertexConsumer light(int u, int v) {
            return delegate.light(u, v);
        }

        @Override
        public VertexConsumer normal(float x, float y, float z) {
            return delegate.normal(x, y, z);
        }

        @Override
        public VertexConsumer lineWidth(float width) {
            return delegate.lineWidth(width);
        }

        @Override
        public void vertex(float x, float y, float z, int color, float u, float v, int overlay, int light,
                           float normalX, float normalY, float normalZ) {
            int outColor = color;
            if (quad != null && vertexIndex < 4) {
                float localY = quad.getPosition(vertexIndex).y();
                int alphaByte = computeVertexAlphaByte(module, state, localY);
                outColor = applyVertexAlpha(color, alphaByte);
                vertexIndex++;
            }
            delegate.vertex(x, y, z, outColor, u, v, overlay, light, normalX, normalY, normalZ);
        }

        @Override
        public void quad(MatrixStack.Entry matrixEntry, BakedQuad quad, float[] brightnesses,
                         float red, float green, float blue, float alpha, int[] lights, int overlay) {
            this.vertexIndex = 0;
            VertexConsumer.super.quad(matrixEntry, quad, brightnesses, red, green, blue, alpha, lights, overlay);
            this.delegate = null;
            this.quad = null;
        }
    }
}
