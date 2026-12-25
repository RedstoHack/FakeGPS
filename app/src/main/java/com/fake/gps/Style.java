package com.fake.gps;

import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;

import org.json.JSONException;
import org.json.JSONObject;

/** Оформление: фирменное или Material (цвета обоев на Android 12+) и значок под него. */
final class Style {
    private Style() {
    }

    static boolean isMaterial(Context c) {
        return Store.json(c, "settings").optBoolean("material", false);
    }

    static int accent(Context c) {
        return isMaterial(c) ? c.getResources().getColor(R.color.material_accent) : 0xFFC9524A;
    }

    /** Системные тона Material You; пустой объект, если система их не даёт. */
    static String palette(Context c) {
        String[] names = {"accent1_100", "accent1_200", "accent1_600", "accent1_700", "accent1_800", "accent1_900",
                "neutral1_10", "neutral1_50", "neutral1_100", "neutral1_800", "neutral1_900",
                "neutral2_200", "neutral2_700"};
        JSONObject o = new JSONObject();
        try {
            for (String name : names) {
                int id = c.getResources().getIdentifier("system_" + name, "color", "android");
                if (id != 0) o.put(name, String.format("#%06X", c.getResources().getColor(id) & 0xFFFFFF));
            }
        } catch (JSONException ignored) {
            // строки всегда корректны
        }
        return o.toString();
    }

    /** Переключает значок на рабочем столе. Вызывать, когда приложение уходит с экрана. */
    static void applyIcon(Context c) {
        boolean material = isMaterial(c);
        PackageManager pm = c.getPackageManager();
        ComponentName wanted = new ComponentName(c, c.getPackageName() + (material ? ".IconMaterial" : ".IconClassic"));
        ComponentName other = new ComponentName(c, c.getPackageName() + (material ? ".IconClassic" : ".IconMaterial"));
        int state = pm.getComponentEnabledSetting(wanted);
        boolean enabled = state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                || (state == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT && !material);
        if (enabled) return;
        // сначала включаем новый, чтобы приложение не пропало из лаунчера
        pm.setComponentEnabledSetting(wanted,
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP);
        pm.setComponentEnabledSetting(other,
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP);
    }
}
