package com.aetherianartificer.switchboard.core;

import com.aetherianartificer.switchboard.api.v1.Element;
import com.aetherianartificer.switchboard.api.v1.Page;
import com.aetherianartificer.switchboard.api.v1.SettingKey;
import com.aetherianartificer.switchboard.api.v1.SettingType;
import com.aetherianartificer.switchboard.api.v1.Stage;
import com.google.gson.JsonPrimitive;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReviewTest {
    static final SettingKey<Boolean> HUNGER = SettingKey.of("townstead:hunger", SettingType.bool(), true);
    static final SettingKey<String> PACE = SettingKey.of("townstead:pace", SettingType.choice("slow", "normal"), "normal");
    static final SettingKey<Boolean> ROOTS = SettingKey.of("townstead:roots", SettingType.bool(), true);
    static final SettingKey<Boolean> DEEP = SettingKey.of("townstead:deep", SettingType.bool(), true);
    static final SettingKey<Boolean> HIDDEN = SettingKey.of("townstead:hidden", SettingType.bool(), true);

    static final Stage TOWN = Stage.builder("townstead")
            .tab(Page.of("general", "g", Element.dial("needs", "n", "needs",
                    Element.level("on", Map.of(HUNGER, true)), Element.level("off", Map.of(HUNGER, false)))))
            .tab(Page.of("peoples", "p", Element.toggle(ROOTS), Element.link("roots", "r")))
            .page(Page.of("needs", "n", Element.cycle(PACE)))
            .page(Page.of("roots", "r", Element.link("deeper", "d")))
            .page(Page.of("deeper", "d", Element.toggle(DEEP)))
            .settings(HIDDEN)
            .build();

    @Test
    void findsTheTabAndSubPagesThatLeadToASetting() {
        assertEquals(new Locate.Spot(0, List.of()), Locate.find(TOWN, "townstead:hunger"), "set by a dial on the tab");
        assertEquals(new Locate.Spot(0, List.of("needs")), Locate.find(TOWN, "townstead:pace"), "behind the dial's dots");
        assertEquals(new Locate.Spot(1, List.of()), Locate.find(TOWN, "townstead:roots"));
        assertEquals(new Locate.Spot(1, List.of("roots", "deeper")), Locate.find(TOWN, "townstead:deep"));
        assertNull(Locate.find(TOWN, "townstead:hidden"), "declared but on no page");
    }

    @Test
    void reviewJumpsStraightToTheSettingsPage() {
        Draft draft = new Draft(SettingRegistry.build(List.of(TOWN)).registry(), Map.of(), Map.of(), Set.of());
        Session s = new Session(Flow.of(List.of(TOWN)), draft, false, null);
        assertTrue(s.goToSetting("townstead", "townstead:deep"));
        assertEquals(1, s.tab());
        assertEquals("deeper", s.page().id());
        assertEquals("roots", s.parentPage().id());
    }

    @Test
    void undoPutsBackTheValueTheWorldOpenedWith() {
        Draft draft = new Draft(SettingRegistry.build(List.of(TOWN)).registry(),
                Map.of("townstead:pace", new JsonPrimitive("slow")), Map.of(), Set.of());
        draft.set(PACE, "normal");
        draft.set(ROOTS, false);
        assertEquals(Set.of("townstead:pace", "townstead:roots"), draft.changed());
        draft.revert("townstead:pace");
        assertEquals("slow", draft.get(PACE), "back to the world's own value, not the default");
        assertEquals(Set.of("townstead:roots"), draft.changed());
        draft.set(HUNGER, false);
        draft.revertAll();
        assertTrue(draft.changed().isEmpty());
        assertEquals(Map.of("townstead:pace", new JsonPrimitive("slow")), draft.worldValues());
    }
}
