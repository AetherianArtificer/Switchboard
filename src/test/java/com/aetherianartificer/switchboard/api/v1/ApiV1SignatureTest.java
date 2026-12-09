package com.aetherianartificer.switchboard.api.v1;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Member;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * Guards api/v1 against breaking changes. Mods bundle Switchboard as jar in jar and the loader keeps only
 * the newest copy, so a mod built against an older Switchboard runs on a newer one: anything removed or
 * changed in api/v1 crashes it with NoSuchMethodError. This test records every public and protected
 * signature in api/v1 to {@code api/v1-signatures.txt} and fails when one is missing or different.
 *
 * <ul>
 *   <li>Something removed or changed: the build fails. Put it back, or keep the old signature beside the new
 *       one. A real break belongs in a new {@code api.v2} package, never in v1.</li>
 *   <li>Something added: the build fails until the list is updated, so additions are a deliberate step.
 *       Update it with {@code gradlew test -PupdateApi=true}, and bump the minor version.</li>
 * </ul>
 */
class ApiV1SignatureTest {
    private static final String PACKAGE = "com.aetherianartificer.switchboard.api.v1";

    @Test
    void apiV1KeepsEveryPublishedSignature() throws IOException {
        String baselineProperty = System.getProperty("switchboard.apiBaseline");
        assertFalse(baselineProperty == null || baselineProperty.isBlank(), "switchboard.apiBaseline is set by the build");
        Path baselineFile = Path.of(baselineProperty);
        TreeSet<String> now = currentSignatures();
        assertFalse(now.isEmpty(), "found the compiled api/v1 classes");

        if (Boolean.parseBoolean(System.getProperty("switchboard.updateApi", "false"))) {
            Files.createDirectories(baselineFile.getParent());
            Files.writeString(baselineFile, header() + String.join("\n", now) + "\n", StandardCharsets.UTF_8);
            return;
        }
        assertTrue(Files.exists(baselineFile), "no baseline at " + baselineFile + ": run gradlew test -PupdateApi=true once");
        TreeSet<String> before = Files.readAllLines(baselineFile, StandardCharsets.UTF_8).stream()
                .filter(l -> !l.isBlank() && !l.startsWith("#"))
                .collect(Collectors.toCollection(TreeSet::new));

        List<String> removed = before.stream().filter(s -> !now.contains(s)).toList();
        List<String> added = now.stream().filter(s -> !before.contains(s)).toList();
        if (!removed.isEmpty()) {
            fail("api/v1 lost or changed " + removed.size() + " signature(s). Mods built against an earlier "
                    + "Switchboard would crash with NoSuchMethodError. Restore them, or keep the old ones next to the new; "
                    + "a real break goes in api.v2.\n  - " + String.join("\n  - ", removed)
                    + (added.isEmpty() ? "" : "\nNew signatures (maybe the changed versions):\n  + " + String.join("\n  + ", added)));
        }
        if (!added.isEmpty()) {
            fail("api/v1 gained " + added.size() + " signature(s). If that's intended, record them with "
                    + "gradlew test -PupdateApi=true and bump the minor version:\n  + " + String.join("\n  + ", added));
        }
    }

    private static String header() {
        return """
                # Every public signature of Switchboard's api/v1, checked by ApiV1SignatureTest.
                # Mods compiled against an earlier Switchboard run on the newest bundled copy, so nothing here may
                # be removed or changed. Additions: gradlew test -PupdateApi=true, then bump the minor version.
                """;
    }

    /** One line per public type, field, constructor and method in api/v1, written the same way on every JDK. */
    private static TreeSet<String> currentSignatures() throws IOException {
        TreeSet<String> out = new TreeSet<>();
        for (Class<?> type : apiClasses()) {
            if (!Modifier.isPublic(type.getModifiers())) continue;
            out.add("type " + typeLine(type));
            for (Field f : type.getDeclaredFields()) {
                if (visible(f) && !f.isSynthetic()) {
                    out.add("field " + type.getName() + "." + f.getName() + " : " + f.getGenericType().getTypeName()
                            + mods(f.getModifiers(), Modifier.STATIC | Modifier.FINAL));
                }
            }
            for (Constructor<?> c : type.getDeclaredConstructors()) {
                if (visible(c) && !c.isSynthetic()) {
                    out.add("ctor " + type.getName() + "(" + params(c.getGenericParameterTypes()) + ")");
                }
            }
            for (Method m : type.getDeclaredMethods()) {
                if (!visible(m) || m.isSynthetic() || m.isBridge()) continue;
                out.add("method " + type.getName() + "." + m.getName() + "(" + params(m.getGenericParameterTypes()) + ") : "
                        + m.getGenericReturnType().getTypeName()
                        + mods(m.getModifiers(), Modifier.STATIC | Modifier.ABSTRACT)
                        + (m.isDefault() ? " default" : ""));
            }
        }
        return out;
    }

    private static String typeLine(Class<?> type) {
        String kind = type.isAnnotation() ? "@interface" : type.isInterface() ? "interface" : type.isEnum() ? "enum"
                : type.isRecord() ? "record" : "class";
        StringBuilder s = new StringBuilder(kind).append(' ').append(type.getName());
        if (!type.isInterface() && !type.isEnum() && !type.isRecord() && type.getGenericSuperclass() != null
                && type.getSuperclass() != Object.class) {
            s.append(" extends ").append(type.getGenericSuperclass().getTypeName());
        }
        String interfaces = Arrays.stream(type.getGenericInterfaces()).map(java.lang.reflect.Type::getTypeName).sorted()
                .collect(Collectors.joining(", "));
        if (!interfaces.isEmpty()) s.append(type.isInterface() ? " extends " : " implements ").append(interfaces);
        // Final and abstract change what callers may do (subclass, instantiate). Interfaces are always abstract.
        if (!type.isInterface() && !type.isEnum() && !type.isRecord()) s.append(mods(type.getModifiers(), Modifier.FINAL | Modifier.ABSTRACT));
        return s.toString();
    }

    private static boolean visible(Member member) {
        int m = member.getModifiers();
        return Modifier.isPublic(m) || Modifier.isProtected(m) && !Modifier.isFinal(member.getDeclaringClass().getModifiers());
    }

    private static String params(java.lang.reflect.Type[] types) {
        return Arrays.stream(types).map(java.lang.reflect.Type::getTypeName).collect(Collectors.joining(", "));
    }

    private static String mods(int modifiers, int mask) {
        String s = Modifier.toString(modifiers & mask);
        return s.isEmpty() ? "" : " [" + s + "]";
    }

    private static List<Class<?>> apiClasses() throws IOException {
        String dirs = System.getProperty("switchboard.classes");
        assertFalse(dirs == null || dirs.isBlank(), "switchboard.classes is set by the build");
        List<Class<?>> out = new ArrayList<>();
        for (String dir : dirs.split(java.io.File.pathSeparator)) {
            Path root = Path.of(dir);
            Path api = root.resolve(PACKAGE.replace('.', java.io.File.separatorChar));
            if (!Files.isDirectory(api)) continue;
            try (Stream<Path> files = Files.walk(api)) {
                for (Path file : files.filter(p -> p.toString().endsWith(".class")).toList()) {
                    String name = root.relativize(file).toString().replace(java.io.File.separatorChar, '.');
                    name = name.substring(0, name.length() - ".class".length());
                    try {
                        out.add(Class.forName(name, false, ApiV1SignatureTest.class.getClassLoader()));
                    } catch (ClassNotFoundException e) {
                        throw new IOException("could not load " + name, e);
                    }
                }
            }
        }
        return out;
    }
}
