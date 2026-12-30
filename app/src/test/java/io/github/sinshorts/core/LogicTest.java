package io.github.sinshorts.core;

import io.github.sinshorts.core.BlockPolicy.Action;

import java.util.Collections;
import java.util.Set;

/** Pruebas sin dependencias: ./test.sh */
public final class LogicTest {

    private static final String IG = "com.instagram.android", YT = "com.google.android.youtube";
    private static final String CHROME = "com.android.chrome", OWN = "io.github.sinshorts";
    private static final Set<String> LAUNCHERS = Collections.singleton("launcher");
    private static int failed;

    private static void check(String name, Object expected, Object actual) {
        boolean ok = expected.equals(actual);
        if (!ok) failed++;
        System.out.println((ok ? "PASS  " : "FAIL  ") + name + (ok ? "" : "  (expected " + expected + ", got " + actual + ")"));
    }

    private static SharedVideoPass granted(String pkg, String url) {
        SharedVideoPass p = new SharedVideoPass();
        p.allows(pkg, url, true, 10_000);
        return p;
    }

    public static void main(String[] args) {
        System.out.println("Shared videos");
        check("not allowed if nobody sent it", false, new SharedVideoPass().allows(IG, null, false, 10_000));
        check("allowed from a chat or another app", true, new SharedVideoPass().allows(IG, null, true, 10_000));
        check("stays allowed while you watch it", true, granted(IG, null).allows(IG, null, false, 99_000));
        check("does not carry to another app", false, granted(IG, null).allows(YT, null, false, 11_000));

        check("swipe ignored in the first 1.2 s", false, granted(IG, null).revocableBySwipe(IG, 11_200));
        check("swipe counts after 1.2 s", true, granted(IG, null).revocableBySwipe(IG, 11_201));
        SharedVideoPass p = granted(IG, null);
        p.revoke();
        check("blocked after swiping on", false, p.allows(IG, null, true, 20_000));

        p = granted(IG, null);
        p.onForeground(IG);
        check("kept while the same app is in front", true, p.allows(IG, null, false, 20_000));
        p.onForeground(YT);
        check("ends when you switch app", false, p.allows(IG, null, false, 20_000));
        p = granted(IG, null);
        p.onNoShortVideo(IG);
        check("ends when you leave the video", false, p.allows(IG, null, false, 20_000));
        p = granted(IG, null);
        p.clear();
        check("ends when cleared", false, p.allows(IG, null, false, 20_000));

        check("browser: same address stays allowed", true, granted(CHROME, "a").allows(CHROME, "a", false, 20_000));
        check("browser: new address is blocked", false, granted(CHROME, "a").allows(CHROME, "b", false, 20_000));
        check("browser: swiping does not end it", false, granted(CHROME, "a").revocableBySwipe(CHROME, 20_000));

        check("came from WhatsApp", true, SharedVideoPass.openedFromOtherApp("com.whatsapp", 3999, LAUNCHERS, OWN));
        check("too long after arriving", false, SharedVideoPass.openedFromOtherApp("com.whatsapp", 4000, LAUNCHERS, OWN));
        check("opened from the home screen", false, SharedVideoPass.openedFromOtherApp("launcher", 0, LAUNCHERS, OWN));
        check("no previous app", false, SharedVideoPass.openedFromOtherApp("", 0, LAUNCHERS, OWN));
        check("came from Sin Shorts itself", false, SharedVideoPass.openedFromOtherApp(OWN, 0, LAUNCHERS, OWN));
        check("keyboard is not another app", false, SharedVideoPass.openedFromOtherApp("x.inputmethod", 0, LAUNCHERS, OWN));

        check("Instagram: Reel swipe", true, SharedVideoPass.isNextVideoSwipe(IG, IG + ":id/clips_viewer_view_pager"));
        check("Instagram: scrolling comments", false, SharedVideoPass.isNextVideoSwipe(IG, IG + ":id/comments_list"));
        check("YouTube: Shorts swipe", true, SharedVideoPass.isNextVideoSwipe(YT, YT + ":id/reel_recycler"));
        check("YouTube: unknown view", false, SharedVideoPass.isNextVideoSwipe(YT, null));
        check("TikTok: any scroll", true, SharedVideoPass.isNextVideoSwipe("com.zhiliaoapp.musically", null));

        System.out.println("Blocking");
        BlockPolicy b = new BlockPolicy();
        check("first time presses Back", Action.BACK, b.next(false, 10_000));
        check("waits 0.7 s between actions", Action.WAIT, b.next(false, 10_699));
        check("second time presses Back", Action.BACK, b.next(false, 10_700));
        check("third time goes home", Action.HOME, b.next(false, 11_400));
        check("count restarts after going home", Action.BACK, b.next(false, 12_100));
        b = new BlockPolicy();
        b.next(false, 10_000);
        b.next(false, 11_000);
        check("count restarts after 4 s", Action.BACK, b.next(false, 14_001));
        check("a blocked app goes straight home", Action.HOME, new BlockPolicy().next(true, 10_000));
        b = new BlockPolicy();
        b.acted(10_000);
        check("waits after the swipe warning", Action.WAIT, b.next(false, 10_500));

        System.out.println(failed == 0 ? "All passed." : failed + " FAILED");
        if (failed > 0) System.exit(1);
    }
}
