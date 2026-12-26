package com.aetherianartificer.switchboard.core;

import com.aetherianartificer.switchboard.api.v1.Element;
import com.aetherianartificer.switchboard.api.v1.Page;
import com.aetherianartificer.switchboard.api.v1.SettingKey;
import com.aetherianartificer.switchboard.api.v1.SettingType;
import com.aetherianartificer.switchboard.api.v1.Stage;
import com.google.gson.JsonPrimitive;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FoundSettingsTest {
    /** Stands in for a mod's datapack categories: whatever is loaded when asked. */
    private final List<String> categories = new ArrayList<>(List.of("threat", "visitor"));

    private Stage stage() {
        SettingKey<Boolean> gossip = SettingKey.of("news:gossip", SettingType.bool(), true);
        return Stage.builder("news")
                .tab(Page.of("events", "news.events", Element.text("news.note"),
                        Element.found("categories", () -> categories.stream()
                                .<SettingKey<?>>map(c -> SettingKey.of("news:events." + c, SettingType.decimal(0, 3), 1.0)
                                        .named("news.category." + c, c.substring(0, 1).toUpperCase() + c.substring(1)))
                                .toList()),
                        Element.toggle(gossip)))
                .page(Page.of("more", "news.more"))
                .build();
    }

    @Test
    void foundSettingsBecomeRowsWhereTheySit() {
        Stage stage = stage();
        Expand.Found found = Expand.find(List.of(stage));
        Stage expanded = Expand.stage(stage, found.of("news"));
        List<Element> rows = expanded.page("events").elements();
        assertEquals(4, rows.size(), "the note, two sliders, the toggle");
        assertInstanceOf(Element.Text.class, rows.get(0));
        assertInstanceOf(Element.Slider.class, rows.get(1));
        assertEquals("news:events.visitor", Element.settingOf(rows.get(2)).id());
        assertInstanceOf(Element.Toggle.class, rows.get(3));
        assertEquals(List.of("events"), expanded.tabs().stream().map(Page::id).toList(), "tabs stay tabs");
        assertTrue(expanded.page("more") != null, "pages stay pages");
        SettingRegistry registry = SettingRegistry.build(List.of(expanded)).registry();
        assertTrue(registry.isKnown("news:events.threat") && registry.isKnown("news:gossip"));
        assertEquals(1.5, registry.parse("news:events.threat", new JsonPrimitive(1.5)));
    }

    @Test
    void aStageWithNothingFoundIsLeftAlone() {
        Stage plain = Stage.builder("plain").page(Page.of("main", "m", Element.text("x"))).build();
        assertSame(plain, Expand.stage(plain, Map.of()));
    }

    @Test
    void whatADatapackAddsShowsWhenAskedAgain() {
        Stage stage = stage();
        categories.add("fair");
        Stage expanded = Expand.stage(stage, Expand.find(List.of(stage)).of("news"));
        assertTrue(SettingRegistry.build(List.of(expanded)).registry().isKnown("news:events.fair"));
    }

    @Test
    void settingsOutsideTheStageAreRefused() {
        Stage stage = Stage.builder("news").page(Page.of("main", "m", Element.found("x", () -> List.of(
                SettingKey.of("other:thing", SettingType.bool(), true),
                SettingKey.of("news:thing", SettingType.choice(() -> List.of()), "a"),
                SettingKey.of("news:ok", SettingType.bool(), false))))).build();
        assertEquals(List.of("news:ok"), Expand.find(List.of(stage)).of("news").get("x").stream().map(SettingKey::id).toList());
    }

    @Test
    void foundSettingsTravelToTheWizardWithTheirNames() {
        Stage stage = stage();
        Expand.Found found = Expand.find(List.of(stage));
        Wire.Open open = Wire.decodeOpen(Wire.encode(new Wire.Open(false, Map.of("news:events.threat", new JsonPrimitive(0.5)),
                Map.of(), Set.of(), List.of("news"), null, null, Map.of(), found)));
        Stage rebuilt = Expand.stage(stage, open.found().of("news"));
        SettingKey<?> threat = Element.settingOf(rebuilt.page("events").elements().get(1));
        assertEquals("news:events.threat", threat.id());
        assertEquals(SettingType.decimal(0, 3), threat.type());
        assertEquals(1.0, threat.fallback());
        assertEquals("news.category.threat", threat.labelKey());
        assertEquals("Threat", threat.name());
        Draft draft = new Draft(SettingRegistry.build(List.of(rebuilt)).registry(), open.world(), open.pack(), open.locked());
        assertEquals(0.5, draft.get(threat), "the world's value reads back");
    }

    @Test
    void aKeyWithoutANameKeepsItsUsualLabel() {
        SettingKey<Boolean> key = SettingKey.of("news:gossip", SettingType.bool(), true);
        assertEquals("news.switchboard.gossip", key.labelKey());
        assertNull(key.name());
        assertEquals("news.switchboard.gossip", key.named(null, "Gossip").labelKey());
    }
}
