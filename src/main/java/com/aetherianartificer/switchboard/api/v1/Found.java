package com.aetherianartificer.switchboard.api.v1;

import java.util.List;

/**
 * Settings a stage finds at run time instead of declaring at mod construction: one per category a datapack adds,
 * say. Put them on a page with {@link Element#found}. The server asks when a world starts and again whenever
 * datapacks reload, and sends what it found to the player with the wizard; each becomes a row of its type's
 * control (a toggle for a bool, a slider for a number, a cycle for a choice, a field for text).
 *
 * <pre>{@code
 * Element.found("categories", () -> EventCategory.all().stream()
 *         .map(c -> SettingKey.of("mymod:events." + c.id().getPath(), SettingType.decimal(0, 3), 1.0)
 *                 .named(c.nameKey(), c.id().getPath()))
 *         .toList())
 * }</pre>
 *
 * <p>Each setting must sit in its stage's namespace (or {@code shared:}), and can't be a player's setting or a
 * choice found at run time. Found settings work like any other world setting on the server: {@link Switchboard#get}
 * with a key of the same id and type, commands, the modpack file. A dedicated client knows only the values of
 * the settings its mods declare, so read found settings on the server.</p>
 */
@FunctionalInterface
public interface Found {

    /** The settings right now, in the order they show. Called on the server, with datapacks loaded. */
    List<SettingKey<?>> settings();
}
