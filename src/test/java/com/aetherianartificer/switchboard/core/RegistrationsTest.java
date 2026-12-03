package com.aetherianartificer.switchboard.core;

import com.aetherianartificer.switchboard.api.v1.Element;
import com.aetherianartificer.switchboard.api.v1.Page;
import com.aetherianartificer.switchboard.api.v1.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RegistrationsTest {

    @AfterEach
    void reset() {
        Registrations.resetForTests();
    }

    private static Stage stage(String id, String title) {
        return Stage.builder(id).title(title).page(Page.of("main", "m", Element.text("x"))).build();
    }

    @Test
    void standInsNeverHideARealStageWhateverTheLoadOrder() {
        // The demo registers first, as it does when Switchboard loads before the mod.
        Registrations.addStandIn(stage("abouttime", "demo"));
        Registrations.addStandIn(stage("warstead", "demo"));
        Registrations.add(stage("abouttime", "real"));
        List<Stage> stages = Registrations.freeze();
        assertEquals(2, stages.size());
        assertEquals("real", stages.stream().filter(s -> s.id().equals("abouttime")).findFirst().orElseThrow().titleKey());
        assertEquals("demo", stages.stream().filter(s -> s.id().equals("warstead")).findFirst().orElseThrow().titleKey());
    }

    @Test
    void standInsAfterFreezingAreIgnored() {
        Registrations.freeze();
        Registrations.addStandIn(stage("late", "demo"));
        assertEquals(List.of(), Registrations.all());
    }
}
