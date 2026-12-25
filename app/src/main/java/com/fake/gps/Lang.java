package com.fake.gps;

import android.content.Context;
import android.content.res.Configuration;

import java.util.Locale;

/** Язык приложения: выбранный в настройках, иначе русский для русской системы и английский для остальных. */
final class Lang {
    private Lang() {
    }

    @SuppressWarnings("deprecation")
    static String system(Context c) {
        return "ru".equals(c.getResources().getConfiguration().locale.getLanguage()) ? "ru" : "en";
    }

    static String current(Context c) {
        String chosen = Store.json(c, "settings").optString("lang", "auto");
        return "ru".equals(chosen) || "en".equals(chosen) ? chosen : system(c);
    }

    static String text(Context c, int id) {
        Configuration config = new Configuration(c.getResources().getConfiguration());
        config.setLocale(new Locale(current(c)));
        return c.createConfigurationContext(config).getString(id);
    }
}
