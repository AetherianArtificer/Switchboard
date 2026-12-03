package com.aetherianartificer.switchboard.core;

import com.aetherianartificer.switchboard.api.v1.Condition;
import com.aetherianartificer.switchboard.api.v1.Element;
import com.aetherianartificer.switchboard.api.v1.Page;
import com.aetherianartificer.switchboard.api.v1.SettingKey;
import com.aetherianartificer.switchboard.api.v1.SettingType;
import com.aetherianartificer.switchboard.api.v1.Stage;
import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SettingsTest {
    static final SettingKey<Boolean> GORE = SettingKey.shared("gore", SettingType.bool(), true);
    static final SettingKey<Boolean> HUNGER = SettingKey.of("townstead:needs.hunger", SettingType.bool(), true);
    static final SettingKey<Integer> SPLASH = SettingKey.of("bitofamess:splash", SettingType.integer(0, 10), 5);
    static final SettingKey<Boolean> WARS = SettingKey.of("warstead:wars", SettingType.bool(), true);

    static Stage townstead() {
        return Stage.builder("townstead").page(Page.of("main", "t", Element.toggle(HUNGER), Element.toggle(GORE))).build();
    }

    static Stage mess() {
        return Stage.builder("bitofamess").page(Page.of("main", "m", Element.toggle(GORE), Element.slider(SPLASH))).build();
    }

    @AfterEach
    void clear() {
        ValueStore.clear();
    }

    @Test
    void typesRejectWhatDoesNotFit() {
        assertNull(SettingType.integer(0, 10).parse(new JsonPrimitive(11)));
        assertNull(SettingType.integer(0, 10).parse(new JsonPrimitive(2.5)));
        assertEquals(3, SettingType.integer(0, 10).parse(new JsonPrimitive(3)));
        assertNull(SettingType.bool().parse(new JsonPrimitive("true")));
        assertNull(SettingType.choice("a", "b").parse(new JsonPrimitive("c")));
        assertThrows(IllegalArgumentException.class, () -> SettingKey.of("Bad:Id", SettingType.bool(), true));
        assertThrows(IllegalArgumentException.class, () -> SettingKey.of("x:y", SettingType.integer(0, 1), 5));
    }

    @Test
    void sharedKeysBelongToTheFirstStageInOrder() {
        SettingRegistry registry = SettingRegistry.build(List.of(townstead(), mess())).registry();
        assertEquals("townstead", registry.owner("shared:gore"));
        assertEquals(List.of("townstead", "bitofamess"), registry.users("shared:gore"));
        registry = SettingRegistry.build(List.of(mess(), townstead())).registry();
        assertEquals("bitofamess", registry.owner("shared:gore"));
    }

    @Test
    void conflictingSharedTypesAndForeignNamespacesAreDropped() {
        SettingKey<Integer> goreAsNumber = SettingKey.shared("gore", SettingType.integer(0, 3), 1);
        Stage odd = Stage.builder("odd").settings(goreAsNumber, HUNGER).build();
        SettingRegistry.Result result = SettingRegistry.build(List.of(townstead(), odd));
        assertEquals(List.of("townstead"), result.registry().users("shared:gore"));
        assertEquals(2, result.warnings().size());
    }

    @Test
    void stagesCollectKeysFromTheirPagesAndDials() {
        Stage stage = Stage.builder("bitofamess").page(Page.of("main", "m",
                Element.dial("mess", "label", null,
                        Element.level("low", Map.of(SPLASH, 1)), Element.level("high", Map.of(SPLASH, 9, GORE, true))))).build();
        assertEquals(Set.of("bitofamess:splash", "shared:gore"), Set.copyOf(stage.settings().stream().map(SettingKey::id).toList()));
    }

    @Test
    void layersFollowLockThenWorldThenPack() {
        Map<String, JsonElement> pack = Map.of("a:x", new JsonPrimitive(1), "a:y", new JsonPrimitive(1));
        Map<String, JsonElement> world = Map.of("a:x", new JsonPrimitive(2), "a:y", new JsonPrimitive(2), "a:z", new JsonPrimitive(2));
        Map<String, JsonElement> out = Layers.effective(pack, Set.of("a:y"), world);
        assertEquals(new JsonPrimitive(2), out.get("a:x"));
        assertEquals(new JsonPrimitive(1), out.get("a:y"));
        assertEquals(new JsonPrimitive(2), out.get("a:z"));
        assertEquals(Layers.Source.LOCKED, Layers.sourceOf("a:y", pack, Set.of("a:y"), world));
        assertEquals(Layers.Source.WORLD, Layers.sourceOf("a:x", pack, Set.of(), world));
        assertEquals(Layers.Source.PACK, Layers.sourceOf("a:x", pack, Set.of(), Map.of()));
        assertEquals(Layers.Source.DEFAULT, Layers.sourceOf("a:q", pack, Set.of(), world));
    }

    @Test
    void valueStoreReadsOverridesAndTellsListenersWhatChanged() {
        SettingRegistry registry = SettingRegistry.build(List.of(townstead(), mess())).registry();
        List<Set<String>> heard = new ArrayList<>();
        ValueStore.listen(heard::add);
        assertTrue(ValueStore.get(GORE));
        ValueStore.apply(registry, Map.of("shared:gore", new JsonPrimitive(false), "nobody:knows", new JsonPrimitive(1),
                "bitofamess:splash", new JsonPrimitive(99)));
        assertFalse(ValueStore.get(GORE));
        assertEquals(5, ValueStore.get(SPLASH));
        assertEquals(Set.of("shared:gore"), heard.get(heard.size() - 1));
        int before = heard.size();
        ValueStore.apply(registry, Map.of("shared:gore", new JsonPrimitive(false)));
        assertEquals(before, heard.size());
    }

    @Test
    void draftIsSharedAcrossStagesAndRespectsLocks() {
        SettingRegistry registry = SettingRegistry.build(List.of(townstead(), mess(), Stage.builder("warstead").settings(WARS).build())).registry();
        Draft draft = new Draft(registry, Map.of(), Map.of("warstead:wars", new JsonPrimitive(false)), Set.of("warstead:wars"));
        int[] calls = {0};
        draft.onChange(() -> calls[0]++);

        // Townstead's step turns gore off; Bit of a Mess's step reads it off right away.
        assertEquals(Draft.Result.OK, draft.set(GORE, false));
        assertFalse(draft.get(GORE));
        assertEquals(Draft.Result.LOCKED, draft.set(WARS, true));
        assertFalse(draft.get(WARS));
        assertEquals(Draft.Result.INVALID, draft.setJson("bitofamess:splash", new JsonPrimitive(50)));
        assertEquals(Draft.Result.UNKNOWN, draft.setJson("nobody:knows", new JsonPrimitive(1)));
        assertEquals(1, calls[0]);
        assertEquals(Set.of("shared:gore"), draft.changed());

        Condition hideWhenNoGore = Condition.on(GORE);
        assertFalse(hideWhenNoGore.test(draft));
        draft.reset("shared:gore");
        assertTrue(hideWhenNoGore.test(draft));
        assertTrue(draft.changed().isEmpty());
    }

    @Test
    void dialsReadTheirLevelAndApplyIt() {
        Element.Dial dial = Element.dial("mess", "label", null,
                Element.level("low", Map.of(SPLASH, 1, GORE, false)), Element.level("high", Map.of(SPLASH, 9, GORE, true)));
        SettingRegistry registry = SettingRegistry.build(List.of(mess())).registry();
        Draft draft = new Draft(registry, Map.of(), Map.of(), Set.of());
        assertEquals(-1, dial.levelIn(draft));
        draft.applyLevel(dial, 1);
        assertEquals(1, dial.levelIn(draft));
        draft.set(SPLASH, 4);
        assertEquals(-1, dial.levelIn(draft));
    }
}
