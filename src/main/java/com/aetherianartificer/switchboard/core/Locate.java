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

    /** Where the setting with this id shows, or null when no page of the stage shows it. */
    public static Spot find(Stage stage, String settingId) {
        List<Page> tabs = stage.tabs();
        // Breadth first, so the shortest way in wins: the tab itself, then one page deep, and so on.
        for (int t = 0; t < tabs.size(); t++) if (shows(tabs.get(t), settingId)) return new Spot(t, List.of());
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
                if (shows(page, settingId)) return new Spot(path.tab(), List.copyOf(pages));
                queue.add(new Path(path.tab(), pages));
            }
        }
        return null;
    }

    private static boolean shows(Page page, String id) {
        for (Element e : page.elements()) {
            SettingKey<?> key = null;
            if (e instanceof Element.Toggle t) key = t.key();
            else if (e instanceof Element.Cycle c) key = c.key();
            else if (e instanceof Element.Slider s) key = s.key();
            else if (e instanceof Element.Field f) key = f.key();
            if (key != null && key.id().equals(id)) return true;
        }
        for (Element e : page.elements()) {
            if (e instanceof Element.Dial d) {
                for (Element.Level level : d.levels()) for (SettingKey<?> key : level.values().keySet()) if (key.id().equals(id)) return true;
            }
        }
        return false;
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
