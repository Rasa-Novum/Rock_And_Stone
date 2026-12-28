package net.rasanovum.rockandstone.client.preview.model;

import net.minecraft.world.level.ChunkPos;

import java.util.Map;

public final class ChunkOreSample {
    public static final byte TERRAIN_AIR = 0;
    public static final byte TERRAIN_WATER = 1;
    public static final byte TERRAIN_BEDROCK = 2;
    public static final byte TERRAIN_DEEPSLATE = 3;
    public static final byte TERRAIN_STONE = 4;
    public static final byte TERRAIN_SURFACE = 5;

    public static final int BAND_SIZE = 8;

    private final ChunkPos chunkPos;
    private final int minY;
    private final int height;
    private final int seaLevel;
    private final byte[] terrain;
    private final int[] oreIndex;
    private final int[] surfaceHeights;
    private final double temp;
    private final double humid;
    private final double erosion;
    private final double continentalness;
    private final double pv;
    private final boolean syntheticClimate;
    private final int sampledChunkCount;
    private final Map<String, OreStats> stats;

    public ChunkOreSample(
            ChunkPos chunkPos,
            int minY,
            int height,
            int seaLevel,
            byte[] terrain,
            int[] oreIndex,
            int[] surfaceHeights,
            double temp,
            double humid,
            double erosion,
            double continentalness,
            double pv,
            boolean syntheticClimate,
            int sampledChunkCount,
            Map<String, OreStats> stats
    ) {
        this.chunkPos = chunkPos;
        this.minY = minY;
        this.height = height;
        this.seaLevel = seaLevel;
        this.terrain = terrain;
        this.oreIndex = oreIndex;
        this.surfaceHeights = surfaceHeights;
        this.temp = temp;
        this.humid = humid;
        this.erosion = erosion;
        this.continentalness = continentalness;
        this.pv = pv;
        this.syntheticClimate = syntheticClimate;
        this.sampledChunkCount = sampledChunkCount;
        this.stats = stats;
    }

    public ChunkPos chunkPos() { return chunkPos; }
    public int minY() { return minY; }
    public int height() { return height; }
    public int maxY() { return minY + height; }
    public int seaLevel() { return seaLevel; }
    public double temp() { return temp; }
    public double humid() { return humid; }
    public double erosion() { return erosion; }
    public double continentalness() { return continentalness; }
    public double pv() { return pv; }
    public boolean syntheticClimate() { return syntheticClimate; }
    public int sampledChunkCount() { return sampledChunkCount; }
    public Map<String, OreStats> stats() { return stats; }

    public int index(int x, int y, int z) {
        int ly = y - minY;
        return (ly * 16 + z) * 16 + x;
    }

    public byte terrainAt(int x, int y, int z) {
        int ly = y - minY;
        if (x < 0 || x >= 16 || z < 0 || z >= 16 || ly < 0 || ly >= height) {
            return TERRAIN_AIR;
        }
        return terrain[(ly * 16 + z) * 16 + x];
    }

    public int oreIndexAt(int x, int y, int z) {
        int ly = y - minY;
        if (x < 0 || x >= 16 || z < 0 || z >= 16 || ly < 0 || ly >= height) {
            return -1;
        }
        return oreIndex[(ly * 16 + z) * 16 + x];
    }

    public int surfaceHeightAt(int x, int z) {
        if (x < 0 || x >= 16 || z < 0 || z >= 16) {
            return seaLevel;
        }
        return surfaceHeights[z * 16 + x];
    }

    public record OreStats(
            int blockCount,
            double averageCount,
            int minFoundY,
            int maxFoundY,
            int peakY,
            int[] yBands,
            boolean climateMatches
    ) {
        public static OreStats empty(int bandCount, boolean climateMatches) {
            return new OreStats(0, 0.0, Integer.MAX_VALUE, Integer.MIN_VALUE, 0, new int[bandCount], climateMatches);
        }
    }
}
