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

    /** The one setting an element edits, or null: text, links, previews, actions, and dials, which set many. */
    static SettingKey<?> settingOf(Element e) {
        if (e instanceof Toggle t) return t.key();
        if (e instanceof Cycle c) return c.key();
        if (e instanceof Slider s) return s.key();
        if (e instanceof Field f) return f.key();
        if (e instanceof Segmented s) return s.key();
        if (e instanceof Dropdown d) return d.key();
        if (e instanceof Gallery g) return g.key();
        return null;
    }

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

    /** A choice's options side by side, all in view. Too many to fit the row and it draws as a {@link Cycle}. */
    record Segmented(SettingKey<String> key, Condition visible) implements Element {
        public Segmented when(Condition c) { return new Segmented(key, c); }
    }

    /** A choice picked from a searchable list. A {@link Cycle} with many options draws as one too. */
    record Dropdown(SettingKey<String> key, Condition visible) implements Element {
        public Dropdown when(Condition c) { return new Dropdown(key, c); }
    }

    /**
     * A choice picked from a grid of picture cards. A card shows what {@code card} paints, or the option's image
     * ({@link Choices.Option#image()}), or just its name.
     */
    record Gallery(SettingKey<String> key, int columns, Painter.Card card, Condition visible, Shown shown) implements Element {
        public Gallery {
            if (columns < 1 || columns > 6) throw new IllegalArgumentException("a gallery has 1 to 6 columns, got " + columns);
            if (shown == null) shown = (view, id) -> true;
        }

        public Gallery(SettingKey<String> key, int columns, Painter.Card card, Condition visible) {
            this(key, columns, card, visible, null);
        }

        public Gallery when(Condition c) { return new Gallery(key, columns, card, c, shown); }
        public Gallery columns(int n) { return new Gallery(key, n, card, visible, shown); }
        public Gallery painted(Painter.Card painter) { return new Gallery(key, columns, painter, visible, shown); }
        /** Shows only the cards {@code filter} lets through, asked again whenever the values being edited change. */
        public Gallery only(Shown filter) { return new Gallery(key, columns, card, visible, filter); }

        /** Whether a card shows, given the values being edited, such as only the themes that fit the style picked. */
        @FunctionalInterface
        public interface Shown {
            boolean test(SettingView view, String optionId);
        }
    }

    /**
     * A picture the mod paints from the values being edited. A page's first one stays in view above the page as it
     * scrolls. It takes at most {@code height}, less in a small window.
     */
    record Preview(int height, Painter painter, Condition visible) implements Element {
        public Preview {
            if (height < 16) throw new IllegalArgumentException("a preview is at least 16 high, got " + height);
            java.util.Objects.requireNonNull(painter, "painter");
        }

        public Preview when(Condition c) { return new Preview(height, painter, c); }
    }

    /**
     * A button that runs the mod's own client code with the values being edited. With {@link #saving} it saves and
     * closes the settings first, for an action that opens another screen or needs the saved values.
     */
    record Action(String id, String labelKey, java.util.function.Consumer<SettingView> run, boolean saves, Condition visible) implements Element {
        public Action {
            java.util.Objects.requireNonNull(run, "run");
        }

        public Action when(Condition c) { return new Action(id, labelKey, run, saves, c); }
        public Action saving() { return new Action(id, labelKey, run, true, visible); }
    }

    /**
     * Settings found at run time ({@link Found}), one row each, shown where this element sits. The {@code id} names
     * the spot within its stage, so the server and the wizard agree on what goes where.
     */
    record Found(String id, com.aetherianartificer.switchboard.api.v1.Found source, Condition visible) implements Element {
        public Found {
            if (id == null || !id.matches("[a-z0-9_.-]+")) throw new IllegalArgumentException("found settings need an id of [a-z0-9_.-]+, got " + id);
            java.util.Objects.requireNonNull(source, "source");
        }

        public Found when(Condition c) { return new Found(id, source, c); }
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
    static Segmented segmented(SettingKey<String> key) { return new Segmented(key, Condition.ALWAYS); }
    static Dropdown dropdown(SettingKey<String> key) { return new Dropdown(key, Condition.ALWAYS); }
    static Gallery gallery(SettingKey<String> key) { return new Gallery(key, 3, null, Condition.ALWAYS); }
    static Preview preview(int height, Painter painter) { return new Preview(height, painter, Condition.ALWAYS); }

    static Action action(String id, String labelKey, java.util.function.Consumer<SettingView> run) {
        return new Action(id, labelKey, run, false, Condition.ALWAYS);
    }

    static Text text(String translationKey) { return new Text(translationKey, Condition.ALWAYS); }

    /** Settings found at run time, one row each; see {@link com.aetherianartificer.switchboard.api.v1.Found}. */
    static Found found(String id, com.aetherianartificer.switchboard.api.v1.Found source) {
        return new Found(id, source, Condition.ALWAYS);
    }
    static Link link(String pageId, String labelKey) { return new Link(pageId, labelKey, Condition.ALWAYS); }

    static Dial dial(String id, String labelKey, String detailsPage, Level... levels) {
        return new Dial(id, labelKey, List.of(levels), detailsPage, Condition.ALWAYS);
    }

    static Level level(String nameKey, Map<SettingKey<?>, Object> values) {
        return new Level(nameKey, values);
    }
}
