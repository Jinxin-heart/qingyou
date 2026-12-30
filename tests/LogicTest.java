import com.jin.qingyouji.Store;
import com.jin.qingyouji.Poems;
import com.jin.qingyouji.Literature;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.Calendar;
import java.util.List;
import java.util.TimeZone;

/** JVM logic tests against the real Store code (org.json jar + android stubs).
 *  Run: see TEST-REPORT. Exits non-zero on any failure. */
public class LogicTest {
    static int pass = 0, fail = 0;
    static void check(String name, boolean ok) {
        if (ok) { pass++; System.out.println("PASS " + name); }
        else { fail++; System.out.println("FAIL " + name); }
    }
    static long ts(int y, int mo, int d, int h, int mi) {
        Calendar c = Calendar.getInstance();
        c.set(y, mo - 1, d, h, mi, 0); c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }
    static JSONObject plan(long due, String repeat) throws Exception {
        JSONObject p = new JSONObject();
        p.put("id", "p1"); p.put("title", "t"); p.put("due", due); p.put("repeat", repeat);
        return p;
    }
    public static void main(String[] a) throws Exception {
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Shanghai"));
        long due = ts(2026, 12, 29, 21, 0); // Tuesday
        check("once next=-1", Store.nextOccurrence(plan(due, "once"), due) == -1);
        check("daily next +1d", Store.nextOccurrence(plan(due, "daily"), due) == ts(2026, 12, 30, 21, 0));
        check("daily strictly after", Store.nextOccurrence(plan(due, "daily"), due - 1000) == due);
        JSONObject e3 = plan(due, "everyn"); e3.put("intervalDays", 3);
        check("every3 next", Store.nextOccurrence(e3, due) == ts(2027, 1, 1, 21, 0));
        JSONObject e0 = plan(due, "everyn"); e0.put("intervalDays", 0);
        check("everyN clamp>=1", Store.nextOccurrence(e0, due) == ts(2026, 12, 30, 21, 0));
        JSONObject wk = plan(due, "weekly"); wk.put("weekdays", new JSONArray().put(2).put(5));
        check("weekly Tue->Fri", Store.nextOccurrence(wk, due) == ts(2027, 1, 1, 21, 0));
        JSONObject wk2 = plan(ts(2027, 1, 1, 21, 0), "weekly"); wk2.put("weekdays", new JSONArray().put(2).put(5));
        check("weekly Fri->Tue", Store.nextOccurrence(wk2, ts(2027, 1, 1, 21, 0)) == ts(2027, 1, 5, 21, 0));
        JSONObject mo = plan(ts(2026, 1, 31, 9, 0), "monthly");
        long moNext = Store.nextOccurrence(mo, ts(2026, 1, 31, 9, 0));
        check("monthly Jan31->Feb28", moNext == ts(2026, 2, 28, 9, 0));
        check("occurrences daily in week", Store.occurrencesIn(plan(due, "daily"), due, due + 7L * 86400000).size() == 7);
        check("occurrences once outside", Store.occurrencesIn(plan(due, "once"), due + 1000, due + 9999999).isEmpty());
        check("occurrences everyn3 in 10d", Store.occurrencesIn(e3, due, due + 10L * 86400000).size() == 4);
        // snooze defaults/clamps
        check("planSnooze default30", Store.planSnooze(new JSONObject()) == 30);
        check("planSnooze custom10", Store.planSnooze(new JSONObject().put("snoozeMinutes", 10)) == 10);
        check("planSnooze clamp low", Store.planSnooze(new JSONObject().put("snoozeMinutes", 0)) == 1);
        check("planSnooze clamp high", Store.planSnooze(new JSONObject().put("snoozeMinutes", 99999)) == 1440);
        check("timerSnooze default30", Store.timerSnooze(null) == 30);
        // history dedup + status edit （补做： skipped -> done, no double count)
        JSONObject root = new JSONObject();
        root.put("plans", new JSONArray()); root.put("history", new JSONArray()); root.put("timers", new JSONArray());
        Store.addHistory(root, "p1", "t", "生活", due, due, Store.ST_SKIPPED, "plan", null);
        check("history 1 after skip", Store.history(root).length() == 1);
        check("history status skipped", Store.ST_SKIPPED.equals(Store.historyStatus(Store.history(root).optJSONObject(0))));
        Store.addHistory(root, "p1", "t", "生活", due, due + 3600000, Store.ST_DONE, "plan", null);
        check("history still 1 after 补做", Store.history(root).length() == 1);
        check("history status done after 补做", Store.ST_DONE.equals(Store.historyStatus(Store.history(root).optJSONObject(0))));
        Store.addHistory(root, "p1", "t", "生活", due + 86400000, due, Store.ST_DONE, "plan", null);
        check("history 2 for next occurrence", Store.history(root).length() == 2);
        check("findHistory by due", Store.findHistory(root, "p1", due, "plan") != null);
        check("findHistory wrong kind null", Store.findHistory(root, "p1", due, "timer") == null);
        // date helpers
        check("startOfDay", Store.startOfDay(due) == ts(2026, 12, 29, 0, 0));
        check("sameDay true", Store.sameDay(due, ts(2026, 12, 29, 23, 59)));
        check("sameDay false", !Store.sameDay(due, ts(2026, 12, 30, 0, 1)));
        check("dowMon1 Tue=2", Store.dowMon1(Store.cal(due)) == 2);
        check("dowMon1 Sun=7", Store.dowMon1(Store.cal(ts(2027, 1, 3, 12, 0))) == 7);
        check("repeatLabel everyn", "每3天".equals(Store.repeatLabel(e3)));
        check("repeatLabel weekly", Store.repeatLabel(wk).contains("周二"));
        // settings defaults
        JSONObject s = new JSONObject();
        check("settings sound default on", Store.soundOn(s));
        check("settings popup default on", Store.popupOn(s));
        check("settings snooze default", Store.snoozeMinutes(s) == 30);
        check("settings weekStart default Mon", Store.weekStart(s) == 1);
        check("displayName default jin", "jin".equals(Store.displayName(s)));
        check("displayName null jin", "jin".equals(Store.displayName(null)));
        check("displayName custom", "小青".equals(Store.displayName(
                new JSONObject().put("displayName", " 小青 "))));
        check("displayName blank jin", "jin".equals(Store.displayName(
                new JSONObject().put("displayName", "  "))));
        check("displayName capped 12", Store.displayName(
                new JSONObject().put("displayName", "123456789012345")).length() == 12);
        check("accent default 0", Store.accentIndex(s) == 0);
        // sorted plans by due
        JSONObject r2 = new JSONObject(); JSONArray ps = new JSONArray();
        ps.put(plan(due + 2000, "once").put("id", "b")); ps.put(plan(due, "once").put("id", "a"));
        r2.put("plans", ps);
        List<JSONObject> sorted = Store.sortedPlans(r2);
        check("sortedPlans order", "a".equals(sorted.get(0).optString("id")));
        Store.removeById(ps, "a");
        check("removeById works", ps.length() == 1);

        // workbench v1.7
        JSONObject wr = new JSONObject();
        JSONObject h1 = Store.upsertHealth(wr, due);
        check("health upsert creates", h1 != null && Store.health(wr).length() == 1);
        JSONObject h2 = Store.upsertHealth(wr, due + 3600000);
        check("health same day same record", h1 == h2 && Store.health(wr).length() == 1);
        check("healthForDay other day null", Store.healthForDay(wr, due + 86400000) == null);
        JSONObject d1 = Store.upsertDiary(wr, due);
        check("diary upsert", d1 != null && Store.diaryForDay(wr, due) == d1);
        check("daysUntil +3", Store.daysUntil(due + 3L*86400000, due) == 3);
        check("daysUntil past -1", Store.daysUntil(due - 86400000, due) == -1);
        JSONObject course = new JSONObject().put("total", 12).put("done", 3);
        check("coursePercent 25", Store.coursePercent(course) == 25);
        check("coursePercent clamp", Store.coursePercent(new JSONObject().put("total", 10).put("done", 99)) == 100);
        JSONArray ws = new JSONArray();
        ws.put(new JSONObject().put("id","w1").put("at", due).put("minutes", 45));
        ws.put(new JSONObject().put("id","w2").put("at", due - 3L*86400000).put("minutes", 30));
        ws.put(new JSONObject().put("id","w3").put("at", due - 10L*86400000).put("minutes", 60));
        wr.put("workouts", ws);
        int[] stats = Store.workoutWeekStats(wr, due);
        check("workoutWeekStats count2", stats[0] == 2);
        check("workoutWeekStats minutes75", stats[1] == 75);
        check("lastWorkout latest", "w1".equals(Store.lastWorkout(wr).optString("id")));
        check("findById", Store.findById(ws, "w2") != null && Store.findById(ws, "nope") == null);

        // behavior timer v1.7
        JSONObject tr = new JSONObject();
        check("activeTimer null default", Store.activeTimer(tr) == null);
        JSONObject act = new JSONObject().put("mode","up").put("title","看书").put("startedAt", due);
        tr.put("activeTimer", act);
        check("activeTimer restored", Store.activeTimer(tr) == act);
        JSONArray tms = new JSONArray();
        tms.put(new JSONObject().put("id","t1").put("title","看书").put("startedAt",due).put("endedAt",due+1800000).put("seconds",1800));
        tms.put(new JSONObject().put("id","t2").put("title","看书").put("startedAt",due).put("endedAt",due+3600000).put("seconds",3600));
        tms.put(new JSONObject().put("id","t3").put("title","健身").put("startedAt",due-8L*86400000).put("endedAt",due-8L*86400000+600000).put("seconds",600));
        tr.put("timings", tms);
        check("timingTotal today", Store.timingTotalSeconds(tr, Store.startOfDay(due), due+86400000) == 5400);
        java.util.Map<String,Integer> byT = Store.timingByTitle(tr, Store.startOfDay(due), due+86400000);
        check("timingByTitle sum", byT.get("看书") == 5400 && byT.size() == 1);
        Store.rememberTimingTag(tr, "练字");
        check("timingTags custom first", "练字".equals(Store.timingTags(tr).get(0)));
        check("timingTags defaults present", Store.timingTags(tr).contains("写小说"));
        // v2.0 modules
        JSONObject vr = new JSONObject();
        JSONObject habit = new JSONObject().put("id","h1").put("title","早睡").put("weeklyTarget",7).put("checks", new JSONArray());
        check("habit unchecked", !Store.habitCheckedOn(habit, due));
        check("habit toggle on", Store.toggleHabitCheck(habit, due) && Store.habitCheckedOn(habit, due));
        Store.toggleHabitCheck(habit, due - 86400000L);
        Store.toggleHabitCheck(habit, due - 2L*86400000);
        check("habit streak 3", Store.habitStreak(habit, due) == 3);
        check("habit toggle off today", !Store.toggleHabitCheck(habit, due));
        check("habit streak from yesterday 2", Store.habitStreak(habit, due) == 2);
        check("habit checks range", Store.habitChecksInRange(habit, due - 6L*86400000, due + 1) == 2);
        check("habit rate30 >0", Store.habitRate30(habit, due) > 0);
        JSONArray ex = new JSONArray();
        ex.put(new JSONObject().put("id","e1").put("at",due).put("kind","expense").put("cents",3550).put("category","餐饮"));
        ex.put(new JSONObject().put("id","e2").put("at",due).put("kind","expense").put("cents",1000).put("category","交通"));
        ex.put(new JSONObject().put("id","e3").put("at",due).put("kind","income").put("cents",500000).put("category","其他"));
        ex.put(new JSONObject().put("id","e4").put("at",due-40L*86400000).put("kind","expense").put("cents",9999).put("category","餐饮"));
        vr.put("expenses", ex);
        long[] mt = Store.expenseMonthTotals(vr, due);
        check("expense month out", mt[0] == 4550);
        check("expense month in", mt[1] == 500000);
        check("expense by category", Store.expenseByCategory(vr, due).get("餐饮") == 3550L);
        JSONArray cds = new JSONArray();
        cds.put(new JSONObject().put("id","c1").put("title","考试").put("date",due+10L*86400000).put("pinned",false));
        cds.put(new JSONObject().put("id","c2").put("title","生日").put("date",due+30L*86400000).put("pinned",true));
        vr.put("countdowns", cds);
        check("countdown pinned first", "c2".equals(Store.sortedCountdowns(vr).get(0).optString("id")));
        check("pinnedCountdown", "c2".equals(Store.pinnedCountdown(vr).optString("id")));
        check("activePomodoro null", Store.activePomodoro(vr) == null);
        vr.put("activePomodoro", new JSONObject().put("phase","focus").put("startedAt",due));
        check("activePomodoro restored", Store.activePomodoro(vr) != null);
        // v2.1: new plan today must appear in today schedule; params + labels
        JSONObject sr = new JSONObject();
        long nowMs = System.currentTimeMillis();
        JSONArray sPlans = new JSONArray();
        sPlans.put(new JSONObject().put("id","today1").put("title","新建当天规划")
                .put("due", nowMs + 5L*60000).put("repeat","once"));
        sPlans.put(new JSONObject().put("id","overdue1").put("title","今天已过期")
                .put("due", Store.startOfDay(nowMs) + 3600000).put("repeat","daily"));
        sPlans.put(new JSONObject().put("id","tmr1").put("title","明天规划")
                .put("due", Store.startOfDay(nowMs) + 86400000L + 9L*3600000).put("repeat","once"));
        sPlans.put(new JSONObject().put("id","skip1").put("title","已跳过")
                .put("due", nowMs + 3600000).put("repeat","once").put("state", Store.ST_SKIPPED));
        sr.put("plans", sPlans);
        java.util.List<JSONObject> focus = Store.todayFocusList(sr, nowMs, 5);
        boolean hasToday = false, hasOverdue = false, hasSkip = false;
        for (JSONObject fp : focus) {
            if ("today1".equals(fp.optString("id"))) hasToday = true;
            if ("overdue1".equals(fp.optString("id"))) hasOverdue = true;
            if ("skip1".equals(fp.optString("id"))) hasSkip = true;
        }
        check("new today plan in focus list", hasToday);
        check("overdue today plan in focus list", hasOverdue);
        check("skipped excluded from focus", !hasSkip);
        check("plansOnDay today has new plan",
                Store.plansOnDay(sr, Store.startOfDay(nowMs)).size() == 2);
        // tomorrow: the one-time tomorrow plan + daily plan projected forward
        check("plansOnDay tomorrow", Store.plansOnDay(sr,
                Store.startOfDay(nowMs) + 86400000L).size() == 2);
        JSONObject pst = new JSONObject().put("fontScale", 999).put("labelDo", "冲");
        check("paramInt clamp", Store.paramInt(pst, "fontScale", 100, 85, 130) == 130);
        check("paramInt default", Store.paramInt(pst, "animSpeed", 100, 50, 200) == 100);
        check("label custom", "冲".equals(Store.labelDo(pst)));
        check("label defaults", "晚点提醒我".equals(Store.labelSnooze(pst))
                && "今天跳过".equals(Store.labelSkip(new JSONObject())));

        // v2.2: one-time today plan + completed stays + all repeat types
        JSONObject vr2 = new JSONObject();
        long today0 = Store.startOfDay(nowMs);
        JSONArray vp = new JSONArray();
        vp.put(new JSONObject().put("id","once1").put("title","只一次的")
                .put("due", today0 + 15L*3600000).put("repeat","once"));
        vp.put(new JSONObject().put("id","daily1").put("title","每天的")
                .put("due", today0 + 9L*3600000).put("repeat","daily"));
        vp.put(new JSONObject().put("id","everyn1").put("title","每3天的")
                .put("due", today0 + 10L*3600000).put("repeat","everyn").put("intervalDays",3));
        vp.put(new JSONObject().put("id","weekly1").put("title","每周的")
                .put("due", today0 + 11L*3600000).put("repeat","weekly")
                .put("weekdays", new JSONArray().put(Store.dowMon1(Store.cal(nowMs)))));
        vp.put(new JSONObject().put("id","monthly1").put("title","每月的")
                .put("due", today0 + 12L*3600000).put("repeat","monthly"));
        vp.put(new JSONObject().put("id","done1").put("title","已完成的")
                .put("due", today0 + 13L*3600000).put("repeat","once"));
        vr2.put("plans", vp);
        vr2.put("history", new JSONArray());
        Store.addHistory(vr2, "done1", "已完成的", "生活",
                today0 + 13L*3600000, today0 + 13L*3600000 + 60000,
                Store.ST_DONE, "plan", null);
        // simulate completion removing the one-time plan
        Store.removeById(Store.plans(vr2), "done1");
        java.util.List<JSONObject> entries = Store.todayScheduleEntries(vr2, nowMs, 5);
        java.util.Set<String> entryIds = new java.util.HashSet<>();
        boolean doneVisible = false;
        for (JSONObject e : entries) {
            entryIds.add(e.optString("planId"));
            if ("done1".equals(e.optString("planId"))
                    && Store.ST_DONE.equals(e.optString("status"))) doneVisible = true;
        }
        check("one-time today plan in schedule entries", entryIds.contains("once1"));
        check("daily today plan in schedule entries", entryIds.contains("daily1"));
        check("everyn today plan in schedule entries", entryIds.contains("everyn1"));
        check("weekly today plan in schedule entries", entryIds.contains("weekly1"));
        check("monthly today plan in schedule entries", entryIds.contains("monthly1"));
        check("completed stays visible in today schedule", doneVisible);
        check("plansOnDay projects daily tomorrow",
                Store.plansOnDay(vr2, today0 + 86400000L).size() >= 1);
        // reminder queue
        JSONObject qr = new JSONObject();
        check("queue enqueue 1", Store.enqueueReminder(qr,"plan","a","main","A","",nowMs) == 1);
        check("queue enqueue 2", Store.enqueueReminder(qr,"plan","b","main","B","",nowMs) == 2);
        check("queue dedupe", Store.enqueueReminder(qr,"plan","a","main","A","",nowMs) == 2);
        check("queue peek head", "a".equals(Store.peekReminder(qr).optString("id")));
        check("queue dequeue head", "a".equals(Store.dequeueReminder(qr).optString("id")));
        check("queue next is b", "b".equals(Store.peekReminder(qr).optString("id")));
        Store.removeQueuedReminder(qr, "plan", "b");
        check("queue empty after remove", Store.peekReminder(qr) == null);
        // timer checkpoints + cancelled retained, excluded from totals
        JSONObject act2 = new JSONObject().put("mode","up").put("title","看书")
                .put("startedAt", due);
        check("checkpoint 1 elapsed", Store.addCheckpoint(act2, due + 600000) == 600);
        check("checkpoint 2 elapsed", Store.addCheckpoint(act2, due + 1500000) == 1500);
        check("checkpoint lap", act2.optJSONArray("checkpoints")
                .optJSONObject(1).optLong("lapSec") == 900);
        JSONObject cancelledRec = Store.timingRecord(act2, "看书", due + 1800000, "cancelled");
        check("cancelled record status", "cancelled".equals(cancelledRec.optString("status")));
        check("cancelled record keeps checkpoints",
                cancelledRec.optJSONArray("checkpoints").length() == 2);
        JSONObject cr = new JSONObject();
        cr.put("timings", new JSONArray().put(cancelledRec)
                .put(Store.timingRecord(act2, "看书", due + 1800000, "done")));
        check("cancelled excluded from totals",
                Store.timingTotalSeconds(cr, Store.startOfDay(due), due + 86400000) == 1800);
        // sync conflict decision (pure)
        check("sync no remote upload", Store.decideSync("L","", "", "", false, false)
                == Store.SYNC_UPLOAD);
        check("sync equal up to date", Store.decideSync("X","X","A","B",true,false)
                == Store.SYNC_UP_TO_DATE);
        check("sync local changed upload", Store.decideSync("L2","R","L","R",true,false)
                == Store.SYNC_UPLOAD);
        check("sync remote changed download", Store.decideSync("L","R2","L","R",true,false)
                == Store.SYNC_DOWNLOAD);
        check("sync both changed conflict", Store.decideSync("L2","R2","L","R",true,false)
                == Store.SYNC_CONFLICT);
        check("sync first empty local download", Store.decideSync("L","R","","",true,true)
                == Store.SYNC_DOWNLOAD);
        check("sync first nonempty conflict", Store.decideSync("L","R","","",true,false)
                == Store.SYNC_CONFLICT);
        JSONObject canon1 = new JSONObject().put("b",1).put("a",2);
        JSONObject canon2 = new JSONObject().put("a",2).put("b",1);
        check("canonical hash stable",
                Store.contentHash(Store.canonicalJson(canon1))
                        .equals(Store.contentHash(Store.canonicalJson(canon2))));
        check("dataHash excludes queue", Store.dataHash(qr)
                .equals(Store.dataHash(new JSONObject())));
        // hidden developer mode (v2.3): default locked, unlock persists in settings
        check("dev locked by default", !Store.devUnlocked(new JSONObject()));
        check("dev locked null settings", !Store.devUnlocked(null));
        check("dev unlocked when set",
                Store.devUnlocked(new JSONObject().put("devUnlocked", true)));
        check("dev relocked when cleared",
                !Store.devUnlocked(new JSONObject().put("devUnlocked", false)));
        // poetry (v2.4): daily no-repeat, season/mood, search/category
        check("poem library 200+ entries", Poems.POEMS.length + Poems.LIBRARY.length >= 200);
        java.util.Set<String> pushed = new java.util.HashSet<>();
        boolean noRepeat = true;
        long base = Store.startOfDay(System.currentTimeMillis());
        for (int i = 0; i < 60; i++) {
            String[] pm = Poems.pickDaily(base + i * 24L * 3600 * 1000, pushed, 0);
            if (pushed.contains(pm[0])) noRepeat = false;
            pushed.add(pm[0]);
        }
        check("poem daily no repeat 60d", noRepeat && pushed.size() == 60);
        check("poem same day fixed", Poems.pickDaily(base, new java.util.HashSet<String>(), 0)[0]
                .equals(Poems.pickDaily(base + 3600000, new java.util.HashSet<String>(), 0)[0]));
        java.util.Calendar dec = java.util.Calendar.getInstance();
        dec.set(2026, 11, 30);
        check("poem season winter", "冬".equals(Poems.seasonOf(dec.getTimeInMillis())));
        boolean seasonOk = true;
        for (String[] pm : Poems.candidates(dec.getTimeInMillis())) {
            if (!pm[3].equals("冬") && !pm[3].equals("通")) seasonOk = false;
        }
        check("poem candidates season match", seasonOk);
        check("poem search author", Poems.searchLibrary("李白", "", "").size() >= 5);
        check("poem search line", Poems.searchLibrary("明月", "", "").size() >= 3);
        check("poem category tang", Poems.searchLibrary("", "唐诗", "").size() >= 50);
        check("poem category song", Poems.searchLibrary("", "宋词", "").size() >= 30);
        check("poem theme shanshui", Poems.searchLibrary("", "", "山水").size() >= 20);
        check("poem library by title", Poems.libraryByTitle("静夜思") != null);

        // literature (v2.4): counts + daily no-repeat
        check("philo 100+", Literature.PHILO.length >= 100);
        check("idioms 100+", Literature.IDIOMS.length >= 100);
        check("classics 40+", Literature.CLASSICS.length >= 40);
        check("quotes 60+", Literature.QUOTES.length >= 60);
        java.util.List<Integer> lp = new java.util.ArrayList<>();
        java.util.Set<Integer> lseen = new java.util.HashSet<>();
        boolean litNoRepeat = true;
        for (int i = 0; i < 90; i++) {
            int idx = Literature.dailyIndex(Literature.PHILO.length, lp, 2026000L + i);
            if (lseen.contains(idx)) litNoRepeat = false;
            lseen.add(idx); lp.add(idx);
        }
        check("philo daily no repeat 90d", litNoRepeat);
        check("lit daily same seed fixed",
                Literature.dailyIndex(100, new java.util.ArrayList<Integer>(), 42)
                == Literature.dailyIndex(100, new java.util.ArrayList<Integer>(), 42));
        boolean idiomFields = true;
        for (String ls : Literature.IDIOMS) if (ls.split("\\|", -1).length < 4) idiomFields = false;
        check("idiom fields complete", idiomFields);
        boolean classicFields = true;
        for (String ls : Literature.CLASSICS) if (ls.split("\\|", -1).length < 6) classicFields = false;
        check("classic fields complete", classicFields);
        // v2.5 fragment search + full poem + counts
        check("poem fragment no punct", Poems.searchLibrary("举头望明月低头思故乡", "", "").size() >= 1
                && "静夜思".equals(Poems.searchLibrary("举头望明月低头思故乡", "", "").get(0)[0]));
        check("poem fragment partial line", Poems.searchLibrary("千树万树梨花", "", "").size() >= 1);
        check("poem fragment title ranked", "静夜思".equals(Poems.searchLibrary("静夜", "", "").get(0)[0]));
        String[] full = Poems.libraryForLine(new String[]{"晚来天欲雪，能饮一杯无", "白居易", "问刘十九"});
        check("daily line opens full poem", full != null && full[5].contains("绿蚁新醅酒"));
        check("poem library expanded", Poems.LIBRARY.length >= 200);
        check("daily lines expanded", Poems.POEMS.length >= 200);
        check("philo expanded", Literature.PHILO.length >= 170);
        check("idioms expanded", Literature.IDIOMS.length >= 290);
        check("classics expanded", Literature.CLASSICS.length >= 65);
        check("quotes expanded", Literature.QUOTES.length >= 100);
        JSONObject cd = new JSONObject();
        cd.put("date", System.currentTimeMillis() - 5L * 86400000L); cd.put("yearly", true);
        check("yearly countdown rolls", Store.countdownDays(cd, System.currentTimeMillis()) > 300);
        JSONObject tm = new JSONObject(); tm.put("id", "x1"); tm.put("title", "计时结束：跑步");
        tm.put("triggerAt", 1); Store.timers(root).put(tm);
        check("internal timer hidden", Store.sortedTimers(root).stream()
                .noneMatch(t -> "x1".equals(t.optString("id"))));
        // v2.7 fav keys unique for same-title poems
        java.util.Set<String> favKeys = new java.util.HashSet<String>();
        boolean favUnique = true;
        for (String[] pp : Poems.LIBRARY) if (!favKeys.add(Poems.favKey(pp))) favUnique = false;
        check("poem fav keys unique", favUnique);
        boolean favRoundTrip = true;
        for (String[] pp : Poems.LIBRARY) {
            if (Poems.libraryByFavKey(Poems.favKey(pp)) != pp) favRoundTrip = false;
        }
        check("poem fav key round trip", favRoundTrip);
        check("legacy fav key maps first", Poems.libraryByFavKey("lib:凉州词") != null);
        // v4.1 calendar week/month/year outline stats + week start
        check("weekStartOf Mon", Store.weekStartOf(ts(2027, 1, 1, 12, 0), 1) == ts(2026, 12, 28, 0, 0));
        check("weekStartOf Sun", Store.weekStartOf(ts(2027, 1, 1, 12, 0), 7) == ts(2026, 12, 27, 0, 0));
        JSONObject rsRoot = new JSONObject();
        rsRoot.put("plans", new JSONArray()); rsRoot.put("history", new JSONArray());
        rsRoot.put("timers", new JSONArray());
        JSONObject rp = plan(ts(2026, 12, 31, 9, 0), "once");
        rp.put("category", "工作");
        Store.plans(rsRoot).put(rp);
        JSONObject rp2 = plan(ts(2027, 1, 2, 9, 0), "once");
        rp2.put("id", "p2"); rp2.put("category", "生活");
        Store.plans(rsRoot).put(rp2);
        Store.addHistory(rsRoot, "p9", "done", "工作", ts(2026, 12, 29, 9, 0),
                ts(2026, 12, 29, 10, 0), Store.ST_DONE, "plan", null);
        Store.addHistory(rsRoot, "p8", "skip", "学习", ts(2026, 12, 30, 9, 0),
                ts(2026, 12, 30, 10, 0), Store.ST_SKIPPED, "plan", null);
        JSONObject rs = Store.rangeStats(rsRoot, ts(2026, 12, 28, 0, 0),
                ts(2027, 1, 4, 0, 0), ts(2027, 1, 1, 12, 0));
        check("rangeStats total", rs.optInt("total") == 4);
        check("rangeStats done/skipped", rs.optInt("done") == 1 && rs.optInt("skipped") == 1);
        check("rangeStats pending/overdue", rs.optInt("pending") == 2 && rs.optInt("overdue") == 1);
        check("rangeStats categories", rs.optJSONObject("categories").optInt("工作") == 2);
        check("rangeStats future pending", rs.optInt("future") == 1);
        check("rangeStats dueTotal excludes future", rs.optInt("dueTotal") == 3);
        JSONObject rsMonth = Store.rangeStats(rsRoot, ts(2026, 12, 1, 0, 0),
                ts(2027, 1, 1, 0, 0), ts(2027, 1, 1, 12, 0));
        check("rangeStats month bounds", rsMonth.optInt("total") == 3);

        // v4.3: isDataEmpty covers every module + active timer/pomodoro
        check("isDataEmpty bare root", Store.isDataEmpty(new JSONObject()));
        String[] emptyKeys = {"health", "workouts", "courses", "diary",
                "plans", "history", "timers", "timings", "habits",
                "expenses", "notes", "countdowns"};
        for (String k : emptyKeys) {
            JSONObject r = new JSONObject();
            r.put(k, new JSONArray().put(new JSONObject().put("id", "x")));
            check("isDataEmpty false with " + k, !Store.isDataEmpty(r));
        }
        JSONObject atRoot = new JSONObject();
        atRoot.put("activeTimer", new JSONObject().put("startedAt", due));
        check("isDataEmpty false with activeTimer", !Store.isDataEmpty(atRoot));
        JSONObject apRoot = new JSONObject();
        apRoot.put("activePomodoro", new JSONObject().put("startedAt", due));
        check("isDataEmpty false with activePomodoro", !Store.isDataEmpty(apRoot));
        JSONObject idleRoot = new JSONObject();
        idleRoot.put("activeTimer", new JSONObject());
        idleRoot.put("activePomodoro", new JSONObject());
        check("isDataEmpty true with idle timer/pomodoro", Store.isDataEmpty(idleRoot));
        // scheduleEntriesOnDay on an empty day / empty root
        check("scheduleEntriesOnDay empty root",
                Store.scheduleEntriesOnDay(new JSONObject(), Store.startOfDay(due)).isEmpty());
        JSONObject onceRoot = new JSONObject();
        onceRoot.put("plans", new JSONArray().put(plan(due, "once")));
        onceRoot.put("history", new JSONArray());
        check("scheduleEntriesOnDay empty day",
                Store.scheduleEntriesOnDay(onceRoot,
                        Store.startOfDay(due) + 86400000L).isEmpty());
        check("scheduleEntriesOnDay due day has entry",
                Store.scheduleEntriesOnDay(onceRoot,
                        Store.startOfDay(due)).size() == 1);
        // default theme is light
        check("theme default light", "light".equals(Store.themeMode(new JSONObject())));
        check("theme invalid light",
                "light".equals(Store.themeMode(new JSONObject().put("theme", "bogus"))));
        check("theme system kept",
                "system".equals(Store.themeMode(new JSONObject().put("theme", "system"))));
        check("theme dark kept",
                "dark".equals(Store.themeMode(new JSONObject().put("theme", "dark"))));
        // sync backoff / breaker / conflict gate (pure)
        check("backoff 0 fails", Store.syncBackoffMs(0) == 0);
        check("backoff 1min", Store.syncBackoffMs(1) == 60000L);
        check("backoff doubles", Store.syncBackoffMs(3) == 240000L);
        check("backoff capped 60min", Store.syncBackoffMs(20) == 3600000L);
        long syncNow = 100000000L;
        JSONObject failCfg = new JSONObject().put("syncFailCount", 2)
                .put("syncLastFailAt", syncNow);
        check("auto blocked during backoff", Store.syncAutoBlocked(failCfg, syncNow + 1000));
        check("auto allowed after backoff",
                !Store.syncAutoBlocked(failCfg, syncNow + Store.syncBackoffMs(2) + 1));
        JSONObject breakerCfg = new JSONObject()
                .put("syncFailCount", Store.SYNC_MAX_AUTO_FAILURES)
                .put("syncLastFailAt", syncNow);
        check("breaker blocks auto", Store.syncAutoBlocked(breakerCfg,
                syncNow + 365L * 86400000));
        JSONObject conflictCfg = new JSONObject().put("conflictPending", true);
        check("conflict blocks auto", Store.syncAutoBlocked(conflictCfg, syncNow));
        check("clean cfg not blocked", !Store.syncAutoBlocked(new JSONObject(), syncNow));
        // load/save round trip + corrupt file isolation (stub Context -> /tmp)
        android.content.Context ctx = new android.content.Context();
        java.io.File dataFile = new java.io.File(ctx.getFilesDir(), "qingyouji.json");
        JSONObject saveRoot = new JSONObject();
        saveRoot.put("plans", new JSONArray().put(plan(due, "once")));
        check("save returns true", Store.save(ctx, saveRoot));
        JSONObject loaded = Store.load(ctx);
        check("load-save round trip plans",
                Store.plans(loaded).length() == 1
                        && "p1".equals(Store.plans(loaded).optJSONObject(0).optString("id")));
        check("load-save round trip hash",
                Store.dataHash(loaded).equals(Store.dataHash(saveRoot)));
        java.io.FileOutputStream corruptOut = new java.io.FileOutputStream(dataFile);
        corruptOut.write("{not json!!".getBytes("UTF-8"));
        corruptOut.close();
        JSONObject afterCorrupt = Store.load(ctx);
        check("corrupt load returns empty root", Store.isDataEmpty(afterCorrupt));
        boolean corruptKept = false;
        java.io.File[] tmpFiles = ctx.getFilesDir().listFiles();
        if (tmpFiles != null) {
            for (java.io.File f : tmpFiles) {
                if (f.getName().startsWith("qingyouji.json.corrupt-")) {
                    corruptKept = true;
                    f.delete();
                }
            }
        }
        check("corrupt file isolated not deleted", corruptKept);
        check("corrupt original moved away", !dataFile.exists());
        // pre-import snapshot round trip
        Store.save(ctx, saveRoot);
        check("pre-import snapshot saved", Store.savePreImportSnapshot(ctx)
                && Store.hasPreImportSnapshot(ctx));
        Store.save(ctx, new JSONObject());
        JSONObject restored = Store.restorePreImportSnapshot(ctx);
        check("pre-import snapshot restored",
                restored != null && Store.plans(restored).length() == 1);
        dataFile.delete();
        new java.io.File(ctx.getFilesDir(), "qingyouji-pre-import.json").delete();
        // v4.9 pruneReminderQueue: stale/hidden entries must not greet on open
        {
            long now = ts(2026, 12, 30, 16, 40);
            JSONObject qroot = new JSONObject();
            JSONObject live = plan(now - 60000, "once"); live.put("id", "live");
            JSONObject hidden = plan(now - 60000, "once"); hidden.put("id", "hidden");
            hidden.put("snoozedUntil", now + 5 * 60000);
            qroot.put("plans", new JSONArray().put(live).put(hidden));
            qroot.put("timers", new JSONArray());
            Store.enqueueReminder(qroot, "plan", "live", "main", "t", "b", now - 60000);
            Store.enqueueReminder(qroot, "plan", "hidden", "main", "t", "b", now - 60000);
            Store.enqueueReminder(qroot, "plan", "deleted", "main", "t", "b", now - 60000);
            Store.enqueueReminder(qroot, "test", "test", "test", "t", "b", now - 11 * 60000);
            boolean changed = Store.pruneReminderQueue(qroot, now);
            check("prune drops hidden/deleted/old-test, keeps live",
                    changed && Store.reminderQueue(qroot).length() == 1
                    && "live".equals(Store.peekReminder(qroot).optString("id")));
            check("prune idempotent", !Store.pruneReminderQueue(qroot, now));
            Store.enqueueReminder(qroot, "plan", "live", "main", "t", "b", now - 25L * 3600 * 1000);
            check("prune keeps dedupe (no dup enqueue)",
                    Store.reminderQueue(qroot).length() == 1);
        }
        // v5.0 docked (tucked-away) reminder
        {
            long now = ts(2026, 12, 30, 16, 43);
            JSONObject droot = new JSONObject();
            JSONObject dp = plan(now - 60000, "once"); dp.put("id", "dock1");
            droot.put("plans", new JSONArray().put(dp));
            droot.put("timers", new JSONArray());
            Store.setDockedReminder(droot, "plan", "dock1", "rt", "b",
                    now + 5 * 60000);
            check("dock visible before until",
                    Store.dockedReminder(droot, now) != null
                    && "rt".equals(Store.dockedReminder(droot, now)
                            .optString("title")));
            check("dock expires at until",
                    Store.dockedReminder(droot, now + 5 * 60000) == null);
            Store.setDockedReminder(droot, "plan", "gone", "x", "",
                    now + 5 * 60000);
            check("dock hidden when plan deleted",
                    Store.dockedReminder(droot, now) == null);
            Store.setDockedReminder(droot, "plan", "dock1", "rt", "b",
                    now + 5 * 60000);
            Store.clearDockedReminder(droot);
            check("dock cleared", Store.dockedReminder(droot, now) == null);
        }
        System.out.println("RESULT pass=" + pass + " fail=" + fail);
        if (fail > 0) System.exit(1);
    }
}
