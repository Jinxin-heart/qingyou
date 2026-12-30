package com.jin.qingyouji;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.RemoteViews;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.List;

/**
 * Desktop widget, all common sizes (v4.4).
 * Picker entries: 2x1 / 2x2 / 4x1 / 4x2 / 4x3 / 4x4 (subclasses below),
 * every one resizable both ways. Content adapts to the actual size:
 *   small  (1 row)        next item only
 *   medium (2 rows / 2x2) next + today list (3)
 *   large  (3-4 rows)     next + today list (5) + habits/countdown footer
 * Data is read from the same local Store the app uses.
 */
public class WidgetProvider extends AppWidgetProvider {
    @Override
    public void onUpdate(Context ctx, AppWidgetManager manager, int[] ids) {
        for (int id : ids) updateOne(ctx, manager, id);
    }

    @Override
    public void onAppWidgetOptionsChanged(Context ctx, AppWidgetManager manager,
                                          int widgetId, Bundle newOptions) {
        updateOne(ctx, manager, widgetId);
    }

    public static void updateAll(Context ctx) {
        try {
            AppWidgetManager manager = AppWidgetManager.getInstance(ctx);
            Class<?>[] providers = {
                    WidgetProvider.class, Widget2x1.class, Widget2x2.class,
                    Widget4x1.class, Widget4x2.class, Widget4x3.class,
                    Widget4x4.class};
            for (Class<?> cls : providers) {
                int[] ids = manager.getAppWidgetIds(new ComponentName(ctx, cls));
                for (int id : ids) updateOne(ctx, manager, id);
            }
        } catch (Exception ignored) {
        }
    }

    private static PendingIntent openTab(Context ctx, int tab, int requestCode) {
        Intent open = new Intent(ctx, MainActivity.class);
        open.putExtra("openTab", tab);
        open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return PendingIntent.getActivity(ctx, requestCode, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static void updateOne(Context ctx, AppWidgetManager manager, int widgetId) {
        JSONObject root = Store.load(ctx);
        long now = System.currentTimeMillis();
        long startToday = Store.startOfDay(now);

        // size tier from actual widget options (dp)
        Bundle opts = manager.getAppWidgetOptions(widgetId);
        int minW = opts == null ? 250 : opts.getInt(
                AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250);
        int minH = opts == null ? 110 : opts.getInt(
                AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 110);
        boolean small = minH < 80;                 // 1 row tall
        boolean large = minH >= 170;               // 3-4 rows tall
        boolean narrow = minW < 170;               // 2 columns wide
        int listMax = small ? 0 : large ? 5 : (narrow ? 2 : 3);

        List<JSONObject> today = Store.scheduleEntriesOnDay(root, startToday);
        List<JSONObject> timers = Store.sortedTimers(root);
        int pendingToday = 0;
        int overdue = 0;
        for (JSONObject p : Store.sortedPlans(root))
            if (!Store.isSkippedState(p) && p.optLong("due") < startToday) overdue++;
        JSONObject next = null;
        for (JSONObject e : today) {
            if (!Store.ST_PENDING.equals(e.optString("status"))) continue;
            pendingToday++;
            if (next == null && e.optLong("due") >= now - 3600_000L) next = e;
        }
        if (next == null) {
            for (JSONObject p : Store.sortedPlans(root)) {
                if (Store.isSkippedState(p)) continue;
                if (p.optLong("due") >= now - 3600_000L) {
                    try {
                        next = new JSONObject();
                        next.put("due", p.optLong("due"));
                        next.put("title", p.optString("title"));
                    } catch (Exception ignored) {}
                    break;
                }
            }
        }

        RemoteViews views = new RemoteViews(ctx.getPackageName(), R.layout.widget_layout);
        views.setTextViewText(R.id.widget_date, Store.fmtDate(now));
        if (next != null) {
            views.setTextViewText(R.id.widget_next,
                    Store.fmtTime(next.optLong("due")) + "  " + next.optString("title"));
        } else if (!timers.isEmpty() && !Store.isSkippedState(timers.get(0))) {
            JSONObject t = timers.get(0);
            views.setTextViewText(R.id.widget_next,
                    Store.fmtTime(t.optLong("triggerAt")) + "  " + t.optString("title"));
        } else {
            views.setTextViewText(R.id.widget_next, "暂无规划，点开添加");
        }
        String sub = (pendingToday > 0 ? "今日待办 " + pendingToday + " 条" : "今日已安排完")
                + (overdue > 0 ? " · 还没做 " + overdue : "");
        if (!timers.isEmpty()) sub += " · 快捷提醒 " + timers.size() + " 个";
        views.setTextViewText(R.id.widget_sub, sub);
        views.setViewVisibility(R.id.widget_sub, small ? View.GONE : View.VISIBLE);
        views.setViewVisibility(R.id.widget_header, small ? View.GONE : View.VISIBLE);

        int[] itemIds = {R.id.widget_item1, R.id.widget_item2, R.id.widget_item3,
                R.id.widget_item4, R.id.widget_item5};
        int shown = 0;
        for (int i = 0; i < itemIds.length; i++) {
            if (i < listMax && i < today.size()) {
                JSONObject e = today.get(i);
                String mark = Store.ST_DONE.equals(e.optString("status")) ? "✓ "
                        : Store.ST_SKIPPED.equals(e.optString("status")) ? "– " : "○ ";
                views.setTextViewText(itemIds[i], mark
                        + Store.fmtTime(e.optLong("due")) + "  " + e.optString("title"));
                views.setViewVisibility(itemIds[i], View.VISIBLE);
                shown++;
            } else {
                views.setViewVisibility(itemIds[i], View.GONE);
            }
        }
        if (listMax > 0 && today.isEmpty()) {
            views.setTextViewText(R.id.widget_item1, "今天还没有安排");
            views.setViewVisibility(R.id.widget_item1, View.VISIBLE);
            shown = 1;
        }
        views.setViewVisibility(R.id.widget_divider,
                shown > 0 ? View.VISIBLE : View.GONE);

        // large footer: habits today + nearest countdown
        if (large) {
            JSONArray habits = Store.habits(root);
            int checked = 0;
            for (int i = 0; i < habits.length(); i++) {
                JSONObject h = habits.optJSONObject(i);
                if (h != null && Store.habitCheckedOn(h, now)) checked++;
            }
            StringBuilder foot = new StringBuilder();
            if (habits.length() > 0)
                foot.append("习惯 ").append(checked).append("/")
                        .append(habits.length()).append(" 已打卡");
            JSONObject cd = Store.pinnedCountdown(root);
            if (cd == null && !Store.sortedCountdowns(root).isEmpty())
                cd = Store.sortedCountdowns(root).get(0);
            if (cd != null) {
                long d = Store.countdownDays(cd, now);
                if (foot.length() > 0) foot.append(" · ");
                foot.append(cd.optString("title"))
                        .append(d > 0 ? " 还有 " + d + " 天" : d == 0 ? " 就是今天" : " 已过");
            }
            views.setTextViewText(R.id.widget_footer,
                    foot.length() == 0 ? "点开青悠记" : foot.toString());
            views.setViewVisibility(R.id.widget_footer, View.VISIBLE);
        } else {
            views.setViewVisibility(R.id.widget_footer, View.GONE);
        }

        views.setOnClickPendingIntent(R.id.widget_root, openTab(ctx, 0, widgetId * 10));
        views.setOnClickPendingIntent(R.id.widget_list, openTab(ctx, 4, widgetId * 10 + 1));
        views.setOnClickPendingIntent(R.id.widget_footer, openTab(ctx, 11, widgetId * 10 + 2));
        manager.updateAppWidget(widgetId, views);
    }
}
