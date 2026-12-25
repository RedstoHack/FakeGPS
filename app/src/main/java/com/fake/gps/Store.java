package com.fake.gps;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONException;
import org.json.JSONObject;

/** Настройки, избранное и история хранятся как JSON-строки. */
final class Store {
    private Store() {
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("fakegps", Context.MODE_PRIVATE);
    }

    static String get(Context c, String key) {
        return prefs(c).getString(key, "");
    }

    static void set(Context c, String key, String value) {
        prefs(c).edit().putString(key, value).apply();
    }

    static JSONObject json(Context c, String key) {
        try {
            return new JSONObject(get(c, key));
        } catch (JSONException e) {
            return new JSONObject();
        }
    }
}
