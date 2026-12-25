package com.fake.gps;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;

/** Плавающий джойстик поверх других приложений. Верхняя «ручка» перемещает окно. */
final class Joystick extends View {
    private final WindowManager windows;
    private final WindowManager.LayoutParams params;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float density;
    private final int size;
    private final int handle;
    private float dx, dy;
    private boolean dragging;
    private float startX, startY;
    private int startWinX, startWinY;

    Joystick(Context c) {
        super(c);
        windows = (WindowManager) c.getSystemService(Context.WINDOW_SERVICE);
        density = c.getResources().getDisplayMetrics().density;
        size = Math.round(150 * density);
        handle = Math.round(30 * density);
        params = new WindowManager.LayoutParams(size, size + handle, Compat.overlayType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.TOP | Gravity.LEFT;
        params.x = Math.round(16 * density);
        params.y = Math.round(300 * density);
    }

    boolean show() {
        if (!Settings.canDrawOverlays(getContext())) return false;
        windows.addView(this, params);
        return true;
    }

    void hide() {
        dx = dy = 0;
        windows.removeView(this);
    }

    /** Отклонение ручки от 0 до 1. */
    double strength() {
        double s = Math.hypot(dx, dy);
        return s < 0.12 ? 0 : Math.min(1, s);
    }

    /** Азимут: 0 — север, по часовой стрелке. */
    double bearing() {
        return (Math.toDegrees(Math.atan2(dx, -dy)) + 360) % 360;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float r = size / 2f;
        float cy = handle + r;
        paint.setColor(0xCC8E9297);
        canvas.drawRoundRect(r - 30 * density, 8 * density, r + 30 * density, 20 * density,
                6 * density, 6 * density, paint);
        paint.setColor(0x88303236);
        canvas.drawCircle(r, cy, r, paint);
        paint.setColor(0xFFFFFFFF);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(14 * density);
        canvas.drawText("N", r, handle + 18 * density, paint);
        paint.setColor(Style.accent(getContext()));
        float travel = r * 0.62f;
        canvas.drawCircle(r + dx * travel, cy + dy * travel, r * 0.33f, paint);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                dragging = e.getY() < handle;
                startX = e.getRawX();
                startY = e.getRawY();
                startWinX = params.x;
                startWinY = params.y;
                if (!dragging) move(e);
                return true;
            case MotionEvent.ACTION_MOVE:
                if (dragging) {
                    params.x = startWinX + Math.round(e.getRawX() - startX);
                    params.y = startWinY + Math.round(e.getRawY() - startY);
                    windows.updateViewLayout(this, params);
                } else {
                    move(e);
                }
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                dx = dy = 0;
                invalidate();
                return true;
            default:
                return false;
        }
    }

    private void move(MotionEvent e) {
        float r = size / 2f;
        float travel = r * 0.62f;
        float x = (e.getX() - r) / travel;
        float y = (e.getY() - handle - r) / travel;
        float len = (float) Math.hypot(x, y);
        if (len > 1) {
            x /= len;
            y /= len;
        }
        dx = x;
        dy = y;
        invalidate();
    }
}
