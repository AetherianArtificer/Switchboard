package com.aetherianartificer.switchboard.client;

import com.aetherianartificer.switchboard.SwitchboardMod;
import com.aetherianartificer.switchboard.api.v1.Element;
import com.aetherianartificer.switchboard.api.v1.Painter;
import com.aetherianartificer.switchboard.api.v1.SettingView;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;

/** A mod's painted preview in a thin frame. */
final class PreviewWidget extends AbstractWidget {
    private final Painter painter;
    private final SettingView view;
    private boolean broken;
    java.util.function.Supplier<PagePanel> panel;

    PreviewWidget(int x, int y, int width, int height, Element.Preview preview, SettingView view) {
        super(x, y, width, height, Component.empty());
        this.painter = preview.painter();
        this.view = view;
        this.active = false;
    }

    @Override
    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        int x = getX();
        int y = getY();
        g.fill(x, y, x + width, y + height, 0xFF000000);
        g.fill(x + 1, y + 1, x + width - 1, y + height - 1, 0xFF2E3A46);
        if (broken) return;
        broken = !paint(g, x + 1, y + 1, width - 2, height - 2, () -> painter.paint(g,
                new Painter.Area(x + 1, y + 1, width - 2, height - 2, mouseX, mouseY, partialTick), panel==null || panel.get()==null ? view : panel.get().preview(view,mouseX,mouseY)));
    }

    /** Runs a mod's painter clipped to its area, leaving the color and transform as they were. False when it threw. */
    static boolean paint(GuiGraphics g, int x, int y, int w, int h, Runnable painter) {
        g.enableScissor(x, y, x + w, y + h);
        g.pose().pushPose();
        // A painter that throws may leave the transform deeper than it found it; that screen is not drawn again.
        try {
            painter.run();
            return true;
        } catch (RuntimeException | LinkageError e) {
            SwitchboardMod.LOGGER.warn("[Switchboard] a painter failed", e);
            return false;
        } finally {
            g.pose().popPose();
            g.setColor(1f, 1f, 1f, 1f);
            g.disableScissor();
        }
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {}
}
