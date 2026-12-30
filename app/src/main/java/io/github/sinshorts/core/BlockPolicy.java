package io.github.sinshorts.core;

/** Qué hacer al detectar un vídeo corto: esperar, «Atrás» o ir al inicio. Lógica pura, sin Android. */
public final class BlockPolicy {

    public static final long COOLDOWN = 700;        // ms mínimos entre dos "Atrás"
    private static final long RETRY_WINDOW = 4000;  // ventana para contar reintentos
    private static final int BACKS_BEFORE_HOME = 3;

    public enum Action { WAIT, BACK, HOME }

    private long lastAction, retryStart;
    private int retries;

    public Action next(boolean wholeApp, long now) {
        if (now - lastAction < COOLDOWN) return Action.WAIT;
        if (now - retryStart > RETRY_WINDOW) {
            retryStart = now;
            retries = 0;
        }
        retries++;
        lastAction = now;
        if (!wholeApp && retries < BACKS_BEFORE_HOME) return Action.BACK;
        retries = 0;
        return Action.HOME;
    }

    /** Otra parte ya ha actuado (el aviso al deslizar): respetar la espera. */
    public void acted(long now) {
        lastAction = now;
    }
}
