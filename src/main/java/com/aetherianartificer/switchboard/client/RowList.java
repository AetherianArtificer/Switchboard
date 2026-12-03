package com.aetherianartificer.switchboard.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.ArrayList;
import java.util.List;

/**
 * A page's rows, scrolling over the screen's own background, in Townstead's Switchboard layout: settings
 * with their label on the left and controls on the right, full-width buttons, centered headers and gray
 * hints, and "from > to" change lines.
 */
final class RowList extends ContainerObjectSelectionList<RowList.Row> {
    static final int ROW_HEIGHT = 24;
    private final int rowWidth;
    private final Screen screen;

    //? if >=1.21 {
    RowList(Screen screen, Minecraft mc, int width, int height, int y, int rowWidth) {
        super(mc, width, height, y, ROW_HEIGHT);
        this.screen = screen;
        this.rowWidth = rowWidth;
    }

    @Override
    protected void renderListBackground(GuiGraphics g) {}

    @Override
    protected void renderListSeparators(GuiGraphics g) {}
    //?} else {
    /*RowList(Screen screen, Minecraft mc, int width, int height, int y, int rowWidth) {
        super(mc, width, height, y, y + height, ROW_HEIGHT);
        this.screen = screen;
        this.rowWidth = rowWidth;
        setRenderBackground(false);
    }

    // 1.20.1 paints dirt bands above and below the list; clip them away so the tab bar and buttons show.
    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        g.enableScissor(this.x0, this.y0, this.x1, this.y1);
        super.render(g, mouseX, mouseY, partial);
        g.disableScissor();
    }
    *///?}

    /** Moves the list's left edge, so it can sit beside the list of mods. */
    void place(int x) {
        //? if >=1.21 {
        setX(x);
        //?} else {
        /*setLeftPos(x);
        *///?}
    }

    /** A label on the left and controls on the right. A dimmed label reads gray (locked or set elsewhere). */
    void setting(Component label, Component tooltip, List<AbstractWidget> controls, boolean dimmed) {
        addEntry(new Setting(screen, label, tooltip, controls, dimmed));
    }

    /** Controls placed across the column; {@code offsets} are each control's x within it. */
    void controls(List<AbstractWidget> widgets, List<Integer> offsets) {
        addEntry(new Placed(widgets, offsets));
    }

    void wide(AbstractWidget widget) {
        controls(List.of(widget), List.of(0));
    }

    /** Wrapped text, centered, two lines to a row. */
    void hint(Component text, int color) {
        Font font = Minecraft.getInstance().font;
        List<FormattedCharSequence> lines = font.split(text, rowWidth);
        for (int i = 0; i < lines.size(); i += 2) addEntry(new Text(new ArrayList<>(lines.subList(i, Math.min(lines.size(), i + 2))), color));
    }

    void header(Component label) {
        addEntry(new Header(label));
    }

    /** A change on the Review step: the setting on the left, "from > to" on the right; clicking it runs {@code onClick}. */
    void change(Component label, Component from, Component to, Component tooltip, Runnable onClick) {
        addEntry(new Change(screen, label, from, to, tooltip, onClick));
    }

    @Override
    public int getRowWidth() {
        return rowWidth;
    }

    @Override
    protected int getScrollbarPosition() {
        return getRowLeft() + rowWidth + 6;
    }

    abstract static class Row extends ContainerObjectSelectionList.Entry<Row> {
        @Override
        public List<? extends GuiEventListener> children() {
            return List.of();
        }

        @Override
        public List<? extends NarratableEntry> narratables() {
            return List.of();
        }
    }

    static final class Setting extends Row {
        private static final int GAP = 4;
        private final Screen screen;
        private final Component label;
        private final Component tooltip;
        private final List<AbstractWidget> controls;
        private final boolean dimmed;

        Setting(Screen screen, Component label, Component tooltip, List<AbstractWidget> controls, boolean dimmed) {
            this.screen = screen;
            this.label = label;
            this.tooltip = tooltip;
            this.controls = List.copyOf(controls);
            this.dimmed = dimmed;
        }

        @Override
        public void render(GuiGraphics g, int index, int top, int left, int width, int height,
                           int mouseX, int mouseY, boolean hovered, float partialTick) {
            Font font = Minecraft.getInstance().font;
            int x = left + width;
            for (int i = controls.size() - 1; i >= 0; i--) {
                AbstractWidget control = controls.get(i);
                x -= control.getWidth();
                control.setX(x);
                control.setY(top);
                control.render(g, mouseX, mouseY, partialTick);
                x -= GAP;
            }
            List<FormattedCharSequence> lines = font.split(label, Math.max(20, x - left - GAP));
            int color = dimmed ? 0xA0A0A0 : 0xFFFFFF;
            if (lines.size() == 1) {
                g.drawString(font, lines.get(0), left, top + 6, color, false);
            } else if (!lines.isEmpty()) {
                g.drawString(font, lines.get(0), left, top + 1, color, false);
                g.drawString(font, lines.get(1), left, top + 11, color, false);
            }
            if (tooltip != null && hovered && mouseX < x) screen.setTooltipForNextRenderPass(font.split(tooltip, 220));
        }

        @Override
        public List<? extends GuiEventListener> children() {
            return controls;
        }

        @Override
        public List<? extends NarratableEntry> narratables() {
            return controls;
        }
    }

    static final class Placed extends Row {
        private final List<AbstractWidget> widgets;
        private final List<Integer> offsets;

        Placed(List<AbstractWidget> widgets, List<Integer> offsets) {
            this.widgets = List.copyOf(widgets);
            this.offsets = List.copyOf(offsets);
        }

        @Override
        public void render(GuiGraphics g, int index, int top, int left, int width, int height,
                           int mouseX, int mouseY, boolean hovered, float partialTick) {
            for (int i = 0; i < widgets.size(); i++) {
                AbstractWidget w = widgets.get(i);
                w.setX(left + offsets.get(i));
                w.setY(top);
                w.render(g, mouseX, mouseY, partialTick);
            }
        }

        @Override
        public List<? extends GuiEventListener> children() {
            return widgets;
        }

        @Override
        public List<? extends NarratableEntry> narratables() {
            return widgets;
        }
    }

    static final class Text extends Row {
        private final List<FormattedCharSequence> lines;
        private final int color;

        Text(List<FormattedCharSequence> lines, int color) {
            this.lines = lines;
            this.color = color;
        }

        @Override
        public void render(GuiGraphics g, int index, int top, int left, int width, int height,
                           int mouseX, int mouseY, boolean hovered, float partialTick) {
            Font font = Minecraft.getInstance().font;
            int y = top + (lines.size() == 1 ? 6 : 1);
            for (FormattedCharSequence line : lines) {
                g.drawCenteredString(font, line, left + width / 2, y, color);
                y += 11;
            }
        }
    }

    static final class Header extends Row {
        private final Component label;

        Header(Component label) {
            this.label = label;
        }

        @Override
        public void render(GuiGraphics g, int index, int top, int left, int width, int height,
                           int mouseX, int mouseY, boolean hovered, float partialTick) {
            g.drawCenteredString(Minecraft.getInstance().font, label, left + width / 2, top + 8, 0xFFFFFF);
        }
    }

    static final class Change extends Row {
        private final Screen screen;
        private final Component label;
        private final Component shown;
        private final Component tooltip;
        private final Runnable onClick;

        Change(Screen screen, Component label, Component from, Component to, Component tooltip, Runnable onClick) {
            this.screen = screen;
            this.label = label;
            this.shown = Component.empty().append(from).append(" > ").append(to);
            this.tooltip = tooltip;
            this.onClick = onClick;
        }

        @Override
        public void render(GuiGraphics g, int index, int top, int left, int width, int height,
                           int mouseX, int mouseY, boolean hovered, float partialTick) {
            Font font = Minecraft.getInstance().font;
            if (hovered) g.fill(left - 2, top, left + width + 2, top + 20, 0x20FFFFFF);
            int right = left + width;
            g.drawString(font, shown, right - font.width(shown), top + 6, 0xFFFFFF, false);
            List<FormattedCharSequence> name = font.split(label, Math.max(20, width - font.width(shown) - 8));
            if (!name.isEmpty()) g.drawString(font, name.get(0), left, top + 6, 0xFFFFFF, false);
            if (hovered) screen.setTooltipForNextRenderPass(font.split(tooltip, 220));
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            if (button != 0) return false;
            onClick.run();
            return true;
        }
    }
}
