package me.itzmr.nebulavisuals.render.visuals;

import com.mojang.blaze3d.textures.GpuTextureView;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.item.ItemRenderer;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.resource.Resource;
import net.minecraft.util.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.InputStream;
import java.util.Optional;

/**
 * Создаёт и кэширует обесцвеченные (grayscale) текстуры блика зачарования на базе ванильных
 * {@link ItemRenderer#ITEM_ENCHANTMENT_GLINT} и {@link ItemRenderer#ENTITY_ENCHANTMENT_GLINT},
 * чтобы {@code ColorModulator} в {@code RenderLayer.draw} чисто перекрашивал перелив без фиолетового смещения.
 */
public final class CustomEnchantGlintHelper {
    private static final Logger LOGGER = LoggerFactory.getLogger("NebulaVisuals/CustomEnchant");

    private static final Identifier GRAY_ITEM_GLINT_ID = Identifier.of("nebulavisuals", "dynamic/gray_enchanted_glint_item");
    private static final Identifier GRAY_ENTITY_GLINT_ID = Identifier.of("nebulavisuals", "dynamic/gray_enchanted_glint_entity");

    private static NativeImageBackedTexture grayItemTexture;
    private static NativeImageBackedTexture grayEntityTexture;
    private static boolean itemAttempted = false;
    private static boolean entityAttempted = false;

    private CustomEnchantGlintHelper() {}

    public static GpuTextureView getGrayscaleGlintView(boolean armorEntityGlint) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.getResourceManager() == null || client.getTextureManager() == null) {
            return null;
        }
        if (armorEntityGlint) {
            if (grayEntityTexture == null && !entityAttempted) {
                entityAttempted = true;
                grayEntityTexture = buildAndRegister(
                        client,
                        ItemRenderer.ENTITY_ENCHANTMENT_GLINT,
                        GRAY_ENTITY_GLINT_ID,
                        "nebula_gray_entity_glint"
                );
            }
            return grayEntityTexture != null ? grayEntityTexture.getGlTextureView() : null;
        }

        if (grayItemTexture == null && !itemAttempted) {
            itemAttempted = true;
            grayItemTexture = buildAndRegister(
                    client,
                    ItemRenderer.ITEM_ENCHANTMENT_GLINT,
                    GRAY_ITEM_GLINT_ID,
                    "nebula_gray_item_glint"
            );
        }
        return grayItemTexture != null ? grayItemTexture.getGlTextureView() : null;
    }

    public static void invalidate() {
        itemAttempted = false;
        entityAttempted = false;
        grayItemTexture = null;
        grayEntityTexture = null;
    }

    private static NativeImageBackedTexture buildAndRegister(
            MinecraftClient client,
            Identifier sourceId,
            Identifier targetId,
            String debugName
    ) {
        Optional<Resource> resOpt = client.getResourceManager().getResource(sourceId);
        if (resOpt.isEmpty()) {
            LOGGER.warn("Vanilla glint resource not found: {}", sourceId);
            return null;
        }
        try (InputStream stream = resOpt.get().getInputStream();
             NativeImage src = NativeImage.read(stream)) {
            int width = src.getWidth();
            int height = src.getHeight();
            NativeImage gray = new NativeImage(width, height, false);
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    int argb = src.getColorArgb(x, y);
                    int a = (argb >>> 24) & 0xFF;
                    int r = (argb >>> 16) & 0xFF;
                    int g = (argb >>> 8) & 0xFF;
                    int b = argb & 0xFF;
                    int peak = Math.max(r, Math.max(g, b));
                    int lum = (r * 30 + g * 59 + b * 11) / 100;
                    int intensity = Math.min(255, Math.round(peak * 0.85f + lum * 0.15f));
                    int out = (a << 24) | (intensity << 16) | (intensity << 8) | intensity;
                    gray.setColorArgb(x, y, out);
                }
            }
            NativeImageBackedTexture texture = new NativeImageBackedTexture(() -> debugName, gray);
            client.getTextureManager().registerTexture(targetId, texture);
            return texture;
        } catch (Exception e) {
            LOGGER.warn("Failed to build grayscale glint texture from {}: {}", sourceId, e.getMessage());
            return null;
        }
    }
}
