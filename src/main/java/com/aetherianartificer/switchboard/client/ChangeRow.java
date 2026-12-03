package com.aetherianartificer.switchboard.client;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;

/**
 * A Review line: the setting on the left (with a gray "shared" tag when several mods use it), and on the
 * right the old value in gray, an arrow, and the new value in its own color. Clicking it opens the exact
 * page where the setting lives.
 */
final class ChangeRow extends AbstractWidget {
    private final Component tag;
    private final Component from;
    private final Component to;
    private final Runnable onClick;

    ChangeRow(int width, Component label, boolean shared, Component from, Component to, Runnable onClick) {
        super(0, 0, width, 20, label);
        this.tag = shared ? Component.translatable("switchboard.review.shared").withStyle(ChatFormatting.DARK_GRAY) : null;
        this.from = Component.literal(from.getString()).withStyle(ChatFormatting.GRAY);
        this.to = to;
        this.onClick = onClick;
    }

    @Override
    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        Font font = Minecraft.getInstance().font;
        if (isHoveredOrFocused()) g.fill(getX() - 2, getY(), getX() + width + 2, getY() + height, 0x20FFFFFF);
        int y = getY() + 6;
        Component change = Component.empty().append(from).append(Component.literal("  →  ").withStyle(ChatFormatting.DARK_GRAY)).append(to);
        int changeW = font.width(change);
        int right = getX() + width - 4;
        g.drawString(font, change, right - changeW, y, 0xFFFFFF, false);

        int room = width - changeW - 16;
        String name = font.plainSubstrByWidth(getMessage().getString(), Math.max(20, room));
        int x = getX() + 4;
        g.drawString(font, name, x, y, isHoveredOrFocused() ? 0xFFFF80 : 0xFFFFFF, false);
        if (tag != null && font.width(name) + font.width(tag) + 6 <= room) {
            g.drawString(font, tag, x + font.width(name) + 6, y, 0x606060, false);
        }
    }

    @Override
    public void onClick(double mouseX, double mouseY) {
        onClick.run();
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        output.add(NarratedElementType.TITLE, Component.empty().append(getMessage()).append(": ").append(from).append(" > ").append(to));
    }
}
