package com.aetherianartificer.switchboard.api.v1;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class StageIconTest {

    @Test
    void iconIsATexturePathOrNothing() {
        assertEquals("townstead:textures/gui/icon.png", Stage.builder("townstead").icon("townstead:textures/gui/icon.png").build().icon());
        assertNull(Stage.builder("plain").build().icon(), "no icon means an empty slot");
        assertThrows(IllegalArgumentException.class, () -> Stage.builder("bad").icon("Not A Path"));
        assertThrows(IllegalArgumentException.class, () -> Stage.builder("bad").icon("textures/no_namespace.png"));
    }
}
