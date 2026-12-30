package io.github.sinshorts.overlay;

import io.github.sinshorts.R;
import io.github.sinshorts.core.Language;
import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * «Cortina»: una capa que tapa una zona concreta de otra app (el feed de inicio o
 * Explorar de Instagram) y bloquea el scroll ahí, dejando libre el resto de la pantalla.
 * Usa la capa propia de los servicios de accesibilidad, así que no necesita permisos extra.
 */
public final class FeedCover {

    public static final int NONE = 0, HOME_FEED = 1, EXPLORE = 2;
    private static final int MAX_TAP_MOVEMENT_DP = 12;  // a finger that moves further is swiping

    public interface Actions {
        void openFollowingFeed();

        void openSearch();

        /** Has tocado la pantalla fuera de la cortina (historias, mensajes, pestañas…). */
        void onOutsideTouch();

        /** Escudo de la parte de arriba del inicio: toque, pulsación larga y deslizamiento horizontal. */
        void onShieldTap(float x, float y);

        void onShieldLongPress(float x, float y);

        void onShieldSwipe(float x0, float y0, float dx);

        /** Has levantado el dedo de ese botón: repetir el toque en Instagram. */
        void onHotspotUp(float x, float y, long pressMs);
    }

    private final AccessibilityService service;
    private final WindowManager wm;
    private final Actions actions;

    private View view;
    private int mode = NONE;

    // Zonas invisibles sobre los botones que sacan del inicio (pestañas, iconos de la cabecera)
    private final java.util.List<View> hotspotViews = new java.util.ArrayList<View>();
    private final java.util.List<Rect> hotspotRects = new java.util.ArrayList<Rect>();
    private boolean hotspotTouchActive;

    private final Rect bounds = new Rect();

    public FeedCover(AccessibilityService service, Actions actions) {
        this.service = service;
        this.actions = actions;
        this.wm = (WindowManager) service.getSystemService(Context.WINDOW_SERVICE);
    }

    public int mode() {
        return mode;
    }

    public void show(int newMode, Rect r) {
        if (view != null && mode == newMode) {
            if (!bounds.equals(r)) {
                bounds.set(r);
                try {
                    wm.updateViewLayout(view, params(r, mode));
                } catch (Exception e) {
                    hide();
                }
            }
            return;
        }
        hide();
        view = build(newMode);
        mode = newMode;
        bounds.set(r);
        try {
            wm.addView(view, params(r, newMode));
        } catch (Exception e) {
            view = null;
            mode = NONE;
        }
    }

    // Escudo transparente sobre la cabecera y las historias del inicio: nada se desliza debajo
    private View shieldView;
    private final Rect shieldRect = new Rect();

    public void setShield(Rect r) {
        if (hotspotTouchActive) return;
        if (r == null || r.height() <= 0) {
            removeShield();
            return;
        }
        if (shieldView != null && shieldRect.equals(r)) return;
        if (shieldView != null) {
            shieldRect.set(r);
            try {
                wm.updateViewLayout(shieldView, overlayParams(r));
            } catch (Exception ignored) {
            }
            return;
        }
        final android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper());
        View v = new View(service);
        v.setOnTouchListener(new View.OnTouchListener() {
            float x0, y0;
            boolean moved, longDone;
            final Runnable longPress = new Runnable() {
                @Override
                public void run() {
                    longDone = true;
                    actions.onShieldLongPress(x0, y0);
                }
            };

            @Override
            public boolean onTouch(View view, android.view.MotionEvent e) {
                switch (e.getActionMasked()) {
                    case android.view.MotionEvent.ACTION_DOWN:
                        x0 = e.getRawX();
                        y0 = e.getRawY();
                        moved = false;
                        longDone = false;
                        h.postDelayed(longPress, 500);
                        return true;
                    case android.view.MotionEvent.ACTION_MOVE:
                        if (!moved && movedTooFar(x0, y0, e)) {
                            moved = true;
                            h.removeCallbacks(longPress);
                        }
                        return true;
                    case android.view.MotionEvent.ACTION_UP:
                        h.removeCallbacks(longPress);
                        if (longDone) return true;
                        float dx = e.getRawX() - x0, dy = e.getRawY() - y0;
                        if (!moved) {
                            actions.onShieldTap(x0, y0);
                        } else if (Math.abs(dx) > dp(40) && Math.abs(dx) > 1.5f * Math.abs(dy)) {
                            actions.onShieldSwipe(x0, y0, dx);
                        }
                        // deslizamientos verticales: no hacen nada
                        return true;
                    case android.view.MotionEvent.ACTION_CANCEL:
                        h.removeCallbacks(longPress);
                        return true;
                    default:
                        return true;
                }
            }
        });
        try {
            wm.addView(v, overlayParams(r));
            shieldView = v;
            shieldRect.set(r);
        } catch (Exception ignored) {
        }
    }

    void removeShield() {
        if (shieldView != null) {
            try {
                wm.removeView(shieldView);
            } catch (Exception ignored) {
            }
        }
        shieldView = null;
        shieldRect.setEmpty();
    }

    private WindowManager.LayoutParams overlayParams(Rect r) {
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(r.width(), r.height(),
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSPARENT);
        p.gravity = Gravity.TOP | Gravity.LEFT;
        p.x = r.left;
        p.y = r.top;
        try {
            WindowManager.LayoutParams.class.getField("layoutInDisplayCutoutMode").setInt(p, 3);
        } catch (Exception ignored) {
        }
        return p;
    }

    /** Coloca (o recoloca) las zonas táctiles. No hace nada si no han cambiado. */
    public void setHotspots(java.util.List<Rect> rects) {
        if (hotspotTouchActive) return; // no tocar mientras tienes el dedo encima
        if (rects.equals(hotspotRects)) return;
        removeHotspots();
        for (Rect r : rects) {
            if (r.width() <= 0 || r.height() <= 0) continue;
            View v = new View(service);
            v.setOnTouchListener(new View.OnTouchListener() {
                long t0;
                float x0, y0;

                @Override
                public boolean onTouch(View view, android.view.MotionEvent e) {
                    switch (e.getActionMasked()) {
                        case android.view.MotionEvent.ACTION_DOWN:
                            t0 = e.getEventTime();
                            x0 = e.getRawX();
                            y0 = e.getRawY();
                            hotspotTouchActive = true;
                            return true;
                        case android.view.MotionEvent.ACTION_UP:
                            hotspotTouchActive = false;
                            // A swipe is not a press: leave the cover where it is
                            boolean swiped = movedTooFar(x0, y0, e);
                            if (!swiped) {
                                actions.onHotspotUp(e.getRawX(), e.getRawY(), e.getEventTime() - t0);
                            }
                            return true;
                        case android.view.MotionEvent.ACTION_CANCEL:
                            hotspotTouchActive = false;
                            removeHotspots();
                            return true;
                        default:
                            return true;
                    }
                }
            });
            try {
                wm.addView(v, overlayParams(r));
                hotspotViews.add(v);
                hotspotRects.add(new Rect(r));
            } catch (Exception ignored) {
            }
        }
    }

    public void removeHotspots() {
        hotspotTouchActive = false;
        for (View v : hotspotViews) {
            try {
                wm.removeView(v);
            } catch (Exception ignored) {
            }
        }
        hotspotViews.clear();
        hotspotRects.clear();
    }

    /** Quita solo la cortina visible; las zonas táctiles siguen hasta que levantes el dedo. */
    public void hideKeepingHotspots() {
        boolean keep = hotspotTouchActive;
        removeShield();
        if (view != null) {
            try {
                wm.removeView(view);
            } catch (Exception ignored) {
            }
        }
        view = null;
        mode = NONE;
        bounds.setEmpty();
        if (!keep) removeHotspots();
    }

    public void hide() {
        removeShield();
        removeHotspots();
        if (view != null) {
            try {
                wm.removeView(view);
            } catch (Exception ignored) {
            }
        }
        view = null;
        mode = NONE;
        bounds.setEmpty();
    }

    private WindowManager.LayoutParams params(Rect r, int m) {
        int flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                // Avisar al instante de cualquier toque fuera de la cortina
                | WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH;
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(
                r.width(), r.height(),
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                flags, PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.TOP | Gravity.LEFT;
        p.x = r.left;
        p.y = r.top;
        try {
            // Android 9+: colocar la capa en coordenadas exactas de pantalla
            WindowManager.LayoutParams.class.getField("layoutInDisplayCutoutMode").setInt(p, 3);
        } catch (Exception ignored) {
        }
        return p;
    }

    /** Has the finger moved too far from where it touched down to count as a tap? */
    private boolean movedTooFar(float startX, float startY, android.view.MotionEvent e) {
        boolean movedSideways = Math.abs(e.getRawX() - startX) > dp(MAX_TAP_MOVEMENT_DP);
        boolean movedUpOrDown = Math.abs(e.getRawY() - startY) > dp(MAX_TAP_MOVEMENT_DP);

        return movedSideways || movedUpOrDown;
    }

    private int dp(int v) {
        return Math.round(v * service.getResources().getDisplayMetrics().density);
    }

    private View build(int m) {
        boolean dark = (service.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        int bg = dark ? 0xFF0F0F0F : 0xFFFAFAFA;
        int fg = dark ? 0xFFF2F2F2 : 0xFF1A1A1A;
        int muted = dark ? 0xFFA8A8A8 : 0xFF666666;
        int accent = dark ? 0xFFFF6B6E : 0xFFE5383B;
        int onAccent = dark ? 0xFF1A0505 : 0xFFFFFFFF;

        LinearLayout box = new LinearLayout(service);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setBackgroundColor(bg);
        box.setPadding(dp(28), dp(16), dp(28), dp(16));
        // Consumir los toques: así el feed de debajo no se puede deslizar
        box.setClickable(true);
        box.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, android.view.MotionEvent e) {
                if (e.getActionMasked() == android.view.MotionEvent.ACTION_OUTSIDE) {
                    actions.onOutsideTouch();
                }
                // Todo lo demás (scroll, deslizamientos) se absorbe: el feed de debajo no se mueve
                return true;
            }
        });

        box.addView(label("SIN SHORTS", 12, accent, true));
        boolean home = m == HOME_FEED;
        TextView title = label(home ? Language.text(service, R.string.cover_only_people_you_follow) : Language.text(service, R.string.cover_explore_is_covered), 22, fg, true);
        title.setPadding(0, dp(8), 0, dp(8));
        box.addView(title);
        box.addView(label(home
                ? Language.text(service, R.string.cover_home_mixes_in_endless)
                : Language.text(service, R.string.cover_this_is_only_content),
                15, muted, false));

        Button b = new Button(service, null, android.R.attr.borderlessButtonStyle);
        b.setText(home ? Language.text(service, R.string.cover_open_following) : Language.text(service, R.string.cover_search));
        b.setAllCaps(false);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setTextColor(onAccent);
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(accent);
        shape.setCornerRadius(dp(24));
        b.setBackground(shape);
        b.setPadding(dp(28), 0, dp(28), 0);
        b.setMinHeight(dp(50));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(20);
        b.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (mode == HOME_FEED) actions.openFollowingFeed();
                else actions.openSearch();
            }
        });
        box.addView(b, lp);

        if (home) {
            TextView hint = label(Language.text(service, R.string.cover_or_tap_the_instagram),
                    13, muted, false);
            hint.setPadding(0, dp(16), 0, 0);
            box.addView(hint);
        }
        return box;
    }

    private TextView label(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(service);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER);
        t.setLineSpacing(0, 1.15f);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        if (bold && sp <= 12) t.setLetterSpacing(0.1f);
        return t;
    }
}
