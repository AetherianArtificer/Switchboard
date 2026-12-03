package com.aetherianartificer.switchboard.client;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

/** The controls every stage's settings use, matching Townstead's Switchboard. */
final class Controls {
    private Controls() {}

    /** The width of a setting's control column, right of its label. */
    static final int WIDTH = 140;
    static final int STEP_WIDTH = 20;
    private static final int GAP = 4;

    static Component on() {
        return CommonComponents.OPTION_ON.copy().withStyle(ChatFormatting.GREEN);
    }

    static Component off() {
        return CommonComponents.OPTION_OFF.copy().withStyle(ChatFormatting.RED);
    }

    static CycleButton<Boolean> onOff(boolean value, int width, Component label, Consumer<Boolean> set) {
        return CycleButton.booleanBuilder(on(), off()).withInitialValue(value).displayOnlyValue()
                .create(0, 0, width, 20, label, (b, v) -> set.accept(v));
    }

    /** {@code <  value  >}: steps through a fixed list, wrapping at both ends. */
    static <T> List<AbstractWidget> stepper(List<T> values, T current, Function<T, Component> name,
                                            Component label, int width, Consumer<T> set) {
        int[] index = {Math.max(0, values.indexOf(current))};
        ValueBox box = new ValueBox(width - 2 * STEP_WIDTH - 2 * GAP, label, name.apply(values.get(index[0])));
        Consumer<Integer> move = dir -> {
            index[0] = Math.floorMod(index[0] + dir, values.size());
            box.setMessage(name.apply(values.get(index[0])));
            set.accept(values.get(index[0]));
        };
        return List.of(arrow("<", () -> move.accept(-1)), box, arrow(">", () -> move.accept(1)));
    }

    /**
     * {@code <  n  >} for a number whose range is too wide to slide, as Townstead does: a step of about a
     * fortieth of the range, Shift for a tenth of that.
     */
    static List<AbstractWidget> numberStepper(double current, double min, double max, boolean integer,
                                              Component label, int width, Function<Component, Component> shown,
                                              Consumer<Number> set) {
        double step = Math.max(integer ? 1 : 0.01, Math.pow(10, Math.floor(Math.log10((max - min) / 40))));
        double[] value = {current};
        ValueBox box = new ValueBox(width - 2 * STEP_WIDTH - 2 * GAP, label, shown.apply(Component.literal(number(current, integer))));
        Consumer<Integer> move = dir -> {
            double s = net.minecraft.client.gui.screens.Screen.hasShiftDown() && step >= (integer ? 10 : 0.1) ? step / 10 : step;
            value[0] = Math.max(min, Math.min(max, value[0] + dir * s));
            if (integer) value[0] = Math.round(value[0]);
            box.setMessage(shown.apply(Component.literal(number(value[0], integer))));
            set.accept(integer ? (Number) (int) value[0] : (Number) value[0]);
        };
        return List.of(arrow("<", () -> move.accept(-1)), box, arrow(">", () -> move.accept(1)));
    }

    /** Whether a range is narrow enough for a slider to pick values in it. */
    static boolean slides(double min, double max, boolean integer) {
        return integer ? max - min <= 200 : max - min <= 10;
    }

    static String number(double value, boolean integer) {
        if (integer) return String.valueOf((long) Math.round(value));
        return value == Math.rint(value) ? String.valueOf((long) value) : String.valueOf(Math.round(value * 100) / 100.0);
    }

    /**
     * A typed-in value. {@code parse} turns the text into a value, or null when it does not fit; the
     * text turns red until it does, and each fitting entry is passed to {@code set}.
     */
    static net.minecraft.client.gui.components.EditBox field(String current, int width, Component label,
                                                             Function<String, Object> parse, Consumer<Object> set) {
        var box = new net.minecraft.client.gui.components.EditBox(Minecraft.getInstance().font, 0, 0, width, 20, label);
        box.setMaxLength(4096);
        box.setValue(current);
        box.setResponder(text -> {
            Object parsed = parse.apply(text);
            box.setTextColor(parsed == null ? 0xFF5555 : 0xE0E0E0);
            if (parsed != null) set.accept(parsed);
        });
        return box;
    }

    private static Button arrow(String glyph, Runnable action) {
        return Button.builder(Component.literal(glyph), b -> action.run()).size(STEP_WIDTH, 20).build();
    }

    /** The value plate between a stepper's arrows. */
    static final class ValueBox extends AbstractWidget {
        private final Component label;

        ValueBox(int width, Component label, Component value) {
            super(0, 0, width, 20, value);
            this.label = label;
            this.active = false;
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            int x = getX();
            int y = getY();
            g.fill(x, y, x + width, y + height, 0xFF000000);
            g.fill(x + 1, y + 1, x + width - 1, y + height - 1, 0xFF2B2B2B);
            g.fill(x + 1, y + height - 2, x + width - 1, y + height - 1, 0xFF1A1A1A);
            renderScrollingString(g, Minecraft.getInstance().font, getMessage(), x + 3, y, x + width - 3, y + height, 0xFFFFFF);
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            output.add(NarratedElementType.TITLE, Component.empty().append(label).append(": ").append(getMessage()));
        }
    }
}
