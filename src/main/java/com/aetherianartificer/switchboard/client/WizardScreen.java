package com.aetherianartificer.switchboard.client;

import com.aetherianartificer.switchboard.api.v1.Element;
import com.aetherianartificer.switchboard.api.v1.Page;
import com.aetherianartificer.switchboard.api.v1.SettingKey;
import com.aetherianartificer.switchboard.api.v1.SettingType;
import com.aetherianartificer.switchboard.api.v1.Stage;
import com.aetherianartificer.switchboard.core.Draft;
import com.aetherianartificer.switchboard.core.Flow;
import com.aetherianartificer.switchboard.core.Sections;
import com.aetherianartificer.switchboard.core.Session;
import com.aetherianartificer.switchboard.core.Styles;
import com.aetherianartificer.switchboard.core.Wire;
import com.aetherianartificer.switchboard.net.SaveC2S;
import com.aetherianartificer.switchboard.net.SwitchboardNet;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonPrimitive;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.components.tabs.Tab;
import net.minecraft.client.gui.components.tabs.TabManager;
import net.minecraft.client.gui.components.TabButton;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.IntFunction;

/**
 * The setup wizard every stage shares, drawn as Townstead's Switchboard is.
 *
 * <ul>
 *   <li>The tab bar along the top is the current mod's own tabs (Townstead's General, Peoples, More), or one
 *       tab named for the mod. Its tabs are full-width buttons with gray hints, dials two to a row.</li>
 *   <li>A slim line above the footer says which mod of how many this is, with arrows to the mods either side.</li>
 *   <li>The footer is Back and Next (Finish on the last mod) for a new world, Done and Cancel when opened by
 *       command, Continue when only one mod takes part.</li>
 *   <li>A "..." or a link opens a sub-page: a title and gray intro over a label-left settings list, with
 *       Defaults and Done, as Townstead's detail screens.</li>
 * </ul>
 */
public class WizardScreen extends MenuBackgroundScreen {
    private static final int MAX_COLUMN = 310;
    private static final int TAB_WIDTH = 130;
    private static final int ROW = 20;
    private int column = MAX_COLUMN;
    private int contentX;
    private int contentW;
    private int sideX;
    private int sideW;
    private boolean rtl;
    private double sideScroll;
    /** Where the side list's rows start: under the header, the progress bar and the search box. */
    private static final int LIST_TOP = 46;
    private String query = "";
    /** The results list scrolls on its own, so it always starts at the top whatever the mod list was showing. */
    private double hitScroll;
    private final List<com.aetherianartificer.switchboard.core.SettingSearch.Hit> hits = new ArrayList<>();
    private static final int HEADING = 14;
    private final List<Sections.Row> sideRows = new ArrayList<>();
    private final List<Integer> sideRowY = new ArrayList<>();
    private int sideHeight;
    private static final int TEXT = 0xFFFFFF;
    private static final int HINT = 0xA0A0A0;
    private static final int STEP_LINE = 46;
    /** Room above the footer for the gray line of keyboard shortcuts. */
    private static final int KEYS_LINE = 11;

    /** Over this many options a cycle draws as a dropdown. */
    private static final int MANY_OPTIONS = 8;
    private static final int PREVIEW_GAP = 6;

    private final boolean player;
    private final Session session;
    private final Draft draft;
    private final Map<String, Map<SettingKey<?>, Object>> styles;
    private TabManager tabManager = new TabManager(w -> {}, w -> {});
    private final List<PageTab> tabs = new ArrayList<>();
    /** In tab order. A tab button alone does nothing when clicked; vanilla's tab bar, which these are not in, does it. */
    private final List<TabButton> tabButtons = new ArrayList<>();
    private PagePanel panel;
    private RowList list;
    /** The footer button Enter presses: Continue, Next, Finish or Done. */
    private Button primary;
    /** The stage that owns each setting in this wizard, for the side list's counts and Review. */
    private final Map<String, String> owners = new java.util.HashMap<>();
    /** Per-step change counts for the side list, worked out again only when the draft changes. */
    private int[] counts;
    private int countsVersion = -1;
    /** Whether any mod has an icon: textures don't come and go while the wizard is open. */
    private Boolean iconSlot;
    /** Search text of every setting, made on the first keystroke. */
    private com.aetherianartificer.switchboard.core.SettingSearch.Index searchIndex;
    private Screen returnTo;
    private boolean dirty;
    private String shownAt = "";
    private int prevTarget = -1;
    private int nextTarget = -1;
    private int arrowsY;
    private int prevX;
    private int nextX;

    /** A tab with no widgets of its own; the screen swaps its content when the selection changes. */
    private record PageTab(int index, Component title) implements Tab {
        @Override public Component getTabTitle() { return title; }
        @Override public void visitChildren(Consumer<AbstractWidget> consumer) {}
        @Override public void doLayout(ScreenRectangle rectangle) {}
    }

    WizardScreen(Session session) {
        this(session, false);
    }

    /** The screen for players' own settings: the same pages, saved on this computer. */
    static WizardScreen forPlayer(Session session) {
        return new WizardScreen(session, true);
    }

    private WizardScreen(Session session, boolean player) {
        super(Component.translatable(player ? "switchboard.player.title" : "switchboard.title"));
        this.player = player;
        this.session = session;
        this.draft = session.draft();
        List<Stage> stages = new ArrayList<>();
        for (Flow.Step step : session.steps()) if (step.stage() != null) stages.add(step.stage());
        this.styles = Styles.merged(stages);
        // The first step to list a setting owns it, as the side list counts it.
        for (Stage stage : stages) for (SettingKey<?> key : stage.settings()) owners.putIfAbsent(key.id(), stage.id());
        draft.onChange(() -> dirty = true);
    }

    Session session() {
        return session;
    }

    /** Finish, as the button does (the dev screenshot walk ends with it). */
    void finish() {
        save();
    }

    /** Types into the side list's search (the dev screenshot walk). */
    void search(String text) {
        query = text;
        hitScroll = 0;
        rebuildWidgets();
    }

    /** Redraws after the session moved from outside (the dev screenshot walk). */
    void refresh() {
        rebuildWidgets();
    }

    /** The screen this wizard opened over (another mod's first-join screen); it comes back on close. */
    WizardScreen returnTo(Screen screen) {
        this.returnTo = screen;
        return this;
    }

    private int left() {
        return contentX + (contentW - column) / 2;
    }

    private int centerX() {
        return contentX + contentW / 2;
    }

    /**
     * The list of mods sits on the left (on the right for right-to-left languages), and the page fills the
     * rest. A window too narrow for both drops the list and shows the step line above the footer instead.
     */
    private void layoutAreas() {
        String code = minecraft.getLanguageManager().getSelected();
        var language = minecraft.getLanguageManager().getLanguage(code);
        rtl = language != null && language.bidirectional();
        sideW = many() && width >= 400 ? Math.max(112, Math.min(170, width * 28 / 100)) : 0;
        sideX = rtl ? width - sideW : 0;
        contentX = rtl ? 0 : sideW;
        contentW = width - sideW;
        column = Math.min(MAX_COLUMN, contentW - 24);
        // The rows, with a heading where each rank band starts, and where each sits from the list's top.
        sideRows.clear();
        sideRowY.clear();
        sideRows.addAll(Sections.rows(session.steps()));
        int y = 0;
        int currentY = 0;
        for (Sections.Row r : sideRows) {
            if (r.heading() && y > 0) y += 4;
            sideRowY.add(y);
            if (!r.heading() && r.step() == session.current()) currentY = y;
            y += r.heading() ? HEADING : ROW;
        }
        sideHeight = y;
        // Keep the current mod in view in a long list.
        int rowTop = LIST_TOP + currentY;
        double view = height - 8 - LIST_TOP;
        if (rowTop - sideScroll < LIST_TOP) sideScroll = rowTop - LIST_TOP;
        if (rowTop + ROW - sideScroll > LIST_TOP + view) sideScroll = rowTop + ROW - LIST_TOP - view;
        sideScroll = Math.max(0, sideScroll);
    }

    private boolean stepLine() {
        return many() && sideW == 0;
    }

    private boolean ownTabs() {
        Stage stage = session.step().stage();
        return stage != null && stage.tabs().size() > 1;
    }

    /** Whether the tab bar is on screen; a sub-page has none. */
    private boolean onTabs() {
        return ownTabs() && !session.onSubPage();
    }

    private boolean many() {
        return session.steps().size() > 1;
    }

    @Override
    protected void init() {
        // Keep the scroll position when only values changed, not when the page did.
        String at = session.current() + "/" + session.tab() + "/" + (session.page() == null ? "" : session.page().id());
        boolean same = at.equals(shownAt);
        double panelScroll = same && panel != null ? panel.scroll() : 0;
        double listScroll = same && list != null ? list.getScrollAmount() : 0;
        shownAt = at;
        dirty = false;
        panel = null;
        list = null;
        primary = null;

        layoutAreas();
        tabs.clear();
        if (sideW > 0) {
            net.minecraft.client.gui.components.EditBox search = new net.minecraft.client.gui.components.EditBox(font,
                    sideX + 6, 26, sideW - 13, 14, Component.translatable("switchboard.search"));
            search.setHint(Component.translatable("switchboard.search").withStyle(ChatFormatting.DARK_GRAY));
            search.setMaxLength(60);
            search.setValue(query);
            search.setResponder(text -> {
                query = text;
                hitScroll = 0;
                findHits();
            });
            addRenderableWidget(search);
            findHits();
        }
        if (session.onSubPage() && !pictured(session.page())) {
            subPage(listScroll);
            return;
        }
        int top = ownTabs() && !session.onSubPage() ? tabRow() + 16 : 44;
        int bottom = height - 36 - KEYS_LINE - (stepLine() && !session.onSubPage() ? 16 : 0);
        Element.Preview pinned = pinned(session.page());
        if (pinned != null) {
            int h = Math.min(pinned.height(), Math.max(16, (bottom - top) * 45 / 100));
            // Reserve space for the first gallery row and its captions at large GUI scales.
            if (session.step().stage()!=null && session.step().stage().id().equals("appearance")) {
                int cardHeight=Math.max(24,((column-8)/3)*9/16)+13;
                h=Math.min(h,Math.max(32,bottom-top-cardHeight-PREVIEW_GAP-20));
            }
            var picture=addRenderableWidget(new PreviewWidget(left(), top, column, h, pinned, draft));
            picture.panel=() -> panel;
            top += h + PREVIEW_GAP;
        }
        panel = new PagePanel(left(), column, top, bottom);
        Flow.Step step = session.step();
        switch (step.kind()) {
            case WELCOME -> welcome();
            case REVIEW -> review();
            case STAGE -> tab(step.stage());
        }
        addRenderableWidget(panel);
        panel.setScroll(panelScroll);
        if (session.onSubPage()) pageFooter(session.page());
        else footer();
    }

    /** A page with pictures needs rows taller than the settings list's, so it draws as a tab does. */
    private static boolean pictured(Page page) {
        return page.elements().stream().anyMatch(e -> e instanceof Element.Gallery || e instanceof Element.Preview);
    }

    /** The page's first preview, which stays above the page as it scrolls, or null. */
    private Element.Preview pinned(Page page) {
        if (page == null) return null;
        for (Element e : page.elements()) if (e instanceof Element.Preview p && p.visible().test(draft)) return p;
        return null;
    }

    @Override
    protected void rebuildWidgets() {
        // Rebuilding clears the focus; a control being changed by keyboard keeps it.
        String focused = focusedId();
        super.rebuildWidgets();
        if (focused != null && panel != null && panel.refocus(focused)) setFocused(panel);
    }

    private boolean pickTab(int index) {
        if (index < 0 || index == session.tab() || !session.selectTab(index)) return false;
        rebuildWidgets();
        return true;
    }

    private String focusedId() {
        GuiEventListener focus = getFocused();
        while (focus instanceof ContainerEventHandler c && c.getFocused() != null) focus = c.getFocused();
        return focus instanceof Refocus r ? r.focusId() : null;
    }

    // ---- The mod's own tabs, the title, and the list of mods

    /** Townstead's kind of tab bar, over the page only, each tab sized for its label. Returns its bottom. */
    private int tabRow() {
        tabs.clear();
        // Tab buttons match the selected tab by identity, and these tabs are new ones.
        tabManager = new TabManager(w -> {}, w -> {});
        tabButtons.clear();
        List<Page> pages = session.step().stage().tabs();
        for (int i = 0; i < pages.size(); i++) tabs.add(new PageTab(i, Labels.of(pages.get(i).titleKey(), pages.get(i).id())));
        int w = Math.min(TAB_WIDTH, (contentW - 16) / tabs.size());
        int x = contentX + (contentW - w * tabs.size()) / 2;
        for (int i = 0; i < tabs.size(); i++) {
            // Right-to-left reads the tabs from the right.
            int at = rtl ? x + (tabs.size() - 1 - i) * w : x + i * w;
            TabButton button = new TabButton(tabManager, tabs.get(i), w, 24);
            button.setX(at);
            button.setY(0);
            addRenderableWidget(button);
            tabButtons.add(button);
        }
        tabManager.setCurrentTab(tabs.get(Math.min(session.tab(), tabs.size() - 1)), false);
        return 24;
    }

    private Component stepTitle(int index) {
        Flow.Step step = session.steps().get(index);
        return switch (step.kind()) {
            case WELCOME -> Component.translatable("switchboard.step.welcome");
            case REVIEW -> Component.translatable("switchboard.step.review");
            case STAGE -> Labels.stage(step.stage());
        };
    }

    // ---- Welcome and Review

    /** The greeting, the global play style, and the way to skip ahead. The side list already shows every mod. */
    private void welcome() {
        long count = session.steps().stream().filter(s -> s.stage() != null).count();
        panel.text(Component.translatable(session.firstRun() ? "switchboard.welcome.intro" : "switchboard.welcome.edit", count), HINT);
        if (!styles.isEmpty()) {
            String current = Styles.current(draft, styles);
            Button style = Button.builder(Component.translatable("switchboard.value", Component.translatable("switchboard.style"),
                            current == null ? Labels.custom() : Labels.style(current)), b -> {
                        String next = Styles.next(current, styles);
                        if (next != null) Styles.apply(draft, styles.get(next));
                    })
                    .bounds(0, 0, column, 20).build();
            String hintKey = current == null ? "switchboard.style.custom.hint" : "switchboard.style." + current + ".hint";
            long mapped = session.steps().stream().filter(st -> st.stage() != null && !st.stage().styles().isEmpty()).count();
            Component hint = I18n.exists(hintKey) ? Component.translatable(hintKey) : Component.empty();
            hint = Component.empty().append(hint).append(" ").append(Component.translatable(
                    mapped == 1 ? "switchboard.style.affects.one" : "switchboard.style.affects", mapped).withStyle(ChatFormatting.DARK_GRAY));
            panel.wide(style, hint, 24, 10);
        }
        if (session.firstRun()) {
            panel.wide(Button.builder(Component.translatable("switchboard.button.defaults"), b -> {
                session.skipToEnd();
                rebuildWidgets();
            }).bounds(0, 0, column, 20).build(), Component.translatable("switchboard.button.defaults.hint"), 24, 8);
        }
    }

    /**
     * What changed, mod by mod: a summary line (play style, how many changes in how many mods), then each
     * mod's heading and its changes as "old → new". Clicking a change opens the exact page it lives on; Undo
     * beside it puts it back; Undo All puts everything back.
     */
    private void review() {
        Map<String, List<String>> byStage = new LinkedHashMap<>();
        for (String id : draft.changed()) byStage.computeIfAbsent(ownerIn(id), k -> new ArrayList<>()).add(id);
        int changes = byStage.values().stream().mapToInt(List::size).sum();

        Component style = null;
        if (!styles.isEmpty()) {
            String current = Styles.current(draft, styles);
            style = Component.translatable("switchboard.value", Component.translatable("switchboard.style"),
                    current == null ? Labels.custom() : Labels.style(current));
        }
        if (changes == 0) {
            if (style != null) panel.text(style, TEXT);
            panel.text(Component.translatable("switchboard.review.none"), HINT);
            return;
        }
        // Each count picks its own singular or plural, so "1 change in 1 mod" and "3 changes in 1 mod" both read right.
        Component summary = Component.translatable("switchboard.review.summary",
                Component.translatable(changes == 1 ? "switchboard.review.count.one" : "switchboard.review.count", changes),
                Component.translatable(byStage.size() == 1 ? "switchboard.review.mods.one" : "switchboard.review.mods", byStage.size()));
        panel.text(style == null ? summary : Component.empty().append(style).append(Component.literal("  ·  ").withStyle(ChatFormatting.DARK_GRAY))
                .append(summary.copy().withStyle(ChatFormatting.GRAY)), TEXT);

        int undoW = Math.max(36, font.width(Component.translatable("switchboard.review.undo_short")) + 10);
        for (Flow.Step step : session.steps()) {
            Stage stage = step.stage();
            if (stage == null || !byStage.containsKey(stage.id())) continue;
            List<String> ids = byStage.get(stage.id());
            int index = session.indexOf(stage.id());
            panel.gap(4);
            panel.row(List.of(new ReviewHeader(column, Labels.stage(stage),
                    Component.translatable(ids.size() == 1 ? "switchboard.review.count.one" : "switchboard.review.count", ids.size()),
                    () -> go(index))), List.of(0), 24);
            for (String id : ids) {
                SettingKey<?> key = draft.registry().key(id);
                ChangeRow row = new ChangeRow(column - undoW - 4, Labels.setting(key), key.isShared() && draft.registry().users(id).size() > 1,
                        valueLabel(key, draft.baselineValue(id)), valueLabel(key, draft.value(id)), () -> {
                            if (session.goToSetting(stage.id(), id)) rebuildWidgets();
                        });
                Button undo = Button.builder(Component.translatable("switchboard.review.undo_short"), b -> draft.revert(id)).size(undoW, 20).build();
                undo.setTooltip(Tooltip.create(Component.translatable("switchboard.review.undo", Labels.value(key, draft.baselineValue(id)))));
                undo.active = !draft.isLocked(id);
                panel.row(List.of(row, undo), List.of(0, column - undoW), 22);
            }
        }
        panel.gap(8);
        panel.wide(Button.builder(Component.translatable("switchboard.review.undo_all"), b -> draft.revertAll())
                .bounds(0, 0, column, 20).build(), null, 24, 0);
    }

    // ---- A mod's tab: full-width buttons with hints, dials two to a row

    private void tab(Stage stage) {
        Page page = session.page();
        if (page == null) return;
        if (ownTabs() && !session.onSubPage() && session.tab() == 0 && stage.descriptionKey() != null && I18n.exists(stage.descriptionKey())) {
            panel.text(Component.translatable(stage.descriptionKey()), HINT);
        }
        List<Element.Dial> dials = new ArrayList<>();
        for (Element element : page.elements()) {
            if (!element.visible().test(draft)) continue;
            if (element instanceof Element.Dial d) {
                dials.add(d);
                continue;
            }
            flushDials(dials);
            if (element instanceof Element.Preview p) {
                if (p != pinned(page)) {
                    panel.row(List.of(new PreviewWidget(0, 0, column, p.height(), p, draft)), List.of(0), p.height() + PREVIEW_GAP);
                }
                continue;
            }
            wideElement(stage, element);
        }
        flushDials(dials);
    }

    private void wideElement(Stage stage, Element element) {
        if (element instanceof Element.Text t) {
            panel.text(Labels.of(t.translationKey(), t.translationKey()), HINT);
        } else if (element instanceof Element.Link l) {
            Button link = Button.builder(Labels.of(l.labelKey(), l.pageId()), b -> {
                if (session.openPage(l.pageId())) rebuildWidgets();
            }).bounds(0, 0, column, 20).build();
            String hint = l.labelKey() + ".hint";
            panel.wide(link, I18n.exists(hint) ? Component.translatable(hint) : null, 24, 8);
        } else if (element instanceof Element.Action a) {
            String hint = a.labelKey() + ".hint";
            panel.wide(actionButton(a), I18n.exists(hint) ? Component.translatable(hint) : null, 24, 8);
        } else if (element instanceof Element.Field f) {
            // A box can't carry its own label, so it sits right of one, as on a settings list.
            StringWidget label = new StringWidget(column - Controls.WIDTH - 4, 20, Labels.setting(f.key()), font).alignLeft();
            String owner = ownerIn(f.key().id());
            boolean borrowed = !draft.isLocked(f.key().id()) && owner != null && !owner.equals(stage.id());
            List<AbstractWidget> controls = new ArrayList<>(field(f.key(), borrowed ? Controls.WIDTH - 44 : Controls.WIDTH));
            List<Integer> xs = lockOrShare(stage, f.key(), controls);
            List<AbstractWidget> row = new ArrayList<>(List.of(label));
            List<Integer> rowXs = new ArrayList<>(List.of(0));
            for (int i = 0; i < controls.size(); i++) {
                row.add(controls.get(i));
                rowXs.add(column - Controls.WIDTH + xs.get(i));
            }
            String fieldHint = f.key().labelKey() + ".hint";
            panel.row(row, rowXs, I18n.exists(fieldHint) ? Component.translatable(fieldHint) : null, 38, 4);
        } else {
            SettingKey<?> key = Element.settingOf(element);
            if (key == null) return;
            String owner = ownerIn(key.id());
            boolean borrowed = !draft.isLocked(key.id()) && owner != null && !owner.equals(stage.id());
            List<AbstractWidget> controls = new ArrayList<>(wideControl(element, borrowed ? column - 44 : column));
            // A choice found at run time with nothing found yet has no row to show.
            if (controls.isEmpty()) return;
            List<Integer> xs = lockOrShare(stage, key, controls);
            Component tip = Labels.tooltip(key);
            if (tip != null && !draft.isLocked(key.id()) && !borrowed) controls.get(0).setTooltip(Tooltip.create(tip));
            String hintKey = key.labelKey() + ".hint";
            Component hint = I18n.exists(hintKey) ? Component.translatable(hintKey) : null;
            if (element instanceof Element.Gallery) {
                // Its name and hint go above the cards.
                panel.text(hint == null ? Labels.setting(key) : Component.empty().append(Labels.setting(key)).append(
                        Component.literal("\n")).append(hint.copy().withStyle(ChatFormatting.GRAY)), TEXT);
                panel.row(controls, xs, controls.get(0).getHeight() + 10);
                return;
            }
            // Read-only shared rows (control and Edit) keep their hint too.
            if (controls.size() == 1) panel.wide(controls.get(0), hint, 38, 4);
            else panel.row(controls, xs, hint, 38, 4);
        }
    }

    /** "Label: ON" toggles, "Label: Value" choices and sliders across the column, as on Townstead's tabs. */
    private List<AbstractWidget> wideControl(Element element, int width) {
        if (element instanceof Element.Toggle t) {
            return List.of(CycleButton.booleanBuilder(Controls.on(), Controls.off()).withInitialValue(Boolean.TRUE.equals(draft.get(t.key())))
                    .create(0, 0, width, 20, Labels.setting(t.key()), (b, v) -> draft.set(t.key(), v)));
        }
        if (element instanceof Element.Cycle c) {
            return cycle(c.key(), width, true);
        }
        if (element instanceof Element.Segmented s) return segmented(s.key(), width, true);
        if (element instanceof Element.Dropdown d) return dropdown(d.key(), width, true);
        if (element instanceof Element.Gallery g) {
            var options = draft.options(g.key()).stream().filter(o -> g.shown().test(draft, o.id())).toList();
            if (options.isEmpty()) return List.of();
            return List.of(new PickWidget.Gallery(g.key().id(), width, g.columns(), Labels.setting(g.key()), options, draft.get(g.key()),
                    o -> optionLabel(g.key(), o), v -> draft.set(g.key(), v), g.card(), draft));
        }
        if (element instanceof Element.Slider s) return number(s.key(), width, true);
        return List.of();
    }

    private List<String> optionIds(SettingKey<String> key) {
        return draft.options(key).stream().map(com.aetherianartificer.switchboard.api.v1.Choices.Option::id).toList();
    }

    /** One choice as a button that cycles ({@code labelled}) or arrows; a long one opens its list instead. */
    private List<AbstractWidget> cycle(SettingKey<String> key, int width, boolean labelled) {
        List<String> options = optionIds(key);
        if (options.isEmpty()) return List.of();
        if (options.size() > MANY_OPTIONS) return dropdown(key, width, labelled);
        String value = draft.get(key);
        String shown = value != null && options.contains(value) ? value : options.get(0);
        if (!labelled) {
            return Controls.stepper(options, shown, o -> optionLabel(key, o), Labels.setting(key), width, v -> draft.set(key, v));
        }
        return List.of(CycleButton.<String>builder(o -> optionLabel(key, o)).withValues(options).withInitialValue(shown)
                .create(0, 0, width, 20, Labels.setting(key), (b, v) -> draft.set(key, v)));
    }

    private List<AbstractWidget> segmented(SettingKey<String> key, int width, boolean labelled) {
        List<String> options = optionIds(key);
        Component label = Labels.setting(key);
        int labelW = labelled ? font.width(label) + 8 : 0;
        if (!PickWidget.Segments.fits(width - labelW, options, o -> optionLabel(key, o))) return cycle(key, width, labelled);
        // Lined up with the rows around it when there is room.
        if (labelled && PickWidget.Segments.fits(width / 2, options, o -> optionLabel(key, o))) labelW = Math.max(labelW, width / 2);
        return List.of(new PickWidget.Segments(key.id(), width, labelW, label, options, draft.get(key), o -> optionLabel(key, o), v -> draft.set(key, v)));
    }

    private List<AbstractWidget> dropdown(SettingKey<String> key, int width, boolean labelled) {
        List<String> options = optionIds(key);
        if (options.isEmpty()) return List.of();
        String value = draft.get(key);
        Component now = value == null ? Component.literal("-") : optionLabel(key, value);
        Component text = labelled ? Component.translatable("switchboard.value", Labels.setting(key), now) : now;
        return List.of(Button.builder(Component.empty().append(text).append(" \u25BC"), b -> minecraft.setScreen(
                new PickScreen(this, Labels.setting(key), options, value, o -> optionLabel(key, o), v -> draft.set(key, v))))
                .size(width, 20).build());
    }

    private Button actionButton(Element.Action a) {
        return Button.builder(Labels.of(a.labelKey(), a.id()), b -> {
            if (a.saves()) save();
            try {
                a.run().accept(draft);
            } catch (RuntimeException e) {
                com.aetherianartificer.switchboard.SwitchboardMod.LOGGER.warn("[Switchboard] action {} failed", a.id(), e);
            }
        }).bounds(0, 0, column, 20).build();
    }

    /** An option's name: a fixed choice's from the lang file, a found one's as the server named it. */
    private Component optionLabel(SettingKey<?> key, String id) {
        if (key.type() instanceof SettingType.DynamicChoice) {
            for (var option : draft.options(key)) {
                if (option.id().equals(id)) return Labels.named(option.nameKey(), option.name());
            }
            return Component.literal(id);
        }
        return Labels.option(key, id);
    }

    /** A value as the player reads it, with found options by their names. */
    private Component valueLabel(SettingKey<?> key, Object value) {
        if (key.type() instanceof SettingType.DynamicChoice && value instanceof String s) return optionLabel(key, s);
        return Labels.value(key, value);
    }

    /**
     * Locks a modpack-locked setting's controls; for a shared setting an earlier mod in this wizard owns,
     * disables them and adds an Edit button that goes to that mod. Returns each control's x, packed from 0.
     */
    private List<Integer> lockOrShare(Stage stage, SettingKey<?> key, List<AbstractWidget> controls) {
        List<Integer> xs = new ArrayList<>();
        if (draft.isLocked(key.id())) {
            for (AbstractWidget c : controls) {
                c.active = false;
                c.setTooltip(Tooltip.create(Component.translatable("switchboard.locked.tooltip")));
            }
            stack(controls, xs);
            return xs;
        }
        String owner = ownerIn(key.id());
        if (owner == null || owner.equals(stage.id())) {
            stack(controls, xs);
            return xs;
        }
        int index = session.indexOf(owner);
        Component from = Component.translatable("switchboard.shared.from", Labels.stage(session.steps().get(index).stage()));
        for (AbstractWidget c : controls) {
            c.active = false;
            c.setTooltip(Tooltip.create(from));
        }
        stack(controls, xs);
        Button edit = Button.builder(Component.translatable("switchboard.shared.edit"), b -> go(index)).size(40, 20).build();
        edit.setTooltip(Tooltip.create(from));
        edit.active = session.canGoTo(index);
        int x = xs.isEmpty() ? 0 : xs.get(xs.size() - 1) + controls.get(controls.size() - 1).getWidth() + 4;
        controls.add(edit);
        xs.add(x);
        return xs;
    }

    /** Lays controls left to right from 0 with Townstead's 4-pixel gap. */
    private static void stack(List<AbstractWidget> controls, List<Integer> xs) {
        int x = 0;
        for (AbstractWidget c : controls) {
            xs.add(x);
            x += c.getWidth() + 4;
        }
    }

    /** Dials sit two to a row, each with a "..." for its details page, 24 apart, as on Townstead's General tab. */
    private void flushDials(List<Element.Dial> dials) {
        int half = (column - 8) / 2;
        for (int i = 0; i < dials.size(); i += 2) {
            List<AbstractWidget> row = new ArrayList<>();
            List<Integer> xs = new ArrayList<>();
            for (int j = i; j < Math.min(dials.size(), i + 2); j++) addDial(dials.get(j), half, (j - i) * (half + 8), row, xs);
            panel.row(row, xs, 24);
        }
        dials.clear();
    }

    private void addDial(Element.Dial dial, int width, int x, List<AbstractWidget> row, List<Integer> xs) {
        int level = dial.levelIn(draft);
        Component value = level >= 0 ? Labels.level(dial.levels().get(level).nameKey()) : Labels.custom();
        Stage stage = session.step().stage();
        boolean details = dial.detailsPage() != null && stage != null && stage.page(dial.detailsPage()) != null;
        Component name = Labels.of(dial.labelKey(), dial.id());
        int more = 20;
        Button button = Button.builder(Component.translatable("switchboard.value", name, value),
                b -> draft.applyLevel(dial, (level + 1) % dial.levels().size())).size(details ? width - more - 4 : width, 20).build();
        if (draft.isLocked(dial)) {
            button.active = false;
            button.setTooltip(Tooltip.create(Component.translatable("switchboard.locked.tooltip")));
        }
        row.add(button);
        xs.add(x);
        if (!details) return;
        Button dots = Button.builder(Component.literal("..."), b -> {
            if (session.openPage(dial.detailsPage())) rebuildWidgets();
        }).size(more, 20).build();
        dots.setTooltip(Tooltip.create(Component.translatable("switchboard.customize", name)));
        row.add(dots);
        xs.add(x + width - more);
    }

    // ---- A sub-page: title, intro, a label-left settings list, Defaults and Done

    private void subPage(double scroll) {
        list = new RowList(this, minecraft, contentW, height - 36 - KEYS_LINE - 44, 44, column);
        list.place(contentX);
        Stage stage = session.step().stage();
        Page page = session.page();
        for (Element element : page.elements()) {
            if (!element.visible().test(draft)) continue;
            listElement(stage, element);
        }
        addRenderableWidget(list);
        list.setScrollAmount(scroll);
        pageFooter(page);
    }

    private void pageFooter(Page page) {
        addRenderableWidget(Button.builder(Component.translatable("switchboard.button.page_defaults"), b -> {
                    for (Element element : page.elements()) {
                        SettingKey<?> key = Element.settingOf(element);
                        if (key != null && !draft.isLocked(key.id())) draft.reset(key.id());
                    }
                })
                .bounds(centerX() - 4 - half(), height - 28, half(), 20).build());
        primary = addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> closePage()).bounds(centerX() + 4, height - 28, half(), 20).build());
    }

    private void listElement(Stage stage, Element element) {
        if (element instanceof Element.Text t) {
            list.hint(Labels.of(t.translationKey(), t.translationKey()), HINT);
        } else if (element instanceof Element.Link l) {
            list.wide(Button.builder(Labels.of(l.labelKey(), l.pageId()), b -> {
                if (session.openPage(l.pageId())) rebuildWidgets();
            }).bounds(0, 0, column, 20).build());
        } else if (element instanceof Element.Dial d) {
            List<AbstractWidget> row = new ArrayList<>();
            List<Integer> xs = new ArrayList<>();
            addDial(d, column, 0, row, xs);
            list.controls(row, xs);
        } else if (element instanceof Element.Toggle t) {
            listSetting(stage, t.key(), w -> List.of(Controls.onOff(Boolean.TRUE.equals(draft.get(t.key())), w,
                    Labels.setting(t.key()), v -> draft.set(t.key(), v))));
        } else if (element instanceof Element.Cycle c) {
            if (!optionIds(c.key()).isEmpty()) listSetting(stage, c.key(), w -> cycle(c.key(), w, false));
        } else if (element instanceof Element.Segmented s) {
            if (!optionIds(s.key()).isEmpty()) listSetting(stage, s.key(), w -> segmented(s.key(), w, false));
        } else if (element instanceof Element.Dropdown d) {
            if (!optionIds(d.key()).isEmpty()) listSetting(stage, d.key(), w -> dropdown(d.key(), w, false));
        } else if (element instanceof Element.Action a) {
            list.wide(actionButton(a));
        } else if (element instanceof Element.Slider s) {
            listSetting(stage, s.key(), w -> number(s.key(), w, false));
        } else if (element instanceof Element.Field f) {
            listSetting(stage, f.key(), w -> field(f.key(), w));
        }
    }

    private void listSetting(Stage stage, SettingKey<?> key, IntFunction<List<AbstractWidget>> make) {
        Component label = Labels.setting(key);
        String owner = ownerIn(key.id());
        boolean locked = draft.isLocked(key.id());
        boolean borrowed = !locked && owner != null && !owner.equals(stage.id());
        List<AbstractWidget> controls = new ArrayList<>(make.apply(borrowed ? Controls.WIDTH - 44 : Controls.WIDTH));
        lockOrShare(stage, key, controls);
        Component tip = locked ? Component.translatable("switchboard.locked.tooltip")
                : borrowed ? Component.translatable("switchboard.shared.from", Labels.stage(session.steps().get(session.indexOf(owner)).stage()))
                : Labels.tooltip(key);
        list.setting(label, tip, controls, locked || borrowed);
    }

    private void closePage() {
        session.closePage();
        rebuildWidgets();
    }

    // ---- Number and text controls

    /** A slider, or {@code < n >} arrows when the range is too wide to slide. {@code labelled} shows "Name: n". */
    @SuppressWarnings("unchecked")
    private List<AbstractWidget> number(SettingKey<? extends Number> key, int width, boolean labelled) {
        SettingKey<Number> k = (SettingKey<Number>) key;
        Number value = draft.get(k);
        boolean integer = key.type() instanceof SettingType.IntRange;
        double min = integer ? ((SettingType.IntRange) key.type()).min() : ((SettingType.DecimalRange) key.type()).min();
        double max = integer ? ((SettingType.IntRange) key.type()).max() : ((SettingType.DecimalRange) key.type()).max();
        double now = value == null ? min : value.doubleValue();
        Component name = Labels.setting(key);
        java.util.function.Function<Component, Component> label = labelled ? v -> Component.translatable("switchboard.value", name, v) : v -> v;
        if (Controls.slides(min, max, integer)) {
            return List.of(new NumberSlider(width, min, max, integer, now, label, v -> draft.set(k, v)));
        }
        return Controls.numberStepper(now, min, max, integer, name, width, label, v -> draft.set(k, v));
    }

    /** A typed-in value: numbers as numbers, true/false as a switch value, anything else as text. */
    private List<AbstractWidget> field(SettingKey<?> key, int width) {
        Object value = draft.get(key);
        String current = value == null ? "" : value instanceof Double d ? Controls.number(d, false) : String.valueOf(value);
        return List.of(Controls.field(current, width, Labels.setting(key), text -> key.type().parse(json(key, text)),
                parsed -> draft.setJson(key.id(), json(key, String.valueOf(parsed)))));
    }

    private static JsonElement json(SettingKey<?> key, String text) {
        String t = text.trim();
        if (key.type() instanceof SettingType.Bool) {
            if (t.equalsIgnoreCase("true") || t.equalsIgnoreCase("on")) return new JsonPrimitive(true);
            if (t.equalsIgnoreCase("false") || t.equalsIgnoreCase("off")) return new JsonPrimitive(false);
            return JsonNull.INSTANCE;
        }
        if (key.type() instanceof SettingType.IntRange || key.type() instanceof SettingType.DecimalRange) {
            try {
                return new JsonPrimitive(new java.math.BigDecimal(t));
            } catch (NumberFormatException e) {
                return JsonNull.INSTANCE;
            }
        }
        return new JsonPrimitive(text);
    }

    /** The first stage in this wizard that declares the setting: the one that shows it editable. */
    private String ownerIn(String id) {
        String owner = owners.get(id);
        return owner != null ? owner : draft.registry().owner(id);
    }

    // ---- Footer and navigation

    /** A footer button's width: half the column, as Townstead's 150-wide pairs. */
    private int half() {
        return Math.min(150, (column - 8) / 2);
    }

    private void footer() {
        int y = height - 28;
        int l = centerX() - 4 - half();
        int r = centerX() + 4;
        if (!session.firstRun()) {
            primary = addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> save()).bounds(rtl ? r : l, y, half(), 20).build());
            addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, b -> minecraft.setScreen(returnTo)).bounds(rtl ? l : r, y, half(), 20).build());
            return;
        }
        if (!many()) {
            primary = addRenderableWidget(Button.builder(Component.translatable("switchboard.button.continue"), b -> save())
                    .bounds(centerX() - 100, y, 200, 20).build());
            return;
        }
        Button back = Button.builder(Component.translatable("switchboard.button.back"), b -> go(session.current() - 1))
                .bounds(rtl ? r : l, y, half(), 20).build();
        back.active = !session.isFirst();
        addRenderableWidget(back);
        primary = addRenderableWidget(Button.builder(Component.translatable(session.isLast() ? "switchboard.button.finish" : "switchboard.button.next"),
                b -> {
                    if (session.isLast()) save();
                    else go(session.current() + 1);
                }).bounds(rtl ? l : r, y, half(), 20).build());
    }

    private void go(int index) {
        if (session.goTo(index)) rebuildWidgets();
    }

    private void save() {
        if (player) {
            com.aetherianartificer.switchboard.core.PlayerSettings.save(session);
            minecraft.setScreen(returnTo);
            return;
        }
        Wire.Save save = new Wire.Save(draft.worldValues(), session.finishedStageIds());
        SwitchboardNet.toServer(new SaveC2S(Wire.encode(save)));
        minecraft.setScreen(returnTo);
    }

    /**
     * Escape, and a controller's Back through it, steps back one level: out of a search, out of a sub-page,
     * to the previous mod on a new world, or out of the wizard when opened by command. On a new world's first
     * step there is nowhere to go back to, so it does nothing; the shortcut line shows Enter to continue.
     */
    @Override
    public void onClose() {
        back();
    }

    private boolean back() {
        if (escapeLabel() == null) return false;
        if (sideW > 0 && searching()) {
            query = "";
            hitScroll = 0;
            rebuildWidgets();
        } else if (session.onSubPage()) {
            closePage();
        } else if (!session.firstRun()) {
            minecraft.setScreen(returnTo);
        } else {
            go(session.current() - 1);
        }
        return true;
    }

    /** What Escape does here, for the shortcut line, or null when it does nothing. */
    private Component escapeLabel() {
        if (sideW > 0 && searching()) return Component.translatable("switchboard.keys.clear");
        if (session.onSubPage()) return Component.translatable("switchboard.button.back");
        if (!session.firstRun()) return CommonComponents.GUI_CANCEL;
        if (many() && !session.isFirst() && session.canGoTo(session.current() - 1)) return Component.translatable("switchboard.button.back");
        return null;
    }

    @Override
    public void tick() {
        super.tick();
        DemoShots.tick(this);
        // Rebuild after a value changes, but never under a slider being dragged or a field being typed in.
        if (dirty && !minecraft.mouseHandler.isLeftPressed() && !typing()) rebuildWidgets();
    }

    private boolean typing() {
        return focusedLeaf() instanceof EditBox box && box.isFocused();
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return escapeLabel() != null;
    }

    /**
     * Keys, as vanilla's own screens take them: Tab and the arrows move the focus, Enter or Space presses the
     * focused control, Ctrl+Tab and Ctrl+Shift+Tab (or Ctrl+1 to 9) switch tabs as on Create World. Enter
     * with nothing chosen by keyboard presses the footer's main button, so the wizard can be walked with Enter
     * alone. Controller mods that send these keys get the same: A as Enter, B as Escape.
     */
    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (key == 256) {
            back();
            return true;
        }
        if (onTabs() && hasControlDown()) {
            int to = key == 258 ? Math.floorMod(session.tab() + (hasShiftDown() ? -1 : 1), tabs.size())
                    : key >= 49 && key <= 57 ? key - 49 : -1;
            if (to >= 0 && to < tabs.size()) {
                if (pickTab(to)) clickSound();
                return true;
            }
        }
        boolean enter = key == 257 || key == 335;
        if ((enter || key == 32) && onTabs() && getFocused() instanceof TabButton button && pickTab(tabButtons.indexOf(button))) return true;
        if (enter && typing()) {
            // Enter in the search box goes to the first setting found.
            if (sideW > 0 && searching() && focusedLeaf() instanceof EditBox && !hits.isEmpty()) {
                var h = hits.get(0);
                if (session.goToSetting(h.stageId(), h.settingId())) {
                    clickSound();
                    query = "";
                    hitScroll = 0;
                    rebuildWidgets();
                }
                return true;
            }
            return super.keyPressed(key, scan, modifiers);
        }
        if (enter && primary != null && !(minecraft.getLastInputType().isKeyboard() && focusedLeaf() instanceof AbstractWidget)) {
            return primary.keyPressed(257, scan, modifiers);
        }
        return super.keyPressed(key, scan, modifiers);
    }

    private GuiEventListener focusedLeaf() {
        GuiEventListener focus = getFocused();
        while (focus instanceof ContainerEventHandler c && c.getFocused() != null) focus = c.getFocused();
        return focus;
    }

    private void clickSound() {
        minecraft.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1.0f));
    }

    // ---- Drawing

    //? if >=1.21 {
    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        drawOver(g, mouseX, mouseY);
    }
    //?} else {
    /*@Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        super.render(g, mouseX, mouseY, partialTick);
        drawOver(g, mouseX, mouseY);
    }
    *///?}

    private void drawOver(GuiGraphics g, int mouseX, int mouseY) {
        if (sideW > 0) drawSide(g, mouseX, mouseY);
        if (ownTabs() && !session.onSubPage()) {
            // The line under the tabs, as vanilla's tab bar draws it, over the page only.
            g.fill(contentX, 22, contentX + contentW, 23, 0x40FFFFFF);
        }
        if (session.onSubPage()) {
            Page page = session.page();
            g.drawCenteredString(font, Labels.of(page.titleKey(), page.id()), centerX(), 12, TEXT);
            g.drawCenteredString(font, Labels.stage(session.step().stage()).copy().withStyle(ChatFormatting.GRAY), centerX(), 26, TEXT);
        } else if (!ownTabs()) {
            Stage stage = session.step().stage();
            g.drawCenteredString(font, stepTitle(session.current()), centerX(), 12, TEXT);
            if (stage != null && stage.descriptionKey() != null && I18n.exists(stage.descriptionKey())) {
                g.drawCenteredString(font, font.plainSubstrByWidth(Component.translatable(stage.descriptionKey()).getString(), contentW - 16),
                        centerX(), 26, HINT);
            }
        }
        if (stepLine() && !session.onSubPage()) drawStepLine(g, mouseX, mouseY);
        drawKeys(g);
    }

    /** A dim line of the keyboard shortcuts above the footer, cut to fit. */
    private void drawKeys(GuiGraphics g) {
        List<Component> parts = new ArrayList<>();
        if (primary != null && primary.active) parts.add(Component.translatable("switchboard.keys.enter", primary.getMessage()));
        if (onTabs()) parts.add(Component.translatable("switchboard.keys.tabs"));
        parts.add(Component.translatable("switchboard.keys.move"));
        Component esc = escapeLabel();
        if (esc != null) parts.add(Component.translatable("switchboard.keys.escape", esc));
        StringBuilder line = new StringBuilder();
        for (Component part : parts) {
            if (line.length() > 0) line.append("    ");
            line.append(part.getString());
        }
        String shown = font.plainSubstrByWidth(line.toString(), contentW - 16);
        g.drawString(font, shown, centerX() - font.width(shown) / 2, height - 28 - KEYS_LINE, 0x6A6A6A, false);
    }

    // ---- The list of mods

    /** The step under the mouse in the side list, or -1 (headings are not steps). */
    private int sideRowAt(double mouseX, double mouseY) {
        if (sideW == 0 || searching() || mouseX < sideX || mouseX >= sideX + sideW || mouseY < LIST_TOP || mouseY >= height - 8) return -1;
        double at = mouseY - LIST_TOP + sideScroll;
        for (int i = 0; i < sideRows.size(); i++) {
            Sections.Row r = sideRows.get(i);
            if (!r.heading() && at >= sideRowY.get(i) && at < sideRowY.get(i) + ROW) return r.step();
        }
        return -1;
    }

    /** How many settings each step's mod has changed in this wizard; Review holds the total. */
    private int[] changeCounts() {
        if (counts != null && countsVersion == draft.version()) return counts;
        countsVersion = draft.version();
        counts = new int[session.steps().size()];
        int total = 0;
        for (String id : draft.changed()) {
            String owner = ownerIn(id);
            int at = owner == null ? -1 : session.indexOf(owner);
            if (at >= 0) counts[at]++;
            total++;
        }
        for (int i = 0; i < counts.length; i++) if (session.steps().get(i).kind() == Flow.Kind.REVIEW) counts[i] = total;
        return counts;
    }

    private void drawProgress(GuiGraphics g, int total) {
        int reached = 0;
        for (int i = 0; i < total; i++) if (session.visited(i)) reached++;
        int barL = sideX + 8;
        int barR = sideX + sideW - 9;
        int filled = (barR - barL) * reached / Math.max(1, total);
        g.fill(barL, 19, barR, 21, 0xFF303030);
        if (rtl) g.fill(barR - filled, 19, barR, 21, 0xFF5FBF5F);
        else g.fill(barL, 19, barL + filled, 21, 0xFF5FBF5F);
    }

    /**
     * "World Setup" with a progress bar under it, then the steps: a mark for where each stands (green check
     * once reached, white dot for the one on screen, ring for those ahead), the mod's name, and how many of
     * its settings changed. The current step wears the selection outline Minecraft's own lists use.
     */
    private void drawSide(GuiGraphics g, int mouseX, int mouseY) {
        g.fill(sideX, 0, sideX + sideW, height, 0x60000000);
        int edge = rtl ? sideX : sideX + sideW - 1;
        g.fill(edge, 0, edge + 1, height, 0x40FFFFFF);
        drawSideText(g, title, 7, TEXT, 0, 0);

        int total = session.steps().size();
        if (!player) drawProgress(g, total);
        int[] counts = changeCounts();
        if (this.iconSlot == null) this.iconSlot = Icons.any(session.steps().stream().map(Flow.Step::stage).toList());
        boolean iconSlot = this.iconSlot;
        if (searching()) {
            drawHits(g, mouseX, mouseY);
            return;
        }
        g.enableScissor(sideX, LIST_TOP - 2, sideX + sideW, height - 8);
        int hover = sideRowAt(mouseX, mouseY);
        for (int k = 0; k < sideRows.size(); k++) {
            Sections.Row r = sideRows.get(k);
            int y = LIST_TOP + sideRowY.get(k) - (int) sideScroll;
            if (y + ROW < LIST_TOP - 2 || y > height - 8) continue;
            if (r.heading()) {
                // A plain heading: small, gray, with a faint rule, so the mod rows stay the thing to click.
                drawSideText(g, Component.translatable(Sections.nameKey(r.band())).withStyle(ChatFormatting.ITALIC), y + 3, 0x8A8A8A, 0, 0);
                g.fill(sideX + 8, y + HEADING - 2, sideX + sideW - 9, y + HEADING - 1, 0x30FFFFFF);
                continue;
            }
            int i = r.step();
            boolean current = i == session.current();
            boolean reachable = session.canGoTo(i);
            int x0 = sideX + 4;
            int x1 = sideX + sideW - 5;
            if (current) {
                // Vanilla's list selection: a light outline round a dark fill.
                g.fill(x0, y, x1, y + ROW - 1, 0xFFC0C0C0);
                g.fill(x0 + 1, y + 1, x1 - 1, y + ROW - 2, 0xFF000000);
            } else if (i == hover && reachable) {
                g.fill(x0, y, x1, y + ROW - 1, 0x30FFFFFF);
            }

            String mark;
            int markColor;
            if (current) {
                mark = "●";
                markColor = TEXT;
            } else if (player) {
                mark = "";
                markColor = TEXT;
            } else if (session.visited(i)) {
                mark = "✔";
                markColor = 0x5FD35F;
            } else {
                mark = "○";
                markColor = reachable ? 0x9A9A9A : 0x4A4A4A;
            }
            int textY = y + (ROW - 8) / 2;
            int markX = rtl ? x1 - 3 - font.width(mark) : x0 + 3;
            g.drawString(font, mark, markX, textY, markColor, false);
            Stage rowStage = session.steps().get(i).stage();
            if (iconSlot && rowStage != null) Icons.draw(g, rowStage, rtl ? x1 - 25 : x0 + 13, y + 4, 12);

            String count = counts[i] > 0 ? String.valueOf(counts[i]) : "";
            int countW = count.isEmpty() ? 0 : font.width(count) + 6;
            if (!count.isEmpty()) {
                int cx = rtl ? x0 + 4 : x1 - 4 - font.width(count);
                g.drawString(font, count, cx, textY, 0xFFE070, false);
            }
            int nameColor = current ? TEXT : session.visited(i) ? 0xE0E0E0 : reachable ? 0xA8A8A8 : 0x5A5A5A;
            drawSideText(g, stepTitle(i), textY, nameColor, iconSlot ? 24 : 10, countW);

            if (i == hover) {
                List<net.minecraft.util.FormattedCharSequence> tip = new ArrayList<>(font.split(stepTitle(i), 200));
                Stage stage = session.steps().get(i).stage();
                if (stage != null && stage.descriptionKey() != null && I18n.exists(stage.descriptionKey())) {
                    tip.addAll(font.split(Component.translatable(stage.descriptionKey()).withStyle(ChatFormatting.GRAY), 200));
                }
                if (counts[i] > 0) {
                    tip.addAll(font.split(Component.translatable("switchboard.side.changed", counts[i]).withStyle(ChatFormatting.YELLOW), 200));
                }
                if (!reachable && !current) tip.addAll(font.split(Component.translatable("switchboard.side.locked").withStyle(ChatFormatting.DARK_GRAY), 200));
                setTooltipForNextRenderPass(tip);
            }
        }
        // A short fade under the header, so a row half scrolled away doesn't look cut.
        if (sideScroll > 0) g.fillGradient(sideX, LIST_TOP - 2, sideX + sideW - 1, LIST_TOP + 8, 0xE0000000, 0x00000000);
        g.disableScissor();
    }

    private boolean searching() {
        return !query.isBlank();
    }

    private void findHits() {
        hits.clear();
        if (!searching()) return;
        if (searchIndex == null) {
            searchIndex = com.aetherianartificer.switchboard.core.SettingSearch.index(session.steps(),
                    key -> Labels.setting(key).getString(), stage -> Labels.stage(stage).getString());
        }
        hits.addAll(com.aetherianartificer.switchboard.core.SettingSearch.find(searchIndex, query, 60));
    }

    private int hitAt(double mouseX, double mouseY) {
        if (sideW == 0 || !searching() || mouseX < sideX || mouseX >= sideX + sideW || mouseY < LIST_TOP || mouseY >= height - 8) return -1;
        int i = (int) ((mouseY - LIST_TOP + hitScroll) / ROW);
        return i >= 0 && i < hits.size() ? i : -1;
    }

    /** Search results in place of the mods: the setting's name, and in gray the mod it belongs to. */
    private void drawHits(GuiGraphics g, int mouseX, int mouseY) {
        g.enableScissor(sideX, LIST_TOP - 2, sideX + sideW, height - 8);
        if (hits.isEmpty()) {
            drawSideText(g, Component.translatable("switchboard.search.none").withStyle(ChatFormatting.ITALIC), LIST_TOP + 4, 0x808080, 0, 0);
        }
        int hover = hitAt(mouseX, mouseY);
        for (int i = 0; i < hits.size(); i++) {
            var h = hits.get(i);
            int y = LIST_TOP + i * ROW - (int) hitScroll;
            if (y + ROW < LIST_TOP - 2 || y > height - 8) continue;
            int step = session.indexOf(h.stageId());
            boolean reachable = step >= 0 && session.canGoTo(step);
            if (i == hover && reachable) g.fill(sideX + 4, y, sideX + sideW - 5, y + ROW - 1, 0x30FFFFFF);
            SettingKey<?> key = draft.registry().key(h.settingId());
            Component name = key == null ? Component.literal(h.settingId()) : Labels.setting(key);
            Component mod = stepTitle(step).copy();
            int textY = y + (ROW - 8) / 2;
            String modText = font.plainSubstrByWidth(mod.getString(), (sideW - 20) / 2);
            int modW = font.width(modText);
            int mx = rtl ? sideX + 8 : sideX + sideW - 9 - modW;
            g.drawString(font, modText, mx, textY, 0x707070, false);
            drawSideText(g, name, textY, reachable ? 0xE0E0E0 : 0x5A5A5A, 0, modW + 6);
        }
        g.disableScissor();
    }

    /** Text in the side list, cut to fit; {@code before} leaves room for a mark and icon, {@code after} for a count. */
    private void drawSideText(GuiGraphics g, Component text, int y, int color, int before, int after) {
        int lead = 8 + before;
        int room = sideW - lead - 9 - after;
        String str = font.plainSubstrByWidth(text.getString(), Math.max(10, room));
        int x = rtl ? sideX + sideW - lead - font.width(str) - 1 : sideX + lead;
        g.drawString(font, str, x, y, color, false);
    }

    //? if >=1.21 {
    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (scrollSide(mouseX, mouseY, scrollY)) return true;
        if (super.mouseScrolled(mouseX, mouseY, scrollX, scrollY)) return true;
        return panel != null && panel.wheel(mouseY, scrollY);
    }
    //?} else {
    /*@Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        if (scrollSide(mouseX, mouseY, delta)) return true;
        if (super.mouseScrolled(mouseX, mouseY, delta)) return true;
        return panel != null && panel.wheel(mouseY, delta);
    }
    *///?}

    private boolean scrollSide(double mouseX, double mouseY, double amount) {
        if (sideW == 0 || mouseX < sideX || mouseX >= sideX + sideW) return false;
        double max = Math.max(0, LIST_TOP + (searching() ? hits.size() * ROW : sideHeight) - (height - 8));
        if (searching()) hitScroll = Math.max(0, Math.min(max, hitScroll - amount * ROW * 2));
        else sideScroll = Math.max(0, Math.min(max, sideScroll - amount * ROW * 2));
        return true;
    }

    /** "<  Step 2 of 6: Townstead  >" above the footer; the arrows go to the mods either side. */
    private void drawStepLine(GuiGraphics g, int mouseX, int mouseY) {
        int y = height - STEP_LINE - KEYS_LINE;
        Component middle = Component.translatable("switchboard.step.line", session.current() + 1, session.steps().size(),
                stepTitle(session.current()).copy().withStyle(ChatFormatting.WHITE)).withStyle(ChatFormatting.GRAY);
        int w = font.width(middle);
        g.drawCenteredString(font, middle, centerX(), y, HINT);
        arrowsY = y;
        prevTarget = session.current() - 1;
        nextTarget = session.current() + 1;
        prevX = centerX() - w / 2 - 16;
        nextX = centerX() + w / 2 + 8;
        arrow(g, "<", prevX, prevTarget, mouseX, mouseY);
        arrow(g, ">", nextX, nextTarget, mouseX, mouseY);
    }

    private void arrow(GuiGraphics g, String glyph, int x, int target, int mouseX, int mouseY) {
        boolean ok = session.canGoTo(target);
        boolean hover = ok && mouseX >= x - 2 && mouseX < x + 10 && mouseY >= arrowsY - 2 && mouseY < arrowsY + 10;
        g.drawString(font, glyph, x, arrowsY, !ok ? 0x404040 : hover ? 0xFFFF55 : TEXT, false);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && onTabs()) {
            for (int i = 0; i < tabButtons.size(); i++) {
                if (tabButtons.get(i).isMouseOver(mouseX, mouseY) && pickTab(i)) {
                    minecraft.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                            net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1f));
                    return true;
                }
            }
        }
        int hit = button == 0 ? hitAt(mouseX, mouseY) : -1;
        if (hit >= 0) {
            var h = hits.get(hit);
            if (session.goToSetting(h.stageId(), h.settingId())) {
                minecraft.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                        net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1.0f));
                rebuildWidgets();
            }
            return true;
        }
        int row = button == 0 ? sideRowAt(mouseX, mouseY) : -1;
        if (row >= 0) {
            if (row != session.current() && session.canGoTo(row)) {
                minecraft.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                        net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1.0f));
                go(row);
            }
            return true;
        }
        if (button == 0 && stepLine() && !session.onSubPage() && mouseY >= arrowsY - 2 && mouseY < arrowsY + 10) {
            int target = mouseX >= prevX - 2 && mouseX < prevX + 10 ? prevTarget : mouseX >= nextX - 2 && mouseX < nextX + 10 ? nextTarget : -1;
            if (target >= 0 && session.canGoTo(target)) {
                minecraft.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                        net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1.0f));
                go(target);
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }
}
