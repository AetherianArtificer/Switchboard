package com.aetherianartificer.switchboard.api.v1;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The api/v1 classes must not name loader or Minecraft classes, so they load anywhere and stay stable across versions. */
class ApiV1IsolationTest {
    private static final List<String> FORBIDDEN = List.of("net/minecraft/", "net/neoforged/", "net/minecraftforge/", "com/mojang/");

    @Test
    void apiNamesNoGameOrLoaderClasses() throws IOException {
        String dirs = System.getProperty("switchboard.classes");
        assertFalse(dirs == null || dirs.isBlank(), "switchboard.classes is set by the build");
        List<String> leaks = new ArrayList<>();
        int checked = 0;
        for (String dir : dirs.split(java.io.File.pathSeparator)) {
            Path api = Path.of(dir, "com", "aetherianartificer", "switchboard", "api", "v1");
            if (!Files.isDirectory(api)) continue;
            try (Stream<Path> files = Files.walk(api)) {
                for (Path file : files.filter(p -> p.toString().endsWith(".class")).toList()) {
                    checked++;
                    String text = new String(readAll(file), StandardCharsets.ISO_8859_1);
                    for (String bad : FORBIDDEN) if (text.contains(bad)) leaks.add(file.getFileName() + " -> " + bad);
                }
            }
        }
        assertTrue(checked > 0, "found the compiled api classes");
        assertTrue(leaks.isEmpty(), "api/v1 leaks: " + leaks);
    }

    private static byte[] readAll(Path file) {
        try {
            return Files.readAllBytes(file);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
