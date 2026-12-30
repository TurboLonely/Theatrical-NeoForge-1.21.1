package dev.imabad.theatrical.lighting;

import dev.imabad.theatrical.api.DynamicLightProvider;
import dev.imabad.theatrical.blockentities.light.BaseLightBlockEntity;
import dev.imabad.theatrical.config.TheatricalConfig;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.locks.ReentrantReadWriteLock;

/**
 * This is heavily inspired by the system implemented in Ars-Nouvaeu found <a href="https://github.com/baileyholl/Ars-Nouveau/blob/main/src/main/java/com/hollingsworth/arsnouveau/common/light/">here</a>
 * This code is taken from LambDynamicLights, an MIT fabric mod: <a href="https://github.com/LambdAurora/LambDynamicLights">Github Link</a>
 */
public class LightManager {
    private static final Long2ObjectOpenHashMap<DynamicLightProvider[]> EMPTY_SNAPSHOT = new Long2ObjectOpenHashMap<>(0);

    private final static Set<DynamicLightProvider> dynamicLightSources = new HashSet<>();
    private final static ReentrantReadWriteLock lightSourcesLock = new ReentrantReadWriteLock();
    /**
     * Immutable-after-publish primitive section index. Every active light is bucketed into EVERY 16x16x16 section
     * its spread sphere overlaps, turning {@link #getDynamicLightLevel(BlockPos)} on chunk-meshing worker threads
     * into a single O(1) lock-free primitive lookup with zero Long boxing and zero 3D section-radius loops.
     */
    private static volatile Long2ObjectOpenHashMap<DynamicLightProvider[]> sectionSnapshot = EMPTY_SNAPSHOT;
    private static final Map<DynamicLightProvider, long[]> sectionsOfSource = new HashMap<>();
    private static final Long2ObjectOpenHashMap<Set<DynamicLightProvider>> mutableBySection = new Long2ObjectOpenHashMap<>();

    public static long lastUpdate = System.currentTimeMillis();
    public static int lastUpdateCount = 0;

    public static void addLightSource(DynamicLightProvider lightSource) {
        if (!lightSource.getLightWorld().isClientSide())
            return;
        if (!shouldUpdateDynamicLight())
            return;
        if (containsLightSource(lightSource))
            return;
        lightSourcesLock.writeLock().lock();
        try {
            if (dynamicLightSources.add(lightSource)) {
                if (bucketLocked(lightSource)) {
                    publishSnapshotLocked();
                }
            }
        } finally {
            lightSourcesLock.writeLock().unlock();
        }
    }

    private static long[] computeCoveredSections(DynamicLightProvider lightSource) {
        Vector3f pos = lightSource.getLightPos();
        if (pos == null) {
            return null;
        }
        float spread = Math.max(0.5f, lightSource.getLightSpread());
        int minSX = SectionPos.blockToSectionCoord(Mth.floor(pos.x - spread));
        int maxSX = SectionPos.blockToSectionCoord(Mth.ceil(pos.x + spread));
        int minSY = SectionPos.blockToSectionCoord(Mth.floor(pos.y - spread));
        int maxSY = SectionPos.blockToSectionCoord(Mth.ceil(pos.y + spread));
        int minSZ = SectionPos.blockToSectionCoord(Mth.floor(pos.z - spread));
        int maxSZ = SectionPos.blockToSectionCoord(Mth.ceil(pos.z + spread));
        int count = (maxSX - minSX + 1) * (maxSY - minSY + 1) * (maxSZ - minSZ + 1);
        long[] sections = new long[count];
        int idx = 0;
        for (int sx = minSX; sx <= maxSX; sx++) {
            for (int sy = minSY; sy <= maxSY; sy++) {
                for (int sz = minSZ; sz <= maxSZ; sz++) {
                    sections[idx++] = SectionPos.asLong(sx, sy, sz);
                }
            }
        }
        return sections;
    }

    /** Updates section membership for a light source. Must hold writeLock. Returns true if index changed. */
    private static boolean bucketLocked(DynamicLightProvider lightSource) {
        long[] next = computeCoveredSections(lightSource);
        long[] prev = sectionsOfSource.get(lightSource);
        if (prev != null && next != null && java.util.Arrays.equals(prev, next)) {
            return false;
        }
        if (prev != null) {
            for (long s : prev) {
                Set<DynamicLightProvider> set = mutableBySection.get(s);
                if (set != null) {
                    set.remove(lightSource);
                    if (set.isEmpty()) {
                        mutableBySection.remove(s);
                    }
                }
            }
        }
        if (next == null) {
            sectionsOfSource.remove(lightSource);
            return prev != null;
        }
        sectionsOfSource.put(lightSource, next);
        for (long s : next) {
            Set<DynamicLightProvider> set = mutableBySection.get(s);
            if (set == null) {
                set = new HashSet<>(4);
                mutableBySection.put(s, set);
            }
            set.add(lightSource);
        }
        return true;
    }

    private static boolean forgetLocked(DynamicLightProvider lightSource) {
        long[] prev = sectionsOfSource.remove(lightSource);
        if (prev == null) {
            return false;
        }
        for (long s : prev) {
            Set<DynamicLightProvider> set = mutableBySection.get(s);
            if (set != null) {
                set.remove(lightSource);
                if (set.isEmpty()) {
                    mutableBySection.remove(s);
                }
            }
        }
        return true;
    }

    private static void publishSnapshotLocked() {
        if (mutableBySection.isEmpty()) {
            sectionSnapshot = EMPTY_SNAPSHOT;
            return;
        }
        Long2ObjectOpenHashMap<DynamicLightProvider[]> next = new Long2ObjectOpenHashMap<>(mutableBySection.size());
        mutableBySection.long2ObjectEntrySet().fastForEach(entry -> {
            Set<DynamicLightProvider> set = entry.getValue();
            if (!set.isEmpty()) {
                next.put(entry.getLongKey(), set.toArray(new DynamicLightProvider[0]));
            }
        });
        sectionSnapshot = next;
    }

    public static boolean containsLightSource(@NotNull DynamicLightProvider lightSource) {
        if (!lightSource.getLightWorld().isClientSide())
            return false;

        lightSourcesLock.readLock().lock();
        try {
            return dynamicLightSources.contains(lightSource);
        } finally {
            lightSourcesLock.readLock().unlock();
        }
    }

    public int getLightSourcesCount() {
        lightSourcesLock.readLock().lock();
        try {
            return dynamicLightSources.size();
        } finally {
            lightSourcesLock.readLock().unlock();
        }
    }

    public static void removeLightSource(DynamicLightProvider lightSource) {
        lightSourcesLock.writeLock().lock();
        try {
            if (dynamicLightSources.remove(lightSource)) {
                if (forgetLocked(lightSource)) {
                    publishSnapshotLocked();
                }
                if (Minecraft.getInstance().level != null) {
                    lightSource.scheduleTrackedChunksRebuild(Minecraft.getInstance().levelRenderer);
                }
            }
        } finally {
            lightSourcesLock.writeLock().unlock();
        }
    }

    public static void clearLightSources() {
        lightSourcesLock.writeLock().lock();
        try {
            var sourceIterator = dynamicLightSources.iterator();
            while (sourceIterator.hasNext()) {
                DynamicLightProvider it = sourceIterator.next();
                sourceIterator.remove();
                if (Minecraft.getInstance().levelRenderer != null) {
                    if (it.getLightLuminance() > 0)
                        it.resetLight();
                    it.scheduleTrackedChunksRebuild(Minecraft.getInstance().levelRenderer);
                }
            }
            mutableBySection.clear();
            sectionsOfSource.clear();
            sectionSnapshot = EMPTY_SNAPSHOT;
        } finally {
            lightSourcesLock.writeLock().unlock();
        }
    }

    public static void scheduleChunkRebuild(@NotNull LevelRenderer renderer, @NotNull BlockPos chunkPos) {
        scheduleChunkRebuild(renderer, chunkPos.getX(), chunkPos.getY(), chunkPos.getZ());
    }

    public static void scheduleChunkRebuild(@NotNull LevelRenderer renderer, long chunkPos) {
        scheduleChunkRebuild(renderer, BlockPos.getX(chunkPos), BlockPos.getY(chunkPos), BlockPos.getZ(chunkPos));
    }

    public static void scheduleChunkRebuild(@NotNull LevelRenderer renderer, int x, int y, int z) {
        if (Minecraft.getInstance().level != null)
            renderer.setSectionDirty(x, y, z);
    }

    public static void updateAll(LevelRenderer renderer) {
        lastUpdate = System.currentTimeMillis();
        lastUpdateCount = 0;

        // Pass 1: find which dynamic lights actually changed position/luminance/spread,
        // update the lock-free sectionSnapshot FIRST, and ONLY THEN schedule chunk rebuilds.
        // Prevents Sodium's parallel chunk-meshing threads from reading a stale sectionSnapshot!
        List<DynamicLightProvider> changedSources = null;
        lightSourcesLock.readLock().lock();
        try {
            for (var lightSource : dynamicLightSources) {
                if (hasDynamicLightChanged(lightSource)) {
                    if (changedSources == null) {
                        changedSources = new ArrayList<>();
                    }
                    changedSources.add(lightSource);
                }
            }
        } finally {
            lightSourcesLock.readLock().unlock();
        }

        if (changedSources != null) {
            lightSourcesLock.writeLock().lock();
            try {
                boolean indexChanged = false;
                for (DynamicLightProvider lightSource : changedSources) {
                    if (dynamicLightSources.contains(lightSource)) {
                        indexChanged |= bucketLocked(lightSource);
                    }
                }
                if (indexChanged) {
                    publishSnapshotLocked();
                }
            } finally {
                lightSourcesLock.writeLock().unlock();
            }

            for (DynamicLightProvider lightSource : changedSources) {
                if (lightSource.updateDynamicLight(renderer)) {
                    lastUpdateCount++;
                }
            }
        }
    }

    private static boolean hasDynamicLightChanged(DynamicLightProvider lightSource) {
        if (lightSource instanceof BaseLightBlockEntity light) {
            if (!light.shouldUpdateLight()) {
                return false;
            }
            BlockPos emissionBlock = light.getEmissionBlock();
            if (emissionBlock == null) {
                return false;
            }
            return !emissionBlock.equals(light.getPrevEmissionBlock())
                    || light.getLightLuminance() != light.getPrevLuminance()
                    || light.getLightSpread() != light.getPrevSpread();
        }
        return lightSource.shouldUpdateLight();
    }

    public static void updateTrackedChunks(@NotNull BlockPos chunkPos, @Nullable LongOpenHashSet old, @Nullable LongOpenHashSet newPos) {
        if (old != null || newPos != null) {
            long pos = chunkPos.asLong();
            if (old != null)
                old.remove(pos);
            if (newPos != null)
                newPos.add(pos);
        }
    }

    public static int getLightmapWithDynamicLight(@NotNull BlockPos pos, int lightmap) {
        return getLightmapWithDynamicLight(getDynamicLightLevel(pos), lightmap);
    }

    public static int getLightmapWithDynamicLight(double dynamicLightLevel, int lightmap) {
        if (dynamicLightLevel > 0) {
            int blockLevel = getBlockLightNoPatch(lightmap);
            if (dynamicLightLevel > blockLevel) {
                int luminance = (int) (dynamicLightLevel * 16.0);
                lightmap &= 0xfff00000;
                lightmap |= luminance & 0x000fffff;
            }
        }
        return lightmap;
    }

    public static int getBlockLightNoPatch(int light) {
        return light >> 4 & '\uffff';
    }

    public static double getDynamicLightLevel(@NotNull BlockPos pos) {
        Long2ObjectOpenHashMap<DynamicLightProvider[]> snapshot = sectionSnapshot;
        if (snapshot.isEmpty()) {
            return 0;
        }
        long sectionKey = SectionPos.asLong(
                SectionPos.blockToSectionCoord(pos.getX()),
                SectionPos.blockToSectionCoord(pos.getY()),
                SectionPos.blockToSectionCoord(pos.getZ()));
        DynamicLightProvider[] bucket = snapshot.get(sectionKey);
        if (bucket == null) {
            return 0;
        }
        double result = 0;
        for (DynamicLightProvider lightSource : bucket) {
            result = maxDynamicLightLevel(pos, lightSource, result);
            if (result >= 15.0) {
                return 15.0;
            }
        }
        return Mth.clamp(result, 0, 15);
    }

    public static double maxDynamicLightLevel(@NotNull BlockPos pos, @NotNull DynamicLightProvider lightSource, double currentLightLevel) {
        int luminance = lightSource.getLightLuminance();
        if (luminance > currentLightLevel) {
            Vector3f lightPos = lightSource.getLightPos();
            if (lightPos == null) {
                return currentLightLevel;
            }
            double dx = pos.getX() - lightPos.x + 0.5;
            double dy = pos.getY() - lightPos.y + 0.5;
            double dz = pos.getZ() - lightPos.z + 0.5;

            double distanceSquared = dx * dx + dy * dy + dz * dz;
            double radius = lightSource.getLightSpread();
            if (radius <= 0.0) {
                return currentLightLevel;
            }
            double maxRadius = radius * radius;
            if (distanceSquared <= maxRadius) {
                double multiplier = 1.0 - Math.sqrt(distanceSquared) / radius;
                double lightLevel = multiplier * luminance;
                if (lightLevel > currentLightLevel) {
                    return lightLevel;
                }
            }
        }
        return currentLightLevel;
    }

    public static void updateTracking(@NotNull DynamicLightProvider lightSource) {
        boolean enabled = lightSource.isLightEnabled();
        int luminance = lightSource.getLightLuminance();
        if (!enabled && luminance > 0) {
            lightSource.setLightEnabled(true);
        } else if (enabled && luminance < 1) {
            lightSource.setLightEnabled(false);
        }
    }

    public static boolean shouldUpdateDynamicLight() {
        return TheatricalConfig.INSTANCE.COMMON.shouldEmitLight;
    }

    public static boolean hasLightSources() {
        return !sectionSnapshot.isEmpty();
    }

    public static boolean updateDynamicLight(BaseLightBlockEntity light, LevelRenderer renderer) {
        int luminance = light.getLightLuminance();
        float spread = light.getLightSpread();

        BlockPos emissionBlock = light.getEmissionBlock();
        if (emissionBlock == null) {
            return false;
        }
        if (!emissionBlock.equals(light.getPrevEmissionBlock()) || luminance != light.getPrevLuminance() || spread != light.getPrevSpread()) {
            light.setPrevEmissionBlock(emissionBlock);
            light.setPrevLuminance(luminance);
            light.setPrevSpread(spread);
            theatricalLightHandler(light, renderer, luminance, emissionBlock, spread);
            return true;
        }
        return false;
    }

    private static void theatricalLightHandler(BaseLightBlockEntity light, LevelRenderer renderer, int luminance, BlockPos emissionBlock, float spread) {
        var newPos = new LongOpenHashSet();

        if (luminance > 0) {
            int minSectionX = SectionPos.blockToSectionCoord(Mth.floor(emissionBlock.getX() - spread));
            int maxSectionX = SectionPos.blockToSectionCoord(Mth.ceil(emissionBlock.getX() + spread));
            int minSectionY = SectionPos.blockToSectionCoord(Mth.floor(emissionBlock.getY() - spread));
            int maxSectionY = SectionPos.blockToSectionCoord(Mth.ceil(emissionBlock.getY() + spread));
            int minSectionZ = SectionPos.blockToSectionCoord(Mth.floor(emissionBlock.getZ() - spread));
            int maxSectionZ = SectionPos.blockToSectionCoord(Mth.ceil(emissionBlock.getZ() + spread));

            var chunkPos = new BlockPos.MutableBlockPos();
            for (int sectionX = minSectionX; sectionX <= maxSectionX; sectionX++) {
                for (int sectionY = minSectionY; sectionY <= maxSectionY; sectionY++) {
                    for (int sectionZ = minSectionZ; sectionZ <= maxSectionZ; sectionZ++) {
                        chunkPos.set(sectionX, sectionY, sectionZ);
                        LightManager.scheduleChunkRebuild(renderer, chunkPos);
                        LightManager.updateTrackedChunks(chunkPos, light.getTrackedLitChunkPos(), newPos);
                    }
                }
            }
        }
        light.scheduleTrackedChunksRebuild(renderer);
        light.setTrackedLitChunkPos(newPos);
    }
}
