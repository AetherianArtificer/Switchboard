package com.aetherianartificer.switchboard.api.v1;

import java.util.*;

/**
 * Shared player appearance. Contribute namespaced theme ids during client setup.
 * A mod's explicit selection wins. For "auto", use current() when supported, otherwise
 * follow the mod's ordinary automatic behavior. The saved selection survives missing packs.
 */
public final class PlayerThemes {
    private PlayerThemes() {}
    private static final Map<String,Choices> providers=new TreeMap<>();
    private static final Map<String,Painter.Card> painters=new TreeMap<>();
    private static final SettingKey<String> THEME=SettingKey.player("appearance:theme",
            SettingType.choice(PlayerThemes::options),"auto");

    /** A resource-backed source is queried each time player settings open. */
    public static synchronized void register(String owner, Choices choices) {
        register(owner,choices,null);
    }

    /** Draw the family id supplied to the painter without changing saved preferences.
     * The selected family is also drawn in the larger, pinned comparison area. */
    public static synchronized void register(String owner, Choices choices, Painter.Card painter) {
        Objects.requireNonNull(owner);
        Objects.requireNonNull(choices);
        if (providers.isEmpty()) {
            Switchboard.registerPlayer(Stage.builder("appearance").rank(Integer.MIN_VALUE).topic("general")
                    .title("switchboard.appearance.title")
                    .tab(Page.of("theme","switchboard.appearance.title",
                            Element.preview(78,PlayerThemes::preview).when(view -> !painters.isEmpty()),
                            Element.gallery(THEME).painted(PlayerThemes::card).when(view -> !painters.isEmpty()),
                            Element.dropdown(THEME).when(view -> painters.isEmpty()))).build());
        }
        providers.put(owner,choices);
        if (painter!=null) painters.put(owner,painter); else painters.remove(owner);
    }

    private static void card(Object g,Painter.Area area,String id,SettingView view) {
        var own=painters.get(id.substring(0,Math.max(0,id.indexOf(':'))));
        if (own==null && !painters.isEmpty()) own=painters.values().iterator().next();
        if (own!=null) own.paint(g,area,id,view);
    }

    private static void preview(Object g,Painter.Area area,SettingView view) {
        String id=view.get(THEME);
        int slots=Math.min(painters.size(),Math.max(1,area.width()/115));
        if (slots==0) return;
        int i=0;
        for (var entry:painters.entrySet()) {
            int x=area.width()*i/slots;
            int w=area.width()*(i+1)/slots-x;
            var rect=new Painter.Area(area.x()+x,area.y(),w,area.height(),area.mouseX(),area.mouseY(),area.partialTick());
            entry.getValue().paint(g,rect,id,view);
            if (++i==slots) break;
        }
    }

    /** The saved family id, or "auto". Reading this never loads a pack or enumerates providers. */
    public static String current() {
        // The gallery validates choices when editing. Renderers only need the stored family,
        // even if its original provider is absent and another mod has its own interpretation.
        String family=com.aetherianartificer.switchboard.core.PlayerStore.get("appearance:theme",FAMILY);
        return family==null || family.isBlank() ? "auto" : family;
    }
    private static final SettingType<String> FAMILY=SettingType.text(200);

    private static synchronized List<Choices.Option> options() {
        var found=new LinkedHashMap<String,Choices.Option>();
        found.put("auto",Choices.Option.of("auto","switchboard.appearance.auto","Automatic"));
        for (var provider:providers.entrySet()) {
            try {
                for (var option:provider.getValue().options()) {
                    if (option.id().contains(":")) found.putIfAbsent(option.id(),option);
                }
            } catch (RuntimeException ex) {
                com.aetherianartificer.switchboard.core.Log.warn("Cannot list themes from "+provider.getKey(),ex);
            }
        }
        return List.copyOf(found.values());
    }
}
