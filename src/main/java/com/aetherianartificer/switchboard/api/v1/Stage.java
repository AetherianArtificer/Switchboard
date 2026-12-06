package com.aetherianartificer.switchboard.api.v1;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

/**
 * A mod's step in the setup wizard. One per mod, usually with the mod id as its id; it can hold several
 * pages. Stages are ordered by their {@code after}/{@code before} constraints, then {@link Ranks rank},
 * then id, so the order is the same on every machine whatever order mods load in.
 *
 * <p>The settings a stage owns are the ones it declares plus every key its pages use. A stage with no
 * pages still declares settings (for commands and the modpack file) but adds no step.</p>
 */
public final class Stage {
    private static final Pattern ID = Pattern.compile("[a-z0-9_.-]+");

    private final String id;
    private final int rank;
    private final Set<String> after;
    private final Set<String> before;
    private final String titleKey;
    private final String descriptionKey;
    private final String icon;
    private final String topic;
    private final List<SettingKey<?>> settings;
    private final List<Page> pages;
    private final List<Page> tabs;
    private final Map<String, Map<SettingKey<?>, Object>> styles;
    private final Runnable onSave;

    private Stage(Builder b) {
        this.id = b.id;
        this.rank = b.rank;
        this.after = Collections.unmodifiableSet(new TreeSet<>(b.after));
        this.before = Collections.unmodifiableSet(new TreeSet<>(b.before));
        this.titleKey = b.titleKey != null ? b.titleKey : b.id + ".switchboard.title";
        this.descriptionKey = b.descriptionKey;
        this.icon = b.icon;
        this.topic = b.topic;
        this.onSave = b.onSave;
        this.pages = List.copyOf(b.pages);
        List<Page> tabList = new ArrayList<>();
        for (Page page : pages) if (b.tabIds.contains(page.id())) tabList.add(page);
        // A stage that names no tabs shows its first page as its one tab.
        if (tabList.isEmpty() && !pages.isEmpty()) tabList.add(pages.get(0));
        this.tabs = List.copyOf(tabList);
        Map<String, SettingKey<?>> keys = new LinkedHashMap<>();
        for (SettingKey<?> key : b.settings) keys.putIfAbsent(key.id(), key);
        for (Page page : pages) for (Element element : page.elements()) collect(element, keys);
        Map<String, Map<SettingKey<?>, Object>> styleMap = new LinkedHashMap<>();
        b.styles.forEach((style, values) -> {
            styleMap.put(style, Map.copyOf(values));
            for (SettingKey<?> key : values.keySet()) keys.putIfAbsent(key.id(), key);
        });
        this.styles = Collections.unmodifiableMap(styleMap);
        this.settings = List.copyOf(keys.values());
    }

    private static void collect(Element element, Map<String, SettingKey<?>> keys) {
        SettingKey<?> one = Element.settingOf(element);
        if (one != null) keys.putIfAbsent(one.id(), one);
        else if (element instanceof Element.Dial d) {
            for (Element.Level level : d.levels()) for (SettingKey<?> key : level.values().keySet()) keys.putIfAbsent(key.id(), key);
        }
    }

    public static Builder builder(String id) {
        return new Builder(id);
    }

    public String id() { return id; }
    public int rank() { return rank; }
    public Set<String> after() { return after; }
    public Set<String> before() { return before; }
    public String titleKey() { return titleKey; }
    /** May be null. */
    public String descriptionKey() { return descriptionKey; }
    /** The texture shown beside the mod's name in the side list, as {@code namespace:path}, or null for none. */
    public String icon() { return icon; }
    /** The heading this mod sits under in the side list ({@link Topics}), or null to go by its rank. */
    public String topic() { return topic; }
    public List<SettingKey<?>> settings() { return settings; }
    /** Every page: tabs and the sub-pages they link to. */
    public List<Page> pages() { return pages; }
    /** The pages along the top tab bar, in order (General, Peoples, More...). At least one when the stage has pages. */
    public List<Page> tabs() { return tabs; }
    public boolean hasPages() { return !pages.isEmpty(); }
    /** This stage's values for each {@link PlayStyle} it supports. */
    public Map<String, Map<SettingKey<?>, Object>> styles() { return styles; }

    /** Runs after a player's settings on this stage are saved; may be null. */
    public Runnable onSave() { return onSave; }

    /** The page with this id, or null. */
    public Page page(String pageId) {
        for (Page page : pages) if (page.id().equals(pageId)) return page;
        return null;
    }

    @Override
    public String toString() {
        return "Stage[" + id + ", rank " + rank + "]";
    }

    public static final class Builder {
        private final String id;
        private int rank = Ranks.DEFAULT;
        private final Set<String> after = new LinkedHashSet<>();
        private final Set<String> before = new LinkedHashSet<>();
        private String titleKey;
        private String descriptionKey;
        private String icon;
        private String topic;
        private Runnable onSave;
        private final List<SettingKey<?>> settings = new ArrayList<>();
        private final List<Page> pages = new ArrayList<>();
        private final Set<String> tabIds = new LinkedHashSet<>();
        private final Map<String, Map<SettingKey<?>, Object>> styles = new LinkedHashMap<>();

        private Builder(String id) {
            if (id == null || !ID.matcher(id).matches()) throw new IllegalArgumentException("stage id must match [a-z0-9_.-]+, got " + id);
            this.id = id;
        }

        public Builder rank(int rank) { this.rank = rank; return this; }

        /** This stage comes after each named stage that is installed. Names that are not installed are ignored. */
        public Builder after(String... stageIds) { Collections.addAll(after, stageIds); return this; }

        /** This stage comes before each named stage that is installed. */
        public Builder before(String... stageIds) { Collections.addAll(before, stageIds); return this; }

        /** Defaults to {@code <id>.switchboard.title}. */
        public Builder title(String translationKey) { this.titleKey = translationKey; return this; }

        public Builder description(String translationKey) { this.descriptionKey = translationKey; return this; }

        /**
         * The mod's icon, a texture such as {@code townstead:textures/gui/icon.png}, drawn small beside its name
         * in the wizard's side list (and only there). Any square image works; it is scaled to fit. Without one
         * (or when the texture is missing) the row keeps an empty slot so names stay lined up.
         */
        /**
         * The heading this mod sits under in the side list, one of {@link Topics} or a topic of your own
         * (give it a name under {@code switchboard.section.<topic>} in your lang file). Without one, the
         * heading follows the mod's rank band. Rank still sets the order.
         */
        public Builder topic(String topicId) {
            if (topicId == null || !topicId.matches("[a-z0-9_]+")) throw new IllegalArgumentException(id + ": topic must match [a-z0-9_]+, got " + topicId);
            this.topic = topicId;
            return this;
        }

        public Builder icon(String texture) {
            if (texture == null || !texture.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")) {
                throw new IllegalArgumentException(id + ": icon must be namespace:path, got " + texture);
            }
            this.icon = texture;
            return this;
        }

        /** For a player stage: runs once after any of its settings change, to save the mod's config file. */
        public Builder onSave(Runnable save) { this.onSave = save; return this; }

        /** Settings that exist without a control on any page (commands and the modpack file still reach them). */
        public Builder settings(SettingKey<?>... keys) { Collections.addAll(settings, keys); return this; }

        /**
         * A page on the stage's top tab bar, like Townstead's General, Peoples and More, laid out as
         * full-width buttons with hints. A stage with one tab shows it under the stage's own name.
         */
        public Builder tab(Page page) {
            page(page);
            tabIds.add(page.id());
            return this;
        }

        /**
         * A sub-page, reached from a tab by {@link Element.Link} or a dial's "...": a titled list of settings
         * with the label on the left, and Defaults and Done at the bottom. When a stage declares no tabs,
         * its first page becomes its one tab.
         */
        public Builder page(Page page) {
            for (Page p : pages) if (p.id().equals(page.id())) throw new IllegalArgumentException(id + ": two pages named " + page.id());
            pages.add(page);
            return this;
        }

        /**
         * What this stage sets when the player picks a global {@link PlayStyle} on the Welcome step.
         * Each value must fit its key's type.
         */
        public Builder style(String styleId, Map<SettingKey<?>, Object> values) {
            for (Map.Entry<SettingKey<?>, Object> e : values.entrySet()) {
                if (!e.getKey().type().accepts(e.getValue())) {
                    throw new IllegalArgumentException(id + " style " + styleId + ": " + e.getValue() + " is not a " + e.getKey().type().describe());
                }
            }
            styles.put(styleId, values);
            return this;
        }

        public Stage build() {
            after.remove(id);
            before.remove(id);
            return new Stage(this);
        }
    }
}
