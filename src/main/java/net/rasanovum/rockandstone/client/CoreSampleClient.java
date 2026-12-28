package net.rasanovum.rockandstone.client;

import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.core.SectionPos;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.rasanovum.rockandstone.RockAndStone;
import net.rasanovum.rockandstone.client.preview.datapack.OreColorExtractor;
import net.rasanovum.rockandstone.client.preview.ui.CoreSampleBookScreen;
import net.rasanovum.rockandstone.item.CoreSampleData;
import net.rasanovum.rockandstone.util.OreNameNormalizer;
import net.rasanovum.rosetta.util.RegistryCompat;

import java.util.*;

public final class CoreSampleClient {
    private static final String[] COMPASS = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};
    private static final ResourceLocation[] BAND_TEX = {tex("band0"), tex("band1"), tex("band2")};
    private static final ResourceLocation ORE_BODY_TEX = tex("ore_body"), ORE_GLINT_TEX = tex("ore_glint");
    private static final int[][] POCKETS = {
            {5, 5, 7, 6, 6, 5}, {8, 6, 10, 7, 9, 6}, {8, 9, 10, 10, 9, 9},
            {6, 8, 7, 9, 5, 8}, {5, 11, 7, 12, 6, 11}, {8, 12, 10, 13, 9, 12}
    };
    private static ResourceManager cachedRm;
    private static OreColorExtractor extractor;
    private static final Map<String, int[]> TINTS = new LinkedHashMap<>(64, 0.75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, int[]> e) { return size() > 128; }
    };

    private static ResourceLocation tex(String name) {
        return RegistryCompat.getLocation(RockAndStone.MOD_ID, "textures/item/core_sample/" + name + ".png");
    }

    public static void registerItemProperty() {
        ItemProperties.register(RockAndStone.CORE_SAMPLE.get(), RegistryCompat.getLocation(RockAndStone.MOD_ID, "band_mask"),
                (stack, lvl, ent, seed) -> CoreSampleData.readVisual(stack).bandMaskCode() / 32.0f);
    }

    public static void openBook(CoreSampleData data) {
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(new CoreSampleBookScreen(mc.screen, data));
    }

    public static int getColor(ItemStack stack, int tintIndex) {
        return tintIndex < 0 || tintIndex >= 15 ? 0xFFFFFFFF : resolveTints(CoreSampleData.readVisual(stack))[tintIndex];
    }

    public static int[] resolveTints(CoreSampleData.VisualSummary vis) {
        ResourceManager rm = Minecraft.getInstance() != null ? Minecraft.getInstance().getResourceManager() : null;
        if (extractor == null || rm != cachedRm) { cachedRm = rm; extractor = new OreColorExtractor(rm); TINTS.clear(); }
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
        });
    }

    public static void renderCorePrism(PoseStack ms, MultiBufferSource buf, CoreSampleData.VisualSummary vis, int light, int overlay) {
        int[] tints = resolveTints(vis);
        PoseStack.Pose pose = ms.last();
        float hw = 3f / 16f, h = 11f / 16f;
        for (int b = 0; b < 3; b++) {
            VertexConsumer vc = buf.getBuffer(RenderType.entityCutoutNoCull(BAND_TEX[b]));
            for (int f = 0; f < 4; f++) sideQuad(pose, vc, f, hw, 0f, -hw, hw, 0f, h, 5f / 16f, 11f / 16f, 3f / 16f, 14f / 16f, tints[b], light, overlay);
        }
        quad(pose, buf.getBuffer(RenderType.entityCutoutNoCull(BAND_TEX[0])), -hw, h, -hw, -hw, h, hw, hw, h, hw, hw, h, -hw, 5f / 16f, 11f / 16f, 3f / 16f, 8f / 16f, 0, 1, 0, tints[0], light, overlay);
        quad(pose, buf.getBuffer(RenderType.entityCutoutNoCull(BAND_TEX[2])), -hw, 0, hw, -hw, 0, -hw, hw, 0, -hw, hw, 0, hw, 5f / 16f, 11f / 16f, 12f / 16f, 14f / 16f, 0, -1, 0, tints[2], light, overlay);
        renderOreLayer(pose, buf.getBuffer(RenderType.entityCutoutNoCull(ORE_BODY_TEX)), vis.pocketOres(), tints, false, hw, light, overlay);
        renderOreLayer(pose, buf.getBuffer(RenderType.entityCutoutNoCull(ORE_GLINT_TEX)), vis.pocketOres(), tints, true, hw, light, overlay);
    }

    private static void renderOreLayer(PoseStack.Pose pose, VertexConsumer vc, String[] pockets, int[] tints, boolean glint, float hw, int light, int overlay) {
        float eps = glint ? 0.0020f : 0.0012f;
        for (int i = 0; i < 6; i++) {
            if (pockets[i] == null || pockets[i].isEmpty()) continue;
            int[] p = POCKETS[i];
            int px0 = glint ? p[4] : p[0], py0 = glint ? p[5] : p[1], px1 = (glint ? p[4] : p[2]) + 1, py1 = (glint ? p[5] : p[3]) + 1;
            float x0 = (px0 - 5f) / 6f, x1 = (px1 - 5f) / 6f, y0 = (14 - py1) / 16f, y1 = (14 - py0) / 16f;
            int color = tints[(glint ? 4 : 3) + i * 2];
            for (int f = 0; f < 4; f++) {
                boolean fl = (f & 1) == 1;
                sideQuad(pose, vc, f, hw, eps, -hw + (fl ? 1f - x1 : x0) * 2f * hw, -hw + (fl ? 1f - x0 : x1) * 2f * hw, y0, y1,
                        (fl ? px1 : px0) / 16f, (fl ? px0 : px1) / 16f, py0 / 16f, py1 / 16f, color, light, overlay);
            }
        }
    }

    private static void sideQuad(PoseStack.Pose pose, VertexConsumer vc, int f, float hw, float eps,
                                 float s0, float s1, float y0, float y1, float u0, float u1, float v0, float v1, int argb, int light, int overlay) {
        float d = hw + eps;
        switch (f) {
            case 0 -> quad(pose, vc, s0, y1, d, s0, y0, d, s1, y0, d, s1, y1, d, u0, u1, v0, v1, 0, 0, 1, argb, light, overlay);
            case 1 -> quad(pose, vc, -s0, y1, -d, -s0, y0, -d, -s1, y0, -d, -s1, y1, -d, u0, u1, v0, v1, 0, 0, -1, argb, light, overlay);
            case 2 -> quad(pose, vc, d, y1, -s0, d, y0, -s0, d, y0, -s1, d, y1, -s1, u0, u1, v0, v1, 1, 0, 0, argb, light, overlay);
            default -> quad(pose, vc, -d, y1, s0, -d, y0, s0, -d, y0, s1, -d, y1, s1, u0, u1, v0, v1, -1, 0, 0, argb, light, overlay);
        }
    }

    private static void quad(PoseStack.Pose p, VertexConsumer vc, float x0, float y0, float z0, float x1, float y1, float z1,
                             float x2, float y2, float z2, float x3, float y3, float z3, float u0, float u1, float v0, float v1,
                             float nx, float ny, float nz, int c, int l, int o) {
        int r = (c >>> 16) & 0xFF, g = (c >>> 8) & 0xFF, b = c & 0xFF;
        put(p, vc, x0, y0, z0, r, g, b, u0, v0, nx, ny, nz, l, o); put(p, vc, x1, y1, z1, r, g, b, u0, v1, nx, ny, nz, l, o);
        put(p, vc, x2, y2, z2, r, g, b, u1, v1, nx, ny, nz, l, o); put(p, vc, x3, y3, z3, r, g, b, u1, v0, nx, ny, nz, l, o);
    }

    private static void put(PoseStack.Pose p, VertexConsumer vc, float x, float y, float z, int r, int g, int b,
                            float u, float v, float nx, float ny, float nz, int l, int o) {
        //? if <1.21 {
        /*vc.vertex(p.pose(), x, y, z).color(r, g, b, 255).uv(u, v).overlayCoords(o).uv2(l).normal(p.normal(), nx, ny, nz).endVertex();
        *///?} else {
        vc.addVertex(p.pose(), x, y, z).setColor(r, g, b, 255).setUv(u, v).setOverlay(o).setLight(l).setNormal(p, nx, ny, nz);
        //?}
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
        return Language.getInstance().has(key) ? Component.translatable(key) : Component.literal(OreNameNormalizer.titleCase(path));
    }
}
