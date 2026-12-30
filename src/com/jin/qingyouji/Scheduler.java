package com.jin.qingyouji;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Calendar;
import java.util.List;

/**
 * AlarmManager scheduling + notifications + completion logic.
 * Reminder kinds: main / advance / snooze for plans; timer / timer_snooze for short timers.
 */
public final class Scheduler {
    private Scheduler() {}

    public static final String CHANNEL_ID = "qingyouji_reminders";
    public static final String EXTRA_TYPE = "type";      // plan | timer
    public static final String EXTRA_ID = "id";
    public static final String EXTRA_KIND = "kind";      // main/advance/snooze/timer/timer_snooze
    public static final String ACTION_FIRE = "com.jin.qingyouji.FIRE";
    public static final String ACTION_COMPLETE = "com.jin.qingyouji.COMPLETE";
    public static final String ACTION_SNOOZE = "com.jin.qingyouji.SNOOZE";
    public static final String ACTION_SKIP = "com.jin.qingyouji.SKIP";

    private static int requestCode(String type, String id, String kind) {
        return (type + "|" + id + "|" + kind).hashCode() & 0x3fffffff;
    }

    private static int notifId(String type, String id) {
        return (type + "|" + id).hashCode() & 0x3fffffff;
    }

    /** Channel id varies with sound/vibrate settings (channels are immutable once created). */
    public static String channelId(Context ctx) {
        JSONObject s = Store.settings(ctx);
        return CHANNEL_ID + "_s" + (Store.soundOn(s) ? 1 : 0)
                + "v" + (Store.vibrateOn(s) ? 1 : 0);
    }

    public static void ensureChannel(Context ctx) {
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        JSONObject s = Store.settings(ctx);
        boolean sound = Store.soundOn(s);
        boolean vibrate = Store.vibrateOn(s);
        String id = channelId(ctx);
        if (nm.getNotificationChannel(id) != null) return;
        NotificationChannel ch = new NotificationChannel(
                id, "规划提醒", NotificationManager.IMPORTANCE_HIGH);
        ch.setDescription("青悠记的规划与快捷提醒");
        ch.enableVibration(vibrate);
        if (vibrate) ch.setVibrationPattern(new long[]{0, 400, 200, 400});
        if (sound) {
            Uri uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
            ch.setSound(uri, new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build());
        } else {
            ch.setSound(null, null);
        }
        ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        nm.createNotificationChannel(ch);
    }

    private static PendingIntent alarmIntent(Context ctx, String type, String id, String kind) {
        Intent i = new Intent(ctx, ReminderReceiver.class);
        i.setAction(ACTION_FIRE);
        i.putExtra(EXTRA_TYPE, type);
        i.putExtra(EXTRA_ID, id);
        i.putExtra(EXTRA_KIND, kind);
        return PendingIntent.getBroadcast(ctx, requestCode(type, id, kind), i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    public static boolean canExact(Context ctx) {
        if (Build.VERSION.SDK_INT < 31) return true;
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        return am != null && am.canScheduleExactAlarms();
    }

    private static void setAlarm(Context ctx, long triggerAt, PendingIntent pi) {
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        long when = Math.max(triggerAt, System.currentTimeMillis() + 1000);
        try {
            if (canExact(ctx)) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, pi);
            } else {
                // Graceful fallback: inexact but still wakes the device.
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, pi);
            }
        } catch (SecurityException e) {
            try {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, pi);
            } catch (Exception ignored) {
            }
        }
    }

    public static void cancelAlarm(Context ctx, String type, String id, String kind) {
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        if (am != null) am.cancel(alarmIntent(ctx, type, id, kind));
    }

    // ---------- plans ----------

    public static void schedulePlan(Context ctx, JSONObject p) {
        String id = p.optString("id");
        cancelAlarm(ctx, "plan", id, "main");
        cancelAlarm(ctx, "plan", id, "advance");
        if (Store.isSkippedState(p)) return;
        long due = p.optLong("due");
        if (due == p.optLong("noFireForDue", -1)) return; // restored occurrence: don't re-popup
        long now = System.currentTimeMillis();
        // v4.9: a hidden/snoozed reminder stays hidden until snoozedUntil.
        // rescheduleAll() runs on every app open; ignoring snoozedUntil made
        // the popup/banner reappear seconds after every open ("default one").
        long snoozedUntil = p.optLong("snoozedUntil", 0);
        if (snoozedUntil > now) {
            setAlarm(ctx, snoozedUntil, alarmIntent(ctx, "plan", id, "snooze"));
            return;
        }
        // Overdue plans: fire shortly so the user sees the popup and can act,
        // but only if overdue by less than a day (avoid popup storms after restore).
        if (due > now) {
            setAlarm(ctx, due, alarmIntent(ctx, "plan", id, "main"));
            int adv = p.optInt("advanceMinutes", 0);
            if (adv > 0) {
                long advAt = due - adv * 60000L;
                if (advAt > now) setAlarm(ctx, advAt, alarmIntent(ctx, "plan", id, "advance"));
            }
        } else if (now - due < 24L * 3600 * 1000
                && due != p.optLong("firedForDue", -1)) {
            // Overdue and never fired (e.g. phone was off): fire once.
            // firedForDue is stamped by ReminderReceiver, so reopening the
            // app does not re-pop the same overdue plan every time.
            setAlarm(ctx, now + 5000, alarmIntent(ctx, "plan", id, "main"));
        }
    }

    public static void cancelPlan(Context ctx, String id) {
        cancelAlarm(ctx, "plan", id, "main");
        cancelAlarm(ctx, "plan", id, "advance");
        cancelAlarm(ctx, "plan", id, "snooze");
        cancelNotification(ctx, "plan", id);
    }

    public static void snoozePlan(Context ctx, String id, int minutes) {
        long at = System.currentTimeMillis() + minutes * 60000L;
        JSONObject root = Store.load(ctx);
        JSONObject p = Store.findPlan(root, id);
        if (p != null) {
            try {
                p.put("snoozedUntil", at);
                p.remove("noFireForDue");
            } catch (Exception ignored) {
            }
            Store.save(ctx, root);
        }
        setAlarm(ctx, at, alarmIntent(ctx, "plan", id, "snooze"));
        cancelNotification(ctx, "plan", id);
        WidgetProvider.updateAll(ctx);
    }

    /** Advance a recurring plan to its next occurrence (or remove one-time). Caller saves. */
    private static void advanceOrRemovePlan(JSONObject root, JSONObject p, long now) {
        long next = Store.nextOccurrence(p, Math.max(now, p.optLong("due")));
        if (next < 0) {
            Store.removeById(Store.plans(root), p.optString("id"));
        } else {
            try {
                p.put("due", next);
                p.remove("state");
                p.remove("snoozedUntil");
                p.remove("noFireForDue");
                org.json.JSONArray subs = p.optJSONArray("subtasks");
                if (subs != null) {
                    for (int i = 0; i < subs.length(); i++) {
                        JSONObject sub = subs.optJSONObject(i);
                        if (sub != null) sub.put("done", false);
                    }
                }
            } catch (Exception ignored) {
            }
        }
    }

    /** Complete current occurrence: history(done) + next occurrence or removal. */
    public static void completePlan(Context ctx, String id) {
        JSONObject root = Store.load(ctx);
        JSONObject p = Store.findPlan(root, id);
        if (p == null) return;
        long now = System.currentTimeMillis();
        Store.addHistory(root, id, p.optString("title"), p.optString("category", "其他"),
                p.optLong("due"), now, Store.ST_DONE, "plan", Store.snapshotOf(p));
        boolean oneTime = Store.nextOccurrence(p, Math.max(now, p.optLong("due"))) < 0;
        advanceOrRemovePlan(root, p, now);
        Store.save(ctx, root);
        cancelNotification(ctx, "plan", id);
        cancelAlarm(ctx, "plan", id, "snooze");
        if (oneTime) {
            cancelAlarm(ctx, "plan", id, "main");
            cancelAlarm(ctx, "plan", id, "advance");
        } else {
            schedulePlan(ctx, p);
        }
        WidgetProvider.updateAll(ctx);
    }

    /**
     * 今天跳过: skip this occurrence only. History records skipped; recurring
     * advances to next occurrence; one-time stays visible with state=skipped.
     */
    public static void skipPlan(Context ctx, String id) {
        JSONObject root = Store.load(ctx);
        JSONObject p = Store.findPlan(root, id);
        if (p == null || Store.isSkippedState(p)) return;
        long now = System.currentTimeMillis();
        Store.addHistory(root, id, p.optString("title"), p.optString("category", "其他"),
                p.optLong("due"), now, Store.ST_SKIPPED, "plan", Store.snapshotOf(p));
        boolean oneTime = Store.nextOccurrence(p, Math.max(now, p.optLong("due"))) < 0;
        if (oneTime) {
            try {
                p.put("state", Store.ST_SKIPPED);
                p.remove("snoozedUntil");
                p.remove("noFireForDue");
            } catch (Exception ignored) {
            }
        } else {
            advanceOrRemovePlan(root, p, now);
        }
        Store.save(ctx, root);
        cancelNotification(ctx, "plan", id);
        cancelAlarm(ctx, "plan", id, "snooze");
        cancelAlarm(ctx, "plan", id, "main");
        cancelAlarm(ctx, "plan", id, "advance");
        if (!oneTime) schedulePlan(ctx, p);
        WidgetProvider.updateAll(ctx);
    }

    // ---------- short timers ----------

    public static void scheduleTimer(Context ctx, JSONObject t) {
        String id = t.optString("id");
        cancelAlarm(ctx, "timer", id, "timer");
        if (Store.isSkippedState(t)) return;
        if (t.optLong("triggerAt") == t.optLong("noFireForDue", -1)) return;
        long at = t.optLong("triggerAt");
        long snoozedUntil = t.optLong("snoozedUntil", 0);
        if (snoozedUntil > System.currentTimeMillis()) {
            setAlarm(ctx, snoozedUntil, alarmIntent(ctx, "timer", id, "timer_snooze"));
            return;
        }
        if (at > System.currentTimeMillis()) {
            setAlarm(ctx, at, alarmIntent(ctx, "timer", id, "timer"));
        } else if (System.currentTimeMillis() - at < 3600_000L
                && at != t.optLong("firedForDue", -1)) {
            setAlarm(ctx, System.currentTimeMillis() + 5000, alarmIntent(ctx, "timer", id, "timer"));
        }
    }

    public static void cancelTimer(Context ctx, String id) {
        cancelAlarm(ctx, "timer", id, "timer");
        cancelAlarm(ctx, "timer", id, "timer_snooze");
        cancelNotification(ctx, "timer", id);
    }

    public static void snoozeTimer(Context ctx, String id, int minutes) {
        long at = System.currentTimeMillis() + minutes * 60000L;
        JSONObject root = Store.load(ctx);
        JSONObject t = Store.findTimer(root, id);
        if (t != null) {
            try {
                t.put("snoozedUntil", at);
                t.remove("noFireForDue");
            } catch (Exception ignored) {
            }
            Store.save(ctx, root);
        }
        setAlarm(ctx, at, alarmIntent(ctx, "timer", id, "timer_snooze"));
        cancelNotification(ctx, "timer", id);
        WidgetProvider.updateAll(ctx);
    }

    /**
     * Next trigger for a repeating interval timer, respecting its daily window
     * [windowStartMin, windowEndMin] (minutes of day). Returns -1 if one-shot.
     */
    public static long nextTimerTrigger(JSONObject t, long fromMillis) {
        int interval = t.optInt("intervalMinutes", 0);
        if (interval <= 0) return -1;
        int startMin = t.optInt("windowStartMin", 9 * 60);
        int endMin = t.optInt("windowEndMin", 18 * 60);
        Calendar c = Store.cal(fromMillis);
        c.add(Calendar.MINUTE, interval);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        int minuteOfDay = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE);
        if (minuteOfDay > endMin) {
            // move to tomorrow at window start
            c.add(Calendar.DAY_OF_YEAR, 1);
            c.set(Calendar.HOUR_OF_DAY, startMin / 60);
            c.set(Calendar.MINUTE, startMin % 60);
        } else if (minuteOfDay < startMin) {
            c.set(Calendar.HOUR_OF_DAY, startMin / 60);
            c.set(Calendar.MINUTE, startMin % 60);
        }
        return c.getTimeInMillis();
    }

    public static void completeTimer(Context ctx, String id) {
        JSONObject root = Store.load(ctx);
        JSONObject t = Store.findTimer(root, id);
        if (t == null) return;
        long now = System.currentTimeMillis();
        Store.addHistory(root, id, t.optString("title"), "快捷提醒",
                t.optLong("triggerAt"), now, Store.ST_DONE, "timer", Store.snapshotOf(t));
        long next = nextTimerTrigger(t, Math.max(now, t.optLong("triggerAt")));
        if (next < 0) {
            Store.removeById(Store.timers(root), id);
            Store.save(ctx, root);
            cancelTimer(ctx, id);
        } else {
            try {
                t.put("triggerAt", next);
                t.remove("state");
                t.remove("snoozedUntil");
                t.remove("noFireForDue");
            } catch (Exception ignored) {
            }
            Store.save(ctx, root);
            cancelNotification(ctx, "timer", id);
            cancelAlarm(ctx, "timer", id, "timer_snooze");
            scheduleTimer(ctx, t);
        }
        WidgetProvider.updateAll(ctx);
    }

    /** 今天跳过 for a short timer: repeating jumps to tomorrow's window; one-shot stays skipped. */
    public static void skipTimer(Context ctx, String id) {
        JSONObject root = Store.load(ctx);
        JSONObject t = Store.findTimer(root, id);
        if (t == null || Store.isSkippedState(t)) return;
        long now = System.currentTimeMillis();
        Store.addHistory(root, id, t.optString("title"), "快捷提醒",
                t.optLong("triggerAt"), now, Store.ST_SKIPPED, "timer", Store.snapshotOf(t));
        if (t.optInt("intervalMinutes", 0) <= 0) {
            try {
                t.put("state", Store.ST_SKIPPED);
                t.remove("snoozedUntil");
                t.remove("noFireForDue");
            } catch (Exception ignored) {
            }
            Store.save(ctx, root);
            cancelTimer(ctx, id);
        } else {
            int startMin = t.optInt("windowStartMin", 9 * 60);
            Calendar c = Store.cal(now);
            c.add(Calendar.DAY_OF_YEAR, 1);
            c.set(Calendar.HOUR_OF_DAY, startMin / 60);
            c.set(Calendar.MINUTE, startMin % 60);
            c.set(Calendar.SECOND, 0);
            c.set(Calendar.MILLISECOND, 0);
            try {
                t.put("triggerAt", c.getTimeInMillis());
                t.remove("state");
                t.remove("snoozedUntil");
                t.remove("noFireForDue");
            } catch (Exception ignored) {
            }
            Store.save(ctx, root);
            cancelNotification(ctx, "timer", id);
            cancelAlarm(ctx, "timer", id, "timer_snooze");
            scheduleTimer(ctx, t);
        }
        WidgetProvider.updateAll(ctx);
    }

    /**
     * Edit an occurrence's status afterwards: done / skipped / pending.
     * Keeps history + plan/timer state consistent without double counting.
     * Pending restores the occurrence (from snapshot if the plan was removed)
     * without immediately re-popping the reminder.
     */
    public static void setHistoryStatus(Context ctx, String historyId, String newStatus) {
        JSONObject root = Store.load(ctx);
        JSONObject h = Store.findHistoryById(root, historyId);
        if (h == null) return;
        String kind = Store.historyKind(h);
        String planId = h.optString("planId");
        long due = h.optLong("due");
        long now = System.currentTimeMillis();
        boolean isTimer = "timer".equals(kind);

        if (Store.ST_PENDING.equals(newStatus)) {
            Store.removeById(Store.history(root), historyId);
            if (isTimer) {
                JSONObject t = Store.findTimer(root, planId);
                if (t == null) {
                    JSONObject snap = h.optJSONObject("snapshot");
                    if (snap != null) {
                        t = Store.snapshotOf(snap);
                        Store.timers(root).put(t);
                    }
                }
                if (t != null) {
                    try {
                        t.put("triggerAt", due);
                        t.remove("state");
                        t.remove("snoozedUntil");
                        t.put("noFireForDue", due);
                    } catch (Exception ignored) {
                    }
                }
                Store.save(ctx, root);
                cancelNotification(ctx, "timer", planId);
                cancelAlarm(ctx, "timer", planId, "timer_snooze");
                if (t != null) scheduleTimer(ctx, t);
            } else {
                JSONObject p = Store.findPlan(root, planId);
                if (p == null) {
                    JSONObject snap = h.optJSONObject("snapshot");
                    if (snap != null) {
                        p = Store.snapshotOf(snap);
                        Store.plans(root).put(p);
                    }
                }
                if (p != null) {
                    try {
                        p.put("due", due);
                        p.remove("state");
                        p.remove("snoozedUntil");
                        p.put("noFireForDue", due);
                    } catch (Exception ignored) {
                    }
                }
                Store.save(ctx, root);
                cancelNotification(ctx, "plan", planId);
                cancelAlarm(ctx, "plan", planId, "snooze");
                if (p != null) schedulePlan(ctx, p);
            }
            WidgetProvider.updateAll(ctx);
            return;
        }

        // done <-> skipped flip
        try {
            h.put("status", newStatus);
            if (Store.ST_DONE.equals(newStatus)) h.put("completedAt", now);
        } catch (Exception ignored) {
        }
        if (isTimer) {
            JSONObject t = Store.findTimer(root, planId);
            if (t != null && t.optLong("triggerAt") == due) {
                // occurrence still current (e.g. skipped one-shot being made done)
                if (Store.ST_DONE.equals(newStatus)) {
                    long next = nextTimerTrigger(t, Math.max(now, due));
                    if (next < 0) {
                        Store.removeById(Store.timers(root), planId);
                        Store.save(ctx, root);
                        cancelTimer(ctx, planId);
                    } else {
                        try {
                            t.put("triggerAt", next);
                            t.remove("state");
                            t.remove("snoozedUntil");
                            t.remove("noFireForDue");
                        } catch (Exception ignored) {
                        }
                        Store.save(ctx, root);
                        cancelNotification(ctx, "timer", planId);
                        scheduleTimer(ctx, t);
                    }
                } else {
                    // pending -> skipped via history (rare): park it
                    try {
                        t.put("state", Store.ST_SKIPPED);
                        t.remove("snoozedUntil");
                    } catch (Exception ignored) {
                    }
                    Store.save(ctx, root);
                    cancelTimer(ctx, planId);
                }
            } else if (t == null && Store.ST_SKIPPED.equals(newStatus)) {
                JSONObject snap = h.optJSONObject("snapshot");
                if (snap != null && snap.optInt("intervalMinutes", 0) <= 0) {
                    JSONObject restored = Store.snapshotOf(snap);
                    try {
                        restored.put("triggerAt", due);
                        restored.put("state", Store.ST_SKIPPED);
                        restored.remove("snoozedUntil");
                        restored.remove("noFireForDue");
                    } catch (Exception ignored) {
                    }
                    Store.timers(root).put(restored);
                }
                Store.save(ctx, root);
                cancelNotification(ctx, "timer", planId);
            } else {
                Store.save(ctx, root);
                cancelNotification(ctx, "timer", planId);
            }
        } else {
            JSONObject p = Store.findPlan(root, planId);
            if (p != null && p.optLong("due") == due) {
                if (Store.ST_DONE.equals(newStatus)) {
                    boolean oneTime = Store.nextOccurrence(p, Math.max(now, due)) < 0;
                    advanceOrRemovePlan(root, p, now);
                    Store.save(ctx, root);
                    cancelNotification(ctx, "plan", planId);
                    cancelAlarm(ctx, "plan", planId, "snooze");
                    if (oneTime) {
                        cancelAlarm(ctx, "plan", planId, "main");
                        cancelAlarm(ctx, "plan", planId, "advance");
                    } else {
                        schedulePlan(ctx, p);
                    }
                } else {
                    boolean oneTime = Store.nextOccurrence(p, Math.max(now, due)) < 0;
                    if (oneTime) {
                        try {
                            p.put("state", Store.ST_SKIPPED);
                            p.remove("snoozedUntil");
                            p.remove("noFireForDue");
                        } catch (Exception ignored) {
                        }
                        Store.save(ctx, root);
                        cancelNotification(ctx, "plan", planId);
                        cancelAlarm(ctx, "plan", planId, "main");
                        cancelAlarm(ctx, "plan", planId, "advance");
                        cancelAlarm(ctx, "plan", planId, "snooze");
                    } else {
                        advanceOrRemovePlan(root, p, now);
                        Store.save(ctx, root);
                        cancelNotification(ctx, "plan", planId);
                        cancelAlarm(ctx, "plan", planId, "snooze");
                        schedulePlan(ctx, p);
                    }
                }
            } else if (p == null && Store.ST_SKIPPED.equals(newStatus)) {
                JSONObject snap = h.optJSONObject("snapshot");
                if (snap != null
                        && Store.nextOccurrence(snap, Math.max(now, due)) < 0) {
                    JSONObject restored = Store.snapshotOf(snap);
                    try {
                        restored.put("due", due);
                        restored.put("state", Store.ST_SKIPPED);
                        restored.remove("snoozedUntil");
                        restored.remove("noFireForDue");
                    } catch (Exception ignored) {
                    }
                    Store.plans(root).put(restored);
                }
                Store.save(ctx, root);
                cancelNotification(ctx, "plan", planId);
            } else {
                Store.save(ctx, root);
                cancelNotification(ctx, "plan", planId);
            }
        }
        WidgetProvider.updateAll(ctx);
    }

    // ---------- test reminder (v1.4): same pipeline, no data pollution ----------
    public static void scheduleTest(Context ctx, int delaySeconds) {
        ensureChannel(ctx);
        setAlarm(ctx, System.currentTimeMillis() + delaySeconds * 1000L,
                alarmIntent(ctx, "test", "test", "test"));
    }
    public static void snoozeTest(Context ctx) {
        setAlarm(ctx, System.currentTimeMillis() + 60_000L,
                alarmIntent(ctx, "test", "test", "test"));
        cancelNotification(ctx, "test", "test");
    }
    public static void cancelTest(Context ctx) {
        cancelAlarm(ctx, "test", "test", "test");
        cancelNotification(ctx, "test", "test");
    }

    public static void rescheduleAll(Context ctx) {
        ensureChannel(ctx);
        JSONObject root = Store.load(ctx);
        List<JSONObject> plans = Store.sortedPlans(root);
        for (JSONObject p : plans) schedulePlan(ctx, p);
        List<JSONObject> timers = Store.sortedTimers(root);
        for (JSONObject t : timers) scheduleTimer(ctx, t);
        WidgetProvider.updateAll(ctx);
    }

    // ---------- notifications ----------

    public static void cancelNotification(Context ctx, String type, String id) {
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) nm.cancel(notifId(type, id));
    }

    public static Intent popupIntent(Context ctx, String type, String id, String kind) {
        Intent i = new Intent(ctx, PopupActivity.class);
        i.putExtra(EXTRA_TYPE, type);
        i.putExtra(EXTRA_ID, id);
        i.putExtra(EXTRA_KIND, kind);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return i;
    }

    /**
     * Post high-importance notification. For main/timer kinds also attach a
     * full-screen intent so the popup appears and must be manually closed.
     */
    public static void showNotification(Context ctx, String type, String id, String kind,
                                        String title, String body) {
        ensureChannel(ctx);
        JSONObject settings = Store.settings(ctx);
        boolean popup = Store.popupOn(settings);
        JSONObject rootForSnooze = Store.load(ctx);
        int snoozeMin = "test".equals(type) ? 1
                : "timer".equals(type)
                ? Store.timerSnooze(Store.findTimer(rootForSnooze, id))
                : Store.planSnooze(Store.findPlan(rootForSnooze, id));
        boolean advance = "advance".equals(kind);
        Intent contentIntent = popup ? popupIntent(ctx, type, id, kind)
                : new Intent(ctx, MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent contentPi = PendingIntent.getActivity(ctx,
                requestCode(type, id, "content"), contentIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification.Builder b = new Notification.Builder(ctx, channelId(ctx))
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(new Notification.BigTextStyle().bigText(body))
                .setContentIntent(contentPi)
                .setAutoCancel(false)
                .setOngoing(!advance)
                .setCategory(Notification.CATEGORY_ALARM)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setPriority(Notification.PRIORITY_MAX);

        if (!advance && popup) {
            b.setFullScreenIntent(contentPi, true);
        }
        if (!advance) {
            Intent complete = new Intent(ctx, ReminderReceiver.class);
            complete.setAction(ACTION_COMPLETE);
            complete.putExtra(EXTRA_TYPE, type);
            complete.putExtra(EXTRA_ID, id);
            PendingIntent completePi = PendingIntent.getBroadcast(ctx,
                    requestCode(type, id, "complete"), complete,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            Intent snooze = new Intent(ctx, ReminderReceiver.class);
            snooze.setAction(ACTION_SNOOZE);
            snooze.putExtra(EXTRA_TYPE, type);
            snooze.putExtra(EXTRA_ID, id);
            PendingIntent snoozePi = PendingIntent.getBroadcast(ctx,
                    requestCode(type, id, "snoozeaction"), snooze,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            Intent skip = new Intent(ctx, ReminderReceiver.class);
            skip.setAction(ACTION_SKIP);
            skip.putExtra(EXTRA_TYPE, type);
            skip.putExtra(EXTRA_ID, id);
            PendingIntent skipPi = PendingIntent.getBroadcast(ctx,
                    requestCode(type, id, "skipaction"), skip,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            JSONObject lblSettings = Store.settings(Store.load(ctx));
            b.addAction(new Notification.Action.Builder(null, Store.labelDo(lblSettings), completePi).build());
            b.addAction(new Notification.Action.Builder(null,
                    Store.labelSnooze(lblSettings) + "·" + snoozeMin + "分钟", snoozePi).build());
            b.addAction(new Notification.Action.Builder(null, Store.labelSkip(lblSettings), skipPi).build());
        }
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) {
            try {
                nm.notify(notifId(type, id), b.build());
            } catch (SecurityException ignored) {
                // POST_NOTIFICATIONS not granted; popup attempt still happens in receiver.
            }
        }
    }
}
