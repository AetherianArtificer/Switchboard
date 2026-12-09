package com.aetherianartificer.switchboard.bench;

import com.aetherianartificer.switchboard.api.v1.Choices;
import com.aetherianartificer.switchboard.api.v1.Element;
import com.aetherianartificer.switchboard.api.v1.Page;
import com.aetherianartificer.switchboard.api.v1.PlayStyle;
import com.aetherianartificer.switchboard.api.v1.SettingKey;
import com.aetherianartificer.switchboard.api.v1.SettingType;
import com.aetherianartificer.switchboard.api.v1.Stage;
import com.aetherianartificer.switchboard.api.v1.Switchboard;
import com.aetherianartificer.switchboard.core.Draft;
import com.aetherianartificer.switchboard.core.Flow;
import com.aetherianartificer.switchboard.core.PackFile;
import com.aetherianartificer.switchboard.core.PlayerStore;
import com.aetherianartificer.switchboard.core.SettingRegistry;
import com.aetherianartificer.switchboard.core.SettingSearch;
import com.aetherianartificer.switchboard.core.StageOrder;
import com.aetherianartificer.switchboard.core.Styles;
import com.aetherianartificer.switchboard.core.ValueStore;
import com.aetherianartificer.switchboard.core.Wire;
import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import java.util.stream.IntStream;

/**
 * Times what Switchboard does with 1 to 1000 mods of 30 settings each: the reads mods make during play, loading
 * and syncing a world, and the wizard's work per frame and per click. Not part of the normal test run:
 * {@code gradlew :1.21.1-neoforge:test -Pbench}. Results print and go to {@code switchboard.benchOut}.
 */
@Tag("bench")
class SwitchboardBench {
    static final int[] MODS = {1, 10, 100, 1000};
    static final int PER_MOD = 30;
    static volatile boolean CONFIG_FLAG = true;
    static volatile int sink;

    static final SettingKey<Boolean> GORE = SettingKey.shared("gore", SettingType.bool(), true);
    static final SettingKey<Integer> UI_SCALE = SettingKey.player("mod0000:ui.scale", SettingType.integer(1, 4), 2);

    /** One fake mod: settings of every kind, three tabs, a sub-page, a dial and two play styles. */
    record Mod(Stage stage, SettingKey<Boolean> flag, SettingKey<Boolean> plain, SettingKey<Boolean> backed,
               SettingKey<String> calendar, List<SettingKey<?>> all) {}

    static Mod mod(int i) {
        String id = String.format(Locale.ROOT, "mod%04d", i);
        List<SettingKey<?>> all = new ArrayList<>();
        List<SettingKey<Boolean>> bools = new ArrayList<>();
        for (int b = 0; b < 17; b++) bools.add(SettingKey.of(id + ":needs.flag_" + b, SettingType.bool(), b % 2 == 0));
        List<SettingKey<Integer>> ints = new ArrayList<>();
        for (int n = 0; n < 4; n++) ints.add(SettingKey.of(id + ":tuning.amount_" + n, SettingType.integer(0, 100), 50));
        List<SettingKey<String>> choices = new ArrayList<>();
        for (int c = 0; c < 3; c++) choices.add(SettingKey.of(id + ":pace.mode_" + c, SettingType.choice("a", "b", "c", "d", "e", "f"), "c"));
        SettingKey<String> calendar = SettingKey.of(id + ":calendar", SettingType.choice(() -> IntStream.range(0, 40)
                .mapToObj(j -> Choices.Option.of("calendar_" + j)).toList()), "calendar_0");
        SettingKey<Boolean> backed1 = SettingKey.backedBy(id + ":config.one", SettingType.bool(), () -> CONFIG_FLAG);
        SettingKey<Boolean> backed2 = SettingKey.backedBy(id + ":config.two", SettingType.bool(), () -> !CONFIG_FLAG);
        SettingKey<Double> rate = SettingKey.of(id + ":tuning.rate", SettingType.decimal(0, 4), 1.0);
        SettingKey<String> name = SettingKey.of(id + ":misc.name", SettingType.text(32), "village");
        all.addAll(bools);
        all.addAll(ints);
        all.addAll(choices);
        all.add(calendar);
        all.add(backed1);
        all.add(backed2);
        all.add(rate);
        all.add(name);
        all.add(GORE);

        List<Element> tab1 = new ArrayList<>();
        tab1.add(Element.dial("needs", id + ".needs", "details",
                Element.level("options.on", Map.of(bools.get(0), true, bools.get(1), true, bools.get(2), true)),
                Element.level("options.off", Map.of(bools.get(0), false, bools.get(1), false, bools.get(2), false))));
        for (int b = 3; b < 10; b++) tab1.add(Element.toggle(bools.get(b)));
        tab1.add(Element.toggle(GORE));
        List<Element> tab2 = new ArrayList<>();
        for (int b = 10; b < 17; b++) tab2.add(Element.toggle(bools.get(b)));
        for (SettingKey<Integer> k : ints) tab2.add(Element.slider(k));
        tab2.add(Element.link("more", id + ".more"));
        List<Element> tab3 = new ArrayList<>();
        for (SettingKey<String> k : choices) tab3.add(Element.cycle(k));
        tab3.add(Element.cycle(calendar));
        tab3.add(Element.toggle(backed1));
        tab3.add(Element.toggle(backed2));
        List<Element> more = List.of(Element.slider(rate), Element.field(name));

        Stage.Builder b = Stage.builder(id).rank(100 + (i * 37) % 900)
                .tab(Page.of("general", id + ".general", tab1.toArray(Element[]::new)))
                .tab(Page.of("tuning", id + ".tuning", tab2.toArray(Element[]::new)))
                .tab(Page.of("pace", id + ".pace", tab3.toArray(Element[]::new)))
                .page(Page.of("details", id + ".details", Element.toggle(bools.get(0)), Element.toggle(bools.get(1)), Element.toggle(bools.get(2))))
                .page(Page.of("more", id + ".more", more.toArray(Element[]::new)))
                .settings(all.toArray(SettingKey[]::new))
                .style(PlayStyle.COZY, Map.of(bools.get(3), false, bools.get(4), false, ints.get(0), 20))
                .style(PlayStyle.HARD, Map.of(bools.get(3), true, bools.get(4), true, ints.get(0), 90));
        if (i > 0 && i % 3 == 0) b.after(String.format(Locale.ROOT, "mod%04d", i - 1));
        return new Mod(b.build(), bools.get(5), bools.get(6), backed1, calendar, all);
    }

    /** Everything one world size needs: stages, registry, world and modpack values, a draft. */
    static final class World {
        final List<Mod> mods = new ArrayList<>();
        final List<Stage> stages = new ArrayList<>();
        final Map<String, JsonElement> world = new LinkedHashMap<>();
        final Map<String, JsonElement> pack = new LinkedHashMap<>();
        final Set<String> locked = new LinkedHashSet<>();
        List<Stage> ordered;
        SettingRegistry registry;
        Map<String, JsonElement> effective;

        World(int count) {
            for (int i = 0; i < count; i++) {
                Mod m = mod(i);
                mods.add(m);
                stages.add(m.stage());
                int k = 0;
                for (SettingKey<?> key : m.all()) {
                    if (key.isShared()) continue;
                    JsonElement value = sample(key);
                    if (k % 3 == 0) world.put(key.id(), value);
                    if (k % 6 == 1) pack.put(key.id(), value);
                    if (k % 15 == 2) {
                        pack.put(key.id(), value);
                        locked.add(key.id());
                    }
                    k++;
                }
                world.put(m.flag().id(), new JsonPrimitive(false));
                world.put(m.calendar().id(), new JsonPrimitive("calendar_7"));
            }
            ordered = StageOrder.sort(stages).order();
            registry = SettingRegistry.build(ordered).registry();
            effective = new LinkedHashMap<>(pack);
            world.forEach((id, v) -> { if (!locked.contains(id)) effective.put(id, v); });
        }

        static JsonElement sample(SettingKey<?> key) {
            if (key.type() instanceof SettingType.Bool) return new JsonPrimitive(true);
            if (key.type() instanceof SettingType.IntRange) return new JsonPrimitive(42);
            if (key.type() instanceof SettingType.DecimalRange) return new JsonPrimitive(2.5);
            if (key.type() instanceof SettingType.Choice) return new JsonPrimitive("e");
            if (key.type() instanceof SettingType.DynamicChoice) return new JsonPrimitive("calendar_3");
            return new JsonPrimitive("town");
        }

        Draft draft() {
            return new Draft(registry, world, pack, locked);
        }
    }

    record Row(String group, String name, int mods, double ns) {}

    final List<Row> rows = new ArrayList<>();

    @Test
    @Timeout(value = 60, unit = TimeUnit.MINUTES)
    void run() throws IOException {
        Path players = Files.createTempFile("switchboard-bench", ".json");
        Files.writeString(players, "{\"mod0000:ui.scale\": 3}", StandardCharsets.UTF_8);
        PlayerStore.load(players);
        for (int count : MODS) {
            World w = new World(count);
            Mod first = w.mods.get(0);
            Mod last = w.mods.get(w.mods.size() - 1);
            ValueStore.apply(w.registry, w.effective);

            // During play: mods read settings, often every tick.
            time("play", "get: world's value", count, () -> Switchboard.get(last.flag()) ? 1 : 0);
            time("play", "get: default", count, () -> Switchboard.get(last.plain()) ? 1 : 0);
            time("play", "get: from config file", count, () -> Switchboard.get(last.backed()) ? 1 : 0);
            time("play", "get: shared", count, () -> Switchboard.get(GORE) ? 1 : 0);
            time("play", "get: run-time choice", count, () -> Switchboard.get(last.calendar()).length());
            time("play", "get: player setting", count, () -> Switchboard.get(UI_SCALE));

            // Starting a world and keeping clients in sync.
            time("load", "order stages", count, () -> StageOrder.sort(w.stages).order().size());
            time("load", "build setting registry", count, () -> SettingRegistry.build(w.ordered).registry().all().size());
            time("load", "apply values in effect", count, () -> {
                ValueStore.clear();
                return ValueStore.apply(w.registry, w.effective).size();
            });
            ValueStore.apply(w.registry, w.effective);
            Map<String, JsonElement> moved = new LinkedHashMap<>(w.effective);
            boolean[] toggle = {false};
            time("load", "re-apply after one change (a save)", count, () -> {
                toggle[0] = !toggle[0];
                moved.put(last.flag().id(), new JsonPrimitive(toggle[0]));
                return ValueStore.apply(w.registry, moved).size();
            });
            String open = Wire.encode(new Wire.Open(true, w.world, w.pack, w.locked, w.ordered.stream().map(Stage::id).toList(), null, null));
            time("load", "wizard packet: encode + decode", count, () -> Wire.decodeOpen(Wire.encode(new Wire.Open(true, w.world, w.pack,
                    w.locked, w.ordered.stream().map(Stage::id).toList(), null, null))).world().size());
            String packText = PackFile.export(PackFile.Pack.EMPTY, w.effective);
            time("load", "read modpack file", count, () -> PackFile.parse(packText).pack().values().size());
            sink ^= open.length();

            // The wizard.
            Draft draft = w.draft();
            draft.set(first.plain(), false);
            List<Flow.Step> steps = Flow.of(w.ordered);
            var styles = Styles.merged(w.ordered);
            List<SettingKey<?>> page = last.all();
            time("wizard", "open the draft", count, () -> w.draft().worldValues().size());
            time("wizard", "read one page (30 values)", count, () -> {
                int h = 0;
                for (SettingKey<?> key : page) h += java.util.Objects.hashCode(draft.get(key));
                return h;
            });
            time("wizard", "side list each frame (changes)", count, () -> draft.changed().size());
            boolean[] flip = {false};
            time("wizard", "change a value", count, () -> {
                flip[0] = !flip[0];
                draft.set(last.plain(), flip[0]);
                return draft.changed().size();
            });
            time("wizard", "play style check", count, () -> java.util.Objects.hashCode(Styles.current(draft, styles)));
            time("wizard", "search: index (once a wizard)", count, () -> SettingSearch.index(steps, SettingKey::path, Stage::id).hashCode());
            var index = SettingSearch.index(steps, SettingKey::path, Stage::id);
            time("wizard", "search keystroke (few hits)", count, () -> SettingSearch.find(index, "amount_3 " + last.stage().id(), 60).size());
            time("wizard", "search keystroke (no hits)", count, () -> SettingSearch.find(index, "nothing matches", 60).size());
        }
        ValueStore.clear();
        report();
    }

    /** Nanoseconds per call: warmed up, then the median of five timed rounds. Very slow calls are timed once. */
    void time(String group, String name, int mods, Supplier<Object> op) {
        long t0 = System.nanoTime();
        sink ^= java.util.Objects.hashCode(op.get());
        long once = System.nanoTime() - t0;
        double ns;
        if (once > 2_000_000_000L) {
            ns = once;
        } else {
            long batch = Math.max(1, 20_000_000L / Math.max(1, once));
            long warmEnd = System.nanoTime() + 400_000_000L;
            while (System.nanoTime() < warmEnd) for (long i = 0; i < batch; i++) sink ^= java.util.Objects.hashCode(op.get());
            // Re-estimate once warm, then five rounds of about 60 ms.
            long s = System.nanoTime();
            for (long i = 0; i < batch; i++) sink ^= java.util.Objects.hashCode(op.get());
            double per = Math.max(1, (System.nanoTime() - s) / (double) batch);
            long iters = Math.max(1, (long) (60_000_000L / per));
            double[] rounds = new double[5];
            for (int r = 0; r < rounds.length; r++) {
                long a = System.nanoTime();
                for (long i = 0; i < iters; i++) sink ^= java.util.Objects.hashCode(op.get());
                rounds[r] = (System.nanoTime() - a) / (double) iters;
            }
            Arrays.sort(rounds);
            ns = rounds[2];
        }
        rows.add(new Row(group, name, mods, ns));
        System.out.printf(Locale.ROOT, "  %-7s %-34s %5d mods  %s%n", group, name, mods, fmt(ns));
    }

    static String fmt(double ns) {
        if (ns < 1_000) return String.format(Locale.ROOT, "%.1f ns", ns);
        if (ns < 1_000_000) return String.format(Locale.ROOT, "%.2f µs", ns / 1_000);
        if (ns < 1_000_000_000) return String.format(Locale.ROOT, "%.2f ms", ns / 1_000_000);
        return String.format(Locale.ROOT, "%.2f s", ns / 1_000_000_000);
    }

    void report() throws IOException {
        StringBuilder out = new StringBuilder();
        out.append(String.format(Locale.ROOT, "%-7s %-34s", "", "mods →"));
        for (int m : MODS) out.append(String.format(Locale.ROOT, "%12d", m));
        out.append('\n');
        Map<String, Map<Integer, Double>> table = new LinkedHashMap<>();
        Map<String, String> groups = new LinkedHashMap<>();
        for (Row r : rows) {
            table.computeIfAbsent(r.name(), k -> new LinkedHashMap<>()).put(r.mods(), r.ns());
            groups.put(r.name(), r.group());
        }
        table.forEach((name, byMods) -> {
            out.append(String.format(Locale.ROOT, "%-7s %-34s", groups.get(name), name));
            for (int m : MODS) out.append(String.format(Locale.ROOT, "%12s", fmt(byMods.getOrDefault(m, Double.NaN))));
            out.append('\n');
        });
        System.out.println(out);
        String to = System.getProperty("switchboard.benchOut");
        if (to != null && !to.isBlank()) {
            Path file = Path.of(to);
            Files.createDirectories(file.getParent());
            Files.writeString(file, out.toString(), StandardCharsets.UTF_8);
        }
    }
}
