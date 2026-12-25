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
    /** Where on the thumb it was grabbed, while the scrollbar is being dragged; negative when not. */
    private double grab = -1;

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

    /** Gives keyboard focus back to the control with this id, after the page was rebuilt. */
    boolean refocus(String id) {
        for (AbstractWidget w : children) {
            if (w instanceof Refocus r && r.focusId().equals(id)) {
                setFocused(w);
                return true;
            }
        }
        return false;
    }

    /** Scrolls a control reached by keyboard into view. */
    @Override
    public void setFocused(GuiEventListener child) {
        super.setFocused(child);
        if (!(child instanceof AbstractWidget w) || net.minecraft.client.Minecraft.getInstance().mouseHandler.isLeftPressed()) return;
        if (w.getY() < top) setScroll(scroll - (top - w.getY()));
        else if (w.getY() + w.getHeight() > bottom && w.getHeight() <= bottom - top) setScroll(scroll + w.getY() + w.getHeight() - bottom);
    }

    @Override
    public boolean keyPressed(int key,int scan,int mods) {
        if (!super.keyPressed(key,scan,mods)) return false;
        if (getFocused() instanceof PickWidget.Gallery gallery) setScroll(scroll+gallery.reveal());
        return true;
    }

    // Hover changes only the pinned picture. Clicking or using the keyboard edits the draft.
    com.aetherianartificer.switchboard.api.v1.SettingView preview(
            com.aetherianartificer.switchboard.api.v1.SettingView draft,int mx,int my) {
        for (var child:children) if (child instanceof PickWidget.Gallery gallery && gallery.active && gallery.visible) {
            int index=gallery.at(mx,my);
            if (index<0) continue;
            return new com.aetherianartificer.switchboard.api.v1.SettingView() {
                @Override @SuppressWarnings("unchecked")
                public <T> T get(com.aetherianartificer.switchboard.api.v1.SettingKey<T> key) {
                    return key.id().equals(gallery.focusId()) ? (T)gallery.options.get(index) : draft.get(key);
                }
            };
        }
        return draft;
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
                if (w instanceof PickWidget.Gallery gallery) gallery.clip(top,bottom);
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
            int thumb = thumb();
            int thumbY = thumbY();
            g.fill(x, top, x + SCROLLBAR, bottom, 0xFF000000);
            g.fill(x, thumbY, x + SCROLLBAR, thumbY + thumb, 0xFF808080);
            g.fill(x, thumbY, x + SCROLLBAR - 1, thumbY + thumb - 1, 0xFFC0C0C0);
        }
    }

    @Override
    public List<? extends GuiEventListener> children() {
        return children;
    }

    /** Where the page sits, so arrow keys can move from it to the tabs above and the footer below. */
    @Override
    public net.minecraft.client.gui.navigation.ScreenRectangle getRectangle() {
        return new net.minecraft.client.gui.navigation.ScreenRectangle(left, top, width, bottom - top);
    }

    @Override
    public boolean isMouseOver(double mouseX, double mouseY) {
        return mouseY >= top && mouseY < bottom && mouseX >= left - 4 && mouseX < left + width + 2 * SCROLLBAR + 4;
    }

    private int thumb() {
        int view = bottom - top;
        return Math.min(view, Math.max(32, view * view / Math.max(1, contentHeight)));
    }

    private int thumbY() {
        int max = maxScroll();
        return top + (max == 0 ? 0 : (int) ((bottom - top - thumb()) * scroll / max));
    }

    private boolean onBar(double mouseX, double mouseY) {
        int x = left + width + SCROLLBAR;
        return maxScroll() > 0 && mouseY >= top && mouseY < bottom && mouseX >= x - 2 && mouseX < x + SCROLLBAR + 2;
    }

    /** Puts the thumb's grabbed point at {@code mouseY}. */
    private void dragTo(double mouseY) {
        int travel = bottom - top - thumb();
        if (travel > 0) setScroll((mouseY - grab - top) * maxScroll() / travel);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && onBar(mouseX, mouseY)) {
            int ty = thumbY();
            // On the thumb it holds where it was taken; on the track the thumb jumps there, centered.
            grab = mouseY >= ty && mouseY < ty + thumb() ? mouseY - ty : thumb() / 2.0;
            dragTo(mouseY);
            return true;
        }
        return isMouseOver(mouseX, mouseY) && super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (grab >= 0) {
            dragTo(mouseY);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (grab >= 0) {
            grab = -1;
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    /** The wheel anywhere in the page's band, beside the column too, scrolls it. */
    boolean wheel(double mouseY, double amount) {
        if (mouseY < top || mouseY >= bottom || maxScroll() == 0) return false;
        setScroll(scroll - amount * 20);
        return true;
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
