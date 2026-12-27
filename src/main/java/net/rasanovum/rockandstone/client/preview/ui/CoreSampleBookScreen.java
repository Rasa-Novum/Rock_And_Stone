package net.rasanovum.rockandstone.client.preview.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.*;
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
import net.rasanovum.rockandstone.util.DynamicOreRequirements;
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
    private final ChunkOreSample sample;
    private int leftPos, topPos, listScroll;

    public CoreSampleBookScreen(@Nullable Screen parent, CoreSampleData data) {
        super(Component.translatable("screen.rockandstone.core_sample_title"));
        this.parent = parent;
        this.data = data;
        OreColorExtractor ext = new OreColorExtractor(Minecraft.getInstance().getResourceManager());
        var bounds = new DynamicOreRequirements.NoiseBounds(-2, 2, -2, 2, -2, 2, -2, 2, -2, 2);
        this.filters = new ArrayList<>(data.ores().size());
        for (CoreSampleData.OreEntry e : data.ores()) {
            Block b = e.resolveBlock();
            ResourceLocation id;
            try { id = RegistryCompat.getLocation(e.blockId()); } catch (RuntimeException ex) { id = RegistryCompat.getLocation(RockAndStone.MOD_ID, "unknown_ore"); }
            filters.add(new EditableOreFilter(e.blockId(), id, e.displayName(), b, ext.extractColor(b, e.blockId()), null, null, false, bounds));
        }
        int h = Math.max(16, data.maxY() - data.minY()), n = filters.size(), bands = Math.max(1, (h + ChunkOreSample.BAND_SIZE - 1) / ChunkOreSample.BAND_SIZE);
        int[] grid = new int[16 * h * 16], minY = new int[n], maxY = new int[n], surf = new int[256];
        Arrays.fill(grid, -1); Arrays.fill(minY, Integer.MAX_VALUE); Arrays.fill(maxY, Integer.MIN_VALUE); Arrays.fill(surf, data.maxSurfaceY());
        int[][] yBands = new int[n][bands];
        for (int p : data.packedBlocks()) {
            int ly = (p >>> 8) & 0xFFF, oi = (p >>> 20) & 0xFF;
            if (oi >= n || ly >= h) continue;
            grid[(ly * 16 + ((p >>> 4) & 0xF)) * 16 + (p & 0xF)] = oi;
            int wy = data.minY() + ly;
            minY[oi] = Math.min(minY[oi], wy); maxY[oi] = Math.max(maxY[oi], wy);
            yBands[oi][Mth.clamp(ly / ChunkOreSample.BAND_SIZE, 0, bands - 1)]++;
        }
        Map<String, ChunkOreSample.OreStats> stats = new LinkedHashMap<>();
        for (int i = 0; i < n; i++) {
            int pb = 0, pc = -1, cnt = data.ores().get(i).count();
            for (int b = 0; b < bands; b++) if (yBands[i][b] > pc) { pc = yBands[i][b]; pb = b; }
            stats.put(filters.get(i).featurePath(), new ChunkOreSample.OreStats(
                    cnt, cnt, minY[i], maxY[i], pc > 0 ? data.minY() + pb * ChunkOreSample.BAND_SIZE + ChunkOreSample.BAND_SIZE / 2 : 0, yBands[i], true));
        }
        this.sample = new ChunkOreSample(new ChunkPos(data.chunkX(), data.chunkZ()), data.minY(), h, data.seaLevel(), new byte[0], grid, surf, 0, 0, 0, 0, 0, false, 1, stats);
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

        String lt = Component.translatable("screen.rockandstone.core_sample_title").getString();
        int lcx = leftPos + 102, ltw = font.width(lt), rx = leftPos + 177, re = leftPos + 284, hov = hoveredRow(mx, my);
        GuiCompat.drawString(g, font, lt, lcx - ltw / 2, topPos + 35, INK, false);
        GuiCompat.fill(g, lcx - ltw / 2 - 2, topPos + 45, lcx + ltw / 2 + 2, topPos + 46, RULE);
        List<Component> tip = viewport.renderBookCutaway(g, font, theme, leftPos + 43, topPos + 49, 119, 138, mx, my, sample, filters, hov);

        GuiCompat.drawString(g, font, Component.translatable("screen.rockandstone.sample_findings").getString(), rx, topPos + 35, INK, false);
        GuiCompat.fill(g, rx, topPos + 45, re, topPos + 46, RULE);
        GuiCompat.drawString(g, font, Component.translatable("screen.rockandstone.ore_abundance").getString(), rx, topPos + 50, SUB, false);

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
                    0x226B5847, 0xAA2B221B, MUTED, f.displayName(), data.ores().get(i).count(), tc, tc, MUTED);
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
        if (in.key() == GLFW.GLFW_KEY_E) { Minecraft.getInstance().setScreen(null); return true; }
        return next.getAsBoolean();
    }
    @Override public void onClose() {
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(parent instanceof InventoryScreen && mc.player != null ? new InventoryScreen(mc.player) : parent instanceof AbstractContainerScreen<?> ? null : parent);
    }
    @Override public boolean isPauseScreen() { return false; }
}
