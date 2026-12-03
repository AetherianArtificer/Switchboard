package com.aetherianartificer.switchboard.client;

import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.network.chat.Component;

import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Function;

/** A vanilla slider over a ranged number setting, labelled "Name: value". */
final class NumberSlider extends AbstractSliderButton {
    private final double min;
    private final double max;
    private final boolean integer;
    private final Function<Component, Component> label;
    private final Consumer<Number> onChange;

    NumberSlider(int width, double min, double max, boolean integer, double current,
                 Function<Component, Component> label, Consumer<Number> onChange) {
        super(0, 0, width, 20, Component.empty(), max > min ? (current - min) / (max - min) : 0);
        this.min = min;
        this.max = max;
        this.integer = integer;
        this.label = label;
        this.onChange = onChange;
        updateMessage();
    }

    private double current() {
        double v = min + value * (max - min);
        return integer ? Math.round(v) : Math.round(v * 100) / 100.0;
    }

    @Override
    protected void updateMessage() {
        double v = current();
        setMessage(label.apply(Component.literal(integer ? String.valueOf((long) v) : String.format(Locale.ROOT, "%.2f", v))));
    }

    @Override
    protected void applyValue() {
        double v = current();
        onChange.accept(integer ? (Number) (int) v : (Number) v);
    }
}
