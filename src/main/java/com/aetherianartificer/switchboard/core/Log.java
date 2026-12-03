package com.aetherianartificer.switchboard.core;

import java.util.function.BiConsumer;

/** Where core warnings go. The mod points this at its logger; tests and tools leave it on stderr. */
public final class Log {
    private Log() {}

    private static volatile BiConsumer<String, Throwable> sink = (message, error) -> {
        System.err.println("[Switchboard] " + message);
        if (error != null) error.printStackTrace();
    };

    public static void setSink(BiConsumer<String, Throwable> next) {
        sink = next;
    }

    public static void warn(String message) {
        sink.accept(message, null);
    }

    public static void warn(String message, Throwable error) {
        sink.accept(message, error);
    }
}
