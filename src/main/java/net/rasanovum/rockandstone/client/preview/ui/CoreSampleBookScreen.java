package net.rasanovum.rockandstone.client.preview.ui;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.rasanovum.rockandstone.RockAndStone;
import net.rasanovum.rockandstone.client.CoreSampleClient;
import net.rasanovum.rockandstone.client.preview.datapack.OreColorExtractor;
import net.rasanovum.rockandstone.client.preview.model.*;
import net.rasanovum.rockandstone.item.CoreSampleData;
import net.rasanovum.rockandstone.util.*;
import net.rasanovum.rosetta.client.gui.*;
import net.rasanovum.rosetta.util.RegistryCompat;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.*;
import java.util.function.BooleanSupplier;

public final class CoreSampleBookScreen extends CompatScreen {
    private static final ResourceLocation BOOK_TEX = RegistryCompat.getLocation(RockAndStone.MOD_ID, "textures/gui/core_sample_book.png");
    private static final int BOOK_W = 335, BOOK_H = 220, ROW_H = 12, INK = 0xFF362B22, SUB = 0xFF5D4D3E, MUTED = 0xFF7B6A5A, RULE = 0xAA6E5C4B;

    private final @Nullable Screen parent;
    private final CoreSampleData data;
    private final OrePreviewTheme theme = OrePreviewTheme.parchmentBook();
    private final ChunkViewportRenderer viewport = new ChunkViewportRenderer();
    private final PreviewScrollbar scrollbar = new PreviewScrollbar(16);
    private final List<EditableOreFilter> filters;
    private final int[] groupCounts;
    private final ChunkOreSample sample;
    private int leftPos, topPos, listScroll;

    private static final class OreGroup {
        final String key;
        ResourceLocation id;
        Block rep;
        String name;
        int count;
        OreGroup(String key, ResourceLocation id, Block rep, String name) { this.key = key; this.id = id; this.rep = rep; this.name = name; }
    }

    public CoreSampleBookScreen(@Nullable Screen parent, CoreSampleData data) {
        super(Component.translatable("screen.rockandstone.core_sample_title"));
        this.parent = parent;
        this.data = data;

        // Group stone/deepslate variants of the same ore into a single book entry.
        Map<String, OreGroup> byKey = new LinkedHashMap<>();
        int origN = data.ores().size();
        OreGroup[] origGroup = new OreGroup[origN];
        for (int i = 0; i < origN; i++) {
            CoreSampleData.OreEntry e = data.ores().get(i);
            ResourceLocation id = safeLoc(e.blockId());
            String key = OreNameNormalizer.normalizeId(id);
            Block b = e.resolveBlock();
            OreGroup g = byKey.get(key);
            if (g == null) {
                g = new OreGroup(key, id, b, groupedDisplayName(id, b));
                byKey.put(key, g);
            } else if (g.id.getPath().startsWith("deepslate_") && !id.getPath().startsWith("deepslate_")) {
                g.id = id; g.rep = b; g.name = groupedDisplayName(id, b);
            }
            g.count += e.count();
            origGroup[i] = g;
        }

        List<OreGroup> groups = new ArrayList<>(byKey.values());
        groups.sort(Comparator.comparingInt((OreGroup g) -> g.count).reversed());
        int n = groups.size();
        Map<OreGroup, Integer> groupIdx = new IdentityHashMap<>(n);
        OreColorExtractor ext = new OreColorExtractor(Minecraft.getInstance().getResourceManager());
        var bounds = new DynamicOreRequirements.NoiseBounds(-2, 2, -2, 2, -2, 2, -2, 2, -2, 2);
        this.filters = new ArrayList<>(n);
        this.groupCounts = new int[n];
        for (int i = 0; i < n; i++) {
            OreGroup g = groups.get(i);
            groupIdx.put(g, i);
            groupCounts[i] = g.count;
            filters.add(new EditableOreFilter(g.key, g.id, g.name, g.rep, ext.extractColor(g.rep, g.key), null, null, false, bounds));
        }

        int h = Math.max(16, data.maxY() - data.minY()), bands = Math.max(1, (h + ChunkOreSample.BAND_SIZE - 1) / ChunkOreSample.BAND_SIZE);
        int[] grid = new int[16 * h * 16], minY = new int[n], maxY = new int[n], surf = new int[256];
        Arrays.fill(grid, -1); Arrays.fill(minY, Integer.MAX_VALUE); Arrays.fill(maxY, Integer.MIN_VALUE); Arrays.fill(surf, data.maxSurfaceY());
        int[][] yBands = new int[n][bands];
        for (int p : data.packedBlocks()) {
            int ly = (p >>> 8) & 0xFFF, origIdx = (p >>> 20) & 0xFF;
            if (origIdx >= origN || ly >= h) continue;
            int gi = groupIdx.get(origGroup[origIdx]);
            grid[(ly * 16 + ((p >>> 4) & 0xF)) * 16 + (p & 0xF)] = gi;
            int wy = data.minY() + ly;
            minY[gi] = Math.min(minY[gi], wy); maxY[gi] = Math.max(maxY[gi], wy);
            yBands[gi][Mth.clamp(ly / ChunkOreSample.BAND_SIZE, 0, bands - 1)]++;
        }
        Map<String, ChunkOreSample.OreStats> stats = new LinkedHashMap<>();
        for (int i = 0; i < n; i++) {
            int pb = 0, pc = -1, cnt = groupCounts[i];
            for (int b = 0; b < bands; b++) if (yBands[i][b] > pc) { pc = yBands[i][b]; pb = b; }
            stats.put(filters.get(i).featurePath(), new ChunkOreSample.OreStats(
                    cnt, cnt, minY[i], maxY[i], pc > 0 ? data.minY() + pb * ChunkOreSample.BAND_SIZE + ChunkOreSample.BAND_SIZE / 2 : 0, yBands[i], true));
        }
        this.sample = new ChunkOreSample(new ChunkPos(data.chunkX(), data.chunkZ()), data.minY(), h, data.seaLevel(), new byte[0], grid, surf, 0, 0, 0, 0, 0, false, 1, stats);
    }

    private static ResourceLocation safeLoc(String id) {
        try { return RegistryCompat.getLocation(id); } catch (RuntimeException e) { return RegistryCompat.getLocation(RockAndStone.MOD_ID, "unknown_ore"); }
    }

    private static String groupedDisplayName(ResourceLocation id, Block block) {
        Block target = block;
        String path = id.getPath();
        if (path.startsWith("deepslate_")) {
            target = BuiltInRegistries.BLOCK.getOptional(RegistryCompat.getLocation(id.getNamespace(), path.substring("deepslate_".length()))).orElse(block);
        }
        String name = target.getName().getString();
        if (name.startsWith("Deepslate ")) name = name.substring("Deepslate ".length());
        if (name.endsWith(" Ore")) name = name.substring(0, name.length() - 4);
        return name;
    }

    @Override protected void init() { super.init(); leftPos = (width - BOOK_W) / 2; topPos = (height - BOOK_H) / 2; }
    private @Nullable PreviewScrollbar.Metrics sb() { return scrollbar.compute(leftPos + 285 - PreviewScrollbar.WIDTH, topPos + 63, topPos + 162, filters.size() * ROW_H, listScroll); }
    private boolean inList(double x, double y) { return x >= leftPos + 176 && x < leftPos + 285 && y >= topPos + 63 && y < topPos + 162; }
    private int hoveredRow(int mx, int my) {
        if (scrollbar.isDragging() || !inList(mx, my)) return -1;
        int rw = 109 - (sb() != null ? PreviewScrollbar.WIDTH + PreviewScrollbar.GAP : 0);
        if (mx >= leftPos + 176 + rw) return -1;
        int idx = (my - (topPos + 63) + listScroll) / ROW_H;
        return idx >= 0 && idx < filters.size() ? idx : -1;
    }

    @Override public void render(GuiGraphics g, int mx, int my, float pt) {
        //? if <1.21 {
        /*renderBackground(g);
        *///?}
        super.render(g, mx, my, pt);
        GuiCompat.blit(g, BOOK_TEX, leftPos, topPos, 0, 0, BOOK_W, BOOK_H, BOOK_W, BOOK_H);

        int lx0 = leftPos + 43, lx1 = leftPos + 156, rx = leftPos + 177, re = leftPos + 284, hov = hoveredRow(mx, my);
        String lt = Component.translatable("screen.rockandstone.core_sample_title").getString();
        GuiCompat.drawString(g, font, lt, (lx0 + lx1 - font.width(lt)) / 2, topPos + 35, INK, false);
        GuiCompat.fill(g, lx0, topPos + 45, lx1, topPos + 46, RULE);
        List<Component> tip = viewport.renderBookCutaway(g, font, theme, lx0, topPos + 49, 119, 138, mx, my, sample, filters, hov, data.sampleYield());

        String rt = Component.translatable("screen.rockandstone.sample_findings").getString();
        GuiCompat.drawString(g, font, rt, (rx + re - font.width(rt)) / 2, topPos + 35, INK, false);
        GuiCompat.fill(g, rx, topPos + 45, re, topPos + 46, RULE);
        String yt = Component.translatable("screen.rockandstone.sample_yield", data.sampleYield()).getString();
        GuiCompat.drawString(g, font, yt, rx, topPos + 50, SUB, false);
        if (mx >= rx && mx <= rx + font.width(yt) && my >= topPos + 49 && my <= topPos + 59) {
            tip = List.of(Component.translatable("tooltip.rockandstone.sample_yield").withStyle(ChatFormatting.GRAY));
        }

        listScroll = Mth.clamp(listScroll, 0, Math.max(0, filters.size() * ROW_H - 99));
        PreviewScrollbar.Metrics m = sb();
        int lx = leftPos + 176, ltY = topPos + 63, lbY = topPos + 162, rw = 109 - (m != null ? PreviewScrollbar.WIDTH + PreviewScrollbar.GAP : 0);
        GuiCompat.enableScissor(g, lx, ltY, lx + rw, lbY);
        if (filters.isEmpty()) GuiCompat.drawString(g, font, "No ores found", lx + 1, ltY + 4, MUTED, false);
        else for (int i = 0; i < filters.size(); i++) {
            int ry = ltY + i * ROW_H - listScroll;
            if (ry + ROW_H < ltY || ry > lbY) continue;
            EditableOreFilter f = filters.get(i);
            int tc = f.isVisible() ? INK : MUTED;
            ChunkViewportRenderer.drawOreRow(g, font, lx, ry, rw, ROW_H, 1, f.colorArgb(), f.isVisible(), i == hov,
                    0x226B5847, 0xAA2B221B, MUTED, f.displayName(), groupCounts[i], tc, tc, MUTED);
        }
        GuiCompat.disableScissor(g);
        scrollbar.render(g, theme, m, mx, my);

        GuiCompat.fill(g, rx, topPos + 165, re, topPos + 166, RULE);
        ChunkViewportRenderer.drawScrollingText(g, font, CoreSampleClient.formatId("biome", data.biomeId()).getString(), rx, topPos + 169, re - rx, INK);
        ChunkViewportRenderer.drawScrollingText(g, font, CoreSampleClient.formatLocation(data).getString(), rx, topPos + 179, re - rx, SUB);
        if (tip != null && !tip.isEmpty()) GuiCompat.renderComponentTooltip(g, font, tip, mx, my);
    }

    @Override protected boolean onMouseClick(MouseInput in, BooleanSupplier next) {
        if (in.button() == 0 && inList(in.x(), in.y())) {
            if (scrollbar.handleClick(in.x(), in.y(), sb(), s -> listScroll = s)) return true;
            int idx = hoveredRow((int) in.x(), (int) in.y());
            if (idx >= 0) { filters.get(idx).setVisible(!filters.get(idx).isVisible()); return true; }
        }
        return next.getAsBoolean();
    }
    @Override public boolean mouseReleased(double mx, double my, int b) { scrollbar.release(); return super.mouseReleased(mx, my, b); }
    @Override protected boolean onMouseDrag(MouseInput in, double dx, double dy, BooleanSupplier next) { return scrollbar.handleDrag(in.y(), sb(), s -> listScroll = s) || next.getAsBoolean(); }
    @Override protected boolean onMouseScroll(double x, double y, double sx, double sy, BooleanSupplier next) {
        if (!inList(x, y)) return next.getAsBoolean();
        listScroll = Mth.clamp(listScroll - (int) Math.round(sy * ROW_H * 2.0), 0, Math.max(0, filters.size() * ROW_H - 99));
        return true;
    }
    @Override protected boolean onKeyPress(KeyInput in, BooleanSupplier next) {
        if (in.key() == GLFW.GLFW_KEY_F) { onClose(); return true; }
        if (in.key() == GLFW.GLFW_KEY_E) {
            Minecraft mc = Minecraft.getInstance();
            if (parent instanceof AbstractContainerScreen<?> && mc.player != null) mc.player.closeContainer();
            mc.setScreen(null);
            return true;
        }
        return next.getAsBoolean();
    }
    @Override public void onClose() {
        Minecraft mc = Minecraft.getInstance();
        if (parent instanceof AbstractContainerScreen<?> cs) {
            mc.setScreen(mc.player != null && mc.player.containerMenu == cs.getMenu() ? parent : null);
        } else {
            mc.setScreen(parent);
        }
    }
    @Override public boolean isPauseScreen() { return false; }
}
