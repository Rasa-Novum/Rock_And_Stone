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

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.BooleanSupplier;

public final class BiomeChunkFinder {
    private static final int FINE_MAX_RING = 96;
    private static final int COARSE_STEP_CHUNKS = 4;
    private static final int COARSE_MAX_RING = 200;
    private static final int TARGET_CANDIDATES = 7;

    private BiomeChunkFinder() {}

    public record SearchResult(
            ChunkPos representativeChunk,
            List<ChunkPos> sampleChunks,
            boolean syntheticFallback
    ) {}

    public static SearchResult findRepresentativeChunks(
            BiomeSource biomeSource,
            RandomState randomState,
            ResourceKey<Biome> targetBiome,
            int attemptOffset,
            BooleanSupplier cancelled
    ) {
        BiomeCompat.Sampler resolver = BiomeCompat.resolver(biomeSource, BiomeCompat.climateSampler(randomState));
        NoiseRouter router = randomState.router();

        int startChunkX = attemptOffset * 64;
        int startChunkZ = attemptOffset * 48;

        List<Candidate> found = new ArrayList<>();
        searchAtQuartY(resolver, router, targetBiome, startChunkX, startChunkZ, 24, cancelled, found);

        if (found.isEmpty() && !cancelled.getAsBoolean()) {
            searchAtQuartY(resolver, router, targetBiome, startChunkX, startChunkZ, -8, cancelled, found);
        }

        if (found.isEmpty()) {
            return new SearchResult(new ChunkPos(0, 0), List.of(new ChunkPos(0, 0)), true);
        }

        double avgT = 0, avgH = 0, avgE = 0, avgC = 0, avgP = 0;
        for (Candidate c : found) {
            avgT += c.t; avgH += c.h; avgE += c.e; avgC += c.c; avgP += c.pv;
        }
        int n = found.size();
        avgT /= n; avgH /= n; avgE /= n; avgC /= n; avgP /= n;

        Candidate best = found.get(0);
        double bestDist = Double.MAX_VALUE;
        for (Candidate c : found) {
            double d = sq(c.t - avgT) + sq(c.h - avgH) + sq(c.e - avgE) + sq(c.c - avgC) + sq(c.pv - avgP);
            if (d < bestDist) {
                bestDist = d;
                best = c;
            }
        }

        List<ChunkPos> allChunks = found.stream().map(Candidate::chunkPos).toList();
        return new SearchResult(best.chunkPos(), allChunks, false);
    }

    private static void searchAtQuartY(
            BiomeCompat.Sampler resolver,
            NoiseRouter router,
            ResourceKey<Biome> targetBiome,
            int startChunkX,
            int startChunkZ,
            int qy,
            BooleanSupplier cancelled,
            List<Candidate> found
    ) {
        for (int ring = 0; ring <= FINE_MAX_RING && found.size() < TARGET_CANDIDATES; ring++) {
            if (cancelled.getAsBoolean()) return;
            sampleRing(resolver, router, targetBiome, startChunkX, startChunkZ, ring, 1, qy, found);
        }

        int startCoarseRing = (FINE_MAX_RING / COARSE_STEP_CHUNKS) + 1;
        for (int ring = startCoarseRing; ring <= COARSE_MAX_RING && found.size() < TARGET_CANDIDATES; ring++) {
            if (cancelled.getAsBoolean()) return;
            sampleRing(resolver, router, targetBiome, startChunkX, startChunkZ, ring, COARSE_STEP_CHUNKS, qy, found);
        }
    }

    private static void sampleRing(
            BiomeCompat.Sampler resolver,
            NoiseRouter router,
            ResourceKey<Biome> targetBiome,
            int startChunkX,
            int startChunkZ,
            int ring,
            int stepChunks,
            int qy,
            List<Candidate> found
    ) {
        if (ring == 0) {
            checkChunk(resolver, router, targetBiome, startChunkX, startChunkZ, qy, found);
            return;
        }
        int min = -ring;
        int max = ring;
        for (int dx = min; dx <= max && found.size() < TARGET_CANDIDATES; dx++) {
            checkChunk(resolver, router, targetBiome, startChunkX + dx * stepChunks, startChunkZ + min * stepChunks, qy, found);
            checkChunk(resolver, router, targetBiome, startChunkX + dx * stepChunks, startChunkZ + max * stepChunks, qy, found);
        }
        for (int dz = min + 1; dz < max && found.size() < TARGET_CANDIDATES; dz++) {
            checkChunk(resolver, router, targetBiome, startChunkX + min * stepChunks, startChunkZ + dz * stepChunks, qy, found);
            checkChunk(resolver, router, targetBiome, startChunkX + max * stepChunks, startChunkZ + dz * stepChunks, qy, found);
        }
    }

    private static void checkChunk(
            BiomeCompat.Sampler resolver,
            NoiseRouter router,
            ResourceKey<Biome> targetBiome,
            int chunkX,
            int chunkZ,
            int qy,
            List<Candidate> out
    ) {
        int qx = (chunkX << 2) + 2;
        int qz = (chunkZ << 2) + 2;
        Holder<Biome> sampled = resolver.getNoiseBiome(qx, qy, qz);
        Optional<ResourceKey<Biome>> key = sampled.unwrapKey();
        if (key.isEmpty() || !key.get().equals(targetBiome)) {
            return;
        }
        ChunkPos pos = new ChunkPos(chunkX, chunkZ);
        for (Candidate existing : out) {
            int dcx = existing.chunkPos().x - chunkX;
            int dcz = existing.chunkPos().z - chunkZ;
            if (dcx * dcx + dcz * dcz < 16) {
                return;
            }
        }
        int blockX = (chunkX << 4) + 8;
        int blockZ = (chunkZ << 4) + 8;
        int blockY = qy << 2;
        DensityFunction.SinglePointContext pt = new DensityFunction.SinglePointContext(blockX, blockY, blockZ);
        double t = router.temperature().compute(pt);
        double h = router.vegetation().compute(pt);
        double e = router.erosion().compute(pt);
        double c = router.continents().compute(pt);
        double w = router.ridges().compute(pt);
        double pv = 1.0 - Math.abs(3.0 * Math.abs(w) - 2.0);
        out.add(new Candidate(pos, t, h, e, c, pv));
    }

    private static double sq(double v) { return v * v; }

    private record Candidate(ChunkPos chunkPos, double t, double h, double e, double c, double pv) {}
}
