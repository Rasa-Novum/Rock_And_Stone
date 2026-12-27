package net.rasanovum.rockandstone.client.preview.ui;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.rasanovum.rockandstone.RockAndStoneConfig;
import net.rasanovum.rockandstone.client.preview.model.ChunkOreSample;
import net.rasanovum.rockandstone.client.preview.model.EditableOreFilter;
import net.rasanovum.rosetta.client.gui.GuiCompat;
import net.rasanovum.rosetta.util.ClientCompat;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

public final class ChunkViewportRenderer {
    public static final int INNER_PAD = 6;
    public static final int GAP = 6;

    private static final float DEFAULT_YAW = 38.0f;
    private static final float DEFAULT_PITCH = 22.0f;
    private static final float DEFAULT_ZOOM = 1.0f;

    private float yaw = DEFAULT_YAW;
    private float pitch = DEFAULT_PITCH;
    private float zoom = DEFAULT_ZOOM;
    private float panWorldY = 0.0f;
    private float lastScale = 4.0f;
    private float lastHalfSpanY = 80.0f;
    private final ClumpBillboardOreRenderer clumpRenderer = new ClumpBillboardOreRenderer();

    private final List<OreToggleHitbox> oreHitboxes = new ArrayList<>();
    private final List<GoldDrop> goldDrops = new ArrayList<>();
    private final Random goldRandom = new Random();
    private long lastGoldFrameNanos = 0L;
    private int hideAllX0, hideAllY0, hideAllX1, hideAllY1;
    private int showAllX0, showAllY0, showAllX1, showAllY1;
    private boolean hasPanelButtons = false;

    public void triggerGoldRain() {
        ItemStack[] goldItems = {
                new ItemStack(Items.RAW_GOLD),
                new ItemStack(Items.GOLD_INGOT),
                new ItemStack(Items.RAW_GOLD),
                new ItemStack(Items.GOLD_INGOT),
                new ItemStack(Items.GOLD_NUGGET)
        };
        for (int i = 0; i < 48; i++) {
            float relX = 0.04f + goldRandom.nextFloat() * 0.92f;
            float startY = -18.0f - goldRandom.nextFloat() * 240.0f;
            float vx = (goldRandom.nextFloat() - 0.5f) * 26.0f;
            float vy = 65.0f + goldRandom.nextFloat() * 75.0f;
            float angle = goldRandom.nextFloat() * 360.0f;
            float spin = (goldRandom.nextFloat() - 0.5f) * 260.0f;
            float scale = 0.75f + goldRandom.nextFloat() * 0.55f;
            ItemStack stack = goldItems[goldRandom.nextInt(goldItems.length)];
            goldDrops.add(new GoldDrop(relX, startY, vx, vy, angle, spin, scale, stack));
        }
        lastGoldFrameNanos = System.nanoTime();
    }

    public void resetCamera() {
        this.yaw = DEFAULT_YAW;
        this.pitch = DEFAULT_PITCH;
        this.zoom = DEFAULT_ZOOM;
        this.panWorldY = 0.0f;
    }

    public void onDrag(double dragX, double dragY) {
        float dir = RockAndStoneConfig.invertPreviewCamera ? -1.0f : 1.0f;
        yaw = (yaw - (float) dragX * 0.75f * dir) % 360.0f;
        pitch = Mth.clamp(pitch + (float) dragY * 0.55f * dir, -70.0f, 70.0f);
    }

    public void onPanY(double dragY) {
        float cosP = Math.max(0.25f, Mth.cos((float) Math.toRadians(pitch)));
        panWorldY = Mth.clamp(panWorldY + (float) (dragY / Math.max(0.25f, lastScale * 0.34f * cosP)), -lastHalfSpanY, lastHalfSpanY);
    }

    public void onScroll(double delta) {
        zoom = Mth.clamp(zoom + (float) delta * 0.12f, 0.55f, 2.5f);
    }

    public static int bottomBarHeight(int viewWidth) {
        return viewWidth >= 470 ? 26 : 46;
    }

    public boolean handleClick(double mouseX, double mouseY, List<EditableOreFilter> filters) {
        if (hasPanelButtons) {
            if (mouseX >= hideAllX0 && mouseX < hideAllX1 && mouseY >= hideAllY0 && mouseY < hideAllY1) {
                for (EditableOreFilter f : filters) {
                    f.setVisible(false);
                }
                return true;
            }
            if (mouseX >= showAllX0 && mouseX < showAllX1 && mouseY >= showAllY0 && mouseY < showAllY1) {
                for (EditableOreFilter f : filters) {
                    f.setVisible(true);
                }
                return true;
            }
        }
        for (OreToggleHitbox hit : oreHitboxes) {
            if (mouseX >= hit.x0 && mouseX < hit.x1 && mouseY >= hit.y0 && mouseY < hit.y1) {
                boolean anyVisible = false;
                for (int idx : hit.filterIndices) {
                    if (idx >= 0 && idx < filters.size() && filters.get(idx).isVisible()) {
                        anyVisible = true;
                        break;
                    }
                }
                boolean nextVisible = !anyVisible;
                for (int idx : hit.filterIndices) {
                    if (idx >= 0 && idx < filters.size()) {
                        filters.get(idx).setVisible(nextVisible);
                    }
                }
                return true;
            }
        }
        return false;
    }

    public boolean isOverLeftPanel(double mouseX, double mouseY, int viewX, int viewY, int viewW, int viewH) {
        int contentW = Math.max(40, viewW - INNER_PAD * 2);
        int totalsW = (contentW >= 240) ? Math.min(128, Math.max(100, contentW / 4)) : 0;
        if (totalsW <= 0) return false;
        int panelX = viewX + INNER_PAD;
        int panelY = viewY + INNER_PAD;
        int panelH = Math.max(40, viewH - bottomBarHeight(viewW) - INNER_PAD * 2);
        return mouseX >= panelX && mouseX < panelX + totalsW && mouseY >= panelY && mouseY < panelY + panelH;
    }

    public boolean isOverBottomBar(double mouseY, int viewY, int viewW, int viewH) {
        int barTop = viewY + viewH - bottomBarHeight(viewW);
        return mouseY >= barTop && mouseY < viewY + viewH;
    }

    public @Nullable List<Component> render(
            GuiGraphics graphics,
            Font font,
            OrePreviewTheme theme,
            int x, int y, int width, int height,
            int mouseX, int mouseY,
            @Nullable ChunkOreSample sample,
            List<EditableOreFilter> filters,
            int highlightedFilterIndex,
            boolean loading
    ) {
        GuiCompat.fill(graphics, x, y, x + width, y + height, theme.panelBackground);
        GuiCompat.renderOutline(graphics, x, y, width, height, theme.panelBorder);

        oreHitboxes.clear();
        hasPanelButtons = false;

        int barH = bottomBarHeight(width);
        int barY = y + height - barH;
        ChunkOreSample displaySample = (sample != null && !sample.syntheticClimate()) ? sample : null;

        int contentH = Math.max(40, height - barH - INNER_PAD * 2);
        int contentX = x + INNER_PAD;
        int contentY = y + INNER_PAD;
        int contentW = Math.max(40, width - INNER_PAD * 2);

        int totalsW = (contentW >= 240) ? Math.min(128, Math.max(100, contentW / 4)) : 0;
        int canvasX = contentX + (totalsW > 0 ? totalsW + GAP : 0);
        int canvasW = Math.max(80, contentW - (totalsW > 0 ? totalsW + GAP : 0));

        GuiCompat.enableScissor(graphics, x + 1, y + 1, x + width - 1, barY);

        if (totalsW > 0) {
            renderOreAmountsPanel(graphics, font, theme, contentX, contentY, totalsW, contentH, mouseX, mouseY, displaySample, filters, highlightedFilterIndex, loading);
        }

        List<Component> tooltip = renderCutaway3D(
                graphics, font, theme,
                canvasX, contentY, canvasW, contentH,
                mouseX, mouseY,
                displaySample, filters, highlightedFilterIndex,
                sample != null && sample.syntheticClimate() && !loading,
                false, -1
        );

        renderGoldRain(graphics, canvasX, contentY, canvasW, contentH);

        GuiCompat.disableScissor(graphics);

        List<Component> barTooltip = renderBottomBarFrame(graphics, font, theme, x, barY, width, barH, mouseX, mouseY, displaySample);
        return barTooltip != null ? barTooltip : tooltip;
    }

    public @Nullable List<Component> renderBookCutaway(GuiGraphics g, Font f, OrePreviewTheme t, int x, int y, int w, int h,
                                                       int mx, int my, ChunkOreSample s, List<EditableOreFilter> flt, int hi, int sampleYield) {
        GuiCompat.enableScissor(g, x, y, x + w, y + h);
        List<Component> tip = renderCutaway3D(g, f, t, x, y, w, h, mx, my, s, flt, hi, false, true, sampleYield);
        GuiCompat.disableScissor(g);
        return tip;
    }

    private @Nullable List<Component> renderBottomBarFrame(
            GuiGraphics graphics,
            Font font,
            OrePreviewTheme theme,
            int x, int barY, int width, int barH,
            int mouseX, int mouseY,
            @Nullable ChunkOreSample sample
    ) {
        GuiCompat.fill(graphics, x + 1, barY, x + width - 1, barY + barH - 1, theme.climateBarBackground);
        GuiCompat.hLine(graphics, x + 1, x + width - 2, barY, theme.climateBarBorder);

        if (sample == null) {
            return null;
        }

        String[] keys = {"T", "H", "E", "C", "PV"};
        String[] fullNames = {
                "Temperature",
                "Humidity (Vegetation)",
                "Erosion",
                "Continentalness",
                "Peaks & Valleys"
        };
        String[] descriptions = {
                "Cold / icy to hot / arid climate",
                "Dry deserts (low) to lush jungles (high)",
                "Jagged mountains (low) to flat plains (high)",
                "Oceans & coasts (low) to far inland (high)",
                "Deep valleys (low) to sharp peaks (high)"
        };
        double[] vals = {
                sample.temp(),
                sample.humid(),
                sample.erosion(),
                sample.continentalness(),
                sample.pv()
        };

        int textY = (barH >= 40) ? (barY + 28) : (barY + (barH - 8) / 2);
        int curX = x + INNER_PAD;
        List<Component> hoveredTip = null;

        for (int i = 0; i < keys.length; i++) {
            String segment = String.format(Locale.ROOT, "%s:%.2f", keys[i], vals[i]);
            int segW = font.width(segment);
            boolean hovered = mouseX >= curX - 1 && mouseX <= curX + segW + 1
                    && mouseY >= textY - 2 && mouseY <= textY + 10;
            int color = hovered ? theme.textPrimary : theme.textSecondary;
            GuiCompat.drawString(graphics, font, segment, curX, textY, color, false);
            if (hovered) {
                hoveredTip = List.of(
                        Component.literal(String.format(Locale.ROOT, "%s: %.3f", fullNames[i], vals[i]))
                                .withStyle(s -> s.withColor(theme.textHighlight & 0xFFFFFF)),
                        Component.literal(descriptions[i]).withStyle(s -> s.withColor(theme.textMuted & 0xFFFFFF))
                );
            }
            curX += segW + 6;
        }
        return hoveredTip;
    }

    private void renderOreAmountsPanel(
            GuiGraphics graphics,
            Font font,
            OrePreviewTheme theme,
            int x, int y, int width, int height,
            int mouseX, int mouseY,
            @Nullable ChunkOreSample sample,
            List<EditableOreFilter> filters,
            int highlightedFilterIndex,
            boolean loading
    ) {
        GuiCompat.fill(graphics, x, y, x + width, y + height, theme.subPanelBackground);
        GuiCompat.renderOutline(graphics, x, y, width, height, theme.subPanelBorder);
        GuiCompat.drawString(graphics, font, "Ore Amounts", x + INNER_PAD, y + 5, theme.textPrimary, false);
        GuiCompat.hLine(graphics, x + 4, x + width - 5, y + 17, theme.subPanelBorder);

        Map<String, OreTotalGroup> grouped = new LinkedHashMap<>();

        for (int i = 0; sample != null && i < filters.size(); i++) {
            EditableOreFilter f = filters.get(i);
            ChunkOreSample.OreStats st = sample.stats().get(f.featurePath());
            if (st == null || st.blockCount() <= 0) continue;

            String blockName = f.representativeBlock().getName().getString();
            if (blockName.endsWith(" Ore")) {
                blockName = blockName.substring(0, blockName.length() - 4);
            }
            OreTotalGroup group = grouped.get(blockName);
            if (group == null) {
                group = new OreTotalGroup(blockName, f.colorArgb());
                grouped.put(blockName, group);
            }
            group.count += st.blockCount();
            group.filterIndices.add(i);
            if (f.isVisible()) group.anyVisible = true;
            if (i == highlightedFilterIndex) group.highlighted = true;
        }

        List<OreTotalGroup> rows = new ArrayList<>(grouped.values());
        rows.sort(Comparator.comparingInt((OreTotalGroup g) -> g.count).reversed());

        int btnAreaH = 26;
        int curY = y + 21;
        int maxY = y + height - btnAreaH - 2;

        if (rows.isEmpty()) {
            if (!loading && sample != null) {
                GuiCompat.drawString(graphics, font, "No ores", x + INNER_PAD, curY + 2, theme.textMuted, false);
            }
        } else {
            for (OreTotalGroup row : rows) {
                int rowH = 14;
                if (curY + rowH > maxY) break;

                int rx0 = x + 3, rx1 = x + width - 3;
                boolean hovered = mouseX >= rx0 && mouseX < rx1 && mouseY >= curY && mouseY < curY + rowH;
                int tc = !row.anyVisible ? theme.textDisabled : (row.highlighted ? 0xFFFFFFFF : theme.textSecondary);
                drawOreRow(graphics, font, rx0, curY, rx1 - rx0, rowH, INNER_PAD - 3, row.colorArgb, row.anyVisible, hovered,
                        theme.subPanelHover, 0xAA000000, theme.buttonDisabledBorder, row.name, row.count, tc,
                        row.anyVisible ? theme.statusSpawns : theme.textDisabled, theme.textDisabled);
                oreHitboxes.add(new OreToggleHitbox(rx0, curY, rx1, curY + rowH, row.filterIndices));
                curY += rowH + 1;
            }
        }

        int btnY = y + height - btnAreaH + 5;
        int btnH = 16;
        GuiCompat.hLine(graphics, x + 4, x + width - 5, btnY - 4, theme.subPanelBorder);

        int halfW = (width - INNER_PAD * 2 - 4) / 2;
        hideAllX0 = x + INNER_PAD;
        hideAllY0 = btnY;
        hideAllX1 = hideAllX0 + halfW;
        hideAllY1 = btnY + btnH;

        showAllX0 = hideAllX1 + 4;
        showAllY0 = btnY;
        showAllX1 = x + width - INNER_PAD;
        showAllY1 = btnY + btnH;
        hasPanelButtons = true;

        drawMiniButton(graphics, font, theme, hideAllX0, hideAllY0, hideAllX1, hideAllY1, "Hide All", mouseX, mouseY);
        drawMiniButton(graphics, font, theme, showAllX0, showAllY0, showAllX1, showAllY1, "Show All", mouseX, mouseY);
    }

    private static void drawMiniButton(
            GuiGraphics graphics, Font font, OrePreviewTheme theme,
            int x0, int y0, int x1, int y1,
            String label, int mouseX, int mouseY
    ) {
        boolean hovered = mouseX >= x0 && mouseX < x1 && mouseY >= y0 && mouseY < y1;
        GuiCompat.fill(graphics, x0, y0, x1, y1, hovered ? theme.buttonHoverFill : theme.buttonFill);
        GuiCompat.renderOutline(graphics, x0, y0, x1 - x0, y1 - y0, hovered ? theme.buttonHoverBorder : theme.buttonBorder);
        int textX = x0 + ((x1 - x0) - font.width(label)) / 2;
        int textY = y0 + ((y1 - y0) - 8) / 2;
        GuiCompat.drawString(graphics, font, label, textX, textY, hovered ? 0xFFFFFFFF : theme.textSecondary, false);
    }

    private @Nullable List<Component> renderCutaway3D(
            GuiGraphics graphics,
            Font font,
            OrePreviewTheme theme,
            int x, int y, int width, int height,
            int mouseX, int mouseY,
            @Nullable ChunkOreSample sample,
            List<EditableOreFilter> filters,
            int highlightedFilterIndex,
            boolean biomeNotFound,
            boolean bookStyle,
            int bookYield
    ) {
        int seaLevel = sample != null ? sample.seaLevel() : 63;
        int viewMinY = sample != null ? sample.minY() : -64;
        int viewMaxY = 96;
        if (sample != null) {
            int maxSurface = seaLevel + 8;
            for (int lz = 0; lz < 16; lz++) {
                for (int lx = 0; lx < 16; lx++) {
                    maxSurface = Math.max(maxSurface, sample.surfaceHeightAt(lx, lz));
                }
            }
            viewMaxY = Math.min(sample.maxY(), Math.max(96, maxSurface + 4));
        }
        float spanY = Math.max(16.0f, viewMaxY - viewMinY);
        this.lastHalfSpanY = spanY * 0.5f;
        this.panWorldY = Mth.clamp(this.panWorldY, -lastHalfSpanY, lastHalfSpanY);
        float midY = (viewMinY + viewMaxY) * 0.5f + this.panWorldY;

        float radYaw = (float) Math.toRadians(yaw);
        float radPitch = (float) Math.toRadians(pitch);
        float cosY = Mth.cos(radYaw);
        float sinY = Mth.sin(radYaw);
        float cosP = Mth.cos(radPitch);
        float sinP = Mth.sin(radPitch);

        float ySquash = 0.34f;
        float worldSpanH = spanY * ySquash + 14.0f;
        float widthDivisor = bookStyle ? 34.0f : 26.0f;
        float heightPad = bookStyle ? 10.0f : 20.0f;
        float scale = Math.min(width / widthDivisor, (height - heightPad) / worldSpanH) * zoom;
        this.lastScale = scale;
        float cx = x + width * (bookStyle ? 0.34f : 0.5f);
        float cy = y + height * 0.52f;

        float camX = sinY * cosP;
        float camY = sinP;
        float camZ = cosY * cosP;

        boolean showPosX = camX >= 0.0f;
        boolean showPosY = camY >= 0.0f;
        boolean showPosZ = camZ >= 0.0f;

        Map<Long, Integer> backWireframe = new LinkedHashMap<>(1024);
        Map<Long, Integer> frontWireframe = new LinkedHashMap<>(1024);
        collectWireframePixels(backWireframe, theme, cx, cy, scale, ySquash, midY, viewMinY, viewMaxY, seaLevel,
                cosY, sinY, cosP, sinP, showPosX, showPosY, showPosZ, false);
        collectWireframePixels(frontWireframe, theme, cx, cy, scale, ySquash, midY, viewMinY, viewMaxY, seaLevel,
                cosY, sinY, cosP, sinP, showPosX, showPosY, showPosZ, true);
        backWireframe.keySet().removeAll(frontWireframe.keySet());

        flushWireframePixels(graphics, backWireframe);

        OreHover hovered = null;
        if (sample != null) {
            if (!bookStyle && RockAndStoneConfig.previewRenderStyle == RockAndStoneConfig.PreviewRenderStyle.VOXEL) {
                hovered = renderVoxels(graphics, sample, filters, highlightedFilterIndex, mouseX, mouseY,
                        cx, cy, scale, ySquash, midY, viewMinY, viewMaxY, cosY, sinY, cosP, sinP, showPosX, showPosY, showPosZ);
            } else {
                hovered = clumpRenderer.render(graphics, sample, filters, highlightedFilterIndex, mouseX, mouseY,
                        cx, cy, scale, ySquash, midY, viewMinY, viewMaxY, cosY, sinY, cosP, sinP);
            }
        }

        flushWireframePixels(graphics, frontWireframe);

        if (bookStyle) {
            drawYMarkerLabel(graphics, font, cx, cy, scale, ySquash, midY, viewMaxY, cosY, sinY, cosP, sinP, "Y " + viewMaxY, theme.markerMinY, true);
        }
        drawYMarkerLabel(graphics, font, cx, cy, scale, ySquash, midY, viewMinY, cosY, sinY, cosP, sinP, (bookStyle ? "Y " : "Y = ") + viewMinY, theme.markerMinY, bookStyle);
        if (0 > viewMinY && 0 < viewMaxY) {
            drawYMarkerLabel(graphics, font, cx, cy, scale, ySquash, midY, 0, cosY, sinY, cosP, sinP, bookStyle ? "Y 0" : "Y = 0", theme.markerY0, bookStyle);
        }
        if (seaLevel > viewMinY && seaLevel < viewMaxY) {
            drawYMarkerLabel(graphics, font, cx, cy, scale, ySquash, midY, seaLevel, cosY, sinY, cosP, sinP, (bookStyle ? "Sea " : "Sea = ") + seaLevel, theme.markerSea, bookStyle);
        }
        if (biomeNotFound) {
            GuiCompat.drawCenteredString(graphics, font, "Biome not found nearby (click Regenerate)", x + width / 2, y + height / 2 - 4, theme.textMuted);
        }

        if (hovered != null && sample != null) {
            EditableOreFilter f = filters.get(hovered.oreIndex);
            ChunkOreSample.OreStats st = sample.stats().get(f.featurePath());
            List<Component> tip = new ArrayList<>();
            int titleRgb = readableTooltipRgb(f.colorArgb());
            if (bookStyle) {
                tip.add(Component.literal(f.displayName()).withStyle(s -> s.withColor(titleRgb)));
                if (bookYield >= RockAndStoneConfig.coreSampleDetailYield && st != null) {
                    tip.add(Component.translatable("tooltip.rockandstone.core_sample.amount", st.blockCount()));
                    if (st.blockCount() > 0) {
                        tip.add(Component.translatable("tooltip.rockandstone.core_sample.y_range", st.minFoundY(), st.maxFoundY()));
                    }
                }
                return tip;
            }
            String yInfo = hovered.minY == hovered.maxY ? ("Y = " + hovered.minY) : ("Y = " + hovered.minY + ".." + hovered.maxY);
            String title = hovered.clumpCount != null
                    ? f.displayName() + " (" + hovered.clumpCount + (hovered.clumpCount == 1 ? " block, " : " blocks, ") + yInfo + ")"
                    : f.displayName() + " (" + yInfo + ")";
            tip.add(Component.literal(title).withStyle(s -> s.withColor(titleRgb)));
            if (st != null) {
                tip.add(Component.literal(String.format(Locale.ROOT, "This chunk: %d | Avg: %.1f/chk", st.blockCount(), st.averageCount())));
                if (st.blockCount() > 0) {
                    tip.add(Component.literal("Y Range: " + st.minFoundY() + ".." + st.maxFoundY() + " (Peak Y = " + st.peakY() + ")"));
                }
            }
            return tip;
        }
        return null;
    }

    private @Nullable OreHover renderVoxels(
            GuiGraphics graphics, ChunkOreSample sample, List<EditableOreFilter> filters,
            int highlightedFilterIndex, int mouseX, int mouseY,
            float cx, float cy, float scale, float ySquash, float midY, int viewMinY, int viewMaxY,
            float cosY, float sinY, float cosP, float sinP,
            boolean showPosX, boolean showPosY, boolean showPosZ
    ) {

        List<GridCube> cubes = new ArrayList<>(512);
        for (int ly = 0; ly < sample.height(); ly++) {
            int wy = sample.minY() + ly;
            if (wy < viewMinY || wy >= viewMaxY) continue;
            float ry = (wy + 0.5f - midY) * ySquash;

            for (int lz = 0; lz < 16; lz++) {
                float rz = (lz + 0.5f) - 8.0f;
                for (int lx = 0; lx < 16; lx++) {
                    int ore = sample.oreIndexAt(lx, wy, lz);
                    if (ore < 0 || ore >= filters.size() || !filters.get(ore).isVisible()) continue;

                    float rx = (lx + 0.5f) - 8.0f;
                    float z1 = rx * sinY + rz * cosY;
                    float depth = ry * sinP + z1 * cosP;
                    cubes.add(new GridCube(lx, wy, lz, depth, ore));
                }
            }
        }

        cubes.sort(Comparator.comparingDouble(GridCube::depth));

        VertexConsumer consumer = graphics.bufferSource().getBuffer(RenderType.gui());
        PoseStack.Pose pose = graphics.pose().last();

        GridCube hovered = null;
        float[] px = new float[8];
        float[] py = new float[8];

        for (GridCube c : cubes) {
            int baseColor = filters.get(c.oreIndex).colorArgb();
            if (highlightedFilterIndex >= 0 && c.oreIndex != highlightedFilterIndex) {
                baseColor = dimColor(baseColor, 0.25f);
            }

            float x0 = c.lx - 8.0f;
            float x1 = x0 + 1.0f;
            float y0 = (c.wy - midY) * ySquash;
            float y1 = (c.wy + 1.0f - midY) * ySquash;
            float z0 = c.lz - 8.0f;
            float z1 = z0 + 1.0f;

            projectCorner(px, py, 0, x0, y0, z0, cx, cy, scale, cosY, sinY, cosP, sinP);
            projectCorner(px, py, 1, x1, y0, z0, cx, cy, scale, cosY, sinY, cosP, sinP);
            projectCorner(px, py, 2, x1, y0, z1, cx, cy, scale, cosY, sinY, cosP, sinP);
            projectCorner(px, py, 3, x0, y0, z1, cx, cy, scale, cosY, sinY, cosP, sinP);
            projectCorner(px, py, 4, x0, y1, z0, cx, cy, scale, cosY, sinY, cosP, sinP);
            projectCorner(px, py, 5, x1, y1, z0, cx, cy, scale, cosY, sinY, cosP, sinP);
            projectCorner(px, py, 6, x1, y1, z1, cx, cy, scale, cosY, sinY, cosP, sinP);
            projectCorner(px, py, 7, x0, y1, z1, cx, cy, scale, cosY, sinY, cosP, sinP);

            if (showPosY) {
                if (!hasSameVisibleOre(sample, filters, c.lx, c.wy + 1, c.lz, c.oreIndex)) {
                    emitQuad(consumer, pose, px[4], py[4], px[5], py[5], px[6], py[6], px[7], py[7], brightenColor(baseColor, 1.12f));
                }
            } else {
                if (!hasSameVisibleOre(sample, filters, c.lx, c.wy - 1, c.lz, c.oreIndex)) {
                    emitQuad(consumer, pose, px[0], py[0], px[3], py[3], px[2], py[2], px[1], py[1], dimColor(baseColor, 0.55f));
                }
            }

            if (showPosX) {
                if (!hasSameVisibleOre(sample, filters, c.lx + 1, c.wy, c.lz, c.oreIndex)) {
                    emitQuad(consumer, pose, px[1], py[1], px[2], py[2], px[6], py[6], px[5], py[5], dimColor(baseColor, 0.82f));
                }
            } else {
                if (!hasSameVisibleOre(sample, filters, c.lx - 1, c.wy, c.lz, c.oreIndex)) {
                    emitQuad(consumer, pose, px[0], py[0], px[4], py[4], px[7], py[7], px[3], py[3], dimColor(baseColor, 0.82f));
                }
            }

            if (showPosZ) {
                if (!hasSameVisibleOre(sample, filters, c.lx, c.wy, c.lz + 1, c.oreIndex)) {
                    emitQuad(consumer, pose, px[3], py[3], px[7], py[7], px[6], py[6], px[2], py[2], dimColor(baseColor, 0.68f));
                }
            } else {
                if (!hasSameVisibleOre(sample, filters, c.lx, c.wy, c.lz - 1, c.oreIndex)) {
                    emitQuad(consumer, pose, px[0], py[0], px[1], py[1], px[5], py[5], px[4], py[4], dimColor(baseColor, 0.68f));
                }
            }

            float minSx = px[0], maxSx = px[0], minSy = py[0], maxSy = py[0];
            for (int k = 1; k < 8; k++) {
                if (px[k] < minSx) minSx = px[k];
                if (px[k] > maxSx) maxSx = px[k];
                if (py[k] < minSy) minSy = py[k];
                if (py[k] > maxSy) maxSy = py[k];
            }
            if (mouseX >= minSx && mouseX <= maxSx && mouseY >= minSy && mouseY <= maxSy) {
                hovered = c;
            }
        }

        GuiCompat.flush(graphics);
        return hovered == null ? null : new OreHover(hovered.oreIndex, null, hovered.wy, hovered.wy);
    }

    private void collectWireframePixels(
            Map<Long, Integer> pixels, OrePreviewTheme theme, float cx, float cy, float scale, float ySquash,
            float midY, int minY, int maxY, int seaLevel,
            float cosY, float sinY, float cosP, float sinP,
            boolean frontPosX, boolean frontPosY, boolean frontPosZ,
            boolean frontPass
    ) {
        float fx = frontPosX ? 8.0f : -8.0f;
        float fz = frontPosZ ? 8.0f : -8.0f;

        int boxColor = frontPass ? theme.wireframeFront : theme.wireframeBack;
        int y0Color = frontPass ? theme.wireframeY0Front : theme.wireframeY0Back;
        int seaColor = frontPass ? theme.wireframeSeaFront : theme.wireframeSeaBack;

        float[][] corners = {{-8, -8}, {8, -8}, {8, 8}, {-8, 8}};
        for (float[] c : corners) {
            boolean isFrontPillar = (c[0] == fx && c[1] == fz);
            if (isFrontPillar == frontPass) {
                int[] p0 = project(cx, cy, scale, ySquash, midY, c[0], minY, c[1], cosY, sinY, cosP, sinP);
                int[] p1 = project(cx, cy, scale, ySquash, midY, c[0], maxY, c[1], cosY, sinY, cosP, sinP);
                plotLine(pixels, p0[0], p0[1], p1[0], p1[1], boxColor);
            }
        }

        collectRingPixels(pixels, cx, cy, scale, ySquash, midY, minY, cosY, sinY, cosP, sinP, fx, fz, !frontPosY, frontPass, boxColor);
        collectRingPixels(pixels, cx, cy, scale, ySquash, midY, maxY, cosY, sinY, cosP, sinP, fx, fz, frontPosY, frontPass, boxColor);

        if (seaLevel > minY && seaLevel < maxY) {
            collectRingPixels(pixels, cx, cy, scale, ySquash, midY, seaLevel, cosY, sinY, cosP, sinP, fx, fz, false, frontPass, seaColor);
        }
        if (0 > minY && 0 < maxY) {
            collectRingPixels(pixels, cx, cy, scale, ySquash, midY, 0, cosY, sinY, cosP, sinP, fx, fz, false, frontPass, y0Color);
        }
    }

    private void collectRingPixels(
            Map<Long, Integer> pixels, float cx, float cy, float scale, float ySquash,
            float midY, int wy,
            float cosY, float sinY, float cosP, float sinP,
            float fx, float fz, boolean wholeCapIsFront, boolean frontPass, int color
    ) {
        float[][] corners = {{-8, -8}, {8, -8}, {8, 8}, {-8, 8}};
        for (int i = 0; i < 4; i++) {
            float[] a = corners[i];
            float[] b = corners[(i + 1) % 4];
            boolean onFrontFace = wholeCapIsFront
                    || (a[0] == b[0] && a[0] == fx)
                    || (a[1] == b[1] && a[1] == fz);
            if (onFrontFace == frontPass) {
                int[] p0 = project(cx, cy, scale, ySquash, midY, a[0], wy, a[1], cosY, sinY, cosP, sinP);
                int[] p1 = project(cx, cy, scale, ySquash, midY, b[0], wy, b[1], cosY, sinY, cosP, sinP);
                plotLine(pixels, p0[0], p0[1], p1[0], p1[1], color);
            }
        }
    }

    private static void plotLine(Map<Long, Integer> pixels, int x0, int y0, int x1, int y1, int color) {
        if (x0 > x1 || (x0 == x1 && y0 > y1)) {
            int tx = x0; x0 = x1; x1 = tx; int ty = y0; y0 = y1; y1 = ty;
        }
        int dx = Math.abs(x1 - x0), dy = Math.abs(y1 - y0), sx = x0 < x1 ? 1 : -1, sy = y0 < y1 ? 1 : -1, err = dx - dy;
        for (int x = x0, y = y0; ; ) {
            pixels.put((((long) x) << 32) | (y & 0xFFFFFFFFL), color);
            if (x == x1 && y == y1) break;
            int e2 = err << 1;
            if (e2 > -dy) { err -= dy; x += sx; }
            if (e2 < dx) { err += dx; y += sy; }
        }
    }

    private static void flushWireframePixels(GuiGraphics graphics, Map<Long, Integer> pixels) {
        for (Map.Entry<Long, Integer> entry : pixels.entrySet()) {
            long key = entry.getKey();
            int px = (int) (key >> 32);
            int py = (int) key;
            GuiCompat.fill(graphics, px, py, px + 1, py + 1, entry.getValue());
        }
    }

    private static boolean hasSameVisibleOre(ChunkOreSample sample, List<EditableOreFilter> filters, int lx, int wy, int lz, int oreIndex) {
        int neighbor = sample.oreIndexAt(lx, wy, lz);
        return neighbor == oreIndex && neighbor >= 0 && neighbor < filters.size() && filters.get(neighbor).isVisible();
    }

    private static void projectCorner(
            float[] outX, float[] outY, int idx,
            float rx, float ry, float rz,
            float cx, float cy, float scale,
            float cosY, float sinY, float cosP, float sinP
    ) {
        float x1 = rx * cosY - rz * sinY;
        float z1 = rx * sinY + rz * cosY;
        float y2 = ry * cosP - z1 * sinP;
        outX[idx] = cx + x1 * scale;
        outY[idx] = cy - y2 * scale;
    }

    private static void emitQuad(
            VertexConsumer consumer, PoseStack.Pose pose,
            float x0, float y0, float x1, float y1, float x2, float y2, float x3, float y3,
            int argb
    ) {
        int a = (argb >>> 24) & 0xFF, r = (argb >>> 16) & 0xFF, g = (argb >>> 8) & 0xFF, b = argb & 0xFF;
        float cross = (x1 - x0) * (y2 - y0) - (y1 - y0) * (x2 - x0);
        if (cross > 0) {
            ClientCompat.putVertex(pose, consumer, x0, y0, 0f, r, g, b, a);
            ClientCompat.putVertex(pose, consumer, x3, y3, 0f, r, g, b, a);
            ClientCompat.putVertex(pose, consumer, x2, y2, 0f, r, g, b, a);
            ClientCompat.putVertex(pose, consumer, x1, y1, 0f, r, g, b, a);
        } else {
            ClientCompat.putVertex(pose, consumer, x0, y0, 0f, r, g, b, a);
            ClientCompat.putVertex(pose, consumer, x1, y1, 0f, r, g, b, a);
            ClientCompat.putVertex(pose, consumer, x2, y2, 0f, r, g, b, a);
            ClientCompat.putVertex(pose, consumer, x3, y3, 0f, r, g, b, a);
        }
    }

    private void drawYMarkerLabel(
            GuiGraphics graphics, Font font, float cx, float cy, float scale, float ySquash,
            float midY, int wy, float cosY, float sinY, float cosP, float sinP,
            String text, int color, boolean tickLine
    ) {
        float[][] corners = {{-8, -8}, {8, -8}, {8, 8}, {-8, 8}};
        int bestX = Integer.MIN_VALUE;
        int bestY = 0;
        for (float[] c : corners) {
            int[] p = project(cx, cy, scale, ySquash, midY, c[0], wy, c[1], cosY, sinY, cosP, sinP);
            if (p[0] > bestX) {
                bestX = p[0];
                bestY = p[1];
            }
        }
        if (tickLine) {
            GuiCompat.fill(graphics, bestX + 3, bestY, bestX + 8, bestY + 1, color);
            GuiCompat.drawString(graphics, font, text, bestX + 10, bestY - 4, color, false);
        } else {
            GuiCompat.drawString(graphics, font, text, bestX + 4, bestY - 4, color, false);
        }
    }

    private static int[] project(
            float cx, float cy, float scale, float ySquash, float midY,
            float rx, float wy, float rz,
            float cosY, float sinY, float cosP, float sinP
    ) {
        float ry = (wy - midY) * ySquash;
        float x1 = rx * cosY - rz * sinY;
        float z1 = rx * sinY + rz * cosY;
        float y2 = ry * cosP - z1 * sinP;
        return new int[]{Math.round(cx + x1 * scale), Math.round(cy - y2 * scale)};
    }

    static void drawOreRow(GuiGraphics g, Font f, int x, int y, int w, int h, int pad, int color, boolean vis, boolean hov,
                           int hovBg, int border, int dimBorder, String name, int count, int textCol, int countCol, int strikeCol) {
        if (hov) GuiCompat.fill(g, x, y, x + w, y + h, hovBg);
        int ty = y + (h - 8) / 2;
        GuiCompat.fill(g, x + pad, ty, x + pad + 7, ty + 7, vis ? color : dimColor(color, 0.35f));
        GuiCompat.renderOutline(g, x + pad, ty, 7, 7, vis ? border : dimBorder);
        String cs = String.valueOf(count);
        int cw = f.width(cs), nx = x + pad + 11, mw = Math.max(20, w - pad * 2 - cw - 15);
        drawScrollingText(g, f, name, nx, ty, mw, textCol);
        GuiCompat.drawString(g, f, cs, x + w - cw - pad - 1, ty, countCol, false);
        if (!vis) GuiCompat.hLine(g, nx, nx + Math.min(f.width(name), mw), ty + 4, strikeCol);
    }

    static void drawScrollingText(GuiGraphics g, Font f, String text, int x, int y, int maxW, int color) {
        int w = f.width(text);
        if (w <= maxW || maxW <= 0) { GuiCompat.drawString(g, f, text, x, y, color, false); return; }
        int ov = w - maxW;
        double mv = Math.max(0.8, ov / 22.0), half = 1.0 + mv, ph = (Util.getMillis() / 1000.0) % (half * 2.0);
        double t = ph < 1.0 ? 0.0 : ph < half ? 0.5 - 0.5 * Math.cos(Math.PI * (ph - 1.0) / mv)
                : ph < half + 1.0 ? 1.0 : 0.5 + 0.5 * Math.cos(Math.PI * (ph - half - 1.0) / mv);
        GuiCompat.enableScissor(g, x, y - 1, x + maxW, y + 10);
        GuiCompat.drawString(g, f, text, x - (int) Math.round(ov * t), y, color, false);
        GuiCompat.disableScissor(g);
    }

    static int dimColor(int argb, float factor) {
        int a = (argb >>> 24) & 0xFF;
        int r = Math.round(((argb >>> 16) & 0xFF) * factor);
        int g = Math.round(((argb >>> 8) & 0xFF) * factor);
        int b = Math.round((argb & 0xFF) * factor);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    static int brightenColor(int argb, float factor) {
        int a = (argb >>> 24) & 0xFF;
        int r = Math.min(255, Math.round(((argb >>> 16) & 0xFF) * factor));
        int g = Math.min(255, Math.round(((argb >>> 8) & 0xFF) * factor));
        int b = Math.min(255, Math.round((argb & 0xFF) * factor));
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    private static int readableTooltipRgb(int argb) {
        double r = (argb >>> 16) & 0xFF, g = (argb >>> 8) & 0xFF, b = argb & 0xFF;
        double luma = 0.299 * r + 0.587 * g + 0.114 * b;
        if (luma >= 155.0) return argb & 0xFFFFFF;
        double max = Math.max(r, Math.max(g, b));
        if (max > 1.0 && luma > 1.0) {
            double s = Math.min(255.0 / max, 155.0 / luma);
            r *= s; g *= s; b *= s;
            luma = 0.299 * r + 0.587 * g + 0.114 * b;
        }
        if (luma < 155.0) {
            double t = (155.0 - luma) / Math.max(1.0, 240.0 - luma);
            r += (240.0 - r) * t; g += (240.0 - g) * t; b += (240.0 - b) * t;
        }
        return (Mth.clamp((int) Math.round(r), 0, 255) << 16) | (Mth.clamp((int) Math.round(g), 0, 255) << 8) | Mth.clamp((int) Math.round(b), 0, 255);
    }

    private void renderGoldRain(GuiGraphics graphics, int x, int y, int width, int height) {
        if (goldDrops.isEmpty()) {
            return;
        }
        long now = System.nanoTime();
        float dt = lastGoldFrameNanos == 0L ? 0.016f : Math.min(0.05f, (now - lastGoldFrameNanos) / 1_000_000_000.0f);
        lastGoldFrameNanos = now;

        Iterator<GoldDrop> it = goldDrops.iterator();
        while (it.hasNext()) {
            GoldDrop drop = it.next();
            drop.vy += 210.0f * dt;
            drop.y += drop.vy * dt;
            drop.relX += (drop.vx * dt) / Math.max(1.0f, width);
            drop.angle = (drop.angle + drop.spin * dt) % 360.0f;

            if (drop.y > height + 24.0f) {
                it.remove();
                continue;
            }
            if (drop.y < -24.0f) {
                continue;
            }

            float drawX = x + drop.relX * width;
            float drawY = y + drop.y;
            GuiCompat.pushPose(graphics);
            GuiCompat.translate(graphics, drawX, drawY);
            GuiCompat.rotateDegrees(graphics, drop.angle);
            GuiCompat.scale(graphics, drop.scale, drop.scale);
            graphics.renderItem(drop.stack, -8, -8);
            GuiCompat.popPose(graphics);
        }
    }

    record OreHover(int oreIndex, @Nullable Integer clumpCount, int minY, int maxY) {}
    private record GridCube(int lx, int wy, int lz, float depth, int oreIndex) {}

    private static final class GoldDrop {
        float relX;
        float y;
        float vx;
        float vy;
        float angle;
        final float spin;
        final float scale;
        final ItemStack stack;

        GoldDrop(float relX, float y, float vx, float vy, float angle, float spin, float scale, ItemStack stack) {
            this.relX = relX;
            this.y = y;
            this.vx = vx;
            this.vy = vy;
            this.angle = angle;
            this.spin = spin;
            this.scale = scale;
            this.stack = stack;
        }
    }

    private record OreToggleHitbox(int x0, int y0, int x1, int y1, List<Integer> filterIndices) {}

    private static final class OreTotalGroup {
        final String name;
        final int colorArgb;
        final List<Integer> filterIndices = new ArrayList<>();
        int count = 0;
        boolean anyVisible = false;
        boolean highlighted = false;

        OreTotalGroup(String name, int colorArgb) {
            this.name = name;
            this.colorArgb = colorArgb;
        }
    }
}
