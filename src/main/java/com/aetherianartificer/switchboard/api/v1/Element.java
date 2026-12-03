package com.aetherianartificer.switchboard.api.v1;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * One row on a wizard page. Pages are built only from these, and Switchboard draws them, so every
 * mod's stage looks and behaves the same. Each element can be hidden by a {@link Condition}.
 */
public sealed interface Element {

    /** When this element shows. */
    Condition visible();

    /** An ON/OFF button. */
    record Toggle(SettingKey<Boolean> key, Condition visible) implements Element {
        public Toggle when(Condition c) { return new Toggle(key, c); }
    }

    /** A button that cycles through a choice's options. */
    record Cycle(SettingKey<String> key, Condition visible) implements Element {
        public Cycle when(Condition c) { return new Cycle(key, c); }
    }

    /**
     * A typed-in value, for text and for anything a button cannot pick: the entry turns red while it does
     * not fit the setting's type and is kept once it does.
     */
    record Field(SettingKey<?> key, Condition visible) implements Element {
        public Field when(Condition c) { return new Field(key, c); }
    }

    /** A slider over a number's range; a range too wide to slide shows {@code < value >} arrows instead (Shift steps finer). */
    record Slider(SettingKey<? extends Number> key, Condition visible) implements Element {
        public Slider when(Condition c) { return new Slider(key, c); }
    }

    /** A line of explanation, by translation key. */
    record Text(String translationKey, Condition visible) implements Element {
        public Text when(Condition c) { return new Text(translationKey, c); }
    }

    /** A full-width button that opens another page of the same stage. */
    record Link(String pageId, String labelKey, Condition visible) implements Element {
        public Link when(Condition c) { return new Link(pageId, labelKey, c); }
    }

    /**
     * A broad dial: each level is a bundle of values. It shows the level matching the draft, or Custom,
     * and stores nothing of its own. {@code detailsPage} (may be null) is opened by its "..." button.
     */
    record Dial(String id, String labelKey, List<Level> levels, String detailsPage, Condition visible) implements Element {
        public Dial {
            levels = List.copyOf(levels);
            if (levels.isEmpty()) throw new IllegalArgumentException("dial " + id + " has no levels");
        }

        public Dial when(Condition c) { return new Dial(id, labelKey, levels, detailsPage, c); }

        /** The first level whose values all match, or -1 for Custom. */
        public int levelIn(SettingView view) {
            for (int i = 0; i < levels.size(); i++) {
                boolean match = true;
                for (Map.Entry<SettingKey<?>, Object> e : levels.get(i).values().entrySet()) {
                    if (!Objects.equals(view.get(e.getKey()), e.getValue())) {
                        match = false;
                        break;
                    }
                }
                if (match) return i;
            }
            return -1;
        }
    }

    record Level(String nameKey, Map<SettingKey<?>, Object> values) {
        public Level {
            values = Map.copyOf(values);
            for (Map.Entry<SettingKey<?>, Object> e : values.entrySet()) {
                if (!e.getKey().type().accepts(e.getValue())) {
                    throw new IllegalArgumentException(e.getKey() + ": " + e.getValue() + " is not a " + e.getKey().type().describe());
                }
            }
        }
    }

    static Toggle toggle(SettingKey<Boolean> key) { return new Toggle(key, Condition.ALWAYS); }
    static Cycle cycle(SettingKey<String> key) { return new Cycle(key, Condition.ALWAYS); }
    static Slider slider(SettingKey<? extends Number> key) { return new Slider(key, Condition.ALWAYS); }
    static Field field(SettingKey<?> key) { return new Field(key, Condition.ALWAYS); }
    static Text text(String translationKey) { return new Text(translationKey, Condition.ALWAYS); }
    static Link link(String pageId, String labelKey) { return new Link(pageId, labelKey, Condition.ALWAYS); }

    static Dial dial(String id, String labelKey, String detailsPage, Level... levels) {
        return new Dial(id, labelKey, List.of(levels), detailsPage, Condition.ALWAYS);
    }

    static Level level(String nameKey, Map<SettingKey<?>, Object> values) {
        return new Level(nameKey, values);
    }
}
