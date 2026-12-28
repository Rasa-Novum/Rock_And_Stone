package net.rasanovum.rockandstone.item;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.rasanovum.rosetta.nbt.NbtCompat;
import net.rasanovum.rosetta.util.*;
import org.jetbrains.annotations.Nullable;

import java.util.*;

public record CoreSampleData(
        int chunkX, int chunkZ, String biomeId, String dimensionId,
        int minY, int maxY, int seaLevel, int maxSurfaceY, int sampleYield,
        List<OreEntry> ores, int[] packedBlocks, VisualSummary visual
) {
    private static final String ROOT_KEY = "CoreSample";

    public record VisualSummary(String[] hostBlocks, String[] pocketOres) {
        public static final VisualSummary DEFAULT_EMPTY = new VisualSummary(
                new String[]{"minecraft:stone", "minecraft:stone", "minecraft:deepslate"}, new String[]{"", "", "", "", "", ""});
        public int bandMaskCode() {
            int c = 0;
            for (int b = 0; b < 3; b++) c = c * 3 + (pocketOres[b * 2].isEmpty() ? 0 : 1) + (pocketOres[b * 2 + 1].isEmpty() ? 0 : 1);
            return c;
        }
        public String cacheKey() { return String.join("|", hostBlocks) + "#" + String.join(",", pocketOres); }
    }

    public record OreEntry(String blockId, int count) {
        public Block resolveBlock() { return resolveBlockById(blockId, Blocks.IRON_ORE); }
        public String displayName() { String n = resolveBlock().getName().getString(); return n.endsWith(" Ore") ? n.substring(0, n.length() - 4) : n; }
    }

    public static Block resolveBlockById(String id, Block fb) {
        if (id == null || id.isEmpty()) return fb;
        try { Block b = RegistryCompat.registryGet(BuiltInRegistries.BLOCK, RegistryCompat.getLocation(id)); return b != null && b != Blocks.AIR ? b : fb; }
        catch (RuntimeException e) { return fb; }
    }

    public static ItemStack createSampleStack(ServerLevel level, BlockPos pos, BlockPos origin, int minYield, int maxYield) {
        ItemStack sample = new ItemStack(net.rasanovum.rockandstone.RockAndStone.CORE_SAMPLE.get());
        scanChunk(level, WorldCompat.chunkPosFromBlockPos(pos), origin, minYield, maxYield).write(sample);
        return sample;
    }

    @SuppressWarnings("unchecked")
    public static CoreSampleData scanChunk(ServerLevel level, ChunkPos pos, BlockPos origin, int minYield, int maxYield) {
        String dim = RegistryCompat.keyLocation(level.dimension()).toString();
        Random chunkRng = new Random(chunkSeed(level.getSeed(), pos.x, pos.z, dim));
        int lo = Mth.clamp(Math.min(minYield, maxYield), 1, 100);
        int hi = Mth.clamp(Math.max(minYield, maxYield), 1, 100);
        int yieldPct = lo == hi ? lo : lo + chunkRng.nextInt(hi - lo + 1);
        int minY = WorldCompat.minBuildHeight(level), maxY = WorldCompat.maxBuildHeight(level), sea = level.getSeaLevel(), surf = sea + 8;
        LevelChunk chunk = WorldCompat.getFullChunk(level, pos.x, pos.z);
        if (chunk != null) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++)
            surf = Math.max(surf, chunk.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z));
        surf = Mth.clamp(surf, minY + 16, maxY);

        Map<Block, Integer> tempIdx = new HashMap<>();
        List<Block> order = new ArrayList<>();
        Map<Block, Integer>[] rock = new Map[]{new HashMap<>(), new HashMap<>(), new HashMap<>()};
        Map<Block, Integer>[] fbRock = new Map[]{new HashMap<>(), new HashMap<>(), new HashMap<>()};
        int[] raw = new int[1024];
        int rawN = 0;

        if (chunk != null) {
            LevelChunkSection[] secs = chunk.getSections();
            for (int si = 0; si < secs.length; si++) {
                LevelChunkSection sec = secs[si];
                if (sec == null || sec.hasOnlyAir()) continue;
                for (int sy = 0; sy < 16; sy++) {
                    int ly = (si << 4) + sy, wy = minY + ly;
                    if (ly < 0 || wy >= maxY) continue;
                    int band = bandForY(wy, minY, surf);
                    for (int lz = 0; lz < 16; lz++) for (int lx = 0; lx < 16; lx++) {
                        BlockState st = sec.getBlockState(lx, sy, lz);
                        if (st.isAir()) continue;
                        Block b = st.getBlock();
                        if (isOreBlock(b)) {
                            Integer idx = tempIdx.get(b);
                            if (idx == null) { if (order.size() >= 255) continue; idx = order.size(); tempIdx.put(b, idx); order.add(b); }
                            if (rawN == raw.length) raw = Arrays.copyOf(raw, raw.length * 2);
                            raw[rawN++] = ((idx & 0xFF) << 20) | ((ly & 0xFFF) << 8) | ((lz & 0xF) << 4) | (lx & 0xF);
                        } else if (st.canOcclude() && b != Blocks.BEDROCK && st.getFluidState().isEmpty()) {
                            boolean soil = st.is(BlockTags.DIRT) || st.is(BlockTags.SAND) || st.is(BlockTags.ICE) || b == Blocks.GRAVEL || b == Blocks.SNOW_BLOCK;
                            (soil ? fbRock[band] : rock[band]).merge(b, 1, Integer::sum);
                        }
                    }
                }
            }
        }

        // Deterministically sample yieldPct% of the ore pool in 4x4x4 spatial cells so veins stay intact.
        int[] sampled = raw;
        int sampledN = rawN;
        if (yieldPct < 100 && rawN > 0) {
            int keepN = Math.max(1, (int) Math.round(rawN * (yieldPct / 100.0)));
            Map<Integer, List<Integer>> cells = new TreeMap<>();
            for (int i = 0; i < rawN; i++) {
                int p = raw[i], cell = ((((p >>> 8) & 0xFFF) >> 2) << 4) | ((((p >>> 4) & 0xF) >> 2) << 2) | ((p & 0xF) >> 2);
                cells.computeIfAbsent(cell, k -> new ArrayList<>(8)).add(p);
            }
            List<List<Integer>> cellList = new ArrayList<>(cells.values());
            Collections.shuffle(cellList, chunkRng);
            sampled = new int[keepN];
            sampledN = 0;
            for (List<Integer> cell : cellList) {
                for (int p : cell) {
                    sampled[sampledN++] = p;
                    if (sampledN >= keepN) break;
                }
                if (sampledN >= keepN) break;
            }
        }

        Map<Block, Integer> counts = new HashMap<>();
        Map<Block, Integer>[] bandOres = new Map[]{new HashMap<>(), new HashMap<>(), new HashMap<>()};
        for (int i = 0; i < sampledN; i++) {
            int p = sampled[i], ly = (p >>> 8) & 0xFFF;
            Block b = order.get((p >>> 20) & 0xFF);
            counts.merge(b, 1, Integer::sum);
            bandOres[bandForY(minY + ly, minY, surf)].merge(b, 1, Integer::sum);
        }

        List<Block> sorted = new ArrayList<>(counts.keySet());
        sorted.sort(Comparator.comparingInt((Block b) -> counts.getOrDefault(b, 0)).reversed());
        int[] remap = new int[order.size()];
        Arrays.fill(remap, -1);
        List<OreEntry> entries = new ArrayList<>(sorted.size());
        for (int i = 0; i < sorted.size(); i++) {
            Block b = sorted.get(i);
            remap[tempIdx.get(b)] = i;
            entries.add(new OreEntry(BuiltInRegistries.BLOCK.getKey(b).toString(), counts.get(b)));
        }
        int outN = Math.min(sampledN, 4096);
        int[] packed = new int[outN];
        for (int i = 0; i < outN; i++) {
            int p = sampled[sampledN <= 4096 ? i : (int) ((long) i * sampledN / outN)];
            packed[i] = (p & 0x000FFFFF) | ((remap[(p >>> 20) & 0xFF] & 0xFF) << 20);
        }

        String biome = level.getBiome(origin).unwrapKey().map(k -> RegistryCompat.keyLocation(k).toString()).orElse("minecraft:plains");
        return new CoreSampleData(pos.x, pos.z, biome, dim, minY, maxY, sea, surf, yieldPct, entries, packed,
                new VisualSummary(resolveHostBands(rock, fbRock, dim, minY), allocateBandPockets(bandOres)));
    }

    private static long chunkSeed(long worldSeed, int cx, int cz, String dim) {
        long h = worldSeed ^ (cx * 0x9E3779B97F4A7C15L) ^ (cz * 0xBF58476D1CE4E5B9L) ^ (dim.hashCode() * 0x94D049BB133111EBL);
        h = (h ^ (h >>> 30)) * 0xBF58476D1CE4E5B9L;
        h = (h ^ (h >>> 27)) * 0x94D049BB133111EBL;
        return h ^ (h >>> 31);
    }

    private static int bandForY(int wy, int minY, int surf) {
        double rel = (wy - minY) / (double) Math.max(3, surf - minY);
        return rel >= 2.0 / 3.0 ? 0 : (rel >= 1.0 / 3.0 ? 1 : 2);
    }

    private static String[] resolveHostBands(Map<Block, Integer>[] primary, Map<Block, Integer>[] fallback, String dim, int minY) {
        String[] out = new String[3];
        String[] defs = "minecraft:the_nether".equals(dim) ? new String[]{"minecraft:netherrack", "minecraft:netherrack", "minecraft:netherrack"}
                : "minecraft:the_end".equals(dim) ? new String[]{"minecraft:end_stone", "minecraft:end_stone", "minecraft:end_stone"}
                : new String[]{"minecraft:stone", "minecraft:stone", minY < 0 ? "minecraft:deepslate" : "minecraft:stone"};
        for (int b = 0; b < 3; b++) {
            Map<Block, Integer> src = primary[b].isEmpty() ? fallback[b] : primary[b];
            out[b] = src.entrySet().stream().max(Map.Entry.comparingByValue()).map(e -> BuiltInRegistries.BLOCK.getKey(e.getKey()).toString()).orElse(null);
        }
        for (int b = 0; b < 3; b++)
            if (out[b] == null) out[b] = b > 0 && out[b - 1] != null ? out[b - 1] : (b < 2 && out[b + 1] != null ? out[b + 1] : defs[b]);
        return out;
    }

    private static String[] allocateBandPockets(Map<Block, Integer>[] bandOres) {
        String[] pockets = {"", "", "", "", "", ""};
        int bestBand = -1, bestTotal = 0;
        String bestOre = "";
        for (int b = 0; b < 3; b++) {
            if (bandOres[b].isEmpty()) continue;
            List<Map.Entry<Block, Integer>> s = new ArrayList<>(bandOres[b].entrySet());
            s.sort(Map.Entry.<Block, Integer>comparingByValue().reversed());
            int total = s.stream().mapToInt(Map.Entry::getValue).sum();
            String topId = BuiltInRegistries.BLOCK.getKey(s.get(0).getKey()).toString();
            if (total > bestTotal) { bestTotal = total; bestBand = b; bestOre = topId; }
            if (total >= 90) {
                pockets[b * 2] = topId;
                pockets[b * 2 + 1] = s.size() == 1 || s.get(0).getValue() * 100 >= total * 72 ? topId : BuiltInRegistries.BLOCK.getKey(s.get(1).getKey()).toString();
            } else if (total >= 6) pockets[b * 2] = topId;
        }
        if (bestBand >= 0 && Arrays.stream(pockets).allMatch(String::isEmpty)) pockets[bestBand * 2] = bestOre;
        return pockets;
    }

    public static boolean isOreBlock(Block b) {
        String p = BuiltInRegistries.BLOCK.getKey(b).getPath();
        return p.contains("_ore") || p.contains("ancient_debris") || p.endsWith("_debris") || (p.startsWith("raw_") && p.endsWith("_block"));
    }

    public void write(ItemStack stack) {
        CompoundTag root = ItemCompat.copyCustomData(stack), tag = new CompoundTag();
        tag.putInt("cx", chunkX); tag.putInt("cz", chunkZ); tag.putString("biome", biomeId); tag.putString("dim", dimensionId);
        tag.putInt("minY", minY); tag.putInt("maxY", maxY); tag.putInt("sea", seaLevel); tag.putInt("surf", maxSurfaceY);
        tag.putInt("yield", sampleYield);
        putStrings(tag, "palette", ores.stream().map(OreEntry::blockId).toArray(String[]::new));
        tag.putIntArray("counts", ores.stream().mapToInt(OreEntry::count).toArray());
        tag.putIntArray("blocks", packedBlocks);
        putStrings(tag, "hosts", visual.hostBlocks());
        putStrings(tag, "vis", visual.pocketOres());
        root.put(ROOT_KEY, tag);
        ItemCompat.setCustomData(stack, root);
    }

    private static void putStrings(CompoundTag tag, String key, String[] arr) {
        ListTag list = new ListTag(); for (String s : arr) list.add(StringTag.valueOf(s)); tag.put(key, list);
    }

    private static String[] getStrings(CompoundTag tag, String key) {
        ListTag list = NbtCompat.getList(tag, key, CompoundTag.TAG_STRING);
        String[] out = new String[list.size()];
        for (int i = 0; i < out.length; i++) out[i] = NbtCompat.getString(list, i);
        return out;
    }

    private static VisualSummary parseVisual(CompoundTag tag) {
        String[] h = getStrings(tag, "hosts"), v = getStrings(tag, "vis");
        return h.length == 3 && v.length == 6 ? new VisualSummary(h, v) : VisualSummary.DEFAULT_EMPTY;
    }

    public static VisualSummary readVisual(ItemStack stack) {
        CompoundTag root = ItemCompat.copyCustomData(stack);
        return NbtCompat.contains(root, ROOT_KEY) ? parseVisual(NbtCompat.getCompound(root, ROOT_KEY)) : VisualSummary.DEFAULT_EMPTY;
    }

    public static @Nullable CoreSampleData read(ItemStack stack) {
        CompoundTag root = ItemCompat.copyCustomData(stack);
        if (!NbtCompat.contains(root, ROOT_KEY)) return null;
        CompoundTag tag = NbtCompat.getCompound(root, ROOT_KEY);
        int sea = NbtCompat.getInt(tag, "sea", 63);
        String[] pal = getStrings(tag, "palette");
        int[] cnts = NbtCompat.getIntArray(tag, "counts");
        List<OreEntry> entries = new ArrayList<>(pal.length);
        for (int i = 0; i < pal.length; i++) entries.add(new OreEntry(pal[i], i < cnts.length ? cnts[i] : 0));
        return new CoreSampleData(NbtCompat.getInt(tag, "cx", 0), NbtCompat.getInt(tag, "cz", 0),
                NbtCompat.getString(tag, "biome", "minecraft:plains"), NbtCompat.getString(tag, "dim", "minecraft:overworld"),
                NbtCompat.getInt(tag, "minY", -64), NbtCompat.getInt(tag, "maxY", 320), sea, NbtCompat.getInt(tag, "surf", Math.max(sea + 8, 96)),
                Mth.clamp(NbtCompat.getInt(tag, "yield", NbtCompat.getInt(tag, "acc", 100)), 1, 100), entries, NbtCompat.getIntArray(tag, "blocks"), parseVisual(tag));
    }
}
