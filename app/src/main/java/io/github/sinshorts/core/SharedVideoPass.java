package io.github.sinshorts.core;

import java.util.Set;

/**
 * Vídeos que te mandan: se permite ese, y solo ese. Lógica pura, sin Android (se prueba en el PC);
 * el servicio le da los datos y la hora.
 */
public final class SharedVideoPass {

    private static final long ENTRY_WINDOW = 4000; // abrir desde otra app: hasta 4 s
    private static final long GRACE = 1200;        // primeros ms: los desplazamientos no cuentan

    private String pkg;
    private String url;
    private long grantedAt;
    private boolean revoked;

    /** Paquetes que aparecen por encima sin que hayas cambiado de app. */
    public static boolean isTransient(String pkg, String ownPkg) {
        return pkg.equals(ownPkg) || pkg.equals("com.android.systemui")
                || pkg.contains("inputmethod") || pkg.contains("keyboard");
    }

    /** ¿Acabas de llegar desde otra app (no desde el escritorio)? */
    public static boolean openedFromOtherApp(String prevPkg, long msSinceEntry, Set<String> launchers, String ownPkg) {
        return msSinceEntry < ENTRY_WINDOW && prevPkg.length() > 0
                && !launchers.contains(prevPkg) && !isTransient(prevPkg, ownPkg);
    }

    /** ¿Este desplazamiento es pasar al siguiente vídeo (y no, por ejemplo, abrir los comentarios)? */
    public static boolean isNextVideoSwipe(String pkg, String viewId) {
        if (pkg.equals("com.instagram.android")) return viewId != null && viewId.contains("clips");
        if (pkg.equals("com.google.android.youtube")) return viewId != null && viewId.contains("reel");
        return true; // TikTok y otras: cualquier deslizamiento es pasar al siguiente
    }

    /**
     * Hay un vídeo corto en pantalla: ¿se deja ver? {@code url} solo en navegadores (si no, null).
     * {@code invited}: vienes de un chat o de otra app.
     */
    public boolean allows(String pkg, String url, boolean invited, long now) {
        if (pkg.equals(this.pkg)) {
            if (revoked) return false;
            return this.url == null || this.url.equals(url);
        }
        if (!invited) return false;
        this.pkg = pkg;
        this.url = url;
        grantedAt = now;
        revoked = false;
        return true;
    }

    /** ¿Hay un permiso que un deslizamiento pueda gastar? (En navegadores manda la dirección.) */
    public boolean revocableBySwipe(String pkg, long now) {
        return pkg.equals(this.pkg) && url == null && !revoked && now - grantedAt > GRACE;
    }

    public boolean isFor(String pkg) {
        return pkg.equals(this.pkg);
    }

    public void revoke() {
        revoked = true;
    }

    /** Has pasado a otra app. */
    public void onForeground(String pkg) {
        if (!pkg.equals(this.pkg)) this.pkg = null;
    }

    /** En {@code pkg} ya no hay vídeo corto: el permiso no sirve para el próximo. */
    public void onNoShortVideo(String pkg) {
        if (pkg.equals(this.pkg)) this.pkg = null;
    }

    public void clear() {
        pkg = null;
    }
}
