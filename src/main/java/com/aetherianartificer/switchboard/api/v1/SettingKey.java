package com.aetherianartificer.switchboard.api.v1;

import com.aetherianartificer.switchboard.core.PlayerStore;

import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/**
 * A world setting, named {@code namespace:path}. A mod's own settings use its stage id as the namespace
 * ({@code townstead:needs.hunger}); settings that several mods read live under {@code shared:}
 * ({@code shared:gore}). Keys are equal when their ids are.
 *
 * <p>The fallback is what the setting reads when neither the world nor the modpack sets it. It can come
 * from the mod's own config file, so a TOML keeps working as the base layer.</p>
 */
public final class SettingKey<T> {
    public static final String SHARED = "shared";

    private static final Pattern NAMESPACE = Pattern.compile("[a-z0-9_.-]+");
    private static final Pattern PATH = Pattern.compile("[a-z0-9_./-]+");

    private final String id;
    private final String namespace;
    private final String path;
    private final SettingType<T> type;
    private final Supplier<T> fallback;
    /** Set for a player's own setting. */
    private final T playerDefault;
    private final Consumer<T> writer;
    /** A fixed base value, checked once when the key was made, so reading it costs nothing; null when read each time. */
    private final T constant;
    /** Set by {@link #named}: the translation key of its name, and the name shown when that has no translation. */
    private final String labelKey;
    private final String name;

    private SettingKey(String id, SettingType<T> type, Supplier<T> fallback) {
        this(id, type, fallback, null, null, null);
    }

    private SettingKey(String id, SettingType<T> type, Supplier<T> fallback, T playerDefault, Consumer<T> writer) {
        this(id, type, fallback, playerDefault, writer, null);
    }

    private SettingKey(String id, SettingType<T> type, Supplier<T> fallback, T playerDefault, Consumer<T> writer, T constant) {
        this(id, type, fallback, playerDefault, writer, constant, null, null);
    }

    private SettingKey(String id, SettingType<T> type, Supplier<T> fallback, T playerDefault, Consumer<T> writer, T constant,
                       String labelKey, String name) {
        this.labelKey = labelKey;
        this.name = name;
        int colon = id.indexOf(':');
        if (colon <= 0 || colon == id.length() - 1) throw new IllegalArgumentException("setting id must be namespace:path, got " + id);
        this.namespace = id.substring(0, colon);
        this.path = id.substring(colon + 1);
        if (!NAMESPACE.matcher(namespace).matches() || !PATH.matcher(path).matches()) {
            throw new IllegalArgumentException("setting id uses characters outside [a-z0-9_.-/]: " + id);
        }
        this.id = id;
        this.type = Objects.requireNonNull(type, "type");
        this.fallback = Objects.requireNonNull(fallback, "fallback");
        this.playerDefault = playerDefault;
        this.writer = writer;
        this.constant = constant;
        if (writer != null && SHARED.equals(namespace)) throw new IllegalArgumentException(id + ": a player's setting can't be shared");
    }

    /**
     * A player's own setting, such as how a window looks: kept on their computer, the same in every world, and
     * theirs to change without being an operator. Switchboard keeps it in {@code config/switchboard/player.json}.
     * It goes on a stage given to {@link Switchboard#registerPlayer}, and is read only on the client.
     */
    public static <T> SettingKey<T> player(String id, SettingType<T> type, T defaultValue) {
        requireAccepted(id, type, defaultValue);
        return new SettingKey<>(id, type, () -> PlayerStore.get(id, type), defaultValue, value -> PlayerStore.put(id, type.toJson(value)));
    }

    /**
     * A player's own setting that lives in the mod's client config: {@code read} and {@code write} reach it. Save the
     * file itself in {@link Stage.Builder#onSave}, once for all its settings.
     */
    public static <T> SettingKey<T> player(String id, SettingType<T> type, T defaultValue, Supplier<T> read, Consumer<T> write) {
        requireAccepted(id, type, defaultValue);
        return new SettingKey<>(id, type, read, defaultValue, Objects.requireNonNull(write, "write"));
    }

    /** Whether this is a player's own setting rather than the world's. */
    public boolean isPlayer() { return writer != null; }

    /** What a player's setting goes back to on Defaults; null for a world setting. */
    public T playerDefault() { return playerDefault; }

    /** Client side: changes a player's setting. Does nothing for a world setting or a value that does not fit. */
    public void write(T value) {
        if (writer != null && type.accepts(value)) writer.accept(value);
    }

    /** A setting whose base value is fixed. */
    public static <T> SettingKey<T> of(String id, SettingType<T> type, T defaultValue) {
        requireAccepted(id, type, defaultValue);
        return new SettingKey<>(id, type, () -> defaultValue, null, null, defaultValue);
    }

    /** A setting whose base value is read each time, typically from the mod's config file. */
    public static <T> SettingKey<T> backedBy(String id, SettingType<T> type, Supplier<T> source) {
        return new SettingKey<>(id, type, source);
    }

    /** A setting several mods read, {@code shared:<path>}. Every declaration must use an equal type. */
    public static <T> SettingKey<T> shared(String path, SettingType<T> type, T defaultValue) {
        return of(SHARED + ":" + path, type, defaultValue);
    }

    private static <T> void requireAccepted(String id, SettingType<T> type, T value) {
        if (!type.accepts(value)) throw new IllegalArgumentException(id + ": default " + value + " is not a " + type.describe());
    }

    public String id() { return id; }
    public String namespace() { return namespace; }
    public String path() { return path; }
    public SettingType<T> type() { return type; }
    public boolean isShared() { return SHARED.equals(namespace); }

    /**
     * The translation key of this setting's name: {@code <namespace>.switchboard.<path>}, or
     * {@code switchboard.shared.<path>} for a shared one. Its tooltip is the same key plus {@code .tooltip},
     * and a choice's options are the key plus {@code .<option>}. A missing translation falls back to the path.
     */
    public String labelKey() {
        if (labelKey != null) return labelKey;
        return isShared() ? "switchboard.shared." + path : namespace + ".switchboard." + path;
    }

    /**
     * The same setting under a name of its own: {@code labelKey} replaces {@code <namespace>.switchboard.<path>}
     * (its tooltip is {@code labelKey.tooltip}), and {@code name} shows when that has no translation. For settings
     * named by data, such as those a {@link Found} lists. Either may be null to keep the usual one.
     */
    public SettingKey<T> named(String labelKey, String name) {
        return new SettingKey<>(id, type, fallback, playerDefault, writer, constant, labelKey, name);
    }

    /** The name shown when its label has no translation, or null for a tidied path. */
    public String name() {
        return name;
    }

    /** The base value. A source that throws (a config not loaded yet) or answers nonsense gives null, or a player setting's default. */
    public T fallback() {
        if (constant != null) return constant;
        try {
            T value = fallback.get();
            return value != null && type.accepts(value) ? value : playerDefault;
        } catch (RuntimeException e) {
            return playerDefault;
        }
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof SettingKey<?> other && other.id.equals(id);
    }

    @Override
    public int hashCode() {
        return id.hashCode();
    }

    @Override
    public String toString() {
        return id;
    }
}
