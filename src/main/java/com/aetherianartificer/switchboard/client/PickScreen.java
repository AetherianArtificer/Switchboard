package com.aetherianartificer.switchboard.client;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Function;

/** A dropdown's list: every option of one choice, narrowed by typing. Picking one goes back to the page. */
final class PickScreen extends MenuBackgroundScreen {
    private static final int COLUMN = 240;
    private final Screen parent;
    private final List<String> options;
    private final String current;
    private final Function<String, Component> name;
    private final Consumer<String> set;
    private String query = "";
    private PagePanel panel;

    PickScreen(Screen parent, Component title, List<String> options, String current, Function<String, Component> name, Consumer<String> set) {
        super(title);
        this.parent = parent;
        this.options = options;
        this.current = current;
        this.name = name;
        this.set = set;
    }

    @Override
    protected void init() {
        int column = Math.min(COLUMN, width - 40);
        EditBox search = new EditBox(font, (width - column) / 2, 28, column, 16, Component.translatable("switchboard.pick.search"));
        search.setHint(Component.translatable("switchboard.pick.search").withStyle(ChatFormatting.DARK_GRAY));
        search.setMaxLength(60);
        search.setValue(query);
        search.setResponder(text -> {
            query = text;
            fill(column);
        });
        addRenderableWidget(search);
        panel = null;
        fill(column);
        addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, b -> onClose()).bounds(width / 2 - 100, height - 28, 200, 20).build());
        setInitialFocus(search);
    }

    private void fill(int column) {
        if (panel != null) removeWidget(panel);
        panel = new PagePanel((width - column) / 2, column, 50, height - 36);
        String wanted = query.trim().toLowerCase(Locale.ROOT);
        int shown = 0;
        int row = 0;
        for (String option : options) {
            Component label = name.apply(option);
            if (!(label.getString() + " " + option).toLowerCase(Locale.ROOT).contains(wanted)) continue;
            boolean on = option.equals(current);
            if (on) row = shown;
            shown++;
            panel.wide(Button.builder(on ? Component.literal("\u2714 ").withStyle(ChatFormatting.GREEN).append(label.copy().withStyle(ChatFormatting.WHITE)) : label, b -> {
                set.accept(option);
                onClose();
            }).bounds(0, 0, column, 20).build(), null, 22, 0);
        }
        if (shown == 0) panel.text(Component.translatable("switchboard.pick.none"), PagePanel.HINT);
        addRenderableWidget(panel);
        panel.setScroll(Math.max(0, row * 22 - 66));
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        //? if <1.21 {
        /*renderBackground(g);
        *///?}
        super.render(g, mouseX, mouseY, partialTick);
        g.drawCenteredString(font, title, width / 2, 12, 0xFFFFFF);
    }
}
