package com.fake.gps;

/** Движение по маршруту. Чистая Java без зависимостей от Android. */
public final class Route {
    public static final int ONCE = 0, LOOP = 1, PINGPONG = 2;
    private static final double R = 6371008.8;

    private final double[][] points;
    private final int mode;
    private int from = 0;
    private int step = 1;
    private double done = 0;
    private boolean finished;
    public double lat, lng, bearing;

    public Route(double[][] points, int mode) {
        this.points = points;
        this.mode = mode;
        lat = points[0][0];
        lng = points[0][1];
        finished = points.length < 2;
        if (!finished) bearing = bearing(points[0], points[1]);
    }

    public boolean isFinished() {
        return finished;
    }

    /** Положение на маршруте: {номер точки, направление, пройдено метров от неё}. */
    public double[] progress() {
        return new double[]{from, step, done};
    }

    /** Продолжает маршрут с сохранённого положения; некорректные значения игнорируются. */
    public void restore(double[] p) {
        int index = (int) p[0];
        int direction = p[1] < 0 ? -1 : 1;
        if (points.length < 2 || index < 0 || index >= points.length || !(p[2] >= 0 && p[2] < 4.1e7)) return;
        if (mode == PINGPONG && (index + direction < 0 || index + direction >= points.length)) return;
        from = index;
        step = mode == PINGPONG ? direction : 1;
        done = 0;
        lat = points[from][0];
        lng = points[from][1];
        finished = mode == ONCE && from == points.length - 1;
        if (!finished) {
            bearing = bearing(points[from], points[next(from)]);
            advance(p[2]);
        }
    }

    public void advance(double meters) {
        int guard = 0;
        while (!finished && meters > 0) {
            int to = next(from);
            double[] a = points[from], b = points[to];
            double len = distance(a[0], a[1], b[0], b[1]);
            if (done + meters < len) {
                done += meters;
                double f = done / len;
                lat = a[0] + (b[0] - a[0]) * f;
                lng = wrapLng(a[1] + wrapLng(b[1] - a[1]) * f);
                bearing = bearing(a, b);
                return;
            }
            meters -= len - done;
            done = 0;
            from = to;
            lat = b[0];
            lng = b[1];
            if (mode == ONCE && from == points.length - 1) finished = true;
            if (mode == PINGPONG) {
                if (from == points.length - 1) step = -1;
                else if (from == 0) step = 1;
            }
            // все точки совпадают — не зацикливаемся
            if (++guard > points.length * 4) return;
        }
    }

    private int next(int i) {
        if (mode == PINGPONG) return i + step;
        return (i + 1) % points.length;
    }

    public static double wrapLng(double v) {
        while (v > 180) v -= 360;
        while (v < -180) v += 360;
        return v;
    }

    public static double distance(double lat1, double lng1, double lat2, double lng2) {
        double p1 = Math.toRadians(lat1), p2 = Math.toRadians(lat2);
        double dp = p2 - p1, dl = Math.toRadians(lng2 - lng1);
        double h = Math.sin(dp / 2) * Math.sin(dp / 2)
                + Math.cos(p1) * Math.cos(p2) * Math.sin(dl / 2) * Math.sin(dl / 2);
        return 2 * R * Math.asin(Math.min(1, Math.sqrt(h)));
    }

    private static double bearing(double[] a, double[] b) {
        double p1 = Math.toRadians(a[0]), p2 = Math.toRadians(b[0]);
        double dl = Math.toRadians(b[1] - a[1]);
        double y = Math.sin(dl) * Math.cos(p2);
        double x = Math.cos(p1) * Math.sin(p2) - Math.sin(p1) * Math.cos(p2) * Math.cos(dl);
        return (Math.toDegrees(Math.atan2(y, x)) + 360) % 360;
    }

    /** Сдвиг точки на расстояние (м) по азимуту; результат {lat, lng}. */
    public static double[] offset(double lat, double lng, double meters, double bearingDeg) {
        double d = meters / R, t = Math.toRadians(bearingDeg);
        double p1 = Math.toRadians(lat), l1 = Math.toRadians(lng);
        double p2 = Math.asin(Math.sin(p1) * Math.cos(d) + Math.cos(p1) * Math.sin(d) * Math.cos(t));
        double l2 = l1 + Math.atan2(Math.sin(t) * Math.sin(d) * Math.cos(p1),
                Math.cos(d) - Math.sin(p1) * Math.sin(p2));
        return new double[]{Math.toDegrees(p2), wrapLng(Math.toDegrees(l2))};
    }
}
