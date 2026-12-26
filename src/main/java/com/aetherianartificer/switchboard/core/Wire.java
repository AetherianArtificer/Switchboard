package com.aetherianartificer.switchboard.core;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.aetherianartificer.switchboard.api.v1.SettingKey;
import com.aetherianartificer.switchboard.api.v1.SettingType;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * What the packets carry, as JSON text, so the loader layer only moves a string and the shape is tested
 * here. Every decoder tolerates missing or wrong fields by reading them as empty.
 */
public final class Wire {
    private Wire() {}

    /** The largest JSON a packet carries. */
    public static final int MAX_LENGTH = 1 << 20;

    /**
     * Server to client: open the wizard.
     *
     * @param firstRun true when opened because the world (or some of its stages) still needs setup
     * @param order    every stage id in the server's wizard order, after the modpack's ranks and hiding
     * @param only     stage ids to walk, or null for all of them
     * @param openAt   the stage to start on, or null for the first step
     */
    public record Open(boolean firstRun, Map<String, JsonElement> world, Map<String, JsonElement> pack, Set<String> locked,
                       List<String> order, List<String> only, String openAt,
                       Map<String, List<com.aetherianartificer.switchboard.api.v1.Choices.Option>> choices, Expand.Found found) {
        public Open(boolean firstRun, Map<String, JsonElement> world, Map<String, JsonElement> pack, Set<String> locked,
                    List<String> order, List<String> only, String openAt,
                    Map<String, List<com.aetherianartificer.switchboard.api.v1.Choices.Option>> choices) {
            this(firstRun, world, pack, locked, order, only, openAt, choices, Expand.Found.NONE);
        }

        public Open(boolean firstRun, Map<String, JsonElement> world, Map<String, JsonElement> pack, Set<String> locked,
                    List<String> order, List<String> only, String openAt) {
            this(firstRun, world, pack, locked, order, only, openAt, Map.of(), Expand.Found.NONE);
        }
    }

    /** Client to server: the world's own values in full, and the stages the player walked to the end. */
    public record Save(Map<String, JsonElement> world, List<String> finished) {}

    public static String encode(Open open) {
        JsonObject o = new JsonObject();
        o.addProperty("firstRun", open.firstRun());
        o.add("world", object(open.world()));
        o.add("pack", object(open.pack()));
        o.add("locked", array(open.locked()));
        o.add("order", array(open.order()));
        if (open.only() != null) o.add("only", array(open.only()));
        if (open.openAt() != null) o.addProperty("openAt", open.openAt());
        if (!open.choices().isEmpty()) {
            JsonObject choices = new JsonObject();
            open.choices().forEach((id, options) -> {
                JsonArray list = new JsonArray();
                for (var option : options) {
                    JsonObject one = new JsonObject();
                    one.addProperty("id", option.id());
                    if (option.nameKey() != null) one.addProperty("key", option.nameKey());
                    one.addProperty("name", option.name());
                    if (option.image() != null) one.addProperty("image", option.image());
                    list.add(one);
                }
                choices.add(id, list);
            });
            o.add("choices", choices);
        }
        if (!open.found().byStage().isEmpty()) o.add("found", found(open.found()));
        return o.toString();
    }

    /** Settings found at run time: stage, then spot, then each setting's id, type, base value and name. */
    static JsonObject found(Expand.Found found) {
        JsonObject stages = new JsonObject();
        found.byStage().forEach((stage, spots) -> {
            JsonObject byId = new JsonObject();
            spots.forEach((spot, keys) -> {
                JsonArray list = new JsonArray();
                for (SettingKey<?> key : keys) {
                    JsonObject type = type(key.type());
                    if (type == null) continue;
                    JsonObject one = new JsonObject();
                    one.addProperty("id", key.id());
                    one.add("type", type);
                    one.add("default", base(key));
                    if (key.name() != null) one.addProperty("name", key.name());
                    one.addProperty("label", key.labelKey());
                    list.add(one);
                }
                byId.add(spot, list);
            });
            stages.add(stage, byId);
        });
        return stages;
    }

    @SuppressWarnings("unchecked")
    private static <T> JsonElement base(SettingKey<T> key) {
        T value = key.fallback();
        return value == null ? com.google.gson.JsonNull.INSTANCE : key.type().toJson(value);
    }

    private static JsonObject type(SettingType<?> type) {
        JsonObject t = new JsonObject();
        if (type instanceof SettingType.Bool) t.addProperty("is", "bool");
        else if (type instanceof SettingType.IntRange r) {
            t.addProperty("is", "int");
            t.addProperty("min", r.min());
            t.addProperty("max", r.max());
        } else if (type instanceof SettingType.DecimalRange r) {
            t.addProperty("is", "decimal");
            t.addProperty("min", r.min());
            t.addProperty("max", r.max());
        } else if (type instanceof SettingType.Choice c) {
            t.addProperty("is", "choice");
            t.add("options", array(c.options()));
        } else if (type instanceof SettingType.Text x) {
            t.addProperty("is", "text");
            t.addProperty("max", x.maxLength());
        } else return null;
        return t;
    }

    static Expand.Found found(JsonObject o) {
        JsonElement e = o.get("found");
        if (e == null || !e.isJsonObject()) return Expand.Found.NONE;
        Map<String, Map<String, List<SettingKey<?>>>> out = new LinkedHashMap<>();
        for (var stage : e.getAsJsonObject().entrySet()) {
            if (!stage.getValue().isJsonObject()) continue;
            Map<String, List<SettingKey<?>>> spots = new LinkedHashMap<>();
            for (var spot : stage.getValue().getAsJsonObject().entrySet()) {
                if (!spot.getValue().isJsonArray()) continue;
                List<SettingKey<?>> keys = new ArrayList<>();
                for (JsonElement x : spot.getValue().getAsJsonArray()) {
                    if (!x.isJsonObject()) continue;
                    try {
                        SettingKey<?> key = key(x.getAsJsonObject());
                        if (key != null) keys.add(key);
                    } catch (RuntimeException ignored) {
                        // A setting this side can't read is left out.
                    }
                }
                spots.put(spot.getKey(), List.copyOf(keys));
            }
            out.put(stage.getKey(), spots);
        }
        return new Expand.Found(out);
    }

    private static SettingKey<?> key(JsonObject one) {
        String id = string(one, "id");
        JsonElement t = one.get("type");
        if (id == null || t == null || !t.isJsonObject()) return null;
        JsonObject type = t.getAsJsonObject();
        String is = string(type, "is");
        if (is == null) return null;
        SettingType<?> st = switch (is) {
            case "bool" -> SettingType.bool();
            case "int" -> SettingType.integer(type.get("min").getAsInt(), type.get("max").getAsInt());
            case "decimal" -> SettingType.decimal(type.get("min").getAsDouble(), type.get("max").getAsDouble());
            case "choice" -> SettingType.choice(list(type, "options").toArray(String[]::new));
            case "text" -> SettingType.text(type.get("max").getAsInt());
            default -> null;
        };
        return st == null ? null : typed(id, st, one.get("default")).named(string(one, "label"), string(one, "name"));
    }

    private static <T> SettingKey<T> typed(String id, SettingType<T> type, JsonElement base) {
        T value = type.parse(base);
        if (value == null) throw new IllegalArgumentException("no base value for " + id);
        return SettingKey.of(id, type, value);
    }

    public static Open decodeOpen(String text) {
        JsonObject o = parse(text);
        return new Open(bool(o, "firstRun"), map(o, "world"), map(o, "pack"), new LinkedHashSet<>(list(o, "locked")),
                list(o, "order"), o.has("only") ? list(o, "only") : null, string(o, "openAt"), choices(o), found(o));
    }

    private static Map<String, List<com.aetherianartificer.switchboard.api.v1.Choices.Option>> choices(JsonObject o) {
        Map<String, List<com.aetherianartificer.switchboard.api.v1.Choices.Option>> out = new LinkedHashMap<>();
        JsonElement e = o.get("choices");
        if (e == null || !e.isJsonObject()) return out;
        for (var entry : e.getAsJsonObject().entrySet()) {
            if (!entry.getValue().isJsonArray()) continue;
            List<com.aetherianartificer.switchboard.api.v1.Choices.Option> options = new ArrayList<>();
            for (JsonElement x : entry.getValue().getAsJsonArray()) {
                if (!x.isJsonObject()) continue;
                JsonObject one = x.getAsJsonObject();
                String id = string(one, "id");
                if (id == null || id.isBlank()) continue;
                options.add(com.aetherianartificer.switchboard.api.v1.Choices.Option.of(id, string(one, "key"), string(one, "name"))
                        .withImage(string(one, "image")));
            }
            out.put(entry.getKey(), options);
        }
        return out;
    }

    public static String encode(Save save) {
        JsonObject o = new JsonObject();
        o.add("world", object(save.world()));
        o.add("finished", array(save.finished()));
        return o.toString();
    }

    public static Save decodeSave(String text) {
        JsonObject o = parse(text);
        return new Save(map(o, "world"), list(o, "finished"));
    }

    /** Server to client: the values in effect. */
    public static String encodeValues(Map<String, JsonElement> values) {
        return object(values).toString();
    }

    public static Map<String, JsonElement> decodeValues(String text) {
        JsonObject o = parse(text);
        Map<String, JsonElement> out = new LinkedHashMap<>();
        o.entrySet().forEach(e -> out.put(e.getKey(), e.getValue()));
        return out;
    }

    private static JsonObject parse(String text) {
        try {
            JsonElement e = JsonParser.parseString(text);
            return e.isJsonObject() ? e.getAsJsonObject() : new JsonObject();
        } catch (RuntimeException e) {
            return new JsonObject();
        }
    }

    private static JsonObject object(Map<String, JsonElement> map) {
        JsonObject o = new JsonObject();
        map.forEach(o::add);
        return o;
    }

    private static JsonArray array(Collection<String> values) {
        JsonArray a = new JsonArray();
        values.forEach(a::add);
        return a;
    }

    private static boolean bool(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isBoolean() && e.getAsBoolean();
    }

    private static String string(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isString() ? e.getAsString() : null;
    }

    private static Map<String, JsonElement> map(JsonObject o, String key) {
        Map<String, JsonElement> out = new LinkedHashMap<>();
        JsonElement e = o.get(key);
        if (e != null && e.isJsonObject()) e.getAsJsonObject().entrySet().forEach(x -> out.put(x.getKey(), x.getValue()));
        return out;
    }

    private static List<String> list(JsonObject o, String key) {
        List<String> out = new ArrayList<>();
        JsonElement e = o.get(key);
        if (e != null && e.isJsonArray()) {
            for (JsonElement x : e.getAsJsonArray()) if (x.isJsonPrimitive() && x.getAsJsonPrimitive().isString()) out.add(x.getAsString());
        }
        return out;
    }
}
