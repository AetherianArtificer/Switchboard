package com.aetherianartificer.switchboard.client;

import com.aetherianartificer.switchboard.api.v1.PlayStyle;
import com.aetherianartificer.switchboard.core.Session;
import com.aetherianartificer.switchboard.core.Styles;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Dev only ({@code -Dswitchboard.shots=true}): walks the first-run wizard by itself and saves a screenshot
 * of each step to {@code run/screenshots/switchboard-*.png}, so the look can be checked without a person
 * at the keyboard. Never active otherwise.
 */
final class DemoShots {
    private DemoShots() {}

    static final boolean ON = Boolean.getBoolean("switchboard.shots");
    /** Dev runs: make a fresh world from the title screen, since quick-play cannot make one. */
    static final boolean AUTO_WORLD = ON || Boolean.getBoolean("switchboard.autoworld");

    private record Step(String name, Consumer<Session> action) {}

    private static final List<Step> PLAN = new ArrayList<>();
    private static int index;
    private static int wait;
    private static boolean shotTaken;
    private static int titleTicks;
    private static boolean worldAsked;
    private static int totalTicks;
    private static int afterTicks;
    private static int stallTicks;
    /** Quit when no shot lands for this long once in a world (20 s), or when the whole run takes this long (75 s). */
    private static final int STALL_LIMIT = 400;
    private static final int TOTAL_LIMIT = 1500;

    static {
        PLAN.add(new Step("01-welcome", s -> {}));
        PLAN.add(new Step("02-welcome-cozy", s -> {
            var cozy = Styles.merged(stages(s)).get(PlayStyle.COZY);
            if (cozy != null) Styles.apply(s.draft(), cozy);
        }));
        PLAN.add(new Step("03-world-basics", Session::next));
        PLAN.add(new Step("04-abouttime", Session::next));
        PLAN.add(new Step("05-letstalk", Session::next));
        PLAN.add(new Step("06-townstead-general", Session::next));
        PLAN.add(new Step("07-townstead-peoples", s -> s.selectTab(1)));
        PLAN.add(new Step("08-townstead-more", s -> s.selectTab(2)));
        PLAN.add(new Step("09-townstead-needs-page", s -> { s.selectTab(0); s.openPage("needs"); }));
        PLAN.add(new Step("10-bitofamess", s -> { s.closePage(); s.next(); }));
        PLAN.add(new Step("11-warstead", Session::next));
        PLAN.add(new Step("12-merriment", Session::next));
        PLAN.add(new Step("13-review", Session::next));
        PLAN.add(new Step("14-search", s -> {}));
    }

    private static List<com.aetherianartificer.switchboard.api.v1.Stage> stages(Session s) {
        List<com.aetherianartificer.switchboard.api.v1.Stage> out = new ArrayList<>();
        for (var step : s.steps()) if (step.stage() != null) out.add(step.stage());
        return out;
    }

    /**
     * Every client tick: if quick-play left the game on the title screen, makes the world itself, and once
     * the last shot is saved, quits, so the run never leaves an idle window behind.
     */
    static void clientTick() {
        Minecraft mc = Minecraft.getInstance();
        if (AUTO_WORLD && !worldAsked && mc.level == null && mc.screen instanceof net.minecraft.client.gui.screens.TitleScreen && ++titleTicks > 20) {
            worldAsked = true;
            //? if >=1.21 {
            String name = "switchboard-demo";
            mc.createWorldOpenFlows().createFreshLevel(name,
                    new net.minecraft.world.level.LevelSettings(name, net.minecraft.world.level.GameType.CREATIVE, false,
                            net.minecraft.world.Difficulty.PEACEFUL, true, new net.minecraft.world.level.GameRules(),
                            net.minecraft.world.level.WorldDataConfiguration.DEFAULT),
                    net.minecraft.world.level.levelgen.WorldOptions.defaultWithRandomSeed(),
                    net.minecraft.world.level.levelgen.presets.WorldPresets::createNormalWorldDimensions, mc.screen);
            //?}
        }
        if (!ON) return;
        if (index >= PLAN.size()) {
            // After the last shot: finish the wizard, export the modpack file, then quit.
            if (afterTicks == 0 && mc.screen instanceof WizardScreen w) w.finish();
            if (afterTicks == 20 && mc.player != null) mc.player.connection.sendCommand("switchboard export");
            if (++afterTicks > 60) mc.stop();
            return;
        }
        totalTicks++;
        if (mc.level != null) stallTicks++;
        if (stallTicks > STALL_LIMIT || totalTicks > TOTAL_LIMIT) {
            com.aetherianartificer.switchboard.SwitchboardMod.LOGGER.error("[Switchboard] demo shots timed out at {} ({} of {} taken, screen {})",
                    PLAN.get(index).name(), index, PLAN.size(), mc.screen == null ? "none" : mc.screen.getClass().getSimpleName());
            index = PLAN.size();
            wait = 0;
            mc.stop();
        }
    }

    static void tick(WizardScreen screen) {
        if (!ON || index >= PLAN.size()) return;
        if (wait-- > 0) return;
        Minecraft mc = Minecraft.getInstance();
        if (!shotTaken) {
            Step step = PLAN.get(index);
            step.action().accept(screen.session());
            screen.refresh();
            if (step.name().endsWith("-search")) screen.search("gore");
            shotTaken = true;
            wait = 15;
            return;
        }
        //? if >=1.21 {
        Screenshot.grab(mc.gameDirectory, "switchboard-" + PLAN.get(index).name() + ".png", mc.getMainRenderTarget(), msg -> {});
        //?} else {
        /*Screenshot.grab(mc.gameDirectory, "switchboard-" + PLAN.get(index).name() + ".png", mc.getMainRenderTarget(), msg -> {});
        *///?}
        shotTaken = false;
        stallTicks = 0;
        index++;
        wait = index >= PLAN.size() ? 20 : 5;
    }
}
