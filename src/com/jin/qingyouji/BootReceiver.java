package com.jin.qingyouji;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

/** Reschedule alarms after boot / app update / clock or timezone change.
 *  Action whitelist + rate limit: duplicate broadcasts in a short window
 *  (boot + package-replaced often arrive together) reschedule once. */
public class BootReceiver extends BroadcastReceiver {
    private static final long MIN_INTERVAL_MS = 10_000L;

    @Override
    public void onReceive(Context ctx, Intent intent) {
        String action = intent == null ? null : intent.getAction();
        if (!Intent.ACTION_BOOT_COMPLETED.equals(action)
                && !Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)
                && !Intent.ACTION_TIME_CHANGED.equals(action)
                && !Intent.ACTION_TIMEZONE_CHANGED.equals(action)) {
            return;
        }
        long now = System.currentTimeMillis();
        SharedPreferences prefs =
                ctx.getSharedPreferences("boot", Context.MODE_PRIVATE);
        if (now - prefs.getLong("lastRescheduleAt", 0) < MIN_INTERVAL_MS) return;
        prefs.edit().putLong("lastRescheduleAt", now).commit();
        Scheduler.rescheduleAll(ctx);
    }
}
