package io.github.sinshorts.overlay;

import io.github.sinshorts.R;
import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.graphics.PixelFormat;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Full-screen telling-off shown when you swipe past a video someone sent you.
 * Plays res/raw/roast.ogg on the media stream; swap that file to change the clip.
 */
public final class SwipeWarning {

    private static final long MIN_MS = 2500;   // leaves time to get back to the home tab behind it
    private static final long MAX_MS = 12000;  // never cover the screen for longer than this

    private final AccessibilityService service;
    private final WindowManager wm;
    private final AudioManager audio;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private LinearLayout view;
    private MediaPlayer player;
    private AudioFocusRequest focus;
    private Runnable onDone;

    private final Runnable finish = new Runnable() {
        @Override
        public void run() {
            Runnable done = onDone;
            hide();
            if (done != null) done.run();
        }
    };

    public SwipeWarning(AccessibilityService service) {
        this.service = service;
        this.wm = (WindowManager) service.getSystemService(Context.WINDOW_SERVICE);
        this.audio = (AudioManager) service.getSystemService(Context.AUDIO_SERVICE);
    }

    public boolean showing() {
        return view != null;
    }

    /** Returns false if the overlay could not be drawn. */
    public boolean show(Runnable done) {
        if (view != null) return true;
        LinearLayout box = new LinearLayout(service);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setBackgroundColor(0xFFB3001B);
        box.setClickable(true); // swallow every touch
        TextView face = text("\uD83E\uDD28", 140);
        box.addView(face);
        box.addView(text("You little bitch.", 34));
        box.addView(text("You trying to scroll?", 24));

        WindowManager.LayoutParams p = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                // Not focusable, so Back still reaches the app underneath
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.OPAQUE);
        try {
            wm.addView(box, p);
        } catch (Exception e) {
            return false;
        }
        view = box;
        onDone = done;
        face.setScaleX(0.3f);
        face.setScaleY(0.3f);
        face.setRotation(-25f);
        face.animate().scaleX(1f).scaleY(1f).rotation(8f).setDuration(450).start();

        handler.postDelayed(finish, Math.min(MAX_MS, Math.max(MIN_MS, play())));
        return true;
    }

    /** Starts the clip and returns its length in ms (0 if it can't be played). */
    private long play() {
        try {
            AudioAttributes attrs = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).build();
            // Asks the video underneath to pause
            focus = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                    .setAudioAttributes(attrs)
                    .setOnAudioFocusChangeListener(new AudioManager.OnAudioFocusChangeListener() {
                        @Override
                        public void onAudioFocusChange(int change) {
                        }
                    }, handler).build();
            audio.requestAudioFocus(focus);
            player = MediaPlayer.create(service, R.raw.roast, attrs, audio.generateAudioSessionId());
            if (player == null) return 0;
            player.start();
            return player.getDuration() + 200;
        } catch (Exception e) {
            return 0;
        }
    }

    public void hide() {
        handler.removeCallbacks(finish);
        onDone = null;
        if (player != null) {
            player.release();
            player = null;
        }
        if (focus != null) {
            audio.abandonAudioFocusRequest(focus);
            focus = null;
        }
        if (view != null) {
            try {
                wm.removeView(view);
            } catch (Exception ignored) {
            }
            view = null;
        }
    }

    private TextView text(String s, int sp) {
        TextView t = new TextView(service);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(0xFFFFFFFF);
        t.setGravity(Gravity.CENTER);
        return t;
    }
}
