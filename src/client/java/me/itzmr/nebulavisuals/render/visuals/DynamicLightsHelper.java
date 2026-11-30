package me.itzmr.nebulavisuals.render.visuals;

import me.itzmr.nebulavisuals.module.ModuleManager;
import me.itzmr.nebulavisuals.module.utilities.DynamicLightsModule;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkSectionPos;
import net.minecraft.util.math.MathHelper;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Быстрый кэш и расчёт динамического освещения для модуля {@link DynamicLightsModule}.
 * Поддерживает обе руки игрока, горение {@code isOnFire()}, других игроков и выброшенные предметы,
 * а при выключении или смене позиции принудительно очищает освещение и перерисовывает затронутые секции чанков.
 */
public final class DynamicLightsHelper {
    private static final double MAX_SCAN_RANGE_SQ = 48.0 * 48.0;
    private static final int FIRE_LIGHT_LEVEL = 15;
    private static final int MAX_TRACKED_DIRTY_SECTIONS = 512;
    private static final Map<Item, Integer> ITEM_LIGHT_LEVELS = new IdentityHashMap<>();

    static {
        ITEM_LIGHT_LEVELS.put(Items.TORCH, 14);
        ITEM_LIGHT_LEVELS.put(Items.COPPER_TORCH, 14);
        ITEM_LIGHT_LEVELS.put(Items.SOUL_TORCH, 10);
        ITEM_LIGHT_LEVELS.put(Items.REDSTONE_TORCH, 7);
        ITEM_LIGHT_LEVELS.put(Items.LANTERN, 15);
        ITEM_LIGHT_LEVELS.put(Items.SOUL_LANTERN, 10);
        ITEM_LIGHT_LEVELS.put(Items.GLOWSTONE, 15);
        ITEM_LIGHT_LEVELS.put(Items.GLOWSTONE_DUST, 10);
        ITEM_LIGHT_LEVELS.put(Items.SEA_LANTERN, 15);
        ITEM_LIGHT_LEVELS.put(Items.SHROOMLIGHT, 15);
        ITEM_LIGHT_LEVELS.put(Items.OCHRE_FROGLIGHT, 15);
        ITEM_LIGHT_LEVELS.put(Items.VERDANT_FROGLIGHT, 15);
        ITEM_LIGHT_LEVELS.put(Items.PEARLESCENT_FROGLIGHT, 15);
        ITEM_LIGHT_LEVELS.put(Items.END_ROD, 14);
        ITEM_LIGHT_LEVELS.put(Items.LAVA_BUCKET, 15);
        ITEM_LIGHT_LEVELS.put(Items.MAGMA_BLOCK, 10);
        ITEM_LIGHT_LEVELS.put(Items.JACK_O_LANTERN, 15);
        ITEM_LIGHT_LEVELS.put(Items.GLOW_BERRIES, 14);
        ITEM_LIGHT_LEVELS.put(Items.CAMPFIRE, 15);
        ITEM_LIGHT_LEVELS.put(Items.SOUL_CAMPFIRE, 10);
        ITEM_LIGHT_LEVELS.put(Items.BLAZE_ROD, 12);
        ITEM_LIGHT_LEVELS.put(Items.BLAZE_POWDER, 9);
        ITEM_LIGHT_LEVELS.put(Items.FIRE_CHARGE, 12);
        ITEM_LIGHT_LEVELS.put(Items.NETHER_STAR, 15);
        ITEM_LIGHT_LEVELS.put(Items.BEACON, 15);
        ITEM_LIGHT_LEVELS.put(Items.SPECTRAL_ARROW, 10);
        ITEM_LIGHT_LEVELS.put(Items.ENCHANTED_GOLDEN_APPLE, 10);
        ITEM_LIGHT_LEVELS.put(Items.CRYING_OBSIDIAN, 10);
        ITEM_LIGHT_LEVELS.put(Items.RESPAWN_ANCHOR, 12);
        ITEM_LIGHT_LEVELS.put(Items.SEA_PICKLE, 12);
        ITEM_LIGHT_LEVELS.put(Items.AMETHYST_CLUSTER, 6);
        ITEM_LIGHT_LEVELS.put(Items.LARGE_AMETHYST_BUD, 4);
    }

    private record LightSource(double x, double y, double z, int level) {}

    private static volatile List<LightSource> activeSources = List.of();
    private static final List<LightSource> trackedSources = new ArrayList<>();
    private static final Set<Long> dirtySections = new HashSet<>();
    private static double smoothedSelfLevel = 0.0;
    private static long lastStepNs = 0L;
    private static long lastSourcesSignature = 0L;
    private static BlockPos lastSelfBlockPos = null;
    private static int lastSelfLightLevel = 0;

    private DynamicLightsHelper() {}

    public static void onModuleEnabled(MinecraftClient client) {
        lastSourcesSignature = -1L;
        lastStepNs = 0L;
    }

    public static void onModuleDisabled(MinecraftClient client) {
        activeSources = List.of();
        smoothedSelfLevel = 0.0;
        lastStepNs = 0L;
        if (client == null) {
            trackedSources.clear();
            dirtySections.clear();
            lastSelfBlockPos = null;
            lastSelfLightLevel = 0;
            lastSourcesSignature = 0L;
            return;
        }
        Runnable task = () -> clearAndRefreshWorld(client);
        if (client.isOnThread()) {
            task.run();
        } else {
            client.execute(task);
        }
    }

    public static void updateFrame(MinecraftClient client) {
        DynamicLightsModule module = ModuleManager.getDynamicLightsModule();
        if (module == null || !module.isEnabled() || client == null || client.world == null || client.player == null) {
            if (!trackedSources.isEmpty() || !dirtySections.isEmpty()) {
                activeSources = List.of();
                smoothedSelfLevel = 0.0;
                lastStepNs = 0L;
                clearAndRefreshWorld(client);
            } else {
                activeSources = List.of();
                smoothedSelfLevel = 0.0;
                lastStepNs = 0L;
            }
            return;
        }

        long now = System.nanoTime();
        float dt = lastStepNs == 0L ? 0.016f : MathHelper.clamp((now - lastStepNs) * 1.0e-9f, 0.0f, 0.05f);
        lastStepNs = now;

        boolean isSpectator = client.player.isSpectator();
        int targetSelfLevel = isSpectator
                ? 0
                : Math.max(
                        getItemLightLevel(client.player.getMainHandStack()),
                        Math.max(
                                getItemLightLevel(client.player.getOffHandStack()),
                                client.player.isOnFire() ? FIRE_LIGHT_LEVEL : 0
                        )
                );

        if (isSpectator) {
            smoothedSelfLevel = 0.0;
        } else {
            float blend = 1.0f - (float) Math.exp(-18.0 * dt);
            smoothedSelfLevel += (targetSelfLevel - smoothedSelfLevel) * blend;
            if (Math.abs(targetSelfLevel - smoothedSelfLevel) < 0.05) {
                smoothedSelfLevel = targetSelfLevel;
            }
        }

        List<LightSource> next = new ArrayList<>(8);
        int selfLight = MathHelper.clamp((int) Math.round(smoothedSelfLevel), 0, 15);
        if (selfLight > 0) {
            next.add(new LightSource(
                    client.player.getX(),
                    client.player.getEyeY() - 0.15,
                    client.player.getZ(),
                    selfLight
            ));
        }

        for (Entity entity : client.world.getEntities()) {
            if (entity == client.player || !entity.isAlive()) {
                continue;
            }
            if (entity.squaredDistanceTo(client.player) > MAX_SCAN_RANGE_SQ) {
                continue;
            }
            if (entity instanceof PlayerEntity other && !other.isSpectator()) {
                int lvl = Math.max(
                        getItemLightLevel(other.getMainHandStack()),
                        Math.max(getItemLightLevel(other.getOffHandStack()), other.isOnFire() ? FIRE_LIGHT_LEVEL : 0)
                );
                if (lvl > 0) {
                    next.add(new LightSource(other.getX(), other.getEyeY() - 0.15, other.getZ(), lvl));
                }
            } else if (entity instanceof ItemEntity itemEntity) {
                int lvl = Math.max(getItemLightLevel(itemEntity.getStack()), itemEntity.isOnFire() ? FIRE_LIGHT_LEVEL : 0);
                if (lvl > 0) {
                    next.add(new LightSource(itemEntity.getX(), itemEntity.getY() + 0.15, itemEntity.getZ(), lvl));
                }
            } else if (entity.isOnFire()) {
                next.add(new LightSource(entity.getX(), entity.getY() + entity.getHeight() * 0.5, entity.getZ(), FIRE_LIGHT_LEVEL));
            }
        }

        activeSources = next.isEmpty() ? List.of() : next;

        long signature = computeSourcesSignature(next);
        BlockPos curSelfPos = client.player.getBlockPos();
        if (signature != lastSourcesSignature || !curSelfPos.equals(lastSelfBlockPos) || selfLight != lastSelfLightLevel) {
            // Если старый свет полностью погас или игрок вышел из старой точки — обновляем старую область
            if (selfLight == 0 && lastSelfLightLevel > 0 && lastSelfBlockPos != null) {
                List<LightSource> gone = List.of(new LightSource(
                        lastSelfBlockPos.getX() + 0.5,
                        lastSelfBlockPos.getY() + 1.5,
                        lastSelfBlockPos.getZ() + 0.5,
                        lastSelfLightLevel
                ));
                refreshBlocksAndSections(client, gone, true);
            } else {
                scheduleSectionsForChange(client, trackedSources, next);
            }

            trackedSources.clear();
            trackedSources.addAll(next);
            lastSourcesSignature = signature;
            lastSelfBlockPos = curSelfPos.toImmutable();
            lastSelfLightLevel = selfLight;
        }
    }

    public static int getItemLightLevel(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return 0;
        }
        Item item = stack.getItem();
        Integer direct = ITEM_LIGHT_LEVELS.get(item);
        if (direct != null) {
            return direct;
        }
        if (item instanceof BlockItem blockItem) {
            int lum = blockItem.getBlock().getDefaultState().getLuminance();
            if (lum > 0) {
                return Math.min(15, lum);
            }
        }
        return 0;
    }

    public static int computeLightAt(BlockPos pos) {
        if (pos == null) {
            return 0;
        }
        return computeLightAt(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
    }

    public static int computeLightAt(double px, double py, double pz) {
        List<LightSource> sources = activeSources;
        if (sources.isEmpty()) {
            return 0;
        }
        double maxLight = 0.0;

        for (int i = 0; i < sources.size(); i++) {
            LightSource s = sources.get(i);
            double dx = px - s.x;
            double dy = py - s.y;
            double dz = pz - s.z;
            double distSq = dx * dx + dy * dy + dz * dz;
            double maxRadius = s.level;
            if (distSq < maxRadius * maxRadius) {
                double dist = Math.sqrt(distSq);
                double contrib = s.level - dist;
                if (contrib > maxLight) {
                    maxLight = contrib;
                }
            }
        }
        return MathHelper.clamp((int) Math.floor(maxLight), 0, 15);
    }

    public static void clear() {
        activeSources = List.of();
        trackedSources.clear();
        dirtySections.clear();
        smoothedSelfLevel = 0.0;
        lastStepNs = 0L;
        lastSourcesSignature = 0L;
        lastSelfBlockPos = null;
        lastSelfLightLevel = 0;
    }

    private static void clearAndRefreshWorld(MinecraftClient client) {
        if (client == null || client.world == null || client.worldRenderer == null) {
            clear();
            return;
        }
        List<LightSource> toClear = new ArrayList<>(trackedSources);
        if (toClear.isEmpty() && client.player != null) {
            toClear.add(new LightSource(
                    client.player.getX(),
                    client.player.getEyeY(),
                    client.player.getZ(),
                    15
            ));
        }
        refreshBlocksAndSections(client, toClear, true);
        if (!dirtySections.isEmpty()) {
            for (Long packed : dirtySections) {
                client.worldRenderer.scheduleChunkRender(
                        ChunkSectionPos.unpackX(packed),
                        ChunkSectionPos.unpackY(packed),
                        ChunkSectionPos.unpackZ(packed)
                );
            }
        }
        trackedSources.clear();
        dirtySections.clear();
        lastSourcesSignature = 0L;
        lastSelfBlockPos = null;
        lastSelfLightLevel = 0;
    }

    private static void scheduleSectionsForChange(MinecraftClient client, List<LightSource> prev, List<LightSource> next) {
        if (client == null || client.worldRenderer == null || client.world == null) {
            return;
        }
        Set<Long> sectionsToSchedule = new HashSet<>();
        collectSections(prev, sectionsToSchedule);
        collectSections(next, sectionsToSchedule);
        for (Long packed : sectionsToSchedule) {
            int sx = ChunkSectionPos.unpackX(packed);
            int sy = ChunkSectionPos.unpackY(packed);
            int sz = ChunkSectionPos.unpackZ(packed);
            client.worldRenderer.scheduleChunkRender(sx, sy, sz);
            if (dirtySections.size() < MAX_TRACKED_DIRTY_SECTIONS) {
                dirtySections.add(packed);
            }
        }
        // Точечный пересчёт освещения на старой позиции источника при движении
        if (!prev.isEmpty()) {
            BlockPos.Mutable mutable = new BlockPos.Mutable();
            for (LightSource s : prev) {
                int bx = MathHelper.floor(s.x);
                int by = MathHelper.floor(s.y);
                int bz = MathHelper.floor(s.z);
                if (by >= client.world.getBottomY() && by <= client.world.getTopYInclusive()) {
                    client.world.getLightingProvider().checkBlock(mutable.set(bx, by, bz));
                }
            }
        }
    }

    private static void refreshBlocksAndSections(MinecraftClient client, List<LightSource> sources, boolean checkAllBlocks) {
        if (client == null || client.world == null || client.worldRenderer == null || sources.isEmpty()) {
            return;
        }
        int bottomY = client.world.getBottomY();
        int topY = client.world.getTopYInclusive();
        BlockPos.Mutable mutable = new BlockPos.Mutable();

        for (LightSource s : sources) {
            int cx = MathHelper.floor(s.x);
            int cy = MathHelper.floor(s.y);
            int cz = MathHelper.floor(s.z);
            int r = MathHelper.clamp(s.level, 1, 15);
            int minY = Math.max(bottomY, cy - r);
            int maxY = Math.min(topY, cy + r);

            if (checkAllBlocks) {
                int rSq = r * r + 2;
                for (int y = minY; y <= maxY; y++) {
                    int dy = y - cy;
                    for (int x = cx - r; x <= cx + r; x++) {
                        int dx = x - cx;
                        for (int z = cz - r; z <= cz + r; z++) {
                            int dz = z - cz;
                            if (dx * dx + dy * dy + dz * dz <= rSq) {
                                client.world.getLightingProvider().checkBlock(mutable.set(x, y, z));
                            }
                        }
                    }
                }
            }
            client.worldRenderer.scheduleBlockRenders(cx - r, minY, cz - r, cx + r, maxY, cz + r);
        }
    }

    private static void collectSections(List<LightSource> sources, Set<Long> out) {
        for (int i = 0; i < sources.size(); i++) {
            LightSource s = sources.get(i);
            int cx = MathHelper.floor(s.x);
            int cy = MathHelper.floor(s.y);
            int cz = MathHelper.floor(s.z);
            int r = MathHelper.clamp(s.level, 1, 15);
            int minSx = ChunkSectionPos.getSectionCoord(cx - r);
            int maxSx = ChunkSectionPos.getSectionCoord(cx + r);
            int minSy = ChunkSectionPos.getSectionCoord(cy - r);
            int maxSy = ChunkSectionPos.getSectionCoord(cy + r);
            int minSz = ChunkSectionPos.getSectionCoord(cz - r);
            int maxSz = ChunkSectionPos.getSectionCoord(cz + r);
            for (int sy = minSy; sy <= maxSy; sy++) {
                for (int sz = minSz; sz <= maxSz; sz++) {
                    for (int sx = minSx; sx <= maxSx; sx++) {
                        out.add(ChunkSectionPos.asLong(sx, sy, sz));
                    }
                }
            }
        }
    }

    private static long computeSourcesSignature(List<LightSource> sources) {
        long h = 1469598103934665603L;
        for (int i = 0; i < sources.size(); i++) {
            LightSource s = sources.get(i);
            h = (h ^ MathHelper.floor(s.x)) * 1099511628211L;
            h = (h ^ MathHelper.floor(s.y)) * 1099511628211L;
            h = (h ^ MathHelper.floor(s.z)) * 1099511628211L;
            h = (h ^ s.level) * 1099511628211L;
        }
        return h ^ sources.size();
    }
}
