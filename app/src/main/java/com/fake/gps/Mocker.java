package com.fake.gps;

import android.content.Context;
import android.location.Criteria;
import android.location.Location;
import android.location.LocationManager;
import android.os.Build;
import android.os.SystemClock;

import java.util.ArrayList;
import java.util.List;

/** Тестовые провайдеры местоположения Android. */
final class Mocker {
    private final LocationManager manager;
    private final List<String> active = new ArrayList<>();

    Mocker(Context c) {
        manager = (LocationManager) c.getSystemService(Context.LOCATION_SERVICE);
    }

    /** Бросает SecurityException, если приложение не выбрано для фиктивных местоположений. */
    void start() {
        stop();
        add(LocationManager.GPS_PROVIDER);
        add(LocationManager.NETWORK_PROVIDER);
        if (Build.VERSION.SDK_INT >= 31) add("fused");
        if (active.isEmpty()) throw new IllegalStateException("no test provider");
    }

    private void add(String name) {
        try {
            try {
                manager.removeTestProvider(name);
            } catch (IllegalArgumentException ignored) {
                // провайдер ещё не был тестовым
            }
            manager.addTestProvider(name, false, false, false, false, true, true, true,
                    Criteria.POWER_LOW, Criteria.ACCURACY_FINE);
            manager.setTestProviderEnabled(name, true);
            active.add(name);
        } catch (IllegalArgumentException ignored) {
            // провайдера нет на этом устройстве
        }
    }

    void push(double lat, double lng, double altitude, float accuracy, float speed, float bearing) {
        for (String name : active) {
            Location l = new Location(name);
            l.setLatitude(lat);
            l.setLongitude(lng);
            l.setAltitude(altitude);
            l.setAccuracy(accuracy);
            l.setSpeed(speed);
            l.setBearing(bearing);
            l.setTime(System.currentTimeMillis());
            l.setElapsedRealtimeNanos(SystemClock.elapsedRealtimeNanos());
            manager.setTestProviderLocation(name, l);
        }
    }

    void stop() {
        for (String name : active) {
            try {
                manager.removeTestProvider(name);
            } catch (IllegalArgumentException | SecurityException ignored) {
                // уже удалён или доступ отозван
            }
        }
        active.clear();
    }

    /** true, если приложение выбрано в настройках разработчика. Не вызывать во время работы. */
    static boolean isAllowed(Context c) {
        LocationManager m = (LocationManager) c.getSystemService(Context.LOCATION_SERVICE);
        String name = "fakegps_probe";
        try {
            m.addTestProvider(name, false, false, false, false, false, false, false,
                    Criteria.POWER_LOW, Criteria.ACCURACY_FINE);
            m.removeTestProvider(name);
            return true;
        } catch (SecurityException e) {
            return false;
        } catch (IllegalArgumentException e) {
            return true;
        }
    }
}
