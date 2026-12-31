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
import android.view.WindowManager.LayoutParams;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Full-screen telling-off shown when you swipe past a video someone sent you.
 * Plays res/raw/roast.ogg on the media stream; swap that file to change the clip.
 */
public final class SwipeWarning {

    private static final float FACE_END_ROTATION = 8f;      // degrees
    private static final float FACE_START_ROTATION = -25f;  // degrees
    private static final float FACE_START_SCALE = 0.3f;     // the face grows from this to full size
    private static final int BACKGROUND_COLOUR = 0xFFB3001B; // dark red
    private static final int FACE_ANIMATION_MS = 450;
    private static final int FACE_TEXT_SIZE_SP = 140;
    private static final int SUBTITLE_TEXT_SIZE_SP = 24;
    private static final int TEXT_COLOUR = 0xFFFFFFFF;
    private static final int TITLE_TEXT_SIZE_SP = 34;
    private static final long AFTER_CLIP_MS = 200;  // short pause once the clip ends
    private static final long MAX_MS = 12000;       // never cover the screen for longer than this
    private static final long MIN_MS = 2500;        // leaves time to get back to the home tab behind it
    private static final String FACE_EMOJI = "\uD83E\uDD28";  // face with a raised eyebrow

    private final AccessibilityService service;
    private final WindowManager windowManager;
    private final AudioManager audioManager;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private LinearLayout view;
    private MediaPlayer player;
    private AudioFocusRequest audioFocus;
    private Runnable onDone;

    private final Runnable finish = new Runnable() {
        @Override
        public void run() {
            Runnable done = onDone;
            hide();
            if (done != null) {
                done.run();
            }
        }
    };

    public SwipeWarning(AccessibilityService service) {
        this.service = service;
        this.windowManager = (WindowManager) service.getSystemService(Context.WINDOW_SERVICE);
        this.audioManager = (AudioManager) service.getSystemService(Context.AUDIO_SERVICE);
    }

    public boolean showing() {
        return view != null;
    }

    /** Returns false if the overlay could not be drawn. */
    public boolean show(Runnable done) {
        if (view != null) {
            return true;
        }
        TextView face = text(FACE_EMOJI, FACE_TEXT_SIZE_SP);
        LinearLayout box = warningBox(face);
        try {
            windowManager.addView(box, windowParams());
        } catch (Exception e) {
            return false;
        }
        view = box;
        onDone = done;
        animateFace(face);
        hideAfterClip(play());
        return true;
    }

    public void hide() {
        handler.removeCallbacks(finish);
        onDone = null;
        if (player != null) {
            player.release();
            player = null;
        }
        if (audioFocus != null) {
            audioManager.abandonAudioFocusRequest(audioFocus);
            audioFocus = null;
        }
        if (view != null) {
            try {
                windowManager.removeView(view);
            } catch (Exception ignored) {
            }
            view = null;
        }
    }

    /** The full-screen red box with the face and the telling-off. */
    private LinearLayout warningBox(TextView face) {
        LinearLayout box = new LinearLayout(service);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setBackgroundColor(BACKGROUND_COLOUR);
        box.setClickable(true); // swallow every touch
        box.addView(face);
        box.addView(text("You little bitch.", TITLE_TEXT_SIZE_SP));
        box.addView(text("You trying to scroll?", SUBTITLE_TEXT_SIZE_SP));
        return box;
    }

    private TextView text(String content, int textSizeSp) {
        TextView label = new TextView(service);
        label.setText(content);
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, textSizeSp);
        label.setTextColor(TEXT_COLOUR);
        label.setGravity(Gravity.CENTER);
        return label;
    }

    private LayoutParams windowParams() {
        int flags = LayoutParams.FLAG_NOT_FOCUSABLE     // Back still reaches the app underneath
                | LayoutParams.FLAG_LAYOUT_IN_SCREEN    // placed against the whole screen
                | LayoutParams.FLAG_LAYOUT_NO_LIMITS;   // may extend past the edges
        return new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT,
                LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, flags, PixelFormat.OPAQUE);
    }

    private void animateFace(TextView face) {
        face.setScaleX(FACE_START_SCALE);
        face.setScaleY(FACE_START_SCALE);
        face.setRotation(FACE_START_ROTATION);
        face.animate().scaleX(1f).scaleY(1f).rotation(FACE_END_ROTATION)
                .setDuration(FACE_ANIMATION_MS).start();
    }

    /** Starts the clip and returns its length in ms (0 if it can't be played). */
    private long play() {
        try {
            AudioAttributes audioAttributes = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).build();
            // Asks the video underneath to pause
            audioFocus = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                    .setAudioAttributes(audioAttributes)
                    .setOnAudioFocusChangeListener(new AudioManager.OnAudioFocusChangeListener() {
                        @Override
                        public void onAudioFocusChange(int change) {
                        }
                    }, handler).build();
            audioManager.requestAudioFocus(audioFocus);
            player = MediaPlayer.create(service, R.raw.roast, audioAttributes,
                    audioManager.generateAudioSessionId());
            if (player == null) {
                return 0;
            }
            player.start();
            return player.getDuration() + AFTER_CLIP_MS;
        } catch (Exception e) {
            return 0;
        }
    }

    /** Hides the warning when the clip ends, keeping within the shortest and longest times. */
    private void hideAfterClip(long clipMs) {
        long atLeastMinimum = Math.max(MIN_MS, clipMs);
        long showMs = Math.min(MAX_MS, atLeastMinimum);
        handler.postDelayed(finish, showMs);
    }
}
