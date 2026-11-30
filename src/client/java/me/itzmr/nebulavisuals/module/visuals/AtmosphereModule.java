package me.itzmr.nebulavisuals.module.visuals;

import me.itzmr.nebulavisuals.module.BooleanSetting;
import me.itzmr.nebulavisuals.module.Category;
import me.itzmr.nebulavisuals.module.ModeSetting;
import me.itzmr.nebulavisuals.module.SliderSetting;
import me.itzmr.nebulavisuals.module.VisualModule;
import me.itzmr.nebulavisuals.render.engine2d.util.ColorUtil;
import me.itzmr.nebulavisuals.render.visuals.AtmosphereRenderer;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.TallPlantBlock;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.attribute.EnvironmentAttributes;

import java.util.List;

/**
 * Модуль {@code Atmosphere} (категория {@link Category#VISUALS}):
 * <ul>
 *   <li>6 уникальных процедурных шейдеров неба (3 обычных + 3 космических с {@code Aurora});</li>
 *   <li>плавный автоматический туман от полуакцентного цвета неба с непрерывным затуханием ночью и при дожде;</li>
 *   <li>кастомная растительность на всех 6 небесах с отдельной палитрой для обычных и космических небес;</li>
 *   <li>живое колыхание листвы и травы по ветру и лёгкие падающие листья.</li>
 * </ul>
 */
public class AtmosphereModule extends VisualModule {
    public static final String WEATHER_DEFAULT = "Default";
    public static final String WEATHER_CLEAR = "Clear";
    public static final String WEATHER_RAIN = "Rain";
    public static final String WEATHER_THUNDER = "Thunder";
    public static final List<String> WEATHER_MODES = List.of(
            WEATHER_DEFAULT, WEATHER_CLEAR, WEATHER_RAIN, WEATHER_THUNDER
    );

    // 3 обычных неба
    public static final String SKY_GOLDEN_SUNSET = "Golden Sunset";
    public static final String SKY_ALPINE_CLEAR = "Alpine Clear";
    public static final String SKY_CRIMSON_TWILIGHT = "Crimson Twilight";

    // 3 космических неба
    public static final String SKY_NEBULA = "Nebula";
    public static final String SKY_AURORA = "Aurora";
    public static final String SKY_STARFALL = "Starfall";

    public static final List<String> NORMAL_SKIES = List.of(
            SKY_GOLDEN_SUNSET, SKY_ALPINE_CLEAR, SKY_CRIMSON_TWILIGHT
    );
    public static final List<String> COSMIC_SKIES = List.of(
            SKY_NEBULA, SKY_AURORA, SKY_STARFALL
    );
    public static final List<String> SKY_NAMES = List.of(
            SKY_GOLDEN_SUNSET, SKY_ALPINE_CLEAR, SKY_CRIMSON_TWILIGHT,
            SKY_NEBULA, SKY_AURORA, SKY_STARFALL
    );

    // Палитры кастомной растительности
    public static final String FOLIAGE_ORANGE = "Orange";
    public static final String FOLIAGE_RED = "Red";
    public static final String FOLIAGE_GREEN = "Green";
    public static final String FOLIAGE_DARK_GREEN = "Dark Green";
    public static final String FOLIAGE_DEEP_TEAL = "Deep Teal";

    public static final List<String> NORMAL_FOLIAGE_COLORS = List.of(
            FOLIAGE_ORANGE, FOLIAGE_RED, FOLIAGE_GREEN
    );
    public static final List<String> COSMIC_FOLIAGE_COLORS = List.of(
            FOLIAGE_GREEN, FOLIAGE_DARK_GREEN, FOLIAGE_DEEP_TEAL
    );
    public static final List<String> ALL_FOLIAGE_COLORS = List.of(
            FOLIAGE_ORANGE, FOLIAGE_RED, FOLIAGE_GREEN, FOLIAGE_DARK_GREEN, FOLIAGE_DEEP_TEAL
    );

    // Полуакцентные цвета тумана: день, закат/рассвет, ночь (в тон ночного неба)
    private static final int FOG_DAY_GOLDEN_SUNSET = 0xFFD9986A;
    private static final int FOG_SUNSET_GOLDEN_SUNSET = 0xFFD97E4A;
    private static final int FOG_NIGHT_GOLDEN_SUNSET = 0xFF0A0B1B;

    private static final int FOG_DAY_ALPINE_CLEAR = 0xFF9AC4E6;
    private static final int FOG_SUNSET_ALPINE_CLEAR = 0xFFD29E8A;
    private static final int FOG_NIGHT_ALPINE_CLEAR = 0xFF080E1E;

    private static final int FOG_DAY_CRIMSON_TWILIGHT = 0xFFA67C9E;
    private static final int FOG_SUNSET_CRIMSON_TWILIGHT = 0xFFB84E6E;
    private static final int FOG_NIGHT_CRIMSON_TWILIGHT = 0xFF0C0714;

    private static final int FOG_DAY_NEBULA = 0xFF2E2759;
    private static final int FOG_SUNSET_NEBULA = 0xFF281F4E;
    private static final int FOG_NIGHT_NEBULA = 0xFF09071A;

    private static final int FOG_DAY_AURORA = 0xFF1D4858;
    private static final int FOG_SUNSET_AURORA = 0xFF183A4B;
    private static final int FOG_NIGHT_AURORA = 0xFF06131D;

    private static final int FOG_DAY_STARFALL = 0xFF182242;
    private static final int FOG_SUNSET_STARFALL = 0xFF151E3B;
    private static final int FOG_NIGHT_STARFALL = 0xFF050918;

    // Палитры листвы и травы — обычные небеса
    private static final int ORANGE_UNIFORM = 0xFFE27C26;
    private static final int ORANGE_COPPER = 0xFFC94B22;
    private static final int ORANGE_AMBER = 0xFFE67C22;
    private static final int ORANGE_GOLD = 0xFFF0AD32;
    private static final int ORANGE_GRASS_LOW = 0xFFCF7B26;
    private static final int ORANGE_GRASS_HIGH = 0xFFE5A436;

    private static final int RED_UNIFORM = 0xFFCA3B30;
    private static final int RED_CRIMSON = 0xFFA92629;
    private static final int RED_SCARLET = 0xFFD13A2E;
    private static final int RED_RUSSET = 0xFFE25D2C;
    private static final int RED_GRASS_LOW = 0xFFB8392D;
    private static final int RED_GRASS_HIGH = 0xFFD65432;

    // Насыщенный зелёный (#3CA84C для космоса и яркий зелёный для обычных)
    private static final int GREEN_UNIFORM = 0xFF3CA84C;
    private static final int GREEN_PINE = 0xFF28823A;
    private static final int GREEN_EMERALD = 0xFF3CA84C;
    private static final int GREEN_LIME = 0xFF68C252;
    private static final int GREEN_GRASS_LOW = 0xFF329240;
    private static final int GREEN_GRASS_HIGH = 0xFF56B854;

    // Глубокий тёмно-зелёный (#1E5E32)
    private static final int DARK_GREEN_UNIFORM = 0xFF1E5E32;
    private static final int DARK_GREEN_LOW = 0xFF134222;
    private static final int DARK_GREEN_MID = 0xFF1E5E32;
    private static final int DARK_GREEN_HIGH = 0xFF2D7A44;
    private static final int DARK_GREEN_GRASS_LOW = 0xFF184F2A;
    private static final int DARK_GREEN_GRASS_HIGH = 0xFF276D3D;

    // Тёмно-зелёный с лёгким тёмно-синим отливом (#184D4A / #1A4552)
    private static final int DEEP_TEAL_UNIFORM = 0xFF184D4A;
    private static final int DEEP_TEAL_LOW = 0xFF163C4D;
    private static final int DEEP_TEAL_MID = 0xFF184D4A;
    private static final int DEEP_TEAL_HIGH = 0xFF22635D;
    private static final int DEEP_TEAL_GRASS_LOW = 0xFF18424D;
    private static final int DEEP_TEAL_GRASS_HIGH = 0xFF1E5955;

    private String lastNormalFoliage = FOLIAGE_ORANGE;
    private String lastCosmicFoliage = FOLIAGE_GREEN;
    private boolean syncingFoliageList = false;

    public final BooleanSetting customSky = new BooleanSetting(
            "Custom Sky",
            "Replace vanilla sky with procedural shader skybox",
            true
    ) {
        @Override
        public void setValue(Boolean value) {
            super.setValue(value);
            syncFoliageModesForSky();
        }
    };
    public final ModeSetting sky = new ModeSetting(
            "Sky",
            "Select procedural sky shader (3 atmospheric + 3 cosmic)",
            SKY_GOLDEN_SUNSET,
            SKY_NAMES,
            () -> Boolean.TRUE.equals(customSky.getValue())
    ) {
        @Override
        public void setValue(String value) {
            super.setValue(value);
            syncFoliageModesForSky();
        }
    };
    public final BooleanSetting customFog = new BooleanSetting(
            "Custom Fog",
            "Smooth atmospheric fog tinted from selected sky with day/sunset/night & rain dynamics",
            true,
            () -> Boolean.TRUE.equals(customSky.getValue())
    );
    public final SliderSetting fogDistance = new SliderSetting(
            "Fog Distance",
            "Atmospheric fog distance multiplier",
            1.0, 0.2, 2.0, 0.05, "x",
            () -> Boolean.TRUE.equals(customSky.getValue()) && Boolean.TRUE.equals(customFog.getValue())
    );
    public final BooleanSetting customFoliage = new BooleanSetting(
            "Custom Foliage",
            "Recolor grass and tree foliage with sky-appropriate color palettes",
            true
    );
    public final ModeSetting foliageColor = new ModeSetting(
            "Foliage Color",
            "Base color palette for grass and leaves",
            FOLIAGE_ORANGE,
            NORMAL_FOLIAGE_COLORS,
            () -> Boolean.TRUE.equals(customFoliage.getValue())
    ) {
        @Override
        public void setValue(String value) {
            super.setValue(value);
            if (!syncingFoliageList && getValue() != null) {
                if (isCosmicSky()) {
                    lastCosmicFoliage = getValue();
                } else {
                    lastNormalFoliage = getValue();
                }
            }
        }
    };
    public final BooleanSetting shadeVariation = new BooleanSetting(
            "Shade Variation",
            "Smooth shade variation across trees and grass patches",
            true,
            () -> Boolean.TRUE.equals(customFoliage.getValue())
    );
    public final BooleanSetting wind = new BooleanSetting(
            "Wind",
            "Gentle foliage sway along unified wind direction and falling leaves",
            true
    );
    public final BooleanSetting customTime = new BooleanSetting(
            "Custom Time",
            "Override client-side time of day for sky and lighting visuals",
            false
    );
    public final SliderSetting time = new SliderSetting(
            "Time",
            "Client-side time of day in ticks (0 - 24000)",
            6000.0, 0.0, 24000.0, 100.0, " t",
            () -> Boolean.TRUE.equals(customTime.getValue())
    );
    public final ModeSetting weather = new ModeSetting(
            "Weather",
            "Client-side weather override",
            WEATHER_DEFAULT,
            WEATHER_MODES
    );
    public final BooleanSetting customSaturation = new BooleanSetting(
            "Custom Saturation",
            "Adjust 3D world color saturation via lightweight post-shader",
            false
    );
    public final SliderSetting saturation = new SliderSetting(
            "Saturation",
            "3D world color saturation multiplier (0.0 = grayscale, 2.0 = vibrant)",
            1.25, 0.0, 2.0, 0.05, "x",
            () -> Boolean.TRUE.equals(customSaturation.getValue())
    );

    public AtmosphereModule() {
        super(
                "Atmosphere",
                "6 procedural skies, smooth adaptive fog, customizable foliage & wind",
                Category.VISUALS,
                false
        );
        addSettings(
                customSky,
                sky,
                customFog,
                fogDistance,
                customFoliage,
                foliageColor,
                shadeVariation,
                wind,
                customTime,
                time,
                weather,
                customSaturation,
                saturation
        );
        syncFoliageModesForSky();
    }

    public boolean isCustomTimeActive() {
        return isEnabled() && Boolean.TRUE.equals(customTime.getValue());
    }

    public long getCustomTimeTicks() {
        return Math.round(time.getValue());
    }

    public String getWeatherOverride() {
        if (!isEnabled()) {
            return WEATHER_DEFAULT;
        }
        String w = weather.getValue();
        return w != null ? w : WEATHER_DEFAULT;
    }

    public static List<String> getFoliageColorsForSky(boolean customSkyEnabled, String skyName) {
        if (!customSkyEnabled) {
            return ALL_FOLIAGE_COLORS;
        }
        return COSMIC_SKIES.contains(skyName) ? COSMIC_FOLIAGE_COLORS : NORMAL_FOLIAGE_COLORS;
    }

    private void syncFoliageModesForSky() {
        boolean customSkyOn = Boolean.TRUE.equals(customSky.getValue());
        boolean cosmic = isCosmicSky();
        List<String> targetList = getFoliageColorsForSky(customSkyOn, sky.getValue());
        String current = foliageColor.getValue();
        String targetValue;
        if (current != null && targetList.contains(current)) {
            targetValue = current;
        } else {
            String remembered = cosmic ? lastCosmicFoliage : lastNormalFoliage;
            targetValue = targetList.contains(remembered) ? remembered : targetList.get(0);
        }
        syncingFoliageList = true;
        try {
            foliageColor.setAvailableModes(targetList, targetValue);
        } finally {
            syncingFoliageList = false;
        }
    }

    @Override
    public void resetToDefault() {
        lastNormalFoliage = FOLIAGE_ORANGE;
        lastCosmicFoliage = FOLIAGE_GREEN;
        super.resetToDefault();
        syncFoliageModesForSky();
    }

    public boolean isNormalSky() {
        return !isCosmicSky();
    }

    public boolean isCosmicSky() {
        return COSMIC_SKIES.contains(sky.getValue());
    }

    public boolean isCustomSkyActive() {
        return isEnabled() && Boolean.TRUE.equals(customSky.getValue());
    }

    public boolean isCustomFogActive() {
        return isEnabled() && Boolean.TRUE.equals(customSky.getValue()) && Boolean.TRUE.equals(customFog.getValue());
    }

    public boolean isFoliageOverrideActive() {
        return isEnabled() && Boolean.TRUE.equals(customFoliage.getValue());
    }

    /**
     * Режим тонирования земляной боковины дёрна ({@code grass_block_side}):
     * {@code -1} = без тонирования, {@code 1} = прохладный тёмный (космос / Dark Green / Deep Teal),
     * {@code 2} = тёплый оранжево-янтарный (обычные небеса / Orange / Red).
     */
    public int resolveGrassSideTintMode() {
        if (!isFoliageOverrideActive()) {
            return -1;
        }
        if (Boolean.TRUE.equals(customSky.getValue())) {
            return isCosmicSky() ? 1 : 2;
        }
        String colorMode = foliageColor.getValue();
        if (FOLIAGE_DARK_GREEN.equals(colorMode) || FOLIAGE_DEEP_TEAL.equals(colorMode)) {
            return 1;
        }
        if (FOLIAGE_ORANGE.equals(colorMode) || FOLIAGE_RED.equals(colorMode)) {
            return 2;
        }
        return -1;
    }

    public boolean isWindActive() {
        return isEnabled() && Boolean.TRUE.equals(wind.getValue());
    }

    public boolean isLeafParticlesActive() {
        return isEnabled() && isWindActive() && isFoliageOverrideActive();
    }

    public int resolveSkyIndex() {
        String current = sky.getValue();
        return switch (current) {
            case SKY_ALPINE_CLEAR -> 1;
            case SKY_CRIMSON_TWILIGHT -> 2;
            case SKY_NEBULA -> 3;
            case SKY_AURORA -> 4;
            case SKY_STARFALL -> 5;
            default -> 0;
        };
    }

    public long computeChunkRebuildSignature() {
        if (!isEnabled()) {
            return 0L;
        }
        long sig = 1L;
        if (isFoliageOverrideActive()) {
            sig |= 2L;
            int colorIdx = switch (foliageColor.getValue()) {
                case FOLIAGE_RED -> 1;
                case FOLIAGE_GREEN -> 2;
                case FOLIAGE_DARK_GREEN -> 3;
                case FOLIAGE_DEEP_TEAL -> 4;
                default -> 0;
            };
            sig |= ((long) (colorIdx + 1)) << 2;
            if (Boolean.TRUE.equals(shadeVariation.getValue())) {
                sig |= 1L << 6;
            }
        }
        if (isWindActive()) {
            sig |= 1L << 7;
        }
        int sideMode = resolveGrassSideTintMode();
        if (sideMode > 0) {
            sig |= ((long) sideMode) << 8;
        }
        return sig;
    }

    public static boolean isSwayingFoliage(BlockState state) {
        if (state == null) {
            return false;
        }
        if (state.isIn(BlockTags.LEAVES)) {
            return true;
        }
        Block b = state.getBlock();
        return b == Blocks.SHORT_GRASS
                || b == Blocks.TALL_GRASS
                || b == Blocks.FERN
                || b == Blocks.LARGE_FERN
                || b == Blocks.SHORT_DRY_GRASS
                || b == Blocks.TALL_DRY_GRASS;
    }

    public static boolean shouldSwayVertex(BlockState state, float localY) {
        if (state == null) {
            return false;
        }
        if ((state.getBlock() == Blocks.TALL_GRASS || state.getBlock() == Blocks.LARGE_FERN)
                && state.contains(TallPlantBlock.HALF)
                && state.get(TallPlantBlock.HALF) == DoubleBlockHalf.UPPER) {
            return localY > 0.05f;
        }
        return localY > 0.4f;
    }

    public int resolveGrassColorRgb(int x, int y, int z) {
        String colorMode = foliageColor.getValue();
        if (!Boolean.TRUE.equals(shadeVariation.getValue())) {
            return getUniformFoliageRgb(colorMode);
        }
        float n = sampleClusterNoise(x, y, z, 0.11f);
        float t = smoothstep(0.24f, 0.78f, n);
        int low;
        int high;
        switch (colorMode) {
            case FOLIAGE_RED -> {
                low = RED_GRASS_LOW;
                high = RED_GRASS_HIGH;
            }
            case FOLIAGE_GREEN -> {
                low = GREEN_GRASS_LOW;
                high = GREEN_GRASS_HIGH;
            }
            case FOLIAGE_DARK_GREEN -> {
                low = DARK_GREEN_GRASS_LOW;
                high = DARK_GREEN_GRASS_HIGH;
            }
            case FOLIAGE_DEEP_TEAL -> {
                low = DEEP_TEAL_GRASS_LOW;
                high = DEEP_TEAL_GRASS_HIGH;
            }
            default -> {
                low = ORANGE_GRASS_LOW;
                high = ORANGE_GRASS_HIGH;
            }
        }
        return ColorUtil.lerp(0xFF000000 | low, 0xFF000000 | high, t) & 0x00FFFFFF;
    }

    public int resolveVegetationBlockRgb(BlockState state, BlockPos pos) {
        int x = pos != null ? pos.getX() : 0;
        int y = pos != null ? pos.getY() : 0;
        int z = pos != null ? pos.getZ() : 0;
        if (state != null && state.isIn(BlockTags.LEAVES)) {
            return resolveFoliageClusterColorRgb(x, y, z);
        }
        return resolveGrassColorRgb(x, y, z);
    }

    public int resolveFoliageClusterColorRgb(int x, int y, int z) {
        String colorMode = foliageColor.getValue();
        if (!Boolean.TRUE.equals(shadeVariation.getValue())) {
            return getUniformFoliageRgb(colorMode);
        }
        float treeNoise = sampleClusterNoise(x, y, z, 0.092f);
        float branchNoise = sampleClusterNoise(x - 47, y + 19, z + 29, 0.23f);
        float t = smoothstep(0.16f, 0.84f, treeNoise * 0.74f + branchNoise * 0.26f);

        int low;
        int mid;
        int high;
        switch (colorMode) {
            case FOLIAGE_RED -> {
                low = RED_CRIMSON;
                mid = RED_SCARLET;
                high = RED_RUSSET;
            }
            case FOLIAGE_GREEN -> {
                low = GREEN_PINE;
                mid = GREEN_EMERALD;
                high = GREEN_LIME;
            }
            case FOLIAGE_DARK_GREEN -> {
                low = DARK_GREEN_LOW;
                mid = DARK_GREEN_MID;
                high = DARK_GREEN_HIGH;
            }
            case FOLIAGE_DEEP_TEAL -> {
                low = DEEP_TEAL_LOW;
                mid = DEEP_TEAL_MID;
                high = DEEP_TEAL_HIGH;
            }
            default -> {
                low = ORANGE_COPPER;
                mid = ORANGE_AMBER;
                high = ORANGE_GOLD;
            }
        }
        if (t < 0.5f) {
            return ColorUtil.lerp(0xFF000000 | low, 0xFF000000 | mid, t * 2.0f) & 0x00FFFFFF;
        }
        return ColorUtil.lerp(0xFF000000 | mid, 0xFF000000 | high, (t - 0.5f) * 2.0f) & 0x00FFFFFF;
    }

    public int resolveRandomLeafParticleColor() {
        String colorMode = foliageColor.getValue();
        if (!Boolean.TRUE.equals(shadeVariation.getValue())) {
            return 0xFF000000 | getUniformFoliageRgb(colorMode);
        }
        double roll = Math.random();
        return switch (colorMode) {
            case FOLIAGE_RED -> roll < 0.34 ? (0xFF000000 | RED_CRIMSON)
                    : (roll < 0.68 ? (0xFF000000 | RED_SCARLET) : (0xFF000000 | RED_RUSSET));
            case FOLIAGE_GREEN -> roll < 0.34 ? (0xFF000000 | GREEN_PINE)
                    : (roll < 0.68 ? (0xFF000000 | GREEN_EMERALD) : (0xFF000000 | GREEN_LIME));
            case FOLIAGE_DARK_GREEN -> roll < 0.34 ? (0xFF000000 | DARK_GREEN_LOW)
                    : (roll < 0.68 ? (0xFF000000 | DARK_GREEN_MID) : (0xFF000000 | DARK_GREEN_HIGH));
            case FOLIAGE_DEEP_TEAL -> roll < 0.34 ? (0xFF000000 | DEEP_TEAL_LOW)
                    : (roll < 0.68 ? (0xFF000000 | DEEP_TEAL_MID) : (0xFF000000 | DEEP_TEAL_HIGH));
            default -> roll < 0.34 ? (0xFF000000 | ORANGE_COPPER)
                    : (roll < 0.68 ? (0xFF000000 | ORANGE_AMBER) : (0xFF000000 | ORANGE_GOLD));
        };
    }

    private static int getUniformFoliageRgb(String colorMode) {
        return switch (colorMode) {
            case FOLIAGE_RED -> RED_UNIFORM;
            case FOLIAGE_GREEN -> GREEN_UNIFORM;
            case FOLIAGE_DARK_GREEN -> DARK_GREEN_UNIFORM;
            case FOLIAGE_DEEP_TEAL -> DEEP_TEAL_UNIFORM;
            default -> ORANGE_UNIFORM;
        };
    }

    public float resolveEffectiveFogDistance() {
        float base = fogDistance.getValue().floatValue();
        float rain = AtmosphereRenderer.getRainStrength();
        float presetMul = isCosmicSky() ? 1.05f : 0.92f;
        float weatherMul = 1.0f - rain * 0.30f;
        return Math.clamp(base * presetMul * weatherMul, 0.12f, 2.5f);
    }

    /**
     * Вычисляет целевой цвет тумана непрерывно и плавно по высоте солнца ({@code SUN_ANGLE_VISUAL}):
     * {@code dayFactor = smoothstep(-0.25, 0.35, sunHeight)},
     * {@code sunsetFactor = exp(-((sunHeight - 0.02) / 0.14)^2)}.
     */
    public int resolveTargetFogColorArgb(Camera camera, float tickProgress) {
        float sunHeight = resolveSunHeight(camera, tickProgress);
        float dayFactor = smoothstep(-0.25f, 0.35f, sunHeight);
        float sunsetFactor = (float) Math.exp(-Math.pow((sunHeight - 0.02f) / 0.14f, 2.0));

        int dayCol;
        int sunsetCol;
        int nightCol;
        switch (sky.getValue()) {
            case SKY_ALPINE_CLEAR -> {
                dayCol = FOG_DAY_ALPINE_CLEAR;
                sunsetCol = FOG_SUNSET_ALPINE_CLEAR;
                nightCol = FOG_NIGHT_ALPINE_CLEAR;
            }
            case SKY_CRIMSON_TWILIGHT -> {
                dayCol = FOG_DAY_CRIMSON_TWILIGHT;
                sunsetCol = FOG_SUNSET_CRIMSON_TWILIGHT;
                nightCol = FOG_NIGHT_CRIMSON_TWILIGHT;
            }
            case SKY_NEBULA -> {
                dayCol = FOG_DAY_NEBULA;
                sunsetCol = FOG_SUNSET_NEBULA;
                nightCol = FOG_NIGHT_NEBULA;
            }
            case SKY_AURORA -> {
                dayCol = FOG_DAY_AURORA;
                sunsetCol = FOG_SUNSET_AURORA;
                nightCol = FOG_NIGHT_AURORA;
            }
            case SKY_STARFALL -> {
                dayCol = FOG_DAY_STARFALL;
                sunsetCol = FOG_SUNSET_STARFALL;
                nightCol = FOG_NIGHT_STARFALL;
            }
            default -> {
                dayCol = FOG_DAY_GOLDEN_SUNSET;
                sunsetCol = FOG_SUNSET_GOLDEN_SUNSET;
                nightCol = FOG_NIGHT_GOLDEN_SUNSET;
            }
        }

        int clearCol = ColorUtil.lerp(nightCol, dayCol, dayFactor);
        float sunsetBlend = sunsetFactor * (isCosmicSky() ? 0.35f : 0.72f);
        clearCol = ColorUtil.lerp(clearCol, sunsetCol, sunsetBlend);

        MinecraftClient client = MinecraftClient.getInstance();
        float rain = client != null && client.world != null
                ? Math.clamp(client.world.getRainGradient(tickProgress), 0.0f, 1.0f)
                : AtmosphereRenderer.getRainStrength();
        float thunder = client != null && client.world != null
                ? Math.clamp(client.world.getThunderGradient(tickProgress), 0.0f, 1.0f)
                : AtmosphereRenderer.getThunderStrength();

        if (rain > 0.001f) {
            float spaceScale = isCosmicSky() ? 0.45f : 1.0f;
            float lum = (0.14f + 0.68f * Math.max(dayFactor, sunsetFactor * 0.45f) - thunder * 0.08f) * spaceScale;
            int stormCol = ColorUtil.argb(255,
                    Math.clamp(Math.round(112 * lum), 6, 255),
                    Math.clamp(Math.round(118 * lum), 7, 255),
                    Math.clamp(Math.round(132 * lum), 10, 255));
            return ColorUtil.lerp(clearCol, stormCol, rain * 0.85f);
        }
        return clearCol;
    }

    private static float resolveSunHeight(Camera camera, float tickProgress) {
        if (camera != null && camera.getEnvironmentAttributeInterpolator() != null) {
            try {
                Float sunAngleDeg = camera.getEnvironmentAttributeInterpolator().get(EnvironmentAttributes.SUN_ANGLE_VISUAL, tickProgress);
                if (sunAngleDeg != null) {
                    return MathHelper.cos(sunAngleDeg * ((float) Math.PI / 180.0f));
                }
            } catch (Throwable ignored) {
            }
        }
        return AtmosphereRenderer.getSunDirY();
    }

    private static float sampleClusterNoise(int x, int y, int z, float freq) {
        float fx = x * freq;
        float fy = y * (freq * 0.72f);
        float fz = z * freq;

        int ix = (int) Math.floor(fx);
        int iy = (int) Math.floor(fy);
        int iz = (int) Math.floor(fz);

        float tx = smoothUnit(fx - ix);
        float ty = smoothUnit(fy - iy);
        float tz = smoothUnit(fz - iz);

        float n000 = hash01(ix, iy, iz);
        float n100 = hash01(ix + 1, iy, iz);
        float n010 = hash01(ix, iy + 1, iz);
        float n110 = hash01(ix + 1, iy + 1, iz);
        float n001 = hash01(ix, iy, iz + 1);
        float n101 = hash01(ix + 1, iy, iz + 1);
        float n011 = hash01(ix, iy + 1, iz + 1);
        float n111 = hash01(ix + 1, iy + 1, iz + 1);

        float nx00 = n000 + (n100 - n000) * tx;
        float nx10 = n010 + (n110 - n010) * tx;
        float nx01 = n001 + (n101 - n001) * tx;
        float nx11 = n011 + (n111 - n011) * tx;

        float nxy0 = nx00 + (nx10 - nx00) * ty;
        float nxy1 = nx01 + (nx11 - nx01) * ty;
        return nxy0 + (nxy1 - nxy0) * tz;
    }

    private static float hash01(int x, int y, int z) {
        int h = x * 374761393 + y * 668265263 + z * 2147483647;
        h = (h ^ (h >>> 13)) * 1274126177;
        h ^= (h >>> 16);
        return (h & 0x00FFFFFF) / 16777215.0f;
    }

    private static float smoothUnit(float t) {
        return t * t * (3.0f - 2.0f * t);
    }

    private static float smoothstep(float edge0, float edge1, float x) {
        float t = Math.clamp((x - edge0) / Math.max(1e-5f, edge1 - edge0), 0.0f, 1.0f);
        return t * t * (3.0f - 2.0f * t);
    }
}
