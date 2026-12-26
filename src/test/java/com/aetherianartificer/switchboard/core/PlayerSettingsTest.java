package com.aetherianartificer.switchboard.core;

import com.aetherianartificer.switchboard.api.v1.Choices;
import com.aetherianartificer.switchboard.api.v1.Element;
import com.aetherianartificer.switchboard.api.v1.Page;
import com.aetherianartificer.switchboard.api.v1.SettingKey;
import com.aetherianartificer.switchboard.api.v1.SettingType;
import com.aetherianartificer.switchboard.api.v1.Stage;
import com.aetherianartificer.switchboard.api.v1.Switchboard;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlayerSettingsTest {
    @TempDir Path dir;

    private final AtomicReference<String> config = new AtomicReference<>("mod:gone");
    private final AtomicInteger saves = new AtomicInteger();
    private final SettingKey<String> theme = SettingKey.player("mod:theme",
            SettingType.choice(() -> List.of(Choices.Option.of("auto"), Choices.Option.of("mod:a").withImage("mod:a.png"))),
            "auto", config::get, config::set);
    private final SettingKey<Boolean> motion = SettingKey.player("mod:motion", SettingType.bool(), true);

    @BeforeEach
    void setUp() {
        PlayerSettings.resetForTests();
        PlayerStore.load(dir.resolve("player.json"));
        Switchboard.registerPlayer(Stage.builder("mod").onSave(saves::incrementAndGet)
                .page(Page.of("main", "t", Element.gallery(theme), Element.toggle(motion))).build());
    }

    @Test
    void sharedThemeIsFirstAndDoesNotOverwriteAModOverride() {
        var calls=new java.util.concurrent.atomic.AtomicInteger();
        com.aetherianartificer.switchboard.api.v1.PlayerThemes.register("mod", () -> {
            calls.incrementAndGet();
            return List.of(Choices.Option.of("mod:night"));
        });
        var session=PlayerSettings.open(null);
        assertEquals("appearance",session.steps().get(0).stage().id());
        @SuppressWarnings("unchecked")
        var shared=(SettingKey<String>)session.draft().registry().key("appearance:theme");
        session.draft().set(shared,"mod:night");
        PlayerSettings.save(session);
        PlayerStore.load(dir.resolve("player.json"));
        int before=calls.get();
        for (int frame=0;frame<500;frame++)
            assertEquals("mod:night",com.aetherianartificer.switchboard.api.v1.PlayerThemes.current());
        assertEquals(before,calls.get());
        assertEquals("mod:gone",config.get());
    }

    @Test
    void storedSettingsSurviveARestart() {
        Session session = PlayerSettings.open("mod");
        session.draft().set(motion, false);
        assertTrue(Switchboard.get(motion), "nothing changes until it is saved");
        PlayerSettings.save(session);
        assertFalse(Switchboard.get(motion));
        PlayerStore.load(dir.resolve("player.json"));
        assertFalse(Switchboard.get(motion));
        assertEquals(1, saves.get());
    }

    @Test
    void anUnshowableValueIsOnlyOverwrittenWhenChanged() {
        Session session = PlayerSettings.open("mod");
        assertEquals("auto", session.draft().get(theme));
        session.draft().set(motion, false);
        PlayerSettings.save(session);
        assertEquals("mod:gone", config.get());
        session = PlayerSettings.open("mod");
        session.draft().set(theme, "mod:a");
        PlayerSettings.save(session);
        assertEquals("mod:a", config.get());
    }

    @Test
    void savingNothingWritesNothing() {
        PlayerSettings.save(PlayerSettings.open(null));
        assertEquals(0, saves.get());
        assertFalse(Files.exists(dir.resolve("player.json")));
    }

    @Test
    void defaultsGoBackToTheDefaultNotTheSavedValue() {
        config.set("mod:a");
        Session session = PlayerSettings.open("mod");
        session.draft().reset("mod:theme");
        assertEquals("auto", session.draft().get(theme));
        session.draft().revert("mod:theme");
        assertEquals("mod:a", session.draft().get(theme));
    }

    @Test
    void optionsComeFromTheClientWithTheirImages() {
        var options = PlayerSettings.open("mod").draft().options(theme);
        assertEquals(List.of("auto", "mod:a"), options.stream().map(Choices.Option::id).toList());
        assertEquals("mod:a.png", options.get(1).image());
        assertNull(PlayerSettings.open("missing"));
    }

    @Test
    void playerAndWorldSettingsDoNotMix() {
        SettingKey<Boolean> world = SettingKey.of("mod:world", SettingType.bool(), true);
        assertThrows(IllegalArgumentException.class, () -> Switchboard.register(Stage.builder("mod").settings(motion).build()));
        assertThrows(IllegalArgumentException.class, () -> Switchboard.registerPlayer(Stage.builder("mod").settings(world).build()));
        assertThrows(IllegalArgumentException.class, () -> SettingKey.player("shared:x", SettingType.bool(), true));
    }

    @Test
    void newElementsAreFoundBySearchAndCollected() {
        SettingKey<String> a = SettingKey.of("w:a", SettingType.choice("x", "y"), "x");
        SettingKey<String> b = SettingKey.of("w:b", SettingType.choice("x", "y"), "x");
        Stage stage = Stage.builder("w").page(Page.of("main", "t", Element.segmented(a), Element.dropdown(b),
                Element.preview(40, (g, area, view) -> {}), Element.action("go", "go", view -> {}).saving())).build();
        assertEquals(List.of(a, b), stage.settings());
        assertNotNull(Locate.find(stage, "w:b"));
    }

    @Test
    void imagesTravelToTheClient() {
        Wire.Open open = new Wire.Open(false, Map.of(), Map.of(), Set.of(), List.of(), null, null,
                Map.of("w:a", List.of(Choices.Option.of("x").withImage("w:x.png"), Choices.Option.of("y"))));
        var back = Wire.decodeOpen(Wire.encode(open)).choices().get("w:a");
        assertEquals("w:x.png", back.get(0).image());
        assertNull(back.get(1).image());
    }
}
