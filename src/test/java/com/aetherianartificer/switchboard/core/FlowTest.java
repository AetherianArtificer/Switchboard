package com.aetherianartificer.switchboard.core;

import com.aetherianartificer.switchboard.api.v1.Element;
import com.aetherianartificer.switchboard.api.v1.Page;
import com.aetherianartificer.switchboard.api.v1.Stage;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FlowTest {

    private static Stage withPage(String id) {
        return Stage.builder(id).page(Page.of("main", id, Element.text("x"))).build();
    }

    private static List<String> ids(List<Flow.Step> steps) {
        return steps.stream().map(Flow.Step::id).toList();
    }

    @Test
    void noStagesNoWizard() {
        assertTrue(Flow.of(List.of()).isEmpty());
        assertTrue(Flow.of(List.of(Stage.builder("settingsonly").build())).isEmpty());
    }

    @Test
    void oneStageIsJustThatStage() {
        assertEquals(List.of("townstead"), ids(Flow.of(List.of(withPage("townstead")))));
    }

    @Test
    void severalStagesGetWelcomeAndReview() {
        assertEquals(List.of("welcome", "abouttime", "townstead", "review"),
                ids(Flow.of(List.of(withPage("abouttime"), withPage("townstead"), Stage.builder("quiet").build()))));
    }

    @Test
    void aWorldThatGainedAModOnlySetsUpTheNewOne() {
        List<Stage> order = List.of(withPage("abouttime"), withPage("townstead"), withPage("warstead"));
        List<String> pending = Flow.pending(order, Set.of("abouttime", "townstead"));
        assertEquals(List.of("warstead"), pending);
        assertEquals(List.of("warstead"), ids(Flow.of(order, pending)));
    }

    @Test
    void stepperShowsEverythingWhenItFits() {
        StepperWindow w = StepperWindow.of(7, 3, 7);
        assertTrue(w.shown());
        assertEquals(0, w.from());
        assertEquals(7, w.to());
        assertFalse(w.moreBefore() || w.moreAfter());
    }

    @Test
    void stepperHidesForASingleStep() {
        assertFalse(StepperWindow.of(1, 0, 7).shown());
        assertFalse(StepperWindow.of(0, 0, 7).shown());
    }

    @Test
    void stepperSlidesOverAHundredSteps() {
        StepperWindow start = StepperWindow.of(102, 0, 5);
        assertEquals(0, start.from());
        assertFalse(start.moreBefore());
        assertTrue(start.moreAfter());

        StepperWindow middle = StepperWindow.of(102, 50, 5);
        assertEquals(48, middle.from());
        assertEquals(53, middle.to());
        assertTrue(middle.moreBefore() && middle.moreAfter());

        StepperWindow end = StepperWindow.of(102, 101, 5);
        assertEquals(97, end.from());
        assertEquals(102, end.to());
        assertFalse(end.moreAfter());

        List<Integer> seen = new ArrayList<>();
        for (int i = 0; i < 102; i++) {
            StepperWindow w = StepperWindow.of(102, i, 5);
            assertTrue(i >= w.from() && i < w.to(), "step " + i + " is inside its window");
            seen.add(w.to() - w.from());
        }
        assertTrue(seen.stream().allMatch(n -> n == 5));
    }
}
