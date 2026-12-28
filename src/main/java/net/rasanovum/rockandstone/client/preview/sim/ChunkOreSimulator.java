package net.rasanovum.rockandstone.client.preview.sim;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.NoiseRouter;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.XoroshiroRandomSource;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.configurations.OreConfiguration;
import net.minecraft.world.level.levelgen.placement.BiomeFilter;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.minecraft.world.level.levelgen.placement.PlacementModifier;
import net.rasanovum.rockandstone.RockAndStone;
import net.rasanovum.rockandstone.client.preview.model.ChunkOreSample;
import net.rasanovum.rockandstone.client.preview.model.EditableOreFilter;
import net.rasanovum.rockandstone.worldgen.NoiseFilterPlacementModifier;
import net.rasanovum.rockandstone.worldgen.PreviewNoiseProvider;
import net.rasanovum.rosetta.util.BiomeCompat;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

public final class ChunkOreSimulator {
    private final ChunkGenerator chunkGenerator;
    private final RandomState randomState;
    private final long seed;
    private final int minY;
    private final int height;
    private final int seaLevel;
    private final LevelHeightAccessor heightAccessor;
    private final Map<ChunkPos, CachedTerrain> terrainCache = new LinkedHashMap<>(64, 0.75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<ChunkPos, CachedTerrain> e) { return size() > 64; }
    };
    private final Map<ChunkPos, WorldGenLevel> proxyCache = new LinkedHashMap<>(64, 0.75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<ChunkPos, WorldGenLevel> e) { return size() > 64; }
    };
    private final int[] scratchOreGrid;

    public ChunkOreSimulator(RegistryAccess registryAccess, ChunkGenerator chunkGenerator, long seed) {
        this.chunkGenerator = chunkGenerator;
        this.seed = seed;
        this.minY = chunkGenerator.getMinY();
        this.height = chunkGenerator.getGenDepth();
        this.seaLevel = chunkGenerator.getSeaLevel();
        this.heightAccessor = LevelHeightAccessor.create(minY, height);

        NoiseGeneratorSettings noiseSettings;
        if (chunkGenerator instanceof NoiseBasedChunkGenerator noiseGen) {
            noiseSettings = BiomeCompat.generatorSettings(noiseGen);
        } else {
            Registry<NoiseGeneratorSettings> settingsReg = registryAccess.registryOrThrow(Registries.NOISE_SETTINGS);
            noiseSettings = settingsReg.getOrThrow(NoiseGeneratorSettings.OVERWORLD);
        }
        this.randomState = RandomState.create(noiseSettings, registryAccess.lookupOrThrow(Registries.NOISE), seed);
        this.scratchOreGrid = new int[16 * height * 16];
    }

    public RandomState randomState() { return randomState; }
    public ChunkGenerator chunkGenerator() { return chunkGenerator; }
    public int minY() { return minY; }
    public int height() { return height; }
    public int seaLevel() { return seaLevel; }

    public record CachedTerrain(
            ChunkPos chunkPos,
            byte[] terrain,
            int[] surfaceHeights,
            double temp,
            double humid,
            double erosion,
            double continentalness,
            double pv,
            boolean syntheticClimate,
            boolean detailed
    ) {}

    public CachedTerrain buildBaseTerrain(ChunkPos chunkPos, boolean syntheticClimate) {
        return buildBaseTerrain(chunkPos, syntheticClimate, true);
    }

    public synchronized CachedTerrain buildBaseTerrain(ChunkPos chunkPos, boolean syntheticClimate, boolean detailed) {
        if (!syntheticClimate) {
            CachedTerrain cached = terrainCache.get(chunkPos);
            if (cached != null && (!detailed || cached.detailed())) return cached;
        }
        int[] surfaceHeights = new int[256];
        byte[] terrain = new byte[16 * height * 16];

        int baseX = chunkPos.getMinBlockX();
        int baseZ = chunkPos.getMinBlockZ();
        int[] coords = detailed ? new int[]{0, 4, 8, 12, 15} : new int[]{0, 8, 15};
        int[][] grid = sampleHeightGrid(baseX, baseZ, coords, syntheticClimate);

        for (int lz = 0; lz < 16; lz++) {
            for (int lx = 0; lx < 16; lx++) {
                int surfaceY = interpGrid(grid, coords, lx, lz);
                surfaceHeights[lz * 16 + lx] = surfaceY;

                for (int ly = 0; ly < height; ly++) {
                    int y = minY + ly;
                    byte cell;
                    if (y < minY + 4) {
                        cell = ChunkOreSample.TERRAIN_BEDROCK;
                    } else if (y < surfaceY - 1) {
                        cell = (y < 0) ? ChunkOreSample.TERRAIN_DEEPSLATE : ChunkOreSample.TERRAIN_STONE;
                    } else if (y <= surfaceY) {
                        cell = (y < seaLevel) ? ChunkOreSample.TERRAIN_STONE : ChunkOreSample.TERRAIN_SURFACE;
                    } else if (y <= seaLevel) {
                        cell = ChunkOreSample.TERRAIN_WATER;
                    } else {
                        cell = ChunkOreSample.TERRAIN_AIR;
                    }
                    terrain[(ly * 16 + lz) * 16 + lx] = cell;
                }
            }
        }

        NoiseRouter router = randomState.router();
        DensityFunction.SinglePointContext center = new DensityFunction.SinglePointContext(baseX + 8, 64, baseZ + 8);
        double t = router.temperature().compute(center);
        double h = router.vegetation().compute(center);
        double e = router.erosion().compute(center);
        double c = router.continents().compute(center);
        double w = router.ridges().compute(center);
        double pv = 1.0 - Math.abs(3.0 * Math.abs(w) - 2.0);

        CachedTerrain built = new CachedTerrain(chunkPos, terrain, surfaceHeights, t, h, e, c, pv, syntheticClimate, detailed);
        if (!syntheticClimate) {
            terrainCache.put(chunkPos, built);
            proxyCache.remove(chunkPos);
        }
        return built;
    }

    private int[][] sampleHeightGrid(int baseX, int baseZ, int[] coords, boolean synthetic) {
        int n = coords.length;
        int[][] g = new int[n][n];
        int flat = Mth.clamp(Math.max(seaLevel + 4, minY + 128), minY + 5, minY + height - 1);
        for (int gz = 0; gz < n; gz++) {
            for (int gx = 0; gx < n; gx++) {
                g[gz][gx] = synthetic ? flat : Mth.clamp(
                        chunkGenerator.getBaseHeight(baseX + coords[gx], baseZ + coords[gz], Heightmap.Types.OCEAN_FLOOR_WG, heightAccessor, randomState),
                        minY + 5, minY + height - 1);
            }
        }
        return g;
    }

    private int interpGrid(int[][] g, int[] coords, int lx, int lz) {
        int gx = 0, gz = 0;
        while (gx + 1 < coords.length - 1 && lx > coords[gx + 1]) gx++;
        while (gz + 1 < coords.length - 1 && lz > coords[gz + 1]) gz++;
        double tx = (lx - coords[gx]) / (double) (coords[gx + 1] - coords[gx]);
        double tz = (lz - coords[gz]) / (double) (coords[gz + 1] - coords[gz]);
        double top = Mth.lerp(tx, g[gz][gx], g[gz][gx + 1]);
        double bot = Mth.lerp(tx, g[gz + 1][gx], g[gz + 1][gx + 1]);
        return Mth.clamp((int) Math.round(Mth.lerp(tz, top, bot)), minY + 5, minY + height - 1);
    }

    public ChunkOreSample simulate(
            CachedTerrain primaryTerrain,
            List<CachedTerrain> sampleTerrains,
            List<EditableOreFilter> filters
    ) {
        int bandCount = Math.max(1, (height + ChunkOreSample.BAND_SIZE - 1) / ChunkOreSample.BAND_SIZE);
        int[] primaryOreGrid = new int[16 * height * 16];
        Arrays.fill(primaryOreGrid, -1);

        int[] primaryCounts = new int[filters.size()];
        int[] minFoundY = new int[filters.size()];
        int[] maxFoundY = new int[filters.size()];
        Arrays.fill(minFoundY, Integer.MAX_VALUE);
        Arrays.fill(maxFoundY, Integer.MIN_VALUE);
        int[][] yBands = new int[filters.size()][bandCount];

        simulateIntoGrid(primaryTerrain, filters, primaryOreGrid, primaryCounts, minFoundY, maxFoundY, yBands);

        double[] totalCounts = new double[filters.size()];
        for (int i = 0; i < filters.size(); i++) {
            totalCounts[i] = primaryCounts[i];
        }

        int totalSampled = 1;
        int[] extraCounts = new int[filters.size()], dummyMin = new int[filters.size()], dummyMax = new int[filters.size()];
        int[][] dummyBands = new int[filters.size()][bandCount];
        for (CachedTerrain extra : sampleTerrains) {
            if (extra.chunkPos().equals(primaryTerrain.chunkPos())) {
                continue;
            }
            Arrays.fill(extraCounts, 0);
            Arrays.fill(scratchOreGrid, -1);
            simulateIntoGrid(extra, filters, scratchOreGrid, extraCounts, dummyMin, dummyMax, dummyBands);
            for (int i = 0; i < filters.size(); i++) {
                totalCounts[i] += extraCounts[i];
            }
            totalSampled++;
        }

        Map<String, ChunkOreSample.OreStats> statsMap = new LinkedHashMap<>();
        for (int i = 0; i < filters.size(); i++) {
            EditableOreFilter filter = filters.get(i);
            boolean matches = filter.matchesClimate(
                    primaryTerrain.temp(),
                    primaryTerrain.humid(),
                    primaryTerrain.erosion(),
                    primaryTerrain.continentalness(),
                    primaryTerrain.pv()
            );
            int peakBand = 0;
            int peakCount = -1;
            for (int b = 0; b < bandCount; b++) {
                if (yBands[i][b] > peakCount) {
                    peakCount = yBands[i][b];
                    peakBand = b;
                }
            }
            int peakY = minY + peakBand * ChunkOreSample.BAND_SIZE + ChunkOreSample.BAND_SIZE / 2;
            statsMap.put(filter.featurePath(), new ChunkOreSample.OreStats(
                    primaryCounts[i],
                    totalCounts[i] / totalSampled,
                    minFoundY[i],
                    maxFoundY[i],
                    peakCount > 0 ? peakY : 0,
                    yBands[i],
                    matches
            ));
        }

        return new ChunkOreSample(
                primaryTerrain.chunkPos(),
                minY,
                height,
                seaLevel,
                primaryTerrain.terrain(),
                primaryOreGrid,
                primaryTerrain.surfaceHeights(),
                primaryTerrain.temp(),
                primaryTerrain.humid(),
                primaryTerrain.erosion(),
                primaryTerrain.continentalness(),
                primaryTerrain.pv(),
                primaryTerrain.syntheticClimate(),
                totalSampled,
                statsMap
        );
    }

    private void simulateIntoGrid(
            CachedTerrain terrain,
            List<EditableOreFilter> filters,
            int[] oreGrid,
            int[] counts,
            int[] minFoundY,
            int[] maxFoundY,
            int[][] yBands
    ) {
        WorldGenLevel proxyLevel = proxyCache.computeIfAbsent(terrain.chunkPos(), cp -> createPreviewWorldGenLevel(terrain, randomState.router()));
        PlacementContext placementContext = new PlacementContext(proxyLevel, chunkGenerator, Optional.empty());
        int baseX = terrain.chunkPos().getMinBlockX();
        int baseZ = terrain.chunkPos().getMinBlockZ();
        BlockPos chunkOrigin = new BlockPos(baseX, minY, baseZ);

        WorldgenRandom random = new WorldgenRandom(new XoroshiroRandomSource(0L));
        long decorationSeed = random.setDecorationSeed(seed, baseX, baseZ);

        for (int filterIndex = 0; filterIndex < filters.size(); filterIndex++) {
            EditableOreFilter filter = filters.get(filterIndex);
            random.setFeatureSeed(decorationSeed, filterIndex, 6);

            try {
                Stream<BlockPos> positions = Stream.of(chunkOrigin);
                boolean hadNoiseFilter = false;

                for (PlacementModifier modifier : filter.placedFeature().placement()) {
                    if (modifier instanceof BiomeFilter) {
                        continue;
                    }
                    if (modifier instanceof NoiseFilterPlacementModifier) {
                        hadNoiseFilter = true;
                        if (filter.isFilterEnabled()) {
                            final EditableOreFilter f = filter;
                            positions = positions.filter(pos -> matchesAtPos(randomState.router(), pos, f));
                        }
                        continue;
                    }
                    final PlacementModifier mod = modifier;
                    positions = positions.flatMap(pos -> mod.getPositions(placementContext, random, pos));
                }

                if (!hadNoiseFilter && filter.isFilterEnabled()) {
                    final EditableOreFilter f = filter;
                    positions = positions.filter(pos -> matchesAtPos(randomState.router(), pos, f));
                }

                int veinSize = resolveVeinSize(filter);
                float discardOnAir = resolveDiscardOnAir(filter);

                List<BlockPos> originList = positions.toList();
                for (BlockPos origin : originList) {
                    int placed = placeOreVein(
                            terrain,
                            oreGrid,
                            filterIndex,
                            origin,
                            veinSize,
                            discardOnAir,
                            random,
                            minFoundY,
                            maxFoundY,
                            yBands[filterIndex]
                    );
                    counts[filterIndex] += placed;
                }
            } catch (RuntimeException e) {
                RockAndStone.LOGGER.debug("Skipping unsupported preview feature {}: {}", filter.featurePath(), e.getMessage());
            }
        }
    }

    private static boolean matchesAtPos(NoiseRouter router, BlockPos pos, EditableOreFilter f) {
        DensityFunction.SinglePointContext pt = new DensityFunction.SinglePointContext(pos.getX(), pos.getY(), pos.getZ());
        if (f.minTemp() > EditableOreFilter.DEFAULT_MIN || f.maxTemp() < EditableOreFilter.DEFAULT_MAX) {
            double v = router.temperature().compute(pt); if (v < f.minTemp() || v > f.maxTemp()) return false;
        }
        if (f.minHum() > EditableOreFilter.DEFAULT_MIN || f.maxHum() < EditableOreFilter.DEFAULT_MAX) {
            double v = router.vegetation().compute(pt); if (v < f.minHum() || v > f.maxHum()) return false;
        }
        if (f.minEro() > EditableOreFilter.DEFAULT_MIN || f.maxEro() < EditableOreFilter.DEFAULT_MAX) {
            double v = router.erosion().compute(pt); if (v < f.minEro() || v > f.maxEro()) return false;
        }
        if (f.minCon() > EditableOreFilter.DEFAULT_MIN || f.maxCon() < EditableOreFilter.DEFAULT_MAX) {
            double v = router.continents().compute(pt); if (v < f.minCon() || v > f.maxCon()) return false;
        }
        if (f.minRid() > EditableOreFilter.DEFAULT_MIN || f.maxRid() < EditableOreFilter.DEFAULT_MAX) {
            double v = 1.0 - Math.abs(3.0 * Math.abs(router.ridges().compute(pt)) - 2.0);
            if (v < f.minRid() || v > f.maxRid()) return false;
        }
        return true;
    }

    private static int resolveVeinSize(EditableOreFilter filter) {
        ConfiguredFeature<?, ?> cf = filter.placedFeature().feature().value();
        if (cf.config() instanceof OreConfiguration oc) {
            return Math.max(1, oc.size);
        }
        return 6;
    }

    private static float resolveDiscardOnAir(EditableOreFilter filter) {
        ConfiguredFeature<?, ?> cf = filter.placedFeature().feature().value();
        if (cf.config() instanceof OreConfiguration oc) {
            return oc.discardChanceOnAirExposure;
        }
        return 0.0f;
    }

    private int placeOreVein(
            CachedTerrain terrain,
            int[] oreGrid,
            int filterIndex,
            BlockPos origin,
            int size,
            float discardOnAir,
            RandomSource random,
            int[] minFoundY,
            int[] maxFoundY,
            int[] yBands
    ) {
        int baseX = terrain.chunkPos().getMinBlockX();
        int baseZ = terrain.chunkPos().getMinBlockZ();
        int placed = 0;

        float angle = random.nextFloat() * (float) Math.PI;
        double span = size / 8.0;
        double x0 = origin.getX() + Math.sin(angle) * span;
        double x1 = origin.getX() - Math.sin(angle) * span;
        double z0 = origin.getZ() + Math.cos(angle) * span;
        double z1 = origin.getZ() - Math.cos(angle) * span;
        double y0 = origin.getY() + random.nextInt(3) - 2;
        double y1 = origin.getY() + random.nextInt(3) - 2;

        for (int step = 0; step < size; step++) {
            float t = (float) step / (float) Math.max(1, size);
            double cx = Mth.lerp(t, x0, x1);
            double cy = Mth.lerp(t, y0, y1);
            double cz = Mth.lerp(t, z0, z1);
            double radius = ((Mth.sin((float) Math.PI * t) + 1.0) * (random.nextDouble() * size / 16.0) + 1.0) * 0.5;

            int minBx = Mth.floor(cx - radius);
            int maxBx = Mth.floor(cx + radius);
            int minBy = Math.max(minY, Mth.floor(cy - radius));
            int maxBy = Math.min(minY + height - 1, Mth.floor(cy + radius));
            int minBz = Mth.floor(cz - radius);
            int maxBz = Mth.floor(cz + radius);

            for (int bx = minBx; bx <= maxBx; bx++) {
                int lx = bx - baseX;
                if (lx < 0 || lx >= 16) continue;
                double dx = (bx + 0.5 - cx) / radius;
                if (dx * dx >= 1.0) continue;

                for (int by = minBy; by <= maxBy; by++) {
                    double dy = (by + 0.5 - cy) / radius;
                    if (dx * dx + dy * dy >= 1.0) continue;
                    int ly = by - minY;

                    for (int bz = minBz; bz <= maxBz; bz++) {
                        int lz = bz - baseZ;
                        if (lz < 0 || lz >= 16) continue;
                        double dz = (bz + 0.5 - cz) / radius;
                        if (dx * dx + dy * dy + dz * dz >= 1.0) continue;

                        int idx = (ly * 16 + lz) * 16 + lx;
                        byte cell = terrain.terrain()[idx];
                        if (cell != ChunkOreSample.TERRAIN_STONE && cell != ChunkOreSample.TERRAIN_DEEPSLATE) {
                            continue;
                        }
                        if (discardOnAir > 0.0f && isAdjacentToAir(terrain, lx, ly, lz)) {
                            if (discardOnAir >= 1.0f || random.nextFloat() < discardOnAir) {
                                continue;
                            }
                        }
                        if (oreGrid[idx] != filterIndex) {
                            oreGrid[idx] = filterIndex;
                            placed++;
                            if (by < minFoundY[filterIndex]) minFoundY[filterIndex] = by;
                            if (by > maxFoundY[filterIndex]) maxFoundY[filterIndex] = by;
                            int band = Mth.clamp(ly / ChunkOreSample.BAND_SIZE, 0, yBands.length - 1);
                            yBands[band]++;
                        }
                    }
                }
            }
        }
        return placed;
    }

    private boolean isAdjacentToAir(CachedTerrain terrain, int lx, int ly, int lz) {
        if (ly + 1 < height && terrain.terrain()[((ly + 1) * 16 + lz) * 16 + lx] == ChunkOreSample.TERRAIN_AIR) return true;
        if (ly - 1 >= 0 && terrain.terrain()[((ly - 1) * 16 + lz) * 16 + lx] == ChunkOreSample.TERRAIN_AIR) return true;
        if (lx + 1 < 16 && terrain.terrain()[(ly * 16 + lz) * 16 + (lx + 1)] == ChunkOreSample.TERRAIN_AIR) return true;
        if (lx - 1 >= 0 && terrain.terrain()[(ly * 16 + lz) * 16 + (lx - 1)] == ChunkOreSample.TERRAIN_AIR) return true;
        if (lz + 1 < 16 && terrain.terrain()[(ly * 16 + (lz + 1)) * 16 + lx] == ChunkOreSample.TERRAIN_AIR) return true;
        if (lz - 1 >= 0 && terrain.terrain()[(ly * 16 + (lz - 1)) * 16 + lx] == ChunkOreSample.TERRAIN_AIR) return true;
        return false;
    }

    private WorldGenLevel createPreviewWorldGenLevel(CachedTerrain terrain, NoiseRouter router) {
        int baseX = terrain.chunkPos().getMinBlockX();
        int baseZ = terrain.chunkPos().getMinBlockZ();
        return (WorldGenLevel) Proxy.newProxyInstance(
                WorldGenLevel.class.getClassLoader(),
                new Class<?>[]{WorldGenLevel.class, PreviewNoiseProvider.class},
                (proxy, method, args) -> {
                    String name = method.getName();
                    return switch (name) {
                        case "rockandstone$getNoiseRouter" -> router;
                        case "getMinBuildHeight", "getMinY" -> minY;
                        case "getMaxBuildHeight" -> minY + height;
                        case "getMaxY" -> minY + height - 1;
                        case "getHeight" -> {
                            if (args == null || args.length == 0) {
                                yield height;
                            }
                            int wx = (int) args[1];
                            int wz = (int) args[2];
                            int lx = Mth.clamp(wx - baseX, 0, 15);
                            int lz = Mth.clamp(wz - baseZ, 0, 15);
                            yield terrain.surfaceHeights()[lz * 16 + lx];
                        }
                        case "getBlockState" -> {
                            BlockPos pos = (BlockPos) args[0];
                            int lx = pos.getX() - baseX;
                            int ly = pos.getY() - minY;
                            int lz = pos.getZ() - baseZ;
                            if (lx < 0 || lx >= 16 || lz < 0 || lz >= 16 || ly < 0 || ly >= height) {
                                yield Blocks.AIR.defaultBlockState();
                            }
                            byte cell = terrain.terrain()[(ly * 16 + lz) * 16 + lx];
                            yield switch (cell) {
                                case ChunkOreSample.TERRAIN_BEDROCK -> Blocks.BEDROCK.defaultBlockState();
                                case ChunkOreSample.TERRAIN_DEEPSLATE -> Blocks.DEEPSLATE.defaultBlockState();
                                case ChunkOreSample.TERRAIN_STONE, ChunkOreSample.TERRAIN_SURFACE -> Blocks.STONE.defaultBlockState();
                                case ChunkOreSample.TERRAIN_WATER -> Blocks.WATER.defaultBlockState();
                                default -> Blocks.AIR.defaultBlockState();
                            };
                        }
                        case "getSeed" -> seed;
                        case "getRandom" -> new LegacyRandomSource(seed);
                        default -> defaultReturnValue(method.getReturnType());
                    };
                }
        );
    }

    private static Object defaultReturnValue(Class<?> type) {
        if (!type.isPrimitive()) return null;
        if (type == boolean.class) return false;
        if (type == int.class) return 0;
        if (type == long.class) return 0L;
        if (type == float.class) return 0f;
        if (type == double.class) return 0d;
        if (type == short.class) return (short) 0;
        if (type == byte.class) return (byte) 0;
        if (type == char.class) return '\0';
        return null;
    }
}
