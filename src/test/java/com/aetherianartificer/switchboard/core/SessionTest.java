package com.aetherianartificer.switchboard.core;

import com.aetherianartificer.switchboard.api.v1.Element;
import com.aetherianartificer.switchboard.api.v1.Page;
import com.aetherianartificer.switchboard.api.v1.PlayStyle;
import com.aetherianartificer.switchboard.api.v1.SettingKey;
import com.aetherianartificer.switchboard.api.v1.SettingType;
import com.aetherianartificer.switchboard.api.v1.Stage;
import com.google.gson.JsonPrimitive;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SessionTest {
    static final SettingKey<Boolean> GORE = SettingKey.shared("gore", SettingType.bool(), true);
    static final SettingKey<Boolean> HUNGER = SettingKey.of("townstead:hunger", SettingType.bool(), true);
    static final SettingKey<Integer> SPLASH = SettingKey.of("bitofamess:splash", SettingType.integer(0, 10), 5);

    static final Stage TIME = Stage.builder("abouttime").page(Page.of("main", "t", Element.text("x"))).build();
    static final Stage TOWN = Stage.builder("townstead")
            .page(Page.of("main", "t", Element.toggle(HUNGER), Element.link("more", "m")))
            .page(Page.of("more", "m", Element.link("deeper", "d")))
            .page(Page.of("deeper", "d", Element.toggle(GORE)))
            .style(PlayStyle.COZY, Map.of(HUNGER, false, GORE, false))
            .style(PlayStyle.FULL, Map.of(HUNGER, true, GORE, true))
            .build();
    static final Stage MESS = Stage.builder("bitofamess").page(Page.of("main", "m", Element.toggle(GORE), Element.slider(SPLASH)))
            .style(PlayStyle.COZY, Map.of(SPLASH, 2, GORE, true))
            .style(PlayStyle.HARD, Map.of(SPLASH, 9))
            .build();
    static final List<Stage> ORDER = List.of(TIME, TOWN, MESS);

    static Draft draft() {
        return new Draft(SettingRegistry.build(ORDER).registry(), Map.of(), Map.of(), Set.of());
    }

    @Test
    void firstRunUnlocksStepsInOrder() {
        Session s = new Session(Flow.of(ORDER), draft(), true, "bitofamess");
        assertEquals(0, s.current(), "a first run ignores openAt");
        assertFalse(s.canGoTo(3));
        assertTrue(s.next());
        assertTrue(s.next());
        assertTrue(s.back());
        assertTrue(s.canGoTo(2), "a reached step can be revisited");
        assertFalse(s.canGoTo(3), "a step never reached is closed");
        assertFalse(s.goTo(4));
    }

    @Test
    void editModeOpensEverythingAndStartsAtTheAskedStage() {
        Session s = new Session(Flow.of(ORDER), draft(), false, "bitofamess");
        assertEquals("bitofamess", s.step().id());
        assertTrue(s.canGoTo(0));
        assertTrue(s.canGoTo(4));
    }

    @Test
    void skippingMarksEveryStageFinished() {
        Session s = new Session(Flow.of(ORDER), draft(), true, null);
        assertEquals(List.of(), s.finishedStageIds());
        // Gore is shared, so World Basics comes right after Welcome.
        s.next();
        assertEquals(List.of(Basics.ID), s.finishedStageIds());
        s.skipToEnd();
        assertTrue(s.isLast());
        assertEquals(List.of(Basics.ID, "abouttime", "townstead", "bitofamess"), s.finishedStageIds());
    }

    @Test
    void subPagesStackAndResetOnStepChange() {
        Session s = new Session(Flow.of(ORDER), draft(), false, "townstead");
        assertEquals("main", s.page().id());
        assertNull(s.parentPage());
        assertTrue(s.openPage("more"));
        assertTrue(s.openPage("deeper"));
        assertEquals("deeper", s.page().id());
        assertEquals("more", s.parentPage().id());
        s.closePage();
        assertEquals("more", s.page().id());
        assertEquals("main", s.parentPage().id());
        assertFalse(s.openPage("nope"));
        s.next();
        s.back();
        assertEquals("main", s.page().id());
    }

    @Test
    void tabsSwitchWithinAStageAndResetOnStepChange() {
        Stage tabbed = Stage.builder("townstead")
                .tab(Page.of("general", "g", Element.toggle(HUNGER)))
                .tab(Page.of("peoples", "p", Element.link("more", "m")))
                .page(Page.of("more", "m", Element.toggle(GORE)))
                .build();
        assertEquals(List.of("general", "peoples"), tabbed.tabs().stream().map(Page::id).toList());
        assertEquals(List.of("main"), TIME.tabs().stream().map(Page::id).toList(), "a stage without tabs shows its first page as one");

        Session s = new Session(Flow.of(List.of(TIME, tabbed)), new Draft(SettingRegistry.build(List.of(TIME, tabbed)).registry(),
                Map.of(), Map.of(), Set.of()), false, "townstead");
        assertEquals("general", s.page().id());
        assertTrue(s.selectTab(1));
        assertEquals("peoples", s.page().id());
        assertTrue(s.openPage("more"));
        assertEquals("peoples", s.parentPage().id(), "a sub-page goes back to the tab it came from");
        assertFalse(s.selectTab(5));
        s.back();
        s.next();
        assertEquals(0, s.tab());
        assertEquals("general", s.page().id());
    }

    @Test
    void stylesMergeAcrossStagesAndReadBackFromTheDraft() {
        Map<String, Map<SettingKey<?>, Object>> styles = Styles.merged(ORDER);
        assertEquals(List.of(PlayStyle.FULL, PlayStyle.COZY, PlayStyle.HARD), List.copyOf(styles.keySet()));
        // Townstead comes first, so its gore=false wins Cozy over Bit of a Mess's gore=true.
        assertEquals(false, styles.get(PlayStyle.COZY).get(GORE));

        Draft draft = draft();
        assertEquals(PlayStyle.FULL, Styles.current(draft, styles), "the defaults happen to match Full");
        Styles.apply(draft, styles.get(PlayStyle.COZY));
        assertEquals(PlayStyle.COZY, Styles.current(draft, styles));
        assertEquals(2, draft.get(SPLASH));
        draft.set(SPLASH, 3);
        assertNull(Styles.current(draft, styles));
        assertEquals(PlayStyle.FULL, Styles.next(null, styles));
        assertEquals(PlayStyle.FULL, Styles.next(PlayStyle.HARD, styles));
    }

    @Test
    void wireRoundTrips() {
        Wire.Open open = new Wire.Open(true, Map.of("shared:gore", new JsonPrimitive(false)), Map.of("bitofamess:splash", new JsonPrimitive(3)),
                Set.of("bitofamess:splash"), List.of("abouttime", "townstead"), List.of("townstead"), null);
        Wire.Open back = Wire.decodeOpen(Wire.encode(open));
        assertEquals(open.firstRun(), back.firstRun());
        assertEquals(open.world(), back.world());
        assertEquals(open.pack(), back.pack());
        assertEquals(open.locked(), back.locked());
        assertEquals(open.order(), back.order());
        assertEquals(open.only(), back.only());
        assertNull(back.openAt());

        Wire.Open all = Wire.decodeOpen(Wire.encode(new Wire.Open(false, Map.of(), Map.of(), Set.of(), List.of(), null, "townstead")));
        assertNull(all.only());
        assertEquals("townstead", all.openAt());

        Wire.Save save = Wire.decodeSave(Wire.encode(new Wire.Save(Map.of("a:b", new JsonPrimitive(1)), List.of("a"))));
        assertEquals(List.of("a"), save.finished());
        assertEquals(new JsonPrimitive(1), save.world().get("a:b"));

        assertTrue(Wire.decodeSave("garbage").world().isEmpty());
        assertFalse(Wire.decodeOpen("[1,2]").firstRun());
    }
}
