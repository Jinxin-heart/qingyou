package com.jin.qingyouji;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import org.json.JSONObject;

public class ReminderReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context ctx, Intent intent) {
        String action = intent.getAction();
        String type = intent.getStringExtra(Scheduler.EXTRA_TYPE);
        String id = intent.getStringExtra(Scheduler.EXTRA_ID);
        String kind = intent.getStringExtra(Scheduler.EXTRA_KIND);
        if (type == null || id == null) return;

        if (Scheduler.ACTION_COMPLETE.equals(action)
                || Scheduler.ACTION_SNOOZE.equals(action)
                || Scheduler.ACTION_SKIP.equals(action)) {
            JSONObject qRoot = Store.load(ctx);
            Store.removeQueuedReminder(qRoot, type, id);
            Store.save(ctx, qRoot);
        }
        if (Scheduler.ACTION_COMPLETE.equals(action)) {
            if ("test".equals(type)) Scheduler.cancelTest(ctx);
            else if ("timer".equals(type)) Scheduler.completeTimer(ctx, id);
            else Scheduler.completePlan(ctx, id);
            return;
        }
        if (Scheduler.ACTION_SNOOZE.equals(action)) {
            JSONObject r = Store.load(ctx);
            if ("test".equals(type)) {
                Scheduler.snoozeTest(ctx);
            } else if ("timer".equals(type)) {
                Scheduler.snoozeTimer(ctx, id, Store.timerSnooze(Store.findTimer(r, id)));
            } else {
                Scheduler.snoozePlan(ctx, id, Store.planSnooze(Store.findPlan(r, id)));
            }
            return;
        }
        if (Scheduler.ACTION_SKIP.equals(action)) {
            if ("test".equals(type)) Scheduler.cancelTest(ctx);
            else if ("timer".equals(type)) Scheduler.skipTimer(ctx, id);
            else Scheduler.skipPlan(ctx, id);
            return;
        }
        if (!Scheduler.ACTION_FIRE.equals(action)) return;
        if (kind == null) kind = "timer".equals(type) ? "timer" : "main";

        JSONObject root = Store.load(ctx);
        String title;
        String body;
        if ("test".equals(type)) {
            title = "⏰ 测试提醒";
            body = "这是青悠记的测试提醒，看到这一条就说明提醒链路没问题。";
        } else if ("timer".equals(type)) {
            JSONObject t = Store.findTimer(root, id);
            if (t == null || Store.isSkippedState(t)) return;
            if (!"advance".equals(kind)) {
                try { t.put("firedForDue", t.optLong("triggerAt")); } catch (Exception ignored) {}
                Store.save(ctx, root);
            }
            title = "⏰ " + t.optString("title", "快捷提醒");
            body = "时间到了：" + t.optString("title", "快捷提醒")
                    + (t.optInt("intervalMinutes", 0) > 0
                    ? "（每" + t.optInt("intervalMinutes") + "分钟重复）" : "");
        } else {
            JSONObject p = Store.findPlan(root, id);
            if (p == null || Store.isSkippedState(p)) return;
            if (!"advance".equals(kind)) {
                try { p.put("firedForDue", p.optLong("due")); } catch (Exception ignored) {}
                Store.save(ctx, root);
            }
            if ("advance".equals(kind)) {
                title = "提前提醒：" + p.optString("title");
                body = Store.fmtDateTime(p.optLong("due")) + " · "
                        + p.optString("category", "其他") + " · " + Store.repeatLabel(p)
                        + (p.optString("note").isEmpty() ? "" : "\n" + p.optString("note"));
            } else {
                title = "⏰ " + p.optString("title");
                body = Store.fmtDateTime(p.optLong("due")) + " · "
                        + p.optString("category", "其他") + " · " + Store.repeatLabel(p)
                        + (p.optString("note").isEmpty() ? "" : "\n" + p.optString("note"));
            }
        }

        // v5.1: exactly ONE surface per reminder (user: 弹窗和通知
        // 出现一个就行，两个都出现不好取消).
        // - foreground: in-app banner only, no notification;
        // - background + popup on: full-screen popup only — the
        //   notification is just the full-screen-intent launch
        //   mechanism and PopupActivity cancels it the moment the
        //   popup opens; if the popup cannot open, the notification
        //   remains as the single fallback surface;
        // - popup off / advance: notification only.
        if (!"advance".equals(kind) && Store.popupOn(Store.settings(ctx))) {
            JSONObject qRoot = Store.load(ctx);
            Store.enqueueReminder(qRoot, type, id, kind, title, body,
                    System.currentTimeMillis());
            Store.save(ctx, qRoot);
            if (MainActivity.deliverReminderInApp()) {
                Scheduler.cancelNotification(ctx, type, id);
            } else if (PopupActivity.refreshQueueBadge()) {
                Scheduler.cancelNotification(ctx, type, id);
            } else {
                Scheduler.showNotification(ctx, type, id, kind, title, body);
                try {
                    ctx.startActivity(Scheduler.popupIntent(ctx, type, id, kind));
                } catch (Exception ignored) {
                }
            }
        } else {
            Scheduler.showNotification(ctx, type, id, kind, title, body);
        }
        WidgetProvider.updateAll(ctx);
    }
}
