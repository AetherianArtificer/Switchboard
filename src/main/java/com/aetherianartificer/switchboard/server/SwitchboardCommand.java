package com.aetherianartificer.switchboard.server;

import com.aetherianartificer.switchboard.api.v1.SettingKey;
import com.aetherianartificer.switchboard.api.v1.Stage;
import com.aetherianartificer.switchboard.core.Layers;
import com.aetherianartificer.switchboard.core.ValueStore;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * {@code /switchboard}: the wizard by command (once the screens land), plus direct access to every
 * registered setting. Keys are {@code namespace:path}, the same as in the modpack file.
 */
public final class SwitchboardCommand {
    private SwitchboardCommand() {}

    private static final SuggestionProvider<CommandSourceStack> KEYS = (c, b) -> SharedSuggestionProvider.suggest(
            SwitchboardServer.snapshot().registry().all().stream().map(SettingKey::id), b);

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("switchboard").requires(SwitchboardCommand::mayConfigure)
                .executes(c -> open(c.getSource(), null))
                .then(Commands.literal("open").then(Commands.argument("stage", StringArgumentType.word()).suggests(STAGES)
                        .executes(c -> open(c.getSource(), StringArgumentType.getString(c, "stage")))))
                .then(Commands.literal("setup").executes(c -> setup(c.getSource())))
                .then(Commands.literal("export").executes(c -> export(c.getSource())))
                .then(Commands.literal("status").executes(c -> status(c.getSource())))
                .then(Commands.literal("stages").executes(c -> stages(c.getSource())))
                .then(Commands.literal("list").executes(c -> list(c.getSource())))
                .then(Commands.literal("get").then(Commands.argument("key", ResourceLocationArgument.id()).suggests(KEYS)
                        .executes(c -> get(c.getSource(), key(c)))))
                .then(Commands.literal("set").then(Commands.argument("key", ResourceLocationArgument.id()).suggests(KEYS)
                        .then(Commands.argument("value", StringArgumentType.greedyString())
                                .executes(c -> set(c.getSource(), key(c), StringArgumentType.getString(c, "value"))))))
                .then(Commands.literal("reset").then(Commands.argument("key", ResourceLocationArgument.id()).suggests(KEYS)
                        .executes(c -> reset(c.getSource(), key(c)))))
                .then(Commands.literal("reload").executes(c -> reload(c.getSource()))));
    }

    private static final SuggestionProvider<CommandSourceStack> STAGES = (c, b) -> SharedSuggestionProvider.suggest(
            SwitchboardServer.snapshot().visible().stream().filter(Stage::hasPages).map(Stage::id), b);

    private static boolean mayConfigure(CommandSourceStack source) {
        if (source.hasPermission(2)) return true;
        return source.getEntity() instanceof ServerPlayer player && SwitchboardServer.canConfigure(player);
    }

    /** A player gets the wizard; the console gets the summary. */
    private static int open(CommandSourceStack source, String stage) {
        if (!(source.getEntity() instanceof ServerPlayer player)) return status(source);
        if (stage != null && SwitchboardServer.snapshot().visible().stream().noneMatch(s -> s.id().equals(stage) && s.hasPages())) {
            return fail(source, Component.translatable("switchboard.stage.unknown", stage));
        }
        if (SwitchboardServer.snapshot().visible().stream().noneMatch(Stage::hasPages)) {
            return fail(source, Component.translatable("switchboard.stages.none"));
        }
        SwitchboardServer.open(player, false, stage);
        return 1;
    }

    /** Walks only the mods this world hasn't set up yet, as on a new world; the chat link for new mods runs this. */
    private static int setup(CommandSourceStack source) {
        if (!(source.getEntity() instanceof ServerPlayer player)) return status(source);
        if (SwitchboardServer.pending(source.getServer()).isEmpty()) {
            source.sendSuccess(() -> Component.translatable("switchboard.setup.none"), false);
            return 0;
        }
        SwitchboardServer.open(player, true, null);
        return 1;
    }

    /** Saves what this world uses as a modpack file to ship: config/switchboard/pack.export.json. */
    private static int export(CommandSourceStack source) {
        try {
            java.nio.file.Path file = SwitchboardServer.export(source.getServer());
            source.sendSuccess(() -> Component.translatable("switchboard.export.done", file.toString()), true);
            return 1;
        } catch (java.io.IOException e) {
            return fail(source, Component.translatable("switchboard.export.failed", e.getMessage()));
        }
    }

    private static String key(CommandContext<CommandSourceStack> c) {
        return ResourceLocationArgument.getId(c, "key").toString();
    }

    private static int status(CommandSourceStack source) {
        List<String> pending = SwitchboardServer.pending(source.getServer());
        int stages = (int) SwitchboardServer.snapshot().order().stream().filter(Stage::hasPages).count();
        source.sendSuccess(() -> Component.translatable("switchboard.status", stages, pending.size()), false);
        return 1;
    }

    private static int stages(CommandSourceStack source) {
        List<Stage> order = SwitchboardServer.snapshot().order();
        if (order.isEmpty()) {
            source.sendSuccess(() -> Component.translatable("switchboard.stages.none"), false);
            return 0;
        }
        Set<String> setUp = WorldSettingsData.get(source.getServer()).setUp();
        Map<String, Integer> ranks = SwitchboardServer.snapshot().pack().ranks();
        for (int i = 0; i < order.size(); i++) {
            Stage stage = order.get(i);
            var pack = SwitchboardServer.snapshot().pack();
            String line = (i + 1) + ". " + stage.id() + "  rank " + ranks.getOrDefault(stage.id(), stage.rank())
                    + (stage.hasPages() ? "" : "  (no pages)")
                    + (pack.hidden().contains(stage.id()) ? "  [hidden]" : "")
                    + (pack.skipped().contains(stage.id()) ? "  [skipped]" : "")
                    + (stage.hasPages() && !setUp.contains(stage.id()) ? "  [not set up]" : "");
            source.sendSuccess(() -> Component.literal(line), false);
        }
        return order.size();
    }

    private static int list(CommandSourceStack source) {
        Map<String, JsonElement> overrides = ValueStore.overrides();
        if (overrides.isEmpty()) {
            source.sendSuccess(() -> Component.translatable("switchboard.list.none"), false);
            return 0;
        }
        overrides.forEach((key, value) -> {
            Layers.Source from = SwitchboardServer.sourceOf(source.getServer(), key);
            source.sendSuccess(() -> Component.literal(key + " = " + value + " (" + from.name().toLowerCase(java.util.Locale.ROOT) + ")"), false);
        });
        return overrides.size();
    }

    private static int get(CommandSourceStack source, String key) {
        SettingKey<?> setting = SwitchboardServer.snapshot().registry().key(key);
        if (setting == null) return fail(source, Component.translatable("switchboard.unknown", key));
        Object value = ValueStore.get(setting);
        Layers.Source from = SwitchboardServer.sourceOf(source.getServer(), key);
        List<String> users = SwitchboardServer.snapshot().registry().users(key);
        source.sendSuccess(() -> Component.literal(key + " = " + value + " (" + from.name().toLowerCase(java.util.Locale.ROOT)
                + ", " + setting.type().describe() + (users.size() > 1 ? ", used by " + String.join(", ", users) : "") + ")"), false);
        return 1;
    }

    private static int set(CommandSourceStack source, String key, String raw) {
        JsonElement value;
        try {
            value = JsonParser.parseString(raw);
        } catch (RuntimeException e) {
            // Bare words read as text, so "set townstead:style cozy" works without quotes.
            value = new com.google.gson.JsonPrimitive(raw);
        }
        return report(source, key, SwitchboardServer.set(source.getServer(), key, value));
    }

    private static int reset(CommandSourceStack source, String key) {
        return report(source, key, SwitchboardServer.reset(source.getServer(), key));
    }

    private static int reload(CommandSourceStack source) {
        SwitchboardServer.reload(source.getServer());
        source.sendSuccess(() -> Component.translatable("switchboard.reloaded"), true);
        return 1;
    }

    private static int report(CommandSourceStack source, String key, SwitchboardServer.Result result) {
        return switch (result) {
            case OK -> {
                source.sendSuccess(() -> Component.translatable("switchboard.changed", key), true);
                yield 1;
            }
            case UNKNOWN -> fail(source, Component.translatable("switchboard.unknown", key));
            case LOCKED -> fail(source, Component.translatable("switchboard.locked", key));
            case INVALID -> fail(source, Component.translatable("switchboard.invalid", key,
                    SwitchboardServer.snapshot().registry().key(key).type().describe()));
        };
    }

    private static int fail(CommandSourceStack source, Component message) {
        source.sendFailure(message);
        return 0;
    }
}
