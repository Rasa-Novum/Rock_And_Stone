package net.rasanovum.rockandstone.client.preview.datapack;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.level.block.Block;
import net.rasanovum.rosetta.util.ClientCompat;
import net.rasanovum.rosetta.util.RegistryCompat;
import net.rasanovum.rosetta.util.ResourceCompat;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Extracts representative ore colors procedurally from active resource pack textures:
 * storage block -> drop item -> non-stone ore speckles -> map color / hash fallback.
 */
public final class OreColorExtractor {
    private static final String[] BLOCK_PATTERNS = {"%s_block", "block_%s", "raw_%s_block", "%s_bricks"};
    private static final String[] ITEM_PATTERNS = {"raw_%s", "%s_ingot", "%s", "%s_lazuli", "%s_gem", "%s_dust", "%s_crystal", "%s_shard", "%s_scrap"};

    private final @Nullable ResourceManager resourceManager;
    private final Map<Block, Integer> colorCache = new HashMap<>();
    private final Map<Block, Integer> blockColorCache = new HashMap<>();

    public OreColorExtractor(@Nullable ResourceManager resourceManager) {
        this.resourceManager = resourceManager;
    }

    public int extractColor(Block block, String keyHint) {
        return colorCache.computeIfAbsent(block, b -> computeColor(b, keyHint));
    }

    public int extractBlockColor(Block block) {
        return blockColorCache.computeIfAbsent(block, b -> {
            Integer c = resourceManager != null ? sampleTexture(resolveBlockTexture(b, BuiltInRegistries.BLOCK.getKey(b)), false, false) : null;
            int mc = b.defaultMapColor().col;
            return c != null ? liftMinLuma(c) : (mc != 0 ? liftMinLuma(0xFF000000 | mc) : 0xFF8A8A8A);
        });
    }

    private int computeColor(Block block, String keyHint) {
        ResourceLocation blockId = BuiltInRegistries.BLOCK.getKey(block);
        if (resourceManager != null) {
            Integer color = sampleCandidates(blockId, BLOCK_PATTERNS, true);
            if (color == null) color = sampleCandidates(blockId, ITEM_PATTERNS, false);
            if (color == null) color = sampleTexture(resolveBlockTexture(block, blockId), true, false);
            if (color != null) return liftMinLuma(color);
        }
        int mapColor = block.defaultMapColor().col;
        if (mapColor != 0 && mapColor != 0x707070 && mapColor != 0x646464) {
            return liftMinLuma(0xFF000000 | mapColor);
        }
        int h = (blockId.getPath() + "_" + keyHint).toLowerCase(Locale.ROOT).hashCode();
        return 0xFF000000 | ((96 + Math.abs(h & 0x7F)) << 16) | ((96 + Math.abs((h >> 8) & 0x7F)) << 8) | (96 + Math.abs((h >> 16) & 0x7F));
    }

    private @Nullable Integer sampleCandidates(ResourceLocation oreId, String[] patterns, boolean isBlock) {
        String stem = deriveStem(oreId.getPath());
        if (stem.isEmpty()) return null;
        List<String> namespaces = "minecraft".equals(oreId.getNamespace()) ? List.of("minecraft") : List.of(oreId.getNamespace(), "minecraft");
        for (String ns : namespaces) {
            for (String pattern : patterns) {
                String name = String.format(Locale.ROOT, pattern, stem);
                ResourceLocation loc = isBlock
                        ? BuiltInRegistries.BLOCK.getOptional(RegistryCompat.getLocation(ns, name))
                                .map(b -> resolveBlockTexture(b, RegistryCompat.getLocation(ns, name)))
                                .orElseGet(() -> RegistryCompat.getLocation(ns, "textures/block/" + name + ".png"))
                        : RegistryCompat.getLocation(ns, "textures/item/" + name + ".png");
                Integer color = sampleTexture(loc, false, true);
                if (color != null) return color;
            }
        }
        return null;
    }

    private @Nullable Integer sampleTexture(ResourceLocation loc, boolean skipStoneGray, boolean stripDarkOutline) {
        if (resourceManager == null || !ResourceCompat.hasResource(resourceManager, loc)) return null;
        try (var stream = ResourceCompat.open(resourceManager, loc); NativeImage img = NativeImage.read(stream)) {
            int size = Math.min(img.getWidth(), img.getHeight());
            if (size <= 0) return null;
            int[] rgb = new int[size * size];
            int count = 0, brightCount = 0;
            for (int y = 0; y < size; y++) {
                for (int x = 0; x < size; x++) {
                    int abgr = ClientCompat.nativeImageGetPixel(img, x, y);
                    if (((abgr >>> 24) & 0xFF) < 128) continue;
                    int r = abgr & 0xFF, g = (abgr >>> 8) & 0xFF, b = (abgr >>> 16) & 0xFF;
                    if (skipStoneGray) {
                        int max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b)), avg = (r + g + b) / 3;
                        if (max > 0 && (max - min) * 7 < max && avg >= 52 && avg <= 168) continue;
                    }
                    rgb[count++] = (r << 16) | (g << 8) | b;
                    if (r + g + b >= 135) brightCount++;
                }
            }
            if (count == 0) return null;
            boolean dropDark = stripDarkOutline && brightCount * 3 >= count;
            return dominantCluster(rgb, count, dropDark);
        } catch (IOException | RuntimeException ignored) {
            return null;
        }
    }

    private static @Nullable Integer dominantCluster(int[] rgb, int count, boolean dropDark) {
        double[] bW = new double[512], bR = new double[512], bG = new double[512], bB = new double[512];
        for (int i = 0; i < count; i++) {
            int c = rgb[i], r = (c >> 16) & 0xFF, g = (c >> 8) & 0xFF, b = c & 0xFF;
            if (dropDark && r + g + b < 105) continue;
            double w = satWeight(r, g, b);
            int idx = ((r >> 5) << 6) | ((g >> 5) << 3) | (b >> 5);
            bW[idx] += w; bR[idx] += r * w; bG[idx] += g * w; bB[idx] += b * w;
        }
        int best = -1;
        for (int i = 0; i < 512; i++) if (bW[i] > (best < 0 ? 0.0 : bW[best])) best = i;
        if (best < 0) return null;
        double sr = bR[best] / bW[best], sg = bG[best] / bW[best], sb = bB[best] / bW[best];
        double tw = 0, ar = 0, ag = 0, ab = 0;
        for (int i = 0; i < count; i++) {
            int c = rgb[i], r = (c >> 16) & 0xFF, g = (c >> 8) & 0xFF, b = c & 0xFF;
            if ((dropDark && r + g + b < 105) || Math.abs(r - sr) + Math.abs(g - sg) + Math.abs(b - sb) > 64.0) continue;
            double w = satWeight(r, g, b);
            tw += w; ar += r * w; ag += g * w; ab += b * w;
        }
        int or = clamp((int) Math.round(tw > 0 ? ar / tw : sr));
        int og = clamp((int) Math.round(tw > 0 ? ag / tw : sg));
        int ob = clamp((int) Math.round(tw > 0 ? ab / tw : sb));
        return 0xFF000000 | (or << 16) | (og << 8) | ob;
    }

    private static double satWeight(int r, int g, int b) {
        int max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b));
        return 1.0 + (max == 0 ? 0.0 : 1.5 * (max - min) / max);
    }

    private static ResourceLocation resolveBlockTexture(Block block, ResourceLocation blockId) {
        try {
            Minecraft mc = Minecraft.getInstance();
            TextureAtlasSprite sprite = mc != null ? mc.getBlockRenderer().getBlockModel(block.defaultBlockState()).getParticleIcon() : null;
            if (sprite != null && sprite.contents() != null && !"missingno".equals(sprite.contents().name().getPath())) {
                ResourceLocation name = sprite.contents().name();
                return RegistryCompat.getLocation(name.getNamespace(), "textures/" + name.getPath() + ".png");
            }
        } catch (RuntimeException ignored) {}
        return RegistryCompat.getLocation(blockId.getNamespace(), "textures/block/" + blockId.getPath() + ".png");
    }

    private static String deriveStem(String path) {
        String s = path.toLowerCase(Locale.ROOT);
        if (s.equals("ancient_debris")) return "netherite";
        for (String p : new String[]{"deepslate_", "nether_", "end_", "raw_"}) if (s.startsWith(p)) s = s.substring(p.length());
        for (String x : new String[]{"_ore", "_block"}) if (s.endsWith(x)) s = s.substring(0, s.length() - x.length());
        return s;
    }

    private static int liftMinLuma(int argb) {
        int r = (argb >>> 16) & 0xFF, g = (argb >>> 8) & 0xFF, b = argb & 0xFF;
        int luma = (r * 299 + g * 587 + b * 114) / 1000;
        if (luma >= 44) return argb;
        int lift = 44 - luma;
        return 0xFF000000 | (clamp(r + lift) << 16) | (clamp(g + lift) << 8) | clamp(b + lift);
    }

    private static int clamp(int v) { return Math.max(0, Math.min(255, v)); }
}
