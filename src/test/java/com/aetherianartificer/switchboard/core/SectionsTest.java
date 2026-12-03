package com.aetherianartificer.switchboard.core;

import com.aetherianartificer.switchboard.api.v1.Element;
import com.aetherianartificer.switchboard.api.v1.Page;
import com.aetherianartificer.switchboard.api.v1.Ranks;
import com.aetherianartificer.switchboard.api.v1.Stage;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SectionsTest {

    private static Stage stage(String id, int rank) {
        return Stage.builder(id).rank(rank).page(Page.of("main", "m", Element.text("x"))).build();
    }

    private static List<String> labels(List<Flow.Step> steps) {
        return Sections.rows(steps).stream().map(r -> r.heading() ? "[" + r.band() + "]" : steps.get(r.step()).id()).toList();
    }

    @Test
    void bandsSplitHalfwayBetweenTheNamedRanks() {
        assertEquals("time_and_world", Sections.of(Ranks.TIME_AND_WORLD));
        assertEquals("time_and_world", Sections.of(149));
        assertEquals("people", Sections.of(150));
        assertEquals("people", Sections.of(Ranks.PEOPLE));
        assertEquals("world_systems", Sections.of(Ranks.WORLD_SYSTEMS));
        assertEquals("conflict", Sections.of(Ranks.CONFLICT));
        assertEquals("flavor", Sections.of(Ranks.FLAVOR));
        assertEquals("other", Sections.of(Ranks.DEFAULT));
        assertEquals("time_and_world", Sections.of(-50));
    }

    @Test
    void headingsMarkWhereEachBandStarts() {
        List<Stage> order = List.of(stage("abouttime", Ranks.TIME_AND_WORLD), stage("letstalk", Ranks.PEOPLE),
                stage("townstead", Ranks.PEOPLE), stage("warstead", Ranks.CONFLICT));
        assertEquals(List.of("welcome", "[time_and_world]", "abouttime", "[people]", "letstalk", "townstead",
                "[conflict]", "warstead", "review"), labels(Flow.of(order)));
    }

    @Test
    void oneBandShowsNoHeadings() {
        List<Stage> order = List.of(stage("a", Ranks.PEOPLE), stage("b", Ranks.PEOPLE));
        assertEquals(List.of("welcome", "a", "b", "review"), labels(Flow.of(order)));
    }

    @Test
    void aConstraintThatPullsAModOutOfItsBandRepeatsTheHeading() {
        // b is People but must come after the conflict mod, so People appears again above it.
        List<Stage> order = List.of(stage("a", Ranks.PEOPLE), stage("w", Ranks.CONFLICT), stage("b", Ranks.PEOPLE));
        assertEquals(List.of("welcome", "[people]", "a", "[conflict]", "w", "[people]", "b", "review"), labels(Flow.of(order)));
    }
}
