package com.aetherianartificer.switchboard.core;

import com.aetherianartificer.switchboard.api.v1.Element;
import com.aetherianartificer.switchboard.api.v1.Page;
import com.aetherianartificer.switchboard.api.v1.SettingKey;
import com.aetherianartificer.switchboard.api.v1.Stage;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Where a setting lives inside a stage, so the Review step can open exactly that page: which tab, and the
 * chain of sub-pages from that tab (by links and dials' "...") that leads to its control. A control on a
 * tab itself, or a dial on a tab that sets it, counts as being on the tab.
 */
public final class Locate {
    private Locate() {}

    /** A tab index and the sub-pages to open from it, in order; empty when the setting is on the tab. */
    public record Spot(int tab, List<String> pages) {}

    private record Path(int tab, List<String> pages) {}

    /** Every setting's spot, worked out once per stage: stages never change after they are built. */
    private static final Map<Stage, Map<String, Spot>> SPOTS = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    /** Where the setting with this id shows, or null when no page of the stage shows it. */
    public static Spot find(Stage stage, String settingId) {
        return SPOTS.computeIfAbsent(stage, Locate::all).get(settingId);
    }

    /** Whether some page of the stage shows this setting. */
    public static boolean shown(Stage stage, String settingId) {
        return find(stage, settingId) != null;
    }

    /**
     * One walk of the stage's pages, breadth first, so the shortest way in wins: the tabs themselves, then one
     * page deep, and so on. A setting keeps the first spot it is found at.
     */
    private static Map<String, Spot> all(Stage stage) {
        Map<String, Spot> out = new java.util.HashMap<>();
        List<Page> tabs = stage.tabs();
        for (int t = 0; t < tabs.size(); t++) {
            Spot spot = new Spot(t, List.of());
            for (String id : shownIds(tabs.get(t))) out.putIfAbsent(id, spot);
        }
        Deque<Path> queue = new ArrayDeque<>();
        Set<String> seen = new HashSet<>();
        for (int t = 0; t < tabs.size(); t++) {
            seen.add(tabs.get(t).id());
            queue.add(new Path(t, List.of()));
        }
        while (!queue.isEmpty()) {
            Path path = queue.poll();
            Page here = path.pages().isEmpty() ? tabs.get(path.tab()) : stage.page(path.pages().get(path.pages().size() - 1));
            if (here == null) continue;
            for (String next : links(here)) {
                Page page = stage.page(next);
                if (page == null || !seen.add(next)) continue;
                List<String> pages = new ArrayList<>(path.pages());
                pages.add(next);
                Spot spot = new Spot(path.tab(), List.copyOf(pages));
                for (String id : shownIds(page)) out.putIfAbsent(id, spot);
                queue.add(new Path(path.tab(), pages));
            }
        }
        return out;
    }

    /** The settings a page shows: its controls first, then what its dials set. */
    private static List<String> shownIds(Page page) {
        List<String> out = new ArrayList<>();
        for (Element e : page.elements()) {
            SettingKey<?> key = Element.settingOf(e);
            if (key != null) out.add(key.id());
        }
        for (Element e : page.elements()) {
            if (e instanceof Element.Dial d) {
                for (Element.Level level : d.levels()) for (SettingKey<?> key : level.values().keySet()) out.add(key.id());
            }
        }
        return out;
    }

    private static List<String> links(Page page) {
        List<String> out = new ArrayList<>();
        for (Element e : page.elements()) {
            if (e instanceof Element.Link l) out.add(l.pageId());
            else if (e instanceof Element.Dial d && d.detailsPage() != null) out.add(d.detailsPage());
        }
        return out;
    }
}
