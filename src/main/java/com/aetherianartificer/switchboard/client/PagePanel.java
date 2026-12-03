package com.aetherianartificer.switchboard.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.components.events.AbstractContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.ArrayList;
import java.util.List;

/**
 * A tab's content laid out the way Townstead's Switchboard tabs are: full-width buttons, each with its gray
 * hint centered under it, dials two to a row, lines of text, all in one centered column that scrolls when
 * it outgrows the space between the tab bar and the footer.
 */
final class PagePanel extends AbstractContainerEventHandler implements Renderable, NarratableEntry {
    static final int HINT = 0xA0A0A0;
    private static final int SCROLLBAR = 6;

    private final int left;
    private final int width;
    private final int top;
    private final int bottom;
    private final List<Entry> entries = new ArrayList<>();
    private final List<AbstractWidget> children = new ArrayList<>();
    private int contentHeight;
    private double scroll;

    private record Entry(List<AbstractWidget> widgets, List<Integer> xs, List<FormattedCharSequence> lines,
                         int linesY, int color, int y, int height) {}

    PagePanel(int left, int width, int top, int bottom) {
        this.left = left;
        this.width = width;
        this.top = top;
        this.bottom = bottom;
    }

    private Font font() {
        return Minecraft.getInstance().font;
    }

    private void add(List<AbstractWidget> widgets, List<Integer> xs, List<FormattedCharSequence> lines, int linesY, int color, int height) {
        entries.add(new Entry(widgets, xs, lines, linesY, color, contentHeight, height));
        children.addAll(widgets);
        contentHeight += height;
        layout();
    }

    /**
     * A full-width control with its hint under it. {@code min} is the row's least height (38 for a setting,
     * as Townstead's Peoples tab; 24 for a link, as its More tab), {@code pad} the space after a hint.
     */
    void wide(AbstractWidget control, Component hint, int min, int pad) {
        List<FormattedCharSequence> lines = hint == null ? List.of() : font().split(hint, width);
        int height = lines.isEmpty() ? min : Math.max(min, 24 + 10 * lines.size() + pad);
        add(List.of(control), List.of(0), lines, 24, HINT, height);
    }

    /** Controls across the column with a hint under them, as {@link #wide} does for one control. */
    void row(List<AbstractWidget> widgets, List<Integer> xs, Component hint, int min, int pad) {
        List<FormattedCharSequence> lines = hint == null ? List.of() : font().split(hint, width);
        int height = lines.isEmpty() ? min : Math.max(min, 24 + 10 * lines.size() + pad);
        add(widgets, xs, lines, 24, HINT, height);
    }

    /** Controls across the column at the given x offsets, in a row of the given height. */
    void row(List<AbstractWidget> widgets, List<Integer> xs, int height) {
        add(widgets, xs, List.of(), 0, 0, height);
    }

    /** Centered lines of text. */
    void text(Component text, int color) {
        List<FormattedCharSequence> lines = font().split(text, width);
        add(List.of(), List.of(), lines, 0, color, 10 * lines.size() + 8);
    }

    void gap(int height) {
        add(List.of(), List.of(), List.of(), 0, 0, height);
    }

    double scroll() {
        return scroll;
    }

    void setScroll(double value) {
        scroll = Math.max(0, Math.min(maxScroll(), value));
        layout();
    }

    private int maxScroll() {
        return Math.max(0, contentHeight - (bottom - top));
    }

    private void layout() {
        for (Entry e : entries) {
            for (int i = 0; i < e.widgets().size(); i++) {
                AbstractWidget w = e.widgets().get(i);
                w.setX(left + e.xs().get(i));
                w.setY(top + e.y() - (int) scroll);
            }
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        boolean inside = mouseY >= top && mouseY < bottom;
        g.enableScissor(0, top, left + width + 2 * SCROLLBAR + 4, bottom);
        for (Entry e : entries) {
            int y = top + e.y() - (int) scroll;
            if (y + e.height() < top || y > bottom) continue;
            for (AbstractWidget w : e.widgets()) w.render(g, inside ? mouseX : -1, inside ? mouseY : -1, partialTick);
            int ly = y + e.linesY() + (e.widgets().isEmpty() ? 4 : 0);
            for (FormattedCharSequence line : e.lines()) {
                g.drawCenteredString(font(), line, left + width / 2, ly, e.color());
                ly += 10;
            }
        }
        g.disableScissor();
        if (maxScroll() > 0) {
            int x = left + width + SCROLLBAR;
            int view = bottom - top;
            int thumb = Math.max(32, view * view / contentHeight);
            int thumbY = top + (int) ((view - thumb) * scroll / maxScroll());
            g.fill(x, top, x + SCROLLBAR, bottom, 0xFF000000);
            g.fill(x, thumbY, x + SCROLLBAR, thumbY + thumb, 0xFF808080);
            g.fill(x, thumbY, x + SCROLLBAR - 1, thumbY + thumb - 1, 0xFFC0C0C0);
        }
    }

    @Override
    public List<? extends GuiEventListener> children() {
        return children;
    }

    @Override
    public boolean isMouseOver(double mouseX, double mouseY) {
        return mouseY >= top && mouseY < bottom && mouseX >= left - 4 && mouseX < left + width + 2 * SCROLLBAR + 4;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        return isMouseOver(mouseX, mouseY) && super.mouseClicked(mouseX, mouseY, button);
    }

    //? if >=1.21 {
    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (!isMouseOver(mouseX, mouseY) || maxScroll() == 0) return false;
        setScroll(scroll - scrollY * 20);
        return true;
    }
    //?} else {
    /*@Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        if (!isMouseOver(mouseX, mouseY) || maxScroll() == 0) return false;
        setScroll(scroll - delta * 20);
        return true;
    }
    *///?}

    @Override
    public NarrationPriority narrationPriority() {
        return NarrationPriority.NONE;
    }

    @Override
    public void updateNarration(NarrationElementOutput output) {}
}
