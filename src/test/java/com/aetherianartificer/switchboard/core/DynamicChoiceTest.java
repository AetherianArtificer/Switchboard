package com.aetherianartificer.switchboard.core;

import com.aetherianartificer.switchboard.api.v1.Choices;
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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DynamicChoiceTest {

    @Test
    void acceptsAnyIdUntilOptionsAreKnownThenOnlyThose() {
        List<Choices.Option> loaded = new ArrayList<>();
        SettingType<String> type = SettingType.choice(() -> loaded);
        assertTrue(type.accepts("mypack:anything"), "nothing loaded yet: any id survives");
        loaded.add(Choices.Option.of("abouttime:default", null, "Gregorian"));
        loaded.add(Choices.Option.of("mypack:harvest_moon"));
        assertTrue(type.accepts("mypack:harvest_moon"));
        assertFalse(type.accepts("mypack:gone"));
        assertNull(type.parse(new JsonPrimitive("")));
        assertNull(type.parse(new JsonPrimitive(3)));
    }

    @Test
    void aSourceThatThrowsCountsAsNotLoadedYet() {
        SettingType<String> type = SettingType.choice(() -> { throw new IllegalStateException("datapacks not loaded"); });
        assertTrue(type.accepts("mypack:calendar"));
    }

    @Test
    void foundOptionsTravelToTheWizardAndKeepTheCurrentValue() {
        SettingKey<String> calendar = SettingKey.of("abouttime:calendar",
                SettingType.choice(() -> List.of()), "auto");
        Stage stage = Stage.builder("abouttime").page(Page.of("main", "m", Element.cycle(calendar))).build();
        Wire.Open open = Wire.decodeOpen(Wire.encode(new Wire.Open(false, Map.of("abouttime:calendar", new JsonPrimitive("old:gone")),
                Map.of(), Set.of(), List.of("abouttime"), null, null,
                Map.of("abouttime:calendar", List.of(Choices.Option.of("auto", "abouttime.calendar.auto", "Auto"),
                        Choices.Option.of("mypack:harvest_moon", null, "Harvest Moon"))))));
        assertEquals("Harvest Moon", open.choices().get("abouttime:calendar").get(1).name());
        assertEquals("abouttime.calendar.auto", open.choices().get("abouttime:calendar").get(0).nameKey());

        Draft draft = new Draft(SettingRegistry.build(List.of(stage)).registry(), open.world(), open.pack(), open.locked());
        draft.setFoundChoices(open.choices());
        List<String> ids = draft.options(calendar).stream().map(Choices.Option::id).toList();
        // The world's value stays offered even though its datapack is gone.
        assertEquals(List.of("auto", "mypack:harvest_moon", "old:gone"), ids);
    }

    @Test
    void fixedChoicesStillListTheirOwnOptions() {
        SettingKey<String> pace = SettingKey.of("townstead:pace", SettingType.choice("slow", "normal"), "normal");
        Stage stage = Stage.builder("townstead").page(Page.of("main", "m", Element.cycle(pace))).build();
        Draft draft = new Draft(SettingRegistry.build(List.of(stage)).registry(), Map.of(), Map.of(), Set.of());
        assertEquals(List.of("slow", "normal"), draft.options(pace).stream().map(Choices.Option::id).toList());
    }
}
