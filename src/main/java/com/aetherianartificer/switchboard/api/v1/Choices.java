package com.aetherianartificer.switchboard.api.v1;

import java.util.List;
import java.util.Objects;

/**
 * Options a choice finds at run time instead of fixing at mod construction: calendars from datapacks, say.
 * The server asks each time the wizard opens (datapacks are loaded by then) and sends the list to the
 * player, so the cycle shows every option by name. Use with {@link SettingType#choice(Choices)}.
 * For a player's own setting ({@link SettingKey#player}) the client asks itself instead, so the options can come
 * from resource packs.
 *
 * <pre>{@code
 * SettingType.choice(() -> CalendarProfiles.all().stream()
 *         .map(p -> Choices.Option.of(p.id(), p.nameKey(), p.displayName()))
 *         .toList())
 * }</pre>
 *
 * <p>Before options can be found (a dedicated client, or before datapacks load), any id is accepted, so a
 * value from the config file or the modpack file survives until the world can check it.</p>
 */
@FunctionalInterface
public interface Choices {

    /** The options right now, in the order they show. Called on the server, or on the client for a player's setting. */
    List<Option> options();

    /**
     * One option: its id (what is stored), a translation key for its name (may be null), and the name to
     * show when that key has no translation. {@code image} is a texture for its gallery card, as
     * {@code namespace:path.png}, or null.
     */
    record Option(String id, String nameKey, String name, String image) {
        public Option {
            Objects.requireNonNull(id, "id");
            if (id.isBlank()) throw new IllegalArgumentException("an option's id is blank");
            if (name == null || name.isBlank()) name = id;
        }

        public Option(String id, String nameKey, String name) {
            this(id, nameKey, name, null);
        }

        public Option withImage(String texture) {
            return new Option(id, nameKey, name, texture);
        }

        public static Option of(String id, String nameKey, String name) {
            return new Option(id, nameKey, name);
        }

        public static Option of(String id) {
            return new Option(id, null, id);
        }
    }
}
