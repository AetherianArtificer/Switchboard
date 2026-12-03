package com.aetherianartificer.switchboard.api.v1;

/** Reads settings: the values in effect on the server, or the draft being edited in the wizard. */
public interface SettingView {
    /** The value of {@code key}, falling back to its base value. Null only when even that is unavailable. */
    <T> T get(SettingKey<T> key);
}
