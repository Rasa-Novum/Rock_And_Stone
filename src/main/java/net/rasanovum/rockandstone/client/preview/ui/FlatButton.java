package net.rasanovum.rockandstone.client.preview.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.rasanovum.rosetta.client.gui.CompatButton;
import net.rasanovum.rosetta.client.gui.GuiCompat;

public final class FlatButton extends CompatButton {
    private final OrePreviewTheme theme;
    private final boolean accent;

    public FlatButton(int x, int y, int width, int height, Component text, OnPress onPress, OrePreviewTheme theme) {
        this(x, y, width, height, text, onPress, theme, false);
    }

    public FlatButton(int x, int y, int width, int height, Component text, OnPress onPress, OrePreviewTheme theme, boolean accent) {
        super(x, y, width, height, text, onPress);
        this.theme = theme;
        this.accent = accent;
    }

    @Override
    protected void drawWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        int x = getX();
        int y = getY();
        int w = getWidth();
        int h = getHeight();
        boolean hovered = this.active && this.isHoveredOrFocused();

        int bg;
        int border;
        int textColor;
        if (!this.active) {
            bg = theme.buttonDisabledFill;
            border = theme.buttonDisabledBorder;
            textColor = theme.textDisabled;
        } else if (accent) {
            bg = hovered ? theme.accentHoverFill : theme.accentFill;
            border = hovered ? theme.accentHoverBorder : theme.accentBorder;
            textColor = hovered ? 0xFFFFFFFF : theme.textPrimary;
        } else {
            bg = hovered ? theme.buttonHoverFill : theme.buttonFill;
            border = hovered ? theme.buttonHoverBorder : theme.buttonBorder;
            textColor = hovered ? 0xFFFFFFFF : theme.textSecondary;
        }

        GuiCompat.fill(graphics, x, y, x + w, y + h, bg);
        GuiCompat.renderOutline(graphics, x, y, w, h, border);

        Font font = Minecraft.getInstance().font;
        String label = getMessage().getString();
        int maxTextW = Math.max(8, w - 6);
        if (font.width(label) > maxTextW) {
            label = font.plainSubstrByWidth(label, maxTextW - 5) + "..";
        }
        int textX = x + (w - font.width(label)) / 2;
        int textY = y + (h - 8) / 2;
        GuiCompat.drawString(graphics, font, label, textX, textY, textColor, false);
    }
}
