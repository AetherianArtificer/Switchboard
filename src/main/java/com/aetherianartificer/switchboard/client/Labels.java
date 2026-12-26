package com.aetherianartificer.switchboard.client;

import com.aetherianartificer.switchboard.api.v1.PlayStyle;
import com.aetherianartificer.switchboard.api.v1.SettingKey;
import com.aetherianartificer.switchboard.api.v1.SettingType;
import com.aetherianartificer.switchboard.api.v1.Stage;
import net.minecraft.ChatFormatting;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;

import java.util.Locale;

/** Names for settings, options, stages and values, falling back to a tidied id when a translation is missing. */
final class Labels {
    private Labels() {}

    static Component of(String translationKey, String fallbackId) {
        return translationKey != null && I18n.exists(translationKey) ? Component.translatable(translationKey) : Component.literal(tidy(fallbackId));
    }

    /** A name from its translation key, or the given text as it is when the key has none. */
    static Component named(String translationKey, String name) {
        return translationKey != null && I18n.exists(translationKey) ? Component.translatable(translationKey) : Component.literal(name);
    }

    static Component setting(SettingKey<?> key) {
        return key.name() != null ? named(key.labelKey(), key.name()) : of(key.labelKey(), key.path());
    }

    /** The tooltip of a setting, or null when it has none. */
    static Component tooltip(SettingKey<?> key) {
        String k = key.labelKey() + ".tooltip";
        return I18n.exists(k) ? Component.translatable(k) : null;
    }

    static Component option(SettingKey<?> key, String option) {
        return of(key.labelKey() + "." + option, option);
    }

    static Component stage(Stage stage) {
        return of(stage.titleKey(), stage.id());
    }

    static Component style(String style) {
        return of(PlayStyle.nameKey(style), style);
    }

    /** A dial level's name; plain ON and OFF levels read green and red, as Townstead's do. */
    static Component level(String nameKey) {
        if ("options.on".equals(nameKey)) return Controls.on();
        if ("options.off".equals(nameKey)) return Controls.off();
        return of(nameKey, nameKey);
    }

    static Component custom() {
        return Component.translatable("switchboard.custom").withStyle(ChatFormatting.YELLOW);
    }

    /** A value as the player reads it. */
    static Component value(SettingKey<?> key, Object value) {
        if (value == null) return Component.literal("-");
        if (value instanceof Boolean b) return b ? Controls.on() : Controls.off();
        if (key.type() instanceof SettingType.Choice && value instanceof String s) return option(key, s);
        if (value instanceof Double d) return Component.literal(d == Math.rint(d) ? String.valueOf(d.longValue()) : String.format(Locale.ROOT, "%.2f", d));
        return Component.literal(String.valueOf(value));
    }

    /** "needs.hunger_rate" reads "Hunger rate". */
    static String tidy(String id) {
        String s = id;
        int cut = Math.max(Math.max(s.lastIndexOf('.'), s.lastIndexOf('/')), s.lastIndexOf(':'));
        if (cut >= 0 && cut < s.length() - 1) s = s.substring(cut + 1);
        s = s.replace('_', ' ').replace('-', ' ').trim();
        return s.isEmpty() ? id : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
