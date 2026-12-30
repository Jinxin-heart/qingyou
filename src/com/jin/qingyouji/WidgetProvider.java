package com.jin.qingyouji;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;

import org.json.JSONObject;

import java.util.List;

public class WidgetProvider extends AppWidgetProvider {
    @Override
    public void onUpdate(Context ctx, AppWidgetManager manager, int[] ids) {
        for (int id : ids) updateOne(ctx, manager, id);
    }

    public static void updateAll(Context ctx) {
        try {
            AppWidgetManager manager = AppWidgetManager.getInstance(ctx);
            int[] ids = manager.getAppWidgetIds(new ComponentName(ctx, WidgetProvider.class));
            for (int id : ids) updateOne(ctx, manager, id);
        } catch (Exception ignored) {
        }
    }

    private static void updateOne(Context ctx, AppWidgetManager manager, int widgetId) {
        JSONObject root = Store.load(ctx);
        List<JSONObject> plans = Store.sortedPlans(root);
        List<JSONObject> timers = Store.sortedTimers(root);
        long now = System.currentTimeMillis();
        long endToday = Store.startOfDay(now) + 24L * 3600 * 1000;

        int todayCount = 0;
        JSONObject next = null;
        for (JSONObject p : plans) {
            if (Store.isSkippedState(p)) continue;
            long due = p.optLong("due");
            if (due < endToday) todayCount++;
            if (next == null && due >= now - 3600_000L) next = p;
        }
        if (next == null) {
            for (JSONObject p : plans) {
                if (!Store.isSkippedState(p)) { next = p; break; }
            }
        }

        RemoteViews views = new RemoteViews(ctx.getPackageName(), R.layout.widget_layout);
        if (next != null) {
            views.setTextViewText(R.id.widget_next,
                    Store.fmtDateTime(next.optLong("due")) + "  " + next.optString("title"));
        } else if (!timers.isEmpty() && !Store.isSkippedState(timers.get(0))) {
            JSONObject t = timers.get(0);
            views.setTextViewText(R.id.widget_next,
                    Store.fmtTime(t.optLong("triggerAt")) + "  " + t.optString("title"));
        } else {
            views.setTextViewText(R.id.widget_next, "暂无规划，点开添加");
        }
        String sub = "今日待办 " + todayCount + " 条";
        if (!timers.isEmpty()) sub += " · 快捷提醒 " + timers.size() + " 个";
        views.setTextViewText(R.id.widget_sub, sub);

        Intent open = new Intent(ctx, MainActivity.class);
        open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(ctx, 0, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        views.setOnClickPendingIntent(R.id.widget_root, pi);
        manager.updateAppWidget(widgetId, views);
    }
}
