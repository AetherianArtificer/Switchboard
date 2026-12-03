package com.aetherianartificer.switchboard.core;

import com.aetherianartificer.switchboard.api.v1.Element;
import com.aetherianartificer.switchboard.api.v1.Page;
import com.aetherianartificer.switchboard.api.v1.SettingKey;
import com.aetherianartificer.switchboard.api.v1.SettingType;
import com.aetherianartificer.switchboard.api.v1.Stage;
import com.aetherianartificer.switchboard.api.v1.Switchboard;
import com.aetherianartificer.switchboard.api.v1.WorldSetup;
import com.google.gson.JsonElement;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HooksTest {

    @Test
    void openOverMatchesOnlyAllowedScreensAndSurvivesABadTest() {
        record Destiny() {}
        record Other() {}
        Switchboard.openOver(screen -> { throw new IllegalStateException("broken mod"); });
        assertFalse(Hooks.mayOpenOver(new Destiny()));
        Switchboard.openOver(screen -> screen instanceof Destiny);
        assertTrue(Hooks.mayOpenOver(new Destiny()));
        assertFalse(Hooks.mayOpenOver(new Other()));
    }

    @Test
    void worldStartListenersAllRunEvenWhenOneFails() {
        List<String> ran = new ArrayList<>();
        Switchboard.onWorldStart(world -> { throw new IllegalStateException("broken mod"); });
        Switchboard.onWorldStart(world -> ran.add(world.isFirstLoad() ? "first" : "again"));
        Hooks.worldStarted(new WorldSetup() {
            @Override public Map<String, JsonElement> values() { return Map.of(); }
            @Override public Result set(String settingId, JsonElement value) { return Result.UNKNOWN; }
            @Override public Result reset(String settingId) { return Result.UNKNOWN; }
            @Override public boolean isSetUp(String stageId) { return false; }
            @Override public void markSetUp(String stageId) {}
            @Override public boolean isFirstLoad() { return true; }
        });
        assertEquals(List.of("first"), ran);
    }

    @Test
    void noWorldMeansEmpty() {
        assertTrue(Switchboard.world().isEmpty());
    }

    @Test
    void fieldsCountAsTheStagesSettings() {
        SettingKey<String> motto = SettingKey.of("merriment:motto", SettingType.text(40), "hi");
        Stage stage = Stage.builder("merriment").page(Page.of("main", "m", Element.field(motto))).build();
        assertEquals(List.of("merriment:motto"), stage.settings().stream().map(SettingKey::id).toList());
    }
}
