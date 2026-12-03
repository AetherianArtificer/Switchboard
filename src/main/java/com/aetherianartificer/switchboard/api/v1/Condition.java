package com.aetherianartificer.switchboard.api.v1;

import java.util.Objects;

/**
 * A test over settings, any mod's, used to show or lock wizard elements as the draft changes:
 * {@code Condition.on(WARSTEAD_WARS)} hides a militia page while wars are off.
 */
@FunctionalInterface
public interface Condition {
    Condition ALWAYS = view -> true;

    boolean test(SettingView view);

    /**
     * True when the named mod is installed, for settings a mod keeps for another mod it works with
     * (Townstead's Vampirism options show only with Vampirism).
     */
    static Condition modLoaded(String modId) {
        return view -> com.aetherianartificer.switchboard.core.Hooks.modLoaded(modId);
    }

    static Condition on(SettingKey<Boolean> key) {
        return view -> Boolean.TRUE.equals(view.get(key));
    }

    static <T> Condition is(SettingKey<T> key, T value) {
        return view -> Objects.equals(view.get(key), value);
    }

    default Condition and(Condition other) {
        return view -> test(view) && other.test(view);
    }

    default Condition or(Condition other) {
        return view -> test(view) || other.test(view);
    }

    default Condition negate() {
        return view -> !test(view);
    }
}
