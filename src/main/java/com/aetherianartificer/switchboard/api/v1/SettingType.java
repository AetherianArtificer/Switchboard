package com.aetherianartificer.switchboard.api.v1;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

import java.util.List;

/**
 * The kind of value a setting holds, and how it travels as JSON (in the world file, the modpack file,
 * commands and packets). Two declarations of one shared key must use equal types.
 */
public interface SettingType<T> {

    /** A short name for messages, like {@code "bool"} or {@code "int[0..10]"}. */
    String describe();

    /** The value in {@code json}, or null when it is missing or does not fit this type. */
    T parse(JsonElement json);

    JsonElement toJson(T value);

    /** Whether {@code value} is a Java value this type accepts as is. */
    boolean accepts(Object value);

    static SettingType<Boolean> bool() {
        return Bool.INSTANCE;
    }

    static SettingType<Integer> integer(int min, int max) {
        if (min > max) throw new IllegalArgumentException("min " + min + " > max " + max);
        return new IntRange(min, max);
    }

    static SettingType<Double> decimal(double min, double max) {
        if (!(min <= max)) throw new IllegalArgumentException("min " + min + " > max " + max);
        return new DecimalRange(min, max);
    }

    /** One of a fixed list of ids, shown in the given order. */
    static SettingType<String> choice(String... options) {
        if (options.length == 0) throw new IllegalArgumentException("a choice needs at least one option");
        return new Choice(List.of(options));
    }

    /**
     * One of a list found at run time ({@link Choices}), such as datapack calendars. The wizard's cycle shows
     * whatever the server finds when it opens. Ids up to 200 characters; when the list can't be read yet,
     * any id is accepted.
     */
    static SettingType<String> choice(Choices source) {
        return new DynamicChoice(source);
    }

    static SettingType<String> text(int maxLength) {
        return new Text(maxLength);
    }

    record Bool() implements SettingType<Boolean> {
        static final Bool INSTANCE = new Bool();

        @Override public String describe() { return "bool"; }

        @Override
        public Boolean parse(JsonElement json) {
            if (json == null || !json.isJsonPrimitive() || !json.getAsJsonPrimitive().isBoolean()) return null;
            return json.getAsBoolean();
        }

        @Override public JsonElement toJson(Boolean value) { return new JsonPrimitive(value); }
        @Override public boolean accepts(Object value) { return value instanceof Boolean; }
    }

    record IntRange(int min, int max) implements SettingType<Integer> {
        @Override public String describe() { return "int[" + min + ".." + max + "]"; }

        @Override
        public Integer parse(JsonElement json) {
            if (json == null || !json.isJsonPrimitive() || !json.getAsJsonPrimitive().isNumber()) return null;
            double d = json.getAsDouble();
            if (d != Math.rint(d) || d < min || d > max) return null;
            return (int) d;
        }

        @Override public JsonElement toJson(Integer value) { return new JsonPrimitive(value); }
        @Override public boolean accepts(Object value) { return value instanceof Integer i && i >= min && i <= max; }
    }

    record DecimalRange(double min, double max) implements SettingType<Double> {
        @Override public String describe() { return "decimal[" + min + ".." + max + "]"; }

        @Override
        public Double parse(JsonElement json) {
            if (json == null || !json.isJsonPrimitive() || !json.getAsJsonPrimitive().isNumber()) return null;
            double d = json.getAsDouble();
            return Double.isFinite(d) && d >= min && d <= max ? d : null;
        }

        @Override public JsonElement toJson(Double value) { return new JsonPrimitive(value); }
        @Override public boolean accepts(Object value) { return value instanceof Double d && d >= min && d <= max; }
    }

    record Choice(List<String> options) implements SettingType<String> {
        public Choice {
            options = List.copyOf(options);
        }

        @Override public String describe() { return "choice" + options; }

        @Override
        public String parse(JsonElement json) {
            if (json == null || !json.isJsonPrimitive() || !json.getAsJsonPrimitive().isString()) return null;
            String s = json.getAsString();
            return options.contains(s) ? s : null;
        }

        @Override public JsonElement toJson(String value) { return new JsonPrimitive(value); }
        @Override public boolean accepts(Object value) { return value instanceof String s && options.contains(s); }
    }

    record DynamicChoice(Choices source) implements SettingType<String> {
        public DynamicChoice {
            java.util.Objects.requireNonNull(source, "source");
        }

        /** The ids found now, or empty when they can't be read yet. */
        public java.util.List<String> ids() {
            try {
                java.util.List<Choices.Option> options = source.options();
                return options == null ? java.util.List.of() : options.stream().map(Choices.Option::id).toList();
            } catch (RuntimeException | LinkageError notReady) {
                return java.util.List.of();
            }
        }

        @Override public String describe() { return "choice(found at run time)"; }

        @Override
        public String parse(JsonElement json) {
            if (json == null || !json.isJsonPrimitive() || !json.getAsJsonPrimitive().isString()) return null;
            String s = json.getAsString();
            return accepts(s) ? s : null;
        }

        @Override public JsonElement toJson(String value) { return new JsonPrimitive(value); }

        @Override
        public boolean accepts(Object value) {
            if (!(value instanceof String s) || s.isBlank() || s.length() > 200) return false;
            // Walks the options as they come, without building a list of ids: this runs on reads.
            java.util.List<Choices.Option> options;
            try {
                options = source.options();
            } catch (RuntimeException | LinkageError notReady) {
                return true;
            }
            if (options == null || options.isEmpty()) return true;
            for (Choices.Option option : options) if (option != null && s.equals(option.id())) return true;
            return false;
        }
    }

    record Text(int maxLength) implements SettingType<String> {
        @Override public String describe() { return "text[" + maxLength + "]"; }

        @Override
        public String parse(JsonElement json) {
            if (json == null || !json.isJsonPrimitive() || !json.getAsJsonPrimitive().isString()) return null;
            String s = json.getAsString();
            return s.length() <= maxLength ? s : null;
        }

        @Override public JsonElement toJson(String value) { return new JsonPrimitive(value); }
        @Override public boolean accepts(Object value) { return value instanceof String s && s.length() <= maxLength; }
    }
}
