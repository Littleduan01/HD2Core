package com.myhd2.hd2core.debug;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * Runtime hot-toggle for verbose combat diagnostic logging.
 * <p>
 * Defaults to {@code false} regardless of legacy JVM properties so production servers never
 * spam {@code INFO} logs on every bullet, explosion, stomp or foot sample. Toggled in-game via
 * {@code /hd2trace combat on|off} (OP 2) without restarting.
 */
public final class CombatTrace {

    private static volatile boolean combatEnabled = false;
    private static final List<Consumer<Boolean>> LISTENERS = new CopyOnWriteArrayList<>();

    private CombatTrace() {
    }

    /** True when verbose combat trace logging is enabled at runtime. */
    public static boolean combat() {
        return combatEnabled;
    }

    /** Updates the runtime combat trace toggle and notifies registered listeners. */
    public static boolean setCombat(boolean enabled) {
        combatEnabled = enabled;
        for (Consumer<Boolean> listener : LISTENERS) {
            try {
                listener.accept(enabled);
            } catch (Throwable ignored) {
                // Diagnostic listener failures must never break command execution.
            }
        }
        return combatEnabled;
    }

    /** Registers a callback invoked whenever the combat trace state changes. */
    public static void onCombatChanged(Consumer<Boolean> listener) {
        if (listener != null && !LISTENERS.contains(listener)) {
            LISTENERS.add(listener);
        }
    }

    /** Removes a previously registered listener (for clean lifecycle teardown / tests). */
    public static void removeListener(Consumer<Boolean> listener) {
        if (listener != null) {
            LISTENERS.remove(listener);
        }
    }
}
