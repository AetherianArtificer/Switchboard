package com.aetherianartificer.switchboard.client;

import com.aetherianartificer.switchboard.api.v1.Stage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Mods' icons, shown only in the side list. A mod without one (or whose texture is missing) gets an empty
 * slot, so names stay lined up without a made-up badge; when no mod has an icon there is no slot at all.
 */
final class Icons {
    private Icons() {}

    /** Whether each icon texture exists, looked up once. */
    private static final Map<String, Optional<ResourceLocation>> FOUND = new HashMap<>();

    private static Optional<ResourceLocation> texture(Stage stage) {
        if (stage.icon() == null) return Optional.empty();
        return FOUND.computeIfAbsent(stage.icon(), id -> {
            ResourceLocation rl = ResourceLocation.tryParse(id);
            if (rl == null) return Optional.empty();
            return Minecraft.getInstance().getResourceManager().getResource(rl).isPresent() ? Optional.of(rl) : Optional.empty();
        });
    }

    /** Whether any of these stages has an icon to show, which decides whether the list keeps an icon slot. */
    static boolean any(List<Stage> stages) {
        return stages.stream().filter(Objects::nonNull).anyMatch(s -> texture(s).isPresent());
    }

    /** The mod's icon in a {@code size}-pixel square with its top-left at x, y; nothing when it has none. */
    static void draw(GuiGraphics g, Stage stage, int x, int y, int size) {
        // Mapping the whole texture to the square works for any image size.
        texture(stage).ifPresent(tex -> g.blit(tex, x, y, size, size, 0, 0, size, size, size, size));
    }
}
