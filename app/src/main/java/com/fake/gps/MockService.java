package com.fake.gps;

import android.app.Notification;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.Random;

public class MockService extends Service {
    static final String START = "com.fake.gps.START";
    static final String STOP = "com.fake.gps.STOP";
    static final String PAUSE = "com.fake.gps.PAUSE";
    static final String SPEED = "com.fake.gps.SPEED";
    static final String RELOAD = "com.fake.gps.RELOAD";
    static final String JOYSTICK = "com.fake.gps.JOYSTICK";

    static final String IDLE = "{\"running\":false}";
    /** Последнее состояние для интерфейса. */
    static volatile String state = IDLE;
    static volatile boolean running;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Random random = new Random();
    private Mocker mocker;
    private Joystick joystick;
    private PowerManager.WakeLock wakeLock;

    private Route route;
    private double lat, lng, bearing, speed;
    private boolean paused;
    private JSONObject session;
    private long lastTick;
    private long lastSave;

    private double altitude = 65;
    private double accuracy = 3;
    private double jitter = 0;
    private int interval = 1000;
    private double joystickSpeed = 2;

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            if (!running) return;
            tick();
            if (running) handler.postDelayed(this, interval);
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        mocker = new Mocker(this);
        PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "FakeGPS:mock");
        wakeLock.setReferenceCounted(false);
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        // null приходит, когда система перезапускает убитый сервис
        String action = intent == null ? START : intent.getAction();
        if (START.equals(action)) {
            if (!foreground(Lang.text(this, R.string.starting))) return START_NOT_STICKY;
            String json = intent == null ? null : intent.getStringExtra("session");
            start(json != null ? json : Store.get(this, "session"));
        } else if (STOP.equals(action)) {
            // только явная остановка отменяет восстановление после перезапуска
            Store.set(this, "active", "");
            if (running) shutdown();
            else stopSelf();
        } else if (!running) {
            stopSelf();
        } else if (PAUSE.equals(action)) {
            paused = !paused;
            saveSession();
            publish();
            notifyState();
        } else if (SPEED.equals(action)) {
            double value = intent.getDoubleExtra("speed", speed);
            if (value > 0 && value < 1000) speed = value;
            saveSession();
        } else if (RELOAD.equals(action)) {
            loadSettings();
            if (joystick != null) joystick.invalidate();
            notifyState();
        } else if (JOYSTICK.equals(action)) {
            toggleJoystick();
        }
        return running ? START_STICKY : START_NOT_STICKY;
    }

    private void start(String json) {
        try {
            session = new JSONObject(json);
            JSONArray pts = session.getJSONArray("points");
            if (pts.length() == 0 || pts.length() > 1000) throw new JSONException("points");
            double[][] points = new double[pts.length()][];
            for (int i = 0; i < points.length; i++) {
                JSONArray p = pts.getJSONArray(i);
                points[i] = new double[]{p.getDouble(0), p.getDouble(1)};
                if (!(Math.abs(points[i][0]) <= 90 && Math.abs(points[i][1]) <= 180)) {
                    throw new JSONException("range");
                }
            }
            route = points.length > 1 ? new Route(points, session.optInt("mode", Route.ONCE)) : null;
            lat = points[0][0];
            lng = points[0][1];
            bearing = route != null ? route.bearing : 0;
            speed = session.optDouble("speed", 1.4);
            paused = false;
            JSONArray progress = session.optJSONArray("progress");
            if (route != null && progress != null && progress.length() == 3) {
                route.restore(new double[]{progress.getDouble(0), progress.getDouble(1), progress.getDouble(2)});
                lat = route.lat;
                lng = route.lng;
                bearing = route.bearing;
                paused = session.optBoolean("paused", false);
            }
            loadSettings();
            if (!running) mocker.start();
            running = true;
            Store.set(this, "active", "1");
            saveSession();
            wakeLock.acquire();
            lastTick = SystemClock.elapsedRealtime();
            handler.removeCallbacks(ticker);
            handler.post(ticker);
            notifyState();
        } catch (SecurityException e) {
            fail(R.string.err_select_mock);
        } catch (JSONException | IllegalStateException e) {
            fail(R.string.err_start);
        }
    }

    private void loadSettings() {
        JSONObject s = Store.json(this, "settings");
        altitude = s.optDouble("altitude", 65);
        accuracy = Math.max(1, s.optDouble("accuracy", 3));
        jitter = Math.max(0, s.optDouble("jitter", 0));
        interval = Math.max(100, Math.min(10000, s.optInt("interval", 1000)));
        joystickSpeed = Math.max(0.1, s.optDouble("joystickSpeed", 7.2) / 3.6);
    }

    private void tick() {
        long now = SystemClock.elapsedRealtime();
        double dt = (now - lastTick) / 1000.0;
        lastTick = now;
        double currentSpeed = 0;

        if (joystick != null && joystick.strength() > 0) {
            currentSpeed = joystickSpeed * joystick.strength();
            bearing = joystick.bearing();
            double[] p = Route.offset(lat, lng, currentSpeed * dt, bearing);
            lat = Math.max(-89.9999, Math.min(89.9999, p[0]));
            lng = p[1];
            if (route != null) {
                route = null;
                saveSession();
                notifyState();
            }
        } else if (route != null && !paused && !route.isFinished()) {
            route.advance(speed * dt);
            lat = route.lat;
            lng = route.lng;
            bearing = route.bearing;
            currentSpeed = route.isFinished() ? 0 : speed;
        }

        double outLat = lat, outLng = lng;
        if (jitter > 0) {
            double[] p = Route.offset(lat, lng, random.nextDouble() * jitter, random.nextDouble() * 360);
            outLat = p[0];
            outLng = p[1];
        }
        try {
            mocker.push(outLat, outLng, altitude, (float) accuracy, (float) currentSpeed, (float) bearing);
        } catch (SecurityException | IllegalArgumentException e) {
            fail(R.string.err_revoked);
            return;
        }
        publish();
        autosave(now);
    }

    /** Сохраняет позицию не чаще раза в 5 секунд: пригодится после перезапуска системой. */
    private void autosave(long now) {
        if (now - lastSave < 3000) return;
        lastSave = now;
        saveSession();
    }

    private void publish() {
        try {
            JSONObject o = new JSONObject();
            o.put("running", true);
            o.put("lat", lat);
            o.put("lng", lng);
            o.put("bearing", bearing);
            o.put("speed", speed);
            o.put("paused", paused);
            o.put("route", route != null);
            o.put("finished", route != null && route.isFinished());
            o.put("joystick", joystick != null);
            state = o.toString();
        } catch (JSONException ignored) {
            // NaN в координатах не возникает
        }
    }

    /** Сохраняет сессию для перезапуска сервиса и автозапуска. */
    private void saveSession() {
        if (session == null) return;
        try {
            session.put("speed", speed);
            session.put("paused", paused);
            if (route == null || route.isFinished()) {
                session.put("points", new JSONArray().put(new JSONArray().put(lat).put(lng)));
                session.remove("progress");
            } else {
                double[] p = route.progress();
                session.put("progress", new JSONArray().put(p[0]).put(p[1]).put(p[2]));
            }
            Store.set(this, "session", session.toString());
        } catch (JSONException ignored) {
            // значения всегда конечные
        }
    }

    private void toggleJoystick() {
        if (joystick == null) {
            try {
                Joystick j = new Joystick(this);
                if (j.show()) joystick = j;
            } catch (RuntimeException e) {
                // некоторые прошивки запрещают окна поверх приложений
                Toast.makeText(this, Lang.text(this, R.string.err_joystick), Toast.LENGTH_LONG).show();
            }
        } else {
            joystick.hide();
            joystick = null;
            saveSession();
        }
        publish();
    }

    private PendingIntent action(String action) {
        return PendingIntent.getService(this, action.hashCode(),
                new Intent(this, MockService.class).setAction(action),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private Notification buildNotification(String text) {
        PendingIntent open = PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = Compat.notification(this)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(Lang.text(this, R.string.running_title))
                .setContentText(text)
                .setContentIntent(open)
                .setOngoing(true)
                .addAction(0, Lang.text(this, R.string.action_stop), action(STOP));
        if (route != null) {
            b.addAction(0, Lang.text(this, paused ? R.string.action_resume : R.string.action_pause), action(PAUSE));
        }
        return b.build();
    }

    private void notifyState() {
        String text = route != null
                ? Lang.text(this, paused ? R.string.route_paused : R.string.route_moving)
                : String.format(java.util.Locale.US, "%.5f, %.5f", lat, lng);
        foreground(text);
    }

    /** false, если система не разрешила работу в фоне. */
    private boolean foreground(String text) {
        try {
            startForeground(1, buildNotification(text));
            return true;
        } catch (RuntimeException e) {
            Toast.makeText(this, Lang.text(this, R.string.err_start), Toast.LENGTH_LONG).show();
            shutdown();
            return false;
        }
    }

    private void fail(int message) {
        Store.set(this, "active", "");
        Toast.makeText(this, Lang.text(this, message), Toast.LENGTH_LONG).show();
        shutdown();
    }

    private void shutdown() {
        if (running) saveSession();
        running = false;
        state = IDLE;
        handler.removeCallbacks(ticker);
        if (joystick != null) {
            joystick.hide();
            joystick = null;
        }
        mocker.stop();
        if (wakeLock.isHeld()) wakeLock.release();
        stopForeground(true);
        stopSelf();
    }

    @Override
    public void onDestroy() {
        if (running) shutdown();
        super.onDestroy();
    }
}
