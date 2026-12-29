package com.jin.qingyouji;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Local JSON storage: plans + history + short timers, all in app-private storage.
 * No account, no network.
 */
public final class Store {
    private Store() {}

    public static final String[] CATEGORIES = {"生活", "工作", "学习", "健康", "写小说", "其他"};
    // repeat types
    public static final String R_ONCE = "once";
    public static final String R_DAILY = "daily";
    public static final String R_EVERYN = "everyn";
    public static final String R_WEEKLY = "weekly";
    public static final String R_MONTHLY = "monthly";

    private static File file(Context ctx) {
        return new File(ctx.getFilesDir(), "qingyouji.json");
    }

    public static synchronized JSONObject load(Context ctx) {
        try {
            File f = file(ctx);
            if (f.exists()) {
                FileInputStream in = new FileInputStream(f);
                byte[] buf = new byte[(int) f.length()];
                int read = 0;
                while (read < buf.length) {
                    int n = in.read(buf, read, buf.length - read);
                    if (n < 0) break;
                    read += n;
                }
                in.close();
                JSONObject root = new JSONObject(new String(buf, 0, read, StandardCharsets.UTF_8));
                ensure(root);
                return root;
            }
        } catch (Exception ignored) {
        }
        JSONObject root = new JSONObject();
        ensure(root);
        return root;
    }

    private static void ensure(JSONObject root) {
        try {
            if (!root.has("plans")) root.put("plans", new JSONArray());
            if (!root.has("history")) root.put("history", new JSONArray());
            if (!root.has("timers")) root.put("timers", new JSONArray());
            if (!root.has("version")) root.put("version", 1);
            if (!root.has("settings") || !(root.opt("settings") instanceof JSONObject)) {
                root.put("settings", new JSONObject());
            }
        } catch (JSONException ignored) {
        }
    }

    public static synchronized void save(Context ctx, JSONObject root) {
        try {
            ensure(root);
            File tmp = new File(ctx.getFilesDir(), "qingyouji.json.tmp");
            FileOutputStream out = new FileOutputStream(tmp);
            out.write(root.toString().getBytes(StandardCharsets.UTF_8));
            out.flush();
            out.close();
            File f = file(ctx);
            if (f.exists()) f.delete();
            tmp.renameTo(f);
        } catch (Exception ignored) {
        }
    }

    public static String newId() {
        return UUID.randomUUID().toString();
    }

    public static JSONArray plans(JSONObject root) {
        JSONArray a = root.optJSONArray("plans");
        return a == null ? new JSONArray() : a;
    }

    public static JSONArray history(JSONObject root) {
        JSONArray a = root.optJSONArray("history");
        return a == null ? new JSONArray() : a;
    }

    public static JSONArray timers(JSONObject root) {
        JSONArray a = root.optJSONArray("timers");
        return a == null ? new JSONArray() : a;
    }

    // ---------- settings (added v1.2, backward compatible) ----------
    // Accent palettes: name, main, deep, bright
    public static final String[] ACCENT_NAMES = {"青色", "海蓝", "紫罗兰", "琥珀橙", "玫瑰红"};
    public static final int[][] ACCENTS = {
            {0xFF0E7C86, 0xFF0A5A63, 0xFF12B5A5},
            {0xFF1D6FD1, 0xFF155AAB, 0xFF3E9BFF},
            {0xFF7C4DBE, 0xFF5E35A0, 0xFF9D6FE0},
            {0xFFD97A16, 0xFFB45F0E, 0xFFF59E2E},
            {0xFFD14D6B, 0xFFAC3753, 0xFFF0718F},
    };

    public static JSONObject settings(JSONObject root) {
        JSONObject s = root.optJSONObject("settings");
        return s == null ? new JSONObject() : s;
    }

    public static JSONObject settings(Context ctx) {
        return settings(load(ctx));
    }

    public static boolean setBool(JSONObject s, String key, boolean def) {
        return s.has(key) ? s.optBoolean(key, def) : def;
    }

    public static boolean soundOn(JSONObject s) { return setBool(s, "sound", true); }
    public static boolean vibrateOn(JSONObject s) { return setBool(s, "vibrate", true); }
    public static boolean popupOn(JSONObject s) { return setBool(s, "popup", true); }
    /** Default snooze interval for NEW tasks (each task can override). */
    public static int snoozeMinutes(JSONObject s) {
        int v = s.optInt("snoozeMinutes", 30);
        return (v == 5 || v == 10 || v == 15 || v == 30 || v == 60) ? v : 30;
    }
    public static int defaultAdvance(JSONObject s) {
        int v = s.optInt("defaultAdvance", 0);
        return (v == 0 || v == 5 || v == 10 || v == 30 || v == 60) ? v : 0;
    }
    /** 1 = Monday first, 7 = Sunday first */
    public static int weekStart(JSONObject s) {
        return s.optInt("weekStart", 1) == 7 ? 7 : 1;
    }
    /** system | light | dark */
    public static String themeMode(JSONObject s) {
        String t = s.optString("theme", "system");
        return ("light".equals(t) || "dark".equals(t)) ? t : "system";
    }
    public static int accentIndex(JSONObject s) {
        int v = s.optInt("accent", 0);
        return (v >= 0 && v < ACCENTS.length) ? v : 0;
    }
    public static boolean isDark(Context ctx, JSONObject s) {
        String t = themeMode(s);
        if ("dark".equals(t)) return true;
        if ("light".equals(t)) return false;
        int mode = ctx.getResources().getConfiguration().uiMode
                & android.content.res.Configuration.UI_MODE_NIGHT_MASK;
        return mode == android.content.res.Configuration.UI_MODE_NIGHT_YES;
    }

    public static JSONObject findPlan(JSONObject root, String id) {
        JSONArray a = plans(root);
        for (int i = 0; i < a.length(); i++) {
            JSONObject p = a.optJSONObject(i);
            if (p != null && id.equals(p.optString("id"))) return p;
        }
        return null;
    }

    public static JSONObject findTimer(JSONObject root, String id) {
        JSONArray a = timers(root);
        for (int i = 0; i < a.length(); i++) {
            JSONObject t = a.optJSONObject(i);
            if (t != null && id.equals(t.optString("id"))) return t;
        }
        return null;
    }

    public static void removeById(JSONArray a, String id) {
        for (int i = a.length() - 1; i >= 0; i--) {
            JSONObject o = a.optJSONObject(i);
            if (o != null && id.equals(o.optString("id"))) a.remove(i);
        }
    }

    public static List<JSONObject> sortedPlans(JSONObject root) {
        List<JSONObject> list = new ArrayList<>();
        JSONArray a = plans(root);
        for (int i = 0; i < a.length(); i++) {
            JSONObject p = a.optJSONObject(i);
            if (p != null) list.add(p);
        }
        Collections.sort(list, new Comparator<JSONObject>() {
            @Override
            public int compare(JSONObject x, JSONObject y) {
                long dx = x.optLong("due"), dy = y.optLong("due");
                if (dx != dy) return dx < dy ? -1 : 1;
                return x.optString("title").compareTo(y.optString("title"));
            }
        });
        return list;
    }

    public static List<JSONObject> sortedTimers(JSONObject root) {
        List<JSONObject> list = new ArrayList<>();
        JSONArray a = timers(root);
        for (int i = 0; i < a.length(); i++) {
            JSONObject t = a.optJSONObject(i);
            if (t != null) list.add(t);
        }
        Collections.sort(list, new Comparator<JSONObject>() {
            @Override
            public int compare(JSONObject x, JSONObject y) {
                long dx = x.optLong("triggerAt"), dy = y.optLong("triggerAt");
                return dx == dy ? 0 : (dx < dy ? -1 : 1);
            }
        });
        return list;
    }

    // ---------- date helpers ----------

    public static Calendar cal(long millis) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(millis);
        return c;
    }

    public static long startOfDay(long millis) {
        Calendar c = cal(millis);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    public static boolean sameDay(long a, long b) {
        return startOfDay(a) == startOfDay(b);
    }

    public static String fmtDateTime(long millis) {
        return new SimpleDateFormat("M月d日 HH:mm", Locale.CHINA).format(new Date(millis));
    }

    public static String fmtDate(long millis) {
        return new SimpleDateFormat("yyyy年M月d日", Locale.CHINA).format(new Date(millis));
    }

    public static String fmtTime(long millis) {
        return new SimpleDateFormat("HH:mm", Locale.CHINA).format(new Date(millis));
    }

    public static String weekdayName(int dowMon1) {
        String[] names = {"周一", "周二", "周三", "周四", "周五", "周六", "周日"};
        if (dowMon1 < 1 || dowMon1 > 7) return "";
        return names[dowMon1 - 1];
    }

    /** Monday=1 .. Sunday=7 */
    public static int dowMon1(Calendar c) {
        int d = c.get(Calendar.DAY_OF_WEEK); // Sun=1..Sat=7
        return d == Calendar.SUNDAY ? 7 : d - 1;
    }

    public static String repeatLabel(JSONObject p) {
        String r = p.optString("repeat", R_ONCE);
        if (R_DAILY.equals(r)) return "每天";
        if (R_EVERYN.equals(r)) return "每" + Math.max(1, p.optInt("intervalDays", 3)) + "天";
        if (R_MONTHLY.equals(r)) return "每月";
        if (R_WEEKLY.equals(r)) {
            JSONArray days = p.optJSONArray("weekdays");
            StringBuilder sb = new StringBuilder("每周");
            if (days != null) {
                for (int i = 0; i < days.length(); i++) {
                    if (i > 0) sb.append("、");
                    sb.append(weekdayName(days.optInt(i)));
                }
            }
            return sb.toString();
        }
        return "仅一次";
    }

    /**
     * Next occurrence strictly after {@code afterMillis}, computed from the plan's
     * current due time. Returns -1 for one-time plans.
     */
    public static long nextOccurrence(JSONObject p, long afterMillis) {
        String r = p.optString("repeat", R_ONCE);
        if (R_ONCE.equals(r)) return -1;
        Calendar c = cal(p.optLong("due"));
        int guard = 0;
        while (c.getTimeInMillis() <= afterMillis && guard++ < 10000) {
            if (R_DAILY.equals(r)) {
                c.add(Calendar.DAY_OF_YEAR, 1);
            } else if (R_EVERYN.equals(r)) {
                c.add(Calendar.DAY_OF_YEAR, Math.max(1, p.optInt("intervalDays", 3)));
            } else if (R_MONTHLY.equals(r)) {
                c.add(Calendar.MONTH, 1);
            } else if (R_WEEKLY.equals(r)) {
                JSONArray days = p.optJSONArray("weekdays");
                if (days == null || days.length() == 0) {
                    c.add(Calendar.DAY_OF_YEAR, 7);
                } else {
                    // step one day at a time until a chosen weekday
                    do {
                        c.add(Calendar.DAY_OF_YEAR, 1);
                    } while (!containsDay(days, dowMon1(c)));
                }
            } else {
                return -1;
            }
        }
        return c.getTimeInMillis();
    }

    private static boolean containsDay(JSONArray days, int d) {
        for (int i = 0; i < days.length(); i++) if (days.optInt(i) == d) return true;
        return false;
    }

    /**
     * Project occurrence times of a plan inside [fromMillis, toMillis).
     * Only forward from the plan's next due time (past occurrences live in history).
     */
    public static List<Long> occurrencesIn(JSONObject p, long fromMillis, long toMillis) {
        List<Long> out = new ArrayList<>();
        long due = p.optLong("due");
        String r = p.optString("repeat", R_ONCE);
        if (R_ONCE.equals(r)) {
            if (due >= fromMillis && due < toMillis) out.add(due);
            return out;
        }
        long cur = due;
        int guard = 0;
        while (cur < toMillis && guard++ < 500) {
            if (cur >= fromMillis) out.add(cur);
            JSONObject tmp = new JSONObject();
            try {
                tmp.put("due", cur);
                tmp.put("repeat", r);
                tmp.put("intervalDays", p.optInt("intervalDays", 3));
                if (p.has("weekdays")) tmp.put("weekdays", p.optJSONArray("weekdays"));
            } catch (JSONException ignored) {
            }
            long next = nextOccurrence(tmp, cur);
            if (next <= cur) break;
            cur = next;
        }
        return out;
    }

    // ---------- completion ----------

    // ---------- status (v1.2): done / skipped, editable afterwards ----------

    public static final String ST_DONE = "done";
    public static final String ST_SKIPPED = "skipped";
    public static final String ST_PENDING = "pending";

    /** Per-task snooze interval minutes (default 30 for old data). */
    public static int planSnooze(JSONObject p) {
        int v = p == null ? 30 : p.optInt("snoozeMinutes", 30);
        return Math.max(1, Math.min(1440, v));
    }

    public static int timerSnooze(JSONObject t) {
        int v = t == null ? 30 : t.optInt("snoozeMinutes", 30);
        return Math.max(1, Math.min(1440, v));
    }

    public static boolean isSkippedState(JSONObject o) {
        return o != null && ST_SKIPPED.equals(o.optString("state"));
    }

    public static String historyStatus(JSONObject h) {
        String st = h == null ? "" : h.optString("status");
        return ST_SKIPPED.equals(st) ? ST_SKIPPED : ST_DONE;
    }

    public static String historyKind(JSONObject h) {
        String k = h == null ? "" : h.optString("kind");
        if ("timer".equals(k) || "plan".equals(k)) return k;
        return h != null && "短时提醒".equals(h.optString("category")) ? "timer" : "plan";
    }

    public static JSONObject findHistoryById(JSONObject root, String historyId) {
        JSONArray a = history(root);
        for (int i = 0; i < a.length(); i++) {
            JSONObject h = a.optJSONObject(i);
            if (h != null && historyId.equals(h.optString("id"))) return h;
        }
        return null;
    }

    public static JSONObject findHistory(JSONObject root, String planId, long due, String kind) {
        JSONArray a = history(root);
        for (int i = a.length() - 1; i >= 0; i--) {
            JSONObject h = a.optJSONObject(i);
            if (h != null && planId.equals(h.optString("planId"))
                    && h.optLong("due") == due && kind.equals(historyKind(h))) return h;
        }
        return null;
    }

    public static JSONObject snapshotOf(JSONObject o) {
        try {
            return o == null ? null : new JSONObject(o.toString());
        } catch (Exception e) {
            return null;
        }
    }

    /** Record a completion into history. Caller saves root. */
    public static void addHistory(JSONObject root, String planId, String title, String category,
                                  long dueMillis, long completedAt) {
        addHistory(root, planId, title, category, dueMillis, completedAt,
                ST_DONE, "plan", null);
    }

    /**
     * Record done/skipped for one occurrence. De-duplicates by (kind, planId, due):
     * re-recording the same occurrence updates the existing entry, never double counts.
     * Caller saves root.
     */
    public static JSONObject addHistory(JSONObject root, String planId, String title,
                                        String category, long dueMillis, long completedAt,
                                        String status, String kind, JSONObject snapshot) {
        try {
            JSONObject h = findHistory(root, planId == null ? "" : planId, dueMillis, kind);
            if (h == null) {
                h = new JSONObject();
                h.put("id", newId());
                history(root).put(h);
            }
            h.put("planId", planId == null ? "" : planId);
            h.put("title", title == null ? "" : title);
            h.put("category", category == null ? "其他" : category);
            h.put("due", dueMillis);
            h.put("completedAt", completedAt);
            h.put("status", ST_SKIPPED.equals(status) ? ST_SKIPPED : ST_DONE);
            h.put("kind", kind);
            if (snapshot != null) h.put("snapshot", snapshot);
            return h;
        } catch (JSONException ignored) {
            return null;
        }
    }
}
