package com.aetherianartificer.switchboard.api.v1;

/**
 * Draws a mod's own picture inside a page: an {@link Element.Preview}. Runs on the client, each frame, clipped to its
 * area. One that throws is turned off for that screen. Keep it in a client-only class.
 */
@FunctionalInterface
public interface Painter {

    /**
     * @param graphics a {@code net.minecraft.client.gui.GuiGraphics}
     * @param view     the values being edited, so the picture follows every change before it is saved
     */
    void paint(Object graphics, Area area, SettingView view);

    /** Where to draw, in screen pixels, and where the mouse is (-1, -1 when it can't reach the picture). */
    record Area(int x, int y, int width, int height, int mouseX, int mouseY, float partialTick) {}

    /** Draws one option's card in an {@link Element.Gallery}. The option's name is drawn under it. */
    @FunctionalInterface
    interface Card {
        void paint(Object graphics, Area area, String option, SettingView view);
    }
}
