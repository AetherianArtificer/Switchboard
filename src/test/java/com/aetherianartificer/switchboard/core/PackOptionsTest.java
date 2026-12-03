package com.aetherianartificer.switchboard.core;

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
import static org.junit.jupiter.api.Assertions.assertTrue;

class PackOptionsTest {

    @Test
    void readsSkipAndNewMods() {
        PackFile.Parsed parsed = PackFile.parse("""
                { "newMods": "skip",
                  "stages": { "letstalk": { "skip": true }, "merriment": { "hidden": true, "skip": false } } }""");
        assertTrue(parsed.warnings().isEmpty());
        assertEquals(PackFile.NewMods.SKIP, parsed.pack().newMods());
        assertEquals(Set.of("letstalk"), parsed.pack().skipped());
        assertEquals(Set.of("merriment"), parsed.pack().hidden());
    }

    @Test
    void newModsDefaultsToPromptAndRejectsNonsense() {
        assertEquals(PackFile.NewMods.PROMPT, PackFile.parse("{}").pack().newMods());
        PackFile.Parsed bad = PackFile.parse("{ \"newMods\": \"sometimes\" }");
        assertEquals(PackFile.NewMods.PROMPT, bad.pack().newMods());
        assertEquals(1, bad.warnings().size());
    }

    @Test
    void hiddenStagesKeepTheirSettingsAndPackValues() {
        // Ordering no longer drops hidden stages; the server leaves them out of the wizard only.
        SettingKey<Boolean> festivals = SettingKey.of("merriment:festivals", SettingType.bool(), true);
        Stage merriment = Stage.builder("merriment").settings(festivals).build();
        PackFile.Pack pack = PackFile.parse("{ \"values\": { \"merriment:festivals\": false }, \"stages\": { \"merriment\": { \"hidden\": true } } }").pack();
        List<Stage> order = StageOrder.sort(List.of(merriment), pack.ranks(), Set.of()).order();
        SettingRegistry registry = SettingRegistry.build(order).registry();
        PackFile.Parsed valid = pack.validated(registry);
        assertTrue(valid.warnings().isEmpty(), "the hidden stage's value is still known: " + valid.warnings());
        assertEquals(new JsonPrimitive(false), valid.pack().values().get("merriment:festivals"));
    }

    @Test
    void exportRoundTripsThroughParse() {
        PackFile.Pack pack = PackFile.parse("""
                { "locked": [ "shared:gore" ], "showOnNewWorld": false, "newMods": "open",
                  "stages": { "warstead": { "rank": 150 }, "merriment": { "hidden": true }, "letstalk": { "skip": true } } }""").pack();
        String text = PackFile.export(pack, Map.of("shared:gore", new JsonPrimitive(false), "townstead:pace", new JsonPrimitive("slow")));
        PackFile.Parsed back = PackFile.parse(text);
        assertTrue(back.warnings().isEmpty());
        assertEquals(Map.of("shared:gore", new JsonPrimitive(false), "townstead:pace", new JsonPrimitive("slow")), back.pack().values());
        assertEquals(pack.locked(), back.pack().locked());
        assertFalse(back.pack().showOnNewWorld());
        assertEquals(PackFile.NewMods.OPEN, back.pack().newMods());
        assertEquals(Map.of("warstead", 150), back.pack().ranks());
        assertEquals(Set.of("merriment"), back.pack().hidden());
        assertEquals(Set.of("letstalk"), back.pack().skipped());
    }
}
