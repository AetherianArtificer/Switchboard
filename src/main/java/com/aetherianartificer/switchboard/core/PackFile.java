package com.aetherianartificer.switchboard.core;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The modpack's file, {@code config/switchboard/pack.json}: defaults for every world, locks, whether new
 * worlds open the wizard, what happens when a world gains a mod, and changes to the wizard's steps.
 *
 * <pre>{
 *   "values": { "townstead:needs.hunger": false, "shared:gore": false },
 *   "locked": [ "shared:gore" ],
 *   "showOnNewWorld": true,
 *   "newMods": "prompt",
 *   "stages": {
 *     "warstead": { "rank": 150 },
 *     "merriment": { "hidden": true },
 *     "letstalk": { "skip": true }
 *   }
 * }</pre>
 *
 * <ul>
 *   <li>{@code hidden}: the mod never shows in the wizard, not even by command; its settings still apply.</li>
 *   <li>{@code skip}: the mod counts as set up on new worlds, so the wizard passes it by; {@code /switchboard}
 *       can still open it.</li>
 *   <li>{@code newMods}: when a world that is already set up gains a mod, {@code prompt} tells operators in
 *       chat with a link (the default), {@code open} opens the wizard on join, {@code skip} keeps the mod's
 *       defaults and says nothing.</li>
 * </ul>
 */
public final class PackFile {
    private PackFile() {}

    public enum NewMods { PROMPT, OPEN, SKIP }

    public record Pack(Map<String, JsonElement> values, Set<String> locked, boolean showOnNewWorld,
                       Map<String, Integer> ranks, Set<String> hidden, Set<String> skipped, NewMods newMods) {
        public static final Pack EMPTY = new Pack(Map.of(), Set.of(), true, Map.of(), Set.of(), Set.of(), NewMods.PROMPT);

        public boolean isLocked(String id) {
            return locked.contains(id);
        }

        /** This pack with values the registry does not know or that do not fit dropped. */
        public Parsed validated(SettingRegistry registry) {
            List<String> warnings = new ArrayList<>();
            Map<String, JsonElement> kept = new LinkedHashMap<>();
            values.forEach((id, value) -> {
                if (registry.parse(id, value) != null) kept.put(id, value);
                else warnings.add("pack.json: ignoring " + id + " (" + (registry.isKnown(id) ? "invalid value" : "unknown setting") + ")");
            });
            for (String id : locked) if (!registry.isKnown(id)) warnings.add("pack.json: locks unknown setting " + id);
            return new Parsed(new Pack(Collections.unmodifiableMap(kept), locked, showOnNewWorld, ranks, hidden, skipped, newMods), List.copyOf(warnings));
        }
    }

    public record Parsed(Pack pack, List<String> warnings) {}

    public static Parsed parse(String text) {
        List<String> warnings = new ArrayList<>();
        JsonObject root;
        try {
            JsonElement parsed = JsonParser.parseString(text);
            if (!parsed.isJsonObject()) return new Parsed(Pack.EMPTY, List.of("pack.json: not a JSON object; ignored"));
            root = parsed.getAsJsonObject();
        } catch (RuntimeException e) {
            return new Parsed(Pack.EMPTY, List.of("pack.json: unreadable (" + e.getMessage() + "); ignored"));
        }

        Map<String, JsonElement> values = new LinkedHashMap<>();
        if (root.has("values")) {
            if (root.get("values").isJsonObject()) {
                for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("values").entrySet()) values.put(e.getKey(), e.getValue());
            } else warnings.add("pack.json: \"values\" is not an object");
        }

        Set<String> locked = new LinkedHashSet<>();
        if (root.has("locked")) {
            if (root.get("locked").isJsonArray()) {
                for (JsonElement id : root.getAsJsonArray("locked")) {
                    if (id.isJsonPrimitive() && id.getAsJsonPrimitive().isString()) locked.add(id.getAsString());
                    else warnings.add("pack.json: \"locked\" holds a non-string " + id);
                }
            } else warnings.add("pack.json: \"locked\" is not an array");
        }

        boolean show = true;
        if (root.has("showOnNewWorld")) {
            JsonElement v = root.get("showOnNewWorld");
            if (v.isJsonPrimitive() && v.getAsJsonPrimitive().isBoolean()) show = v.getAsBoolean();
            else warnings.add("pack.json: \"showOnNewWorld\" is not true or false");
        }

        NewMods newMods = NewMods.PROMPT;
        if (root.has("newMods")) {
            JsonElement v = root.get("newMods");
            NewMods parsed = null;
            if (v.isJsonPrimitive() && v.getAsJsonPrimitive().isString()) {
                for (NewMods m : NewMods.values()) if (m.name().equalsIgnoreCase(v.getAsString())) parsed = m;
            }
            if (parsed != null) newMods = parsed;
            else warnings.add("pack.json: \"newMods\" is not \"prompt\", \"open\" or \"skip\"");
        }

        Map<String, Integer> ranks = new LinkedHashMap<>();
        Set<String> hidden = new LinkedHashSet<>();
        Set<String> skipped = new LinkedHashSet<>();
        if (root.has("stages")) {
            if (root.get("stages").isJsonObject()) {
                for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("stages").entrySet()) {
                    if (!e.getValue().isJsonObject()) {
                        warnings.add("pack.json: stage " + e.getKey() + " is not an object");
                        continue;
                    }
                    JsonObject stage = e.getValue().getAsJsonObject();
                    if (stage.has("rank")) {
                        JsonElement r = stage.get("rank");
                        if (r.isJsonPrimitive() && r.getAsJsonPrimitive().isNumber() && r.getAsDouble() == Math.rint(r.getAsDouble())) {
                            ranks.put(e.getKey(), r.getAsInt());
                        } else warnings.add("pack.json: stage " + e.getKey() + " rank is not a whole number");
                    }
                    if (stage.has("hidden")) {
                        JsonElement h = stage.get("hidden");
                        if (h.isJsonPrimitive() && h.getAsJsonPrimitive().isBoolean()) {
                            if (h.getAsBoolean()) hidden.add(e.getKey());
                        } else warnings.add("pack.json: stage " + e.getKey() + " hidden is not true or false");
                    }
                    if (stage.has("skip")) {
                        JsonElement k = stage.get("skip");
                        if (k.isJsonPrimitive() && k.getAsJsonPrimitive().isBoolean()) {
                            if (k.getAsBoolean()) skipped.add(e.getKey());
                        } else warnings.add("pack.json: stage " + e.getKey() + " skip is not true or false");
                    }
                }
            } else warnings.add("pack.json: \"stages\" is not an object");
        }

        return new Parsed(new Pack(Collections.unmodifiableMap(values), Collections.unmodifiableSet(locked), show,
                Collections.unmodifiableMap(ranks), Collections.unmodifiableSet(hidden), Collections.unmodifiableSet(skipped), newMods),
                List.copyOf(warnings));
    }

    /**
     * A pack file holding {@code values} (what a modpack maker set up in a world) with the rest of
     * {@code pack} kept as it was, pretty-printed, for {@code /switchboard export}.
     */
    public static String export(Pack pack, Map<String, JsonElement> values) {
        JsonObject root = new JsonObject();
        JsonObject v = new JsonObject();
        new java.util.TreeMap<>(values).forEach(v::add);
        root.add("values", v);
        com.google.gson.JsonArray locked = new com.google.gson.JsonArray();
        pack.locked().stream().sorted().forEach(locked::add);
        root.add("locked", locked);
        root.addProperty("showOnNewWorld", pack.showOnNewWorld());
        root.addProperty("newMods", pack.newMods().name().toLowerCase(java.util.Locale.ROOT));
        JsonObject stages = new JsonObject();
        java.util.Set<String> ids = new java.util.TreeSet<>();
        ids.addAll(pack.ranks().keySet());
        ids.addAll(pack.hidden());
        ids.addAll(pack.skipped());
        for (String id : ids) {
            JsonObject stage = new JsonObject();
            if (pack.ranks().containsKey(id)) stage.addProperty("rank", pack.ranks().get(id));
            if (pack.hidden().contains(id)) stage.addProperty("hidden", true);
            if (pack.skipped().contains(id)) stage.addProperty("skip", true);
            stages.add(id, stage);
        }
        root.add("stages", stages);
        return new com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(root) + "\n";
    }
}
