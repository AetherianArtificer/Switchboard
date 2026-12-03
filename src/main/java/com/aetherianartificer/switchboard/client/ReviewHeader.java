package com.aetherianartificer.switchboard.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;

/** A mod's heading on the Review step: its name, how many of its settings changed, and a rule. Clicking it goes to the mod. */
final class ReviewHeader extends AbstractWidget {
    private final Component count;
    private final Runnable onClick;

    ReviewHeader(int width, Component name, Component count, Runnable onClick) {
        super(0, 0, width, 20, name);
        this.count = count;
        this.onClick = onClick;
    }

    @Override
    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        Font font = Minecraft.getInstance().font;
        boolean hot = isHoveredOrFocused();
        int y = getY() + 8;
        g.drawString(font, getMessage(), getX() + 2, y, hot ? 0xFFFF80 : 0xFFFFFF, true);
        g.drawString(font, count, getX() + width - 2 - font.width(count), y, 0xA0A0A0, false);
        g.fill(getX(), getY() + height - 2, getX() + width, getY() + height - 1, hot ? 0x80FFFFFF : 0x40FFFFFF);
    }

    @Override
    public void onClick(double mouseX, double mouseY) {
        onClick.run();
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        output.add(NarratedElementType.TITLE, Component.empty().append(getMessage()).append(", ").append(count));
    }
}
