package net.rasanovum.rockandstone.client.preview.ui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.rasanovum.rockandstone.client.preview.model.ChunkOreSample;
import net.rasanovum.rockandstone.client.preview.model.EditableOreFilter;
import net.rasanovum.rosetta.client.gui.GuiCompat;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Renders 26-connected ore clumps as size- and shape-adaptive pixel-aligned billboards.
 */
final class ClumpBillboardOreRenderer {
    private @Nullable ChunkOreSample lastSample;
    private List<OreClump> cachedClumps = List.of();

    @Nullable ChunkViewportRenderer.OreHover render(
            GuiGraphics graphics, ChunkOreSample sample, List<EditableOreFilter> filters,
            int highlightedFilterIndex, int mouseX, int mouseY,
            float cx, float cy, float scale, float ySquash, float focusY, int viewMinY, int viewMaxY,
            float cosY, float sinY, float cosP, float sinP
    ) {
        List<OreClump> clumps = getOrBuildClumps(sample);
        List<ProjectedClump> list = new ArrayList<>(clumps.size());
        for (OreClump c : clumps) {
            if (c.ore < 0 || c.ore >= filters.size() || !filters.get(c.ore).isVisible()) continue;
            if (c.maxY < viewMinY || c.minY >= viewMaxY) continue;
            float ry = (c.cy - focusY) * ySquash;
            float x1 = c.cx * cosY - c.cz * sinY;
            float z1 = c.cx * sinY + c.cz * cosY;
            float y2 = ry * cosP - z1 * sinP;
            list.add(new ProjectedClump(c, Math.round(cx + x1 * scale), Math.round(cy - y2 * scale), ry * sinP + z1 * cosP));
        }
        list.sort(Comparator.comparingDouble(ProjectedClump::depth));

        ProjectedClump hovered = null;
        for (ProjectedClump pc : list) {
            OreClump c = pc.clump;
            int base = filters.get(c.ore).colorArgb();
            if (highlightedFilterIndex >= 0 && c.ore != highlightedFilterIndex) base = ChunkViewportRenderer.dimColor(base, 0.25f);
            float shade = Mth.clamp(0.95f + (pc.depth / 32.0f) * 0.14f, 0.80f, 1.10f);
            int color = shade >= 1.0f ? ChunkViewportRenderer.brightenColor(base, shade) : ChunkViewportRenderer.dimColor(base, shade);

            float baseSize = scale * (0.46f + 0.44f * (float) Math.cbrt(c.count));
            float aspect = c.count <= 1 ? 1.0f
                    : Mth.clamp((float) Math.hypot(c.spanX * cosY, c.spanZ * sinY) / Math.max(0.6f, c.spanY * 0.78f), 0.50f, 2.0f);
            float sq = (float) Math.sqrt(aspect);
            int bw = Mth.clamp(Math.round(baseSize * sq), 3, 24);
            int bh = Mth.clamp(Math.round(baseSize / sq), 3, 24);
            int x0 = pc.sx - bw / 2, y0 = pc.sy - bh / 2, x1 = x0 + bw, y1 = y0 + bh;

            if (bw >= 4 && bh >= 4) {
                GuiCompat.fill(graphics, x0, y0, x1, y1, ChunkViewportRenderer.dimColor(color, 0.48f));
                GuiCompat.fill(graphics, x0 + 1, y0 + 1, x1 - 1, y1 - 1, color);
                GuiCompat.fill(graphics, x0 + 1, y0 + 1, x0 + (bw >= 7 ? 3 : 2), y0 + 2, ChunkViewportRenderer.brightenColor(color, 1.24f));
            } else {
                GuiCompat.fill(graphics, x0, y0, x1, y1, ChunkViewportRenderer.dimColor(color, 0.62f));
                GuiCompat.fill(graphics, x0, y0, Math.max(x0 + 1, x1 - 1), Math.max(y0 + 1, y1 - 1), color);
                GuiCompat.fill(graphics, x0, y0, x0 + 1, y0 + 1, ChunkViewportRenderer.brightenColor(color, 1.16f));
            }
            if (mouseX >= x0 && mouseX < x1 && mouseY >= y0 && mouseY < y1) hovered = pc;
        }
        return hovered == null ? null : new ChunkViewportRenderer.OreHover(hovered.clump.ore, hovered.clump.count, hovered.clump.minY, hovered.clump.maxY);
    }

    private List<OreClump> getOrBuildClumps(ChunkOreSample sample) {
        if (sample == lastSample) return cachedClumps;
        int h = sample.height(), minY = sample.minY();
        boolean[] visited = new boolean[16 * h * 16];
        ArrayDeque<Integer> q = new ArrayDeque<>(32);
        List<OreClump> clumps = new ArrayList<>(64);

        for (int ly = 0; ly < h; ly++) {
            for (int lz = 0; lz < 16; lz++) {
                for (int lx = 0; lx < 16; lx++) {
                    int idx = (ly << 8) | (lz << 4) | lx;
                    int ore = visited[idx] ? -1 : sample.oreIndexAt(lx, minY + ly, lz);
                    if (ore < 0) continue;
                    visited[idx] = true;
                    q.add(idx);
                    int count = 0, minX = lx, maxX = lx, cMinY = minY + ly, cMaxY = minY + ly, minZ = lz, maxZ = lz;
                    double sx = 0, sy = 0, sz = 0;
                    while (!q.isEmpty()) {
                        int cur = q.poll(), cxL = cur & 15, czL = (cur >> 4) & 15, cyL = cur >> 8, wy = minY + cyL;
                        count++; sx += cxL + 0.5; sy += wy + 0.5; sz += czL + 0.5;
                        minX = Math.min(minX, cxL); maxX = Math.max(maxX, cxL);
                        cMinY = Math.min(cMinY, wy); cMaxY = Math.max(cMaxY, wy);
                        minZ = Math.min(minZ, czL); maxZ = Math.max(maxZ, czL);
                        for (int dy = -1; dy <= 1; dy++) {
                            int ny = cyL + dy;
                            if (ny < 0 || ny >= h) continue;
                            for (int dz = -1; dz <= 1; dz++) {
                                int nz = czL + dz;
                                if (nz < 0 || nz >= 16) continue;
                                for (int dx = -1; dx <= 1; dx++) {
                                    int nx = cxL + dx;
                                    if ((dx | dy | dz) == 0 || nx < 0 || nx >= 16) continue;
                                    int nIdx = (ny << 8) | (nz << 4) | nx;
                                    if (!visited[nIdx] && sample.oreIndexAt(nx, minY + ny, nz) == ore) {
                                        visited[nIdx] = true;
                                        q.add(nIdx);
                                    }
                                }
                            }
                        }
                    }
                    clumps.add(new OreClump(ore, count, (float) (sx / count) - 8f, (float) (sy / count), (float) (sz / count) - 8f,
                            maxX - minX + 1, cMaxY - cMinY + 1, maxZ - minZ + 1, cMinY, cMaxY));
                }
            }
        }
        lastSample = sample;
        cachedClumps = clumps;
        return clumps;
    }

    private record OreClump(int ore, int count, float cx, float cy, float cz, int spanX, int spanY, int spanZ, int minY, int maxY) {}
    private record ProjectedClump(OreClump clump, int sx, int sy, float depth) {}
}
