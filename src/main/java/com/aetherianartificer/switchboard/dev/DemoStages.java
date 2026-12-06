package com.aetherianartificer.switchboard.dev;

import com.aetherianartificer.switchboard.api.v1.Condition;
import com.aetherianartificer.switchboard.api.v1.Element;
import com.aetherianartificer.switchboard.api.v1.Page;
import com.aetherianartificer.switchboard.api.v1.PlayStyle;
import com.aetherianartificer.switchboard.api.v1.Ranks;
import com.aetherianartificer.switchboard.api.v1.SettingKey;
import com.aetherianartificer.switchboard.api.v1.SettingType;
import com.aetherianartificer.switchboard.api.v1.Stage;
import com.aetherianartificer.switchboard.core.Registrations;

import java.util.Map;

/**
 * Stand-in stages for the collection, for trying the wizard in a dev client: run with
 * {@code -Dswitchboard.demo=true} (the dev runs set it). Never registered otherwise. Registered out of
 * order on purpose, so the wizard's order shows the ordering rules at work. A real mod's stage with the same
 * id (About Time, Townstead...) always wins over its stand-in. Icons borrow vanilla item textures; Let's Talk has
 * none, to show the empty slot.
 */
public final class DemoStages {
    private DemoStages() {}

    public static final String PROPERTY = "switchboard.demo";

    static final SettingKey<Boolean> GORE = SettingKey.shared("gore", SettingType.bool(), true);
    static final SettingKey<Boolean> SEASONS = SettingKey.shared("seasons", SettingType.bool(), true);

    static final SettingKey<Integer> DAY_LENGTH = SettingKey.of("abouttime:day_length", SettingType.integer(10, 120), 20);
    /** A choice found at run time, standing in for About Time's datapack calendars. */
    static final SettingKey<String> CALENDAR = SettingKey.of("abouttime:calendar", SettingType.choice(() -> java.util.List.of(
            com.aetherianartificer.switchboard.api.v1.Choices.Option.of("auto", null, "Auto"),
            com.aetherianartificer.switchboard.api.v1.Choices.Option.of("abouttime:default", null, "Gregorian"),
            com.aetherianartificer.switchboard.api.v1.Choices.Option.of("mypack:harvest_moon", null, "Harvest Moon (datapack)"))), "auto");
    static final SettingKey<Integer> START_YEAR = SettingKey.of("abouttime:start_year", SettingType.integer(-100000, 100000), 1200);

    static final SettingKey<Boolean> HUNGER = SettingKey.of("townstead:needs.hunger", SettingType.bool(), true);
    static final SettingKey<Boolean> THIRST = SettingKey.of("townstead:needs.thirst", SettingType.bool(), true);
    static final SettingKey<String> PACE = SettingKey.of("townstead:needs.pace", SettingType.choice("slow", "normal", "fast"), "normal");
    static final SettingKey<Boolean> ROOTS = SettingKey.of("townstead:roots", SettingType.bool(), true);
    static final SettingKey<Boolean> CAREERS = SettingKey.of("townstead:careers", SettingType.bool(), true);

    static final SettingKey<Boolean> CONVERSATIONS = SettingKey.of("letstalk:conversations", SettingType.bool(), true);
    static final SettingKey<Double> CHATTINESS = SettingKey.of("letstalk:chattiness", SettingType.decimal(0, 2), 1.0);

    static final SettingKey<Integer> SPLASH = SettingKey.of("bitofamess:splash", SettingType.integer(0, 10), 5);
    static final SettingKey<Boolean> SEASONAL_DRYING = SettingKey.of("bitofamess:seasonal_drying", SettingType.bool(), true);

    static final SettingKey<Boolean> WARS = SettingKey.of("warstead:wars", SettingType.bool(), true);
    static final SettingKey<Integer> RAID_SIZE = SettingKey.of("warstead:raid_size", SettingType.integer(1, 50), 12);

    static final SettingKey<String> FESTIVALS = SettingKey.of("merriment:festivals", SettingType.choice("none", "some", "all"), "some");
    static final SettingKey<String> MOTTO = SettingKey.of("merriment:town_motto", SettingType.text(40), "Long live the harvest");

    public static void register() {
        Registrations.addStandIn(Stage.builder("warstead").icon("minecraft:textures/item/iron_sword.png").rank(Ranks.CONFLICT).title("switchboard.demo.warstead")
                .page(Page.of("main", "switchboard.demo.warstead",
                        Element.toggle(WARS),
                        Element.slider(RAID_SIZE).when(Condition.on(WARS)),
                        Element.text("switchboard.demo.warstead.hint")))
                .style(PlayStyle.COZY, Map.of(WARS, false))
                .style(PlayStyle.FULL, Map.of(WARS, true))
                .style(PlayStyle.HARD, Map.of(WARS, true, RAID_SIZE, 30))
                .style(PlayStyle.OFF, Map.of(WARS, false))
                .build());

        Registrations.addStandIn(Stage.builder("townstead").icon("minecraft:textures/item/emerald.png").rank(Ranks.PEOPLE).after("abouttime").title("switchboard.demo.townstead")
                // Three tabs, as Townstead's own Switchboard: General, Peoples, More.
                .tab(Page.of("general", "switchboard.demo.general",
                        Element.dial("needs", "switchboard.demo.needs", "needs",
                                Element.level("switchboard.demo.needs.off", Map.of(HUNGER, false, THIRST, false)),
                                Element.level("switchboard.demo.needs.gentle", Map.of(HUNGER, true, THIRST, false, PACE, "slow")),
                                Element.level("switchboard.demo.needs.full", Map.of(HUNGER, true, THIRST, true, PACE, "normal"))),
                        Element.dial("work", "switchboard.demo.work", "needs",
                                Element.level("switchboard.demo.work.careers", Map.of(CAREERS, true)),
                                Element.level("switchboard.demo.work.simple", Map.of(CAREERS, false))),
                        Element.dial("gore", "switchboard.shared.gore", null,
                                Element.level("options.on", Map.of(GORE, true)),
                                Element.level("options.off", Map.of(GORE, false)))))
                .tab(Page.of("peoples", "switchboard.demo.peoples_tab",
                        Element.toggle(ROOTS),
                        Element.toggle(GORE),
                        Element.link("roots", "switchboard.demo.peoples")))
                .tab(Page.of("more", "switchboard.demo.more",
                        Element.link("all", "switchboard.demo.all")))
                .page(Page.of("needs", "switchboard.demo.needs", Element.toggle(HUNGER), Element.toggle(THIRST), Element.cycle(PACE), Element.toggle(CAREERS)))
                .page(Page.of("roots", "switchboard.demo.peoples", Element.text("switchboard.demo.peoples.hint"), Element.toggle(ROOTS)))
                .page(Page.of("all", "switchboard.demo.all", Element.toggle(HUNGER), Element.toggle(THIRST), Element.cycle(PACE),
                        Element.toggle(CAREERS), Element.toggle(ROOTS), Element.toggle(GORE)))
                .style(PlayStyle.COZY, Map.of(HUNGER, true, THIRST, false, PACE, "slow", GORE, false))
                .style(PlayStyle.FULL, Map.of(HUNGER, true, THIRST, true, PACE, "normal", GORE, true))
                .style(PlayStyle.HARD, Map.of(HUNGER, true, THIRST, true, PACE, "fast", GORE, true))
                .style(PlayStyle.LIGHT, Map.of(HUNGER, false, THIRST, false, GORE, false))
                .style(PlayStyle.OFF, Map.of(HUNGER, false, THIRST, false, ROOTS, false))
                .build());

        Registrations.addStandIn(Stage.builder("merriment").icon("minecraft:textures/item/cake.png").rank(Ranks.FLAVOR).title("switchboard.demo.merriment")
                .page(Page.of("main", "switchboard.demo.merriment", Element.segmented(FESTIVALS), Element.field(MOTTO)))
                .style(PlayStyle.OFF, Map.of(FESTIVALS, "none"))
                .build());

        Registrations.addStandIn(Stage.builder("bitofamess").icon("minecraft:textures/item/water_bucket.png").rank(Ranks.WORLD_SYSTEMS).title("switchboard.demo.bitofamess")
                .page(Page.of("main", "switchboard.demo.bitofamess",
                        Element.toggle(GORE),
                        Element.slider(SPLASH),
                        Element.toggle(SEASONAL_DRYING).when(Condition.on(SEASONS))))
                .style(PlayStyle.COZY, Map.of(SPLASH, 2))
                .style(PlayStyle.HARD, Map.of(SPLASH, 8))
                .build());

        Registrations.addStandIn(Stage.builder("letstalk").rank(Ranks.PEOPLE).title("switchboard.demo.letstalk")
                .page(Page.of("main", "switchboard.demo.letstalk", Element.toggle(CONVERSATIONS), Element.slider(CHATTINESS).when(Condition.on(CONVERSATIONS))))
                .build());

        Registrations.addStandIn(Stage.builder("abouttime").icon("minecraft:textures/item/clock_00.png").rank(Ranks.TIME_AND_WORLD).title("switchboard.demo.abouttime")
                .page(Page.of("main", "switchboard.demo.abouttime", Element.gallery(CALENDAR), Element.toggle(SEASONS), Element.slider(DAY_LENGTH), Element.slider(START_YEAR)))
                .style(PlayStyle.OFF, Map.of(SEASONS, false))
                .build());
    }
}
