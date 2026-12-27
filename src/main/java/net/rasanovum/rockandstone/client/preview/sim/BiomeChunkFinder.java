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
    private static final int QUART_STEP = 4;
    private static final int MAX_RING = 128;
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

        List<Candidate> found = new ArrayList<>();
        int startX = attemptOffset * 64;
        int startZ = attemptOffset * 48;

        for (int ring = 0; ring <= MAX_RING && found.size() < TARGET_CANDIDATES; ring++) {
            if (cancelled.getAsBoolean()) {
                return new SearchResult(new ChunkPos(0, 0), List.of(new ChunkPos(0, 0)), true);
            }
            if (ring == 0) {
                checkQuart(resolver, router, targetBiome, startX, startZ, found);
                continue;
            }
            int min = -ring;
            int max = ring;
            for (int dx = min; dx <= max && found.size() < TARGET_CANDIDATES; dx++) {
                checkQuart(resolver, router, targetBiome, startX + dx * QUART_STEP, startZ + min * QUART_STEP, found);
                checkQuart(resolver, router, targetBiome, startX + dx * QUART_STEP, startZ + max * QUART_STEP, found);
            }
            for (int dz = min + 1; dz < max && found.size() < TARGET_CANDIDATES; dz++) {
                checkQuart(resolver, router, targetBiome, startX + min * QUART_STEP, startZ + dz * QUART_STEP, found);
                checkQuart(resolver, router, targetBiome, startX + max * QUART_STEP, startZ + dz * QUART_STEP, found);
            }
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

    private static void checkQuart(
            BiomeCompat.Sampler resolver,
            NoiseRouter router,
            ResourceKey<Biome> targetBiome,
            int qx,
            int qz,
            List<Candidate> out
    ) {
        Holder<Biome> sampled = resolver.getNoiseBiome(qx, 16, qz);
        Optional<ResourceKey<Biome>> key = sampled.unwrapKey();
        if (key.isEmpty() || !key.get().equals(targetBiome)) {
            return;
        }
        int blockX = (qx << 2) + 8;
        int blockZ = (qz << 2) + 8;
        ChunkPos pos = new ChunkPos(blockX >> 4, blockZ >> 4);

        for (Candidate existing : out) {
            int dcx = existing.chunkPos().x - pos.x;
            int dcz = existing.chunkPos().z - pos.z;
            if (dcx * dcx + dcz * dcz < 16) {
                return;
            }
        }
        DensityFunction.SinglePointContext pt = new DensityFunction.SinglePointContext(blockX, 64, blockZ);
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
