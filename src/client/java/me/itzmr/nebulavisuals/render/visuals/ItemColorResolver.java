package me.itzmr.nebulavisuals.render.visuals;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.DyedColorComponent;
import net.minecraft.component.type.PotionContentsComponent;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.resource.Resource;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import org.jetbrains.annotations.Nullable;

import java.awt.Color;
import java.io.InputStream;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Определяет доминирующий яркий цвет активного {@link ItemStack} для режима {@code Item} в {@code ItemGlow}:
 * сочетает точный анализ текстур ассетов через {@link NativeImage} и семантический маппинг PvP-материалов.
 */
public final class ItemColorResolver {
    private static final Map<Item, Integer> ITEM_COLOR_CACHE = new ConcurrentHashMap<>();

    private ItemColorResolver() {}

    public static void clearCache() {
        ITEM_COLOR_CACHE.clear();
    }

    public static int resolveDominantColor(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return 0xFFE2E8F0;
        }

        PotionContentsComponent potion = stack.get(DataComponentTypes.POTION_CONTENTS);
        if (potion != null) {
            return boostVibrancy(0xFF000000 | potion.getColor());
        }

        DyedColorComponent dyed = stack.get(DataComponentTypes.DYED_COLOR);
        if (dyed != null) {
            return boostVibrancy(0xFF000000 | dyed.rgb());
        }

        Item item = stack.getItem();
        Integer cached = ITEM_COLOR_CACHE.get(item);
        if (cached != null) {
            return cached;
        }

        int resolved = computeItemColor(item);
        ITEM_COLOR_CACHE.put(item, resolved);
        return resolved;
    }

    private static int computeItemColor(Item item) {
        Integer semantic = resolveSemanticMaterialColor(item);
        if (semantic != null) {
            return semantic;
        }

        Identifier id = Registries.ITEM.getId(item);
        Integer sampled = sampleItemTextureDominantColor(id);
        if (sampled != null) {
            return sampled;
        }
        return 0xFFD8E0E8;
    }

    @Nullable
    private static Integer resolveSemanticMaterialColor(Item item) {
        if (item == Items.TOTEM_OF_UNDYING) {
            return 0xFF7CE868;
        }
        if (item == Items.ENDER_PEARL || item == Items.ENDER_EYE) {
            return 0xFF34D399;
        }
        if (item == Items.END_CRYSTAL || item == Items.CHORUS_FRUIT || item == Items.POPPED_CHORUS_FRUIT) {
            return 0xFFE879F9;
        }
        if (item == Items.EXPERIENCE_BOTTLE) {
            return 0xFFA3E635;
        }
        if (item == Items.TRIDENT || item == Items.HEART_OF_THE_SEA) {
            return 0xFF2DD4BF;
        }
        if (item == Items.MACE) {
            return 0xFFC4B5FD;
        }
        if (item == Items.ENCHANTED_GOLDEN_APPLE || item == Items.GOLDEN_APPLE
                || item == Items.GOLDEN_CARROT || item == Items.GLISTERING_MELON_SLICE) {
            return 0xFFFFD23F;
        }
        if (item == Items.BOW || item == Items.CROSSBOW) {
            return 0xFFE6B87A;
        }
        if (item == Items.SHIELD) {
            return 0xFFD8E0E8;
        }

        Identifier id = Registries.ITEM.getId(item);
        String path = id.getPath();
        if (path.contains("netherite") || path.contains("ancient_debris")) {
            return 0xFF7B6D8D;
        }
        if (path.contains("diamond")) {
            return 0xFF4EE2EC;
        }
        if (path.contains("emerald")) {
            return 0xFF4ADE80;
        }
        if (path.contains("gold") || path.contains("golden")) {
            return 0xFFFFD23F;
        }
        if (path.contains("iron") || path.contains("chainmail") || path.equals("shears") || path.equals("flint_and_steel")) {
            return 0xFFD8E0E8;
        }
        if (path.contains("amethyst")) {
            return 0xFFC084FC;
        }
        if (path.contains("redstone")) {
            return 0xFFF87171;
        }
        if (path.contains("lapis")) {
            return 0xFF60A5FA;
        }
        if (path.contains("copper")) {
            return 0xFFF59E6C;
        }
        return null;
    }

    @Nullable
    private static Integer sampleItemTextureDominantColor(Identifier itemId) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.getResourceManager() == null || itemId == null) {
            return null;
        }
        Identifier[] candidates = {
                Identifier.of(itemId.getNamespace(), "textures/item/" + itemId.getPath() + ".png"),
                Identifier.of(itemId.getNamespace(), "textures/block/" + itemId.getPath() + ".png")
        };
        for (Identifier texId : candidates) {
            Optional<Resource> res = client.getResourceManager().getResource(texId);
            if (res.isEmpty()) {
                continue;
            }
            try (InputStream in = res.get().getInputStream();
                 NativeImage img = NativeImage.read(in)) {
                int bestColor = extractBrightDominantFromImage(img);
                if (bestColor != 0) {
                    return bestColor;
                }
            } catch (Exception ignored) {
            }
        }
        return null;
    }

    private static int extractBrightDominantFromImage(NativeImage img) {
        int w = img.getWidth();
        int h = img.getHeight();
        // Гистограмма по 24 оттенкам + отдельный нейтральный бин
        final int hueBins = 24;
        float[] hueWeights = new float[hueBins];
        double[] sumR = new double[hueBins];
        double[] sumG = new double[hueBins];
        double[] sumB = new double[hueBins];

        double neutralWeight = 0.0;
        double neutralR = 0.0;
        double neutralG = 0.0;
        double neutralB = 0.0;

        float[] hsb = new float[3];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int argb = img.getColorArgb(x, y);
                int a = (argb >>> 24) & 0xFF;
                if (a < 80) {
                    continue;
                }
                int r = (argb >>> 16) & 0xFF;
                int g = (argb >>> 8) & 0xFF;
                int b = argb & 0xFF;
                Color.RGBtoHSB(r, g, b, hsb);
                float sat = hsb[1];
                float bri = hsb[2];
                if (bri < 0.16f) {
                    continue;
                }
                if (sat >= 0.18f) {
                    int bin = Math.min(hueBins - 1, Math.max(0, (int) (hsb[0] * hueBins)));
                    float weight = (0.25f + sat * 1.45f) * (0.30f + bri * 0.70f);
                    hueWeights[bin] += weight;
                    sumR[bin] += r * weight;
                    sumG[bin] += g * weight;
                    sumB[bin] += b * weight;
                } else {
                    float wN = 0.25f + bri * 0.75f;
                    neutralWeight += wN;
                    neutralR += r * wN;
                    neutralG += g * wN;
                    neutralB += b * wN;
                }
            }
        }

        int bestBin = -1;
        float bestWeight = 0.0f;
        for (int i = 0; i < hueBins; i++) {
            if (hueWeights[i] > bestWeight) {
                bestWeight = hueWeights[i];
                bestBin = i;
            }
        }

        if (bestBin >= 0 && bestWeight > 0.01f) {
            int r = Math.clamp((int) Math.round(sumR[bestBin] / bestWeight), 0, 255);
            int g = Math.clamp((int) Math.round(sumG[bestBin] / bestWeight), 0, 255);
            int b = Math.clamp((int) Math.round(sumB[bestBin] / bestWeight), 0, 255);
            return boostVibrancy(0xFF000000 | (r << 16) | (g << 8) | b);
        }

        if (neutralWeight > 0.01) {
            int r = Math.clamp((int) Math.round(neutralR / neutralWeight), 160, 245);
            int g = Math.clamp((int) Math.round(neutralG / neutralWeight), 160, 245);
            int b = Math.clamp((int) Math.round(neutralB / neutralWeight), 165, 250);
            return 0xFF000000 | (r << 16) | (g << 8) | b;
        }
        return 0;
    }

    private static int boostVibrancy(int argb) {
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = argb & 0xFF;
        float[] hsb = Color.RGBtoHSB(r, g, b, null);
        float sat = hsb[1] > 0.12f ? Math.max(hsb[1], 0.58f) : hsb[1];
        float bri = Math.max(hsb[2], 0.78f);
        return 0xFF000000 | (MathHelper.hsvToRgb(hsb[0], Math.min(1.0f, sat), Math.min(1.0f, bri)) & 0x00FFFFFF);
    }
}
