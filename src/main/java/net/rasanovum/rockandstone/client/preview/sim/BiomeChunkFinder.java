package net.rasanovum.rockandstone.client.preview.sim;

import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.NoiseRouter;
import net.minecraft.world.level.levelgen.RandomState;
import net.rasanovum.rosetta.util.BiomeCompat;
import net.rasanovum.rosetta.util.RegistryCompat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.BooleanSupplier;

public final class BiomeChunkFinder {
    private static final int TARGET_CANDIDATES = 5;
    private static final int MAX_PASSIVE = 12;
    private static final int MAX_ACTIVE = 64;
    private static final int[][] STAGES = {{0, 6, 2}, {4, 24, 4}, {13, 64, 8}, {33, 100, 16}};

    private final BiomeCompat.Sampler resolver;
    private final NoiseRouter router;
    private final Map<ResourceKey<Biome>, List<Candidate>> cache = new HashMap<>();
    private final int[] surfaceProgress = {-1, 3, 12, 32};
    private final int[] caveProgress = {-1, 3, 12, 32};

    public BiomeChunkFinder(BiomeSource biomeSource, RandomState randomState) {
        this.resolver = BiomeCompat.resolver(biomeSource, BiomeCompat.climateSampler(randomState));
        this.router = randomState.router();
    }

    public record SearchResult(
            ChunkPos representativeChunk,
            List<ChunkPos> sampleChunks,
            boolean syntheticFallback
    ) {}

    public synchronized SearchResult findRepresentativeChunks(
            ResourceKey<Biome> targetBiome,
            int attemptOffset,
            BooleanSupplier cancelled
    ) {
        List<Candidate> found = cache.computeIfAbsent(targetBiome, k -> new ArrayList<>());
        boolean caveFirst = isLikelyCave(targetBiome);

        if (attemptOffset > 0) {
            if (attemptOffset < found.size()) return selectResult(found, attemptOffset);
            int before = found.size();
            int step = attemptOffset - before + 1;
            int sx = attemptOffset * 73 + step * 37, sz = attemptOffset * 53 - step * 41;
            int goal = Math.min(MAX_ACTIVE, before + TARGET_CANDIDATES);
            scanStages(targetBiome, sx, sz, caveFirst ? -8 : 24, null, 0, STAGES.length, before, goal, cancelled, found);
            if (found.size() == before && !cancelled.getAsBoolean()) {
                scanStages(targetBiome, sx, sz, caveFirst ? 24 : -8, null, 0, STAGES.length, before, goal, cancelled, found);
            }
            if (found.isEmpty()) return new SearchResult(new ChunkPos(0, 0), List.of(new ChunkPos(0, 0)), true);
            return selectResult(found, found.size() > before ? before : (attemptOffset % found.size()));
        }

        if (caveFirst) {
            scanStages(targetBiome, 0, 0, -8, caveProgress, 0, STAGES.length, 0, TARGET_CANDIDATES, cancelled, found);
            if (found.isEmpty()) scanStages(targetBiome, 0, 0, 24, surfaceProgress, 0, STAGES.length, 0, TARGET_CANDIDATES, cancelled, found);
        } else {
            scanStages(targetBiome, 0, 0, 24, surfaceProgress, 0, 2, 0, TARGET_CANDIDATES, cancelled, found);
            if (found.isEmpty()) scanStages(targetBiome, 0, 0, -8, caveProgress, 0, 2, 0, TARGET_CANDIDATES, cancelled, found);
            if (found.size() < 3) scanStages(targetBiome, 0, 0, 24, surfaceProgress, 2, STAGES.length, 0, TARGET_CANDIDATES, cancelled, found);
            if (found.isEmpty()) scanStages(targetBiome, 0, 0, -8, caveProgress, 2, STAGES.length, 0, TARGET_CANDIDATES, cancelled, found);
        }

        if (found.isEmpty()) return new SearchResult(new ChunkPos(0, 0), List.of(new ChunkPos(0, 0)), true);
        return selectResult(found, 0);
    }

    private SearchResult selectResult(List<Candidate> found, int pickIdx) {
        int count = Math.min(found.size(), TARGET_CANDIDATES);
        if (pickIdx > 0 && pickIdx < found.size()) {
            List<ChunkPos> all = new ArrayList<>(count);
            all.add(found.get(pickIdx).chunkPos);
            for (int i = 0; i < found.size() && all.size() < count; i++) {
                if (i != pickIdx) all.add(found.get(i).chunkPos);
            }
            return new SearchResult(all.get(0), all, false);
        }

        double avgT = 0, avgH = 0, avgE = 0, avgC = 0, avgP = 0;
        for (int i = 0; i < count; i++) {
            Candidate c = found.get(i);
            c.ensureClimate(router);
            avgT += c.t; avgH += c.h; avgE += c.e; avgC += c.c; avgP += c.pv;
        }
        avgT /= count; avgH /= count; avgE /= count; avgC /= count; avgP /= count;

        int bestIdx = 0;
        double bestDist = Double.MAX_VALUE;
        for (int i = 0; i < count; i++) {
            Candidate c = found.get(i);
            double d = sq(c.t - avgT) + sq(c.h - avgH) + sq(c.e - avgE) + sq(c.c - avgC) + sq(c.pv - avgP);
            if (d < bestDist) {
                bestDist = d;
                bestIdx = i;
            }
        }
        if (bestIdx > 0) {
            Candidate best = found.get(bestIdx);
            found.set(bestIdx, found.get(0));
            found.set(0, best);
        }

        List<ChunkPos> allChunks = new ArrayList<>(count);
        for (int i = 0; i < count; i++) allChunks.add(found.get(i).chunkPos);
        return new SearchResult(found.get(0).chunkPos, allChunks, false);
    }

    private void scanStages(
            ResourceKey<Biome> targetBiome, int sx, int sz, int qy, int[] progress,
            int from, int to, int baseCount, int maxGoal, BooleanSupplier cancelled, List<Candidate> found
    ) {
        for (int s = from; s < to; s++) {
            int goal = s <= 1 ? maxGoal : (s == 2 ? Math.min(maxGoal, baseCount + 3) : baseCount + 1);
            if (found.size() >= goal) return;
            int startRing = progress != null ? Math.max(STAGES[s][0], progress[s] + 1) : STAGES[s][0];
            for (int ring = startRing; ring <= STAGES[s][1] && found.size() < goal; ring++) {
                if (cancelled.getAsBoolean()) return;
                sampleRing(targetBiome, sx, sz, ring, STAGES[s][2], qy);
                if (progress != null) progress[s] = ring;
            }
        }
    }

    private void sampleRing(ResourceKey<Biome> targetBiome, int startChunkX, int startChunkZ, int ring, int stepChunks, int qy) {
        if (ring == 0) {
            checkChunk(targetBiome, startChunkX, startChunkZ, qy);
            return;
        }
        int min = -ring, max = ring;
        for (int dx = min; dx <= max; dx++) {
            checkChunk(targetBiome, startChunkX + dx * stepChunks, startChunkZ + min * stepChunks, qy);
            checkChunk(targetBiome, startChunkX + dx * stepChunks, startChunkZ + max * stepChunks, qy);
        }
        for (int dz = min + 1; dz < max; dz++) {
            checkChunk(targetBiome, startChunkX + min * stepChunks, startChunkZ + dz * stepChunks, qy);
            checkChunk(targetBiome, startChunkX + max * stepChunks, startChunkZ + dz * stepChunks, qy);
        }
    }

    private void checkChunk(ResourceKey<Biome> targetBiome, int chunkX, int chunkZ, int qy) {
        Optional<ResourceKey<Biome>> keyOpt = resolver.getNoiseBiome((chunkX << 2) + 2, qy, (chunkZ << 2) + 2).unwrapKey();
        if (keyOpt.isEmpty()) return;
        ResourceKey<Biome> key = keyOpt.get();
        List<Candidate> out = cache.computeIfAbsent(key, k -> new ArrayList<>());
        if (out.size() >= (key.equals(targetBiome) ? MAX_ACTIVE : MAX_PASSIVE)) return;
        for (Candidate existing : out) {
            int dcx = existing.chunkPos.x - chunkX, dcz = existing.chunkPos.z - chunkZ;
            if (dcx * dcx + dcz * dcz < 16) return;
        }
        out.add(new Candidate(new ChunkPos(chunkX, chunkZ), qy));
    }

    private static boolean isLikelyCave(ResourceKey<Biome> key) {
        String p = RegistryCompat.keyLocation(key).getPath().toLowerCase(Locale.ROOT);
        return p.contains("cave") || p.contains("deep_dark") || p.contains("underground") || p.contains("cavern") || p.contains("abyss");
    }

    private static double sq(double v) { return v * v; }

    private static final class Candidate {
        final ChunkPos chunkPos;
        final int qy;
        boolean hasClimate;
        double t, h, e, c, pv;

        Candidate(ChunkPos chunkPos, int qy) { this.chunkPos = chunkPos; this.qy = qy; }

        void ensureClimate(NoiseRouter router) {
            if (hasClimate) return;
            DensityFunction.SinglePointContext pt = new DensityFunction.SinglePointContext((chunkPos.x << 4) + 8, qy << 2, (chunkPos.z << 4) + 8);
            t = router.temperature().compute(pt);
            h = router.vegetation().compute(pt);
            e = router.erosion().compute(pt);
            c = router.continents().compute(pt);
            pv = 1.0 - Math.abs(3.0 * Math.abs(router.ridges().compute(pt)) - 2.0);
            hasClimate = true;
        }
    }
}
