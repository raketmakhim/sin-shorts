package io.github.sinshorts.blocker.matching;

import android.view.accessibility.AccessibilityNodeInfo;

import io.github.sinshorts.core.Rules;

/** Decides whether what is on screen is what a blocking rule describes. */
public interface ScreenMatcher {
    boolean matches(AccessibilityNodeInfo root, String screenApp, Rules.Rule rule);
}
