package net.rasanovum.rockandstone.client.preview.ui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.rasanovum.rosetta.client.gui.GuiCompat;
import org.jetbrains.annotations.Nullable;

import java.util.function.IntConsumer;

public final class PreviewScrollbar {
    public static final int WIDTH = 6;
    public static final int GAP = 3;

    private final int minThumb;
    private boolean dragging;
    private int dragOffset;

    public PreviewScrollbar(int minThumb) { this.minThumb = minThumb; }
    public boolean isDragging() { return dragging; }
    public void release() { dragging = false; }

    public @Nullable Metrics compute(int x, int top, int bottom, int totalH, int scroll) {
        int visH = Math.max(1, bottom - top);
        if (totalH <= visH) return null;
        int max = totalH - visH;
        int thumbH = Math.max(minThumb, (visH * visH) / totalH);
        int thumbY = top + (Math.max(1, visH - thumbH) * Mth.clamp(scroll, 0, max)) / max;
        return new Metrics(x, top, bottom, thumbY, thumbH, max);
    }

    public void render(GuiGraphics g, OrePreviewTheme theme, @Nullable Metrics m, int mx, int my) {
        if (m == null) return;
        GuiCompat.fill(g, m.x, m.top, m.x + WIDTH, m.bottom, theme.scrollbarTrack);
        boolean hot = dragging || (mx >= m.x - 1 && mx <= m.x + WIDTH + 1 && my >= m.thumbY && my < m.thumbY + m.thumbH);
        GuiCompat.fill(g, m.x, m.thumbY, m.x + WIDTH, m.thumbY + m.thumbH, hot ? ChunkViewportRenderer.brightenColor(theme.scrollbarThumb, 1.3f) : theme.scrollbarThumb);
    }

    public boolean handleClick(double mx, double my, @Nullable Metrics m, IntConsumer setScroll) {
        if (m == null || mx < m.x - 2 || mx > m.x + WIDTH + 2 || my < m.top || my >= m.bottom) return false;
        dragging = true;
        if (my >= m.thumbY && my < m.thumbY + m.thumbH) {
            dragOffset = (int) my - m.thumbY;
        } else {
            dragOffset = m.thumbH / 2;
            apply(my, m, setScroll);
        }
        return true;
    }

    public boolean handleDrag(double my, @Nullable Metrics m, IntConsumer setScroll) {
        if (!dragging) return false;
        if (m != null) apply(my, m, setScroll);
        return true;
    }

    private void apply(double my, Metrics m, IntConsumer setScroll) {
        double rel = Mth.clamp((my - dragOffset - m.top) / Math.max(1, (m.bottom - m.top) - m.thumbH), 0.0, 1.0);
        setScroll.accept(Mth.clamp((int) Math.round(rel * m.maxScroll), 0, m.maxScroll));
    }

    public record Metrics(int x, int top, int bottom, int thumbY, int thumbH, int maxScroll) {}
}
