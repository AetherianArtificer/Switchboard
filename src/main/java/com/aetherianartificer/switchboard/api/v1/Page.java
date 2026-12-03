package com.aetherianartificer.switchboard.api.v1;

import java.util.List;

/** A screen inside a stage. A stage's first page is where the stepper lands; others are reached by {@link Element.Link}. */
public record Page(String id, String titleKey, List<Element> elements) {
    public Page {
        if (id == null || id.isBlank()) throw new IllegalArgumentException("page id is blank");
        elements = List.copyOf(elements);
    }

    public static Page of(String id, String titleKey, Element... elements) {
        return new Page(id, titleKey, List.of(elements));
    }
}
