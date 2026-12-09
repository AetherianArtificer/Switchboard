package com.aetherianartificer.switchboard.core;

import com.aetherianartificer.switchboard.api.v1.Element;
import com.aetherianartificer.switchboard.api.v1.SettingKey;
import com.aetherianartificer.switchboard.api.v1.SettingView;
import com.google.gson.JsonElement;

import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * The wizard's working copy: one for the whole wizard, shared by every stage, so a value changed on one
 * step reads changed on every later step before anything is saved. Holds the world's own values; the
 * modpack's values and locks sit under and over them exactly as on the server.
 */
public final class Draft implements SettingView {
    public enum Result { OK, UNKNOWN, LOCKED, INVALID }

    private final SettingRegistry registry;
    private final Map<String, JsonElement> pack;
    private final Set<String> locked;
    private final Map<String, JsonElement> baseline;
    private final Map<String, JsonElement> world;
    private final Map<String, JsonElement> openingWorld;
    private final List<Runnable> listeners = new CopyOnWriteArrayList<>();
    private Map<String, List<com.aetherianartificer.switchboard.api.v1.Choices.Option>> found = Map.of();
    /** Parsed values in effect, by id, until the next change; the screen reads them many times a frame. */
    private final Map<String, Object> values = new HashMap<>();
    /** Parsed opening values, by id: they never change. */
    private final Map<String, Object> baselineValues = new HashMap<>();
    /** Bumped on every change, so callers can keep what they worked out from the draft until it moves. */
    private int version;
    /** Ids whose value in effect differs from the opening one, kept up to date one touched id at a time. */
    private TreeSet<String> changedIds;
    /** Ids changed since {@link #changedIds} was last brought up to date. */
    private final Set<String> touched = new java.util.HashSet<>();
    private Set<String> changedView;
    private static final Object NONE = new Object();

    public Draft(SettingRegistry registry, Map<String, JsonElement> world, Map<String, JsonElement> pack, Set<String> locked) {
        this.registry = registry;
        this.pack = Map.copyOf(pack);
        this.locked = Set.copyOf(locked);
        this.world = new LinkedHashMap<>(world);
        this.openingWorld = Map.copyOf(world);
        this.baseline = Layers.effective(this.pack, this.locked, this.world);
    }

    public SettingRegistry registry() {
        return registry;
    }

    /** The options the server found for run-time choices, as the wizard opened. */
    public void setFoundChoices(Map<String, List<com.aetherianartificer.switchboard.api.v1.Choices.Option>> choices) {
        this.found = Map.copyOf(choices);
    }

    /**
     * What a choice's cycle offers: a fixed choice's options, or the options the server found for a run-time
     * one. The value in effect is always among them, even when its option has since gone away.
     */
    public List<com.aetherianartificer.switchboard.api.v1.Choices.Option> options(SettingKey<?> key) {
        List<com.aetherianartificer.switchboard.api.v1.Choices.Option> out = new java.util.ArrayList<>();
        if (key.type() instanceof com.aetherianartificer.switchboard.api.v1.SettingType.Choice choice) {
            for (String id : choice.options()) out.add(com.aetherianartificer.switchboard.api.v1.Choices.Option.of(id, null, id));
        } else if (key.type() instanceof com.aetherianartificer.switchboard.api.v1.SettingType.DynamicChoice) {
            out.addAll(found.getOrDefault(key.id(), List.of()));
        }
        Object now = value(key.id());
        if (now instanceof String s && out.stream().noneMatch(o -> o.id().equals(s))) out.add(com.aetherianartificer.switchboard.api.v1.Choices.Option.of(s));
        return out;
    }

    public void onChange(Runnable listener) {
        listeners.add(listener);
    }

    /** Counts changes: equal numbers mean nothing changed in between. */
    public int version() {
        return version;
    }

    /** The draft value of a setting, typed, or null when unknown. */
    public Object value(String id) {
        Object cached = values.get(id);
        if (cached != null) return cached == NONE ? null : cached;
        SettingKey<?> key = registry.key(id);
        if (key == null) return null;
        // As Layers.effective, for one id: a lock keeps the modpack's value, else the world's own, else the modpack's.
        JsonElement json = locked.contains(id) || !world.containsKey(id) ? pack.get(id) : world.get(id);
        Object parsed = json == null ? null : key.type().parse(json);
        Object value = parsed != null ? parsed : key.fallback();
        values.put(id, value == null ? NONE : value);
        return value;
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T get(SettingKey<T> key) {
        Object value = value(key.id());
        if (value == null) return key.fallback();
        // The registry's own key parsed it, so it fits; only a different key under the same id needs checking.
        SettingKey<?> own = registry.key(key.id());
        if (own == key || own != null && own.type().equals(key.type())) return (T) value;
        return key.type().accepts(value) ? (T) value : key.fallback();
    }

    /** The value a setting had when the draft was opened, typed, for the Review step's "from". */
    public Object baselineValue(String id) {
        Object cached = baselineValues.get(id);
        if (cached != null) return cached == NONE ? null : cached;
        SettingKey<?> key = registry.key(id);
        if (key == null) return null;
        JsonElement json = baseline.get(id);
        Object parsed = json == null ? null : key.type().parse(json);
        Object value = parsed != null ? parsed : key.fallback();
        baselineValues.put(id, value == null ? NONE : value);
        return value;
    }

    public boolean isLocked(String id) {
        return locked.contains(id);
    }

    public Layers.Source sourceOf(String id) {
        return Layers.sourceOf(id, pack, locked, world);
    }

    public <T> Result set(SettingKey<T> key, T value) {
        if (!registry.isKnown(key.id())) return Result.UNKNOWN;
        if (locked.contains(key.id())) return Result.LOCKED;
        if (!key.type().accepts(value)) return Result.INVALID;
        return put(key.id(), key.type().toJson(value));
    }

    public Result setJson(String id, JsonElement json) {
        if (!registry.isKnown(id)) return Result.UNKNOWN;
        if (locked.contains(id)) return Result.LOCKED;
        if (registry.parse(id, json) == null) return Result.INVALID;
        return put(id, json);
    }

    /** Drops the world's own value, so the setting reads the modpack's or its fallback again. */
    public void reset(String id) {
        SettingKey<?> key = registry.key(id);
        if (key != null && key.isPlayer()) {
            put(id, toJson(key, key.playerDefault()));
            return;
        }
        if (world.remove(id) != null) fireChanged(id);
    }

    /** Puts a setting back the way it was when the draft opened: the Review step's undo. */
    public void revert(String id) {
        if (locked.contains(id)) return;
        JsonElement before = openingWorld.get(id);
        JsonElement now = before == null ? world.remove(id) : world.put(id, before);
        if (!Objects.equals(before, now)) fireChanged(id);
    }

    /** Puts every setting back the way it was when the draft opened. */
    public void revertAll() {
        if (world.equals(openingWorld)) return;
        world.clear();
        world.putAll(openingWorld);
        changedIds = null;
        values.clear();
        fireChanged(null);
    }

    /** Sets every value of a dial level. Locked values are skipped. */
    public void applyLevel(Element.Dial dial, int level) {
        applyValues(dial.levels().get(level).values());
    }

    /** Sets many values at once, with one change notice. Unknown and locked ones are skipped. */
    public void applyValues(Map<SettingKey<?>, Object> values) {
        boolean any = false;
        for (Map.Entry<SettingKey<?>, Object> e : values.entrySet()) {
            String id = e.getKey().id();
            if (!registry.isKnown(id) || locked.contains(id)) continue;
            world.put(id, toJson(e.getKey(), e.getValue()));
            touch(id);
            any = true;
        }
        if (any) fireChanged(null);
    }

    public boolean isLocked(Element.Dial dial) {
        for (Element.Level level : dial.levels()) for (SettingKey<?> key : level.values().keySet()) if (locked.contains(key.id())) return true;
        return false;
    }

    /** The world's own values, to send to the server on save. */
    public Map<String, JsonElement> worldValues() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(world));
    }

    /** Ids whose value in effect differs from when the draft was opened, for the Review step. */
    public Set<String> changed() {
        if (changedView != null) return changedView;
        // By value, so writing a setting's default (as a play style does) is not a change.
        if (changedIds == null) {
            changedIds = new TreeSet<>();
            for (SettingKey<?> key : registry.all()) if (differs(key.id())) changedIds.add(key.id());
        } else {
            // Only what was touched since last time can have moved.
            for (String id : touched) {
                if (registry.isKnown(id) && differs(id)) changedIds.add(id);
                else changedIds.remove(id);
            }
        }
        touched.clear();
        changedView = Collections.unmodifiableSet(new TreeSet<>(changedIds));
        return changedView;
    }

    private boolean differs(String id) {
        return !Objects.equals(value(id), baselineValue(id));
    }

    private Result put(String id, JsonElement json) {
        JsonElement before = world.put(id, json);
        if (!json.equals(before)) fireChanged(id);
        return Result.OK;
    }

    @SuppressWarnings("unchecked")
    private static <T> JsonElement toJson(SettingKey<T> key, Object value) {
        return key.type().toJson((T) value);
    }

    /** Forgets what is cached about this id (a value in effect only depends on its own id). */
    private void touch(String id) {
        values.remove(id);
        touched.add(id);
    }

    /** One change notice, after {@code id} (or, when null, the ids already touched) changed. */
    private void fireChanged(String id) {
        if (id != null) touch(id);
        version++;
        changedView = null;
        for (Runnable listener : listeners) listener.run();
    }
}
