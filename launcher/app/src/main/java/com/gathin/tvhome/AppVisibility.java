package com.gathin.tvhome;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Collection;
import java.util.HashSet;
import java.util.Set;

/** User overrides for theme-hidden apps, kept separately from the active theme config. */
final class AppVisibility {
    private static final String PREFS = "app_visibility";
    private static final String HIDDEN = "hidden_packages";
    private static final String SHOWN = "shown_packages";

    private AppVisibility() {}

    static Set<String> effectiveHidden(Context context, Collection<String> themeHidden) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        Set<String> result = new HashSet<>();
        if (themeHidden != null) result.addAll(themeHidden);
        result.addAll(copy(prefs.getStringSet(HIDDEN, null)));
        result.removeAll(copy(prefs.getStringSet(SHOWN, null)));
        return result;
    }

    static boolean hide(Context context, String packageName) {
        if (!validPackage(packageName)) return false;
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        Set<String> hidden = copy(prefs.getStringSet(HIDDEN, null));
        Set<String> shown = copy(prefs.getStringSet(SHOWN, null));
        hidden.add(packageName);
        shown.remove(packageName);
        return prefs.edit().putStringSet(HIDDEN, hidden).putStringSet(SHOWN, shown).commit();
    }

    static boolean show(Context context, String packageName) {
        if (!validPackage(packageName)) return false;
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        Set<String> hidden = copy(prefs.getStringSet(HIDDEN, null));
        Set<String> shown = copy(prefs.getStringSet(SHOWN, null));
        hidden.remove(packageName);
        shown.add(packageName);
        return prefs.edit().putStringSet(HIDDEN, hidden).putStringSet(SHOWN, shown).commit();
    }

    private static boolean validPackage(String value) {
        return value != null && value.matches("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+");
    }

    private static Set<String> copy(Set<String> values) {
        return values == null ? new HashSet<>() : new HashSet<>(values);
    }
}
