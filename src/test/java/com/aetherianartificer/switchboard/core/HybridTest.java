package com.aetherianartificer.switchboard.core;

import com.aetherianartificer.switchboard.api.v1.Condition;
import com.aetherianartificer.switchboard.api.v1.Element;
import com.aetherianartificer.switchboard.api.v1.Page;
import com.aetherianartificer.switchboard.api.v1.Ranks;
import com.aetherianartificer.switchboard.api.v1.SettingKey;
import com.aetherianartificer.switchboard.api.v1.SettingType;
import com.aetherianartificer.switchboard.api.v1.Stage;
import com.aetherianartificer.switchboard.api.v1.Topics;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HybridTest {
    static final SettingKey<Boolean> SEASONS = SettingKey.shared("seasons", SettingType.bool(), true);
    static final SettingKey<Boolean> GORE = SettingKey.shared("gore", SettingType.bool(), true);
    static final SettingKey<Boolean> HUNGER = SettingKey.of("townstead:needs.hunger", SettingType.bool(), true);
    static final SettingKey<Integer> DAYS = SettingKey.of("abouttime:day_length", SettingType.integer(10, 120), 20);

    static final Stage TIME = Stage.builder("abouttime").rank(Ranks.TIME_AND_WORLD)
            .page(Page.of("main", "t", Element.toggle(SEASONS), Element.slider(DAYS))).build();
    static final Stage TOWN = Stage.builder("townstead").rank(Ranks.PEOPLE)
            .page(Page.of("main", "t", Element.toggle(HUNGER), Element.toggle(GORE), Element.toggle(SEASONS))).build();

    @AfterEach
    void reset() {
        Hooks.setModLoaded(id -> false);
    }

    private static List<String> ids(List<Flow.Step> steps) {
        return steps.stream().map(Flow.Step::id).toList();
    }

    @Test
    void worldBasicsGathersEverySharedSettingOnce() {
        Stage basics = Basics.of(List.of(TIME, TOWN));
        assertEquals(List.of("shared:seasons", "shared:gore"), basics.settings().stream().map(SettingKey::id).toList());
        assertNull(Basics.of(List.of(Stage.builder("plain").page(Page.of("m", "m", Element.toggle(HUNGER))).build())));
    }

    @Test
    void worldBasicsComesRightAfterWelcomeAndOwnsTheSharedSettings() {
        List<Flow.Step> steps = Flow.of(List.of(TIME, TOWN));
        assertEquals(List.of("welcome", Basics.ID, "abouttime", "townstead", "review"), ids(steps));
        // A single mod gets no Welcome, so no World Basics either.
        assertEquals(List.of("abouttime"), ids(Flow.of(List.of(TIME))));
        // First in the wizard, so it is where Seasons is edited; the mods show it read-only.
        Session s = new Session(steps, new Draft(SettingRegistry.build(List.of(TIME, TOWN)).registry(), Map.of(), Map.of(), Set.of()), false, null);
        assertTrue(s.goToSetting(Basics.ID, "shared:seasons"));
        assertEquals(Basics.ID, s.step().id());
    }

    @Test
    void topicsChooseTheHeadingAndRankStillOrders() {
        Stage tales = Stage.builder("tales").rank(Ranks.FLAVOR).topic(Topics.PEOPLE)
                .page(Page.of("m", "m", Element.text("x"))).build();
        assertEquals("people", Sections.bandOf(tales));
        assertEquals("time_and_world", Sections.bandOf(TIME));
        assertNull(Sections.bandOf(Basics.of(List.of(TIME, TOWN))), "World Basics sits outside any heading");
        List<String> rows = Sections.rows(Flow.of(List.of(TIME, TOWN, tales))).stream()
                .map(r -> r.heading() ? "[" + r.band() + "]" : String.valueOf(r.step())).toList();
        assertEquals(List.of("0", "1", "[time_and_world]", "2", "[people]", "3", "4", "5"), rows);
    }

    @Test
    void searchFindsSettingsByNameIdOrModAndOnlyOnce() {
        List<Flow.Step> steps = Flow.of(List.of(TIME, TOWN));
        var byName = SettingSearch.find(steps, "hunger", k -> k.path(), Stage::id, 10);
        assertEquals(List.of(new SettingSearch.Hit("townstead", "townstead:needs.hunger")), byName);
        // Shared: found once, under World Basics, which owns it.
        var shared = SettingSearch.find(steps, "seasons", k -> k.path(), Stage::id, 10);
        assertEquals(List.of(new SettingSearch.Hit(Basics.ID, "shared:seasons")), shared);
        // Every word must match.
        assertEquals(1, SettingSearch.find(steps, "abouttime day", k -> k.path(), Stage::id, 10).size());
        assertTrue(SettingSearch.find(steps, "   ", k -> k.path(), Stage::id, 10).isEmpty());
    }

    @Test
    void modLoadedAsksTheLoader() {
        Condition vampirism = Condition.modLoaded("vampirism");
        assertFalse(vampirism.test(null));
        Hooks.setModLoaded("vampirism"::equals);
        assertTrue(vampirism.test(null));
    }
}
