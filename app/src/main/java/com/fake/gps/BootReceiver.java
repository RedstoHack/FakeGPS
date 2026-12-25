package com.fake.gps;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (!Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) return;
        if (!Store.json(context, "settings").optBoolean("autostart", false)) return;
        if (Store.get(context, "session").isEmpty() || !Mocker.isAllowed(context)) return;
        Compat.startService(context,
                new Intent(context, MockService.class).setAction(MockService.START));
    }
}
