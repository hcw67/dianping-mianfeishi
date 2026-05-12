package com.codex.dianpingassist;

import android.graphics.Rect;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.ArrayList;
import java.util.List;

public final class AccessibilityNodeUtils {
    private AccessibilityNodeUtils() {
    }

    public static boolean containsText(AccessibilityNodeInfo root, String text) {
        return !findByTextContains(root, text).isEmpty();
    }

    public static AccessibilityNodeInfo firstByTextExact(AccessibilityNodeInfo root, String text) {
        List<AccessibilityNodeInfo> nodes = new ArrayList<>();
        collect(root, node -> text.equals(textOf(node)), nodes);
        return nodes.isEmpty() ? null : nodes.get(0);
    }

    public static List<AccessibilityNodeInfo> findByTextExact(AccessibilityNodeInfo root, String text) {
        List<AccessibilityNodeInfo> nodes = new ArrayList<>();
        collect(root, node -> text.equals(textOf(node)), nodes);
        return nodes;
    }

    public static AccessibilityNodeInfo firstByTextContains(AccessibilityNodeInfo root, String text) {
        List<AccessibilityNodeInfo> nodes = findByTextContains(root, text);
        return nodes.isEmpty() ? null : nodes.get(0);
    }

    public static List<AccessibilityNodeInfo> findByTextContains(AccessibilityNodeInfo root, String text) {
        List<AccessibilityNodeInfo> nodes = new ArrayList<>();
        collect(root, node -> textOf(node).contains(text), nodes);
        return nodes;
    }

    public static List<AccessibilityNodeInfo> sortedByTop(List<AccessibilityNodeInfo> nodes) {
        nodes.sort((left, right) -> {
            Rect a = bounds(left);
            Rect b = bounds(right);
            return Integer.compare(a.centerY(), b.centerY());
        });
        return nodes;
    }

    public static AccessibilityNodeInfo clickableNode(AccessibilityNodeInfo node) {
        AccessibilityNodeInfo current = node;
        while (current != null) {
            if (current.isClickable() && current.isEnabled()) {
                return current;
            }
            current = current.getParent();
        }
        return node;
    }

    public static Rect bounds(AccessibilityNodeInfo node) {
        Rect rect = new Rect();
        node.getBoundsInScreen(rect);
        return rect;
    }

    public static String packageNameOf(AccessibilityNodeInfo root) {
        CharSequence packageName = root == null ? null : root.getPackageName();
        return packageName == null ? "" : packageName.toString();
    }

    private interface Matcher {
        boolean matches(AccessibilityNodeInfo node);
    }

    private static void collect(AccessibilityNodeInfo node, Matcher matcher, List<AccessibilityNodeInfo> result) {
        if (node == null) {
            return;
        }
        if (matcher.matches(node)) {
            result.add(node);
        }
        for (int i = 0; i < node.getChildCount(); i++) {
            collect(node.getChild(i), matcher, result);
        }
    }

    private static String textOf(AccessibilityNodeInfo node) {
        CharSequence text = node.getText();
        CharSequence description = node.getContentDescription();
        if (text != null && text.length() > 0) {
            return text.toString();
        }
        return description == null ? "" : description.toString();
    }
}
