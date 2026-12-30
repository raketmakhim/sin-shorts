package io.github.sinshorts.blocker.matching;

import android.view.accessibility.AccessibilityNodeInfo;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import io.github.sinshorts.core.Rules;

/** Rules for browsers: matches the address in the address bar. */
public final class BrowserMatcher implements ScreenMatcher {

    private static final String[] URL_BAR_IDS = {
            "url_bar",                          // Chrome, Brave, Edge
            "mozac_browser_toolbar_url_view",   // Firefox
            "omnibarTextInput",                 // DuckDuckGo
            "location_bar_edit_text",
    };

    @Override
    public boolean matches(AccessibilityNodeInfo root, String browserApp, Rules.Rule rule) {
        for (AccessibilityNodeInfo addressBar : addressBars(root, browserApp)) {
            if (addressBar.isFocused()) {  // don't interrupt while you are typing
                continue;
            }
            CharSequence address = addressBar.getText();
            if (address != null && address.toString().toLowerCase(Locale.ROOT).contains(rule.value)) {
                return true;
            }
        }
        return false;
    }

    /** The address on screen, or "" if there is none. */
    public String currentUrl(AccessibilityNodeInfo root, String browserApp) {
        for (AccessibilityNodeInfo addressBar : addressBars(root, browserApp)) {
            if (addressBar.getText() != null) {
                return addressBar.getText().toString();
            }
        }
        return "";
    }

    private static List<AccessibilityNodeInfo> addressBars(AccessibilityNodeInfo root, String browserApp) {
        List<AccessibilityNodeInfo> found = new ArrayList<AccessibilityNodeInfo>();
        for (String id : URL_BAR_IDS) {
            List<AccessibilityNodeInfo> nodes = root.findAccessibilityNodeInfosByViewId(browserApp + ":id/" + id);
            if (nodes == null) {
                continue;
            }
            for (AccessibilityNodeInfo node : nodes) {
                if (node != null) {
                    found.add(node);
                }
            }
        }
        return found;
    }
}
