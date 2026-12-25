package com.aetherianartificer.switchboard.client;

import com.aetherianartificer.switchboard.api.v1.Choices;
import com.aetherianartificer.switchboard.api.v1.Painter;
import com.aetherianartificer.switchboard.api.v1.SettingView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;

/** One choice with all its options in view, picked by clicking or with the arrow keys. */
abstract class PickWidget extends AbstractWidget implements Refocus {
    final List<String> options;
    final Function<String, Component> name;
    private final String id;
    private final Consumer<String> set;
    int selected;

    PickWidget(String id, int width, int height, Component label, List<String> options, String current,
               Function<String, Component> name, Consumer<String> set) {
        super(0, 0, width, height, label);
        this.id = id;
        this.options = List.copyOf(options);
        this.name = name;
        this.set = set;
        this.selected = options.indexOf(current);
    }

    @Override
    public String focusId() {
        return id;
    }

    /** How many options are in a row. */
    abstract int across();

    /** The option at this point, or -1. */
    abstract int at(double mouseX, double mouseY);

    private void pick(int index) {
        if (index < 0 || index >= options.size() || index == selected) return;
        selected = index;
        set.accept(options.get(index));
    }

    @Override
    public void onClick(double mouseX, double mouseY) {
        pick(at(mouseX, mouseY));
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (!active || !visible) return false;
        int step = switch (key) {
            case 263 -> -1;
            case 262 -> 1;
            case 265 -> -across();
            case 264 -> across();
            default -> 0;
        };
        int to = selected + step;
        // At an edge the key is let go, so it moves focus on.
        if (step == 0 || to < 0 || to >= options.size()) return false;
        pick(to);
        return true;
    }

    static void centered(GuiGraphics g, Font font, Component text, int x0, int x1, int y, int color) {
        renderScrollingString(g, font, text, x0, y - 1, x1, y + 10, color);
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        Component value = selected < 0 ? Component.empty() : name.apply(options.get(selected));
        output.add(NarratedElementType.TITLE, Component.translatable("switchboard.value", getMessage(), value));
    }

    /** "Label   [ A | B | C ]", or only the options when it is given no room for a label. */
    static final class Segments extends PickWidget {
        private final int labelWidth;

        Segments(String id, int width, int labelWidth, Component label, List<String> options, String current,
                 Function<String, Component> name, Consumer<String> set) {
            super(id, width, 20, label, options, current, name, set);
            this.labelWidth = labelWidth;
        }

        /** Whether every option's name fits its share of this width. */
        static boolean fits(int width, List<String> options, Function<String, Component> name) {
            if (options.isEmpty()) return false;
            Font font = Minecraft.getInstance().font;
            int each = width / options.size();
            for (String o : options) if (font.width(name.apply(o)) + 6 > each) return false;
            return true;
        }

        @Override
        int across() {
            return 1;
        }

        private int edge(int i) {
            return getX() + labelWidth + (width - labelWidth) * i / options.size();
        }

        @Override
        int at(double mouseX, double mouseY) {
            for (int i = 0; i < options.size(); i++) if (mouseX >= edge(i) && mouseX < edge(i + 1)) return i;
            return -1;
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            Font font = Minecraft.getInstance().font;
            int y = getY();
            if (labelWidth > 0) g.drawString(font, getMessage(), getX(), y + 6, active ? 0xFFFFFF : 0xA0A0A0);
            int hover = active && isHovered ? at(mouseX, mouseY) : -1;
            g.fill(edge(0), y, getX() + width, y + height, isFocused() ? 0xFFFFFFFF : 0xFF000000);
            for (int i = 0; i < options.size(); i++) {
                int x0 = edge(i) + (i == 0 ? 1 : 0);
                int x1 = edge(i + 1) - 1;
                boolean on = i == selected;
                g.fill(x0, y + 1, x1, y + height - 1, on ? 0xFF6A6A6A : i == hover ? 0xFF4A4A4A : 0xFF2B2B2B);
                if (on) g.fill(x0, y + height - 3, x1, y + height - 1, active ? 0xFF5FD35F : 0xFF808080);
                centered(g, font, name.apply(options.get(i)), x0 + 1, x1 - 1, y + 6, !active ? 0xA0A0A0 : on ? 0xFFFFFF : 0xC0C0C0);
            }
        }
    }

    /** A grid of picture cards, each with its option's name under it. */
    static final class Gallery extends PickWidget {
        private static final int GAP = 4;
        private static final int CAPTION = 13;
        private final int columns;
        private final int cardWidth;
        private final int cardHeight;
        private final boolean pictures;
        private final List<Choices.Option> data;
        private final Painter.Card card;
        private final SettingView view;
        private final Set<String> broken = new HashSet<>();

        Gallery(String id, int width, int columns, Component label, List<Choices.Option> data, String current,
                Function<String, Component> name, Consumer<String> set, Painter.Card card, SettingView view) {
            super(id, width, 0, label, data.stream().map(Choices.Option::id).toList(), current, name, set);
            this.columns = columns;
            this.data = data;
            this.card = card;
            this.view = view;
            this.cardWidth = (width - GAP * (columns - 1)) / columns;
            this.pictures = card != null || data.stream().anyMatch(o -> o.image() != null);
            this.cardHeight = pictures ? Math.max(24, cardWidth * 9 / 16) + CAPTION : 20;
            int rows = (data.size() + columns - 1) / columns;
            this.height = Math.max(20, rows * (cardHeight + GAP) - GAP);
        }

        @Override
        int across() {
            return columns;
        }

        private int clipTop=Integer.MIN_VALUE, clipBottom=Integer.MAX_VALUE;
        void clip(int top,int bottom) { clipTop=top; clipBottom=bottom; }
        int reveal() {
            if (selected<0) return 0;
            int y=cardY(selected);
            return y<clipTop ? y-clipTop : Math.max(0,y+cardHeight-clipBottom);
        }

        private int cardX(int i) {
            return getX() + (i % columns) * (cardWidth + GAP);
        }

        private int cardY(int i) {
            return getY() + (i / columns) * (cardHeight + GAP);
        }

        @Override
        int at(double mouseX, double mouseY) {
            if (mouseY<clipTop || mouseY>=clipBottom || mouseX<getX() || mouseY<getY()) return -1;
            int col=(int)(mouseX-getX())/(cardWidth+GAP);
            int row=(int)(mouseY-getY())/(cardHeight+GAP);
            int i=row*columns+col;
            return col<columns && i<data.size() && mouseX<cardX(i)+cardWidth && mouseY<cardY(i)+cardHeight ? i : -1;
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            Font font = Minecraft.getInstance().font;
            int hover = active && isHovered ? at(mouseX, mouseY) : -1;
            for (int i = 0; i < data.size(); i++) {
                Choices.Option option = data.get(i);
                int x = cardX(i);
                int y = cardY(i);
                if (y>=clipBottom) break;
                if (y+cardHeight<=clipTop) continue;
                boolean on = i == selected;
                int line = on ? (isFocused() ? 0xFFFFFFFF : 0xFF5FD35F) : i == hover ? 0xFFC0C0C0 : 0xFF000000;
                g.fill(x, y, x + cardWidth, y + cardHeight, line);
                g.fill(x + 1, y + 1, x + cardWidth - 1, y + cardHeight - 1, on ? 0xFF3A3A3A : 0xFF2B2B2B);
                int ph = pictures ? cardHeight - CAPTION - 2 : 0;
                if (ph > 0) picture(g, option, x + 2, y + 2, cardWidth - 4, ph, mouseX, mouseY, partialTick);
                if (!active) g.fill(x + 1, y + 1, x + cardWidth - 1, y + cardHeight - 1, 0x90202020);
                int textY = ph > 0 ? y + cardHeight - CAPTION + 2 : y + 6;
                centered(g, font, name.apply(option.id()), x + 3, x + cardWidth - 3, textY, !active ? 0xA0A0A0 : on ? 0xFFFFFF : 0xC0C0C0);
            }
        }

        private void picture(GuiGraphics g, Choices.Option option, int x, int y, int w, int h, int mouseX, int mouseY, float partialTick) {
            g.fill(x, y, x + w, y + h, 0xFF2E3A46);
            if (card != null) {
                if (broken.contains(option.id())) return;
                boolean ok = PreviewWidget.paint(g, x, y, w, h, () -> card.paint(g,
                        new Painter.Area(x, y, w, h, mouseX, mouseY, partialTick), option.id(), view));
                if (!ok) broken.add(option.id());
                return;
            }
            ResourceLocation texture = option.image() == null ? null : ResourceLocation.tryParse(option.image());
            if (texture != null) g.blit(texture, x, y, w, h, 0, 0, w, h, w, h);
        }
    }
}
