package net.rasanovum.rockandstone.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.core.SectionPos;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.rasanovum.rockandstone.RockAndStone;
import net.rasanovum.rockandstone.client.preview.datapack.OreColorExtractor;
import net.rasanovum.rockandstone.client.preview.ui.CoreSampleBookScreen;
import net.rasanovum.rockandstone.item.CoreSampleData;
import net.rasanovum.rosetta.util.RegistryCompat;

import java.util.*;

public final class CoreSampleClient {
    private static final String[] COMPASS = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};
    private static ResourceManager cachedRm;
    private static OreColorExtractor extractor;
    private static final Map<String, int[]> TINTS = new LinkedHashMap<>(64, 0.75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, int[]> e) { return size() > 128; }
    };

    public static void registerItemProperty() {
        ItemProperties.register(RockAndStone.CORE_SAMPLE.get(), RegistryCompat.getLocation(RockAndStone.MOD_ID, "band_mask"),
                (stack, lvl, ent, seed) -> CoreSampleData.readVisual(stack).bandMaskCode() / 32.0f);
    }

    public static void openBook(CoreSampleData data) {
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(new CoreSampleBookScreen(mc.screen, data));
    }

    public static int getColor(ItemStack stack, int tintIndex) {
        if (tintIndex < 0 || tintIndex >= 15) return 0xFFFFFFFF;
        ResourceManager rm = Minecraft.getInstance() != null ? Minecraft.getInstance().getResourceManager() : null;
        if (extractor == null || rm != cachedRm) { cachedRm = rm; extractor = new OreColorExtractor(rm); TINTS.clear(); }
        CoreSampleData.VisualSummary vis = CoreSampleData.readVisual(stack);
        return TINTS.computeIfAbsent(vis.cacheKey(), k -> {
            int[] out = new int[15];
            for (int b = 0; b < 3; b++)
                out[b] = scaleLift(extractor.extractBlockColor(CoreSampleData.resolveBlockById(vis.hostBlocks()[b], b == 2 ? Blocks.DEEPSLATE : Blocks.STONE)), 1.22, 0.0);
            for (int p = 0; p < 6; p++) {
                String id = vis.pocketOres()[p];
                if (id == null || id.isEmpty()) { out[3 + p * 2] = out[4 + p * 2] = out[p / 2]; continue; }
                int base = extractor.extractColor(CoreSampleData.resolveBlockById(id, Blocks.IRON_ORE), id);
                int r = (base >>> 16) & 0xFF, g = (base >>> 8) & 0xFF, bl = base & 0xFF;
                double e = Math.max((0.299 * r + 0.587 * g + 0.114 * bl) / 255.0, Math.max(r, Math.max(g, bl)) / 255.0 * 0.68);
                out[3 + p * 2] = scaleLift(base, 1.12, Math.max(0.0, Math.min(0.14, (e - 0.25) * 0.22)));
                out[4 + p * 2] = scaleLift(base, e < 0.25 ? 1.12 : 1.30, e < 0.25 ? 0.03 : Math.max(0.08, Math.min(0.56, (e - 0.17) * 0.82)));
            }
            return out;
        })[tintIndex];
    }

    private static int scaleLift(int argb, double scale, double lift) {
        int out = 0xFF000000;
        for (int s = 16; s >= 0; s -= 8)
            out |= Math.max(0, Math.min(255, (int) Math.round(Math.min(255.0, ((argb >>> s) & 0xFF) * scale) * (1.0 - lift) + 255.0 * lift))) << s;
        return out;
    }

    public static Component formatLocation(CoreSampleData data) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc != null ? mc.player : null;
        if (Screen.hasShiftDown() || p == null || mc.level == null)
            return Component.translatable("tooltip.rockandstone.core_sample.chunk", data.chunkX(), data.chunkZ());
        if (!RegistryCompat.keyLocation(mc.level.dimension()).toString().equals(data.dimensionId()))
            return formatId("dimension", data.dimensionId());
        if (SectionPos.blockToSectionCoord(p.getBlockX()) == data.chunkX() && SectionPos.blockToSectionCoord(p.getBlockZ()) == data.chunkZ())
            return Component.translatable("tooltip.rockandstone.core_sample.here");
        double dx = ((data.chunkX() << 4) + 8.0) - p.getX(), dz = ((data.chunkZ() << 4) + 8.0) - p.getZ(), dist = Math.hypot(dx, dz);
        String dir = COMPASS[(int) Math.floor((Math.toDegrees(Math.atan2(dx, -dz)) + 382.5) / 45.0) & 7];
        return Component.literal(dist >= 1000.0 ? String.format(Locale.ROOT, "%.1f km %s", dist / 1000.0, dir) : String.format(Locale.ROOT, "%d m %s", Math.round(dist), dir));
    }

    public static Component formatId(String prefix, String id) {
        int c = id.indexOf(':');
        String ns = c >= 0 ? id.substring(0, c) : "minecraft", path = c >= 0 ? id.substring(c + 1) : id;
        String key = prefix + "." + ns + "." + path.replace('/', '.');
        if (Language.getInstance().has(key)) return Component.translatable(key);
        StringBuilder sb = new StringBuilder();
        for (String w : path.split("[_/]")) if (!w.isEmpty()) {
            if (!sb.isEmpty()) sb.append(' ');
            sb.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1).toLowerCase(Locale.ROOT));
        }
        return Component.literal(sb.isEmpty() ? id : sb.toString());
    }
}
