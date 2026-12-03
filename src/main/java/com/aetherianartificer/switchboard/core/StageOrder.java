package com.aetherianartificer.switchboard.core;

import com.aetherianartificer.switchboard.api.v1.Stage;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Puts stages in wizard order, the same on every machine.
 *
 * <ol>
 *   <li>{@code after}/{@code before} constraints between installed stages (unknown names are ignored).</li>
 *   <li>Among stages free to go next: lower rank first (the modpack can override a stage's rank).</li>
 *   <li>Same rank: stage id, alphabetically.</li>
 *   <li>A constraint loop is broken by placing the loop's first stage under rules 2 and 3, with a warning.</li>
 * </ol>
 */
public final class StageOrder {
    private StageOrder() {}

    public record Result(List<Stage> order, List<String> warnings) {}

    public static Result sort(Collection<Stage> stages) {
        return sort(stages, Map.of(), Set.of());
    }

    /**
     * @param rankOverrides the modpack's rank for a stage, by id
     * @param hidden        stage ids the modpack leaves out of the wizard
     */
    public static Result sort(Collection<Stage> stages, Map<String, Integer> rankOverrides, Set<String> hidden) {
        List<String> warnings = new ArrayList<>();
        Map<String, Stage> byId = new TreeMap<>();
        for (Stage stage : stages) {
            if (hidden.contains(stage.id())) continue;
            if (byId.putIfAbsent(stage.id(), stage) != null) warnings.add("two stages named " + stage.id() + "; keeping the first");
        }
        Comparator<Stage> priority = Comparator
                .comparingInt((Stage s) -> rankOverrides.getOrDefault(s.id(), s.rank()))
                .thenComparing(Stage::id);

        Map<String, Set<String>> next = new HashMap<>();
        Map<String, Integer> waitingOn = new HashMap<>();
        for (String id : byId.keySet()) {
            next.put(id, new TreeSet<>());
            waitingOn.put(id, 0);
        }
        for (Stage stage : byId.values()) {
            for (String earlier : stage.after()) edge(earlier, stage.id(), byId, next, waitingOn);
            for (String later : stage.before()) edge(stage.id(), later, byId, next, waitingOn);
        }

        PriorityQueue<Stage> ready = new PriorityQueue<>(priority);
        for (Stage stage : byId.values()) if (waitingOn.get(stage.id()) == 0) ready.add(stage);
        List<Stage> order = new ArrayList<>(byId.size());
        Set<String> placed = new HashSet<>();
        while (order.size() < byId.size()) {
            if (ready.isEmpty()) {
                // Everything left waits on something else left: a loop. Break it at the stage that would lead.
                List<Stage> left = byId.values().stream().filter(s -> !placed.contains(s.id())).sorted(priority).toList();
                Stage forced = left.get(0);
                warnings.add("stage order constraints loop among " + left.stream().map(Stage::id).toList()
                        + "; placing " + forced.id() + " first");
                ready.add(forced);
            }
            Stage stage = ready.poll();
            if (!placed.add(stage.id())) continue;
            order.add(stage);
            for (String later : next.get(stage.id())) {
                int left = waitingOn.merge(later, -1, Integer::sum);
                if (left == 0 && !placed.contains(later)) ready.add(byId.get(later));
            }
        }
        return new Result(List.copyOf(order), List.copyOf(warnings));
    }

    private static void edge(String from, String to, Map<String, Stage> byId, Map<String, Set<String>> next, Map<String, Integer> waitingOn) {
        if (!byId.containsKey(from) || !byId.containsKey(to)) return;
        if (next.get(from).add(to)) waitingOn.merge(to, 1, Integer::sum);
    }
}
