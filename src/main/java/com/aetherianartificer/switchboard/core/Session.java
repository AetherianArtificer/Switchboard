package com.aetherianartificer.switchboard.core;

import com.aetherianartificer.switchboard.api.v1.Page;
import com.aetherianartificer.switchboard.api.v1.Stage;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * Where the player is in the wizard. On a first run the steps unlock in order: any step already reached
 * can be revisited, the next one is reached with Next. Opened by command, every step is open.
 * Inside a stage, links open sub-pages on a stack; changing step returns to the stage's first page.
 */
public final class Session {
    private final List<Flow.Step> steps;
    private final Draft draft;
    private final boolean firstRun;
    private final Set<Integer> visited = new TreeSet<>();
    private final Deque<String> pages = new ArrayDeque<>();
    private int current;
    private int furthest;
    private int tab;

    public Session(List<Flow.Step> steps, Draft draft, boolean firstRun, String openAt) {
        if (steps.isEmpty()) throw new IllegalArgumentException("a wizard needs at least one step");
        this.steps = List.copyOf(steps);
        this.draft = draft;
        this.firstRun = firstRun;
        int start = 0;
        if (!firstRun && openAt != null) {
            for (int i = 0; i < steps.size(); i++) if (openAt.equals(steps.get(i).id())) start = i;
        }
        this.current = start;
        this.furthest = start;
        visited.add(start);
    }

    public List<Flow.Step> steps() { return steps; }
    public Draft draft() { return draft; }
    public boolean firstRun() { return firstRun; }
    public int current() { return current; }
    public Flow.Step step() { return steps.get(current); }
    public boolean isFirst() { return current == 0; }
    public boolean isLast() { return current == steps.size() - 1; }
    public boolean visited(int index) { return visited.contains(index); }

    public boolean canGoTo(int index) {
        if (index < 0 || index >= steps.size()) return false;
        return !firstRun || index <= furthest + (index == current + 1 ? 1 : 0);
    }

    public boolean goTo(int index) {
        if (!canGoTo(index)) return false;
        current = index;
        furthest = Math.max(furthest, index);
        visited.add(index);
        pages.clear();
        tab = 0;
        return true;
    }

    /** The tab on screen within the current stage. */
    public int tab() {
        return tab;
    }

    /** Switches to another tab of the current stage, back on its own page. */
    public boolean selectTab(int index) {
        Stage stage = step().stage();
        if (stage == null || index < 0 || index >= stage.tabs().size()) return false;
        tab = index;
        pages.clear();
        return true;
    }

    public boolean next() {
        return goTo(current + 1);
    }

    public boolean back() {
        return goTo(current - 1);
    }

    /** "Use defaults for the rest": every remaining step counts as walked, and the last step shows. */
    public void skipToEnd() {
        for (int i = 0; i < steps.size(); i++) visited.add(i);
        furthest = steps.size() - 1;
        current = steps.size() - 1;
        pages.clear();
        tab = 0;
    }

    /**
     * Goes to the exact page where a setting of a stage shows: its step, its tab, and down the sub-pages that
     * lead to it. Stays on the stage's first page when no page shows it. False when the step can't be reached.
     */
    public boolean goToSetting(String stageId, String settingId) {
        int index = indexOf(stageId);
        if (index < 0 || !goTo(index)) return false;
        Locate.Spot spot = Locate.find(step().stage(), settingId);
        if (spot == null) return true;
        selectTab(spot.tab());
        for (String page : spot.pages()) openPage(page);
        return true;
    }

    /** The step showing this stage, or -1. */
    public int indexOf(String stageId) {
        for (int i = 0; i < steps.size(); i++) if (stageId.equals(steps.get(i).id())) return i;
        return -1;
    }

    /** The page on screen for a stage step, or null on Welcome and Review. */
    public Page page() {
        Stage stage = step().stage();
        if (stage == null || !stage.hasPages()) return null;
        if (!pages.isEmpty()) {
            Page page = stage.page(pages.peek());
            if (page != null) return page;
        }
        return stage.tabs().get(Math.min(tab, stage.tabs().size() - 1));
    }

    public boolean openPage(String pageId) {
        Stage stage = step().stage();
        if (stage == null || stage.page(pageId) == null) return false;
        pages.push(pageId);
        return true;
    }

    public void closePage() {
        pages.poll();
    }

    public boolean onSubPage() {
        return !pages.isEmpty();
    }

    /** The page under the one on screen, for the way back, or null on a stage's first page. */
    public Page parentPage() {
        Stage stage = step().stage();
        if (stage == null || pages.isEmpty()) return null;
        List<String> stack = new ArrayList<>(pages);
        return stack.size() >= 2 ? stage.page(stack.get(1)) : stage.tabs().get(Math.min(tab, stage.tabs().size() - 1));
    }

    /** Stages whose step the player reached, to mark as set up on save. */
    public List<String> finishedStageIds() {
        List<String> out = new ArrayList<>();
        for (int i : visited) {
            Flow.Step step = steps.get(i);
            if (step.stage() != null) out.add(step.stage().id());
        }
        return out;
    }
}
