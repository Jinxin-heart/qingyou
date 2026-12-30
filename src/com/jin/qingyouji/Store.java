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
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.security.MessageDigest;
import java.util.Iterator;

/**
 * Local JSON storage: plans + history + short timers, all in app-private storage.
 * Optional GitHub private-repo sync (off by default) lives in GitHubSync;
 * its token is kept in a separate private file, never in this data file.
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

    /** Read a JSON file; on parse failure isolate the damaged file as
     *  <name>.corrupt-<ts> instead of silently discarding it, so the data
     *  can still be recovered by hand. Returns null when missing/damaged. */
    private static JSONObject readJsonFile(File f) {
        if (!f.exists()) return null;
        try {
            FileInputStream in = new FileInputStream(f);
            byte[] buf = new byte[(int) f.length()];
            int read = 0;
            while (read < buf.length) {
                int n = in.read(buf, read, buf.length - read);
                if (n < 0) break;
                read += n;
            }
            in.close();
            String text = new String(buf, 0, read, StandardCharsets.UTF_8);
            if (text.trim().isEmpty()) throw new JSONException("empty file");
            return new JSONObject(text);
        } catch (Exception e) {
            File corrupt = new File(f.getParentFile(),
                    f.getName() + ".corrupt-" + System.currentTimeMillis());
            if (!f.renameTo(corrupt)) {
                // rename failed: leave the original in place rather than
                // deleting the only copy of the damaged data
            }
            return null;
        }
    }

    /** Atomic write: tmp file in the same directory + fsync + rename over
     *  the target (rename result checked). Returns success. */
    private static boolean writeJsonFile(File f, JSONObject root) {
        File tmp = new File(f.getParentFile(), f.getName() + ".tmp");
        try {
            FileOutputStream out = new FileOutputStream(tmp);
            out.write(root.toString().getBytes(StandardCharsets.UTF_8));
            out.flush();
            out.getFD().sync();
            out.close();
            if (tmp.renameTo(f)) return true;
            // some filesystems refuse to rename over an existing file
            if (f.exists() && f.delete() && tmp.renameTo(f)) return true;
            return false;
        } catch (Exception e) {
            return false;
        }
    }

    public static synchronized JSONObject load(Context ctx) {
        JSONObject root = readJsonFile(file(ctx));
        if (root == null) root = new JSONObject();
        ensure(root);
        return root;
    }

    private static void ensure(JSONObject root) {
        try {
            if (!root.has("plans")) root.put("plans", new JSONArray());
            if (!root.has("history")) root.put("history", new JSONArray());
            if (!root.has("timers")) root.put("timers", new JSONArray());
            if (!root.has("health")) root.put("health", new JSONArray());
            if (!root.has("workouts")) root.put("workouts", new JSONArray());
            if (!root.has("courses")) root.put("courses", new JSONArray());
            if (!root.has("diary")) root.put("diary", new JSONArray());
            if (!root.has("timings")) root.put("timings", new JSONArray());
            if (!root.has("habits")) root.put("habits", new JSONArray());
            if (!root.has("expenses")) root.put("expenses", new JSONArray());
            if (!root.has("countdowns")) root.put("countdowns", new JSONArray());
            if (!root.has("notes")) root.put("notes", new JSONArray());
            if (!root.has("activePomodoro") || !(root.opt("activePomodoro") instanceof JSONObject)) root.put("activePomodoro", new JSONObject());
            if (!root.has("activeTimer") || !(root.opt("activeTimer") instanceof JSONObject)) root.put("activeTimer", new JSONObject());
            if (!root.has("reminderQueue") || !(root.opt("reminderQueue") instanceof JSONArray)) root.put("reminderQueue", new JSONArray());
            if (!root.has("version")) root.put("version", 1);
            if (!root.has("settings") || !(root.opt("settings") instanceof JSONObject)) {
                root.put("settings", new JSONObject());
            }
        } catch (JSONException ignored) {
        }
    }

    public static synchronized boolean save(Context ctx, JSONObject root) {
        ensure(root);
        return writeJsonFile(file(ctx), root);
    }

    // ---------- pre-import snapshot (v4.3) ----------
    private static File preImportFile(Context ctx) {
        return new File(ctx.getFilesDir(), "qingyouji-pre-import.json");
    }

    /** Snapshot current data before an import overwrites it. */
    public static synchronized boolean savePreImportSnapshot(Context ctx) {
        return writeJsonFile(preImportFile(ctx), load(ctx));
    }

    public static synchronized boolean hasPreImportSnapshot(Context ctx) {
        return preImportFile(ctx).exists();
    }

    /** Restore the pre-import snapshot; returns the restored root or null. */
    public static synchronized JSONObject restorePreImportSnapshot(Context ctx) {
        JSONObject root = readJsonFile(preImportFile(ctx));
        if (root == null) return null;
        ensure(root);
        return save(ctx, root) ? root : null;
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
            {0xFF0FB5BA, 0xFF0A8A94, 0xFF2DD4BF},
            {0xFF1D6FD1, 0xFF155AAB, 0xFF3E9BFF},
            {0xFF7C4DBE, 0xFF5E35A0, 0xFF9D6FE0},
            {0xFFD97A16, 0xFFB45F0E, 0xFFF59E2E},
            {0xFFD14D6B, 0xFFAC3753, 0xFFF0718F},
    };

    // ---------- parameters (parameter center; defaults = normal flavor) ----------
    public static int paramInt(JSONObject s, String key, int def, int min, int max) {
        int v = s == null ? def : s.optInt(key, def);
        return Math.max(min, Math.min(max, v));
    }

    /** Greeting display name (v6.3): default jin, user-customizable
     *  in Settings, persisted in settings so backup/sync carry it. */
    public static String displayName(JSONObject s) {
        String v = s == null ? "" : s.optString("displayName", "").trim();
        if (v.isEmpty()) return "jin";
        return v.length() > 12 ? v.substring(0, 12) : v;
    }

    public static String labelDo(JSONObject s) {
        String v = s == null ? "" : s.optString("labelDo", "").trim();
        return v.isEmpty() ? "现在去做" : v;
    }

    public static String labelSnooze(JSONObject s) {
        String v = s == null ? "" : s.optString("labelSnooze", "").trim();
        return v.isEmpty() ? "晚点提醒我" : v;
    }

    public static String labelSkip(JSONObject s) {
        String v = s == null ? "" : s.optString("labelSkip", "").trim();
        return v.isEmpty() ? "今天跳过" : v;
    }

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
    /** Hidden developer mode (v2.3): unlocked by tapping the version
     *  number 7 times in Settings; persisted in settings. */
    public static boolean devUnlocked(JSONObject s) {
        return s != null && s.optBoolean("devUnlocked", false);
    }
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
        // default theme is light (v4.3); system/dark only when chosen
        String t = s == null ? "light" : s.optString("theme", "light");
        return ("system".equals(t) || "dark".equals(t)) ? t : "light";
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

    /** Pending (not skipped) plans with an occurrence on the given day
     *  (all repeat types projected), time-ordered by occurrence. */
    public static List<JSONObject> plansOnDay(JSONObject root, long dayStart) {
        List<JSONObject> out = new ArrayList<>();
        long dayEnd = dayStart + 24L * 3600 * 1000;
        for (JSONObject plan : sortedPlans(root)) {
            if (isSkippedState(plan)) continue;
            if (!occurrencesIn(plan, dayStart, dayEnd).isEmpty()) out.add(plan);
        }
        return out;
    }

    /**
     * Unified schedule entries for one day: pending occurrences (every repeat
     * type, incl. one-time) merged with done/skipped history for that day, so
     * completed items stay visible in the day list. Entry fields: status
     * (pending/done/skipped), due, title, category, repeat, planId, historyId,
     * plus in-memory "plan"/"history" references for UI actions.
     */
    public static List<JSONObject> scheduleEntriesOnDay(JSONObject root, long dayStart) {
        long dayEnd = dayStart + 24L * 3600 * 1000;
        List<JSONObject> out = new ArrayList<>();
        java.util.Set<String> historyKeys = new HashSet<>();
        JSONArray hist = history(root);
        for (int i = 0; i < hist.length(); i++) {
            JSONObject h = hist.optJSONObject(i);
            if (h == null || !"plan".equals(historyKind(h))) continue;
            long due = h.optLong("due");
            long doneAt = h.optLong("completedAt");
            boolean dueThatDay = due >= dayStart && due < dayEnd;
            boolean doneThatDay = doneAt >= dayStart && doneAt < dayEnd;
            if (!dueThatDay && !doneThatDay) continue;
            historyKeys.add(h.optString("planId") + "|" + due);
            try {
                JSONObject e = new JSONObject();
                e.put("status", historyStatus(h));
                e.put("due", due);
                e.put("title", h.optString("title"));
                e.put("category", h.optString("category", "其他"));
                JSONObject snap = h.optJSONObject("snapshot");
                e.put("repeat", snap == null ? R_ONCE : snap.optString("repeat", R_ONCE));
                e.put("planId", h.optString("planId"));
                e.put("historyId", h.optString("id"));
                e.put("completedAt", doneAt);
                e.put("history", h);
                out.add(e);
            } catch (JSONException ignored) {}
        }
        for (JSONObject plan : sortedPlans(root)) {
            if (isSkippedState(plan)) continue;
            for (long occ : occurrencesIn(plan, dayStart, dayEnd)) {
                if (historyKeys.contains(plan.optString("id") + "|" + occ)) continue;
                try {
                    JSONObject e = new JSONObject();
                    e.put("status", ST_PENDING);
                    e.put("due", occ);
                    e.put("title", plan.optString("title"));
                    e.put("category", plan.optString("category", "其他"));
                    e.put("repeat", plan.optString("repeat", R_ONCE));
                    e.put("planId", plan.optString("id"));
                    e.put("plan", plan);
                    out.add(e);
                } catch (JSONException ignored) {}
            }
        }
        sortEntries(out);
        return out;
    }

    private static void sortEntries(List<JSONObject> list) {
        Collections.sort(list, new Comparator<JSONObject>() {
            @Override public int compare(JSONObject x, JSONObject y) {
                long dx = x.optLong("due"), dy = y.optLong("due");
                if (dx != dy) return dx < dy ? -1 : 1;
                boolean xp = ST_PENDING.equals(x.optString("status"));
                boolean yp = ST_PENDING.equals(y.optString("status"));
                if (xp != yp) return xp ? -1 : 1;
                return x.optString("title").compareTo(y.optString("title"));
            }
        });
    }

    /**
     * Today schedule: overdue pending first, then today's entries (pending +
     * done + skipped, completed stay visible), filled up to focusCount with
     * upcoming pending occurrences. A one-time plan created for today always
     * appears here.
     */
    public static List<JSONObject> todayScheduleEntries(JSONObject root, long now,
                                                         int focusCount) {
        long startToday = startOfDay(now);
        List<JSONObject> out = new ArrayList<>();
        for (JSONObject plan : sortedPlans(root)) {
            if (isSkippedState(plan)) continue;
            long due = plan.optLong("due");
            if (due < startToday) {
                try {
                    JSONObject e = new JSONObject();
                    e.put("status", ST_PENDING);
                    e.put("due", due);
                    e.put("title", plan.optString("title"));
                    e.put("category", plan.optString("category", "其他"));
                    e.put("repeat", plan.optString("repeat", R_ONCE));
                    e.put("planId", plan.optString("id"));
                    e.put("plan", plan);
                    e.put("overdue", true);
                    out.add(e);
                } catch (JSONException ignored) {}
            }
        }
        sortEntries(out);
        java.util.Set<String> overdueIds = new HashSet<>();
        for (JSONObject e : out) overdueIds.add(e.optString("planId"));
        for (JSONObject e : scheduleEntriesOnDay(root, startToday)) {
            // daily-repeat overdue plan: one row only, not overdue+today double
            if (ST_PENDING.equals(e.optString("status"))
                    && overdueIds.contains(e.optString("planId"))) continue;
            out.add(e);
        }
        if (out.size() < focusCount) {
            long endToday = startToday + 24L * 3600 * 1000;
            List<JSONObject> upcoming = new ArrayList<>();
            for (JSONObject plan : sortedPlans(root)) {
                if (isSkippedState(plan)) continue;
                long due = plan.optLong("due");
                if (due < endToday) continue;
                try {
                    JSONObject e = new JSONObject();
                    e.put("status", ST_PENDING);
                    e.put("due", due);
                    e.put("title", plan.optString("title"));
                    e.put("category", plan.optString("category", "其他"));
                    e.put("repeat", plan.optString("repeat", R_ONCE));
                    e.put("planId", plan.optString("id"));
                    e.put("plan", plan);
                    e.put("upcoming", true);
                    upcoming.add(e);
                } catch (JSONException ignored) {}
            }
            sortEntries(upcoming);
            for (JSONObject e : upcoming) {
                if (out.size() >= focusCount) break;
                out.add(e);
            }
        }
        return out;
    }

    // ---------- reminder queue (v2.2): close-together reminders queue up ----------
    public static JSONArray reminderQueue(JSONObject root) {
        JSONArray a = root.optJSONArray("reminderQueue");
        if (a == null) {
            a = new JSONArray();
            try { root.put("reminderQueue", a); } catch (JSONException ignored) {}
        }
        return a;
    }

    /** Enqueue a fired reminder (deduped by type+id). Returns queue size. */
    public static int enqueueReminder(JSONObject root, String type, String id,
                                      String kind, String title, String body, long at) {
        JSONArray q = reminderQueue(root);
        for (int i = 0; i < q.length(); i++) {
            JSONObject e = q.optJSONObject(i);
            if (e != null && type.equals(e.optString("type"))
                    && id.equals(e.optString("id"))) return q.length();
        }
        try {
            JSONObject e = new JSONObject();
            e.put("type", type);
            e.put("id", id);
            e.put("kind", kind);
            e.put("title", title);
            e.put("body", body);
            e.put("queuedAt", at);
            q.put(e);
        } catch (JSONException ignored) {}
        return q.length();
    }

    /** v4.9: drop queue entries that should no longer greet the user on
     *  open: plan/timer deleted or skipped, currently snoozed/hidden,
     *  test entries older than 10 min, anything older than 24h.
     *  Returns true when the queue changed (caller saves). */
    public static boolean pruneReminderQueue(JSONObject root, long now) {
        JSONArray q = reminderQueue(root);
        boolean changed = false;
        for (int i = q.length() - 1; i >= 0; i--) {
            JSONObject e = q.optJSONObject(i);
            boolean drop = e == null;
            if (!drop) {
                String type = e.optString("type");
                String id = e.optString("id");
                long queuedAt = e.optLong("queuedAt", 0);
                if (queuedAt > 0 && now - queuedAt > 24L * 3600 * 1000) drop = true;
                else if ("test".equals(type)) {
                    if (queuedAt > 0 && now - queuedAt > 10L * 60 * 1000) drop = true;
                } else if ("timer".equals(type)) {
                    JSONObject t = findTimer(root, id);
                    if (t == null || isSkippedState(t)
                            || t.optLong("snoozedUntil", 0) > now) drop = true;
                } else {
                    JSONObject p = findPlan(root, id);
                    if (p == null || isSkippedState(p)
                            || p.optLong("snoozedUntil", 0) > now) drop = true;
                }
            }
            if (drop) { q.remove(i); changed = true; }
        }
        return changed;
    }

    public static JSONObject peekReminder(JSONObject root) {
        JSONArray q = reminderQueue(root);
        return q.length() == 0 ? null : q.optJSONObject(0);
    }

    /** Remove and return the head of the queue (null when empty). */
    public static JSONObject dequeueReminder(JSONObject root) {
        JSONArray q = reminderQueue(root);
        if (q.length() == 0) return null;
        JSONObject head = q.optJSONObject(0);
        q.remove(0);
        return head;
    }

    public static void removeQueuedReminder(JSONObject root, String type, String id) {
        JSONArray q = reminderQueue(root);
        for (int i = q.length() - 1; i >= 0; i--) {
            JSONObject e = q.optJSONObject(i);
            if (e != null && type.equals(e.optString("type"))
                    && id.equals(e.optString("id"))) q.remove(i);
        }
    }

    // ---------- docked (tucked-away) reminder v5.0 ----------
    // Hiding a reminder tucks it into a corner dock chip instead of
    // making it vanish: the dock state persists in root so it survives
    // leaving/returning, and tapping the chip expands it back.
    public static void setDockedReminder(JSONObject root, String type, String id,
                                         String title, String body, long until) {
        try {
            JSONObject d = new JSONObject();
            d.put("type", type);
            d.put("id", id);
            d.put("title", title == null ? "提醒" : title);
            d.put("body", body == null ? "" : body);
            d.put("until", until);
            root.put("dockedReminder", d);
        } catch (JSONException ignored) {}
    }

    /** Docked reminder still valid at now (not expired, plan/timer alive
     *  and not skipped); null when there is nothing tucked away. */
    public static JSONObject dockedReminder(JSONObject root, long now) {
        JSONObject d = root.optJSONObject("dockedReminder");
        if (d == null) return null;
        if (d.optLong("until", 0) <= now) return null;
        String type = d.optString("type");
        String id = d.optString("id");
        if ("timer".equals(type)) {
            JSONObject t = findTimer(root, id);
            if (t == null || isSkippedState(t)) return null;
        } else if (!"test".equals(type)) {
            JSONObject p = findPlan(root, id);
            if (p == null || isSkippedState(p)) return null;
        }
        return d;
    }

    public static void clearDockedReminder(JSONObject root) {
        root.remove("dockedReminder");
    }

    /**
     * Today focus list: every pending plan due before end of today (incl.
     * overdue), filled up to focusCount with upcoming plans.
     */
    public static List<JSONObject> todayFocusList(JSONObject root, long now, int focusCount) {
        long endToday = startOfDay(now) + 24L * 3600 * 1000;
        List<JSONObject> focus = new ArrayList<>();
        List<JSONObject> upcoming = new ArrayList<>();
        for (JSONObject plan : sortedPlans(root)) {
            if (isSkippedState(plan)) continue;
            if (plan.optLong("due") < endToday) focus.add(plan);
            else upcoming.add(plan);
        }
        for (JSONObject plan : upcoming) {
            if (focus.size() >= focusCount) break;
            focus.add(plan);
        }
        return focus;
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
            if (t == null || t.optBoolean("internal")) continue;
            String title = t.optString("title");
            if (title.startsWith("计时结束：") || title.startsWith("番茄专注结束：")
                    || title.startsWith("番茄休息结束：")) continue;
            list.add(t);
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

    /** Start (00:00) of the week containing dayStart.
     *  weekStartSetting: 1 = Monday first, 7 = Sunday first. */
    public static long weekStartOf(long dayStart, int weekStartSetting) {
        long day = startOfDay(dayStart);
        int offset = weekStartSetting == 7
                ? cal(day).get(Calendar.DAY_OF_WEEK) - 1
                : dowMon1(cal(day)) - 1;
        return day - offset * 24L * 3600 * 1000;
    }

    /**
     * Completion outline for [fromMillis, toMillis), counted by due time:
     * done/skipped from plan history, pending from projected occurrences
     * (history occurrences de-duplicated), overdue = pending already due.
     * Returns {done,total,pending,overdue,skipped,categories:{name:count}}.
     */
    public static JSONObject rangeStats(JSONObject root, long fromMillis,
                                        long toMillis, long now) {
        int done = 0, pending = 0, overdue = 0, skipped = 0, future = 0;
        Map<String, Integer> cats = new LinkedHashMap<>();
        java.util.Set<String> historyKeys = new HashSet<>();
        JSONArray hist = history(root);
        for (int i = 0; i < hist.length(); i++) {
            JSONObject h = hist.optJSONObject(i);
            if (h == null || !"plan".equals(historyKind(h))) continue;
            long due = h.optLong("due");
            if (due < fromMillis || due >= toMillis) continue;
            historyKeys.add(h.optString("planId") + "|" + due);
            if (ST_SKIPPED.equals(historyStatus(h))) skipped++; else done++;
            String cat = h.optString("category", "其他");
            Integer c = cats.get(cat);
            cats.put(cat, c == null ? 1 : c + 1);
        }
        for (JSONObject plan : sortedPlans(root)) {
            if (isSkippedState(plan)) continue;
            for (long occ : occurrencesIn(plan, fromMillis, toMillis)) {
                if (historyKeys.contains(plan.optString("id") + "|" + occ)) continue;
                pending++;
                if (occ < now) overdue++; else future++;
                String cat = plan.optString("category", "其他");
                Integer c = cats.get(cat);
                cats.put(cat, c == null ? 1 : c + 1);
            }
        }
        JSONObject out = new JSONObject();
        try {
            out.put("done", done);
            out.put("pending", pending);
            out.put("overdue", overdue);
            out.put("skipped", skipped);
            out.put("total", done + pending + skipped);
            // completion-rate denominator counts only what is already due;
            // future pending items are reported separately (v4.3)
            out.put("future", future);
            out.put("dueTotal", done + skipped + overdue);
            JSONObject cj = new JSONObject();
            for (Map.Entry<String, Integer> e : cats.entrySet()) {
                cj.put(e.getKey(), e.getValue().intValue());
            }
            out.put("categories", cj);
        } catch (JSONException ignored) {}
        return out;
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
        String cat = h == null ? "" : h.optString("category");
        return "快捷提醒".equals(cat) || "短时提醒".equals(cat) ? "timer" : "plan";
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

    // ---------- workbench (v1.7): health / workouts / courses / diary, local only ----------
    public static JSONArray health(JSONObject root) {
        JSONArray a = root.optJSONArray("health");
        return a == null ? new JSONArray() : a;
    }
    public static JSONArray workouts(JSONObject root) {
        JSONArray a = root.optJSONArray("workouts");
        return a == null ? new JSONArray() : a;
    }
    public static JSONArray courses(JSONObject root) {
        JSONArray a = root.optJSONArray("courses");
        return a == null ? new JSONArray() : a;
    }
    public static JSONArray diary(JSONObject root) {
        JSONArray a = root.optJSONArray("diary");
        return a == null ? new JSONArray() : a;
    }
    public static JSONObject findById(JSONArray a, String id) {
        if (a == null || id == null) return null;
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o != null && id.equals(o.optString("id"))) return o;
        }
        return null;
    }
    public static JSONObject healthForDay(JSONObject root, long millis) {
        long day = startOfDay(millis);
        JSONArray a = health(root);
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o != null && o.optLong("date") == day) return o;
        }
        return null;
    }
    public static JSONObject upsertHealth(JSONObject root, long millis) {
        JSONObject o = healthForDay(root, millis);
        if (o != null) return o;
        o = new JSONObject();
        try {
            o.put("id", newId());
            o.put("date", startOfDay(millis));
            o.put("sleepMin", 0); o.put("steps", 0);
            o.put("water", 0); o.put("weight", 0);
        } catch (JSONException ignored) {}
        JSONArray a = root.optJSONArray("health");
        if (a == null) { a = new JSONArray(); try { root.put("health", a); } catch (JSONException ignored) {} }
        a.put(o);
        return o;
    }
    public static JSONObject diaryForDay(JSONObject root, long millis) {
        long day = startOfDay(millis);
        JSONArray a = diary(root);
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o != null && o.optLong("date") == day) return o;
        }
        return null;
    }
    public static JSONObject upsertDiary(JSONObject root, long millis) {
        JSONObject o = diaryForDay(root, millis);
        if (o != null) return o;
        o = new JSONObject();
        try {
            o.put("id", newId());
            o.put("date", startOfDay(millis));
            o.put("mood", ""); o.put("text", "");
        } catch (JSONException ignored) {}
        JSONArray a = root.optJSONArray("diary");
        if (a == null) { a = new JSONArray(); try { root.put("diary", a); } catch (JSONException ignored) {} }
        a.put(o);
        return o;
    }
    /** Whole days from now's day to target's day (target - now). */
    public static long daysUntil(long targetMillis, long nowMillis) {
        return (startOfDay(targetMillis) - startOfDay(nowMillis)) / (24L * 3600 * 1000);
    }
    /** Countdown days; yearly items roll to next year once passed. */
    public static long countdownDays(JSONObject o, long nowMillis) {
        long d = daysUntil(o.optLong("date"), nowMillis);
        if (d < 0 && o.optBoolean("yearly")) {
            Calendar c = cal(o.optLong("date"));
            while (daysUntil(c.getTimeInMillis(), nowMillis) < 0) {
                c.add(Calendar.YEAR, 1);
            }
            return daysUntil(c.getTimeInMillis(), nowMillis);
        }
        return d;
    }
    public static int coursePercent(JSONObject c) {
        if (c == null) return 0;
        int total = Math.max(1, c.optInt("total"));
        int done = Math.max(0, Math.min(total, c.optInt("done")));
        return Math.round(100f * done / total);
    }
    /** [count, minutes] for workouts in the last 7 days incl. today. */
    public static int[] workoutWeekStats(JSONObject root, long nowMillis) {
        long from = startOfDay(nowMillis) - 6L * 24 * 3600 * 1000;
        int count = 0, minutes = 0;
        JSONArray a = workouts(root);
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o != null && o.optLong("at") >= from) {
                count++; minutes += Math.max(0, o.optInt("minutes"));
            }
        }
        return new int[]{count, minutes};
    }
    public static JSONObject lastWorkout(JSONObject root) {
        JSONObject best = null;
        JSONArray a = workouts(root);
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o != null && (best == null || o.optLong("at") > best.optLong("at"))) best = o;
        }
        return best;
    }

    // ---------- behavior timer (v1.7) ----------
    public static JSONArray timings(JSONObject root) {
        JSONArray a = root.optJSONArray("timings");
        return a == null ? new JSONArray() : a;
    }
    /** Active timer or null. Persisted, so it survives page switches and process death. */
    public static JSONObject activeTimer(JSONObject root) {
        JSONObject a = root.optJSONObject("activeTimer");
        if (a == null || a.optLong("startedAt") <= 0) return null;
        return a;
    }
    public static long timingTotalSeconds(JSONObject root, long fromMillis, long toMillis) {
        long total = 0;
        JSONArray a = timings(root);
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o != null && !"cancelled".equals(o.optString("status"))
                    && o.optLong("endedAt") >= fromMillis
                    && o.optLong("endedAt") < toMillis) {
                total += Math.max(0, o.optLong("seconds"));
            }
        }
        return total;
    }
    /** Title -> total seconds in range, sorted desc. */
    public static Map<String, Integer> timingByTitle(JSONObject root,
                                                     long fromMillis, long toMillis) {
        Map<String, Integer> map = new HashMap<>();
        JSONArray a = timings(root);
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o == null || "cancelled".equals(o.optString("status"))
                    || o.optLong("endedAt") < fromMillis
                    || o.optLong("endedAt") >= toMillis) continue;
            String t = o.optString("title", "专注");
            Integer cur = map.get(t);
            map.put(t, (cur == null ? 0 : cur) + (int) Math.max(0, o.optLong("seconds")));
        }
        List<Map.Entry<String, Integer>> list = new ArrayList<>(map.entrySet());
        Collections.sort(list, new Comparator<Map.Entry<String, Integer>>() {
            @Override public int compare(Map.Entry<String, Integer> x,
                                         Map.Entry<String, Integer> y) {
                return y.getValue().compareTo(x.getValue());
            }
        });
        Map<String, Integer> out = new LinkedHashMap<>();
        for (Map.Entry<String, Integer> e : list) out.put(e.getKey(), e.getValue());
        return out;
    }
    public static final String[] DEFAULT_TIMING_TAGS = {"看书", "健身", "写小说", "学习", "工作"};
    public static List<String> timingTags(JSONObject root) {
        List<String> out = new ArrayList<>();
        JSONArray a = settings(root).optJSONArray("timingTags");
        if (a != null) {
            for (int i = 0; i < a.length(); i++) {
                String t = a.optString(i);
                if (!t.isEmpty() && !out.contains(t)) out.add(t);
            }
        }
        for (String t : DEFAULT_TIMING_TAGS) if (!out.contains(t)) out.add(t);
        return out;
    }
    public static void rememberTimingTag(JSONObject root, String tag) {
        if (tag == null || tag.trim().isEmpty()) return;
        tag = tag.trim();
        try {
            JSONObject s = settings(root);
            if (root.optJSONObject("settings") == null) root.put("settings", s);
            JSONArray old = s.optJSONArray("timingTags");
            JSONArray out = new JSONArray();
            out.put(tag);
            if (old != null) {
                for (int i = 0; i < old.length() && out.length() < 12; i++) {
                    String t = old.optString(i);
                    if (!t.isEmpty() && !t.equals(tag)) out.put(t);
                }
            }
            s.put("timingTags", out);
        } catch (JSONException ignored) {}
    }

    // ---------- v2.0 life-OS modules (habits / money / countdown / notes / pomodoro) ----------
    public static JSONArray habits(JSONObject root) {
        JSONArray a = root.optJSONArray("habits"); return a == null ? new JSONArray() : a;
    }
    public static JSONArray expenses(JSONObject root) {
        JSONArray a = root.optJSONArray("expenses"); return a == null ? new JSONArray() : a;
    }
    public static JSONArray countdowns(JSONObject root) {
        JSONArray a = root.optJSONArray("countdowns"); return a == null ? new JSONArray() : a;
    }
    public static JSONArray notes(JSONObject root) {
        JSONArray a = root.optJSONArray("notes"); return a == null ? new JSONArray() : a;
    }
    public static JSONObject activePomodoro(JSONObject root) {
        JSONObject a = root.optJSONObject("activePomodoro");
        return (a == null || a.optLong("startedAt") <= 0) ? null : a;
    }
    public static boolean habitCheckedOn(JSONObject habit, long millis) {
        long day = startOfDay(millis);
        JSONArray checks = habit == null ? null : habit.optJSONArray("checks");
        if (checks == null) return false;
        for (int i = 0; i < checks.length(); i++)
            if (startOfDay(checks.optLong(i)) == day) return true;
        return false;
    }
    /** Toggle check-in for a day; returns new state. Caller saves. */
    public static boolean toggleHabitCheck(JSONObject habit, long millis) {
        long day = startOfDay(millis);
        JSONArray checks = habit.optJSONArray("checks");
        if (checks == null) { checks = new JSONArray(); try { habit.put("checks", checks); } catch (JSONException ignored) {} }
        for (int i = checks.length() - 1; i >= 0; i--) {
            if (startOfDay(checks.optLong(i)) == day) { checks.remove(i); return false; }
        }
        checks.put(day);
        return true;
    }
    /** Consecutive-day streak ending today (or yesterday if today not yet checked). */
    public static int habitStreak(JSONObject habit, long nowMillis) {
        long day = startOfDay(nowMillis);
        if (!habitCheckedOn(habit, day)) day -= 24L * 3600 * 1000;
        int streak = 0;
        while (habitCheckedOn(habit, day)) { streak++; day -= 24L * 3600 * 1000; }
        return streak;
    }
    public static int habitChecksInRange(JSONObject habit, long fromMillis, long toMillis) {
        JSONArray checks = habit == null ? null : habit.optJSONArray("checks");
        if (checks == null) return 0;
        int n = 0;
        for (int i = 0; i < checks.length(); i++) {
            long d = startOfDay(checks.optLong(i));
            if (d >= startOfDay(fromMillis) && d < toMillis) n++;
        }
        return n;
    }
    /** Completion rate % over last 30 days vs daily/weekly target. */
    public static int habitRate30(JSONObject habit, long nowMillis) {
        int weekly = Math.max(1, Math.min(7, habit.optInt("weeklyTarget", 7)));
        double expected = weekly * 30.0 / 7.0;
        int done = habitChecksInRange(habit, nowMillis - 29L * 24 * 3600 * 1000, nowMillis + 1);
        return (int) Math.min(100, Math.round(100.0 * done / expected));
    }
    public static final String[] EXPENSE_CATEGORIES = {"餐饮", "交通", "购物", "居住", "娱乐", "健康", "学习", "其他"};
    /** [expenseCents, incomeCents] for month containing millis. Amounts stored as cents. */
    public static long[] expenseMonthTotals(JSONObject root, long millis) {
        Calendar c = cal(millis);
        long from = startOfDay(millis) - (c.get(Calendar.DAY_OF_MONTH) - 1) * 24L * 3600 * 1000;
        Calendar n = cal(from); n.add(Calendar.MONTH, 1);
        long to = n.getTimeInMillis();
        long out = 0, in = 0;
        JSONArray a = expenses(root);
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o == null || o.optLong("at") < from || o.optLong("at") >= to) continue;
            if ("income".equals(o.optString("kind"))) in += Math.max(0, o.optLong("cents"));
            else out += Math.max(0, o.optLong("cents"));
        }
        return new long[]{out, in};
    }
    public static Map<String, Long> expenseByCategory(JSONObject root, long millis) {
        Calendar c = cal(millis);
        long from = startOfDay(millis) - (c.get(Calendar.DAY_OF_MONTH) - 1) * 24L * 3600 * 1000;
        Calendar n = cal(from); n.add(Calendar.MONTH, 1);
        long to = n.getTimeInMillis();
        Map<String, Long> map = new HashMap<>();
        JSONArray a = expenses(root);
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o == null || "income".equals(o.optString("kind"))
                    || o.optLong("at") < from || o.optLong("at") >= to) continue;
            String cat = o.optString("category", "其他");
            Long cur = map.get(cat);
            map.put(cat, (cur == null ? 0 : cur) + Math.max(0, o.optLong("cents")));
        }
        List<Map.Entry<String, Long>> list = new ArrayList<>(map.entrySet());
        Collections.sort(list, new Comparator<Map.Entry<String, Long>>() {
            @Override public int compare(Map.Entry<String, Long> x, Map.Entry<String, Long> y) {
                return y.getValue().compareTo(x.getValue());
            }
        });
        Map<String, Long> outMap = new LinkedHashMap<>();
        for (Map.Entry<String, Long> e : list) outMap.put(e.getKey(), e.getValue());
        return outMap;
    }
    public static List<JSONObject> sortedCountdowns(JSONObject root) {
        List<JSONObject> list = new ArrayList<>();
        JSONArray a = countdowns(root);
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o != null) list.add(o);
        }
        Collections.sort(list, new Comparator<JSONObject>() {
            @Override public int compare(JSONObject x, JSONObject y) {
                boolean px = x.optBoolean("pinned"), py = y.optBoolean("pinned");
                if (px != py) return px ? -1 : 1;
                return Long.compare(x.optLong("date"), y.optLong("date"));
            }
        });
        return list;
    }
    public static JSONObject pinnedCountdown(JSONObject root) {
        for (JSONObject o : sortedCountdowns(root))
            if (o.optBoolean("pinned")) return o;
        return null;
    }

    // ---------- behavior timer checkpoints / cancel (v2.2) ----------
    /** Add a checkpoint （记一次） to the active timer. Returns lap seconds
     *  since start (or -1 if invalid). Checkpoints persist in activeTimer. */
    public static long addCheckpoint(JSONObject active, long atMillis) {
        if (active == null || active.optLong("startedAt") <= 0) return -1;
        long started = active.optLong("startedAt");
        if (atMillis < started) return -1;
        try {
            JSONArray cps = active.optJSONArray("checkpoints");
            if (cps == null) {
                cps = new JSONArray();
                active.put("checkpoints", cps);
            }
            long prevAt = cps.length() == 0 ? started
                    : cps.optJSONObject(cps.length() - 1).optLong("at", started);
            JSONObject cp = new JSONObject();
            cp.put("at", atMillis);
            cp.put("elapsedSec", (atMillis - started) / 1000);
            cp.put("lapSec", Math.max(0, (atMillis - prevAt) / 1000));
            cps.put(cp);
            return cp.optLong("elapsedSec");
        } catch (JSONException e) {
            return -1;
        }
    }

    /** Build a finished timing record; status done/cancelled. Cancelled
     *  records are retained in history but excluded from totals. */
    public static JSONObject timingRecord(JSONObject active, String title,
                                          long endedAt, String status) {
        JSONObject rec = new JSONObject();
        try {
            long started = active.optLong("startedAt");
            rec.put("id", newId());
            rec.put("title", title == null || title.trim().isEmpty()
                    ? active.optString("title", "专注") : title.trim());
            rec.put("mode", active.optString("mode", "up"));
            rec.put("startedAt", started);
            rec.put("endedAt", Math.max(started, endedAt));
            rec.put("seconds", Math.max(0, (Math.max(started, endedAt) - started) / 1000));
            rec.put("status", "cancelled".equals(status) ? "cancelled" : "done");
            JSONArray cps = active.optJSONArray("checkpoints");
            rec.put("checkpoints", cps == null ? new JSONArray()
                    : new JSONArray(cps.toString()));
        } catch (JSONException ignored) {}
        return rec;
    }

    // ---------- GitHub sync pure logic (v2.2) ----------
    public static final int SYNC_UP_TO_DATE = 0;
    public static final int SYNC_UPLOAD = 1;
    public static final int SYNC_DOWNLOAD = 2;
    public static final int SYNC_CONFLICT = 3;

    /** Canonical JSON with sorted keys, for stable content hashing. */
    public static String canonicalJson(Object v) {
        StringBuilder sb = new StringBuilder();
        canonicalInto(v, sb);
        return sb.toString();
    }

    private static void canonicalInto(Object v, StringBuilder sb) {
        if (v == null || v == JSONObject.NULL) {
            sb.append("null");
        } else if (v instanceof JSONObject) {
            JSONObject o = (JSONObject) v;
            List<String> keys = new ArrayList<>();
            Iterator<String> it = o.keys();
            while (it.hasNext()) keys.add(it.next());
            Collections.sort(keys);
            sb.append('{');
            boolean first = true;
            for (String k : keys) {
                if (!first) sb.append(',');
                first = false;
                sb.append(JSONObject.quote(k)).append(':');
                canonicalInto(o.opt(k), sb);
            }
            sb.append('}');
        } else if (v instanceof JSONArray) {
            JSONArray a = (JSONArray) v;
            sb.append('[');
            for (int i = 0; i < a.length(); i++) {
                if (i > 0) sb.append(',');
                canonicalInto(a.opt(i), sb);
            }
            sb.append(']');
        } else if (v instanceof String) {
            sb.append(JSONObject.quote((String) v));
        } else if (v instanceof Number) {
            double d = ((Number) v).doubleValue();
            if (d == Math.floor(d) && !Double.isInfinite(d)) {
                sb.append(String.valueOf(((Number) v).longValue()));
            } else {
                sb.append(String.valueOf(d));
            }
        } else {
            sb.append(String.valueOf(v));
        }
    }

    public static String contentHash(String text) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(text.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) {
            return String.valueOf(text.hashCode());
        }
    }

    /** Hash of the syncable data (local-only reminder queue excluded). */
    public static String dataHash(JSONObject root) {
        try {
            JSONObject copy = new JSONObject(root.toString());
            copy.remove("reminderQueue");
            copy.remove("dockedReminder");
            return contentHash(canonicalJson(copy));
        } catch (JSONException e) {
            return contentHash(root.toString());
        }
    }

    /**
     * Decide sync direction from hashes. baseLocal/baseRemote are the hashes
     * recorded at the last successful sync (empty on first sync).
     * Both sides changed since base (and differ) => conflict, never overwrite.
     */
    public static int decideSync(String localHash, String remoteHash,
                                 String baseLocal, String baseRemote,
                                 boolean remoteExists, boolean localEmpty) {
        if (!remoteExists) return SYNC_UPLOAD;
        if (localHash != null && localHash.equals(remoteHash)) return SYNC_UP_TO_DATE;
        boolean firstSync = baseLocal == null || baseLocal.isEmpty()
                || baseRemote == null || baseRemote.isEmpty();
        if (firstSync) {
            return localEmpty ? SYNC_DOWNLOAD : SYNC_CONFLICT;
        }
        boolean localChanged = !localHash.equals(baseLocal);
        boolean remoteChanged = !remoteHash.equals(baseRemote);
        if (localChanged && remoteChanged) return SYNC_CONFLICT;
        if (localChanged) return SYNC_UPLOAD;
        if (remoteChanged) return SYNC_DOWNLOAD;
        return SYNC_UP_TO_DATE;
    }

    /** True when the local data has no user content yet (first-sync pull). */
    public static boolean isDataEmpty(JSONObject root) {
        return plans(root).length() == 0 && history(root).length() == 0
                && timers(root).length() == 0 && timings(root).length() == 0
                && habits(root).length() == 0 && expenses(root).length() == 0
                && notes(root).length() == 0 && countdowns(root).length() == 0
                && health(root).length() == 0 && workouts(root).length() == 0
                && courses(root).length() == 0 && diary(root).length() == 0
                && activeTimer(root) == null && activePomodoro(root) == null;
    }

    // ---------- sync backoff / circuit breaker (v4.3, pure logic) ----------
    /** Auto-sync stops after this many consecutive failures until the user
     *  syncs manually (or changes the sync target/token). */
    public static final int SYNC_MAX_AUTO_FAILURES = 5;

    /** Exponential backoff after n consecutive failures: 1,2,4,...60 min. */
    public static long syncBackoffMs(int failCount) {
        if (failCount <= 0) return 0;
        int shift = Math.min(failCount - 1, 6);
        return Math.min(60L * 60 * 1000, 60L * 1000 * (1L << shift));
    }

    /**
     * Whether an automatic sync must be held back: an unresolved conflict
     * blocks auto-sync until the user picks a side; failures back off
     * exponentially and trip the breaker at SYNC_MAX_AUTO_FAILURES.
     * Manual sync is never blocked.
     */
    public static boolean syncAutoBlocked(JSONObject cfg, long now) {
        if (cfg == null) return false;
        if (cfg.optBoolean("conflictPending", false)) return true;
        int fails = cfg.optInt("syncFailCount", 0);
        if (fails >= SYNC_MAX_AUTO_FAILURES) return true;
        long lastFail = cfg.optLong("syncLastFailAt", 0);
        return fails > 0 && lastFail > 0
                && now < lastFail + syncBackoffMs(fails);
    }

    // ---------- sync config (separate private file; token never in data) ----------
    private static File syncFile(Context ctx) {
        return new File(ctx.getFilesDir(), "qingyouji-sync.json");
    }

    public static synchronized JSONObject loadSyncConfig(Context ctx) {
        JSONObject cfg = readJsonFile(syncFile(ctx));
        return cfg == null ? new JSONObject() : cfg;
    }

    public static synchronized boolean saveSyncConfig(Context ctx, JSONObject cfg) {
        return writeJsonFile(syncFile(ctx), cfg);
    }
}
