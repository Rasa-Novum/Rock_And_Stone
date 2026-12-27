package net.rasanovum.rockandstone.client.preview.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.rasanovum.rosetta.client.gui.CompatButton;
import net.rasanovum.rosetta.client.gui.GuiCompat;

public final class FlatButton extends CompatButton {
    private final boolean accent;

    public FlatButton(int x, int y, int width, int height, Component text, OnPress onPress) {
        this(x, y, width, height, text, onPress, false);
    }

    public FlatButton(int x, int y, int width, int height, Component text, OnPress onPress, boolean accent) {
        super(x, y, width, height, text, onPress);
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
            bg = 0xFF151821;
            border = 0xFF282E3D;
            textColor = 0xFF5F687A;
        } else if (accent) {
            bg = hovered ? 0xFF2E496E : 0xFF223654;
            border = hovered ? 0xFF7CA5E0 : 0xFF4A6D9E;
            textColor = hovered ? 0xFFFFFFFF : 0xFFE8F0FC;
        } else {
            bg = hovered ? 0xFF2B3548 : 0xFF1E2432;
            border = hovered ? 0xFF6B85B8 : 0xFF3A4459;
            textColor = hovered ? 0xFFFFFFFF : 0xFFD8E0EE;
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
