package com.aetherianartificer.switchboard.core;

import com.aetherianartificer.switchboard.api.v1.SettingKey;
import com.aetherianartificer.switchboard.api.v1.SettingType;
import com.aetherianartificer.switchboard.api.v1.Stage;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PackFileTest {

    @Test
    void readsEverySection() {
        PackFile.Parsed parsed = PackFile.parse("""
                {
                  "values": { "townstead:needs.hunger": false, "shared:gore": false },
                  "locked": [ "shared:gore" ],
                  "showOnNewWorld": false,
                  "stages": { "warstead": { "rank": 150 }, "merriment": { "hidden": true } }
                }""");
        assertTrue(parsed.warnings().isEmpty());
        PackFile.Pack pack = parsed.pack();
        assertEquals(2, pack.values().size());
        assertTrue(pack.isLocked("shared:gore"));
        assertFalse(pack.showOnNewWorld());
        assertEquals(Map.of("warstead", 150), pack.ranks());
        assertEquals(Set.of("merriment"), pack.hidden());
    }

    @Test
    void brokenFilesAreEmptyWithAWarning() {
        PackFile.Parsed parsed = PackFile.parse("{ not json");
        assertSame(PackFile.Pack.EMPTY, parsed.pack());
        assertEquals(1, parsed.warnings().size());
        assertSame(PackFile.Pack.EMPTY, PackFile.parse("[]").pack());
    }

    @Test
    void validationDropsUnknownAndInvalidValues() {
        SettingKey<Integer> splash = SettingKey.of("bitofamess:splash", SettingType.integer(0, 10), 5);
        SettingRegistry registry = SettingRegistry.build(List.of(Stage.builder("bitofamess").settings(splash).build())).registry();
        PackFile.Parsed parsed = PackFile.parse("""
                { "values": { "bitofamess:splash": 3, "bitofamess:other": 1 }, "locked": [ "nobody:knows" ],
                  "stages": { "x": { "rank": 1.5 } } }""");
        assertEquals(1, parsed.warnings().size());
        PackFile.Parsed valid = parsed.pack().validated(registry);
        assertEquals(Set.of("bitofamess:splash"), valid.pack().values().keySet());
        assertEquals(2, valid.warnings().size());
    }
}
