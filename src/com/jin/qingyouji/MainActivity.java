package com.jin.qingyouji;

import android.Manifest;
import android.app.Activity;
import android.app.Dialog;
import android.app.NotificationManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.CalendarContract;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Calendar;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 青悠记 v1.5 — modern UI, custom date/time wheel pickers, press feedback.
 * Soft teal-tinted background, white rounded cards, floating pill bottom nav
 * with a raised circular 今日 button in the center (default page).
 * All data/scheduling logic lives in Store/Scheduler and is unchanged from v1.0.
 */
public class MainActivity extends Activity {
    // palette (dynamic: accent + light/dark, set in applyPalette)
    private int TEAL, TEAL_DEEP, TEAL_BRIGHT, ACCENT_A, ACCENT_B;
    private int BG, CARD, INK, MUTED, FAINT, SOFT, SOFT2, LINE;
    private int AMBER, AMBER_SOFT, RED, RED_SOFT, GREEN, GREEN_SOFT;
    // v3.2 a11y tokens: fill/text variants that pass WCAG AA (see DESIGN.md)
    private int ACCENT_FILL, ON_ACCENT, AMBER_TEXT, GREEN_TEXT, RED_TEXT;
    private boolean darkMode = false;
    private String paletteSignature = "";

    private int accentAlpha(int alpha) {
        return (alpha << 24) | (TEAL & 0x00FFFFFF);
    }

    private static double luminance(int c) {
        double[] ch = {Color.red(c) / 255.0, Color.green(c) / 255.0,
                Color.blue(c) / 255.0};
        for (int i = 0; i < 3; i++)
            ch[i] = ch[i] <= 0.03928 ? ch[i] / 12.92
                    : Math.pow((ch[i] + 0.055) / 1.055, 2.4);
        return 0.2126 * ch[0] + 0.7152 * ch[1] + 0.0722 * ch[2];
    }

    private static double contrast(int a, int b) {
        double la = luminance(a), lb = luminance(b);
        return (Math.max(la, lb) + 0.05) / (Math.min(la, lb) + 0.05);
    }

    /** Darken toward black in 4% steps until contrast vs fg is met. */
    private static int darkenForContrast(int color, int fg, double target) {
        int c = color;
        for (int i = 0; i < 24 && contrast(c, fg) < target; i++) {
            c = Color.rgb((int) (Color.red(c) * 0.96f),
                    (int) (Color.green(c) * 0.96f),
                    (int) (Color.blue(c) * 0.96f));
        }
        return c;
    }

    private void applyPalette() {
        JSONObject settings = Store.settings(this);
        int[] accent = Store.ACCENTS[Store.accentIndex(settings)];
        darkMode = Store.isDark(this, settings);
        TEAL = accent[0]; TEAL_DEEP = accent[1]; TEAL_BRIGHT = accent[2];
        ACCENT_A = accent[0]; ACCENT_B = accent[2];
        // Design tokens v2.9 (Apple HIG): system gray grouped background,
        // white/dark grouped cards, label hierarchy, hairline separators,
        // ONE accent (teal, user-selectable). No teal-tinted surfaces.
        if (darkMode) {
            BG = 0xFF000000; CARD = 0xFF1C1C1E; INK = 0xFFFFFFFF;
            MUTED = 0xFFAEAEB2; FAINT = 0xFF8E8E93;
            SOFT2 = 0xFF2C2C2E; LINE = 0x66545458;
            TEAL = accent[2]; TEAL_DEEP = accent[2];
            AMBER = 0xFFFF9F0A; AMBER_SOFT = 0xFF3A2E1A;
            RED = 0xFFFF453A; RED_SOFT = 0xFF3D2321;
            GREEN = 0xFF30D158; GREEN_SOFT = 0xFF1C332A;
            // bright accent fill + near-black label (white on bright = 1.9-3.6:1)
            ACCENT_FILL = accent[2]; ON_ACCENT = 0xFF0B0B0D;
            AMBER_TEXT = AMBER; GREEN_TEXT = GREEN; RED_TEXT = 0xFFFF6961;
        } else {
            BG = 0xFFF2F2F7; CARD = 0xFFFFFFFF; INK = 0xFF1D1D1F;
            // FAINT was #8E8E93 (3.3:1 on white, fails AA for 12-13sp text);
            // #6E6E73 = 5.1:1 on card, 4.5:1 on grouped background.
            MUTED = 0xFF636366; FAINT = 0xFF6E6E73;
            SOFT2 = 0xFFE9E9EB; LINE = 0x333C3C43;
            AMBER = 0xFFFF9500; AMBER_SOFT = 0xFFFFF1DE;
            RED = 0xFFFF3B30; RED_SOFT = 0xFFFDECEA;
            GREEN = 0xFF34C759; GREEN_SOFT = 0xFFE2F5EC;
            // vivid AMBER/GREEN/RED stay for dots/fills; *_TEXT pass 4.5:1
            // on their soft chips (vivid versions were 2.0-3.1:1).
            AMBER_TEXT = 0xFFA85A00; GREEN_TEXT = 0xFF1E7A34;
            RED_TEXT = 0xFFD70015;
            // accent fill/text: darken only until white label reaches 5.2:1
            // (default teal was 2.5:1). Bright TEAL stays for hero/graphics.
            ACCENT_FILL = darkenForContrast(accent[0], Color.WHITE, 5.2);
            ON_ACCENT = Color.WHITE;
            TEAL_DEEP = ACCENT_FILL;
        }
        SOFT = (0x1F << 24) | (TEAL & 0x00FFFFFF); // accent at 12%
        paletteSignature = Store.themeMode(settings) + "|" + Store.accentIndex(settings)
                + "|" + darkMode;
    }

    private static final int REQ_EXPORT = 1001;
    private static final int REQ_IMPORT = 1002;
    private static final int REQ_NOTIF = 1003;

    private LinearLayout content;
    private ScrollView pageScroll;
    private FrameLayout shell;
    private View reminderBanner;
    private View bannerScrim; // v5.1 tap-anywhere-else to hide
    private String bannerType, bannerId;
    private String bannerTitle = "", bannerBody = "";
    private boolean bannerHandling = false; // v4.9 double-hide guard
    // v5.0 corner dock: a hidden reminder tucks into a small chip at
    // the bottom-left corner (FAB owns bottom-right); tap to expand.
    private View reminderDock;
    private String dockType, dockId, dockTitle = "", dockBody = "";
    private long dockUntil = 0;
    /** Reminder persistence (load/save/alarm) runs here, never on the
     *  UI thread during the hide animation — that was the 卡顿. */
    private final java.util.concurrent.ExecutorService reminderIo =
            java.util.concurrent.Executors.newSingleThreadExecutor();
    private boolean resumed = false;
    private static MainActivity instance;
    private boolean syncing = false;
    private final android.os.Handler mainHandler =
            new android.os.Handler(android.os.Looper.getMainLooper());
    private Runnable pendingAutoPush;
    // v5.6 (user: seconds must tick, not dead until refresh): one
    // central 1s ticker updates ONLY text / timeline redraw of
    // registered live views. No layout rebuild, no render().
    private static class LiveBinding {
        View view; TextView label; long due; int kind;
        String prefix; String suffix; long bornAt;
        // kind 0 hero remain (label+big), 1 timeline invalidate,
        // 2 active-timer banner text (due=endsAt if countdown,
        //   else startedAt; label!=null means countdown),
        // 3 prefix+还有/已过X分Y秒+suffix, 4 prefix+还剩X分Y秒+suffix
    }
    private final java.util.ArrayList<LiveBinding> liveBindings =
            new java.util.ArrayList<>();
    private boolean liveTicking = false;
    private final Runnable liveTick = new Runnable() {
        @Override public void run() {
            liveTicking = false;
            if (!resumed) return;
            long now = System.currentTimeMillis();
            java.util.Iterator<LiveBinding> it = liveBindings.iterator();
            while (it.hasNext()) {
                LiveBinding b = it.next();
                if (!b.view.isAttachedToWindow()) {
                    if (now - b.bornAt > 2500) it.remove();
                    continue;
                }
                if (b.kind == 0) {
                    String[] t = heroRemainText(b.due, now);
                    if (!t[0].equals(b.label.getText().toString()))
                        b.label.setText(t[0]);
                    TextView big = (TextView) b.view;
                    if (!t[1].equals(big.getText().toString())) {
                        big.setText(t[1]);
                        long abs = Math.abs((b.due - now) / 1000);
                        float sz = (abs >= 86400 ? 27f : abs >= 3600 ? 31f
                                : b.due <= now ? 34f : 40f)
                                * fontScalePct / 100f;
                        if (Math.abs(big.getTextSize()
                                / getResources().getDisplayMetrics().scaledDensity
                                - sz) > 0.5f) big.setTextSize(sz);
                    }
                } else if (b.kind == 1) {
                    b.view.invalidate();
                } else if (b.kind == 2) {
                    long shown = b.label != null
                            ? Math.max(0, (b.due - now) / 1000)
                            : Math.max(0, (now - b.due) / 1000);
                    String t = b.prefix + (b.label != null && shown == 0
                            ? "时间到" : fmtDuration(shown));
                    TextView tv = (TextView) b.view;
                    if (!t.equals(tv.getText().toString())) tv.setText(t);
                } else if (b.kind == 3 || b.kind == 4) {
                    String t = b.prefix + relativeSecText(b.due, now,
                            b.kind == 4) + (b.suffix == null ? "" : b.suffix);
                    TextView tv = (TextView) b.view;
                    if (!t.equals(tv.getText().toString())) tv.setText(t);
                }
            }
            if (!liveBindings.isEmpty()) scheduleLiveTick();
        }
    };
    private void scheduleLiveTick() {
        if (liveTicking || !resumed) return;
        liveTicking = true;
        long now = System.currentTimeMillis();
        // align to the next whole second so digits flip on the beat
        mainHandler.postDelayed(liveTick, 1000 - (now % 1000) + 15);
    }
    private void stopLiveTick() {
        mainHandler.removeCallbacks(liveTick);
        liveTicking = false;
    }
    private void bindLive(int kind, View view, TextView label,
                          long due, String prefix) {
        bindLive(kind, view, label, due, prefix, null);
    }
    private void bindLive(int kind, View view, TextView label,
                          long due, String prefix, String suffix) {
        LiveBinding b = new LiveBinding();
        b.kind = kind; b.view = view; b.label = label;
        b.due = due; b.prefix = prefix; b.suffix = suffix;
        if (view instanceof TextView)
            ((TextView) view).setFontFeatureSettings("tnum");
        b.bornAt = System.currentTimeMillis();
        liveBindings.add(b);
        scheduleLiveTick();
    }
    /** v5.7: point an existing live view at a new due/prefix without
     *  stacking a second binding that would fight over the text. */
    private void rebindLive(int kind, View view, TextView label,
                            long due, String prefix, String suffix) {
        java.util.Iterator<LiveBinding> it = liveBindings.iterator();
        while (it.hasNext()) if (it.next().view == view) it.remove();
        if (kind >= 0) bindLive(kind, view, label, due, prefix, suffix);
    }
    /** Hero remain label+big number, ticking seconds in words:
     *  还有 / 37分02秒, 时间到了，还没做 / 已过37分02秒. */
    private String relativeSecText(long due, long now, boolean remain) {
        long diffSec = (due - now) / 1000;
        if (remain) return diffSec > 0
                ? "还剩" + heroDurationCnSec(diffSec) : "时间到";
        return diffSec > 0 ? "还有" + heroDurationCnSec(diffSec)
                : "已过" + heroDurationCnSec(-diffSec);
    }
    private String[] heroRemainText(long due, long now) {
        long diffSec = (due - now) / 1000;
        if (diffSec > 0) return new String[]{"还有",
                heroDurationCnSec(diffSec)};
        return new String[]{"时间到了，还没做",
                "已过" + heroDurationCnSec(-diffSec)};
    }
    private int lastRenderedTab = -1;
    private boolean firstRender = true;
    private FrameLayout fabBtn;
    private String moduleQuery = "";
    private final java.util.ArrayList<Integer> navStack = new java.util.ArrayList<>();
    private boolean navPop = false;
    private boolean pendingOpenForm = false; // FAB create -> open add sheet
    private Dialog formDialog = null; // v4.0 edit/new form sheet
    private final LinearLayout[] tabViews = new LinearLayout[32];
    private final TextView[] tabIcons = new TextView[32];
    private final TextView[] tabLabels = new TextView[32];
    private final LinearLayout[] tabPills = new LinearLayout[32];
    private int previousTab = 0;
    private float touchDownX, touchDownY;
    private boolean edgeSwipeTracking = false;
    private int currentTab = 0;
    // v2.6 full-page detail state (tab 21 poem, 22 literature)
    private String[] detailPoem = null;
    private String detailLitKind = null;
    private String detailLitRaw = null;
    private int detailReturnTab = 19;
    private int pageAnimDir = 0; // 1 push-in, -1 pop-back
    private FrameLayout navHost;
    private boolean searchFocusPending = false;
    private int devTapCount = 0;
    private long devTapLastAt = 0; // 0 today,1 calendar,3 settings,4 all,5 health,6 gym,7 study,8 diary,9 focus,10 short,11 habits,12 pomodoro,13 money,14 countdown,15 notes,16 weekly
    private boolean showCompletedToday = false;
    private String allQuery = "";
    private String allCategory = "全部";
    private boolean allImportantFirst = false;
    private Calendar displayedMonth;
    private long healthDay = 0;
    private String editWorkoutId = null;
    private boolean timerCountdownMode = false;
    private String timerDraftTitle = "";
    private int timerDraftMinutes = 25;
    private int monthAnimDir = 0;
    private long selectedDay;
    private String noteQuery = "";
    private String moneyDraftAmount = null, moneyDraftNote = null;
    private String poemCat = "", poemTheme = "", poemQuery = "";
    private int poemOffset = 0;
    private long schedDay = 0; // 0 = today; week-strip in-place day switch
    private int calViewMode = 1; // calendar: 0 week, 1 month, 2 year
    private View pendingSlideView = null; // week-strip / calendar swipe target
    private int pendingSlideDir = 0;
    private int schedAnimDir = 0;
    // parameter-center values (loaded each render; defaults = normal flavor)
    private int fontScalePct = 100;
    private int animSpeedPct = 100;
    private int heatmapWeeks = 12;
    private int densityPct = 100;
    private int cornerPct = 100;
    private String lblDo = "现在去做";
    private String lblSnooze = "晚点提醒我";
    private String lblSkip = "今天跳过";
    // v5.7: hero timeline draws from this live list so completion
    // updates blocks in place (same View, just invalidate).
    // v5.7 audit fix: popCheck guard must NOT use View.tag — the
    // circle's tag is its identity ("rowCircle"/"slotCircle") that
    // in-place fill looks up. Overwriting it killed the update.
    private final java.util.HashSet<View> popGuard =
            new java.util.HashSet<>();
    private long lastActionAt = 0;
    private String lastActionKey = "";
    /** Double-tap guard for complete/skip buttons whose view is
     *  refilled/swapped synchronously (second tap would hit the
     *  NEXT item). Returns true if this tap should be ignored. */
    private boolean actionGuard(String key) {
        long now = System.currentTimeMillis();
        if (key.equals(lastActionKey) && now - lastActionAt < 600)
            return true;
        lastActionKey = key; lastActionAt = now;
        return false;
    }
    private final java.util.ArrayList<JSONObject> heroTimelineEntries =
            new java.util.ArrayList<>();

    private int dur(int ms) {
        // Respect system "remove animations" (animator duration scale 0):
        // every transition collapses to an instant state change.
        try {
            float scale = android.provider.Settings.Global.getFloat(
                    getContentResolver(),
                    android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f);
            if (scale == 0f) return 0;
        } catch (Exception ignored) { }
        return Math.max(0, ms * 100 / Math.max(10, animSpeedPct));
    }

    /** Apple-style ease-out cubic (iOS cubic-bezier .32,.72,0,1).
     *  One shared instance (stateless): no allocation per tween. */
    private static final android.view.animation.Interpolator APPLE_EASE =
            new android.view.animation.PathInterpolator(0.32f, 0.72f, 0f, 1f);

    private android.view.animation.Interpolator appleEase() {
        return APPLE_EASE;
    }
    // v5.2 central motion system (reused everywhere): iOS ease-out for
    // entrances, ease-in for exits, gentle overshoot only for check/pop.
    private static final android.view.animation.Interpolator EASE_OUT =
            new android.view.animation.PathInterpolator(0.22f, 1f, 0.36f, 1f);
    private static final android.view.animation.Interpolator EASE_IN =
            new android.view.animation.PathInterpolator(0.55f, 0f, 1f, 0.45f);
    private static final android.view.animation.Interpolator SPRING =
            new android.view.animation.OvershootInterpolator(1.35f);
    private String pendingItemAnimTag = null;
    private void motionEnter(View v, int delayMs) {
        v.animate().cancel();
        v.setAlpha(0f); v.setTranslationY(dp(14));
        v.setScaleX(0.992f); v.setScaleY(0.992f);
        v.animate().alpha(1f).translationY(0).scaleX(1f).scaleY(1f)
                .setStartDelay(dur(delayMs)).setDuration(dur(300))
                .setInterpolator(EASE_OUT).start();
    }
    /** v5.3 (user correction): state changes must NOT animate the
     *  whole page. renderAnimated is now a plain render; only the
     *  touched item animates (popCheck on its circle before, and
     *  renderAnimatedItem pulses just that row / the hero card
     *  after). Page switches keep the light animateContentIn. */
    /** v5.4 (user: still stuttering; animate ONLY that region, no
     *  whole-page animation, no whole-page refresh): completion /
     *  status paths never call render(). The today hero+schedule
     *  region, a single plan/timer card, or a single row is swapped
     *  in place with a height+fade animation; everything else on
     *  screen (title, nav, scroll position, other cards) is the
     *  exact same View objects, untouched. */
    private void renderAnimatedItem(String tag) {
        // v5.7 (user: ticked, then a flash updates the state):
        // completion mutates the existing today views in place —
        // text/color/check only, no region swap, no fade.
        if (findTagged(content, "todayRegion") != null) updateTodayInPlace();
        // else: the tapped circle already shows the check; nothing
        // else on screen changes, so nothing flashes.
    }
    /** v5.5 (user: why does the screen move? only this region
     *  changes): replacement swaps fade in place ONLY — no height
     *  animation, no translation, so nothing on screen moves.
     *  Hero states are built the same height (see buildTodayRegion)
     *  so completion does not change the region height at all.
     *  neu==null (card removed) still collapses its slot. */
    private void swapViewAnimated(final View old, final View neu) {
        if (old == null || !(old.getParent() instanceof ViewGroup)) return;
        final ViewGroup parent = (ViewGroup) old.getParent();
        final int idx = parent.indexOfChild(old);
        final int oldH = old.getHeight();
        final int w = old.getWidth();
        if (neu != null) {
            if (neu.getLayoutParams() == null)
                neu.setLayoutParams(old.getLayoutParams());
            if (w > 0) neu.measure(
                    View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        }
        final int newH = neu == null ? 0 : neu.getMeasuredHeight();
        parent.removeViewAt(idx);
        if (neu != null) parent.addView(neu, idx);
        final View slot = neu != null ? neu : null;
        if (slot == null) {
            // collapse: keep a spacer animating to 0
            final View spacer = new View(this);
            spacer.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, oldH));
            parent.addView(spacer, idx);
            animateSlotHeight(spacer, oldH, 0, new Runnable() {
                @Override public void run() { parent.removeView(spacer); }
            });
            return;
        }
        // v5.7: NO fade. The old alpha 0.7->1 on the swapped region
        // was the visible flash after ticking. Same-frame swap only
        // (date switch / card content), alpha stays 1 throughout.
        slot.setAlpha(1f);
    }
    private void animateSlotHeight(final View slot, int from, final int to,
                                   final Runnable end) {
        final ViewGroup.LayoutParams lp = slot.getLayoutParams();
        if (lp == null || dur(1) == 0) {
            if (lp != null) { lp.height = to == 0 ? 0
                    : ViewGroup.LayoutParams.WRAP_CONTENT;
                slot.setLayoutParams(lp); }
            if (end != null) end.run();
            return;
        }
        lp.height = from;
        slot.setLayoutParams(lp);
        android.animation.ValueAnimator va =
                android.animation.ValueAnimator.ofInt(from, to);
        va.setDuration(dur(320));
        va.setInterpolator(EASE_OUT);
        va.addUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(android.animation.ValueAnimator a) {
                lp.height = (Integer) a.getAnimatedValue();
                slot.setLayoutParams(lp);
            }
        });
        va.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(android.animation.Animator a) {
                if (to > 0) {
                    lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                    slot.setLayoutParams(lp);
                }
                if (end != null) end.run();
            }
        });
        va.start();
    }
    /** Rebuild ONLY the today hero+schedule region in place. */
    private void refreshTodayRegion() {
        View region = findTagged(content, "todayRegion");
        if (region == null) return;
        swapViewAnimated(region, buildTodayRegion(Store.load(this)));
    }

    /** v5.7 (user: ticked, then suddenly flashes to update state —
     *  why design it that way?): completion/skip/status on the today
     *  page mutates the EXISTING views only. Hero slot/pill/title/
     *  big number, next-box slots, checklist circles/titles/metas/
     *  chips, greeting, schedule count and the timeline all change
     *  text/color in place. No view is removed, added (except a
     *  newly-due upcoming row appended), faded or rebuilt, so there
     *  is no frame where the screen can flash. */
    private void updateTodayInPlace() {
        View region = findTagged(content, "todayRegion");
        if (region == null) return;
        // Viewing another day: rows belong to that day; instant
        // same-frame rebuild (no fade) is the honest update.
        if (schedDay != 0 && Store.startOfDay(schedDay)
                != Store.startOfDay(System.currentTimeMillis())) {
            refreshTodayRegion(); return;
        }
        JSONObject root = Store.load(this);
        long now = System.currentTimeMillis();
        long startToday = Store.startOfDay(now);
        long endToday = startToday + 24L * 3600 * 1000;
        List<JSONObject> todayPending = new ArrayList<>();
        List<JSONObject> upcoming = new ArrayList<>();
        for (JSONObject plan : Store.sortedPlans(root)) {
            if (Store.isSkippedState(plan)) continue;
            if (plan.optLong("due") < endToday) todayPending.add(plan);
            else upcoming.add(plan);
        }
        int focusCount = Store.paramInt(Store.settings(root),
                "todayFocusCount", 5, 3, 10);
        List<JSONObject> focus = Store.todayFocusList(root, now, focusCount);
        int overdueCount = 0, todayPendingCount = 0;
        for (JSONObject plan : todayPending) {
            if (plan.optLong("due") < now) overdueCount++;
            if (plan.optLong("due") >= startToday) todayPendingCount++;
        }
        int doneToday = 0, skippedToday = 0;
        for (JSONObject e : Store.scheduleEntriesOnDay(root, startToday)) {
            long ed = e.optLong("due");
            if (ed < startToday || ed >= endToday) continue;
            if (Store.ST_DONE.equals(e.optString("status"))) doneToday++;
            else if (Store.ST_SKIPPED.equals(e.optString("status"))) skippedToday++;
        }
        int totalToday = doneToday + skippedToday + todayPendingCount;
        final int heroInk = darkMode ? Color.WHITE : INK;
        final int heroSub = darkMode ? 0xE6FFFFFF : 0xFF2B2B2E;

        TextView greet = (TextView) findTagged(region, "todayGreet");
        if (greet != null) greet.setText(greeting() + "，" + Store.displayName(Store.settings(root))
                + (todayPendingCount == 0 && overdueCount == 0
                        ? " · 今天没有待办"
                        : " · 今天还有 " + todayPendingCount + " 件事"
                        + (overdueCount > 0 ? " · 还没做 " + overdueCount : "")));
        TextView schedCount = (TextView) findTagged(region, "todaySchedCount");
        if (schedCount != null) schedCount.setText(totalToday == 0
                ? "今天安排 · 还没有安排"
                : "今天安排 · 做完 " + doneToday + "/" + totalToday
                        + (skippedToday > 0 ? " · 已跳过 " + skippedToday : ""));

        // v5.8: truly-empty hero is compact (one line + new button,
        // no big 0, no empty next box), so it has no heroBig/next
        // slots. Crossing empty<->non-empty swaps the region same
        // frame (no fade); has<->done keeps mutating in place at
        // the same height, so completion never jumps or flashes.
        boolean heroEmptyNow = totalToday == 0 && upcoming.isEmpty()
                && todayPending.isEmpty();
        boolean heroBuiltEmpty =
                findTagged(region, "heroBig") == null;
        if (heroEmptyNow != heroBuiltEmpty) {
            refreshTodayRegion(); return;
        }
        // ---- hero in place ----
        TextView slot = (TextView) findTagged(region, "heroSlot");
        TextView pill = (TextView) findTagged(region, "heroPill");
        TextView heroTitle = (TextView) findTagged(region, "heroTitle");
        TextView remainLabel = (TextView) findTagged(region, "heroRemainLabel");
        TextView big = (TextView) findTagged(region, "heroBig");
        View heroWrap = findTagged(region, "heroCard");
        boolean hasCur = !todayPending.isEmpty() && !focus.isEmpty();
        List<JSONObject> nextItems;
        int nextFrom, nextTotal;
        String nextEmpty;
        if (hasCur) {
            final JSONObject cur = focus.get(0);
            long due = cur.optLong("due");
            String dayPrefix = Store.sameDay(due, now) ? ""
                    : Store.sameDay(due, now + 24L * 3600 * 1000) ? "明天 "
                    : Store.fmtDate(due) + " ";
            String cat = cur.optString("category", "其他");
            if (slot != null) slot.setText((due <= now ? "进行中，" : "下一件，")
                    + dayPrefix + Store.fmtTime(due)
                    + ("其他".equals(cat) ? "" : " · " + cat));
            if (pill != null) {
                pill.setText("✓ 完成");
                pill.setContentDescription("完成 " + cur.optString("title"));
                pill.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        if (actionGuard("hero")) return;
                        Scheduler.completePlan(MainActivity.this,
                                cur.optString("id"));
                        toast("已完成");
                        updateTodayInPlace();
                    }
                });
            }
            if (heroTitle != null) {
                heroTitle.setText(cur.optString("title"));
                int len = cur.optString("title").length();
                heroTitle.setTextSize((len <= 7 ? 29f : len <= 10 ? 25f
                        : len <= 14 ? 22f : 20f) * fontScalePct / 100f);
            }
            String[] remainText = heroRemainText(due, now);
            if (remainLabel != null) remainLabel.setText(remainText[0]);
            if (big != null) {
                big.setText(remainText[1]);
                long absSec = Math.abs((due - now) / 1000);
                big.setTextSize((absSec >= 86400 ? 27f
                        : absSec >= 3600 ? 31f
                        : due <= now ? 34f : 40f) * fontScalePct / 100f);
                rebindLive(0, big, remainLabel, due, null, null);
            }
            if (heroWrap != null) heroWrap.setOnClickListener(
                    new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            showPlanActions(cur);
                        }
                    });
            nextItems = focus; nextFrom = 1;
            nextTotal = todayPending.size() + upcoming.size() - 1;
            nextEmpty = "没有了，今天就这一件";
        } else {
            if (slot != null) slot.setText(totalToday > 0
                    ? "今天 · 已完成" : "今天 · 还没有安排");
            if (pill != null) {
                pill.setText("＋ 新建");
                pill.setContentDescription("新建规划");
                pill.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        showPlanEditor(null);
                    }
                });
            }
            String titleText = totalToday > 0
                    ? (doneToday == 0 ? "今天已处理完" : "今天都完成了")
                    : "今天还没有安排";
            if (heroTitle != null) {
                heroTitle.setText(titleText);
                int len = titleText.length();
                heroTitle.setTextSize((len <= 7 ? 29f : len <= 10 ? 25f
                        : len <= 14 ? 22f : 20f) * fontScalePct / 100f);
            }
            if (remainLabel != null) remainLabel.setText(totalToday > 0
                    ? "完成 " + doneToday
                            + (skippedToday > 0 ? " · 跳过 " + skippedToday : "")
                            + " · 共 " + totalToday + " 件"
                    : "接下来");
            if (big != null) {
                rebindLive(-1, big, null, 0, null, null);
                big.setText(totalToday > 0
                        ? doneToday + " / " + totalToday
                        : upcoming.size() + " 件");
                big.setTextSize(42f * fontScalePct / 100f);
            }
            if (heroWrap != null) heroWrap.setOnClickListener(
                    new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            showPlanEditor(null);
                        }
                    });
            nextItems = upcoming; nextFrom = 0;
            nextTotal = upcoming.size();
            nextEmpty = "没有了";
        }
        // ---- next box slots in place ----
        int nextCount = nextItems.size() - nextFrom;
        int realCount = Math.max(nextCount, nextTotal);
        TextView head = (TextView) findTagged(region, "heroNextHead");
        if (head != null) head.setText(nextCount <= 0 ? "接下来"
                : "接下来 · 还有 " + realCount + " 件");
        View all = findTagged(region, "heroNextAll");
        if (all != null) all.setVisibility(
                realCount > 2 ? View.VISIBLE : View.GONE);
        // v5.9: next box only when there ARE next tasks, sized to
        // actual rows (1 or 2). No empty framed land. Toggling
        // visibility in place: same views, no rebuild, no fade.
        View nextBoxView = findTagged(region, "heroNextBox");
        if (nextBoxView != null) nextBoxView.setVisibility(
                nextCount > 0 ? View.VISIBLE : View.GONE);
        View nextDiv = findTagged(region, "heroNextDiv");
        if (nextDiv != null) nextDiv.setVisibility(
                nextCount > 1 ? View.VISIBLE : View.GONE);
        for (int i = 0; i < 2; i++) {
            View row = findTagged(region, "heroNextRow" + i);
            if (row instanceof LinearLayout) {
                row.setVisibility(i < nextCount
                        ? View.VISIBLE : View.GONE);
                JSONObject nx = i < nextCount
                        ? nextItems.get(nextFrom + i) : null;
                fillHeroNextSlot((LinearLayout) row, nx,
                        "", now, heroInk, heroSub);
            }
        }
        // ---- timeline in place ----
        heroTimelineEntries.clear();
        heroTimelineEntries.addAll(
                Store.scheduleEntriesOnDay(root, startToday));
        View timeline = findTagged(region, "heroTimeline");
        if (timeline != null) timeline.invalidate();

        // ---- checklist rows in place ----
        List<JSONObject> entries =
                Store.todayScheduleEntries(root, now, focusCount);
        java.util.HashMap<String, JSONObject> byId =
                new java.util.HashMap<>();
        for (JSONObject e : entries) {
            String pid = e.optString("planId");
            if (!byId.containsKey(pid)) byId.put(pid, e);
        }
        java.util.ArrayList<View> rows = new java.util.ArrayList<>();
        collectPlanRows(region, rows);
        java.util.HashSet<String> seen = new java.util.HashSet<>();
        for (View row : rows) {
            String tag = String.valueOf(row.getTag());
            String pid = tag.substring("planRow:".length());
            seen.add(pid);
            JSONObject e = byId.get(pid);
            if (e == null) {
                // deleted / no longer today: hide in place, no rebuild
                row.setVisibility(View.GONE);
                continue;
            }
            row.setVisibility(View.VISIBLE);
            fillScheduleRowInPlace(row, e, now);
        }
        // newly surfaced upcoming rows append in place (no rebuild)
        if (region instanceof ViewGroup) {
            for (JSONObject e : entries) {
                String pid = e.optString("planId");
                if (seen.contains(pid)) continue;
                seen.add(pid);
                ((ViewGroup) region).addView(scheduleRow(e, now));
            }
        }
    }

    private void collectPlanRows(View v, java.util.ArrayList<View> out) {
        if (v == null) return;
        Object tag = v.getTag();
        if (tag instanceof String
                && ((String) tag).startsWith("planRow:")) out.add(v);
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++)
                collectPlanRows(g.getChildAt(i), out);
        }
    }

    /** Mutate one schedule row to its fresh state: circle, title
     *  color/strike, meta text, status chip, background, taps.
     *  The row View itself never leaves the hierarchy. */
    private void fillScheduleRowInPlace(final View row, final JSONObject e,
                                        long now) {
        String status = e.optString("status", Store.ST_PENDING);
        boolean pending = Store.ST_PENDING.equals(status);
        boolean skipped = Store.ST_SKIPPED.equals(status);
        final FrameLayout circle =
                (FrameLayout) findTagged(row, "rowCircle");
        TextView title = (TextView) findTagged(row, "rowTitle");
        TextView meta = (TextView) findTagged(row, "rowMeta");
        TextView chip = (TextView) findTagged(row, "rowChip");
        if (circle == null || title == null || meta == null) return;
        View circleHit = findTagged(row, "rowCircleHit");
        if (circleHit != null) circleHit.setOnClickListener(
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        circle.performClick();
                    }
                });
        long due = e.optLong("due");
        boolean overdue = pending && due < now;
        title.setText(e.optString("title"));
        title.setTextColor(pending ? INK : MUTED);
        title.setPaintFlags(pending
                ? title.getPaintFlags()
                        & ~android.graphics.Paint.STRIKE_THRU_TEXT_FLAG
                : title.getPaintFlags()
                        | android.graphics.Paint.STRIKE_THRU_TEXT_FLAG);
        row.setBackground(ripple(pending
                ? (overdue
                        ? outlinedCardBg(dp(20),
                                darkMode ? 0x80FF6961 : 0x59D70015, 1.5f)
                        : cardBg(dp(20)))
                : rounded(SOFT2, dp(20), 0), accentAlpha(0x14)));
        if (pending) {
            final JSONObject plan = e.optJSONObject("plan");
            // keep the just-ticked check if this row was the tapped
            // one and the plan advanced (repeat): circle resets to
            // the next occurrence's empty circle in the same frame.
            popGuard.remove(circle);
            circle.removeAllViews();
            GradientDrawable cd = new GradientDrawable();
            cd.setShape(GradientDrawable.OVAL);
            cd.setColor(CARD);
            cd.setStroke(dp(2), overdue ? RED : TEAL_DEEP);
            circle.setBackground(cd);
            String repeat = plan == null ? "" : Store.repeatLabel(plan);
            String metaBase = (Store.sameDay(due, now) ? ""
                    : Store.sameDay(due, now + 24L * 3600 * 1000) ? "明天 "
                    : Store.fmtDate(due) + " ")
                    + Store.fmtTime(due) + " · ";
            String metaSuffix = ("其他".equals(
                    e.optString("category", "其他")) ? ""
                    : " · " + e.optString("category", "其他"))
                    + ("不重复".equals(repeat) || "仅一次".equals(repeat)
                            || repeat.isEmpty() ? "" : " · " + repeat);
            meta.setText(metaBase + relativeSecText(due, now, false)
                    + metaSuffix);
            meta.setTextColor(overdue ? RED_TEXT : MUTED);
            applySans(meta, overdue);
            rebindLive(3, meta, null, due, metaBase, metaSuffix);
            if (chip != null) chip.setVisibility(View.GONE);
            if (plan != null) {
                circle.setContentDescription(
                        "完成 " + plan.optString("title"));
                circle.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        if (due >= Store.startOfDay(
                                System.currentTimeMillis())
                                + 24L * 3600 * 1000) {
                            toast("还没到时间");
                            return;
                        }
                        popCheck(circle, new Runnable() {
                            @Override public void run() {
                                Scheduler.completePlan(
                                        MainActivity.this,
                                        plan.optString("id"));
                                toast("已完成");
                                updateTodayInPlace();
                            }
                        });
                    }
                });
                row.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        showPlanActions(plan);
                    }
                });
            }
        } else {
            final JSONObject hist = e.optJSONObject("history");
            popGuard.remove(circle);
            circle.removeAllViews();
            GradientDrawable cd = new GradientDrawable();
            cd.setShape(GradientDrawable.OVAL);
            cd.setColor(skipped ? FAINT
                    : (darkMode ? GREEN : GREEN_TEXT));
            circle.setBackground(cd);
            ImageView ck = icon(skipped ? R.drawable.ic_close
                            : R.drawable.ic_check,
                    darkMode && !skipped ? 0xFF0B0B0D : Color.WHITE, 15);
            FrameLayout.LayoutParams ckLp =
                    new FrameLayout.LayoutParams(dp(15), dp(15));
            ckLp.gravity = Gravity.CENTER;
            circle.addView(ck, ckLp);
            circle.setScaleX(1f); circle.setScaleY(1f);
            String metaText = (Store.sameDay(due, now) ? "今天 "
                    : Store.fmtDate(due) + " ")
                    + Store.fmtTime(due) + " · "
                    + e.optString("category", "其他")
                    + (skipped ? " · 已跳过"
                            : " · 完成于 " + Store.fmtTime(
                                    e.optLong("completedAt")));
            meta.setText(metaText);
            meta.setTextColor(FAINT);
            applySans(meta, false);
            rebindLive(-1, meta, null, 0, null, null);
            if (chip != null) {
                chip.setText(skipped ? "已跳过 ▾" : "已完成 ▾");
                chip.setTextColor(skipped ? MUTED : GREEN_TEXT);
                chip.setBackground(ripple(rounded(
                        skipped ? CARD : GREEN_SOFT, dp(16), 0),
                        accentAlpha(0x14)));
                chip.setVisibility(View.VISIBLE);
                chip.setContentDescription(
                        "修改状态 " + e.optString("title"));
                chip.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        if (hist != null) showHistoryStatusSheet(hist);
                    }
                });
            }
            circle.setContentDescription(
                    "修改状态 " + e.optString("title"));
            circle.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (hist != null) showHistoryStatusSheet(hist);
                }
            });
            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    JSONObject plan = hist == null ? null : Store.findPlan(
                            Store.load(MainActivity.this),
                            hist.optString("planId"));
                    if (plan != null) showPlanActions(plan);
                    else if (hist != null) showHistoryStatusSheet(hist);
                }
            });
        }
    }
    private void refreshPlanCardLocal(String id) {
        View card = findTagged(content, "planCard:" + id);
        if (card == null) { updateTodayInPlace(); return; }
        JSONObject plan = Store.findPlan(Store.load(this), id);
        swapViewAnimated(card, plan == null ? null : planCard(plan));
    }
    private void refreshTimerCardLocal(String id) {
        View card = findTagged(content, "timerCard:" + id);
        if (card == null) return;
        JSONObject t = Store.findTimer(Store.load(this), id);
        swapViewAnimated(card, t == null ? null : timerCard(t));
    }
    private void refreshAfterPlanChange(String id) {
        if (findTagged(content, "todayRegion") != null) updateTodayInPlace();
        else refreshPlanCardLocal(id);
    }
    private void refreshAfterTimerChange(String id) {
        refreshTimerCardLocal(id);
    }
    private void refreshAfterHistoryChange(JSONObject h) {
        if (findTagged(content, "todayRegion") != null) {
            updateTodayInPlace();
            return;
        }
        // calendar/history page: swap just that row if we can rebuild
        // it from fresh entries, else pulse it in place.
        View row = findTagged(content, "planRow:" + h.optString("planId"));
        if (row == null) row = findTagged(content, "histRow:" + h.optString("id"));
        if (row == null) return;
        JSONObject root = Store.load(this);
        long now = System.currentTimeMillis();
        for (JSONObject e : Store.scheduleEntriesOnDay(root,
                Store.startOfDay(h.optLong("due")))) {
            JSONObject hist = e.optJSONObject("history");
            if (hist != null && h.optString("id").equals(hist.optString("id"))) {
                swapViewAnimated(row, scheduleRow(e, now));
                return;
            }
        }
        pulseItem(row);
    }
    private View findTagged(View v, String tag) {
        if (v == null || tag == null) return null;
        if (tag.equals(v.getTag())) return v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                View f = findTagged(g.getChildAt(i), tag);
                if (f != null) return f;
            }
        }
        return null;
    }
    /** Item-level settle: only this row/card breathes, rest static. */
    private void pulseItem(View v) {
        // v5.7: deliberately a no-op. The alpha pulse was a flash;
        // state is already shown by the check/text change itself.
    }
    /** Fixed hero slot height, grows a little with the user's
     *  font-size setting so text never clips. Same in every
     *  hero state — that is what stops the jump on completion. */
    private int heroH(int baseDp) {
        android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        float sysFont = dm.density > 0 ? dm.scaledDensity / dm.density : 1f;
        float f = Math.max(1f, fontScalePct / 100f)
                * Math.min(1.3f, Math.max(1f, sysFont));
        return dp(Math.round(baseDp * f));
    }
    private void loadParams(JSONObject root) {
        JSONObject st = Store.settings(root);
        fontScalePct = Store.paramInt(st, "fontScale", 100, 80, 120);
        animSpeedPct = Store.paramInt(st, "animSpeed", 100, 50, 200);
        heatmapWeeks = Store.paramInt(st, "heatmapWeeks", 12, 4, 26);
        densityPct = Store.paramInt(st, "density", 100, 85, 115);
        cornerPct = Store.paramInt(st, "cornerRadius", 100, 50, 150);
        lblDo = Store.labelDo(st);
        lblSnooze = Store.labelSnooze(st);
        lblSkip = Store.labelSkip(st);
    }
    private boolean expenseIncomeMode = false;
    private String expenseCategory = "餐饮";
    private String editExpenseId = null;
    private long countdownDraftDate = 0;
    private String editHabitId = null, editCourseId = null, editCountdownId = null;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        applyPalette();
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        if (!darkMode) {
            getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
                            | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        }
        Scheduler.ensureChannel(this);
        displayedMonth = Calendar.getInstance();
        displayedMonth.set(Calendar.DAY_OF_MONTH, 1);
        selectedDay = Store.startOfDay(System.currentTimeMillis());

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);

        ScrollView scroll = new ScrollView(this);
        pageScroll = scroll;
        scroll.setVerticalScrollBarEnabled(false);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        int sidePad = isLandscape() ? dp(72) : dp(20);
        content.setPadding(sidePad, dp(10), sidePad, dp(128));
        content.setClipToPadding(false);
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        shell = new FrameLayout(this);
        shell.setBackgroundColor(BG);
        shell.addView(ambientBackground(), new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        shell.addView(root, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        // v4.5 floating glass tab bar: content scrolls underneath it
        View nav = buildBottomNav();
        FrameLayout.LayoutParams navLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        navLp.gravity = Gravity.BOTTOM;
        navLp.setMargins(dp(16), 0, dp(16), dp(14));
        shell.addView(nav, navLp);
        buildFab(shell);
        setContentView(shell);
        instance = this;
        if (savedInstanceState != null) {
            currentTab = savedInstanceState.getInt("tab", 0);
            detailReturnTab = savedInstanceState.getInt("detailReturnTab", 19);
            detailPoem = savedInstanceState.getStringArray("detailPoem");
            detailLitKind = savedInstanceState.getString("detailLitKind");
            litSection = savedInstanceState.getInt("litSection", 0);
            previousTab = savedInstanceState.getInt("previousTab", 0);
            detailLitRaw = savedInstanceState.getString("detailLitRaw");
            moduleQuery = savedInstanceState.getString("moduleQuery", "");
            allQuery = savedInstanceState.getString("allQuery", "");
            schedDay = savedInstanceState.getLong("schedDay", 0);
            calViewMode = savedInstanceState.getInt("calViewMode", 1);
            selectedDay = savedInstanceState.getLong("selectedDay", selectedDay);
            healthDay = savedInstanceState.getLong("healthDay", 0);
            long dm = savedInstanceState.getLong("displayedMonth", 0);
            if (dm > 0) displayedMonth.setTimeInMillis(dm);
            rebuildNav(false);
        }

        applyOpenTabIntent(getIntent());
        requestNotificationPermissionIfNeeded();
        Scheduler.rescheduleAll(this);
        render();
        // optional GitHub sync (off by default): pull on open
        JSONObject syncCfg = Store.loadSyncConfig(this);
        if (GitHubSync.isConfigured(syncCfg)
                && syncCfg.optBoolean("autoPull", true)) {
            syncNow(false);
        }
    }

    /** Desktop-widget deep link: openTab extra selects the page. */
    private void applyOpenTabIntent(android.content.Intent intent) {
        if (intent == null) return;
        int tab = intent.getIntExtra("openTab", -1);
        if (tab == 0 || tab == 4 || tab == 1 || tab == 10 || tab == 11
                || tab == 14) currentTab = tab;
    }

    @Override
    protected void onNewIntent(android.content.Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        int before = currentTab;
        applyOpenTabIntent(intent);
        if (currentTab != before) { rebuildNav(false); render(); }
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("tab", currentTab);
        out.putInt("detailReturnTab", detailReturnTab);
        if (detailPoem != null) out.putStringArray("detailPoem", detailPoem);
        out.putString("detailLitKind", detailLitKind);
        out.putInt("litSection", litSection);
        out.putInt("previousTab", previousTab);
        out.putString("detailLitRaw", detailLitRaw);
        out.putString("moduleQuery", moduleQuery);
        out.putString("allQuery", allQuery);
        out.putLong("schedDay", schedDay);
        out.putInt("calViewMode", calViewMode);
        out.putLong("selectedDay", selectedDay);
        out.putLong("healthDay", healthDay);
        if (displayedMonth != null)
            out.putLong("displayedMonth", displayedMonth.getTimeInMillis());
    }

    @Override
    protected void onDestroy() {
        stopLiveTick();
        liveBindings.clear();
        if (instance == this) instance = null;
        super.onDestroy();
    }

    /** Called by ReminderReceiver when a reminder fires. If the app is in
     *  the foreground, show a dismissible in-app banner instead of taking
     *  over the screen. Returns true when handled in-app. */
    public static boolean deliverReminderInApp() {
        MainActivity a = instance;
        if (a == null || !a.resumed) return false;
        a.mainHandler.post(new Runnable() {
            @Override public void run() {
                if (a.resumed) a.showReminderBanner(); // overlay only; no page rebuild
            }
        });
        return true;
    }

    // v3.3 IA: five fixed root tabs. 0今日 4规划 23专注 24记录 25全部.
    private boolean isRootTab(int tab) {
        return tab == 0 || tab == 4 || tab == 23 || tab == 24 || tab == 25;
    }
    private int rootTabOf(int tab) {
        if (isRootTab(tab)) return tab;
        if (tab == 1 || tab == 10 || tab == 14) return 4;              // 规划域
        if (tab == 11 || tab == 12 || tab == 9 || tab == 7) return 23; // 专注域
        if (tab == 8 || tab == 16 || tab == 13 || tab == 15
                || tab == 5 || tab == 6) return 24;                    // 记录域
        return 25; // 文学/设置/开发等经「全部」进入
    }

    @Override
    public void onBackPressed() {
        if (hideBannerForNow()) return;
        if (!navStack.isEmpty()) {
            pageAnimDir = -1; navPop = true;
            switchTab(navStack.remove(navStack.size() - 1)); return;
        }
        if (currentTab == 21 || currentTab == 22) {
            pageAnimDir = -1; switchTab(detailReturnTab); return;
        }
        if (!isRootTab(currentTab)) { switchTab(rootTabOf(currentTab)); return; }
        if (currentTab != 0) { switchTab(0); return; }
        super.onBackPressed();
    }

    private void goBackPage() {
        if (!navStack.isEmpty()) {
            pageAnimDir = -1; navPop = true;
            switchTab(navStack.remove(navStack.size() - 1)); return;
        }
        if (currentTab == 21 || currentTab == 22) {
            pageAnimDir = -1; switchTab(detailReturnTab); return;
        }
        switchTab(rootTabOf(currentTab));
    }

    @Override
    public boolean dispatchTouchEvent(android.view.MotionEvent ev) {
        int action = ev.getActionMasked();
        if (action == android.view.MotionEvent.ACTION_DOWN) {
            touchDownX = ev.getX();
            touchDownY = ev.getY();
            edgeSwipeTracking = false;
        } else if (action == android.view.MotionEvent.ACTION_UP
                || action == android.view.MotionEvent.ACTION_CANCEL) {
            edgeSwipeTracking = false;
        }
        return super.dispatchTouchEvent(ev);
    }

    @Override
    protected void onPause() {
        resumed = false;
        stopLiveTick();
        super.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
        if (content == null) return;
        String before = paletteSignature;
        applyPalette();
        if (!before.equals(paletteSignature)) {
            recreate();
            return;
        }
        render();
        scheduleLiveTick();
        showReminderBanner();
        restoreReminderDock();
    }

    private void requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIF);
        }
    }

    // v3.3: ONE fixed bottom tab bar for the whole app (designer spec):
    // 今日 | 规划 | 专注 | 记录 | 全部. Equal width, attached full-width,
    // hairline top, never changes shape; creation lives on the FAB.
    private View buildBottomNav() {
        navHost = new FrameLayout(this);
        rebuildNav(false);
        return navHost;
    }

    private void rebuildNav(boolean animate) {
        if (navHost == null) return;
        navHost.removeAllViews();
        for (int i = 0; i < tabViews.length; i++) {
            tabViews[i] = null; tabIcons[i] = null; tabLabels[i] = null; tabPills[i] = null;
        }
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(6), dp(6), dp(6), dp(6));
        bar.setBackground(glassBg(dp(34)));
        bar.setElevation(dpf(14f));
        if (Build.VERSION.SDK_INT >= 28)
            bar.setOutlineSpotShadowColor(accentAlpha(0x66));
        Object[][] slots = {
                {"今日", "\ue9b2", 0},       // home
                {"规划", "\uebcc", 4},       // calendar_month
                {"专注", "\ue425", 23},      // timer
                {"记录", "\uf097", 24},      // edit
                {"全部", "\ue9b0", 25}};     // grid_view
        for (Object[] slot : slots) {
            final String name = (String) slot[0];
            final int action = (Integer) slot[2];
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER);
            // v5.1: flow layout (icon above label), never absolute
            // positioning — the old FrameLayout let the glyph overlap
            // the label text.
            LinearLayout pill = new LinearLayout(this);
            pill.setOrientation(LinearLayout.VERTICAL);
            pill.setGravity(Gravity.CENTER);
            pill.setPadding(dp(2), dp(5), dp(2), dp(4));
            TextView iv = symbolIcon((String) slot[1], FAINT, 23);
            pill.addView(iv, new LinearLayout.LayoutParams(dp(26), dp(26)));
            TextView label = tv(name, 11, FAINT, false);
            label.setGravity(Gravity.CENTER);
            label.setSingleLine(true);
            label.setIncludeFontPadding(false);
            label.setPadding(0, dp(1), 0, 0);
            pill.addView(label, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
            item.addView(pill, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
            feedback(item);
            item.setContentDescription(name);
            item.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { switchTab(action); }
            });
            tabViews[action] = item; tabIcons[action] = iv;
            tabLabels[action] = label; tabPills[action] = pill;
            bar.addView(item, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        navHost.addView(bar, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        refreshNav(false);
        if (animate) {
            bar.setAlpha(0f);
            bar.animate().alpha(1f).setDuration(dur(240))
                    .setInterpolator(EASE_OUT).start();
        }
    }

    /** Global create FAB (Things-style, bottom-right above the tab bar).
     *  Shown on the four working tab homes only; opens a create sheet. */
    private void buildFab(FrameLayout shell) {
        fabBtn = new FrameLayout(this);
        fabBtn.setBackground(ripple(accentGradient(dp(28)), 0x33FFFFFF));
        fabBtn.setElevation(dpf(12f));
        if (Build.VERSION.SDK_INT >= 28)
            fabBtn.setOutlineSpotShadowColor(accentAlpha(0x99));
        TextView iv = symbolIcon("\ue145", ON_ACCENT, 30); // add
        FrameLayout.LayoutParams ivLp = new FrameLayout.LayoutParams(dp(32), dp(32));
        ivLp.gravity = Gravity.CENTER;
        fabBtn.addView(iv, ivLp);
        feedback(fabBtn);
        fabBtn.setContentDescription("新建");
        fabBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                // contextual create: module list pages open their own
                // add sheet directly; roots open the create menu
                if (currentTab == 1) {
                    showPlanEditor(null, selectedDay);
                } else if (currentTab == 10) {
                    showTimerDialog(null, 0);
                } else if (currentTab == 6 || currentTab == 7 || currentTab == 11
                        || currentTab == 13 || currentTab == 14
                        || currentTab == 15) {
                    pendingOpenForm = true;
                    render();
                } else showCreateSheet();
            }
        });
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(56), dp(56));
        lp.gravity = Gravity.BOTTOM | Gravity.END;
        lp.setMargins(0, 0, dp(20), dp(96));
        shell.addView(fabBtn, lp);
    }

    /** v3.4: modern quick-create sheet — iOS share-sheet style 3-col grid,
     *  small tinted icon tiles + caption, staggered entrance. Replaces the
     *  old large-icon vertical list. */
    private void showCreateSheet() {
        if (fabBtn != null) fabBtn.animate().rotation(45f)
                .setDuration(dur(260)).setInterpolator(EASE_OUT).start();
        final Dialog dialog = bottomSheet();
        dialog.setOnDismissListener(new android.content.DialogInterface.OnDismissListener() {
            @Override public void onDismiss(android.content.DialogInterface d) {
                if (fabBtn != null) fabBtn.animate().rotation(0f)
                        .setDuration(dur(220)).setInterpolator(EASE_OUT).start();
            }
        });
        LinearLayout sheet = sheetLayout(dialog);
        TextView title = tv("新建", 20, INK, true);
        title.setPadding(dp(2), 0, dp(2), dp(2));
        sheet.addView(title);
        TextView sub = tv("", 13, MUTED, false);
        sub.setPadding(dp(2), 0, dp(2), dp(16));
        sheet.addView(sub);
        Object[][] items = {
                {"规划", "\uef85", 0},        // calendar_add_on
                {"快捷提醒", "\ue7f5", 10},   // notifications
                {"记一笔账", "\ue850", 13},   // account_balance_wallet
                {"随手记", "\uf1fc", 15},     // sticky_note_2
                {"倒数日", "\uea5b", 14},     // hourglass_top
                {"习惯打卡", "\ue2e6", 11}};  // task_alt
        LinearLayout gridRow = null;
        for (int i = 0; i < items.length; i++) {
            if (i % 3 == 0) {
                gridRow = new LinearLayout(this);
                gridRow.setOrientation(LinearLayout.HORIZONTAL);
                sheet.addView(gridRow);
            }
            final Object[] it = items[i];
            final int act = (Integer) it[2];
            LinearLayout cell = new LinearLayout(this);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER_HORIZONTAL);
            cell.setPadding(dp(4), dp(14), dp(4), dp(14));
            cell.setMinimumHeight(dp(96));
            cell.setBackground(ripple(rounded(SOFT2, dp(18), 0), accentAlpha(0x1A)));
            int color = moduleIconColor(act == 0 ? 4 : act);
            FrameLayout tile = new FrameLayout(this);
            tile.setBackground(rounded((color & 0x00FFFFFF) | 0x24000000, dp(15), 0));
            TextView iv = symbolIcon((String) it[1],
                    darkenForContrast(color, CARD, 3.1), 24);
            FrameLayout.LayoutParams ivLp = new FrameLayout.LayoutParams(dp(28), dp(28));
            ivLp.gravity = Gravity.CENTER;
            tile.addView(iv, ivLp);
            cell.addView(tile, new LinearLayout.LayoutParams(dp(48), dp(48)));
            TextView label = tv((String) it[0], 13, INK, false);
            label.setGravity(Gravity.CENTER);
            label.setMaxLines(1);
            label.setPadding(0, dp(8), 0, 0);
            cell.addView(label);
            LinearLayout.LayoutParams cellLp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            cellLp.setMargins(i % 3 == 0 ? 0 : dp(10), 0, 0, dp(10));
            cell.setLayoutParams(cellLp);
            feedback(cell);
            cell.setContentDescription("新建" + it[0]);
            cell.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    dialog.dismiss();
                    if (act == 0) showPlanEditor(null);
                    else {
                        if (act == 11 || act == 14 || act == 13 || act == 15)
                            pendingOpenForm = true;
                        switchTab(act);
                    }
                }
            });
            gridRow.addView(cell);
            // staggered entrance (Emil/GSAP: short, ease-out, capped)
            cell.setAlpha(0f);
            cell.setTranslationY(dp(10));
            cell.animate().alpha(1f).translationY(0)
                    .setStartDelay(dur(40 + i * 28))
                    .setDuration(dur(240)).setInterpolator(EASE_OUT).start();
        }
        showSheet(dialog, sheet);
    }

    private void refreshNav(boolean animate) {
        int root = rootTabOf(currentTab);
        for (int i = 0; i < tabViews.length; i++) {
            if (tabViews[i] == null) continue;
            boolean active = i == root;
            tabIcons[i].setTextColor(active ? ON_ACCENT : FAINT);
            tabLabels[i].setTextColor(active ? ON_ACCENT : FAINT);
            applySans(tabLabels[i], active);
            tabPills[i].setBackground(active ? accentGradient(dp(28)) : null);
            tabPills[i].setElevation(active ? dpf(6f) : 0);
            tabViews[i].setSelected(active);
            if (Build.VERSION.SDK_INT >= 30)
                tabViews[i].setStateDescription(active ? "已选中" : null);
            if (animate && active) {
                tabPills[i].setScaleX(0.82f); tabPills[i].setScaleY(0.82f);
                tabPills[i].setAlpha(0.5f);
                tabPills[i].animate().scaleX(1f).scaleY(1f).alpha(1f)
                        .setDuration(dur(340))
                        .setInterpolator(SPRING).start();
            }
        }
    }

    // ---------- rendering dispatch ----------

    private void switchTab(int tab) {
        if (tab == currentTab && !firstRender) {
            if (pageScroll != null) pageScroll.smoothScrollTo(0, 0);
            return;
        }
        if (tab != currentTab) previousTab = currentTab;
        if (!navPop) {
            if (isRootTab(tab)) navStack.clear();
            else if (tab != currentTab) {
                navStack.add(currentTab);
                if (navStack.size() > 12) navStack.remove(0);
            }
        }
        navPop = false;
        currentTab = tab;
        render();
    }

    private void render() {
        if (fabBtn != null) fabBtn.setContentDescription(
                currentTab == 1 ? "新建规划"
                        : currentTab == 10 ? "新建快捷提醒" : "新建");
        if (fabBtn != null) {
            boolean showFab = (currentTab == 0 || currentTab == 4 || currentTab == 1
                    || currentTab == 10 || currentTab == 14
                    || currentTab == 23 || currentTab == 24
                    || currentTab == 6 || currentTab == 7
                    || currentTab == 11 || currentTab == 13
                    || currentTab == 15 || currentTab == 25);
            if (showFab && fabBtn.getVisibility() != View.VISIBLE) {
                fabBtn.setVisibility(View.VISIBLE);
                fabBtn.setAlpha(0f); fabBtn.setScaleX(0.7f); fabBtn.setScaleY(0.7f);
                fabBtn.animate().alpha(1f).scaleX(1f).scaleY(1f)
                        .setStartDelay(dur(40)).setDuration(dur(300))
                        .setInterpolator(SPRING).start();
            } else if (!showFab && fabBtn.getVisibility() == View.VISIBLE) {
                final View fab = fabBtn;
                fab.animate().alpha(0f).scaleX(0.7f).scaleY(0.7f)
                        .setDuration(dur(160)).setInterpolator(EASE_IN)
                        .withEndAction(new Runnable() {
                            @Override public void run() {
                                fab.setVisibility(View.GONE);
                                fab.setAlpha(1f); fab.setScaleX(1f); fab.setScaleY(1f);
                            }
                        }).start();
            }
        }
        boolean tabChanged = currentTab != lastRenderedTab;
        if (!tabChanged && !firstRender) pageAnimDir = 0;
        refreshNav(tabChanged);
        content.removeAllViews();
        JSONObject root = Store.load(this);
        loadParams(root);
        if (currentTab == 0) renderToday(root);
        else if (currentTab == 1) renderCalendarStats(root);
        else if (currentTab == 2) renderToday(root); // legacy id, hub removed in v1.9
        else if (currentTab == 4) renderAll(root);
        else if (currentTab == 5) renderHealth(root);
        else if (currentTab == 6) renderGym(root);
        else if (currentTab == 7) renderStudy(root);
        else if (currentTab == 8) renderDiary(root);
        else if (currentTab == 9) renderFocusTimer(root);
        else if (currentTab == 10) renderTimers(root);
        else if (currentTab == 11) renderHabits(root);
        else if (currentTab == 12) renderPomodoro(root);
        else if (currentTab == 13) renderMoney(root);
        else if (currentTab == 14) renderCountdowns(root);
        else if (currentTab == 15) renderNotes(root);
        else if (currentTab == 16) renderWeekly(root);
        else if (currentTab == 23) renderHub(root, 1, "专注", null);
        else if (currentTab == 24) renderHub(root, 2, "记录", null);
        else if (currentTab == 25) renderAllModules(root);
        else if (currentTab == 19) renderPoetry(root);
        else if (currentTab == 20) renderLiterature(root);
        else if (currentTab == 21) renderPoemDetail(root);
        else if (currentTab == 22) renderLitDetail(root);
        else if (currentTab == 17 && Store.devUnlocked(Store.settings(root))) renderDevParams(root);
        else if (currentTab == 18 && Store.devUnlocked(Store.settings(root))) renderDevTools(root);
        else renderSettings(root);
        lastRenderedTab = currentTab;
        if (pendingSlideView != null && pendingSlideDir != 0) {
            final View slide = pendingSlideView;
            slide.setAlpha(0.25f);
            slide.setTranslationX(pendingSlideDir * dp(36));
            slide.animate().alpha(1f).translationX(0).setDuration(dur(280))
                    .setInterpolator(EASE_OUT)
                    .start();
        }
        pendingSlideView = null;
        pendingSlideDir = 0;
        monthAnimDir = 0;
        if (tabChanged || firstRender) {
            pendingItemAnimTag = null;
            if (pageScroll != null) pageScroll.scrollTo(0, 0);
            animateContentIn();
        } else if (pendingItemAnimTag != null) {
            pulseItem(findTagged(content, pendingItemAnimTag));
            pendingItemAnimTag = null;
        }
        firstRender = false;
        if (searchFocusPending) {
            searchFocusPending = false;
            content.post(new Runnable() {
                @Override public void run() { refocusSearch(content); }
            });
        }
        scheduleAutoPushCheck();
    }

    /** Debounced auto-push: after data changes (render follows most
     *  mutations), push to GitHub if enabled and local data diverged. */
    private void scheduleAutoPushCheck() {
        JSONObject cfg = Store.loadSyncConfig(this);
        if (!GitHubSync.isConfigured(cfg) || !cfg.optBoolean("autoPush", true)) return;
        if (Store.syncAutoBlocked(cfg, System.currentTimeMillis())) return;
        if (pendingAutoPush != null) mainHandler.removeCallbacks(pendingAutoPush);
        pendingAutoPush = new Runnable() {
            @Override public void run() {
                JSONObject c = Store.loadSyncConfig(MainActivity.this);
                if (!GitHubSync.isConfigured(c)
                        || !c.optBoolean("autoPush", true) || syncing) return;
                String localHash = Store.dataHash(Store.load(MainActivity.this));
                if (!localHash.equals(c.optString("baseLocalHash", ""))) {
                    syncNow(false);
                }
            }
        };
        mainHandler.postDelayed(pendingAutoPush, 3000);
    }

    private boolean refocusSearch(View v) {
        if (v instanceof EditText) {
            EditText e = (EditText) v;
            CharSequence hint = e.getHint();
            if (hint != null && hint.toString().startsWith("搜")) {
                e.requestFocus();
                e.setSelection(e.getText().length());
                return true;
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                if (refocusSearch(g.getChildAt(i))) return true;
            }
        }
        return false;
    }

    /** Apple-style entrance: ease-out cubic, gentle rise/slide, capped stagger.
     *  Detail pages push in from the right, back pops from the left. */
    private void animateContentIn() {
        int count = Math.min(content.getChildCount(), 12);
        // Stagger as a capped total amount (GSAP stagger:{amount}), not a
        // fixed per-item step: long lists cascade within the same 120ms
        // window instead of items 5+ all starting simultaneously.
        float step = count > 1 ? Math.min(24f, 90f / (count - 1)) : 0f;
        int dir = pageAnimDir; pageAnimDir = 0;
        for (int i = 0; i < count; i++) {
            View child = content.getChildAt(i);
            child.animate().cancel();
            child.setAlpha(0f);
            child.setTranslationY(dir == 0 ? dp(16) : dp(4));
            child.setScaleX(0.992f); child.setScaleY(0.992f);
            child.setTranslationX(dir == 0 ? 0 : dir * dp(28));
            child.animate().alpha(1f).translationY(0).translationX(0)
                    .scaleX(1f).scaleY(1f)
                    .setDuration(dur(320))
                    .setStartDelay(dur(Math.round(i * step)))
                    .setInterpolator(EASE_OUT)
                    .start();
        }
    }
    private String greeting() {
        int h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        if (h < 6) return "夜深了";
        if (h < 9) return "早上好";
        if (h < 12) return "上午好";
        if (h < 14) return "中午好";
        if (h < 18) return "下午好";
        if (h < 23) return "晚上好";
        return "夜深了";
    }

    // ---------- 今日 ----------

    private void renderToday(JSONObject root) {
        long now = System.currentTimeMillis();
        long startToday = Store.startOfDay(now);
        long endToday = startToday + 24L * 3600 * 1000;

        List<JSONObject> todayPending = new ArrayList<>();
        List<JSONObject> upcoming = new ArrayList<>();
        for (JSONObject plan : Store.sortedPlans(root)) {
            if (Store.isSkippedState(plan)) continue;
            if (plan.optLong("due") < endToday) todayPending.add(plan);
            else upcoming.add(plan);
        }
        List<JSONObject> focus = Store.todayFocusList(root, now,
                Store.paramInt(Store.settings(root), "todayFocusCount", 5, 3, 10));
        int upcomingShown = Math.max(0, focus.size() - todayPending.size());
        int overdueCount = 0;
        for (JSONObject plan : todayPending) if (plan.optLong("due") < now) overdueCount++;

        int focusCount = Store.paramInt(Store.settings(root), "todayFocusCount", 5, 3, 10);
        List<JSONObject> todayEntries = Store.todayScheduleEntries(root, now, focusCount);
        int doneToday = 0, skippedToday = 0;
        for (JSONObject e : Store.scheduleEntriesOnDay(root, startToday)) {
            long ed = e.optLong("due");
            if (ed < startToday || ed >= endToday) continue;
            if (Store.ST_DONE.equals(e.optString("status"))) doneToday++;
            else if (Store.ST_SKIPPED.equals(e.optString("status"))) skippedToday++;
        }
        int processedToday = doneToday + skippedToday;
        int todayPendingCount = 0;
        for (JSONObject plan : todayPending) {
            if (plan.optLong("due") >= startToday) todayPendingCount++;
        }
        int totalToday = processedToday + todayPendingCount;
        float progress = totalToday == 0 ? 0f : (float) doneToday / totalToday;

        // ---- date title (reference layout) ----
        Calendar calNow = Calendar.getInstance();
        TextView dateTitle = tv((calNow.get(Calendar.MONTH) + 1) + "月"
                + calNow.get(Calendar.DAY_OF_MONTH) + "日 "
                + Store.weekdayName(Store.dowMon1(calNow)), 34, INK, true);
        dateTitle.setPadding(dp(2), dp(4), 0, 0);
        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        titleRow.addView(dateTitle, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        FrameLayout gear = new FrameLayout(this);
        gear.setBackground(ripple(glassBg(dp(24)), accentAlpha(0x14)));
        gear.setElevation(dpf(4f));
        ImageView gearIcon = icon(R.drawable.ic_settings, MUTED, 21);
        FrameLayout.LayoutParams gearLp = new FrameLayout.LayoutParams(dp(21), dp(21));
        gearLp.gravity = Gravity.CENTER;
        gear.addView(gearIcon, gearLp);
        feedback(gear);
        gear.setContentDescription("设置");
        gear.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { switchTab(3); }
        });
        titleRow.addView(gear, new LinearLayout.LayoutParams(dp(48), dp(48)));
        content.addView(titleRow);
        content.addView(buildTodayRegion(root));
        View poemToday = poemCardToday(root, now);
        View philoToday = philoCardToday(root, now);
        addPinnedCountdown(root, now);
        addHabitRowToday(root, now);
        content.addView(poemToday);
        content.addView(philoToday);
        addWorkbenchOverview(root, progress, focus, now);

        content.addView(sectionTitle("快捷提醒"));
        LinearLayout chips = new LinearLayout(this);
        chips.setOrientation(LinearLayout.HORIZONTAL);
        addTimerChip(chips, R.drawable.ic_drop, "喝水", "30 分钟", "喝水", 30);
        addTimerChip(chips, R.drawable.ic_activity, "活动", "1 小时", "起来活动一下", 60);
        addTimerChip(chips, R.drawable.ic_eye, "护眼", "2 小时", "休息眼睛", 120);
        addTimerChip(chips, R.drawable.ic_timer, "自定义", "任意时长", null, 0);
        content.addView(chips);
        List<JSONObject> timers = Store.sortedTimers(root);
        if (!timers.isEmpty()) {
            content.addView(spacer(12));
            for (JSONObject t : timers) content.addView(timerCard(t));
        }
    }


    /** v5.4: hero + schedule as one tagged region so completion
     *  can refresh ONLY this block (see refreshTodayRegion). */
    private View buildTodayRegion(final JSONObject root) {
        final long now = System.currentTimeMillis();
        long startToday = Store.startOfDay(now);
        long endToday = startToday + 24L * 3600 * 1000;
        List<JSONObject> todayPending = new ArrayList<>();
        List<JSONObject> upcoming = new ArrayList<>();
        for (JSONObject plan : Store.sortedPlans(root)) {
            if (Store.isSkippedState(plan)) continue;
            if (plan.optLong("due") < endToday) todayPending.add(plan);
            else upcoming.add(plan);
        }
        List<JSONObject> focus = Store.todayFocusList(root, now,
                Store.paramInt(Store.settings(root), "todayFocusCount", 5, 3, 10));
        int overdueCount = 0;
        for (JSONObject plan : todayPending) if (plan.optLong("due") < now) overdueCount++;
        int focusCount = Store.paramInt(Store.settings(root), "todayFocusCount", 5, 3, 10);
        List<JSONObject> todayEntries = Store.todayScheduleEntries(root, now, focusCount);
        int doneToday = 0, skippedToday = 0;
        for (JSONObject e : Store.scheduleEntriesOnDay(root, startToday)) {
            long ed = e.optLong("due");
            if (ed < startToday || ed >= endToday) continue;
            if (Store.ST_DONE.equals(e.optString("status"))) doneToday++;
            else if (Store.ST_SKIPPED.equals(e.optString("status"))) skippedToday++;
        }
        int processedToday = doneToday + skippedToday;
        int todayPendingCount = 0;
        for (JSONObject plan : todayPending) {
            if (plan.optLong("due") >= startToday) todayPendingCount++;
        }
        int totalToday = processedToday + todayPendingCount;
        LinearLayout region = new LinearLayout(this);
        region.setOrientation(LinearLayout.VERTICAL);
        region.setTag("todayRegion");
        String subText = greeting() + "，" + Store.displayName(Store.settings(root))
                + (todayPendingCount == 0 && overdueCount == 0 ? " · 今天没有待办"
                        : " · 今天还有 " + todayPendingCount + " 件事"
                        + (overdueCount > 0 ? " · 还没做 " + overdueCount : ""));
        TextView greetSub = tv(subText, 13, MUTED, false);
        greetSub.setTag("todayGreet");
        greetSub.setMaxLines(1);
        greetSub.setEllipsize(android.text.TextUtils.TruncateAt.END);
        greetSub.setPadding(dp(2), dp(2), 0, dp(12));
        region.addView(greetSub);


        // ---- hero card v3.1: compact, after user reference card ----
        // Top small label + white pill, one-line title, big countdown
        // number with next items at right, task-block timeline below.
        // Light cyan with fine wave-contour texture (not deep, not flat).
        FrameLayout heroWrap = new FrameLayout(this);
        heroWrap.setTag("heroCard");
        heroWrap.addView(heroBackground(), new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setPadding(dp(20), dp(16), dp(20), dp(10));
        heroWrap.setElevation(dpf(14f));
        if (Build.VERSION.SDK_INT >= 28)
            heroWrap.setOutlineSpotShadowColor(accentAlpha(0x80));
        final int heroInk = darkMode ? Color.WHITE : INK;
        final int heroSub = darkMode ? 0xE6FFFFFF : 0xFF2B2B2E;
        if (!todayPending.isEmpty() && !focus.isEmpty()) {
            final JSONObject cur = focus.get(0);
            long due = cur.optLong("due");
            boolean isCurrent = due <= now;
            String dayPrefix = Store.sameDay(due, now) ? ""
                    : Store.sameDay(due, now + 24L * 3600 * 1000) ? "明天 "
                    : Store.fmtDate(due) + " ";
            String cat = cur.optString("category", "其他");
            LinearLayout topRow = new LinearLayout(this);
            topRow.setOrientation(LinearLayout.HORIZONTAL);
            topRow.setGravity(Gravity.CENTER_VERTICAL);
            TextView slot = tv((isCurrent ? "进行中，" : "下一件，") + dayPrefix
                    + Store.fmtTime(due)
                    + ("其他".equals(cat) ? "" : " · " + cat),
                    12.5f, heroSub, false);
            slot.setMaxLines(1);
            slot.setTag("heroSlot");
            slot.setEllipsize(android.text.TextUtils.TruncateAt.END);
            topRow.addView(slot, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView doneBtn = heroPill("✓ 完成");
            doneBtn.setTag("heroPill");
            doneBtn.setContentDescription("完成 " + cur.optString("title"));
            doneBtn.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (actionGuard("hero")) return;
                    Scheduler.completePlan(MainActivity.this, cur.optString("id"));
                    toast("已完成");
                    renderAnimatedItem("heroCard");
                }
            });
            topRow.addView(doneBtn);
            hero.addView(topRow, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(48)));
            hero.addView(heroTitleView(cur.optString("title"), heroInk));
            long diffSec = (due - now) / 1000;
            LinearLayout midRow = new LinearLayout(this);
            midRow.setOrientation(LinearLayout.HORIZONTAL);
            midRow.setGravity(Gravity.CENTER_VERTICAL);
            midRow.setPadding(0, dp(4), 0, 0);
            LinearLayout countCol = new LinearLayout(this);
            countCol.setOrientation(LinearLayout.VERTICAL);
            String[] remainText = heroRemainText(due, now);
            TextView remainLabel = tv(remainText[0], 12.5f, heroSub, false);
            remainLabel.setTag("heroRemainLabel");
            remainLabel.setPadding(0, 0, 0, 0);
            countCol.addView(remainLabel);
            // v5.6: seconds tick live, in words — 已过37分02秒 /
            // 还有 37分02秒. Fixed size per magnitude so the
            // ticking digits never resize the card.
            String bigNum = remainText[1];
            TextView remainTv = tv(bigNum, 30, heroInk, true);
            remainTv.setTag("heroBig");
            long absSec = Math.abs(diffSec);
            remainTv.setTextSize((absSec >= 86400 ? 27f
                    : absSec >= 3600 ? 31f
                    : diffSec < 0 ? 34f : 40f)
                    * fontScalePct / 100f);
            remainTv.setFontFeatureSettings("tnum");
            bindLive(0, remainTv, remainLabel, due, null);
            remainTv.setLetterSpacing(-0.02f);
            remainTv.setIncludeFontPadding(false);
            remainTv.setPadding(0, dp(1), 0, 0);
            remainTv.setMaxLines(1);
            countCol.addView(remainTv);
            midRow.addView(countCol, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            hero.addView(midRow, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, heroH(76)));
            // v5.0: framed multi-plan box — hero is not one plan only;
            // the next ones sit in their own outlined box, each row
            // recognizable (time + title + category) and tappable.
            View nextBox = heroNextBox(focus, 1, todayPending.size() + upcoming.size() - 1, now, heroInk, heroSub, "没有了，今天就这一件");
            if (nextBox != null) hero.addView(nextBox);
            feedback(heroWrap);
            heroWrap.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { showPlanActions(cur); }
            });
        } else if (totalToday == 0 && upcoming.isEmpty()
                && todayPending.isEmpty()) {
            // v5.8 (user screenshot: ugly): truly no arrangement =
            // one line + new button only. No giant "0 件", no empty
            // next box with two "没有了" rows. Timeline below stays.
            // Has/done states below keep the equal-height skeleton.
            LinearLayout topRow = new LinearLayout(this);
            topRow.setOrientation(LinearLayout.HORIZONTAL);
            topRow.setGravity(Gravity.CENTER_VERTICAL);
            Calendar todayCal = Store.cal(now);
            TextView slot = tv((todayCal.get(Calendar.MONTH) + 1) + "月"
                    + todayCal.get(Calendar.DAY_OF_MONTH) + "日 · "
                    + Store.weekdayName(Store.dowMon1(todayCal)),
                    12.5f, heroSub, false);
            slot.setMaxLines(1);
            slot.setTag("heroSlot");
            topRow.addView(slot, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView newBtn = heroPill("＋ 新建");
            newBtn.setTag("heroPill");
            newBtn.setContentDescription("新建规划");
            newBtn.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { showPlanEditor(null); }
            });
            topRow.addView(newBtn);
            hero.addView(topRow, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(48)));
            hero.addView(heroTitleView("安排点什么吧", heroInk));
            feedback(heroWrap);
            heroWrap.setContentDescription("新建规划");
            heroWrap.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { showPlanEditor(null); }
            });
        } else {
            // All-done / upcoming-only: same skeleton as has-state
            // (equal height, completion never jumps), no giant pill,
            // title full-width on one line (never wraps).
            LinearLayout topRow = new LinearLayout(this);
            topRow.setOrientation(LinearLayout.HORIZONTAL);
            topRow.setGravity(Gravity.CENTER_VERTICAL);
            TextView slot = tv(totalToday > 0 ? "今天 · 已完成" : "今天 · 还没有安排",
                    12.5f, heroSub, false);
            slot.setMaxLines(1);
            slot.setTag("heroSlot");
            topRow.addView(slot, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView newBtn = heroPill("＋ 新建");
            newBtn.setTag("heroPill");
            newBtn.setContentDescription("新建规划");
            newBtn.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { showPlanEditor(null); }
            });
            topRow.addView(newBtn);
            hero.addView(topRow, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(48)));
            hero.addView(heroTitleView(totalToday > 0
                    ? (doneToday == 0 ? "今天已处理完" : "今天都完成了")
                    : "今天还没有安排", heroInk));
            LinearLayout midRow = new LinearLayout(this);
            midRow.setOrientation(LinearLayout.HORIZONTAL);
            midRow.setGravity(Gravity.CENTER_VERTICAL);
            midRow.setPadding(0, dp(4), 0, 0);
            LinearLayout countCol = new LinearLayout(this);
            countCol.setOrientation(LinearLayout.VERTICAL);
            TextView summary = tv(totalToday > 0
                    ? "完成 " + doneToday
                    + (skippedToday > 0 ? " · 跳过 " + skippedToday : "")
                    + " · 共 " + totalToday + " 件"
                    : "接下来", 12.5f, heroSub, false);
            summary.setTag("heroRemainLabel");
            summary.setPadding(0, 0, 0, 0);
            summary.setMaxLines(1);
            summary.setEllipsize(android.text.TextUtils.TruncateAt.END);
            countCol.addView(summary);
            TextView bigTv = tv(totalToday > 0
                    ? doneToday + " / " + totalToday
                    : upcoming.size() + " 件", 30, heroInk, true);
            bigTv.setTag("heroBig");
            bigTv.setTextSize(42f * fontScalePct / 100f);
            bigTv.setLetterSpacing(-0.02f);
            bigTv.setIncludeFontPadding(false);
            bigTv.setPadding(0, dp(1), 0, 0);
            bigTv.setMaxLines(1);
            countCol.addView(bigTv);
            midRow.addView(countCol, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            hero.addView(midRow, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, heroH(76)));
            View nextBox = heroNextBox(upcoming, 0, upcoming.size(), now, heroInk, heroSub, "没有了");
            if (nextBox != null) hero.addView(nextBox);
            feedback(heroWrap);
            heroWrap.setContentDescription("新建规划");
            heroWrap.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { showPlanEditor(null); }
            });
        }
        // v4.2: timeline is ALWAYS visible (user: it must not vanish).
        // Previously gated on !heroDayEntries.isEmpty(), so on a day
        // with no entries the whole axis disappeared.
        heroTimelineEntries.clear();
        heroTimelineEntries.addAll(
                Store.scheduleEntriesOnDay(root, startToday));
        hero.addView(dayTimeline(heroTimelineEntries, now));
        heroWrap.addView(hero, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams heroLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        heroLp.setMargins(0, dp(12), 0, 0);
        heroWrap.setLayoutParams(heroLp);
        region.addView(heroWrap);
        // v4.0 home order: hero -> schedule -> habits -> poem/philo ->
        // overview -> quick reminders (action first, culture after)

        // ---- 今天安排 (v4.1 scheme A: date title + count subtitle) ----
        final long schedDayStart = schedDay == 0 ? startToday : Store.startOfDay(schedDay);
        final boolean schedIsToday = schedDayStart == startToday;
        final List<JSONObject> dayEntries = schedIsToday
                ? todayEntries : Store.scheduleEntriesOnDay(root, schedDayStart);
        LinearLayout schedHead = new LinearLayout(this);
        schedHead.setOrientation(LinearLayout.HORIZONTAL);
        schedHead.setGravity(Gravity.CENTER_VERTICAL);
        schedHead.setPadding(0, dp(16), 0, dp(4));
        LinearLayout schedTexts = new LinearLayout(this);
        schedTexts.setOrientation(LinearLayout.VERTICAL);
        Calendar schedCal = Store.cal(schedDayStart);
        TextView schedTitle = tv((schedCal.get(Calendar.MONTH) + 1) + "月"
                + schedCal.get(Calendar.DAY_OF_MONTH) + "日 · "
                + Store.weekdayName(Store.dowMon1(schedCal)), 19, INK, true);
        schedTitle.setPadding(dp(2), 0, 0, 0);
        schedTitle.setMaxLines(1);
        schedTexts.addView(schedTitle);
        String schedSub = schedIsToday
                ? (totalToday == 0 ? "今天安排 · 还没有安排"
                        : "今天安排 · 做完 " + doneToday + "/" + totalToday
                                + (skippedToday > 0 ? " · 已跳过 " + skippedToday : ""))
                : "共 " + dayEntries.size() + " 条";
        TextView schedCount = tv(schedSub, 12.5f, MUTED, false);
        schedCount.setTag("todaySchedCount");
        schedCount.setPadding(dp(2), dp(1), 0, 0);
        schedCount.setMaxLines(1);
        schedTexts.addView(schedCount);
        schedHead.addView(schedTexts, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView weekPlan = tv("周计划 ›", 13.5f, TEAL_DEEP, true);
        weekPlan.setPadding(dp(8), dp(12), dp(2), dp(12));
        weekPlan.setMinHeight(dp(48));
        weekPlan.setGravity(Gravity.CENTER_VERTICAL);
        weekPlan.setBackground(ripple(rounded(0, dp(14), 0), accentAlpha(0x14)));
        feedback(weekPlan);
        weekPlan.setContentDescription("打开日历周视图");
        weekPlan.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                calViewMode = 0;
                selectedDay = schedDayStart;
                displayedMonth = Store.cal(schedDayStart);
                displayedMonth.set(Calendar.DAY_OF_MONTH, 1);
                switchTab(1);
            }
        });
        schedHead.addView(weekPlan);
        region.addView(schedHead);

        region.addView(weekStrip(root, now));

        if (!schedIsToday) {
            if (dayEntries.isEmpty()) {
                region.addView(emptyCard(R.drawable.ic_leaf,
                        "这一天还没有安排", "新建规划"));
            } else {
                for (JSONObject e : dayEntries) region.addView(scheduleRow(e, now));
            }
            TextView addForDay = tv("＋ 为这一天新建规划", 14.5f, TEAL_DEEP, true);
            addForDay.setGravity(Gravity.CENTER);
            addForDay.setPadding(0, dp(13), 0, dp(13));
            addForDay.setMinHeight(dp(48));
            addForDay.setGravity(Gravity.CENTER);
            addForDay.setBackground(ripple(rounded(SOFT, dp(22), 0), accentAlpha(0x22)));
            feedback(addForDay);
            addForDay.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { showPlanEditor(null, schedDayStart); }
            });
            LinearLayout.LayoutParams addLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            addLp.setMargins(0, dp(6), 0, dp(6));
            addForDay.setLayoutParams(addLp);
            region.addView(addForDay);
        } else if (todayEntries.isEmpty()) {
            // hero card carries the single empty-state action
        } else {
            boolean upcomingLabelShown = false;
            for (JSONObject e : todayEntries) {
                if (e.optBoolean("upcoming") && !upcomingLabelShown) {
                    upcomingLabelShown = true;
                    TextView upLabel = tv(todayPending.isEmpty() && processedToday == 0
                            ? "之后的安排" : "今天之后", 12.5f, FAINT, true);
                    upLabel.setPadding(dp(2), dp(12), 0, dp(8));
                    region.addView(upLabel);
                }
                region.addView(scheduleRow(e, now));
            }
            int shownUpcoming = 0;
            for (JSONObject e : todayEntries) if (e.optBoolean("upcoming")) shownUpcoming++;
            if (upcoming.size() > shownUpcoming) {
                TextView more = tv("之后还有 " + (upcoming.size() - shownUpcoming)
                        + " 条，点「全部规划」查看", 12.5f, MUTED, false);
                more.setGravity(Gravity.CENTER);
                more.setPadding(0, dp(12), 0, dp(12));
                more.setMinHeight(dp(48));
                feedback(more);
                more.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { switchTab(4); }
                });
                region.addView(more);
            }
        }

        return region;
    }

    /** Schedule entry row: pending = checklist; done/skipped stay visible
     *  greyed/struck with a status chip, tap to change status. */
    private View scheduleRow(final JSONObject e, long now) {
        String status = e.optString("status", Store.ST_PENDING);
        if (Store.ST_PENDING.equals(status)) {
            JSONObject plan = e.optJSONObject("plan");
            if (plan != null) return checklistRow(plan, now, e.optLong("due"));
        }
        boolean skipped = Store.ST_SKIPPED.equals(status);
        LinearLayout row = new LinearLayout(this);
        JSONObject histTag = e.optJSONObject("history");
        row.setTag("planRow:" + (histTag == null ? e.optString("title")
                : histTag.optString("planId")));
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14), dp(10), dp(12), dp(10));
        row.setBackground(ripple(rounded(SOFT2, dp(20), 0), accentAlpha(0x14)));
        elevateCard(row);
        FrameLayout circle = new FrameLayout(this);
        circle.setTag("rowCircle");
        GradientDrawable cd = new GradientDrawable();
        cd.setShape(GradientDrawable.OVAL);
        cd.setColor(skipped ? FAINT : (darkMode ? GREEN : GREEN_TEXT));
        circle.setBackground(cd);
        ImageView ck = icon(skipped ? R.drawable.ic_close : R.drawable.ic_check,
                darkMode && !skipped ? 0xFF0B0B0D : Color.WHITE, 15);
        FrameLayout.LayoutParams ckLp = new FrameLayout.LayoutParams(dp(15), dp(15));
        ckLp.gravity = Gravity.CENTER;
        circle.addView(ck, ckLp);
        FrameLayout circleHit = new FrameLayout(this);
        circleHit.setTag("rowCircleHit");
        FrameLayout.LayoutParams circleLp = new FrameLayout.LayoutParams(dp(28), dp(28));
        circleLp.gravity = Gravity.CENTER;
        circleHit.addView(circle, circleLp);
        final JSONObject hist0 = e.optJSONObject("history");
        circleHit.setBackground(ripple(rounded(0, dp(24), 0), accentAlpha(0x1A)));
        feedback(circleHit);
        circleHit.setContentDescription("修改状态 " + e.optString("title"));
        circleHit.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (hist0 != null) showHistoryStatusSheet(hist0);
            }
        });
        row.addView(circleHit, new LinearLayout.LayoutParams(dp(48), dp(48)));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPadding(dp(4), 0, dp(8), 0);
        TextView title = tv(e.optString("title"), 16, MUTED, true);
        title.setTag("rowTitle");
        title.setPadding(0, 0, 0, 0);
        title.setMaxLines(1);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        title.setPaintFlags(title.getPaintFlags()
                | android.graphics.Paint.STRIKE_THRU_TEXT_FLAG);
        texts.addView(title);
        long due = e.optLong("due");
        String meta = (Store.sameDay(due, now) ? "今天 " : Store.fmtDate(due) + " ")
                + Store.fmtTime(due) + " · " + e.optString("category", "其他")
                + (skipped ? " · 已跳过"
                        : " · 完成于 " + Store.fmtTime(e.optLong("completedAt")));
        TextView metaTv = tv(meta, 12.5f, FAINT, false);
        metaTv.setTag("rowMeta");
        metaTv.setPadding(0, dp(2), 0, 0);
        metaTv.setMaxLines(1);
        metaTv.setEllipsize(android.text.TextUtils.TruncateAt.END);
        texts.addView(metaTv);
        row.addView(texts, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView chip = chipView(skipped ? "已跳过 ▾" : "已完成 ▾",
                skipped ? CARD : GREEN_SOFT, skipped ? MUTED : GREEN_TEXT);
        chip.setTag("rowChip");
        chip.setMinHeight(dp(48));
        chip.setGravity(Gravity.CENTER);
        feedback(chip);
        chip.setContentDescription("修改状态 " + e.optString("title"));
        chip.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (hist0 != null) showHistoryStatusSheet(hist0);
            }
        });
        row.addView(chip);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, heroH(72));
        lp.setMargins(0, 0, 0, dp(8));
        row.setLayoutParams(lp);
        feedback(row);
        row.setContentDescription(e.optString("title") + "，查看规划详情");
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                JSONObject plan = hist0 == null ? null : Store.findPlan(
                        Store.load(MainActivity.this), hist0.optString("planId"));
                if (plan != null) showPlanActions(plan);
                else if (hist0 != null) showHistoryStatusSheet(hist0);
            }
        });
        return row;
    }


    // ---------- in-app reminder banner (foreground) + queue ----------
    private void hideReminderBanner() {
        if (reminderBanner != null && shell != null) shell.removeView(reminderBanner);
        if (bannerScrim != null && shell != null) shell.removeView(bannerScrim);
        bannerScrim = null;
        reminderBanner = null;
        bannerType = null; bannerId = null;
    }

    /** v5.0 smooth hide: animate ONLY transform/opacity on a hardware
     *  layer toward the bottom-left corner (180ms), persistence on a
     *  background thread, and NO render() — the old path did several
     *  load/save cycles plus a full-page rebuild on the UI thread,
     *  which is exactly the 卡顿 the user felt. The reminder then
     *  lives in the corner dock chip; tap it to expand back. */
    private boolean hideBannerForNow() {
        if (reminderBanner == null || bannerType == null || bannerHandling)
            return false;
        bannerHandling = true;
        final View card = reminderBanner;
        final String type = bannerType, id = bannerId;
        final String title = bannerTitle, body = bannerBody;
        final int brief = "test".equals(type) ? 1 : 5;
        final long until = System.currentTimeMillis() + brief * 60000L;
        // claim the banner immediately so back/taps can't re-enter,
        // but keep the view around for the exit animation
        reminderBanner = null;
        bannerType = null; bannerId = null;
        if (bannerScrim != null && shell != null) shell.removeView(bannerScrim);
        bannerScrim = null;
        card.setLayerType(View.LAYER_TYPE_HARDWARE, null);
        card.animate().cancel();
        card.animate()
                .translationX(-dp(120)).translationY(dp(160))
                .scaleX(0.55f).scaleY(0.55f).alpha(0f)
                .setDuration(dur(180)).setInterpolator(EASE_OUT)
                .withEndAction(new Runnable() {
                    @Override public void run() {
                        if (shell != null) shell.removeView(card);
                        bannerHandling = false;
                        showReminderDock(type, id, title, body, until);
                        // next queued banner shows from the IO task below,
                        // after dequeue — never re-show the hidden one
                    }
                }).start();
        // persistence off the UI thread, serialized with expand taps
        reminderIo.execute(new Runnable() {
            @Override public void run() {
                try {
                    JSONObject root = Store.load(MainActivity.this);
                    Store.removeQueuedReminder(root, type, id);
                    Store.setDockedReminder(root, type, id, title, body, until);
                    Store.save(MainActivity.this, root);
                    if ("test".equals(type)) Scheduler.snoozeTest(MainActivity.this);
                    else if ("timer".equals(type))
                        Scheduler.snoozeTimer(MainActivity.this, id, brief);
                    else Scheduler.snoozePlan(MainActivity.this, id, brief);
                } catch (Exception ignored) {}
                mainHandler.post(new Runnable() {
                    @Override public void run() { showReminderBanner(); }
                });
            }
        });
        toast("已收起，" + brief + " 分钟后再提醒你");
        return true;
    }

    /** Corner dock chip (bottom-left, above the tab bar): bell +
     *  title + when it will remind again. Tap expands the banner. */
    private void showReminderDock(final String type, final String id,
                                  final String title, final String body,
                                  final long until) {
        if (shell == null) return;
        hideReminderDock();
        dockType = type; dockId = id; dockTitle = title; dockBody = body;
        dockUntil = until;
        LinearLayout chip = new LinearLayout(this);
        chip.setOrientation(LinearLayout.HORIZONTAL);
        chip.setGravity(Gravity.CENTER_VERTICAL);
        chip.setPadding(dp(10), dp(8), dp(14), dp(8));
        chip.setBackground(ripple(glassBg(dp(24)), accentAlpha(0x1A)));
        chip.setElevation(dpf(8f));
        chip.setMinimumHeight(dp(48));
        TextView bell = symbolIcon("\ue7f5", TEAL_DEEP, 20); // notifications
        chip.addView(bell, new LinearLayout.LayoutParams(dp(24), dp(24)));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPadding(dp(8), 0, 0, 0);
        TextView t = tv(title == null || title.isEmpty() ? "提醒" : title,
                13.5f, INK, true);
        t.setMaxWidth(dp(180));
        t.setMaxLines(1);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        texts.addView(t);
        TextView sub = tv(Store.fmtTime(until) + " 再提醒 · "
                + relativeSecText(until, System.currentTimeMillis(), true)
                + " · 点开", 11.5f, MUTED, false);
        sub.setMaxLines(1);
        bindLive(4, sub, null, until,
                Store.fmtTime(until) + " 再提醒 · ", " · 点开");
        texts.addView(sub);
        chip.addView(texts, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        chip.setContentDescription("已收起的提醒：" + title + "，点开查看");
        feedback(chip);
        chip.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { expandReminderDock(); }
        });
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.BOTTOM | Gravity.START;
        lp.setMargins(isLandscape() ? dp(72) : dp(16), 0, dp(96), dp(96));
        chip.setLayoutParams(lp);
        reminderDock = chip;
        shell.addView(chip);
        chip.setAlpha(0f);
        chip.setScaleX(0.8f);
        chip.setScaleY(0.8f);
        chip.setLayerType(View.LAYER_TYPE_HARDWARE, null);
        chip.animate().alpha(1f).scaleX(1f).scaleY(1f)
                .setDuration(dur(320)).setInterpolator(SPRING)
                .withEndAction(new Runnable() {
                    @Override public void run() {
                        chip.setLayerType(View.LAYER_TYPE_NONE, null);
                    }
                }).start();
        // auto-clear when the re-reminder time arrives (alarm re-fires
        // and showReminderBanner replaces the dock with the banner)
        mainHandler.postDelayed(new Runnable() {
            @Override public void run() {
                if (reminderDock == chip
                        && System.currentTimeMillis() >= dockUntil - 1000)
                    hideReminderDock();
            }
        }, Math.max(1000, until - System.currentTimeMillis()));
    }

    private void hideReminderDock() {
        if (reminderDock != null && shell != null) shell.removeView(reminderDock);
        reminderDock = null;
        dockType = null; dockId = null; dockUntil = 0;
    }

    /** Tap the corner chip: clear the brief snooze, re-queue at head
     *  and expand back into the full banner. */
    private void expandReminderDock() {
        if (dockType == null) return;
        final String type = dockType, id = dockId;
        final String title = dockTitle, body = dockBody;
        hideReminderDock();
        reminderIo.execute(new Runnable() {
            @Override public void run() {
                try {
                    JSONObject root = Store.load(MainActivity.this);
                    Store.clearDockedReminder(root);
                    if ("timer".equals(type)) {
                        JSONObject tm = Store.findTimer(root, id);
                        if (tm != null) tm.remove("snoozedUntil");
                    } else if ("plan".equals(type)) {
                        JSONObject p = Store.findPlan(root, id);
                        if (p != null) p.remove("snoozedUntil");
                    }
                    Store.enqueueReminder(root, type, id, "dock", title, body,
                            System.currentTimeMillis());
                    Store.save(MainActivity.this, root);
                    // expanding cancels the brief re-reminder alarm,
                    // otherwise it would fire again in 5 minutes
                    if ("timer".equals(type))
                        Scheduler.cancelAlarm(MainActivity.this, type, id,
                                "timer_snooze");
                    else if ("plan".equals(type))
                        Scheduler.cancelAlarm(MainActivity.this, type, id, "snooze");
                } catch (Exception ignored) {}
                mainHandler.post(new Runnable() {
                    @Override public void run() { showReminderBanner(); }
                });
            }
        });
    }

    /** On resume: restore the corner dock if a reminder was tucked
     *  away (e.g. hidden from the lock-screen popup) and is still
     *  waiting for its re-reminder time. */
    private void restoreReminderDock() {
        if (shell == null || reminderBanner != null || reminderDock != null)
            return;
        JSONObject root = Store.load(this);
        JSONObject d = Store.dockedReminder(root, System.currentTimeMillis());
        if (d == null) return;
        showReminderDock(d.optString("type"), d.optString("id"),
                d.optString("title", "提醒"), d.optString("body", ""),
                d.optLong("until"));
    }

    /** Show the head of the reminder queue as a dismissible top banner.
     *  One at a time; handling/closing it reveals the next queued reminder. */
    private void showReminderBanner() {
        if (shell == null || !resumed) return;
        JSONObject root = Store.load(this);
        // v4.9: stale/hidden queue entries must not greet on every open
        if (Store.pruneReminderQueue(root, System.currentTimeMillis()))
            Store.save(this, root);
        final JSONObject entry = Store.peekReminder(root);
        hideReminderBanner();
        if (entry == null) return;
        final String type = entry.optString("type");
        final String id = entry.optString("id");
        bannerType = type; bannerId = id;
        // v5.1 single surface: banner showing => no notification twin
        Scheduler.cancelNotification(this, type, id);
        bannerTitle = entry.optString("title", "提醒");
        bannerBody = entry.optString("body", "");
        // the tucked-away reminder is back on screen: dock goes away
        if (type.equals(dockType) && id.equals(dockId)) hideReminderDock();
        final int queued = Store.reminderQueue(root).length();
        JSONObject settings = Store.settings(root);
        final int snoozeMin = "test".equals(type) ? 1
                : "timer".equals(type)
                ? Store.timerSnooze(Store.findTimer(root, id))
                : Store.planSnooze(Store.findPlan(root, id));

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(13), dp(12), dp(13));
        card.setBackground(cardBg(dp(22)));
        elevateCard(card);

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout bellWrap = new FrameLayout(this);
        bellWrap.setBackground(rounded(ACCENT_FILL, dp(12), 0));
        TextView bell = symbolIcon("\ue7f5", ON_ACCENT, 19); // notifications
        FrameLayout.LayoutParams bellLp = new FrameLayout.LayoutParams(dp(22), dp(22));
        bellLp.gravity = Gravity.CENTER;
        bellWrap.addView(bell, bellLp);
        head.addView(bellWrap, new LinearLayout.LayoutParams(dp(34), dp(34)));
        TextView title = tv(entry.optString("title", "提醒"), 16, INK, true);
        title.setPadding(dp(11), 0, dp(6), 0);
        title.setMaxLines(1);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        head.addView(title, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (queued > 1) {
            TextView qChip = chipView("还有 " + (queued - 1) + " 条", SOFT, TEAL_DEEP);
            head.addView(qChip);
        }
        FrameLayout close = new FrameLayout(this);
        close.setBackground(ripple(rounded(SOFT2, dp(17), 0), accentAlpha(0x1A)));
        ImageView closeIcon = icon(R.drawable.ic_close, MUTED, 15);
        FrameLayout.LayoutParams ciLp = new FrameLayout.LayoutParams(dp(15), dp(15));
        ciLp.gravity = Gravity.CENTER;
        close.addView(closeIcon, ciLp);
        feedback(close);
        close.setContentDescription("关闭提醒，5 分钟后再提醒");
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                // Close = hide for now (deferred, guarded); stays pending.
                hideBannerForNow();
            }
        });
        head.addView(close, new LinearLayout.LayoutParams(dp(48), dp(48)));
        card.addView(head);

        String body = entry.optString("body", "");
        if (!body.isEmpty()) {
            TextView bodyTv = tv(body, 13, MUTED, false);
            bodyTv.setPadding(dp(45), dp(3), dp(6), dp(2));
            bodyTv.setMaxLines(2);
            bodyTv.setEllipsize(android.text.TextUtils.TruncateAt.END);
            card.addView(bodyTv);
        }

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.VERTICAL);
        actions.setPadding(0, dp(10), dp(4), 0);
        actions.addView(bannerAction(lblDo, true, new View.OnClickListener() {
            @Override public void onClick(View v) { bannerAct("do", type, id, snoozeMin); }
        }));
        LinearLayout bannerSub = new LinearLayout(this);
        bannerSub.setOrientation(LinearLayout.HORIZONTAL);
        bannerSub.setPadding(0, dp(8), 0, 0);
        bannerSub.addView(bannerAction(lblSnooze + "·" + snoozeMin + "分", false,
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        bannerAct("snooze", type, id, snoozeMin);
                    }
                }));
        bannerSub.addView(bannerAction(lblSkip, false, new View.OnClickListener() {
            @Override public void onClick(View v) { bannerAct("skip", type, id, snoozeMin); }
        }));
        actions.addView(bannerSub);
        card.addView(actions);
        TextView bannerHint = tv("点外面、上滑或点 ✕ 收起到左下角，5 分钟后再提醒", 11.5f, FAINT, false);
        bannerHint.setGravity(Gravity.CENTER);
        bannerHint.setPadding(0, dp(8), 0, 0);
        card.addView(bannerHint);
        // v4.8: swipe the banner up to hide it (same state as the X:
        // brief snooze, item stays pending). Buttons keep their taps.
        card.setOnTouchListener(new View.OnTouchListener() {
            float downY = 0;
            @Override public boolean onTouch(View v, MotionEvent ev) {
                if (ev.getActionMasked() == MotionEvent.ACTION_DOWN) {
                    downY = ev.getRawY();
                    v.setLayerType(View.LAYER_TYPE_HARDWARE, null);
                    return true;
                }
                if (ev.getActionMasked() == MotionEvent.ACTION_MOVE) {
                    float dy = Math.min(0, ev.getRawY() - downY);
                    v.setTranslationY(dy * 0.7f);
                    v.setAlpha(Math.max(0.4f, 1f + dy / (dp(260) * 1f)));
                    return true;
                }
                if (ev.getActionMasked() == MotionEvent.ACTION_UP
                        || ev.getActionMasked() == MotionEvent.ACTION_CANCEL) {
                    float dy = ev.getRawY() - downY;
                    if (dy < -dp(56)) {
                        v.animate().cancel();
                        hideBannerForNow();
                    } else {
                        v.animate().translationY(0).alpha(1f)
                                .setDuration(dur(160)).setInterpolator(EASE_OUT)
                                .withEndAction(new Runnable() {
                                    @Override public void run() {
                                        v.setLayerType(View.LAYER_TYPE_NONE, null);
                                    }
                                }).start();
                    }
                    return true;
                }
                return false;
            }
        });

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        int side = isLandscape() ? dp(72) : dp(14);
        lp.setMargins(side, dp(90), side, 0);
        card.setLayoutParams(lp);
        reminderBanner = card;
        // v5.1: tapping anywhere outside the banner hides it too
        // (user: not only swipe). Transparent catcher under the card;
        // one tap dismisses to the corner dock, then the app is free.
        View scrim = new View(this);
        scrim.setContentDescription("点外面先隐去提醒");
        scrim.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { hideBannerForNow(); }
        });
        bannerScrim = scrim;
        shell.addView(scrim, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        shell.addView(card);
        card.setAlpha(0f);
        card.setTranslationY(-dp(30));
        card.setScaleX(0.97f); card.setScaleY(0.97f);
        card.setLayerType(View.LAYER_TYPE_HARDWARE, null);
        card.animate().alpha(1f).translationY(0).scaleX(1f).scaleY(1f)
                .setDuration(dur(300))
                .setInterpolator(EASE_OUT)
                .withEndAction(new Runnable() {
                    @Override public void run() {
                        card.setLayerType(View.LAYER_TYPE_NONE, null);
                    }
                }).start();
        if (Store.vibrateOn(settings)) {
            try {
                android.os.Vibrator vib = (android.os.Vibrator)
                        getSystemService(VIBRATOR_SERVICE);
                if (vib != null) vib.vibrate(android.os.VibrationEffect
                        .createWaveform(new long[]{0, 250, 120, 250}, -1));
            } catch (Exception ignored) {}
        }
    }

    private View bannerAction(String text, boolean primary,
                              View.OnClickListener listener) {
        // v5.1: primary （完成） is full-width on its own row. It used
        // the horizontal-row weight params (width 0 + weight) inside a
        // vertical container, so it rendered zero-width — the complete
        // button literally disappeared (user screenshot).
        TextView b = tv(primary && !text.startsWith("✓") ? "✓ " + text : text,
                primary ? 15f : 13.5f, primary ? ON_ACCENT : TEAL_DEEP, true);
        b.setGravity(Gravity.CENTER);
        b.setSingleLine(true);
        b.setEllipsize(android.text.TextUtils.TruncateAt.END);
        b.setPadding(dp(4), dp(11), dp(4), dp(11));
        b.setMinHeight(dp(48));
        b.setBackground(ripple(primary
                ? rounded(ACCENT_FILL, dp(14), 0)
                : rounded(SOFT2, dp(14), 0),
                primary ? 0x33FFFFFF : accentAlpha(0x1A)));
        LinearLayout.LayoutParams lp = primary
                ? new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, dp(52))
                : new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMargins(dp(3), 0, dp(3), 0);
        b.setLayoutParams(lp);
        feedback(b);
        b.setOnClickListener(listener);
        return b;
    }

    /** v5.0 banner do/snooze/skip: exit animation first (transform/
     *  opacity only, 180ms), persistence on the reminder IO thread,
     *  page render only when data actually changed (do/skip) and
     *  only after the banner is gone — no UI-thread load/save/render
     *  pile-up inside the tap, which read as 卡顿. */
    private void bannerAct(final String kind, final String type,
                           final String id, final int snoozeMin) {
        if (reminderBanner == null || bannerHandling) return;
        bannerHandling = true;
        final View card = reminderBanner;
        reminderBanner = null;
        bannerType = null; bannerId = null;
        if (bannerScrim != null && shell != null) shell.removeView(bannerScrim);
        bannerScrim = null;
        // v5.7: apply + refresh in the SAME frame as the tap, like
        // every other completion path. The old IO-thread deferral
        // meant the banner left, the page stayed stale, then it
        // suddenly changed — the flash the user reported. Queue
        // cleanup first so Scheduler's load/save cannot resurrect it.
        try {
            JSONObject root = Store.load(this);
            Store.removeQueuedReminder(root, type, id);
            if (type.equals(dockType) && id.equals(dockId)) {
                Store.clearDockedReminder(root);
                hideReminderDock();
            }
            Store.save(this, root);
            if ("do".equals(kind)) {
                if ("test".equals(type)) Scheduler.cancelTest(this);
                else if ("timer".equals(type))
                    Scheduler.completeTimer(this, id);
                else Scheduler.completePlan(this, id);
            } else if ("skip".equals(kind)) {
                if ("test".equals(type)) Scheduler.cancelTest(this);
                else if ("timer".equals(type))
                    Scheduler.skipTimer(this, id);
                else Scheduler.skipPlan(this, id);
            } else {
                if ("test".equals(type)) Scheduler.snoozeTest(this);
                else if ("timer".equals(type))
                    Scheduler.snoozeTimer(this, id, snoozeMin);
                else Scheduler.snoozePlan(this, id, snoozeMin);
            }
        } catch (Exception ignored) {}
        if ("timer".equals(type)) refreshAfterTimerChange(id);
        else if ("plan".equals(type)) refreshAfterPlanChange(id);
        toast("do".equals(kind) ? "已完成"
                : "skip".equals(kind) ? "已跳过"
                : snoozeMin + " 分钟后再提醒你");
        card.setLayerType(View.LAYER_TYPE_HARDWARE, null);
        card.animate().cancel();
        card.animate().translationY(-dp(64)).alpha(0f)
                .scaleX(0.96f).scaleY(0.96f)
                .setDuration(dur(200)).setInterpolator(EASE_IN)
                .withEndAction(new Runnable() {
                    @Override public void run() {
                        if (shell != null) shell.removeView(card);
                        bannerHandling = false;
                        showReminderBanner();
                    }
                }).start();
    }

    /** v5.0 hero multi-plan box: an outlined glass frame inside the
     *  hero card listing the next plans (up to 3 rows), so the card
     *  never reads as "only one plan" — the old 112dp side column
     *  truncated titles into unrecognizable stubs. Row language
     *  matches the checklist below: circle = complete, body = detail. */
    /** v5.7: fixed two slots, always the same views. Completion
     *  refills slot text/color/circle in place (fillHeroNextSlot) —
     *  the box is never rebuilt and never fades, so no flash. */
    private View heroNextBox(List<JSONObject> items, int from, int totalCount,
                             long now, int heroInk, int heroSub, String emptyText) {
        int count = items.size() - from;
        int realCount = Math.max(count, totalCount);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setTag("heroNextBox");
        // v6.0: no box at all (user: white frame unnatural, revert
        // to frameless). Next tasks are plain list rows on the hero
        // background, separated by hairlines only. No white fill,
        // no stroke, no rounded frame.
        box.setBackground(null);
        box.setPadding(0, dp(2), 0, 0);
        LinearLayout.LayoutParams boxLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        box.setVisibility(count > 0 ? View.VISIBLE : View.GONE);
        boxLp.setMargins(0, dp(10), 0, 0);
        box.setLayoutParams(boxLp);
        LinearLayout headRow = new LinearLayout(this);
        headRow.setOrientation(LinearLayout.HORIZONTAL);
        headRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView head = tv(count <= 0 ? "接下来"
                : "接下来 · 还有 " + realCount + " 件", 12.5f, heroSub, true);
        head.setTag("heroNextHead");
        headRow.addView(head, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView all = tv("全部 ›", 12.5f, heroSub, true);
        all.setTag("heroNextAll");
        all.setMinimumHeight(dp(44));
        all.setGravity(Gravity.CENTER_VERTICAL);
        all.setVisibility(realCount > 2 ? View.VISIBLE : View.GONE);
        feedback(all);
        all.setContentDescription("查看全部规划");
        all.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { switchTab(4); }
        });
        headRow.addView(all);
        box.addView(headRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(32)));
        for (int i = 0; i < 2; i++) {
            if (i > 0) {
                View div = new View(this);
                div.setTag("heroNextDiv");
                div.setVisibility(count > 1 ? View.VISIBLE : View.GONE);
                div.setBackgroundColor(darkMode ? 0x33FFFFFF : 0x1F0B6B6B);
                LinearLayout.LayoutParams divLp =
                        new LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                Math.max(1, dp(1)));
                divLp.setMargins(dp(50), 0, 0, 0);
                box.addView(div, divLp);
            }
            LinearLayout row = heroNextSlot(i, heroInk, heroSub);
            row.setVisibility(i < count ? View.VISIBLE : View.GONE);
            JSONObject nx = i < count ? items.get(from + i) : null;
            fillHeroNextSlot(row, nx, "", now, heroInk, heroSub);
            box.addView(row, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, heroH(48)));
        }
        return box;
    }

    private LinearLayout heroNextSlot(int i, int heroInk, int heroSub) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(heroH(48));
        row.setTag("heroNextRow" + i);
        FrameLayout circle = new FrameLayout(this);
        circle.setTag("slotCircle");
        FrameLayout circleHit = new FrameLayout(this);
        circleHit.setTag("slotCircleHit");
        FrameLayout.LayoutParams circleLp =
                new FrameLayout.LayoutParams(dp(26), dp(26));
        circleLp.gravity = Gravity.CENTER;
        circleHit.addView(circle, circleLp);
        circleHit.setBackground(ripple(rounded(0, dp(24), 0), accentAlpha(0x1A)));
        feedback(circleHit);
        row.addView(circleHit, new LinearLayout.LayoutParams(dp(48), dp(48)));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPadding(dp(2), 0, dp(4), 0);
        TextView title = tv("", 15, heroInk, true);
        title.setTag("slotTitle");
        title.setMaxLines(1);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        texts.addView(title);
        TextView meta = tv("", 12.5f, heroSub, false);
        meta.setTag("slotMeta");
        meta.setMaxLines(1);
        meta.setEllipsize(android.text.TextUtils.TruncateAt.END);
        texts.addView(meta);
        row.addView(texts, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView chev = tv("›", 17, heroSub, false);
        chev.setTag("slotChev");
        row.addView(chev);
        feedback(row);
        return row;
    }

    /** Refill one next-slot in place: text, colors, circle, taps.
     *  Same View objects before and after — nothing to flash. */
    private void fillHeroNextSlot(final LinearLayout row, final JSONObject nx,
                                  String emptyText, final long now,
                                  int heroInk, int heroSub) {
        final FrameLayout circle = (FrameLayout) findTagged(row, "slotCircle");
        View circleHit = findTagged(row, "slotCircleHit");
        TextView title = (TextView) findTagged(row, "slotTitle");
        TextView meta = (TextView) findTagged(row, "slotMeta");
        View chev = findTagged(row, "slotChev");
        if (circle == null || title == null || meta == null) return;
        popGuard.remove(circle); // new item, guard reset; tag kept
        circle.removeAllViews();
        circle.setScaleX(1f); circle.setScaleY(1f); circle.setAlpha(1f);
        if (nx == null) {
            circleHit.setVisibility(View.INVISIBLE);
            chev.setVisibility(View.INVISIBLE);
            title.setText(emptyText);
            title.setTextSize(typeTier(13.5f) * fontScalePct / 100f);
            title.setTextColor(heroSub);
            applySans(title, false);
            meta.setText("");
            meta.setVisibility(View.GONE);
            rebindLive(-1, meta, null, 0, null, null);
            row.setOnClickListener(null);
            row.setContentDescription(emptyText);
            return;
        }
        final long due = nx.optLong("due");
        boolean overdue = due < now;
        circleHit.setVisibility(View.VISIBLE);
        chev.setVisibility(View.VISIBLE);
        GradientDrawable cd = new GradientDrawable();
        cd.setShape(GradientDrawable.OVAL);
        cd.setColor(0); // transparent: no white disc on hero bg
        cd.setStroke(dp(2), overdue ? RED : TEAL_DEEP);
        circle.setBackground(cd);
        circleHit.setContentDescription("完成 " + nx.optString("title"));
        circleHit.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (due >= Store.startOfDay(System.currentTimeMillis())
                        + 24L * 3600 * 1000) {
                    toast("还没到时间");
                    return;
                }
                popCheck(circle, new Runnable() {
                    @Override public void run() {
                        Scheduler.completePlan(MainActivity.this,
                                nx.optString("id"));
                        toast("已完成");
                        updateTodayInPlace();
                    }
                });
            }
        });
        title.setText(nx.optString("title"));
        title.setTextSize(typeTier(15f) * fontScalePct / 100f);
        title.setTextColor(heroInk);
        applySans(title, true);
        String day = Store.sameDay(due, now) ? ""
                : Store.sameDay(due, now + 24L * 3600 * 1000) ? "明天 "
                : Store.fmtDate(due) + " ";
        String cat = nx.optString("category", "其他");
        String metaBase = day + Store.fmtTime(due) + " · ";
        String metaSuffix = "其他".equals(cat) ? "" : " · " + cat;
        meta.setVisibility(View.VISIBLE);
        meta.setText(metaBase + relativeSecText(due, now, false) + metaSuffix);
        meta.setTextColor(overdue ? RED_TEXT : heroSub);
applySans(meta, overdue);
        rebindLive(3, meta, null, due, metaBase, metaSuffix);
        row.setContentDescription(nx.optString("title") + "，查看规划详情");
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showPlanActions(nx); }
        });
    }

    /** Hero background v3.1: light cyan gradient + fine wave-contour
     *  texture at low alpha, rounded clip. Dark mode lifted, not deep. */
    private View heroBackground() {
        View v = new View(this) {
            @Override protected void onMeasure(int wSpec, int hSpec) {
                // desired size 0: FrameLayout stretches MATCH_PARENT
                // child to the frame (sized by the hero content) in layout
                setMeasuredDimension(0, 0);
            }
            @Override protected void onDraw(Canvas canvas) {
                super.onDraw(canvas);
                float w = getWidth(), h = getHeight();
                if (w <= 0 || h <= 0) return;
                float r = dp(28);
                android.graphics.Path clip = new android.graphics.Path();
                clip.addRoundRect(new android.graphics.RectF(0, 0, w, h),
                        r, r, android.graphics.Path.Direction.CW);
                canvas.save();
                canvas.clipPath(clip);
                Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
                bg.setShader(new android.graphics.LinearGradient(0, 0, w, h,
                        darkMode ? shade(TEAL_DEEP, 0.45f) : tint(TEAL_BRIGHT, 0.62f),
                        darkMode ? shade(TEAL_DEEP, 0.75f) : tint(TEAL, 0.30f),
                        android.graphics.Shader.TileMode.CLAMP));
                canvas.drawRect(0, 0, w, h, bg);
                // soft highlight, top right
                Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
                glow.setColor(darkMode ? 0x26FFFFFF : 0x66FFFFFF);
                canvas.drawCircle(w * 0.88f, -h * 0.25f, w * 0.42f, glow);
                // wave contours
                Paint wave = new Paint(Paint.ANTI_ALIAS_FLAG);
                wave.setStyle(Paint.Style.STROKE);
                wave.setStrokeWidth(dpf(1f));
                for (int i = 0; i < 9; i++) {
                    wave.setColor(i % 2 == 0
                            ? (darkMode ? 0x33FFFFFF : 0x59FFFFFF)
                            : (darkMode ? 0x1A000000 : 0x260B6B6B));
                    wave.setStrokeWidth(dpf(i % 3 == 0 ? 1.6f : 1f));
                    float baseY = h * (0.08f + i * 0.115f);
                    float amp = dp(7) + (i % 3) * dp(3);
                    float phase = i * 0.9f;
                    android.graphics.Path p = new android.graphics.Path();
                    for (float x = -dp(8); x <= w + dp(8); x += dp(8)) {
                        float y = baseY + (float) Math.sin(
                                x / (w * 0.30f) * Math.PI + phase) * amp
                                + x * 0.045f;
                        if (x <= -dp(8) + 1) p.moveTo(x, y); else p.lineTo(x, y);
                    }
                    canvas.drawPath(p, wave);
                }
                // v4.8 inner outline: hero edge reads on pale background
                Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
                edge.setStyle(Paint.Style.STROKE);
                edge.setStrokeWidth(dpf(1.8f));
                edge.setColor(darkMode ? 0x66FFFFFF : 0x730B6B6B);
                float inset = dpf(0.9f);
                canvas.drawRoundRect(new android.graphics.RectF(
                        inset, inset, w - inset, h - inset),
                        r, r, edge);
                canvas.restore();
            }
        };
        v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return v;
    }

    /** Small white pill (reference card): 完成 / 新建. */
    private TextView heroPill(String text) {
        TextView b = tv(text, 13.5f, darkMode ? 0xFF075E63 : TEAL_DEEP, true);
        b.setGravity(Gravity.CENTER);
        b.setMinHeight(dp(48));
        b.setMinWidth(dp(76));
        b.setPadding(dp(16), dp(7), dp(16), dp(7));
        b.setIncludeFontPadding(false);
        b.setBackground(ripple(rounded(Color.WHITE, dp(24), 0), accentAlpha(0x22)));
        b.setElevation(dpf(1f));
        feedback(b);
        return b;
    }

    /** Hero title: always one line, size steps down with length. */
    private TextView heroTitleView(String text, int color) {
        int len = text == null ? 0 : text.length();
        float size = len <= 7 ? 29f : len <= 10 ? 25f : len <= 14 ? 22f : 20f;
        TextView t = tv(text, 26, color, true);
        t.setTag("heroTitle");
        t.setTextSize(size * fontScalePct / 100f);
        t.setLetterSpacing(-0.015f);
        t.setIncludeFontPadding(false);
        t.setPadding(0, dp(5), 0, 0);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, heroH(40)));
        t.setMaxLines(1);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        return t;
    }

    /** Day timeline v3.1 (reference card): task blocks on a band,
     *  hatched elapsed segment, next-item labels above the band,
     *  hour scale 9/12/15/18/21 below, now indicator through band. */
    private View dayTimeline(final List<JSONObject> entries, final long now) {
        long nextDue = Long.MAX_VALUE;
        for (JSONObject e : entries) {
            if (Store.ST_PENDING.equals(e.optString("status"))) {
                nextDue = Math.min(nextDue, e.optLong("due"));
            }
        }
        View v = new View(this) {
            @Override protected void onDraw(Canvas canvas) {
                super.onDraw(canvas);
                // v5.6: now-marker reads the real clock every draw;
                // the live ticker invalidates this view each second.
                long now = System.currentTimeMillis();
                long nextPendingDue = Long.MAX_VALUE;
                for (JSONObject e : entries)
                    if (Store.ST_PENDING.equals(e.optString("status")))
                        nextPendingDue = Math.min(nextPendingDue,
                                e.optLong("due"));
                float w = getWidth();
                float pad = dp(4);
                float bandTop = dp(27), bandH = dp(26);
                float bandBot = bandTop + bandH;
                long startToday = Store.startOfDay(now);
                // v4.0: full-day axis 0-24 (user kept this style, asked
                // for the whole day instead of a cropped window)
                float nowH = (now - startToday) / 3600000f;
                final float rangeLo = 0f, rangeHi = 24f;
                java.util.function.Function<Float, Float> xOf = new java.util.function.Function<Float, Float>() {
                    @Override public Float apply(Float hour) {
                        float f = Math.max(0f, Math.min(1f,
                                (hour - rangeLo) / (rangeHi - rangeLo)));
                        return pad + (w - 2 * pad) * f;
                    }
                };
                float nowX = xOf.apply(nowH);
                // band
                android.graphics.RectF band = new android.graphics.RectF(
                        pad, bandTop, w - pad, bandBot);
                Paint bandPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
                bandPaint.setColor(darkMode ? 0x40FFFFFF : 0xCCFFFFFF);
                canvas.drawRoundRect(band, dp(8), dp(8), bandPaint);
                Paint bandStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
                bandStroke.setStyle(Paint.Style.STROKE);
                bandStroke.setStrokeWidth(dpf(1f));
                bandStroke.setColor(darkMode ? 0x4DFFFFFF : 0x590B6B6B);
                canvas.drawRoundRect(band, dp(8), dp(8), bandStroke);
                // hatched elapsed segment
                if (nowX > pad + dp(2)) {
                    canvas.save();
                    android.graphics.Path clip = new android.graphics.Path();
                    clip.addRoundRect(band, dp(8), dp(8),
                            android.graphics.Path.Direction.CW);
                    canvas.clipPath(clip);
                    canvas.clipRect(pad, bandTop, nowX, bandBot);
                    Paint hatch = new Paint(Paint.ANTI_ALIAS_FLAG);
                    hatch.setColor(darkMode ? 0x4DFFFFFF : 0x660B7A7A);
                    hatch.setStrokeWidth(dpf(2f));
                    for (float x = pad - bandH; x < nowX; x += dp(7)) {
                        canvas.drawLine(x, bandBot, x + bandH, bandTop, hatch);
                    }
                    canvas.restore();
                }
                // hour labels below
                Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
                tp.setColor(darkMode ? 0xB3FFFFFF : MUTED);
                tp.setTextSize(11f * getResources().getDisplayMetrics().scaledDensity
                        * fontScalePct / 100f);
                tp.setTextAlign(Paint.Align.CENTER);
                for (int hh = 0; hh <= 24; hh += 6) {
                    float tx = xOf.apply((float) hh);
                    // keep edge labels inside the band
                    tx = Math.max(pad + dp(6), Math.min(w - pad - dp(8), tx));
                    canvas.drawText(String.valueOf(hh), tx, bandBot + dp(16), tp);
                }
                // task blocks
                Paint block = new Paint(Paint.ANTI_ALIAS_FLAG);
                Paint blockStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
                blockStroke.setStyle(Paint.Style.STROKE);
                Paint glyph = new Paint(Paint.ANTI_ALIAS_FLAG);
                glyph.setTextAlign(Paint.Align.CENTER);
                glyph.setTypeface(Typeface.DEFAULT_BOLD);
                glyph.setTextSize(12f * getResources().getDisplayMetrics().scaledDensity
                        * fontScalePct / 100f);
                float blockW = dp(36);
                for (JSONObject e : entries) {
                    float hh = (e.optLong("due") - startToday) / 3600000f;
                    if (hh < 0 || hh > 24) continue;
                    float cx = xOf.apply(hh);
                    float left = Math.max(pad + dp(2),
                            Math.min(w - pad - dp(2) - blockW, cx - blockW / 2));
                    android.graphics.RectF r = new android.graphics.RectF(
                            left, bandTop + dp(2), left + blockW, bandBot - dp(2));
                    String st = e.optString("status");
                    String title = e.optString("title");
                    String g = title.isEmpty() ? "·" : title.substring(0, 1);
                    int fill, stroke, glyphColor;
                    if (Store.ST_DONE.equals(st)) {
                        fill = ACCENT_FILL; stroke = 0; glyphColor = ON_ACCENT; g = "✓";
                    } else if (Store.ST_SKIPPED.equals(st)) {
                        fill = darkMode ? 0xFF3A3A3C : 0xFFE9E9EB;
                        stroke = FAINT; glyphColor = FAINT; g = "–";
                    } else if (e.optLong("due") == nextPendingDue) {
                        fill = Color.WHITE; stroke = TEAL_DEEP;
                        glyphColor = darkMode ? 0xFF075E63 : TEAL_DEEP;
                    } else if (e.optLong("due") < now) {
                        fill = darkMode ? RED : RED_TEXT; stroke = 0; glyphColor = Color.WHITE; g = "!";
                    } else {
                        fill = darkMode ? 0xCCFFFFFF : 0xE6FFFFFF;
                        stroke = TEAL; glyphColor = darkMode ? 0xFF075E63 : TEAL_DEEP;
                    }
                    block.setColor(fill);
                    canvas.drawRoundRect(r, dp(7), dp(7), block);
                    if (stroke != 0) {
                        blockStroke.setColor(stroke);
                        blockStroke.setStrokeWidth(
                                e.optLong("due") == nextPendingDue ? dpf(2.5f) : dpf(1.5f));
                        canvas.drawRoundRect(r, dp(7), dp(7), blockStroke);
                    }
                    glyph.setColor(glyphColor);
                    Paint.FontMetrics fm = glyph.getFontMetrics();
                    canvas.drawText(g, r.centerX(),
                            r.centerY() - (fm.ascent + fm.descent) / 2, glyph);
                }
                // now indicator through band
                Paint np = new Paint(Paint.ANTI_ALIAS_FLAG);
                np.setColor(darkMode ? Color.WHITE : TEAL_DEEP);
                np.setStrokeWidth(dpf(2.5f));
                np.setStrokeCap(Paint.Cap.ROUND);
                canvas.drawLine(nowX, bandTop - dp(4), nowX, bandBot + dp(4), np);
                // labels above band: next pending + following pending
                Paint lp2 = new Paint(Paint.ANTI_ALIAS_FLAG);
                lp2.setTypeface(Typeface.DEFAULT_BOLD);
                lp2.setTextSize(11.5f * getResources().getDisplayMetrics().scaledDensity
                        * fontScalePct / 100f);
                lp2.setTextAlign(Paint.Align.CENTER);
                int labeled = 0;
                float lastLabelX = -9999f;
                for (JSONObject e : entries) {
                    if (labeled >= 1) break;
                    if (!Store.ST_PENDING.equals(e.optString("status"))) continue;
                    float hh = (e.optLong("due") - startToday) / 3600000f;
                    if (hh < 0 || hh > 24) continue;
                    float cx = xOf.apply(hh);
                    if (labeled > 0 && Math.abs(cx - lastLabelX) < dp(96)) continue;
                    String label = Store.fmtTime(e.optLong("due"))
                            + " " + e.optString("title");
                    float maxW = dp(120);
                    if (lp2.measureText(label) > maxW) {
                        int n = lp2.breakText(label, true, maxW - dp(8), null);
                        label = label.substring(0, Math.max(1, n)) + "…";
                    }
                    float lx = Math.max(dp(44), Math.min(w - dp(44), cx));
                    lp2.setColor(labeled == 0
                            ? (darkMode ? Color.WHITE : TEAL_DEEP)
                            : (darkMode ? 0xD9FFFFFF : MUTED));
                    canvas.drawText(label, lx, dp(16), lp2);
                    lastLabelX = cx;
                    labeled++;
                }
                if (labeled == 0) {
                    lp2.setColor(darkMode ? 0xD9FFFFFF : MUTED);
                    float lx = Math.max(dp(40), Math.min(w - dp(40), nowX));
                    canvas.drawText("现在 " + Store.fmtTime(now), lx, dp(16), lp2);
                }
            }
        };
        v.setTag("heroTimeline");
        v.setContentDescription("今日时间轴：共 " + entries.size() + " 件安排");
        bindLive(1, v, null, 0, null);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(76));
        lp.setMargins(0, dp(8), 0, dp(2));
        v.setLayoutParams(lp);
        return v;
    }

    /** Continuous date roller (v4.2, user correction): NOT week paging.
     *  A horizontal strip of consecutive days; drag/fling freely and the
     *  day that settles at the centre becomes the selected day (snap),
     *  like a date wheel. Tap also selects. Selected = deep filled
     *  circle, today = teal number + dot (Apple Calendar language). */
    private View weekStrip(JSONObject root, long now) {
        final long startToday = Store.startOfDay(now);
        final long selected = schedDay == 0 ? startToday : Store.startOfDay(schedDay);
        final int RANGE = 45;              // selected +/- 45 days
        final int cellW = dp(52);
        String[] names = {"一", "二", "三", "四", "五", "六", "日"};

        LinearLayout strip = new LinearLayout(this);
        strip.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = -RANGE; i <= RANGE; i++) {
            final long day = selected + i * 24L * 3600 * 1000;
            Calendar dayCal = Store.cal(day);
            boolean isToday = day == startToday;
            boolean isSelected = i == 0;
            boolean firstOfMonth = dayCal.get(Calendar.DAY_OF_MONTH) == 1;
            LinearLayout cell = new LinearLayout(this);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER);
            cell.setPadding(0, dp(4), 0, dp(2));
            cell.setMinimumHeight(dp(56));
            TextView wd = tv(firstOfMonth
                    ? (dayCal.get(Calendar.MONTH) + 1) + "月"
                    : names[Store.dowMon1(dayCal) - 1],
                    11.5f, firstOfMonth ? TEAL_DEEP : FAINT, firstOfMonth);
            wd.setGravity(Gravity.CENTER);
            wd.setPadding(0, 0, 0, 0);
            cell.addView(wd);
            FrameLayout numWrap = new FrameLayout(this);
            if (isSelected) {
                GradientDrawable circle = new GradientDrawable();
                circle.setShape(GradientDrawable.OVAL);
                circle.setColor(ACCENT_FILL);
                numWrap.setBackground(circle);
            }
            TextView num = tv(String.valueOf(dayCal.get(Calendar.DAY_OF_MONTH)),
                    15, isSelected ? ON_ACCENT : isToday ? TEAL_DEEP : INK,
                    isSelected || isToday);
            num.setGravity(Gravity.CENTER);
            num.setPadding(0, 0, 0, 0);
            FrameLayout.LayoutParams numLp = new FrameLayout.LayoutParams(dp(36), dp(36));
            numLp.gravity = Gravity.CENTER;
            numWrap.addView(num, numLp);
            LinearLayout.LayoutParams nwLp = new LinearLayout.LayoutParams(dp(36), dp(36));
            nwLp.setMargins(0, dp(3), 0, 0);
            nwLp.gravity = Gravity.CENTER_HORIZONTAL;
            cell.addView(numWrap, nwLp);
            FrameLayout dotWrap = new FrameLayout(this);
            if (isToday) {
                View dot = new View(this);
                GradientDrawable dd = new GradientDrawable();
                dd.setShape(GradientDrawable.OVAL);
                dd.setColor(TEAL_DEEP);
                dot.setBackground(dd);
                FrameLayout.LayoutParams dotLp =
                        new FrameLayout.LayoutParams(dp(5), dp(5));
                dotLp.gravity = Gravity.CENTER;
                dotWrap.addView(dot, dotLp);
            }
            cell.addView(dotWrap, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(8)));
            cell.setBackground(ripple(rounded(0x00000000, dp(16), 0), accentAlpha(0x14)));
            feedback(cell);
            cell.setContentDescription((dayCal.get(Calendar.MONTH) + 1) + "月"
                    + dayCal.get(Calendar.DAY_OF_MONTH) + "日"
                    + (isToday ? "，今天" : "") + (isSelected ? "，已选中" : ""));
            cell.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (day != selected) {
                        schedDay = day == startToday ? 0 : day;
                        refreshTodayRegion();
                    }
                }
            });
            strip.addView(cell, new LinearLayout.LayoutParams(cellW,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
        }

        int estSide = Math.max(0, (getResources().getDisplayMetrics().widthPixels
                - dp(40) - cellW) / 2);
        strip.setPadding(estSide, 0, estSide, 0);
        final HorizontalScrollView hsv = new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        hsv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        hsv.addView(strip);
        final boolean[] userTouched = {false};
        final Runnable[] settle = new Runnable[1];
        hsv.setOnTouchListener(new View.OnTouchListener() {
            @Override public boolean onTouch(View v, MotionEvent e) {
                if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                    userTouched[0] = true;
                    if (getParent() != null) { /* hsv handles disallow itself */ }
                }
                return false;
            }
        });
        hsv.setOnScrollChangeListener(new View.OnScrollChangeListener() {
            @Override public void onScrollChange(View v, int sx, int sy,
                                                 int osx, int osy) {
                if (!userTouched[0]) return;
                if (settle[0] != null) mainHandler.removeCallbacks(settle[0]);
                settle[0] = new Runnable() {
                    @Override public void run() {
                        int idx = Math.round((float) hsv.getScrollX() / cellW);
                        idx = Math.max(0, Math.min(2 * RANGE, idx));
                        long day = selected + (idx - RANGE) * 24L * 3600 * 1000;
                        if (day != selected) {
                            schedDay = day == startToday ? 0 : day;
                            refreshTodayRegion();
                        } else {
                            hsv.smoothScrollTo(RANGE * cellW, 0);
                        }
                    }
                };
                mainHandler.postDelayed(settle[0], 140);
            }
        });
        hsv.post(new Runnable() {
            @Override public void run() {
                int side = Math.max(0, (hsv.getWidth() - cellW) / 2);
                strip.setPadding(side, 0, side, 0);
                hsv.scrollTo(RANGE * cellW, 0);
            }
        });

        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.addView(hsv);
        if (selected != startToday) {
            LinearLayout backRow = new LinearLayout(this);
            backRow.setOrientation(LinearLayout.HORIZONTAL);
            backRow.setGravity(Gravity.CENTER_VERTICAL);
            TextView hint = tv("左右滑动选日期", 12.5f, MUTED, false);
            hint.setPadding(dp(2), 0, 0, 0);
            backRow.addView(hint, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView back = tv("回到今天", 13.5f, TEAL_DEEP, true);
            back.setPadding(dp(10), dp(10), dp(2), dp(10));
            back.setMinHeight(dp(48));
            back.setGravity(Gravity.CENTER_VERTICAL);
            back.setBackground(ripple(rounded(0, dp(14), 0), accentAlpha(0x14)));
            feedback(back);
            back.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    schedDay = 0;
                    refreshTodayRegion();
                }
            });
            backRow.addView(back);
            wrap.addView(backRow);
        }
        return wrap;
    }

    /** Compact checklist row: circle completes, row opens actions. */
    private View checklistRow(final JSONObject p, long now) {
        return checklistRow(p, now, p.optLong("due"));
    }

    private View checklistRow(final JSONObject p, long now, long occurrenceDue) {
        long due = occurrenceDue;
        boolean overdue = due < now;
        LinearLayout row = new LinearLayout(this);
        row.setTag("planRow:" + p.optString("id"));
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14), dp(10), dp(12), dp(10));
        row.setBackground(ripple(overdue
                ? outlinedCardBg(dp(20), darkMode ? 0x80FF6961 : 0x59D70015, 1.5f)
                : cardBg(dp(20)), accentAlpha(0x14)));
        elevateCard(row);
        FrameLayout circle = new FrameLayout(this);
        circle.setTag("rowCircle");
        GradientDrawable cd = new GradientDrawable();
        cd.setShape(GradientDrawable.OVAL);
        cd.setColor(CARD);
        cd.setStroke(dp(2), overdue ? RED : TEAL_DEEP);
        circle.setBackground(cd);
        feedback(circle);
        circle.setContentDescription("完成 " + p.optString("title"));
        circle.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (due >= Store.startOfDay(now) + 24L * 3600 * 1000) {
                    toast("还没到时间");
                    return;
                }
                popCheck(circle, new Runnable() {
                    @Override public void run() {
                        Scheduler.completePlan(MainActivity.this, p.optString("id"));
                        toast("已完成");
                        renderAnimatedItem("planRow:" + p.optString("id"));
                    }
                });
            }
        });
        FrameLayout circleHit = new FrameLayout(this);
        circleHit.setTag("rowCircleHit");
        FrameLayout.LayoutParams circleLp = new FrameLayout.LayoutParams(dp(28), dp(28));
        circleLp.gravity = Gravity.CENTER;
        circleHit.addView(circle, circleLp);
        circleHit.setBackground(ripple(rounded(0, dp(24), 0), accentAlpha(0x1A)));
        feedback(circleHit);
        circleHit.setContentDescription("完成 " + p.optString("title"));
        circleHit.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { circle.performClick(); }
        });
        row.addView(circleHit, new LinearLayout.LayoutParams(dp(48), dp(48)));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPadding(dp(4), 0, dp(8), 0);
        TextView title = tv(p.optString("title"), 16, INK, true);
        title.setTag("rowTitle");
        title.setPadding(0, 0, 0, 0);
        title.setMaxLines(1);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        texts.addView(title);
        String repeat = Store.repeatLabel(p);
        String metaBase = (Store.sameDay(due, now) ? ""
                : Store.sameDay(due, now + 24L * 3600 * 1000) ? "明天 "
                : Store.fmtDate(due) + " ")
                + Store.fmtTime(due) + " · ";
        String metaSuffix = ("其他".equals(p.optString("category", "其他")) ? ""
                        : " · " + p.optString("category", "其他"))
                + ("不重复".equals(repeat) || "仅一次".equals(repeat) ? "" : " · " + repeat);
        TextView metaTv = tv(metaBase + relativeSecText(due, now, false)
                + metaSuffix, 12.5f, overdue ? RED_TEXT : MUTED, overdue);
        metaTv.setTag("rowMeta");
        bindLive(3, metaTv, null, due, metaBase, metaSuffix);
        metaTv.setPadding(0, dp(2), 0, 0);
        metaTv.setMaxLines(1);
        metaTv.setEllipsize(android.text.TextUtils.TruncateAt.END);
        texts.addView(metaTv);
        row.addView(texts, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        // v5.7: status chip exists from the start (GONE) so completing
        // shows it in place instead of rebuilding the row.
        TextView chip = chipView("已完成 ▾", GREEN_SOFT, GREEN_TEXT);
        chip.setTag("rowChip");
        chip.setMinHeight(dp(48));
        chip.setGravity(Gravity.CENTER);
        chip.setVisibility(View.GONE);
        feedback(chip);
        row.addView(chip);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, heroH(72));
        lp.setMargins(0, 0, 0, dp(8));
        row.setLayoutParams(lp);
        feedback(row);
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showPlanActions(p); }
        });
        return row;
    }

    private void addTimerChip(LinearLayout parent, int iconRes, String label, String sub,
                              final String presetTitle, final int presetMinutes) {
        LinearLayout chip = new LinearLayout(this);
        chip.setOrientation(LinearLayout.VERTICAL);
        chip.setGravity(Gravity.CENTER);
        chip.setPadding(dp(4), dp(14), dp(4), dp(12));
        chip.setBackground(ripple(cardBg(dp(18)), accentAlpha(0x1A)));
        elevateCard(chip);
        FrameLayout iconWrap = new FrameLayout(this);
        iconWrap.setBackground(rounded(SOFT, dp(20), 0));
        ImageView iv = icon(iconRes, TEAL, 20);
        FrameLayout.LayoutParams ivLp = new FrameLayout.LayoutParams(dp(20), dp(20));
        ivLp.gravity = Gravity.CENTER;
        iconWrap.addView(iv, ivLp);
        chip.addView(iconWrap, new LinearLayout.LayoutParams(dp(40), dp(40)));
        TextView l = tv(label, 14, INK, true);
        l.setGravity(Gravity.CENTER);
        l.setPadding(0, dp(8), 0, 0);
        chip.addView(l);
        TextView s = tv(sub, 11.5f, MUTED, false);
        s.setGravity(Gravity.CENTER);
        s.setPadding(0, dp(1), 0, 0);
        chip.addView(s);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMargins(dp(4), 0, dp(4), 0);
        chip.setLayoutParams(lp);
        feedback(chip);
        chip.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showTimerDialog(presetTitle, presetMinutes); }
        });
        parent.addView(chip);
    }

    // ---------- 工作台 (v1.7, local-only adaptation) ----------

    private void saveAndRender(JSONObject root) {
        Store.save(this, root);
        if (formDialog != null && formDialog.isShowing()) formDialog.dismiss();
        render(); // v5.3: no whole-page animation on state change
    }
    private void saveAndRenderItem(JSONObject root, String tag) {
        // v5.4: local-only; callers mutate their row in place.
        Store.save(this, root);
        pulseItem(findTagged(content, tag));
    }

    /** v4.0: edit/new forms live in a bottom sheet, never resident on
     *  the page (list-first module structure, Apple/Google pattern).
     *  The page shows one clear add entry; editing opens the sheet. */
    private void showFormSheet(String title, LinearLayout form) {
        if (formDialog != null && formDialog.isShowing()) return;
        final Dialog dialog = bottomSheet();
        formDialog = dialog;
        LinearLayout sheet = sheetLayout(dialog);
        TextView t = tv(title, 20, INK, true);
        t.setPadding(dp(2), 0, dp(2), dp(10));
        sheet.addView(t);
        form.setBackground(null);
        form.setPadding(0, 0, 0, 0);
        form.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        sheet.addView(form);
        dialog.setOnDismissListener(new android.content.DialogInterface.OnDismissListener() {
            @Override public void onDismiss(android.content.DialogInterface d) {
                if (formDialog == dialog) formDialog = null;
                // closing without saving abandons the edit session so the
                // sheet does not reopen on the next render
                editWorkoutId = null; editExpenseId = null;
                editHabitId = null; editCourseId = null; editCountdownId = null;
                moneyDraftAmount = null; moneyDraftNote = null;
            }
        });
        showSheet(dialog, sheet);
    }

    /** Add-entry button for a module page; auto-opens when editing. */
    private View formEntry(final String label, final String sheetTitle,
                           final LinearLayout form, boolean autoOpen) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER);
        row.setMinimumHeight(dp(52));
        row.setBackground(ripple(rounded(SOFT, dp(14), 0), accentAlpha(0x1A)));
        ImageView iv = icon(R.drawable.ic_plus, TEAL_DEEP, 17);
        row.addView(iv, new LinearLayout.LayoutParams(dp(17), dp(17)));
        TextView t = tv(label, 15, TEAL_DEEP, true);
        t.setPadding(dp(7), 0, 0, 0);
        row.addView(t);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(2), 0, dp(14));
        row.setLayoutParams(lp);
        feedback(row);
        row.setContentDescription(label);
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showFormSheet(sheetTitle, form); }
        });
        if (autoOpen || pendingOpenForm) {
            pendingOpenForm = false;
            row.post(new Runnable() {
                @Override public void run() { showFormSheet(sheetTitle, form); }
            });
        }
        return row;
    }

    private void subPageHead(String title, String sub) {
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(0, dp(8), 0, dp(14));
        TextView back = tv("‹", 28, TEAL_DEEP, false);
        back.setGravity(Gravity.CENTER);
        back.setPadding(0, 0, 0, dp(3));
        back.setBackground(ripple(glassBg(dp(24)), accentAlpha(0x1A)));
        back.setElevation(dpf(3f));
        back.setContentDescription("返回");
        feedback(back);
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { goBackPage(); }
        });
        head.addView(back, new LinearLayout.LayoutParams(dp(48), dp(48)));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPadding(dp(4), 0, 0, 0);
        TextView t = tv(title, 30, INK, true);
        t.setPadding(0, 0, 0, 0);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        texts.addView(t);
        View anchor = new View(this);
        anchor.setBackground(accentGradient(dp(3)));
        LinearLayout.LayoutParams anchorLp = new LinearLayout.LayoutParams(dp(36), dp(5));
        anchorLp.setMargins(dp(1), dp(6), 0, 0);
        texts.addView(anchor, anchorLp);
        if (sub != null && !sub.isEmpty()) {
            TextView s = tv(sub, 13, MUTED, false);
            s.setSingleLine(true);
            s.setEllipsize(android.text.TextUtils.TruncateAt.END);
            s.setPadding(0, dp(2), 0, 0);
            texts.addView(s);
        }
        head.addView(texts, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        content.addView(head);
    }

    private View ringView(final float frac) {
        View v = new View(this) {
            @Override protected void onDraw(Canvas canvas) {
                super.onDraw(canvas);
                float size = Math.min(getWidth(), getHeight());
                float stroke = dp(8);
                android.graphics.RectF rect = new android.graphics.RectF(
                        stroke / 2, stroke / 2, size - stroke / 2, size - stroke / 2);
                Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
                bg.setStyle(Paint.Style.STROKE);
                bg.setStrokeWidth(stroke);
                bg.setColor(SOFT2);
                canvas.drawArc(rect, 0, 360, false, bg);
                Paint fg = new Paint(Paint.ANTI_ALIAS_FLAG);
                fg.setStyle(Paint.Style.STROKE);
                fg.setStrokeWidth(stroke);
                fg.setStrokeCap(Paint.Cap.ROUND);
                fg.setColor(TEAL);
                canvas.drawArc(rect, -90, 360f * Math.max(0f, Math.min(1f, frac)),
                        false, fg);
                Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
                tp.setColor(INK);
                tp.setTextAlign(Paint.Align.CENTER);
                tp.setTextSize(dp(15));
                tp.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                canvas.drawText(Math.round(frac * 100) + "%", size / 2,
                        size / 2 + dp(5), tp);
            }
        };
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(72), dp(72)));
        return v;
    }

    private View barChart(int[] values, String[] labels) {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.HORIZONTAL);
        wrap.setGravity(Gravity.BOTTOM);
        int max = 1;
        for (int v : values) max = Math.max(max, v);
        for (int i = 0; i < values.length; i++) {
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setGravity(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
            boolean last = i == values.length - 1;
            TextView num = tv(values[i] > 0 ? String.valueOf(values[i]) : "",
                    11, last ? TEAL_DEEP : MUTED, last);
            num.setGravity(Gravity.CENTER);
            col.addView(num);
            // track + gradient fill: zero shows only the faint track
            FrameLayout track = new FrameLayout(this);
            track.setBackground(rounded(darkMode ? 0xFF2A2A2E : 0xFFE8F4F3, dp(7), 0));
            int trackH = dp(56);
            View bar = new View(this);
            int h = values[i] == 0 ? 0
                    : Math.max(dp(10), (int) (trackH * (values[i] / (float) max)));
            GradientDrawable fill = new GradientDrawable(
                    GradientDrawable.Orientation.BOTTOM_TOP,
                    last ? new int[]{ACCENT_A, ACCENT_B}
                            : new int[]{accentAlpha(0x8C), accentAlpha(0xC7)});
            fill.setCornerRadius(dp(7));
            bar.setBackground(fill);
            FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(dp(20), h);
            blp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
            track.addView(bar, blp);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(dp(20), trackH);
            tlp.setMargins(0, dp(4), 0, dp(6));
            tlp.gravity = Gravity.CENTER_HORIZONTAL;
            col.addView(track, tlp);
            if (dur(1) > 0 && h > 0) {
                bar.setPivotY(h);
                bar.setScaleY(0f);
                bar.animate().scaleY(1f).setDuration(dur(520))
                        .setStartDelay(dur(i * 45))
                        .setInterpolator(EASE_OUT).start();
            }
            TextView lab = tv(labels[i], 11, last ? TEAL_DEEP : FAINT, last);
            lab.setGravity(Gravity.CENTER);
            col.addView(lab);
            wrap.addView(col, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        return wrap;
    }

    private void addWorkbenchOverview(final JSONObject root, float progress,
                                      List<JSONObject> focus, long now) {
        content.addView(sectionTitle("今日概览"));
        LinearLayout card = cardLayout();
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.VERTICAL);
        JSONObject todayHealth = Store.healthForDay(root, now);
        String healthLine = "睡眠 " + fmtSleep(todayHealth) + " · 步数 "
                + (todayHealth != null && todayHealth.optInt("steps") > 0
                ? todayHealth.optInt("steps") : "—")
                + " · 喝水 " + (todayHealth == null ? "—" : todayHealth.optInt("water") + " 杯")
                + " · 体重 " + (todayHealth != null && todayHealth.optDouble("weight") > 0
                ? trimNum(todayHealth.optDouble("weight")) + "kg" : "—");
        TextView t3 = tv(healthLine, 13, MUTED, false);
        t3.setMaxLines(1);
        t3.setEllipsize(android.text.TextUtils.TruncateAt.END);
        top.addView(t3);
        card.addView(top);
        // week completion mini chart
        int[] week = new int[7];
        String[] labels = new String[7];
        long startToday = Store.startOfDay(now);
        for (int i = 0; i < 7; i++) {
            long day = startToday - (6 - i) * 24L * 3600 * 1000;
            labels[i] = Store.weekdayName(Store.dowMon1(Store.cal(day))).substring(1);
            JSONArray hist = Store.history(root);
            for (int j = 0; j < hist.length(); j++) {
                JSONObject h = hist.optJSONObject(j);
                if (h != null && Store.ST_DONE.equals(Store.historyStatus(h))
                        && Store.startOfDay(h.optLong("completedAt")) == day) week[i]++;
            }
        }
        TextView weekTitle = tv("本周完成", 12.5f, MUTED, true);
        weekTitle.setPadding(0, dp(14), 0, dp(4));
        card.addView(weekTitle);
        card.addView(barChart(week, labels));
        feedback(card);
        card.setContentDescription("健康记录");
        card.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { switchTab(5); }
        });
        content.addView(card);

        JSONObject activeT = Store.activeTimer(root);
        if (activeT != null) {
            boolean cd = "countdown".equals(activeT.optString("mode"));
            long shown = cd ? Math.max(0, (activeT.optLong("endsAt") - now) / 1000)
                    : activeElapsedSec(activeT, now);
            LinearLayout banner = cardLayout();
            banner.setBackground(ripple(rounded(ACCENT_FILL, dp(16), 0), 0x33FFFFFF));
            TextView bt = tv((cd ? "倒计时中 · " : "计时中 · ")
                    + activeT.optString("title") + "  " + fmtDuration(shown),
                    16, ON_ACCENT, true);
            bt.setPadding(0, 0, 0, 0);
            bt.setFontFeatureSettings("tnum");
            bindLive(2, bt, cd ? bt : null,
                    cd ? activeT.optLong("endsAt")
                            : activeT.optLong("startedAt"),
                    (cd ? "倒计时中 · " : "计时中 · ")
                            + activeT.optString("title") + "  ");
            banner.addView(bt);
            TextView bs = tv("查看 / 结束", 12.5f, ON_ACCENT, false);
            bs.setPadding(0, dp(3), 0, 0);
            banner.addView(bs);
            feedback(banner);
            banner.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { switchTab(9); }
            });
            content.addView(banner);
        }
        // v3.4: compact inset grouped list (iOS Settings style) instead of
        // six large empty two-column cards. One card, hairline separators,
        // 30dp icon tile + title + live summary + chevron per row.
        JSONObject diary = Store.diaryForDay(root, now);
        JSONObject activeT2 = Store.activeTimer(root);
        int timerCount = Store.sortedTimers(root).size();
        Object[][] entries = {
                {R.drawable.ic_moon, "健康", healthSub(root, now), 5},
                {R.drawable.ic_activity, "健身", gymSub(root, now), 6},
                {R.drawable.ic_list, "学习", studySub(root, now), 7},
                {R.drawable.ic_edit, "每日复盘",
                        diary == null ? "今天还没写" : diary.optString("mood") + " 已记录", 8},
                {R.drawable.ic_timer, "行为计时",
                        activeT2 == null ? "今日 " + fmtDurationCn(Store.timingTotalSeconds(root, Store.startOfDay(now), now + 1))
                                : "计时中 · " + activeT2.optString("title"), 9},
                {R.drawable.ic_bell, "快捷提醒",
                        timerCount == 0 ? "无进行中"
                                : timerCount + " 个进行中", 10}};
        LinearLayout group = new LinearLayout(this);
        group.setOrientation(LinearLayout.VERTICAL);
        group.setBackground(cardBg(dp(20)));
        elevateCard(group);
        group.setPadding(0, dp(4), 0, dp(4));
        LinearLayout.LayoutParams groupLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        groupLp.setMargins(0, 0, 0, dp(12));
        group.setLayoutParams(groupLp);
        for (int i = 0; i < entries.length; i++) {
            if (i > 0) {
                View sep = new View(this);
                sep.setBackgroundColor(LINE);
                LinearLayout.LayoutParams sepLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1) / 2));
                sepLp.setMargins(dp(57), 0, 0, 0);
                group.addView(sep, sepLp);
            }
            group.addView(overviewRow((Integer) entries[i][0],
                    (String) entries[i][1], (String) entries[i][2],
                    (Integer) entries[i][3]));
        }
        content.addView(group);
    }

    private View overviewRow(int iconRes, String title, String sub, final int tab) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(54));
        row.setPadding(dp(14), dp(8), dp(14), dp(8));
        row.setBackground(ripple(rounded(0, dp(12), 0), accentAlpha(0x14)));
        FrameLayout tile = new FrameLayout(this);
        tile.setBackground(tileGradient(moduleIconColor(tab), dp(11)));
        tile.setElevation(dpf(3f));
        ImageView iv = icon(iconRes, Color.WHITE, 16);
        FrameLayout.LayoutParams ivLp = new FrameLayout.LayoutParams(dp(16), dp(16));
        ivLp.gravity = Gravity.CENTER;
        tile.addView(iv, ivLp);
        row.addView(tile, new LinearLayout.LayoutParams(dp(30), dp(30)));
        TextView t = tv(title, 16, INK, false);
        t.setPadding(dp(13), 0, dp(8), 0);
        t.setMaxLines(1);
        row.addView(t);
        TextView sm = tv(sub, 13, MUTED, false);
        sm.setGravity(Gravity.END);
        sm.setMaxLines(1);
        sm.setEllipsize(android.text.TextUtils.TruncateAt.END);
        row.addView(sm, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        ImageView chev = icon(R.drawable.ic_chevron, FAINT, 15);
        LinearLayout.LayoutParams chevLp = new LinearLayout.LayoutParams(dp(15), dp(15));
        chevLp.setMargins(dp(6), 0, 0, 0);
        row.addView(chev, chevLp);
        feedback(row);
        row.setContentDescription(title + "，" + sub);
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { switchTab(tab); }
        });
        return row;
    }

    private String fmtSleep(JSONObject h) {
        if (h == null || h.optInt("sleepMin") <= 0) return "—";
        int m = h.optInt("sleepMin");
        return (m / 60) + "h" + (m % 60 > 0 ? (m % 60) + "m" : "");
    }

    private String trimNum(double v) {
        return v == Math.floor(v) ? String.valueOf((long) v)
                : String.valueOf(Math.round(v * 10) / 10.0);
    }

    private String healthSub(JSONObject root, long now) {
        JSONObject h = Store.healthForDay(root, now);
        if (h == null) return "今天还没记";
        return "喝水 " + h.optInt("water") + " 杯 · 睡眠 " + fmtSleep(h);
    }

    private String gymSub(JSONObject root, long now) {
        int[] stats = Store.workoutWeekStats(root, now);
        return "本周 " + stats[0] + " 次 · " + stats[1] + " 分钟";
    }

    private String studySub(JSONObject root, long now) {
        JSONArray courses = Store.courses(root);
        if (courses.length() == 0) return "0 门课程";
        JSONObject c = courses.optJSONObject(0);
        String s = c.optString("title") + " " + Store.coursePercent(c) + "%";
        if (c.optLong("examAt") > 0) {
            long d = Store.daysUntil(c.optLong("examAt"), now);
            s += d >= 0 ? " · 还剩 " + d + " 天" : " · 已到期";
        }
        return s;
    }

    private EditText numInput(String hint, String value, boolean decimal) {
        EditText e = modernInput(hint, value, 16, false);
        e.setSingleLine(true);
        e.setInputType(InputType.TYPE_CLASS_NUMBER
                | (decimal ? InputType.TYPE_NUMBER_FLAG_DECIMAL : 0));
        return e;
    }

    private EditText textInput(String hint, String value) {
        EditText e = modernInput(hint, value, 16, false);
        e.setSingleLine(true);
        return e;
    }

    private double parseNum(EditText e, double def) {
        try {
            return Double.parseDouble(e.getText().toString().trim());
        } catch (Exception ex) {
            return def;
        }
    }

    private LinearLayout btnRow(View... btns) {
        // v4.0 anti-truncation: 3+ buttons in a row drop their icons so
        // labels get the width (button text must never ellipsize)
        if (btns.length > 2) {
            for (View b : btns) {
                if (b instanceof LinearLayout) {
                    LinearLayout ll = (LinearLayout) b;
                    if (ll.getChildCount() > 1
                            && ll.getChildAt(0) instanceof ImageView) {
                        ll.removeViewAt(0);
                        if (ll.getChildAt(0) instanceof TextView)
                            ll.getChildAt(0).setPadding(0, 0, 0, 0);
                    }
                }
            }
        }
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(12), 0, 0);
        row.setTag("sheetFooter"); // sticky when last in a sheet
        for (int i = 0; i < btns.length; i++) {
            if (i > 0) {
                View gap = new View(this);
                row.addView(gap, new LinearLayout.LayoutParams(dp(10), 1));
            }
            row.addView(btns[i]);
        }
        return row;
    }


    // ---------- v3.3 hubs: 专注 / 记录 / 全部 ----------
    // Module entries shared by hubs and the 全部 grid:
    // {group, icon, title, summary, tab, badge}. Literature sections use
    // tab 100+litSection. Add a feature = add one row here.
    private Object[][] moduleEntries(JSONObject root, long now) {
        JSONObject active = Store.activeTimer(root);
        String timerSummary = active != null
                ? ("countdown".equals(active.optString("mode")) ? "倒计时中 · " : "计时中 · ")
                        + active.optString("title")
                : "今日已投入 " + fmtDurationCn(Store.timingTotalSeconds(
                        root, Store.startOfDay(now), now + 1));
        JSONObject diary = Store.diaryForDay(root, now);
        int shortCount = Store.sortedTimers(root).size();
        int todayLeft = 0;
        JSONArray plans = Store.plans(root);
        for (int i = 0; i < plans.length(); i++) {
            JSONObject plan = plans.optJSONObject(i);
            if (plan != null && plan.optLong("due") < Store.startOfDay(now) + 24L * 3600 * 1000
                    && !Store.isSkippedState(plan)) todayLeft++;
        }
        return new Object[][]{
            {0, R.drawable.ic_today, "今日", todayLeft == 0
                    ? "今天无待办" : "还有 " + todayLeft + " 件待处理", 0, false},
            {0, R.drawable.ic_list, "全部规划", Store.plans(root).length() + " 条", 4, false},
            {0, R.drawable.ic_calendar, "日历统计", "本周完成 " + Store.rangeStats(root, Store.weekStartOf(now, Store.weekStart(Store.settings(root))), Store.weekStartOf(now, Store.weekStart(Store.settings(root))) + 7L * 24 * 3600 * 1000, now).optInt("done") + "/" + Store.rangeStats(root, Store.weekStartOf(now, Store.weekStart(Store.settings(root))), Store.weekStartOf(now, Store.weekStart(Store.settings(root))) + 7L * 24 * 3600 * 1000, now).optInt("dueTotal"), 1, false},
            {0, R.drawable.ic_bell, "快捷提醒", shortCount == 0
                    ? "无进行中" : shortCount + " 个进行中", 10, shortCount > 0},
            {0, R.drawable.ic_calendar_add, "倒数日", countdownSummary(root, now), 14, false},
            {1, R.drawable.ic_timer, "番茄专注", pomodoroSummary(root), 12,
                    Store.activePomodoro(root) != null},
            {1, R.drawable.ic_check, "习惯打卡", habitSummary(root, now), 11, false},
            {1, R.drawable.ic_clock, "行为计时", timerSummary, 9, active != null},
            {1, R.drawable.ic_list, "学习", studySub(root, now), 7, false},
            {2, R.drawable.ic_edit, "每日复盘",
                    diary == null ? "今天还没写" : diary.optString("mood") + " 已记录", 8, false},
            {2, R.drawable.ic_activity, "周复盘", "本周", 16, false},
            {2, R.drawable.ic_grid, "记账", moneySummary(root, now), 13, false},
            {2, R.drawable.ic_edit, "随手记", Store.notes(root).length() == 0
                    ? "0 条"
                    : Store.notes(root).length() + " 条", 15, false},
            {2, R.drawable.ic_moon, "健康记录", healthSub(root, now), 5, false},
            {2, R.drawable.ic_activity, "健身记录", gymSub(root, now), 6, false},
            {3, R.drawable.ic_leaf, "诗词", "唐诗宋词 " + Poems.LIBRARY.length + " 首", 19, false},
            {3, R.drawable.ic_sun, "哲思", "每日哲思", 100, false},
            {3, R.drawable.ic_edit, "典故", "典故成语", 101, false},
            {3, R.drawable.ic_list, "古文", "古文精选", 102, false},
            {3, R.drawable.ic_leaf, "金句", "名著金句", 103, false},
            {4, R.drawable.ic_settings, "设置", "提醒 · 主题 · 备份", 3, false},
        };
    }
    private static final String[] MODULE_GROUPS =
            {"规划", "专注", "记录", "阅读", "系统"};

    private int moduleIconColor(int tab) {
        switch (tab) {
            case 0: return 0xFFFF9500; case 1: return 0xFFFF3B30;
            case 4: return 0xFF007AFF; case 10: return 0xFFFF2D55;
            case 11: return 0xFF34C759; case 12: return 0xFFFF9500;
            case 9: return 0xFF5856D6; case 5: return 0xFFFF2D55;
            case 6: return 0xFF30B0C7; case 7: return 0xFF007AFF;
            case 8: return 0xFFAF52DE; case 16: return 0xFF5856D6;
            case 13: return 0xFF34C759; case 14: return 0xFFFF9500;
            case 15: return 0xFFFFCC00; case 19: return 0xFF30B0C7;
            case 100: return 0xFFAF52DE; case 101: return 0xFFFF9500;
            case 102: return 0xFF5856D6; case 103: return 0xFFFF2D55;
            case 3: return 0xFF8E8E93;
            default: return TEAL;
        }
    }

    private void openModule(int tab) {
        if (tab >= 100) { litSection = tab - 100; switchTab(20); }
        else switchTab(tab);
    }

    /** iOS-Settings-style module row with live summary. */
    private View moduleRow(int iconRes, String title, String summary,
                           final int tab, boolean badge) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14), dp(10), dp(14), dp(10));
        row.setMinimumHeight(dp(58));
        row.setBackground(ripple(cardBg(dp(18)), accentAlpha(0x1A)));
        elevateCard(row);
        FrameLayout iconWrap = new FrameLayout(this);
        iconWrap.setBackground(tileGradient(moduleIconColor(tab), dp(11)));
        iconWrap.setElevation(dpf(3f));
        ImageView iv = icon(iconRes, Color.WHITE, 17);
        FrameLayout.LayoutParams ivLp = new FrameLayout.LayoutParams(dp(17), dp(17));
        ivLp.gravity = Gravity.CENTER;
        iconWrap.addView(iv, ivLp);
        row.addView(iconWrap, new LinearLayout.LayoutParams(dp(30), dp(30)));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPadding(dp(13), 0, dp(6), 0);
        TextView t = tv(title, 17, INK, false);
        t.setPadding(0, 0, 0, 0);
        texts.addView(t);
        TextView sm = tv(summary, 12, MUTED, false);
        sm.setPadding(0, dp(1), 0, 0);
        sm.setMaxLines(1);
        sm.setEllipsize(android.text.TextUtils.TruncateAt.END);
        texts.addView(sm);
        row.addView(texts, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (badge) {
            View dot = new View(this);
            dot.setBackground(rounded(TEAL, dp(5), 0));
            row.addView(dot, new LinearLayout.LayoutParams(dp(9), dp(9)));
        }
        ImageView chev = icon(R.drawable.ic_chevron, FAINT, 16);
        LinearLayout.LayoutParams chevLp = new LinearLayout.LayoutParams(dp(16), dp(16));
        chevLp.setMargins(dp(6), 0, 0, 0);
        row.addView(chev, chevLp);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, dp(8));
        row.setLayoutParams(lp);
        feedback(row);
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openModule(tab); }
        });
        return row;
    }

    private void tabHead(String title, String sub, boolean gear) {
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(0, dp(8), 0, dp(14));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView t = tv(title, 34, INK, true);
        t.setPadding(dp(2), 0, 0, 0);
        texts.addView(t);
        View anchor = new View(this);
        anchor.setBackground(accentGradient(dp(3)));
        LinearLayout.LayoutParams anchorLp = new LinearLayout.LayoutParams(dp(44), dp(5));
        anchorLp.setMargins(dp(3), dp(7), 0, 0);
        texts.addView(anchor, anchorLp);
        if (sub != null) {
            TextView s = tv(sub, 13, MUTED, false);
            s.setPadding(dp(2), dp(2), 0, 0);
            texts.addView(s);
        }
        head.addView(texts, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (gear) {
            FrameLayout g = new FrameLayout(this);
            g.setBackground(ripple(glassBg(dp(24)), accentAlpha(0x14)));
            g.setElevation(dpf(4f));
            ImageView gi = icon(R.drawable.ic_settings, MUTED, 21);
            FrameLayout.LayoutParams giLp = new FrameLayout.LayoutParams(dp(21), dp(21));
            giLp.gravity = Gravity.CENTER;
            g.addView(gi, giLp);
            feedback(g);
            g.setContentDescription("设置");
            g.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { switchTab(3); }
            });
            head.addView(g, new LinearLayout.LayoutParams(dp(48), dp(48)));
        }
        content.addView(head);
    }

    private void renderHub(JSONObject root, int group, String title, String sub) {
        long now = System.currentTimeMillis();
        tabHead(title, sub, false);
        for (Object[] e : moduleEntries(root, now)) {
            if ((Integer) e[0] != group) continue;
            content.addView(moduleRow((Integer) e[1], (String) e[2],
                    (String) e[3], (Integer) e[4], (Boolean) e[5]));
        }
    }

    private void padGridRow(LinearLayout row, int col) {
        if (row == null || col == 0 || col >= 4) return;
        for (int i = col; i < 4; i++) {
            View sp = new View(this);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMargins(dp(8), 0, 0, dp(8));
            sp.setLayoutParams(lp);
            row.addView(sp);
        }
    }

    /** 全部: every module visible, grouped list with live summaries + search. */
    private void renderAllModules(final JSONObject root) {
        long now = System.currentTimeMillis();
        tabHead("全部", null, true);
        final EditText searchIn = textInput("搜功能…", moduleQuery);
        searchIn.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) {
                String q = s.toString();
                if (!q.equals(moduleQuery)) {
                    moduleQuery = q; searchFocusPending = true; render();
                }
            }
        });
        content.addView(searchIn);
        Object[][] entries = moduleEntries(root, now);
        int lastGroup = -1;
        for (Object[] e : entries) {
            String name = (String) e[2];
            if (!moduleQuery.isEmpty() && !name.contains(moduleQuery)
                    && !((String) e[3]).contains(moduleQuery)
                    && !MODULE_GROUPS[(Integer) e[0]].contains(moduleQuery)) continue;
            int group = (Integer) e[0];
            if (group != lastGroup) {
                content.addView(sectionTitle(MODULE_GROUPS[group]));
                lastGroup = group;
            }
            content.addView(moduleRow((Integer) e[1], name, (String) e[3],
                    (Integer) e[4], (Boolean) e[5]));
        }
        if (lastGroup == -1) {
            content.addView(emptyCard(R.drawable.ic_search,
                    "没找到这个功能", ""));
        }
    }

    /** Planning-domain view switcher (规划/日历/提醒/倒数日): same data
     *  domain, four views — the only segmented control in the app. */
    private View planSegment(int current) {
        LinearLayout track = new LinearLayout(this);
        track.setOrientation(LinearLayout.HORIZONTAL);
        track.setPadding(dp(3), dp(3), dp(3), dp(3));
        track.setBackground(rounded(SOFT2, dp(13), 0));
        String[] names = {"规划", "日历", "提醒", "倒数日"};
        final int[] tabs = {4, 1, 10, 14};
        for (int i = 0; i < names.length; i++) {
            final int tab = tabs[i];
            boolean selected = tab == current;
            TextView seg = tv(names[i], 14, selected ? INK : MUTED, selected);
            seg.setGravity(Gravity.CENTER);
            seg.setSingleLine(true);
            seg.setEllipsize(android.text.TextUtils.TruncateAt.END);
            seg.setPadding(dp(2), dp(8), dp(2), dp(8));
            seg.setMinHeight(dp(42));
            if (selected) {
                seg.setBackground(rounded(darkMode ? LINE : CARD, dp(10), 0));
                seg.setScaleX(0.96f); seg.setScaleY(0.96f);
                seg.animate().scaleX(1f).scaleY(1f).setDuration(dur(280))
                        .setInterpolator(SPRING).start();
            }
            else seg.setBackground(ripple(rounded(0, dp(10), 0), accentAlpha(0x14)));
            seg.setSelected(selected);
            seg.setContentDescription(names[i] + (selected ? "，已选中" : ""));
            if (Build.VERSION.SDK_INT >= 30)
                seg.setStateDescription(selected ? "已选中" : null);
            feedback(seg);
            seg.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { if (tab != currentTab) switchTab(tab); }
            });
            track.addView(seg, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, dp(10));
        track.setLayoutParams(lp);
        return track;
    }

    // ---------- 健康 ----------

    private void renderHealth(final JSONObject root) {
        final long now = System.currentTimeMillis();
        if (healthDay == 0) healthDay = Store.startOfDay(now);
        subPageHead("健康记录", Store.fmtDate(healthDay));
        final JSONObject h = Store.healthForDay(root, healthDay);

        LinearLayout card = formCard();
        LinearLayout dayRow = new LinearLayout(this);
        dayRow.setOrientation(LinearLayout.HORIZONTAL);
        dayRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView prev = tv("‹ 前一天", 13.5f, TEAL_DEEP, true);
        prev.setPadding(dp(10), dp(7), dp(10), dp(7));
        prev.setMinHeight(dp(48));
        prev.setGravity(Gravity.CENTER);
        prev.setBackground(ripple(rounded(SOFT2, dp(15), 0), accentAlpha(0x14)));
        feedback(prev);
        prev.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                healthDay -= 24L * 3600 * 1000; render();
            }
        });
        dayRow.addView(prev);
        TextView dayTitle = tv(Store.fmtDate(healthDay)
                + (Store.sameDay(healthDay, now) ? " · 今天" : ""), 16, INK, true);
        dayTitle.setGravity(Gravity.CENTER);
        dayTitle.setPadding(0, 0, 0, 0);
        dayRow.addView(dayTitle, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView next = tv("后一天 ›", 13.5f,
                Store.sameDay(healthDay, now) ? FAINT : TEAL_DEEP, true);
        next.setPadding(dp(10), dp(7), dp(10), dp(7));
        next.setMinHeight(dp(48));
        next.setGravity(Gravity.CENTER);
        next.setBackground(ripple(rounded(SOFT2, dp(15), 0), accentAlpha(0x14)));
        feedback(next);
        next.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (healthDay < Store.startOfDay(now)) {
                    healthDay += 24L * 3600 * 1000; render();
                }
            }
        });
        dayRow.addView(next);
        card.addView(dayRow);

        // water quick +/- 
        card.addView(formLabel("喝水（杯）· 每日目标 " + Store.paramInt(Store.settings(root), "waterGoal", 8, 1, 20) + " 杯"));
        LinearLayout waterRow = new LinearLayout(this);
        waterRow.setOrientation(LinearLayout.HORIZONTAL);
        waterRow.setGravity(Gravity.CENTER_VERTICAL);
        waterRow.addView(stepButton("−", new View.OnClickListener() {
            @Override public void onClick(View v) { adjustWater(root, -1); }
        }));
        TextView waterNum = tv(String.valueOf(h == null ? 0 : h.optInt("water")),
                22, INK, true);
        waterNum.setGravity(Gravity.CENTER);
        waterNum.setPadding(0, 0, 0, 0);
        waterRow.addView(waterNum, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        waterRow.addView(stepButton("＋", new View.OnClickListener() {
            @Override public void onClick(View v) { adjustWater(root, 1); }
        }));
        card.addView(waterRow);
        card.addView(btnRow(pillButton(R.drawable.ic_drop, "喝了一杯 +1", true,
                new View.OnClickListener() {
                    @Override public void onClick(View v) { adjustWater(root, 1); }
                })));

        card.addView(formLabel("睡眠时长（小时）· 目标 " + (Store.paramInt(Store.settings(root), "sleepGoalX10", 75, 40, 120) / 10.0) + " 小时"));
        final EditText sleepIn = numInput("例如 7.5",
                h != null && h.optInt("sleepMin") > 0
                        ? trimNum(h.optInt("sleepMin") / 60.0) : "", true);
        card.addView(sleepIn);
        card.addView(formLabel("步数 · 每日目标 " + Store.paramInt(Store.settings(root), "stepsGoal", 8000, 1000, 30000) + " 步"));
        final EditText stepsIn = numInput("例如 8000",
                h != null && h.optInt("steps") > 0
                        ? String.valueOf(h.optInt("steps")) : "", false);
        card.addView(stepsIn);
        card.addView(formLabel("体重（kg）"));
        final EditText weightIn = numInput("例如 65.5",
                h != null && h.optDouble("weight") > 0
                        ? trimNum(h.optDouble("weight")) : "", true);
        card.addView(weightIn);
        card.addView(btnRow(pillButton(R.drawable.ic_check, "保存这一天", true,
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        JSONObject rec = Store.upsertHealth(root, healthDay);
                        try {
                            rec.put("sleepMin", (int) Math.round(
                                    Math.max(0, Math.min(24, parseNum(sleepIn, 0))) * 60));
                            rec.put("steps", (int) Math.max(0,
                                    Math.min(200000, parseNum(stepsIn, 0))));
                            rec.put("weight", Math.max(0,
                                    Math.min(500, parseNum(weightIn, 0))));
                        } catch (Exception ignored) {}
                        toast("已保存");
                        saveAndRender(root);
                    }
                })));
        content.addView(card);

        content.addView(sectionTitle("近 7 天喝水"));
        LinearLayout chartCard = cardLayout();
        int[] vals = new int[7];
        String[] labels = new String[7];
        long startToday = Store.startOfDay(now);
        for (int i = 0; i < 7; i++) {
            long day = startToday - (6 - i) * 24L * 3600 * 1000;
            JSONObject rec = Store.healthForDay(root, day);
            vals[i] = rec == null ? 0 : rec.optInt("water");
            labels[i] = Store.weekdayName(Store.dowMon1(Store.cal(day))).substring(1);
        }
        chartCard.addView(barChart(vals, labels));
        content.addView(chartCard);

        content.addView(sectionTitle("历史（点按编辑）"));
        JSONArray arr = Store.health(root);
        boolean any = false;
        for (int i = arr.length() - 1; i >= 0; i--) {
            final JSONObject rec = arr.optJSONObject(i);
            if (rec == null) continue;
            any = true;
            LinearLayout rowCard = cardLayout();
            TextView t = tv(Store.fmtDate(rec.optLong("date")), 15.5f, INK, true);
            t.setPadding(0, 0, 0, 0);
            rowCard.addView(t);
            TextView s = tv("睡眠 " + fmtSleep(rec) + " · 步数 "
                    + (rec.optInt("steps") > 0 ? rec.optInt("steps") : "—")
                    + " · 喝水 " + rec.optInt("water") + " 杯 · 体重 "
                    + (rec.optDouble("weight") > 0
                    ? trimNum(rec.optDouble("weight")) + "kg" : "—"), 13, MUTED, false);
            s.setPadding(0, dp(3), 0, 0);
            rowCard.addView(s);
            feedback(rowCard);
            rowCard.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    healthDay = rec.optLong("date");
                    render();
                    if (pageScroll != null) pageScroll.smoothScrollTo(0, 0);
                }
            });
            content.addView(rowCard);
        }
        if (!any) content.addView(emptyCard(R.drawable.ic_moon,
                "还没有健康记录", ""));
    }

    private void adjustWater(JSONObject root, int delta) {
        JSONObject rec = Store.upsertHealth(root, healthDay);
        try {
            rec.put("water", Math.max(0, Math.min(50, rec.optInt("water") + delta)));
        } catch (Exception ignored) {}
        saveAndRender(root);
    }

    // ---------- 健身 ----------

    private void renderGym(final JSONObject root) {
        final long now = System.currentTimeMillis();
        subPageHead("健身记录", "本周 " + Store.workoutWeekStats(root, now)[0] + " 次 · " + Store.workoutWeekStats(root, now)[1] + " 分钟");
        int[] stats = Store.workoutWeekStats(root, now);
        LinearLayout statsRow = new LinearLayout(this);
        statsRow.setOrientation(LinearLayout.HORIZONTAL);
        statsRow.addView(statCard(String.valueOf(stats[0]), "本周次数"));
        statsRow.addView(statCard(String.valueOf(stats[1]), "本周分钟"));
        JSONObject last = Store.lastWorkout(root);
        statsRow.addView(statCard(last == null ? "—"
                : Store.daysUntil(now, last.optLong("at")) + " 天前", "上次训练"));
        content.addView(statsRow);
        if (last != null) {
            LinearLayout hint = cardLayout();
            long gapDays = Store.daysUntil(now, last.optLong("at"));
            TextView t = tv(gapDays >= 2
                    ? "已经 " + gapDays + " 天没练了，今天动一动？"
                    : "状态不错，下次训练可以安排在明天", 15, INK, true);
            t.setPadding(0, 0, 0, 0);
            hint.addView(t);
            hint.addView(btnRow(pillButton(R.drawable.ic_bell, "明天提醒我训练", false,
                    new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            createPlanQuick(root, "健身训练", "健康",
                                    Store.startOfDay(now) + 24L * 3600 * 1000
                                            + 18L * 3600 * 1000);
                        }
                    })));
            feedback(hint);
            hint.setContentDescription("明天提醒我训练");
            hint.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    createPlanQuick(root, "健身训练", "健康",
                            Store.startOfDay(now) + 24L * 3600 * 1000
                                    + 18L * 3600 * 1000);
                }
            });
            content.addView(hint);
        }

        JSONObject editing = editWorkoutId == null ? null
                : Store.findById(Store.workouts(root), editWorkoutId);
        LinearLayout form = formCard();
        form.addView(formLabel(editing == null ? "记录一次训练" : "编辑训练"));
        final EditText titleIn = textInput("项目，如 跑步 / 深蹲 / 游泳",
                editing == null ? "" : editing.optString("title"));
        form.addView(titleIn);
        form.addView(formLabel("时长（分钟）"));
        final EditText minIn = numInput("例如 45",
                editing == null ? "" : String.valueOf(editing.optInt("minutes")), false);
        form.addView(minIn);
        form.addView(formLabel("备注（可选）"));
        final EditText noteIn = textInput("如 5 公里，配速 6 分",
                editing == null ? "" : editing.optString("note"));
        form.addView(noteIn);
        form.addView(btnRow(pillButton(R.drawable.ic_check,
                editing == null ? "保存训练" : "保存修改", true,
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        String title = titleIn.getText().toString().trim();
                        if (title.isEmpty()) { toast("先写训练项目"); return; }
                        JSONObject rec;
                        if (editWorkoutId != null) {
                            rec = Store.findById(Store.workouts(root), editWorkoutId);
                            if (rec == null) rec = newWorkout(root);
                        } else {
                            rec = newWorkout(root);
                        }
                        try {
                            rec.put("title", cap(title, 100));
                            rec.put("minutes", (int) Math.max(0,
                                    Math.min(1440, parseNum(minIn, 0))));
                            rec.put("note", cap(noteIn.getText().toString().trim(), 500));
                        } catch (Exception ignored) {}
                        editWorkoutId = null;
                        toast("已记录");
                        saveAndRender(root);
                    }
                })));
        content.addView(formEntry("记录一次训练",
                editing == null ? "记录一次训练" : "编辑训练", form, editing != null));

        content.addView(sectionTitle("训练历史"));
        JSONArray arr = Store.workouts(root);
        if (arr.length() == 0) {
            content.addView(emptyCard(R.drawable.ic_activity,
                    "还没有训练记录", "添加训练"));
        }
        for (int i = arr.length() - 1; i >= 0; i--) {
            final JSONObject rec = arr.optJSONObject(i);
            if (rec == null) continue;
            LinearLayout rowCard = cardLayout();
            TextView t = tv(rec.optString("title") + " · " + rec.optInt("minutes")
                    + " 分钟", 15.5f, INK, true);
            t.setPadding(0, 0, 0, 0);
            rowCard.addView(t);
            TextView s = tv(Store.fmtDateTime(rec.optLong("at"))
                    + (rec.optString("note").isEmpty() ? ""
                    : " · " + rec.optString("note")), 13, MUTED, false);
            s.setPadding(0, dp(3), 0, 0);
            rowCard.addView(s);
            rowCard.addView(btnRow(
                    pillButton(R.drawable.ic_edit, "编辑", false,
                            new View.OnClickListener() {
                                @Override public void onClick(View v) {
                                    editWorkoutId = rec.optString("id");
                                    render();
                                    if (pageScroll != null) pageScroll.smoothScrollTo(0, 0);
                                }
                            }),
                    pillButton(R.drawable.ic_trash, "删除", false,
                            new View.OnClickListener() {
                                @Override public void onClick(View v) {
                                    if (rec.optString("id").equals(editWorkoutId)) {
                                        editWorkoutId = null;
                                    }
                                    deleteWithUndo(root, Store.workouts(root), rec, null);
                                }
                            })));
            feedback(rowCard);
            rowCard.setContentDescription(rec.optString("title") + "，编辑训练");
            rowCard.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { editWorkoutId = rec.optString("id"); render(); if (pageScroll != null) pageScroll.smoothScrollTo(0, 0); }
            });
            content.addView(rowCard);
        }
    }

    private JSONObject newWorkout(JSONObject root) {
        JSONObject rec = new JSONObject();
        try {
            rec.put("id", Store.newId());
            rec.put("at", System.currentTimeMillis());
        } catch (Exception ignored) {}
        Store.workouts(root).put(rec);
        return rec;
    }

    private void createPlanQuick(JSONObject root, String title, String category, long due) {
        try {
            JSONObject p = new JSONObject();
            p.put("id", Store.newId());
            p.put("title", title);
            p.put("note", "");
            p.put("category", category);
            p.put("priority", "普通");
            p.put("due", due);
            p.put("repeat", Store.R_ONCE);
            p.put("intervalDays", 3);
            p.put("weekdays", new JSONArray());
            p.put("advanceMinutes", 0);
            p.put("snoozeMinutes", 30);
            p.put("subtasks", new JSONArray());
            p.put("createdAt", System.currentTimeMillis());
            Store.plans(root).put(p);
        } catch (Exception ignored) {}
        Store.save(this, root);
        Scheduler.rescheduleAll(this);
        toast("已添加 · " + Store.fmtDateTime(due));
        render();
    }

    // ---------- 学习 ----------

    private void renderStudy(final JSONObject root) {
        final long now = System.currentTimeMillis();
        subPageHead("学习", Store.courses(root).length() + " 门课程");
        JSONArray arr = Store.courses(root);
        if (arr.length() == 0) {
            content.addView(emptyCard(R.drawable.ic_list,
                    "还没有课程", "添加课程"));
        }
        for (int i = 0; i < arr.length(); i++) {
            final JSONObject c = arr.optJSONObject(i);
            if (c == null) continue;
            LinearLayout card = cardLayout();
            LinearLayout top = new LinearLayout(this);
            top.setOrientation(LinearLayout.HORIZONTAL);
            top.setGravity(Gravity.CENTER_VERTICAL);
            TextView t = tv(c.optString("title"), 16.5f, INK, true);
            t.setPadding(0, 0, 0, 0);
            top.addView(t, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView pct = tv(Store.coursePercent(c) + "%", 18, TEAL_DEEP, true);
            pct.setPadding(0, 0, 0, 0);
            top.addView(pct);
            card.addView(top);
            String sub = "进度 " + c.optInt("done") + " / " + Math.max(1, c.optInt("total"));
            if (c.optLong("examAt") > 0) {
                long d = Store.daysUntil(c.optLong("examAt"), now);
                sub += " · 目标日 " + Store.fmtDate(c.optLong("examAt"))
                        + (d > 0 ? "（还剩 " + d + " 天）" : d == 0 ? "（就是今天）" : "（已过）");
            }
            TextView s = tv(sub, 13, MUTED, false);
            s.setPadding(0, dp(3), 0, 0);
            card.addView(s);
            FrameLayout track = new FrameLayout(this);
            track.setBackground(rounded(SOFT2, dp(4), 0));
            LinearLayout.LayoutParams trackLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(8));
            trackLp.setMargins(0, dp(12), 0, dp(4));
            track.setLayoutParams(trackLp);
            float frac = Store.coursePercent(c) / 100f;
            if (frac > 0) {
                LinearLayout barRow = new LinearLayout(this);
                barRow.setOrientation(LinearLayout.HORIZONTAL);
                View fill = new View(this);
                fill.setBackground(rounded(TEAL, dp(4), 0));
                barRow.addView(fill, new LinearLayout.LayoutParams(0, dp(8),
                        Math.max(frac, 0.03f)));
                View rest = new View(this);
                barRow.addView(rest, new LinearLayout.LayoutParams(0, dp(8),
                        Math.max(1f - frac, 0.001f)));
                track.addView(barRow, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, dp(8)));
            }
            card.addView(track);
            card.addView(btnRow(
                    pillButton(0, "−1", false, new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            adjustCourse(root, c, -1);
                        }
                    }),
                    pillButton(0, "＋1 完成", true, new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            adjustCourse(root, c, 1);
                        }
                    }),
                    pillButton(R.drawable.ic_bell, "复习提醒", false,
                            new View.OnClickListener() {
                                @Override public void onClick(View v) {
                                    createPlanQuick(root,
                                            "复习：" + c.optString("title"), "学习",
                                            now + 24L * 3600 * 1000);
                                }
                            })));
            card.addView(btnRow(
                    pillButton(R.drawable.ic_edit, "编辑", false,
                            new View.OnClickListener() {
                                @Override public void onClick(View v) {
                                    editCourseId = c.optString("id");
                                    render();
                                }
                            }),
                    pillButton(R.drawable.ic_calendar, "设目标日", false,
                            new View.OnClickListener() {
                                @Override public void onClick(View v) {
                                    showDateSheet("选择目标日",
                                            c.optLong("examAt") > 0 ? c.optLong("examAt") : now,
                                            new DatePickCallback() {
                                                @Override public void onDate(long dayStart) {
                                                    try {
                                                        c.put("examAt", dayStart);
                                                    } catch (Exception ignored) {}
                                                    saveAndRender(root);
                                                }
                                            });
                                }
                            }),
                    pillButton(R.drawable.ic_trash, "删除", false,
                            new View.OnClickListener() {
                                @Override public void onClick(View v) {
                                    deleteWithUndo(root, Store.courses(root), c, null);
                                }
                            })));
            feedback(card);
            card.setContentDescription(c.optString("title") + "，编辑课程");
            card.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { editCourseId = c.optString("id"); render(); }
            });
            content.addView(card);
        }

        final JSONObject editingCourse = editCourseId == null ? null
                : Store.findById(Store.courses(root), editCourseId);
        LinearLayout form = formCard();
        form.addView(formLabel(editingCourse != null ? "编辑课程 / 目标" : "添加课程 / 目标"));
        final EditText titleIn = textInput("如 高等数学 / 背单词",
                editingCourse != null ? editingCourse.optString("title") : "");
        form.addView(titleIn);
        form.addView(formLabel("总章节 / 总量"));
        final EditText totalIn = numInput("例如 12",
                editingCourse != null ? String.valueOf(Math.max(1, editingCourse.optInt("total"))) : "", false);
        form.addView(totalIn);
        form.addView(btnRow(pillButton(R.drawable.ic_plus,
                editingCourse != null ? "保存修改" : "添加", true,
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        String title = titleIn.getText().toString().trim();
                        if (title.isEmpty()) { toast("先写课程名"); return; }
                        try {
                            if (editingCourse != null) {
                                editingCourse.put("title", cap(title, 100));
                                editingCourse.put("total", (int) Math.max(
                                        Math.max(1, editingCourse.optInt("done")),
                                        Math.min(100000, parseNum(totalIn, 10))));
                                editCourseId = null;
                                toast("已保存");
                            } else {
                                JSONObject c = new JSONObject();
                                c.put("id", Store.newId());
                                c.put("title", cap(title, 100));
                                c.put("total", (int) Math.max(1,
                                        Math.min(100000, parseNum(totalIn, 10))));
                                c.put("done", 0);
                                c.put("examAt", 0);
                                c.put("createdAt", now);
                                Store.courses(root).put(c);
                                toast("已添加");
                            }
                        } catch (Exception ignored) {}
                        saveAndRender(root);
                    }
                })));
        content.addView(formEntry("添加课程 / 目标",
                editingCourse != null ? "编辑课程 / 目标" : "添加课程 / 目标",
                form, editingCourse != null));
    }

    private void adjustCourse(JSONObject root, JSONObject c, int delta) {
        try {
            int total = Math.max(1, c.optInt("total"));
            c.put("done", Math.max(0, Math.min(total, c.optInt("done") + delta)));
        } catch (Exception ignored) {}
        saveAndRender(root);
    }

    // ---------- 每日复盘 ----------

    private void renderDiary(final JSONObject root) {
        final long now = System.currentTimeMillis();
        subPageHead("每日复盘", Store.diary(root).length() + " 条");
        final JSONObject today = Store.diaryForDay(root, now);
        final String[] moods = {"😊 开心", "🙂 平稳", "💪 充实", "😴 疲惫", "😟 焦虑"};
        final String[] picked = {today == null ? moods[1] : today.optString("mood", moods[1])};
        LinearLayout form = formCard();
        form.addView(formLabel("今天心情"));
        LinearLayout moodRow = chipRow();
        final TextView[] moodChips = new TextView[moods.length];
        for (int i = 0; i < moods.length; i++) {
            final int idx = i;
            moodChips[i] = selectChip(moods[i].substring(moods[i].indexOf(' ') + 1), moods[i].equals(picked[0]));
            moodChips[i].setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    picked[0] = moods[idx];
                    for (int j = 0; j < moods.length; j++) {
                        styleSelectChip(moodChips[j], j == idx);
                    }
                }
            });
            moodRow.addView(moodChips[i], chipLp());
        }
        form.addView(moodRow);
        form.addView(formLabel("一句话复盘"));
        final EditText textIn = modernInput("今天最重要的一件事是…",
                today == null ? "" : today.optString("text"), 16, false);
        
        textIn.setMinLines(2);
        form.addView(textIn);
        form.addView(btnRow(pillButton(R.drawable.ic_check, "保存今天的复盘", true,
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        JSONObject rec = Store.upsertDiary(root, now);
                        try {
                            rec.put("mood", picked[0]);
                            rec.put("text", cap(textIn.getText().toString().trim(), 1000));
                        } catch (Exception ignored) {}
                        toast("已保存");
                        saveAndRender(root);
                    }
                })));
        content.addView(form);

        content.addView(sectionTitle("过往复盘"));
        JSONArray arr = Store.diary(root);
        boolean any = false;
        for (int i = arr.length() - 1; i >= 0; i--) {
            JSONObject rec = arr.optJSONObject(i);
            if (rec == null || Store.sameDay(rec.optLong("date"), now)) continue;
            any = true;
            LinearLayout rowCard = cardLayout();
            TextView t = tv(Store.fmtDate(rec.optLong("date")) + " · "
                    + rec.optString("mood"), 15, INK, true);
            t.setPadding(0, 0, 0, 0);
            rowCard.addView(t);
            if (!rec.optString("text").isEmpty()) {
                TextView s = tv(rec.optString("text"), 14, MUTED, false);
                s.setPadding(0, dp(4), 0, 0);
                rowCard.addView(s);
            }
            final JSONObject diaryRec = rec;
            feedback(rowCard);
            rowCard.setContentDescription("查看复盘详情");
            rowCard.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    showTextDetail(Store.fmtDate(diaryRec.optLong("date")) + " · "
                            + diaryRec.optString("mood"),
                            diaryRec.optString("text").isEmpty()
                                    ? "这一天只记了心情" : diaryRec.optString("text"));
                }
            });
            content.addView(rowCard);
        }
        if (!any) content.addView(emptyCard(R.drawable.ic_edit,
                "还没有复盘", ""));
    }

    // ---------- 行为计时器 (v1.7) ----------

    private String fmtDuration(long seconds) {
        if (seconds < 0) seconds = 0;
        long h = seconds / 3600, m = (seconds % 3600) / 60, s = seconds % 60;
        if (h > 0) return String.format("%d:%02d:%02d", h, m, s);
        return String.format("%02d:%02d", m, s);
    }

    /** Ticking hero duration with seconds: 45秒 / 37分02秒 /
     *  2时05分09秒 / 2天03时05分09秒. */
    private String heroDurationCnSec(long seconds) {
        long s = Math.max(0, seconds);
        if (s < 60) return s + "秒";
        long m = s / 60, sec = s % 60;
        if (m < 60) return m + "分" + String.format("%02d", sec) + "秒";
        long h = m / 60;
        if (h < 24) return h + "时" + String.format("%02d", m % 60)
                + "分" + String.format("%02d", sec) + "秒";
        return (h / 24) + "天" + String.format("%02d", h % 24) + "时"
                + String.format("%02d", m % 60) + "分"
                + String.format("%02d", sec) + "秒";
    }

    private String fmtDurationCn(long seconds) {
        if (seconds < 60) return seconds + " 秒";
        long m = seconds / 60;
        if (m < 60) return m + " 分钟" + (seconds % 60 > 0 ? " " + (seconds % 60) + " 秒" : "");
        if (m >= 1440) return (m / 1440) + " 天"
                + ((m % 1440) / 60 > 0 ? " " + ((m % 1440) / 60) + " 小时" : "");
        return (m / 60) + " 小时" + (m % 60 > 0 ? " " + (m % 60) + " 分钟" : "");
    }

    private long activeElapsedSec(JSONObject active, long now) {
        return Math.max(0, (now - active.optLong("startedAt")) / 1000);
    }

    private void renderFocusTimer(final JSONObject root) {
        final long now = System.currentTimeMillis();
        subPageHead("行为计时", "今日 " + fmtDurationCn(Store.timingTotalSeconds(root, Store.startOfDay(now), now + 1)));
        final JSONObject active = Store.activeTimer(root);
        if (active != null) {
            final boolean countdown = "countdown".equals(active.optString("mode"));
            LinearLayout card = cardLayout();
            card.setGravity(Gravity.CENTER_HORIZONTAL);
            TextView mode = tv(countdown ? "倒计时中" : "正计时中", 13, TEAL_DEEP, true);
            mode.setGravity(Gravity.CENTER);
            card.addView(mode);
            TextView title = tv(active.optString("title"), 20, INK, true);
            title.setGravity(Gravity.CENTER);
            title.setPadding(0, dp(4), 0, 0);
            card.addView(title);
            final TextView clock = tv("", 52, INK, true);
            clock.setFontFeatureSettings("tnum");
            clock.setGravity(Gravity.CENTER);
            clock.setPadding(0, dp(10), 0, dp(4));
            card.addView(clock);
            final TextView hint = tv("", 13, MUTED, false);
            hint.setGravity(Gravity.CENTER);
            card.addView(hint);
            final Runnable[] tick = new Runnable[1];
            tick[0] = new Runnable() {
                @Override public void run() {
                    if (!clock.isAttachedToWindow()) return;
                    long n = System.currentTimeMillis();
                    if (countdown) {
                        long remain = Math.max(0,
                                (active.optLong("endsAt") - n) / 1000);
                        clock.setText(fmtDuration(remain));
                        hint.setText(remain > 0
                                ? Store.fmtTime(active.optLong("endsAt")) + " 结束"
                                 : "时间到，待确认");
                    } else {
                        clock.setText(fmtDuration(activeElapsedSec(active, n)));
                        hint.setText(Store.fmtTime(active.optLong("startedAt"))
                                + " 开始 · 切页或关掉 App 都不会丢");
                    }
                    clock.postDelayed(tick[0], 500);
                }
            };
            clock.post(tick[0]);
            JSONArray cps = active.optJSONArray("checkpoints");
            if (cps != null && cps.length() > 0) {
                LinearLayout cpBox = new LinearLayout(this);
                cpBox.setOrientation(LinearLayout.VERTICAL);
                cpBox.setPadding(dp(14), dp(10), dp(14), dp(10));
                cpBox.setBackground(rounded(SOFT2, dp(16), 0));
                TextView cpHead = tv("已记 " + cps.length() + " 次", 13, TEAL_DEEP, true);
                cpHead.setPadding(0, 0, 0, dp(4));
                cpBox.addView(cpHead);
                for (int i = 0; i < cps.length(); i++) {
                    JSONObject cp = cps.optJSONObject(i);
                    if (cp == null) continue;
                    TextView line = tv("第 " + (i + 1) + " 次 · "
                            + new java.text.SimpleDateFormat("HH:mm:ss",
                                    java.util.Locale.CHINA)
                                    .format(new java.util.Date(cp.optLong("at")))
                            + " · 已用 " + fmtDuration(cp.optLong("elapsedSec"))
                            + " · 本段 " + fmtDuration(cp.optLong("lapSec")),
                            13, MUTED, false);
                    line.setPadding(0, dp(2), 0, dp(2));
                    cpBox.addView(line);
                }
                LinearLayout.LayoutParams cpLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
                cpLp.setMargins(0, dp(12), 0, 0);
                cpBox.setLayoutParams(cpLp);
                card.addView(cpBox);
            }
            card.addView(btnRow(
                    pillButton(R.drawable.ic_timer, "记一次", false,
                            new View.OnClickListener() {
                                @Override public void onClick(View v) {
                                    JSONObject r = Store.load(MainActivity.this);
                                    JSONObject a = Store.activeTimer(r);
                                    long elapsed = Store.addCheckpoint(a,
                                            System.currentTimeMillis());
                                    if (elapsed >= 0) {
                                        Store.save(MainActivity.this, r);
                                        toast("已记一次 · " + fmtDuration(elapsed));
                                    }
                                    render();
                                }
                            }),
                    pillButton(R.drawable.ic_check, "结束并确认", true,
                            new View.OnClickListener() {
                                @Override public void onClick(View v) {
                                    showTimerConfirm(root);
                                }
                            })));
            card.addView(btnRow(pillButton(R.drawable.ic_close, "取消计时", false,
                    new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            confirmCancelTimer(root);
                        }
                    })));
            content.addView(card);
        } else {
            LinearLayout form = formCard();
            LinearLayout modeRow = chipRow();
            final TextView upChip = selectChip("正计时", !timerCountdownMode);
            final TextView downChip = selectChip("倒计时", timerCountdownMode);
            upChip.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    timerCountdownMode = false; render();
                }
            });
            downChip.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    timerCountdownMode = true; render();
                }
            });
            modeRow.addView(upChip, chipLp());
            modeRow.addView(downChip, chipLp());
            form.addView(modeRow);
            form.addView(formLabel("行为名称"));
            final EditText titleIn = textInput("如 看书 / 写小说 / 健身", timerDraftTitle);
            form.addView(titleIn);
            form.addView(formLabel("常用标签（点选填入，自定义名称会自动记住）"));
            LinearLayout tagRow = new LinearLayout(this);
            tagRow.setOrientation(LinearLayout.HORIZONTAL);
            List<String> tags = Store.timingTags(root);
            for (int i = 0; i < Math.min(tags.size(), 5); i++) {
                final String tag = tags.get(i);
                TextView chip = selectChip(tag, tag.equals(timerDraftTitle));
                chip.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        timerDraftTitle = tag;
                        titleIn.setText(tag);
                        titleIn.setSelection(tag.length());
                    }
                });
                tagRow.addView(chip, chipLp());
            }
            form.addView(tagRow);
            final EditText minutesIn;
            if (timerCountdownMode) {
                form.addView(formLabel("倒计时时长（分钟）"));
                LinearLayout presetRow = new LinearLayout(this);
                presetRow.setOrientation(LinearLayout.HORIZONTAL);
                JSONObject presetSt = Store.settings(root);
                final int[] presets = {
                        Store.paramInt(presetSt, "timerPreset1", 10, 1, 240),
                        Store.paramInt(presetSt, "timerPreset2", 25, 1, 240),
                        Store.paramInt(presetSt, "timerPreset3", 30, 1, 240),
                        Store.paramInt(presetSt, "timerPreset4", 45, 1, 240),
                        Store.paramInt(presetSt, "timerPreset5", 60, 1, 240)};
                for (final int p : presets) {
                    TextView chip = selectChip(p + "分", timerDraftMinutes == p);
                    chip.setOnClickListener(new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            timerDraftMinutes = p;
                            timerDraftTitle = titleIn.getText().toString().trim();
                            render();
                        }
                    });
                    presetRow.addView(chip, chipLp());
                }
                form.addView(presetRow);
                minutesIn = numInput("自定义分钟", String.valueOf(timerDraftMinutes), false);
                form.addView(minutesIn);
            } else {
                minutesIn = null;
            }
            form.addView(btnRow(pillButton(R.drawable.ic_timer,
                    timerCountdownMode ? "开始倒计时" : "开始计时", true,
                    new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            String title = titleIn.getText().toString().trim();
                            if (title.isEmpty()) title = "专注";
                            int minutes = minutesIn == null ? 0
                                    : (int) Math.max(1, Math.min(1440,
                                    parseNum(minutesIn, timerDraftMinutes)));
                            startFocusTimer(root, title, timerCountdownMode, minutes);
                        }
                    })));
            content.addView(form);
        }

        // stats
        long startToday = Store.startOfDay(now);
        long weekFrom = startToday - 6L * 24 * 3600 * 1000;
        LinearLayout statsRow = new LinearLayout(this);
        statsRow.setOrientation(LinearLayout.HORIZONTAL);
        statsRow.addView(statCard(fmtDurationCn(
                Store.timingTotalSeconds(root, startToday, now + 1)), "今日总时长"));
        statsRow.addView(statCard(fmtDurationCn(
                Store.timingTotalSeconds(root, weekFrom, now + 1)), "本周总时长"));
        int doneCount = 0;
        for (int i = 0; i < Store.timings(root).length(); i++) {
            JSONObject r0 = Store.timings(root).optJSONObject(i);
            if (r0 != null && !"cancelled".equals(r0.optString("status"))) doneCount++;
        }
        statsRow.addView(statCard(String.valueOf(doneCount), "完成次数"));
        content.addView(statsRow);

        Map<String, Integer> byTitle = Store.timingByTitle(root, weekFrom, now + 1);
        if (!byTitle.isEmpty()) {
            content.addView(sectionTitle("本周按行为汇总"));
            LinearLayout card = cardLayout();
            for (Map.Entry<String, Integer> e : byTitle.entrySet()) {
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setPadding(0, dp(6), 0, dp(6));
                TextView t = tv(e.getKey(), 15, INK, true);
                t.setPadding(0, 0, 0, 0);
                row.addView(t, new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                TextView s = tv(fmtDurationCn(e.getValue()), 14, TEAL_DEEP, true);
                s.setPadding(0, 0, 0, 0);
                row.addView(s);
                card.addView(row);
            }
            content.addView(card);
        }

        content.addView(sectionTitle("计时历史"));
        JSONArray arr = Store.timings(root);
        if (arr.length() == 0) {
            content.addView(emptyCard(R.drawable.ic_timer,
                    "还没有计时记录", ""));
        }
        for (int i = arr.length() - 1; i >= 0; i--) {
            final JSONObject rec = arr.optJSONObject(i);
            if (rec == null) continue;
            boolean cancelled = "cancelled".equals(rec.optString("status"));
            LinearLayout rowCard = cardLayout();
            TextView t = tv(rec.optString("title") + " · "
                    + fmtDurationCn(rec.optLong("seconds"))
                    + (cancelled ? " · 已取消" : ""),
                    15.5f, cancelled ? MUTED : INK, true);
            t.setPadding(0, 0, 0, 0);
            if (cancelled) t.setPaintFlags(t.getPaintFlags()
                    | android.graphics.Paint.STRIKE_THRU_TEXT_FLAG);
            rowCard.addView(t);
            TextView s = tv(Store.fmtDateTime(rec.optLong("startedAt")) + " – "
                    + Store.fmtTime(rec.optLong("endedAt"))
                    + ("countdown".equals(rec.optString("mode")) ? " · 倒计时" : " · 正计时")
                    + (cancelled ? " · 已取消（不计入统计）" : ""),
                    13, cancelled ? RED_TEXT : MUTED, false);
            s.setPadding(0, dp(3), 0, 0);
            rowCard.addView(s);
            JSONArray recCps = rec.optJSONArray("checkpoints");
            if (recCps != null && recCps.length() > 0) {
                StringBuilder sb = new StringBuilder("记了 " + recCps.length() + " 次：");
                for (int k = 0; k < recCps.length(); k++) {
                    JSONObject cp = recCps.optJSONObject(k);
                    if (cp == null) continue;
                    if (k > 0) sb.append("、");
                    sb.append(new java.text.SimpleDateFormat("HH:mm:ss",
                                    java.util.Locale.CHINA)
                            .format(new java.util.Date(cp.optLong("at"))))
                            .append("（").append(fmtDuration(cp.optLong("elapsedSec")))
                            .append("）");
                }
                TextView cpTv = tv(sb.toString(), 12.5f, FAINT, false);
                cpTv.setPadding(0, dp(3), 0, 0);
                cpTv.setLineSpacing(dp(2), 1f);
                rowCard.addView(cpTv);
            }
            rowCard.addView(btnRow(
                    pillButton(R.drawable.ic_edit, "改名称", false,
                            new View.OnClickListener() {
                                @Override public void onClick(View v) {
                                    showTimingRename(root, rec);
                                }
                            }),
                    pillButton(R.drawable.ic_trash, "删除", false,
                            new View.OnClickListener() {
                                @Override public void onClick(View v) {
                                    deleteWithUndo(root, Store.timings(root), rec, null);
                                }
                            })));
            feedback(rowCard);
            rowCard.setContentDescription(rec.optString("title") + "，修改行为名称");
            rowCard.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { showTimingRename(root, rec); }
            });
            content.addView(rowCard);
        }
    }

    private void startFocusTimer(JSONObject root, String title,
                                 boolean countdown, int minutes) {
        long now = System.currentTimeMillis();
        try {
            JSONObject active = new JSONObject();
            active.put("mode", countdown ? "countdown" : "up");
            active.put("title", cap(title, 100));
            active.put("startedAt", now);
            active.put("endsAt", countdown ? now + minutes * 60000L : 0);
            root.put("activeTimer", active);
            Store.rememberTimingTag(root, title);
            if (countdown) {
                // reuse the existing short-timer popup/notification pipeline
                JSONObject t = new JSONObject();
                String timerId = Store.newId();
                t.put("id", timerId);
                t.put("title", "计时结束：" + cap(title, 60));
                t.put("internal", true);
                t.put("triggerAt", now + minutes * 60000L);
                t.put("intervalMinutes", 0);
                t.put("windowStartMin", 540);
                t.put("windowEndMin", 1080);
                t.put("snoozeMinutes", 5);
                t.put("createdAt", now);
                Store.timers(root).put(t);
                active.put("notifyTimerId", timerId);
            }
        } catch (Exception ignored) {}
        Store.save(this, root);
        Scheduler.rescheduleAll(this);
        toast(countdown ? "倒计时开始" : "开始计时");
        render();
    }

    private void clearActiveTimer(JSONObject root) {
        JSONObject active = Store.activeTimer(root);
        if (active != null && !active.optString("notifyTimerId").isEmpty()) {
            Store.removeById(Store.timers(root), active.optString("notifyTimerId"));
        }
        try { root.put("activeTimer", new JSONObject()); } catch (Exception ignored) {}
    }

    /** Cancel requires confirmation; the cancelled record is retained. */
    private void confirmCancelTimer(final JSONObject root) {
        final JSONObject active = Store.activeTimer(root);
        if (active == null) return;
        long elapsed = activeElapsedSec(active, System.currentTimeMillis());
        showConfirmSheet("取消这次计时？",
                "「" + active.optString("title") + "」已计 " + fmtDurationCn(elapsed)
                        + "。取消后记录会保留在历史里并标为已取消，不计入统计。",
                "确认取消", new Runnable() {
                    @Override public void run() {
                        JSONObject r = Store.load(MainActivity.this);
                        JSONObject a = Store.activeTimer(r);
                        if (a != null) {
                            JSONArray arr = r.optJSONArray("timings");
                            if (arr == null) {
                                arr = new JSONArray();
                                try { r.put("timings", arr); } catch (Exception ignored) {}
                            }
                            arr.put(Store.timingRecord(a, a.optString("title"),
                                    System.currentTimeMillis(), "cancelled"));
                            clearActiveTimer(r);
                            Store.save(MainActivity.this, r);
                            Scheduler.rescheduleAll(MainActivity.this);
                        }
                        toast("已取消");
                        render();
                    }
                });
    }

    private void showTimerConfirm(final JSONObject root) {
        final JSONObject active = Store.activeTimer(root);
        if (active == null) return;
        final long now = System.currentTimeMillis();
        final boolean countdown = "countdown".equals(active.optString("mode"));
        final long endedAt = countdown
                ? Math.min(now, Math.max(active.optLong("startedAt"),
                        active.optLong("endsAt")))
                : now;
        final long seconds = Math.max(1,
                (endedAt - active.optLong("startedAt")) / 1000);
        final Dialog dialog = bottomSheet();
        LinearLayout sheet = sheetLayout(dialog);
        sheet.addView(sheetTitle("结束计时，确认保存？"));
        TextView sub = tv("时长 " + fmtDurationCn(seconds) + "（"
                + Store.fmtTime(active.optLong("startedAt")) + " – "
                + Store.fmtTime(endedAt) + "）", 14, MUTED, false);
        sub.setPadding(dp(4), 0, dp(4), dp(10));
        sheet.addView(sub);
        JSONArray cps = active.optJSONArray("checkpoints");
        if (cps != null && cps.length() > 0) {
            StringBuilder sb = new StringBuilder("记了 " + cps.length() + " 次：");
            for (int i = 0; i < cps.length(); i++) {
                JSONObject cp = cps.optJSONObject(i);
                if (cp == null) continue;
                if (i > 0) sb.append("、");
                sb.append(new java.text.SimpleDateFormat("HH:mm:ss",
                                java.util.Locale.CHINA)
                        .format(new java.util.Date(cp.optLong("at"))))
                        .append("（已用 ").append(fmtDuration(cp.optLong("elapsedSec")))
                        .append("，本段 ").append(fmtDuration(cp.optLong("lapSec")))
                        .append("）");
            }
            TextView cpTv = tv(sb.toString(), 13, TEAL_DEEP, false);
            cpTv.setPadding(dp(4), 0, dp(4), dp(10));
            cpTv.setLineSpacing(dp(3), 1f);
            sheet.addView(cpTv);
        }
        final EditText titleIn = textInput("行为名称", active.optString("title"));
        sheet.addView(titleIn);
        sheet.addView(btnRow(
                pillButton(R.drawable.ic_check, "确认保存", true,
                        new View.OnClickListener() {
                            @Override public void onClick(View v) {
                                String title = titleIn.getText().toString().trim();
                                if (title.isEmpty()) title = active.optString("title");
                                try {
                                    JSONArray a = root.optJSONArray("timings");
                                    if (a == null) {
                                        a = new JSONArray();
                                        root.put("timings", a);
                                    }
                                    a.put(Store.timingRecord(active, cap(title, 100),
                                            endedAt, "done"));
                                    Store.rememberTimingTag(root, title);
                                } catch (Exception ignored) {}
                                clearActiveTimer(root);
                                Store.save(MainActivity.this, root);
                                Scheduler.rescheduleAll(MainActivity.this);
                                dialog.dismiss();
                                toast("已保存 " + fmtDurationCn(seconds));
                                render();
                            }
                        }),
                pillButton(R.drawable.ic_close, "取消计时", false,
                        new View.OnClickListener() {
                            @Override public void onClick(View v) {
                                dialog.dismiss();
                                confirmCancelTimer(root);
                            }
                        })));
        showSheet(dialog, sheet);
    }

    private void showTimingRename(final JSONObject root, final JSONObject rec) {
        final Dialog dialog = bottomSheet();
        LinearLayout sheet = sheetLayout(dialog);
        sheet.addView(sheetTitle("修改行为名称"));
        final EditText titleIn = textInput("行为名称", rec.optString("title"));
        sheet.addView(titleIn);
        sheet.addView(btnRow(pillButton(R.drawable.ic_check, "保存", true,
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        String title = titleIn.getText().toString().trim();
                        if (!title.isEmpty()) {
                            try { rec.put("title", cap(title, 100)); }
                            catch (Exception ignored) {}
                            Store.rememberTimingTag(root, title);
                        }
                        dialog.dismiss();
                        saveAndRender(root);
                    }
                })));
        showSheet(dialog, sheet);
    }

    // ---------- v2.0 life-OS modules ----------

    private String habitSummary(JSONObject root, long now) {
        JSONArray a = Store.habits(root);
        if (a.length() == 0) return "养成一个小习惯，连续打卡";
        int done = 0;
        for (int i = 0; i < a.length(); i++) {
            JSONObject h = a.optJSONObject(i);
            if (h != null && Store.habitCheckedOn(h, now)) done++;
        }
        return "今日打卡 " + done + "/" + a.length();
    }

    private String pomodoroSummary(JSONObject root) {
        JSONObject a = Store.activePomodoro(root);
        if (a == null) return "25 分钟专注 + 5 分钟休息";
        return ("break".equals(a.optString("phase")) ? "休息中 · " : "专注中 · ")
                + a.optString("title") + " 第" + a.optInt("cycle", 1) + "轮";
    }

    private String moneySummary(JSONObject root, long now) {
        long[] t = Store.expenseMonthTotals(root, now);
        return "本月支出 ¥" + fmtMoney(t[0]) + " · 收入 ¥" + fmtMoney(t[1]);
    }

    private String countdownSummary(JSONObject root, long now) {
        java.util.List<JSONObject> list = Store.sortedCountdowns(root);
        if (list.isEmpty()) return "0 个";
        JSONObject o = list.get(0);
        long d = Store.countdownDays(o, now);
        return o.optString("title") + (d >= 0 ? " 还有 " + d + " 天" : " 已过 " + (-d) + " 天");
    }

    private String fmtMoney(long cents) {
        long yuan = cents / 100;
        long fen = Math.abs(cents % 100);
        return fen == 0 ? String.valueOf(yuan)
                : yuan + "." + (fen < 10 ? "0" : "") + fen;
    }

    private void addPinnedCountdown(final JSONObject root, long now) {
        JSONObject o = Store.pinnedCountdown(root);
        if (o == null) return;
        long d = Store.countdownDays(o, now);
        LinearLayout card = cardLayout();
        card.setBackground(ripple(rounded(ACCENT_FILL, dp(16), 0), 0x33FFFFFF));
        TextView t = tv("置顶 · " + o.optString("title"), 16, ON_ACCENT, true);
        t.setPadding(0, 0, 0, 0);
        card.addView(t);
        TextView s = tv(d > 0 ? "还有 " + d + " 天 · " + Store.fmtDate(o.optLong("date"))
                : d == 0 ? "就是今天 · " + Store.fmtDate(o.optLong("date"))
                : "已过 " + (-d) + " 天 · " + Store.fmtDate(o.optLong("date")),
                13, ON_ACCENT, false);
        s.setPadding(0, dp(3), 0, 0);
        card.addView(s);
        feedback(card);
        card.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { switchTab(14); }
        });
        content.addView(card);
    }

    private void addHabitRowToday(final JSONObject root, final long now) {
        JSONArray a = Store.habits(root);
        if (a.length() == 0) return;
        content.addView(sectionTitle("今日习惯"));
        LinearLayout card = cardLayout();
        for (int i = 0; i < a.length(); i++) {
            final JSONObject h = a.optJSONObject(i);
            if (h == null) continue;
            boolean checked = Store.habitCheckedOn(h, now);
            LinearLayout row = new LinearLayout(this);
            row.setTag("habitRow:" + h.optString("id"));
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(7), 0, dp(7));
            FrameLayout circle = new FrameLayout(this);
            GradientDrawable cd = new GradientDrawable();
            cd.setShape(GradientDrawable.OVAL);
            cd.setColor(checked ? ACCENT_FILL : CARD);
            cd.setStroke(dp(2), TEAL_DEEP);
            circle.setBackground(cd);
            if (checked) {
                ImageView ck = icon(R.drawable.ic_check, ON_ACCENT, 15);
                FrameLayout.LayoutParams ckLp = new FrameLayout.LayoutParams(dp(15), dp(15));
                ckLp.gravity = Gravity.CENTER;
                circle.addView(ck, ckLp);
            }
            FrameLayout circleHit = new FrameLayout(this);
            FrameLayout.LayoutParams cLp = new FrameLayout.LayoutParams(dp(28), dp(28));
            cLp.gravity = Gravity.CENTER;
            circleHit.addView(circle, cLp);
            // v3.5 click norm: circle = independent 48dp check target,
            // rest of row opens the habit page (detail), never both.
            circleHit.setBackground(ripple(rounded(0, dp(24), 0), accentAlpha(0x1A)));
            feedback(circleHit);
            circleHit.setContentDescription((checked ? "取消打卡 " : "打卡 ")
                    + h.optString("title"));
            final TextView[] streakRef = new TextView[1];
            circleHit.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    // v5.4 in place: toggle, save, repaint only this
                    // circle + streak text. No page/region refresh.
                    boolean on = Store.toggleHabitCheck(h, now);
                    Store.save(MainActivity.this, root);
                    updateHabitCircle(circle, on);
                    if (streakRef[0] != null) streakRef[0].setText(
                            "连续 " + Store.habitStreak(h, now) + " 天");
                    v.setContentDescription((on ? "取消打卡 " : "打卡 ")
                            + h.optString("title"));
                    if (on) popCheckVisual(circle);
                }
            });
            row.addView(circleHit, new LinearLayout.LayoutParams(dp(48), dp(48)));
            row.setBackground(ripple(rounded(0, dp(12), 0), accentAlpha(0x0E)));
            feedback(row);
            row.setContentDescription(h.optString("title") + "，查看习惯详情");
            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { switchTab(11); }
            });
            TextView t = tv(h.optString("title"), 15.5f, INK, true);
            t.setPadding(dp(12), 0, 0, 0);
            row.addView(t, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView s = tv("连续 " + Store.habitStreak(h, now) + " 天",
                    12.5f, TEAL_DEEP, true);
            streakRef[0] = s;
            s.setPadding(0, 0, 0, 0);
            row.addView(s);
            ImageView chev = icon(R.drawable.ic_chevron, FAINT, 15);
            LinearLayout.LayoutParams chevLp =
                    new LinearLayout.LayoutParams(dp(15), dp(15));
            chevLp.setMargins(dp(6), 0, 0, 0);
            row.addView(chev, chevLp);
            card.addView(row);
        }
        content.addView(card);
    }

    // ----- 习惯打卡 -----

    private View heatmapView(JSONObject habit, long now) {
        // last N weeks (parameter), columns = weeks, rows = Mon..Sun
        final long startToday = Store.startOfDay(now);
        int dow = Store.dowMon1(Store.cal(now));
        final long thisMonday = startToday - (dow - 1) * 24L * 3600 * 1000;
        final JSONObject h = habit;
        View v = new View(this) {
            @Override protected void onDraw(Canvas canvas) {
                super.onDraw(canvas);
                float w = getWidth();
                int cols = heatmapWeeks;
                float cell = Math.min(dp(13), (w - (cols - 1) * dp(3)) / cols);
                float gap = dp(3);
                Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
                for (int col = 0; col < cols; col++) {
                    long monday = thisMonday - (cols - 1 - col) * 7L * 24 * 3600 * 1000;
                    for (int row = 0; row < 7; row++) {
                        long day = monday + row * 24L * 3600 * 1000;
                        if (day > startToday) continue;
                        boolean on = Store.habitCheckedOn(h, day);
                        p.setColor(on ? TEAL : SOFT2);
                        float x = col * (cell + gap);
                        float y = row * (cell + gap);
                        canvas.drawRoundRect(x, y, x + cell, y + cell,
                                dp(4), dp(4), p);
                    }
                }
            }
        };
        v.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(7 * 16)));
        return v;
    }

    private void renderHabits(final JSONObject root) {
        final long now = System.currentTimeMillis();
        subPageHead("习惯打卡", Store.habits(root).length() + " 个习惯");
        JSONArray a = Store.habits(root);
        if (a.length() == 0) {
            content.addView(emptyCard(R.drawable.ic_check,
                    "还没有习惯", "添加习惯"));
        }
        for (int i = 0; i < a.length(); i++) {
            final JSONObject h = a.optJSONObject(i);
            if (h == null) continue;
            boolean checked = Store.habitCheckedOn(h, now);
            final int weekly = Math.max(1, Math.min(7, h.optInt("weeklyTarget", 7)));
            long monday = Store.startOfDay(now)
                    - (Store.dowMon1(Store.cal(now)) - 1) * 24L * 3600 * 1000;
            int weekDone = Store.habitChecksInRange(h, monday, now + 1);
            LinearLayout card = cardLayout();
            LinearLayout head = new LinearLayout(this);
            head.setOrientation(LinearLayout.HORIZONTAL);
            head.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout texts = new LinearLayout(this);
            texts.setOrientation(LinearLayout.VERTICAL);
            TextView t = tv(h.optString("title"), 17, INK, true);
            t.setPadding(0, 0, 0, 0);
            t.setSingleLine(true);
            t.setEllipsize(android.text.TextUtils.TruncateAt.END);
            texts.addView(t);
            TextView s = tv("连续 " + Store.habitStreak(h, now) + " 天 · 本周 "
                    + weekDone + "/" + weekly + " · 30天 "
                    + Store.habitRate30(h, now) + "%", 12.5f, MUTED, false);
            s.setSingleLine(true);
            s.setEllipsize(android.text.TextUtils.TruncateAt.END);
            s.setPadding(0, dp(3), 0, 0);
            texts.addView(s);
            head.addView(texts, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView checkBtn = tv(checked ? "✓ 已打卡" : "打卡", 14.5f,
                    checked ? TEAL_DEEP : ON_ACCENT, true);
            checkBtn.setGravity(Gravity.CENTER);
            checkBtn.setMinHeight(dp(48));
            checkBtn.setPadding(dp(14), dp(11), dp(14), dp(11));
            checkBtn.setBackground(ripple(checked ? rounded(SOFT, dp(22), 0)
                    : rounded(ACCENT_FILL, dp(16), 0), 0x33FFFFFF));
            feedback(checkBtn);
            final TextView statsRef = s;
            final View[] heatRef = new View[1];
            checkBtn.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    // v5.4 in place: button, stats line, heatmap only.
                    boolean on = Store.toggleHabitCheck(h, now);
                    Store.save(MainActivity.this, root);
                    toast(on ? "已打卡" : "已取消打卡");
                    TextView b = (TextView) v;
                    b.setText(on ? "✓ 已打卡" : "打卡");
                    b.setTextColor(on ? TEAL_DEEP : ON_ACCENT);
                    b.setBackground(ripple(on ? rounded(SOFT, dp(22), 0)
                            : rounded(ACCENT_FILL, dp(16), 0), 0x33FFFFFF));
                    long monday2 = Store.startOfDay(now)
                            - (Store.dowMon1(Store.cal(now)) - 1) * 24L * 3600 * 1000;
                    statsRef.setText("连续 " + Store.habitStreak(h, now)
                            + " 天 · 本周 "
                            + Store.habitChecksInRange(h, monday2, now + 1)
                            + "/" + weekly + " · 30天 "
                            + Store.habitRate30(h, now) + "%");
                    if (heatRef[0] != null) heatRef[0].invalidate();
                    pulseItem(b);
                }
            });
            head.addView(checkBtn);
            card.addView(head);
            TextView heatLabel = tv("最近 " + heatmapWeeks + " 周", 12, FAINT, true);
            heatLabel.setPadding(0, dp(12), 0, dp(6));
            card.addView(heatLabel);
            View heat = heatmapView(h, now);
            heatRef[0] = heat;
            card.addView(heat);
            card.addView(btnRow(
                    pillButton(R.drawable.ic_edit, "编辑", false,
                            new View.OnClickListener() {
                                @Override public void onClick(View v) {
                                    editHabitId = h.optString("id");
                                    render();
                                }
                            }),
                    pillButton(R.drawable.ic_bell, "提醒", false,
                            new View.OnClickListener() {
                                @Override public void onClick(View v) {
                                    Calendar c = Calendar.getInstance();
                                    c.add(Calendar.DAY_OF_YEAR, 1);
                                    c.set(Calendar.HOUR_OF_DAY, 9);
                                    c.set(Calendar.MINUTE, 0);
                                    c.set(Calendar.SECOND, 0);
                                    createPlanQuick(root, "习惯：" + h.optString("title"),
                                            "健康", c.getTimeInMillis());
                                }
                            }),
                    pillButton(R.drawable.ic_trash, "删除", false,
                            new View.OnClickListener() {
                                @Override public void onClick(View v) {
                                    deleteWithUndo(root, Store.habits(root), h, null);
                                }
                            })));
            feedback(card);
            card.setContentDescription(h.optString("title") + "，编辑习惯");
            card.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { editHabitId = h.optString("id"); render(); }
            });
            content.addView(card);
        }
        final JSONObject editingHabit = editHabitId == null ? null
                : Store.findById(Store.habits(root), editHabitId);
        LinearLayout form = formCard();
        form.addView(formLabel(editingHabit != null ? "编辑习惯" : "新习惯"));
        final EditText titleIn = textInput("如 早睡 / 背单词 / 练字 20 分钟",
                editingHabit != null ? editingHabit.optString("title") : "");
        form.addView(titleIn);
        form.addView(formLabel("每周目标次数（1-7，7 = 每天）"));
        final EditText weeklyIn = numInput("7",
                editingHabit != null ? String.valueOf(editingHabit.optInt("weeklyTarget", 7)) : "7", false);
        form.addView(weeklyIn);
        form.addView(btnRow(pillButton(R.drawable.ic_plus,
                editingHabit != null ? "保存修改" : "添加习惯", true,
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        String title = titleIn.getText().toString().trim();
                        if (title.isEmpty()) { toast("先写习惯名称"); return; }
                        try {
                            if (editingHabit != null) {
                                editingHabit.put("title", cap(title, 60));
                                editingHabit.put("weeklyTarget", clamp(
                                        (int) parseNum(weeklyIn, 7), 1, 7));
                                editHabitId = null;
                                toast("已保存");
                            } else {
                                JSONObject h = new JSONObject();
                                h.put("id", Store.newId());
                                h.put("title", cap(title, 60));
                                h.put("weeklyTarget", clamp(
                                        (int) parseNum(weeklyIn, 7), 1, 7));
                                h.put("checks", new JSONArray());
                                h.put("createdAt", now);
                                JSONArray arr = root.optJSONArray("habits");
                                if (arr == null) { arr = new JSONArray(); root.put("habits", arr); }
                                arr.put(h);
                            }
                        } catch (Exception ignored) {}
                        saveAndRender(root);
                    }
                })));
        content.addView(formEntry("添加习惯",
                editingHabit != null ? "编辑习惯" : "新习惯",
                form, editingHabit != null));
    }

    // ----- 番茄专注 -----

    private void renderPomodoro(final JSONObject root) {
        final long now = System.currentTimeMillis();
        subPageHead("番茄专注", "");
        final JSONObject active = Store.activePomodoro(root);
        if (active != null) {
            final boolean isBreak = "break".equals(active.optString("phase"));
            LinearLayout card = cardLayout();
            card.setGravity(Gravity.CENTER_HORIZONTAL);
            TextView phase = tv((isBreak ? "休息中" : "专注中") + " · 第 "
                    + active.optInt("cycle", 1) + "/" + active.optInt("totalCycles", 4)
                    + " 轮", 13, TEAL_DEEP, true);
            phase.setGravity(Gravity.CENTER);
            card.addView(phase);
            TextView title = tv(active.optString("title"), 20, INK, true);
            title.setGravity(Gravity.CENTER);
            title.setPadding(0, dp(4), 0, 0);
            card.addView(title);
            final TextView clock = tv("", 56, INK, true);
            clock.setFontFeatureSettings("tnum");
            clock.setGravity(Gravity.CENTER);
            clock.setPadding(0, dp(12), 0, dp(4));
            card.addView(clock);
            final TextView hint = tv("", 13, MUTED, false);
            hint.setGravity(Gravity.CENTER);
            card.addView(hint);
            final Runnable[] tick = new Runnable[1];
            tick[0] = new Runnable() {
                @Override public void run() {
                    if (!clock.isAttachedToWindow()) return;
                    long n = System.currentTimeMillis();
                    long remain = Math.max(0, (active.optLong("endsAt") - n) / 1000);
                    clock.setText(fmtDuration(remain));
                    hint.setText(remain > 0
                            ? Store.fmtTime(active.optLong("endsAt"))
                                    + (isBreak ? " 休息结束" : " 专注结束")
                             : "时间到，待确认");
                    clock.postDelayed(tick[0], 500);
                }
            };
            clock.post(tick[0]);
            boolean lastCycle = !isBreak
                    && active.optInt("cycle", 1) >= active.optInt("totalCycles", 4);
            card.addView(btnRow(
                    pillButton(R.drawable.ic_check,
                            lastCycle ? "完成全部" : isBreak ? "开始下一轮专注" : "完成，进入休息",
                            true, new View.OnClickListener() {
                                @Override public void onClick(View v) {
                                    advancePomodoro(root);
                                }
                            }),
                    pillButton(R.drawable.ic_close, "结束", false,
                            new View.OnClickListener() {
                                @Override public void onClick(View v) {
                                    finishPomodoro(root, true);
                                }
                            })));
            content.addView(card);
        } else {
            JSONObject settings = Store.settings(root);
            final int focusDef = clamp(settings.optInt("pomoFocus", 25), 5, 120);
            final int breakDef = clamp(settings.optInt("pomoBreak", 5), 1, 60);
            final int cyclesDef = clamp(settings.optInt("pomoCycles", 4), 1, 12);
            LinearLayout form = formCard();
            form.addView(formLabel("专注什么"));
            final EditText titleIn = textInput("如 写小说 / 学习 / 工作", "专注");
            form.addView(titleIn);
            form.addView(formLabel("专注分钟 / 休息分钟 / 轮数"));
            LinearLayout nums = new LinearLayout(this);
            nums.setOrientation(LinearLayout.HORIZONTAL);
            final EditText focusIn = numInput("25", String.valueOf(focusDef), false);
            final EditText breakIn = numInput("5", String.valueOf(breakDef), false);
            final EditText cyclesIn = numInput("4", String.valueOf(cyclesDef), false);
            nums.addView(focusIn, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            View g1 = new View(this); nums.addView(g1, new LinearLayout.LayoutParams(dp(10), 1));
            nums.addView(breakIn, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            View g2 = new View(this); nums.addView(g2, new LinearLayout.LayoutParams(dp(10), 1));
            nums.addView(cyclesIn, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            form.addView(nums);
            LinearLayout presetRow = chipRow();
            final int[][] presets = {{25, 5, 4}, {45, 10, 3}, {15, 3, 6}};
            String[] presetNames = {"经典 25/5×4", "深度 45/10×3", "轻量 15/3×6"};
            for (int i = 0; i < presets.length; i++) {
                final int[] pr = presets[i];
                TextView chip = selectChip(presetNames[i],
                        focusDef == pr[0] && breakDef == pr[1] && cyclesDef == pr[2]);
                chip.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        focusIn.setText(String.valueOf(pr[0]));
                        breakIn.setText(String.valueOf(pr[1]));
                        cyclesIn.setText(String.valueOf(pr[2]));
                    }
                });
                presetRow.addView(chip, chipLp());
            }
            form.addView(presetRow);
            form.addView(btnRow(pillButton(R.drawable.ic_timer, "开始专注", true,
                    new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            String title = titleIn.getText().toString().trim();
                            if (title.isEmpty()) title = "专注";
                            startPomodoro(root, title,
                                    clamp((int) parseNum(focusIn, 25), 5, 120),
                                    clamp((int) parseNum(breakIn, 5), 1, 60),
                                    clamp((int) parseNum(cyclesIn, 4), 1, 12));
                        }
                    })));
            content.addView(form);
        }
        long startToday = Store.startOfDay(now);
        LinearLayout statsRow = new LinearLayout(this);
        statsRow.setOrientation(LinearLayout.HORIZONTAL);
        statsRow.addView(statCard(fmtDurationCn(Store.timingTotalSeconds(
                root, startToday, now + 1)), "今日投入"));
        statsRow.addView(statCard(fmtDurationCn(Store.timingTotalSeconds(
                root, startToday - 6L * 24 * 3600 * 1000, now + 1)), "本周投入"));
        content.addView(statsRow);
        TextView note = tv("每段专注结束会自动记入「行为计时」统计；休息不计入。",
                12.5f, MUTED, false);
        note.setPadding(dp(4), dp(6), dp(4), 0);
        content.addView(note);
    }

    private void startPomodoro(JSONObject root, String title,
                               int focusMin, int breakMin, int cycles) {
        long now = System.currentTimeMillis();
        try {
            JSONObject s = Store.settings(root);
            if (root.optJSONObject("settings") == null) root.put("settings", s);
            s.put("pomoFocus", focusMin); s.put("pomoBreak", breakMin);
            s.put("pomoCycles", cycles);
            JSONObject a = new JSONObject();
            a.put("phase", "focus");
            a.put("title", cap(title, 60));
            a.put("startedAt", now);
            a.put("endsAt", now + focusMin * 60000L);
            a.put("cycle", 1);
            a.put("totalCycles", cycles);
            a.put("focusMin", focusMin);
            a.put("breakMin", breakMin);
            root.put("activePomodoro", a);
            schedulePomodoroNotify(root, a, "番茄专注结束：" + cap(title, 40));
        } catch (Exception ignored) {}
        Store.save(this, root);
        Scheduler.rescheduleAll(this);
        toast("开始专注 " + focusMin + " 分钟");
        render();
    }

    private void schedulePomodoroNotify(JSONObject root, JSONObject a, String title)
            throws Exception {
        if (!a.optString("notifyTimerId").isEmpty()) {
            Store.removeById(Store.timers(root), a.optString("notifyTimerId"));
        }
        JSONObject t = new JSONObject();
        String id = Store.newId();
        t.put("id", id);
        t.put("title", title);
        t.put("internal", true);
        t.put("triggerAt", a.optLong("endsAt"));
        t.put("intervalMinutes", 0);
        t.put("windowStartMin", 540);
        t.put("windowEndMin", 1080);
        t.put("snoozeMinutes", 5);
        t.put("createdAt", System.currentTimeMillis());
        JSONArray arr = root.optJSONArray("timers");
        if (arr == null) { arr = new JSONArray(); root.put("timers", arr); }
        arr.put(t);
        a.put("notifyTimerId", id);
    }

    private void logPomodoroFocus(JSONObject root, JSONObject a, long endedAt) {
        try {
            JSONObject rec = new JSONObject();
            rec.put("id", Store.newId());
            rec.put("title", "番茄·" + a.optString("title"));
            rec.put("mode", "countdown");
            rec.put("startedAt", a.optLong("startedAt"));
            rec.put("endedAt", endedAt);
            rec.put("seconds", Math.max(1,
                    (endedAt - a.optLong("startedAt")) / 1000));
            JSONArray arr = root.optJSONArray("timings");
            if (arr == null) { arr = new JSONArray(); root.put("timings", arr); }
            arr.put(rec);
        } catch (Exception ignored) {}
    }

    private void advancePomodoro(JSONObject root) {
        JSONObject a = Store.activePomodoro(root);
        if (a == null) { render(); return; }
        long now = System.currentTimeMillis();
        boolean isBreak = "break".equals(a.optString("phase"));
        try {
            if (!isBreak) {
                long endedAt = Math.min(now, Math.max(a.optLong("startedAt"),
                        a.optLong("endsAt")));
                logPomodoroFocus(root, a, endedAt);
                if (a.optInt("cycle", 1) >= a.optInt("totalCycles", 4)) {
                    clearPomodoro(root, a);
                    Store.save(this, root);
                    Scheduler.rescheduleAll(this);
                    toast("已完成");
                    render();
                    return;
                }
                a.put("phase", "break");
                a.put("startedAt", now);
                a.put("endsAt", now + a.optInt("breakMin", 5) * 60000L);
                schedulePomodoroNotify(root, a, "休息结束，开始下一轮专注");
                toast("专注完成，休息 " + a.optInt("breakMin", 5) + " 分钟");
            } else {
                a.put("phase", "focus");
                a.put("cycle", a.optInt("cycle", 1) + 1);
                a.put("startedAt", now);
                a.put("endsAt", now + a.optInt("focusMin", 25) * 60000L);
                schedulePomodoroNotify(root, a,
                        "番茄专注结束：" + a.optString("title"));
                toast("开始第 " + a.optInt("cycle", 1) + " 轮专注");
            }
        } catch (Exception ignored) {}
        Store.save(this, root);
        Scheduler.rescheduleAll(this);
        render();
    }

    private void clearPomodoro(JSONObject root, JSONObject a) {
        if (a != null && !a.optString("notifyTimerId").isEmpty()) {
            Store.removeById(Store.timers(root), a.optString("notifyTimerId"));
        }
        try { root.put("activePomodoro", new JSONObject()); } catch (Exception ignored) {}
    }

    private void finishPomodoro(JSONObject root, boolean logPartial) {
        JSONObject a = Store.activePomodoro(root);
        if (a != null && logPartial && !"break".equals(a.optString("phase"))) {
            long now = System.currentTimeMillis();
            if (now - a.optLong("startedAt") >= 60000) {
                logPomodoroFocus(root, a, Math.min(now, a.optLong("endsAt")));
            }
        }
        clearPomodoro(root, a);
        Store.save(this, root);
        Scheduler.rescheduleAll(this);
        toast("已结束番茄专注");
        render();
    }

    // ----- 记账 -----

    private void renderMoney(final JSONObject root) {
        final long now = System.currentTimeMillis();
        subPageHead("记账", "本月支出 ¥" + fmtMoney(Store.expenseMonthTotals(root, now)[0]));
        long[] totals = Store.expenseMonthTotals(root, now);
        int budgetYuan = Store.settings(root).optInt("monthlyBudget", 0);
        LinearLayout statsRow = new LinearLayout(this);
        statsRow.setOrientation(LinearLayout.HORIZONTAL);
        statsRow.addView(statCard("¥" + fmtMoney(totals[0]), "本月支出"));
        statsRow.addView(statCard("¥" + fmtMoney(totals[1]), "本月收入"));
        statsRow.addView(statCard("¥" + fmtMoney(totals[1] - totals[0]), "本月结余"));
        content.addView(statsRow);
        if (budgetYuan > 0) {
            LinearLayout card = cardLayout();
            float frac = Math.min(1f, totals[0] / (budgetYuan * 100f));
            TextView t = tv("月预算 ¥" + budgetYuan + " · 已用 "
                    + Math.round(frac * 100) + "%"
                    + (totals[0] > budgetYuan * 100L ? " · 已超支" : ""),
                    14.5f, totals[0] > budgetYuan * 100L ? RED_TEXT : INK, true);
            t.setPadding(0, 0, 0, dp(10));
            card.addView(t);
            FrameLayout track = new FrameLayout(this);
            track.setBackground(rounded(SOFT2, dp(8), 0));
            View fill = new View(this);
            fill.setBackground(rounded(totals[0] > budgetYuan * 100L ? RED : TEAL,
                    dp(8), 0));
            FrameLayout.LayoutParams fillLp = new FrameLayout.LayoutParams(
                    Math.max(dp(14), (int) (getResources().getDisplayMetrics().widthPixels
                            * 0.78f * frac)), dp(14));
            track.addView(fill, fillLp);
            card.addView(track, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(14)));
            content.addView(card);
        }
        Map<String, Long> byCat = Store.expenseByCategory(root, now);
        if (!byCat.isEmpty()) {
            content.addView(sectionTitle("本月支出分类"));
            LinearLayout card = cardLayout();
            for (Map.Entry<String, Long> e : byCat.entrySet()) {
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setPadding(0, dp(6), 0, dp(6));
                TextView t = tv(e.getKey(), 15, INK, true);
                t.setPadding(0, 0, 0, 0);
                row.addView(t, new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                TextView s = tv("¥" + fmtMoney(e.getValue()), 14, TEAL_DEEP, true);
                s.setPadding(0, 0, 0, 0);
                row.addView(s);
                card.addView(row);
            }
            content.addView(card);
        }
        final JSONObject editing = editExpenseId == null ? null
                : Store.findById(Store.expenses(root), editExpenseId);
        LinearLayout form = formCard();
        form.addView(formLabel(editing == null ? "记一笔" : "编辑这笔"));
        final EditText amountIn = numInput("如 35.5",
                moneyDraftAmount != null ? moneyDraftAmount
                        : editing == null ? "" : fmtMoney(editing.optLong("cents")), true);
        final EditText noteIn = textInput("如 午饭 / 地铁 / 工资",
                moneyDraftNote != null ? moneyDraftNote
                        : editing == null ? "" : editing.optString("note"));
        LinearLayout kindRow = chipRow();
        final TextView outChip = selectChip("支出", !expenseIncomeMode);
        final TextView inChip = selectChip("收入", expenseIncomeMode);
        outChip.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                expenseIncomeMode = false;
                styleSelectChip(outChip, true);
                styleSelectChip(inChip, false);
            }
        });
        inChip.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                expenseIncomeMode = true;
                styleSelectChip(outChip, false);
                styleSelectChip(inChip, true);
            }
        });
        kindRow.addView(outChip, chipLp());
        kindRow.addView(inChip, chipLp());
        form.addView(kindRow);
        form.addView(formLabel("金额（元）"));
        form.addView(amountIn);
        form.addView(formLabel("分类"));
        LinearLayout catRow1 = chipRow();
        LinearLayout catRow2 = chipRow();
        final java.util.List<TextView> catChips = new java.util.ArrayList<>();
        for (int i = 0; i < Store.EXPENSE_CATEGORIES.length; i++) {
            final String cat = Store.EXPENSE_CATEGORIES[i];
            final TextView chip = selectChip(cat, cat.equals(expenseCategory));
            catChips.add(chip);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    expenseCategory = cat;
                    for (TextView c2 : catChips)
                        styleSelectChip(c2, c2 == chip);
                }
            });
            (i < 4 ? catRow1 : catRow2).addView(chip, chipLp());
        }
        form.addView(catRow1);
        form.addView(catRow2);
        form.addView(formLabel("备注（可选）"));
        form.addView(noteIn);
        form.addView(formLabel("月预算（元，0 = 不设）"));
        final EditText budgetIn = numInput("如 3000",
                budgetYuan > 0 ? String.valueOf(budgetYuan) : "", false);
        form.addView(budgetIn);
        form.addView(btnRow(pillButton(R.drawable.ic_check,
                editing == null ? "记上" : "保存修改", true,
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        double yuan = parseNum(amountIn, 0);
                        if (yuan <= 0) { toast("先填金额"); return; }
                        try {
                            JSONObject rec = editing;
                            if (rec == null) {
                                rec = new JSONObject();
                                rec.put("id", Store.newId());
                                rec.put("at", now);
                                JSONArray arr = root.optJSONArray("expenses");
                                if (arr == null) {
                                    arr = new JSONArray(); root.put("expenses", arr);
                                }
                                arr.put(rec);
                            }
                            rec.put("kind", expenseIncomeMode ? "income" : "expense");
                            rec.put("cents", Math.round(yuan * 100));
                            rec.put("category", expenseCategory);
                            rec.put("note", cap(noteIn.getText().toString().trim(), 100));
                            JSONObject s = Store.settings(root);
                            if (root.optJSONObject("settings") == null) {
                                root.put("settings", s);
                            }
                            s.put("monthlyBudget",
                                    clamp((int) parseNum(budgetIn, 0), 0, 10000000));
                        } catch (Exception ignored) {}
                        editExpenseId = null;
                        moneyDraftAmount = null; moneyDraftNote = null;
                        toast("已记上");
                        saveAndRender(root);
                    }
                })));
        content.addView(formEntry("记一笔",
                editing == null ? "记一笔" : "编辑这笔", form, editing != null));
        content.addView(sectionTitle("最近记录"));
        JSONArray arr = Store.expenses(root);
        if (arr.length() == 0) {
            content.addView(emptyCard(R.drawable.ic_list,
                    "还没有账目", "记一笔"));
        }
        int shown = 0;
        for (int i = arr.length() - 1; i >= 0 && shown < 60; i--) {
            final JSONObject rec = arr.optJSONObject(i);
            if (rec == null) continue;
            shown++;
            boolean income = "income".equals(rec.optString("kind"));
            LinearLayout rowCard = cardLayout();
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout texts = new LinearLayout(this);
            texts.setOrientation(LinearLayout.VERTICAL);
            TextView t = tv(rec.optString("category", "其他")
                    + (rec.optString("note").isEmpty() ? ""
                            : " · " + rec.optString("note")), 15.5f, INK, true);
            t.setPadding(0, 0, 0, 0);
            texts.addView(t);
            TextView s = tv(Store.fmtDateTime(rec.optLong("at")), 12.5f, MUTED, false);
            s.setPadding(0, dp(2), 0, 0);
            texts.addView(s);
            row.addView(texts, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView amt = tv((income ? "+" : "-") + "¥" + fmtMoney(rec.optLong("cents")),
                    16, income ? GREEN_TEXT : RED_TEXT, true);
            amt.setPadding(0, 0, 0, 0);
            row.addView(amt);
            rowCard.addView(row);
            rowCard.addView(btnRow(
                    pillButton(R.drawable.ic_edit, "编辑", false,
                            new View.OnClickListener() {
                                @Override public void onClick(View v) {
                                    editExpenseId = rec.optString("id");
                                    expenseIncomeMode =
                                            "income".equals(rec.optString("kind"));
                                    expenseCategory = rec.optString("category", "其他");
                                    render();
                                    if (pageScroll != null) {
                                        pageScroll.smoothScrollTo(0, 0);
                                    }
                                }
                            }),
                    pillButton(R.drawable.ic_trash, "删除", false,
                            new View.OnClickListener() {
                                @Override public void onClick(View v) {
                                    if (rec.optString("id").equals(editExpenseId)) {
                                        editExpenseId = null;
                                    }
                                    deleteWithUndo(root, Store.expenses(root), rec, null);
                                }
                            })));
            feedback(rowCard);
            rowCard.setContentDescription("编辑这笔账");
            rowCard.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { editExpenseId = rec.optString("id"); expenseIncomeMode = "income".equals(rec.optString("kind")); expenseCategory = rec.optString("category", "其他"); render(); if (pageScroll != null) pageScroll.smoothScrollTo(0, 0); }
            });
            content.addView(rowCard);
        }
    }

    // ----- 倒数日 -----

    private void renderCountdowns(final JSONObject root) {
        final long now = System.currentTimeMillis();
        tabHead("规划", "倒数日 · " + Store.sortedCountdowns(root).size() + " 个", false);
        content.addView(planSegment(14));
        java.util.List<JSONObject> list = Store.sortedCountdowns(root);
        if (list.isEmpty()) {
            content.addView(emptyCard(R.drawable.ic_calendar_add,
                    "还没有倒数日", "添加倒数日"));
        }
        for (final JSONObject o : list) {
            long d = Store.countdownDays(o, now);
            LinearLayout card = cardLayout();
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout texts = new LinearLayout(this);
            texts.setOrientation(LinearLayout.VERTICAL);
            TextView t = tv((o.optBoolean("pinned") ? "置顶 · " : "")
                    + o.optString("title"), 17, INK, true);
            t.setPadding(0, 0, 0, 0);
            texts.addView(t);
            TextView s = tv(Store.fmtDate(o.optLong("date"))
                    + (o.optBoolean("yearly") ? " · 每年重复" : ""), 12.5f, MUTED, false);
            s.setPadding(0, dp(3), 0, 0);
            texts.addView(s);
            row.addView(texts, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView big = tv(d > 0 ? d + " 天" : d == 0 ? "今天" : "已过 " + (-d) + " 天",
                    20, d < 0 ? MUTED : TEAL_DEEP, true);
            big.setPadding(0, 0, 0, 0);
            row.addView(big);
            card.addView(row);
            card.addView(btnRow(
                    pillButton(R.drawable.ic_check,
                            o.optBoolean("pinned") ? "取消置顶" : "置顶", false,
                            new View.OnClickListener() {
                                @Override public void onClick(View v) {
                                    try {
                                        boolean target = !o.optBoolean("pinned");
                                        JSONArray arr = Store.countdowns(root);
                                        for (int i = 0; i < arr.length(); i++) {
                                            JSONObject x = arr.optJSONObject(i);
                                            if (x != null) x.put("pinned", false);
                                        }
                                        o.put("pinned", target);
                                    } catch (Exception ignored) {}
                                    saveAndRender(root);
                                }
                            }),
                    pillButton(R.drawable.ic_edit, "编辑", false,
                            new View.OnClickListener() {
                                @Override public void onClick(View v) {
                                    editCountdownId = o.optString("id");
                                    countdownDraftDate = o.optLong("date");
                                    render();
                                }
                            }),
                    pillButton(R.drawable.ic_bell, "提醒", false,
                            new View.OnClickListener() {
                                @Override public void onClick(View v) {
                                    long due = o.optLong("date") - 24L * 3600 * 1000
                                            + 9L * 3600 * 1000;
                                    if (due <= now) due = now + 3600_000L;
                                    createPlanQuick(root,
                                            "倒数日：" + o.optString("title")
                                                    + "（明天）", "生活", due);
                                }
                            }),
                    pillButton(R.drawable.ic_trash, "删除", false,
                            new View.OnClickListener() {
                                @Override public void onClick(View v) {
                                    deleteWithUndo(root, Store.countdowns(root), o, null);
                                }
                            })));
            feedback(card);
            card.setContentDescription(o.optString("title") + "，编辑倒数日");
            card.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { editCountdownId = o.optString("id"); countdownDraftDate = o.optLong("date"); render(); }
            });
            content.addView(card);
        }
        if (countdownDraftDate == 0) {
            countdownDraftDate = Store.startOfDay(now) + 7L * 24 * 3600 * 1000;
        }
        final JSONObject editingCd = editCountdownId == null ? null
                : Store.findById(Store.countdowns(root), editCountdownId);
        LinearLayout form = formCard();
        form.addView(formLabel(editingCd != null ? "编辑倒数日" : "新倒数日"));
        final EditText titleIn = textInput("如 妈妈生日 / 考试 / 纪念日",
                editingCd != null ? editingCd.optString("title") : "");
        form.addView(titleIn);
        form.addView(formLabel("日期"));
        final TextView dateField = tv(Store.fmtDate(countdownDraftDate),
                15.5f, TEAL_DEEP, true);
        dateField.setPadding(dp(14), dp(13), dp(14), dp(13));
        dateField.setMinHeight(dp(48));
        dateField.setGravity(Gravity.CENTER_VERTICAL);
        dateField.setBackground(ripple(rounded(SOFT2, dp(14), 0), accentAlpha(0x1A)));
        feedback(dateField);
        dateField.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                showDateSheet("选择日期", countdownDraftDate, new DatePickCallback() {
                    @Override public void onDate(long dayStart) {
                        countdownDraftDate = dayStart;
                        dateField.setText(Store.fmtDate(dayStart));
                    }
                });
            }
        });
        form.addView(dateField);
        final boolean[] yearly = {editingCd != null && editingCd.optBoolean("yearly")};
        LinearLayout optRow = chipRow();
        final TextView yearlyChip = selectChip("每年重复", yearly[0]);
        yearlyChip.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                yearly[0] = !yearly[0];
                styleSelectChip(yearlyChip, yearly[0]);
            }
        });
        optRow.addView(yearlyChip, chipLp());
        form.addView(optRow);
        form.addView(btnRow(pillButton(R.drawable.ic_plus,
                editingCd != null ? "保存修改" : "添加倒数日", true,
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        String title = titleIn.getText().toString().trim();
                        if (title.isEmpty()) { toast("先写名称"); return; }
                        try {
                            if (editingCd != null) {
                                editingCd.put("title", cap(title, 60));
                                editingCd.put("date", countdownDraftDate);
                                editingCd.put("yearly", yearly[0]);
                                editCountdownId = null;
                                toast("已保存");
                            } else {
                                JSONObject o = new JSONObject();
                                o.put("id", Store.newId());
                                o.put("title", cap(title, 60));
                                o.put("date", countdownDraftDate);
                                o.put("yearly", yearly[0]);
                                o.put("pinned", Store.countdowns(root).length() == 0);
                                o.put("createdAt", now);
                                JSONArray arr = root.optJSONArray("countdowns");
                                if (arr == null) {
                                    arr = new JSONArray(); root.put("countdowns", arr);
                                }
                                arr.put(o);
                            }
                        } catch (Exception ignored) {}
                        saveAndRender(root);
                    }
                })));
        content.addView(formEntry("添加倒数日",
                editingCd != null ? "编辑倒数日" : "新倒数日",
                form, editingCd != null));
    }

    // ----- 随手记 / 想法暂存 -----

    private void renderNotes(final JSONObject root) {
        final long now = System.currentTimeMillis();
        subPageHead("随手记", Store.notes(root).length() + " 条");
        LinearLayout form = formCard();
        form.addView(formLabel("记一个想法"));
        final EditText textIn = modernInput("如 周末去爬山 / 给小说加个伏笔…",
                "", 16, false);
        
        textIn.setMinLines(2);
        form.addView(textIn);
        form.addView(btnRow(pillButton(R.drawable.ic_plus, "存下来", true,
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        String text = textIn.getText().toString().trim();
                        if (text.isEmpty()) { toast("先写点什么"); return; }
                        try {
                            JSONObject o = new JSONObject();
                            o.put("id", Store.newId());
                            o.put("text", cap(text, 1000));
                            o.put("at", now);
                            o.put("done", false);
                            JSONArray arr = root.optJSONArray("notes");
                            if (arr == null) {
                                arr = new JSONArray(); root.put("notes", arr);
                            }
                            arr.put(o);
                        } catch (Exception ignored) {}
                        saveAndRender(root);
                    }
                })));
        final View noteEntry = formEntry("记一个想法", "记一个想法", form, false);
        final EditText searchIn = textInput("搜索想法…", noteQuery);
        searchIn.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) {
                String q = s.toString();
                if (!q.equals(noteQuery)) {
                    noteQuery = q;
                    // re-render list only via full render, keep focus by not
                    // re-rendering while typing short queries
                    if (q.length() >= 0) {
                        final int sel = searchIn.getSelectionStart();
                        render();
                        // focus returns to top; acceptable for search
                    }
                }
            }
        });
        content.addView(searchIn);
        content.addView(spacer(12));
        content.addView(noteEntry);
        JSONArray arr = Store.notes(root);
        int shown = 0;
        for (int i = arr.length() - 1; i >= 0; i--) {
            final JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            if (!noteQuery.isEmpty()
                    && !o.optString("text").contains(noteQuery)) continue;
            shown++;
            LinearLayout card = cardLayout();
            TextView t = tv(o.optString("text"), 15.5f,
                    o.optBoolean("done") ? MUTED : INK, false);
            t.setPadding(0, 0, 0, 0);
            if (o.optBoolean("done")) {
                t.setPaintFlags(t.getPaintFlags()
                        | android.graphics.Paint.STRIKE_THRU_TEXT_FLAG);
            }
            card.addView(t);
            TextView s = tv(Store.fmtDateTime(o.optLong("at")), 12, FAINT, false);
            s.setPadding(0, dp(4), 0, 0);
            card.addView(s);
            card.addView(btnRow(
                    pillButton(R.drawable.ic_calendar_add, "转成规划", false,
                            new View.OnClickListener() {
                                @Override public void onClick(View v) {
                                    Calendar c = Calendar.getInstance();
                                    c.add(Calendar.DAY_OF_YEAR, 1);
                                    c.set(Calendar.HOUR_OF_DAY, 9);
                                    c.set(Calendar.MINUTE, 0);
                                    c.set(Calendar.SECOND, 0);
                                    String text = o.optString("text");
                                    createPlanQuick(root,
                                            text.length() > 40
                                                    ? text.substring(0, 40) : text,
                                            "生活", c.getTimeInMillis());
                                }
                            }),
                    pillButton(R.drawable.ic_check,
                            o.optBoolean("done") ? "恢复" : "已处理", false,
                            new View.OnClickListener() {
                                @Override public void onClick(View v) {
                                    try { o.put("done", !o.optBoolean("done")); }
                                    catch (Exception ignored) {}
                                    saveAndRender(root);
                                }
                            }),
                    pillButton(R.drawable.ic_trash, "删除", false,
                            new View.OnClickListener() {
                                @Override public void onClick(View v) {
                                    deleteWithUndo(root, Store.notes(root), o, null);
                                }
                            })));
            feedback(card);
            card.setContentDescription("查看想法详情");
            card.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { showTextDetail(Store.fmtDateTime(o.optLong("at")) + (o.optBoolean("done") ? " · 已处理" : ""), o.optString("text")); }
            });
            content.addView(card);
        }
        if (shown == 0) {
            content.addView(emptyCard(R.drawable.ic_edit,
                    noteQuery.isEmpty() ? "还没有随手记" : "没搜到",
                    noteQuery.isEmpty() ? "添加随手记" : ""));
        }
    }


    // ----- 诗词：每日一句 + 唐诗宋词文库 -----

    private java.util.Set<String> poemPushedSet(JSONObject root) {
        java.util.Set<String> set = new java.util.HashSet<>();
        JSONArray a = root.optJSONArray("poemPushed");
        if (a != null) for (int i = 0; i < a.length(); i++) set.add(a.optString(i));
        return set;
    }

    /** Today's poem; records it as pushed (no repeats until pool cycles)
     *  and into history once per day. */
    private String[] todayPoem(JSONObject root, long now) {
        String today = Store.fmtDate(now);
        JSONArray hist = root.optJSONArray("poemHistory");
        if (hist != null) {
            for (int i = 0; i < hist.length(); i++) {
                JSONObject h = hist.optJSONObject(i);
                if (h != null && today.equals(h.optString("date"))) {
                    for (String[] p : Poems.POEMS) {
                        if (p[0].equals(h.optString("line"))) return p;
                    }
                }
            }
        }
        String[] poem = Poems.pickDaily(now, poemPushedSet(root), 0);
        try {
            JSONArray pushed = root.optJSONArray("poemPushed");
            if (pushed == null) { pushed = new JSONArray(); root.put("poemPushed", pushed); }
            if (pushed.length() >= Poems.POEMS.length) {
                root.put("poemPushed", pushed = new JSONArray());
            }
            pushed.put(poem[0]);
            if (hist == null) { hist = new JSONArray(); root.put("poemHistory", hist); }
            JSONObject h = new JSONObject();
            h.put("date", today); h.put("line", poem[0]);
            h.put("author", poem[1]); h.put("work", poem[2]);
            hist.put(h);
            Store.save(this, root);
        } catch (Exception ignored) {}
        return poem;
    }

    private boolean poemFav(JSONObject root, String key) {
        JSONArray a = root.optJSONArray("poemFavs");
        if (a != null) for (int i = 0; i < a.length(); i++) {
            if (key.equals(a.optString(i))) return true;
        }
        return false;
    }

    private void togglePoemFav(JSONObject root, String key) {
        try {
            JSONArray a = root.optJSONArray("poemFavs");
            if (a == null) { a = new JSONArray(); root.put("poemFavs", a); }
            JSONArray out = new JSONArray();
            boolean found = false;
            for (int i = 0; i < a.length(); i++) {
                if (key.equals(a.optString(i))) found = true;
                else out.put(a.optString(i));
            }
            if (!found) out.put(key);
            root.put("poemFavs", out);
            Store.save(this, root);
            toast(found ? "已取消收藏" : "已收藏");
        } catch (Exception ignored) {}
    }

    private View poemCardToday(final JSONObject root, long now) {
        final String[] poem = todayPoem(root, now);
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(18), dp(14), dp(18), dp(14));
        card.setBackground(ripple(rounded(CARD, dp(20), LINE), accentAlpha(0x14)));
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView label = tv("每日一句 · " + Poems.seasonOf(now) + "日", 12.5f, TEAL_DEEP, true);
        top.addView(label, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView more = tv("诗词 ›", 12.5f, MUTED, true);
        top.addView(more);
        card.addView(top);
        TextView line = tv(poem[0], 17, INK, true);
        applySerif(line, true);
        line.setPadding(0, dp(8), 0, 0);
        line.setLineSpacing(dp(4), 1f);
        card.addView(line);
        TextView src = tv("—— " + poem[1] + "《" + poem[2] + "》", 13, MUTED, false);
        src.setGravity(Gravity.END);
        src.setPadding(0, dp(6), 0, 0);
        card.addView(src);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(12), 0, 0);
        card.setLayoutParams(lp);
        feedback(card);
        card.setContentDescription("每日一句诗词，点按查看完整诗词");
        card.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openFullPoem(root, poem); }
        });
        return card;
    }

    /** Jump to the poetry module and open the FULL poem as a page. */
    private void openFullPoem(final JSONObject root, String[] line) {
        String[] full = Poems.libraryForLine(line);
        if (full != null) { openPoemDetail(full); return; }
        String[] synth = {line[2], line[1], "", "诗词", "", line[0], line[5], line[5]};
        openPoemDetail(synth);
    }

    private void openPoemDetail(String[] p) {
        detailPoem = p; detailReturnTab = 19; pageAnimDir = 1;
        if (currentTab == 21) render(); else switchTab(21);
    }

    private void openLitDetail(String kind, String raw) {
        detailLitKind = kind; detailLitRaw = raw; detailReturnTab = 20;
        litSection = "philo".equals(kind) ? 0 : "idiom".equals(kind) ? 1
                : "classic".equals(kind) ? 2 : 3;
        pageAnimDir = 1;
        if (currentTab == 22) render(); else switchTab(22);
    }

    private void renderPoetry(final JSONObject root) {
        final long now = System.currentTimeMillis();
        subPageHead("诗词", "唐诗宋词 " + Poems.LIBRARY.length + " 首");
        final String[] poem = poemOffset == 0 ? todayPoem(root, now)
                : Poems.pickDaily(now, poemPushedSet(root), poemOffset);
        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setGravity(Gravity.CENTER_HORIZONTAL);
        hero.setPadding(dp(24), dp(28), dp(24), dp(22));
        hero.setBackground(rounded(CARD, dp(24), LINE));
        TextView dateTv = tv(Store.fmtDate(now) + " · " + Poems.seasonOf(now) + "日一句",
                12.5f, TEAL_DEEP, true);
        dateTv.setGravity(Gravity.CENTER);
        hero.addView(dateTv);
        TextView line = tv(poem[0], 24, INK, true);
        line.setGravity(Gravity.CENTER);
        line.setLineSpacing(dp(8), 1f);
        line.setPadding(0, dp(16), 0, 0);
        hero.addView(line);
        TextView src = tv(poem[1] + "《" + poem[2] + "》", 14, MUTED, false);
        src.setGravity(Gravity.CENTER);
        src.setPadding(0, dp(12), 0, 0);
        hero.addView(src);
        TextView note = tv(poem[5], 13.5f, MUTED, false);
        note.setGravity(Gravity.CENTER);
        note.setPadding(dp(8), dp(10), dp(8), 0);
        hero.addView(note);
        hero.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openFullPoem(root, poem); }
        });
        feedback(hero);
        content.addView(hero);
        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setPadding(0, dp(12), 0, 0);
        String[] favFull = Poems.libraryForLine(poem);
        final String favKey = favFull != null ? Poems.favKey(favFull)
                : "line:" + poem[0] + "|" + poem[1] + "|" + poem[2];
        actions.addView(poemAction("换一句", new View.OnClickListener() {
            @Override public void onClick(View v) { poemOffset++; render(); }
        }), chipLp());
        actions.addView(poemAction(poemFav(root, favKey) ? "★ 已收藏" : "☆ 收藏",
                new View.OnClickListener() {
            @Override public void onClick(View v) { togglePoemFav(root, favKey); render(); }
        }), chipLp());
        actions.addView(poemAction("复制", new View.OnClickListener() {
            @Override public void onClick(View v) {
                copyText(poem[0] + "\n—— " + poem[1] + "《" + poem[2] + "》");
            }
        }), chipLp());
        actions.addView(poemAction("分享", new View.OnClickListener() {
            @Override public void onClick(View v) {
                shareText(poem[0] + "\n—— " + poem[1] + "《" + poem[2] + "》");
            }
        }), chipLp());
        content.addView(actions);

        content.addView(sectionTitle("文库浏览"));
        LinearLayout catRow = chipRow();
        String[] cats = {"", "唐诗", "宋词"};
        String[] catNames = {"全部", "唐诗", "宋词"};
        for (int i = 0; i < cats.length; i++) {
            final String c = cats[i];
            TextView chip = selectChip(catNames[i], poemCat.equals(c));
            chip.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { poemCat = c; render(); }
            });
            catRow.addView(chip, chipLp());
        }
        content.addView(catRow);
        String[] themes = {"", "山水", "送别", "思乡", "边塞", "咏物", "抒怀"};
        LinearLayout themeRow = chipRow();
        LinearLayout themeRow2 = chipRow();
        for (int ti = 0; ti < themes.length; ti++) {
            final String th = themes[ti];
            TextView chip = selectChip(th.isEmpty() ? "全主题" : th, poemTheme.equals(th));
            chip.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { poemTheme = th; render(); }
            });
            (ti < 4 ? themeRow : themeRow2).addView(chip, chipLp());
        }
        content.addView(themeRow);
        content.addView(themeRow2);
        final EditText searchIn = textInput("搜一句诗 / 片段 / 标题 / 作者…", poemQuery);
        searchIn.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) {
                String q = s.toString();
                if (!q.equals(poemQuery) && (q.length() >= 0)) {
                    poemQuery = q; searchFocusPending = true; render();
                }
            }
        });
        content.addView(searchIn);
        content.addView(spacer(8));
        java.util.List<String[]> list = Poems.searchLibrary(poemQuery, poemCat, poemTheme);
        TextView count = tv("共 " + list.size() + " 首", 12.5f, MUTED, false);
        count.setPadding(dp(2), dp(4), 0, dp(8));
        content.addView(count);
        for (final String[] p : list) content.addView(poemRow(root, p));

        JSONArray favs = root.optJSONArray("poemFavs");
        if (favs != null && favs.length() > 0) {
            content.addView(sectionTitle("我的收藏"));
            for (int i = 0; i < favs.length(); i++) {
                String key = favs.optString(i);
                if (key.startsWith("lib:")) {
                    String[] p = Poems.libraryByFavKey(key);
                    if (p != null) content.addView(poemRow(root, p));
                } else if (key.startsWith("line:")) {
                    final String lineText = key.substring(5).split("\\|")[0];
                    TextView t = tv("★ " + lineText, 14, INK, false);
                    t.setPadding(dp(4), dp(10), dp(4), dp(10));
                    t.setMinHeight(dp(48));
                    feedback(t);
                    t.setOnClickListener(new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            for (String[] pp : Poems.POEMS) {
                                if (pp[0].equals(lineText)) { openFullPoem(root, pp); return; }
                            }
                            toast("这条收藏已不在库中");
                        }
                    });
                    content.addView(t);
                }
            }
        }
        JSONArray hist = root.optJSONArray("poemHistory");
        if (hist != null && hist.length() > 0) {
            content.addView(sectionTitle("每日一句 · 历史"));
            for (int i = hist.length() - 1; i >= 0 && i >= hist.length() - 30; i--) {
                JSONObject h = hist.optJSONObject(i);
                if (h == null) continue;
                final String hLine = h.optString("line");
                TextView t = tv(h.optString("date") + "  " + hLine
                        + " ——" + h.optString("author"), 13, MUTED, false);
                t.setPadding(dp(4), dp(8), dp(4), dp(8));
                t.setMinHeight(dp(48));
                feedback(t);
                t.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        for (String[] pp : Poems.POEMS) {
                            if (pp[0].equals(hLine)) { openFullPoem(root, pp); return; }
                        }
                        toast("这条历史已不在库中");
                    }
                });
                content.addView(t);
            }
        }
    }


    // ----- 文学：哲思 / 典故成语 / 古文精选 / 名著金句 -----
    private int litSection = 0;
    private String litQuery = "";

    private int litDaily(final JSONObject root, String kind, int pool, long now) {
        String today = Store.fmtDate(now);
        JSONObject rec = root.optJSONObject(kind + "Today");
        if (rec != null && today.equals(rec.optString("date"))) return rec.optInt("idx");
        java.util.List<Integer> pushed = new java.util.ArrayList<>();
        JSONArray a = root.optJSONArray(kind + "Pushed");
        if (a != null) for (int i = 0; i < a.length(); i++) pushed.add(a.optInt(i));
        java.util.Calendar c = java.util.Calendar.getInstance();
        c.setTimeInMillis(now);
        int idx = Literature.dailyIndex(pool, pushed, Literature.daySeed(c));
        try {
            if (pushed.size() >= pool) { a = new JSONArray(); root.put(kind + "Pushed", a); }
            if (a == null) { a = new JSONArray(); root.put(kind + "Pushed", a); }
            a.put(idx);
            JSONObject r = new JSONObject();
            r.put("date", today); r.put("idx", idx);
            root.put(kind + "Today", r);
            Store.save(this, root);
        } catch (Exception ignored) {}
        return idx;
    }

    private boolean litFav(JSONObject root, String key) {
        JSONArray a = root.optJSONArray("litFavs");
        if (a != null) for (int i = 0; i < a.length(); i++) {
            if (key.equals(a.optString(i))) return true;
        }
        return false;
    }

    private void toggleLitFav(JSONObject root, String key) {
        try {
            JSONArray a = root.optJSONArray("litFavs");
            JSONArray out = new JSONArray();
            boolean found = false;
            if (a != null) for (int i = 0; i < a.length(); i++) {
                if (key.equals(a.optString(i))) found = true;
                else out.put(a.optString(i));
            }
            if (!found) out.put(key);
            root.put("litFavs", out);
            Store.save(this, root);
            toast(found ? "已取消收藏" : "已收藏");
        } catch (Exception ignored) {}
    }

    private View philoCardToday(final JSONObject root, long now) {
        int idx = litDaily(root, "philo", Literature.PHILO.length, now);
        String[] f = Literature.PHILO[idx].split("\\|", -1);
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(18), dp(14), dp(18), dp(14));
        card.setBackground(ripple(rounded(CARD, dp(20), LINE), accentAlpha(0x14)));
        TextView label = tv("每日哲思 · 文学 ›", 12.5f, TEAL_DEEP, true);
        card.addView(label);
        TextView line = tv(f[0], 16, INK, true);
        applySerif(line, true);
        line.setPadding(0, dp(8), 0, 0);
        line.setLineSpacing(dp(4), 1f);
        card.addView(line);
        TextView src = tv("—— " + f[1] + "《" + f[2] + "》", 13, MUTED, false);
        src.setGravity(Gravity.END);
        src.setPadding(0, dp(6), 0, 0);
        card.addView(src);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(12), 0, 0);
        card.setLayoutParams(lp);
        feedback(card);
        card.setContentDescription("每日哲思，点按查看完整哲思");
        final String philoRaw = Literature.PHILO[idx];
        card.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openLitDetail("philo", philoRaw); }
        });
        return card;
    }

    private View litRow(final JSONObject root, final String kind, final String raw) {
        final String[] f = raw.split("\\|", -1);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(dp(16), dp(13), dp(16), dp(13));
        row.setBackground(ripple(rounded(CARD, dp(18), LINE), accentAlpha(0x14)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, dp(8));
        row.setLayoutParams(lp);
        String title = "idiom".equals(kind) || "classic".equals(kind) ? f[0] : f[0];
        TextView t = tv(title, "idiom".equals(kind) || "classic".equals(kind) ? 16 : 15,
                INK, true);
        t.setLineSpacing(dp(3), 1f);
        row.addView(t);
        String sub = f.length > 1 ? f[1] : "";
        if (("philo".equals(kind) || "quote".equals(kind)) && f.length > 2) {
            sub = f[1] + "《" + f[2] + "》";
        }
        if ("classic".equals(kind) && f.length > 2) sub = f[1] + " · " + f[2];
        TextView s = tv(sub, 13, MUTED, false);
        s.setPadding(0, dp(4), 0, 0);
        s.setMaxLines(2);
        s.setEllipsize(android.text.TextUtils.TruncateAt.END);
        row.addView(s);
        feedback(row);
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openLitDetail(kind, raw); }
        });
        return row;
    }

    private void renderLitDetail(final JSONObject root) {
        if (detailLitRaw == null) { currentTab = 20; renderLiterature(root); return; }
        final String kind = detailLitKind;
        final String raw = detailLitRaw;
        final String[] f = raw.split("\\|", -1);
        String kindName = "philo".equals(kind) ? "每日哲思" : "idiom".equals(kind)
                ? "典故成语" : "classic".equals(kind) ? "古文精选" : "名著金句";
        subPageHead(kindName, "");
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(22), dp(24), dp(22), dp(24));
        box.setBackground(rounded(CARD, dp(24), LINE));
        TextView title = tv(f[0], "idiom".equals(kind) || "classic".equals(kind) ? 26 : 21,
                INK, true);
        applySerif(title, true);
        title.setLineSpacing(dp(6), 1f);
        box.addView(title);
        String meta = "";
        if (("philo".equals(kind) || "quote".equals(kind)) && f.length > 2) {
            meta = f[1] + "《" + f[2] + "》";
        } else if ("classic".equals(kind) && f.length > 2) meta = f[1] + " · " + f[2];
        else if ("idiom".equals(kind)) meta = "成语典故";
        TextView m = tv(meta, 13.5f, TEAL_DEEP, true);
        m.setPadding(0, dp(10), 0, 0);
        box.addView(m);
        if ("classic".equals(kind) && f.length > 5) {
            TextView body = tv(f[3], 17, INK, false);
            applySerif(body, false);
            body.setLineSpacing(dp(9), 1f);
            body.setPadding(0, dp(18), 0, 0);
            box.addView(body);
            box.addView(sheetSection("注释", f[4]));
            box.addView(sheetSection("译文 / 解读", f[5]));
        } else if ("idiom".equals(kind) && f.length > 3) {
            box.addView(sheetSection("出处故事", f[1]));
            box.addView(sheetSection("释义", f[2]));
            box.addView(sheetSection("例句", f[3]));
        } else if ("philo".equals(kind) && f.length > 3) {
            box.addView(sheetSection("解读", f[3]));
        }
        content.addView(box);
        final String key = kind + ":" + f[0] + "|" + Integer.toHexString(detailLitRaw.hashCode());
        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setPadding(0, dp(14), 0, 0);
        actions.addView(poemAction(litFav(root, key) ? "★ 已收藏" : "☆ 收藏",
                new View.OnClickListener() {
            @Override public void onClick(View v) {
                toggleLitFav(root, key); render();
            }
        }), chipLp());
        StringBuilder shareSb = new StringBuilder(f[0]);
        if (!meta.isEmpty() && !"成语典故".equals(meta)) shareSb.append("\n—— ").append(meta);
        for (int i = 1; i < f.length; i++) {
            if (("philo".equals(kind) || "quote".equals(kind) || "classic".equals(kind)) && i <= 2) continue;
            shareSb.append("\n\n").append(f[i]);
        }
        final String share = shareSb.toString();
        actions.addView(poemAction("复制", new View.OnClickListener() {
            @Override public void onClick(View v) { copyText(share); }
        }), chipLp());
        actions.addView(poemAction("分享", new View.OnClickListener() {
            @Override public void onClick(View v) { shareText(share); }
        }), chipLp());
        content.addView(actions);
    }

    /** Strip punctuation/whitespace so fragment search matches across
     *  punctuation and line breaks (user remembers a line, not title). */
    static String normSearch(String x) {
        if (x == null) return "";
        return x.replaceAll("[\\s，。、；：？！·…—「」『』《》〈〉“”‘’\\[\\]（）()【】,.!?;:'\"\\-]", "");
    }

    private void renderLiterature(final JSONObject root) {
        final long now = System.currentTimeMillis();
        subPageHead(new String[]{"哲思", "典故", "古文", "金句"}[litSection], "");
        String[] names = {"每日哲思", "典故成语", "古文精选", "名著金句"};
        LinearLayout seg = new LinearLayout(this);
        seg.setOrientation(LinearLayout.HORIZONTAL);
        seg.setPadding(dp(4), dp(4), dp(4), dp(4));
        seg.setBackground(rounded(SOFT2, dp(16), 0));
        for (int i = 0; i < names.length; i++) {
            final int idx = i;
            TextView t = tv(names[i], 13.5f,
                    litSection == i ? INK : MUTED, litSection == i);
            t.setGravity(Gravity.CENTER);
            t.setMinHeight(dp(48));
            t.setPadding(0, dp(11), 0, dp(11));
            if (litSection == i) {
                t.setBackground(rounded(darkMode ? LINE : Color.WHITE, dp(12), 0));
            }
            feedback(t);
            t.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { litSection = idx; render(); }
            });
            seg.addView(t, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        content.addView(seg);
        content.addView(spacer(12));
        final EditText searchIn = textInput("搜片段 / 标题 / 作者…", litQuery);
        searchIn.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) {
                String q = s.toString();
                if (!q.equals(litQuery) && (q.length() >= 0)) {
                    litQuery = q; searchFocusPending = true; render();
                }
            }
        });
        content.addView(searchIn);
        content.addView(spacer(10));

        String kind;
        String[] pool;
        if (litSection == 0) { kind = "philo"; pool = Literature.PHILO; }
        else if (litSection == 1) { kind = "idiom"; pool = Literature.IDIOMS; }
        else if (litSection == 2) { kind = "classic"; pool = Literature.CLASSICS; }
        else { kind = "quote"; pool = Literature.QUOTES; }

        if (litSection == 0 || litSection == 1) {
            int di = litDaily(root, kind, pool.length, now);
            content.addView(sectionTitle(litSection == 0 ? "今日哲思" : "每日一则"));
            content.addView(litRow(root, kind, pool[di]));
        }
        int shown = 0;
        for (String raw : pool) {
            if (!litQuery.isEmpty() && !normSearch(raw).contains(normSearch(litQuery))) continue;
            content.addView(litRow(root, kind, raw));
            shown++;
            if (shown >= 400) break;
        }
        if (shown == 0) {
            content.addView(emptyCard(R.drawable.ic_search, "没搜到", ""));
        } else {
            TextView cnt = tv("共 " + shown + " 条", 12, FAINT, false);
            cnt.setGravity(Gravity.CENTER);
            content.addView(cnt);
        }
        JSONArray favs = root.optJSONArray("litFavs");
        if (favs != null && favs.length() > 0) {
            content.addView(sectionTitle("我的收藏"));
            for (int i = 0; i < favs.length(); i++) {
                final String key = favs.optString(i);
                TextView t = tv("★ " + key.substring(key.indexOf(':') + 1).split("\\|")[0], 14, INK, false);
                t.setPadding(dp(4), dp(10), dp(4), dp(10));
                t.setMinHeight(dp(48));
                feedback(t);
                t.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        String k = key.substring(0, key.indexOf(':'));
                        String name = key.substring(key.indexOf(':') + 1).split("\\|")[0];
                        String hash = key.contains("|") ? key.substring(key.lastIndexOf('|') + 1) : "";
                        String[] pools = "philo".equals(k) ? Literature.PHILO
                                : "idiom".equals(k) ? Literature.IDIOMS
                                : "classic".equals(k) ? Literature.CLASSICS
                                : Literature.QUOTES;
                        for (String raw : pools) {
                            if (raw.startsWith(name) && (hash.isEmpty()
                                    || hash.equals(Integer.toHexString(raw.hashCode())))) {
                                openLitDetail(k, raw); return;
                            }
                        }
                        toast("这条收藏已不在库中");
                    }
                });
                content.addView(t);
            }
        }
    }


    private View sheetSection(String title, String body) {
        LinearLayout s = new LinearLayout(this);
        s.setOrientation(LinearLayout.VERTICAL);
        TextView t = tv(title, 13, TEAL_DEEP, true);
        t.setPadding(0, dp(18), 0, 0);
        s.addView(t);
        TextView b = tv(body, 15, INK, false);
        b.setLineSpacing(dp(5), 1f);
        b.setPadding(0, dp(6), 0, 0);
        s.addView(b);
        return s;
    }

    private TextView poemAction(String text, View.OnClickListener l) {
        TextView b = tv(text, 14, TEAL_DEEP, true);
        b.setGravity(Gravity.CENTER);
        b.setMinHeight(dp(48));
        b.setPadding(dp(6), dp(12), dp(6), dp(12));
        b.setBackground(ripple(rounded(SOFT2, dp(24), 0), accentAlpha(0x1A)));
        feedback(b);
        b.setOnClickListener(l);
        return b;
    }

    private View poemRow(final JSONObject root, final String[] p) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(12), dp(14), dp(12));
        row.setBackground(ripple(rounded(CARD, dp(18), LINE), accentAlpha(0x14)));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView title = tv(p[0], 16, INK, true);
        texts.addView(title);
        String first = p[5].split("\n")[0];
        TextView meta = tv(p[2] + " · " + p[1] + " · " + p[4] + "  " + first,
                12.5f, MUTED, false);
        meta.setMaxLines(1);
        meta.setEllipsize(android.text.TextUtils.TruncateAt.END);
        meta.setPadding(0, dp(3), 0, 0);
        texts.addView(meta);
        row.addView(texts, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (poemFav(root, Poems.favKey(p))) {
            TextView star = tv("★", 16, TEAL_DEEP, true);
            row.addView(star);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, dp(8));
        row.setLayoutParams(lp);
        feedback(row);
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openPoemDetail(p); }
        });
        return row;
    }

    private void renderPoemDetail(final JSONObject root) {
        if (detailPoem == null || detailPoem.length < 6) { currentTab = 19; renderPoetry(root); return; }
        final String[] p = detailPoem;
        subPageHead("诗词", "");
        LinearLayout sheet = new LinearLayout(this);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setPadding(dp(22), dp(26), dp(22), dp(24));
        sheet.setBackground(rounded(CARD, dp(24), LINE));
        TextView title = tv(p[0], 27, INK, true);
        applySerif(title, true);
        title.setGravity(Gravity.CENTER);
        sheet.addView(title);
        StringBuilder metaSb = new StringBuilder();
        for (int i : new int[]{2, 1, 3, 4}) {
            if (p.length > i && !p[i].isEmpty()) {
                if (metaSb.length() > 0) metaSb.append(" · ");
                metaSb.append(p[i]);
            }
        }
        TextView meta = tv(metaSb.toString(), 13, MUTED, false);
        meta.setGravity(Gravity.CENTER);
        meta.setPadding(0, dp(10), 0, dp(20));
        sheet.addView(meta);
        TextView body = tv(p[5], 18, INK, false);
        applySerif(body, false);
        body.setGravity(Gravity.CENTER);
        body.setLineSpacing(dp(11), 1f);
        sheet.addView(body);
        if (p.length > 6 && !p[6].isEmpty()) sheet.addView(sheetSection("注释", p[6]));
        if (p.length > 7 && !p[7].isEmpty() && !p[7].equals(p[6])) {
            sheet.addView(sheetSection("赏析", p[7]));
        }
        content.addView(sheet);
        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setPadding(0, dp(14), 0, 0);
        final String key = Poems.libraryByFavKey(Poems.favKey(p)) != null ? Poems.favKey(p)
                : "line:" + p[5] + "|" + p[1] + "|" + p[0];
        actions.addView(poemAction(poemFav(root, key) ? "★ 已收藏" : "☆ 收藏",
                new View.OnClickListener() {
            @Override public void onClick(View v) {
                togglePoemFav(root, key); render();
            }
        }), chipLp());
        actions.addView(poemAction("复制", new View.OnClickListener() {
            @Override public void onClick(View v) {
                copyText(p[0] + "\n" + p[2] + " · " + p[1] + "\n" + p[5]);
            }
        }), chipLp());
        actions.addView(poemAction("分享", new View.OnClickListener() {
            @Override public void onClick(View v) {
                shareText(p[0] + "\n" + p[2] + " · " + p[1] + "\n" + p[5]);
            }
        }), chipLp());
        content.addView(actions);
    }

    private void copyText(String text) {
        try {
            android.content.ClipboardManager cm = (android.content.ClipboardManager)
                    getSystemService(CLIPBOARD_SERVICE);
            cm.setPrimaryClip(android.content.ClipData.newPlainText("青悠记诗词", text));
            toast("已复制");
        } catch (Exception e) { toast("复制失败"); }
    }

    private void shareText(String text) {
        Intent i = new Intent(Intent.ACTION_SEND);
        i.setType("text/plain");
        i.putExtra(Intent.EXTRA_TEXT, text);
        try { startActivity(Intent.createChooser(i, "分享诗词")); }
        catch (Exception e) { toast("无法打开分享"); }
    }

    // ----- 周复盘 / 洞察 -----

    private void renderWeekly(final JSONObject root) {
        final long now = System.currentTimeMillis();
        subPageHead("周复盘", "");
        long startToday = Store.startOfDay(now);
        long weekFrom = startToday - 6L * 24 * 3600 * 1000;
        int done = 0, skipped = 0;
        JSONArray hist = Store.history(root);
        int[] perDay = new int[7];
        String[] labels = new String[7];
        for (int i = 0; i < 7; i++) {
            long day = weekFrom + i * 24L * 3600 * 1000;
            labels[i] = Store.weekdayName(Store.dowMon1(Store.cal(day))).substring(1);
        }
        for (int i = 0; i < hist.length(); i++) {
            JSONObject h = hist.optJSONObject(i);
            if (h == null || h.optLong("completedAt") < weekFrom) continue;
            if (Store.ST_SKIPPED.equals(Store.historyStatus(h))) skipped++;
            else {
                done++;
                int idx = (int) ((Store.startOfDay(h.optLong("completedAt"))
                        - weekFrom) / (24L * 3600 * 1000));
                if (idx >= 0 && idx < 7) perDay[idx]++;
            }
        }
        long focusSec = Store.timingTotalSeconds(root, weekFrom, now + 1);
        int[] gym = Store.workoutWeekStats(root, now);
        int habitChecks = 0, habitTotal = Store.habits(root).length();
        for (int i = 0; i < habitTotal; i++) {
            JSONObject h = Store.habits(root).optJSONObject(i);
            if (h != null) habitChecks += Store.habitChecksInRange(h, weekFrom, now + 1);
        }
        double moodSum = 0; int moodCount = 0;
        String[] moods = {"😟 焦虑", "😴 疲惫", "🙂 平稳", "💪 充实", "😊 开心"};
        for (int i = 0; i < Store.diary(root).length(); i++) {
            JSONObject d = Store.diary(root).optJSONObject(i);
            if (d == null || d.optLong("date") < weekFrom) continue;
            for (int m = 0; m < moods.length; m++) {
                if (moods[m].equals(d.optString("mood"))) {
                    moodSum += m + 1; moodCount++;
                }
            }
        }
        long[] money = Store.expenseMonthTotals(root, now);
        long weekSpend = 0;
        for (int i = 0; i < Store.expenses(root).length(); i++) {
            JSONObject o = Store.expenses(root).optJSONObject(i);
            if (o != null && !"income".equals(o.optString("kind"))
                    && o.optLong("at") >= weekFrom) {
                weekSpend += Math.max(0, o.optLong("cents"));
            }
        }
        LinearLayout card = cardLayout();
        TextView title = tv("本周洞察", 17, INK, true);
        title.setPadding(0, 0, 0, dp(6));
        card.addView(title);
        String insight = "完成规划 " + done + " 件"
                + (skipped > 0 ? "，跳过 " + skipped + " 件" : "")
                + "；专注投入 " + fmtDurationCn(focusSec)
                + "；健身 " + gym[0] + " 次共 " + gym[1] + " 分钟"
                + (habitTotal > 0 ? "；习惯打卡 " + habitChecks + " 次" : "")
                + (moodCount > 0 ? "；平均心情 "
                        + trimNum(moodSum / moodCount) + "/5" : "")
                + "；本周支出 ¥" + fmtMoney(weekSpend) + "。";
        TextView body = tv(insight, 14.5f, MUTED, false);
        body.setPadding(0, 0, 0, dp(12));
        body.setLineSpacing(dp(4), 1f);
        card.addView(body);
        TextView chartTitle = tv("每天完成件数", 12.5f, MUTED, true);
        chartTitle.setPadding(0, 0, 0, dp(4));
        card.addView(chartTitle);
        card.addView(barChart(perDay, labels));
        content.addView(card);
        LinearLayout statsRow = new LinearLayout(this);
        statsRow.setOrientation(LinearLayout.HORIZONTAL);
        statsRow.addView(statCard(String.valueOf(done), "完成规划"));
        statsRow.addView(statCard(fmtDurationCn(focusSec), "专注投入"));
        statsRow.addView(statCard(gym[0] + " 次", "健身"));
        content.addView(statsRow);
        LinearLayout statsRow2 = new LinearLayout(this);
        statsRow2.setOrientation(LinearLayout.HORIZONTAL);
        statsRow2.addView(statCard(String.valueOf(habitChecks), "习惯打卡"));
        statsRow2.addView(statCard(moodCount > 0
                ? trimNum(moodSum / moodCount) + "/5" : "—", "平均心情"));
        statsRow2.addView(statCard("¥" + fmtMoney(weekSpend), "本周支出"));
        content.addView(statsRow2);
        Map<String, Integer> byTitle = Store.timingByTitle(root, weekFrom, now + 1);
        if (!byTitle.isEmpty()) {
            content.addView(sectionTitle("时间都花在哪"));
            LinearLayout c2 = cardLayout();
            for (Map.Entry<String, Integer> e : byTitle.entrySet()) {
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setPadding(0, dp(6), 0, dp(6));
                TextView t = tv(e.getKey(), 15, INK, true);
                t.setPadding(0, 0, 0, 0);
                row.addView(t, new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                TextView s = tv(fmtDurationCn(e.getValue()), 14, TEAL_DEEP, true);
                s.setPadding(0, 0, 0, 0);
                row.addView(s);
                c2.addView(row);
            }
            content.addView(c2);
        }
        content.addView(sectionTitle("习惯热力（本周打卡）"));
        if (habitTotal == 0) {
            content.addView(emptyCard(R.drawable.ic_check,
                    "还没有习惯", "添加习惯"));
        }
        for (int i = 0; i < habitTotal; i++) {
            JSONObject h = Store.habits(root).optJSONObject(i);
            if (h == null) continue;
            LinearLayout c3 = cardLayout();
            TextView t = tv(h.optString("title") + " · 连续 "
                    + Store.habitStreak(h, now) + " 天", 15, INK, true);
            t.setPadding(0, 0, 0, dp(10));
            c3.addView(t);
            c3.addView(heatmapView(h, now));
            content.addView(c3);
        }
        TextView foot = tv("本月支出 ¥" + fmtMoney(money[0]) + " · 收入 ¥"
                + fmtMoney(money[1]) + "，详细账目在「记录」页的记账。",
                12.5f, MUTED, false);
        foot.setPadding(dp(4), dp(8), dp(4), 0);
        content.addView(foot);
    }

    // ---------- 全部规划 ----------

    private void renderAll(final JSONObject root) {
        tabHead("规划", "全部规划 · " + Store.plans(root).length() + " 条", false);
        content.addView(planSegment(4));
        final List<JSONObject> plans = Store.sortedPlans(root);

        // search field
        LinearLayout searchBox = new LinearLayout(this);
        searchBox.setOrientation(LinearLayout.HORIZONTAL);
        searchBox.setGravity(Gravity.CENTER_VERTICAL);
        searchBox.setPadding(dp(14), dp(4), dp(14), dp(4));
        searchBox.setBackground(cardBg(dp(14)));
        elevateCard(searchBox);
        ImageView searchIcon = icon(R.drawable.ic_search, FAINT, 19);
        searchBox.addView(searchIcon, new LinearLayout.LayoutParams(dp(19), dp(19)));
        final EditText searchInput = new EditText(this);
        searchInput.setHint("搜索规划");
        searchInput.setHintTextColor(darkMode ? 0xFFAEAEB2 : 0xFF8E8E93);
        searchInput.setText(allQuery);
        searchInput.setTextSize(15 * fontScalePct / 100f);
        searchInput.setMinHeight(dp(48));
        searchInput.setTextColor(INK);
        searchInput.setBackground(null);
        searchInput.setSingleLine(true);
        searchInput.setPadding(dp(12), dp(10), dp(8), dp(10));
        styleInputHint(searchInput, 15, false);
        searchBox.addView(searchInput, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        searchBox.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                searchInput.requestFocus();
                android.view.inputmethod.InputMethodManager imm =
                        (android.view.inputmethod.InputMethodManager)
                                getSystemService(INPUT_METHOD_SERVICE);
                if (imm != null) imm.showSoftInput(searchInput,
                        android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
            }
        });
        content.addView(searchBox);

        // category filter + sort toggle
        android.widget.HorizontalScrollView filterScroll =
                new android.widget.HorizontalScrollView(this);
        filterScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout filterRow = new LinearLayout(this);
        filterRow.setOrientation(LinearLayout.HORIZONTAL);
        filterRow.setPadding(0, dp(14), 0, dp(14));
        final List<TextView> filterChips = new ArrayList<>();
        final String[] filterNames = new String[Store.CATEGORIES.length + 1];
        filterNames[0] = "全部";
        System.arraycopy(Store.CATEGORIES, 0, filterNames, 1, Store.CATEGORIES.length);
        for (final String name : filterNames) {
            TextView chip = selectChip(name, name.equals(allCategory));
            chip.setPadding(dp(16), dp(9), dp(16), dp(9));
            LinearLayout.LayoutParams chipLp2 = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            chipLp2.setMargins(0, 0, dp(8), 0);
            chip.setLayoutParams(chipLp2);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    allCategory = name;
                    render();
                }
            });
            filterChips.add(chip);
            filterRow.addView(chip);
        }
        TextView sortChip = selectChip(allImportantFirst ? "重要优先" : "按时间", allImportantFirst);
        sortChip.setPadding(dp(16), dp(9), dp(16), dp(9));
        sortChip.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                allImportantFirst = !allImportantFirst;
                render();
            }
        });
        filterRow.addView(sortChip);
        filterScroll.addView(filterRow);
        content.addView(filterScroll);

        final LinearLayout results = new LinearLayout(this);
        results.setOrientation(LinearLayout.VERTICAL);
        content.addView(results);

        final Runnable fillResults = new Runnable() {
            @Override public void run() {
                results.removeAllViews();
                List<JSONObject> filtered = new ArrayList<>();
                String q = allQuery.trim().toLowerCase();
                for (JSONObject plan : plans) {
                    if (!"全部".equals(allCategory)
                            && !allCategory.equals(plan.optString("category", "其他"))) continue;
                    if (!q.isEmpty()
                            && !plan.optString("title").toLowerCase().contains(q)
                            && !plan.optString("note").toLowerCase().contains(q)
                            && !plan.optString("category").toLowerCase().contains(q)) continue;
                    filtered.add(plan);
                }
                if (allImportantFirst) {
                    java.util.Collections.sort(filtered,
                            new java.util.Comparator<JSONObject>() {
                                @Override public int compare(JSONObject a, JSONObject b) {
                                    boolean ia = "重要".equals(a.optString("priority"));
                                    boolean ib = "重要".equals(b.optString("priority"));
                                    if (ia != ib) return ia ? -1 : 1;
                                    long da = a.optLong("due"), db = b.optLong("due");
                                    return da == db ? 0 : (da < db ? -1 : 1);
                                }
                            });
                }
                if (filtered.isEmpty()) {
                    results.addView(emptyCard(R.drawable.ic_search,
                            plans.isEmpty() ? "还没有规划" : "没有符合条件的规划",
                            plans.isEmpty() ? "新建规划" : ""));
                } else {
                    for (JSONObject plan : filtered) results.addView(planCard(plan));
                }
            }
        };
        fillResults.run();
        searchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence cs, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence cs, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable e) {
                allQuery = e == null ? "" : e.toString();
                fillResults.run();
            }
        });
        content.addView(newPlanButton());
    }

    private View newPlanButton() {
        LinearLayout btn = new LinearLayout(this);
        btn.setOrientation(LinearLayout.HORIZONTAL);
        btn.setGravity(Gravity.CENTER);
        btn.setPadding(0, dp(15), 0, dp(15));
        GradientDrawable dashed = new GradientDrawable();
        dashed.setColor(SOFT2);
        dashed.setCornerRadius(dp(20));
        dashed.setStroke(dp(1), LINE, dp(5), dp(4));
        btn.setBackground(ripple(dashed, accentAlpha(0x1A)));
        ImageView iv = icon(R.drawable.ic_plus, TEAL, 18);
        btn.addView(iv, new LinearLayout.LayoutParams(dp(18), dp(18)));
        TextView t = tv("新建规划", 15.5f, TEAL_DEEP, true);
        t.setPadding(dp(6), 0, 0, 0);
        btn.addView(t);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(4), 0, 0);
        btn.setLayoutParams(lp);
        feedback(btn);
        btn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showPlanEditor(null); }
        });
        return btn;
    }

    // ---------- cards ----------

    private View planCard(final JSONObject p) {
        long due = p.optLong("due");
        long now = System.currentTimeMillis();
        boolean skipped = Store.isSkippedState(p);
        boolean overdue = due < now && !skipped;
        boolean important = "重要".equals(p.optString("priority"));

        LinearLayout card = cardLayout();
        card.setTag("planCard:" + p.optString("id"));
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);

        // time column
        LinearLayout timeCol = new LinearLayout(this);
        timeCol.setOrientation(LinearLayout.VERTICAL);
        timeCol.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView time = tv(Store.fmtTime(due), 17, overdue ? RED_TEXT : TEAL_DEEP, true);
        time.setPadding(0, 0, 0, 0);
        timeCol.addView(time);
        String dayLabel = Store.sameDay(due, now) ? "今天"
                : Store.sameDay(due, now + 24L * 3600 * 1000) ? "明天"
                : (Store.cal(due).get(Calendar.MONTH) + 1) + "月"
                + Store.cal(due).get(Calendar.DAY_OF_MONTH) + "日";
        TextView day = tv(overdue && !Store.sameDay(due, now) ? dayLabel : dayLabel,
                11.5f, overdue ? RED_TEXT : FAINT, false);
        day.setPadding(0, dp(1), 0, 0);
        timeCol.addView(day);
        top.addView(timeCol, new LinearLayout.LayoutParams(dp(58),
                ViewGroup.LayoutParams.WRAP_CONTENT));

        View divider = new View(this);
        divider.setBackgroundColor(LINE);
        LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(dp(1),
                ViewGroup.LayoutParams.MATCH_PARENT);
        divLp.setMargins(dp(4), dp(2), dp(14), dp(2));
        top.addView(divider, divLp);

        LinearLayout main = new LinearLayout(this);
        main.setOrientation(LinearLayout.VERTICAL);
        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        if (important) {
            View dot = new View(this);
            GradientDrawable dotBg = new GradientDrawable();
            dotBg.setShape(GradientDrawable.OVAL);
            dotBg.setColor(AMBER);
            dot.setBackground(dotBg);
            LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(dp(8), dp(8));
            dotLp.setMargins(0, 0, dp(7), 0);
            titleRow.addView(dot, dotLp);
        }
        TextView title = tv(p.optString("title"), 16.5f, skipped ? MUTED : INK, true);
        if (skipped) title.setPaintFlags(title.getPaintFlags()
                | android.graphics.Paint.STRIKE_THRU_TEXT_FLAG);
        title.setPadding(0, 0, 0, 0);
        titleRow.addView(title, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        // more button: vector dots (v6.1; text "···" scattered in the
        // bundled font). 48dp touch target, no filled grey square.
        FrameLayout more = new FrameLayout(this);
        ImageView dots = icon(R.drawable.ic_more, FAINT, 22);
        FrameLayout.LayoutParams dotsLp =
                new FrameLayout.LayoutParams(dp(22), dp(22));
        dotsLp.gravity = Gravity.CENTER;
        more.addView(dots, dotsLp);
        more.setContentDescription("更多操作");
        more.setBackground(ripple(rounded(0x00000000, dp(24), 0),
                accentAlpha(0x1A)));
        feedback(more);
        more.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showPlanActions(p); }
        });
        titleRow.addView(more, new LinearLayout.LayoutParams(dp(48), dp(48)));
        main.addView(titleRow);

        // meta chips: wrap to next line (v6.1; was a horizontal scroll
        // row, so chips past the edge were cut mid-character)
        FlowLayout meta = new FlowLayout();
        meta.setPadding(0, dp(8), 0, 0);
        meta.addView(chipView(p.optString("category", "其他"), SOFT, TEAL_DEEP));
        meta.addView(chipView(Store.repeatLabel(p), SOFT2, MUTED));
        if (important) meta.addView(chipView("重要", AMBER_SOFT, AMBER_TEXT));
        if (!skipped) {
            TextView relChip = chipView(relativeSecText(due, now, false),
                    overdue ? RED_SOFT : SOFT, overdue ? RED_TEXT : TEAL_DEEP);
            bindLive(3, relChip, null, due, "", "");
            meta.addView(relChip);
        }
        if (skipped) meta.addView(chipView("已跳过", SOFT2, MUTED));
        long snoozedUntil = p.optLong("snoozedUntil");
        if (!skipped && snoozedUntil > now) {
            TextView snChip = chipView(lblSnooze + " · "
                    + Store.fmtTime(snoozedUntil) + "再提醒 · "
                    + relativeSecText(snoozedUntil, now, true),
                    AMBER_SOFT, AMBER_TEXT);
            bindLive(4, snChip, null, snoozedUntil, lblSnooze + " · "
                    + Store.fmtTime(snoozedUntil) + "再提醒 · ", "");
            meta.addView(snChip);
        } else if (!skipped) {
            meta.addView(chipView("晚点" + Store.planSnooze(p) + "分钟", SOFT2, MUTED));
        }
        if (p.optInt("advanceMinutes", 0) > 0) {
            meta.addView(chipView("提前" + p.optInt("advanceMinutes") + "分钟", SOFT2, MUTED));
        }
        main.addView(meta);

        if (!p.optString("note").isEmpty()) {
            TextView note = tv(p.optString("note"), 13.5f, MUTED, false);
            note.setPadding(0, dp(8), 0, 0);
            main.addView(note);
        }
        top.addView(main, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        feedback(top);
        top.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showPlanActions(p); }
        });
        card.addView(top);

        // subtasks
        JSONArray subs = p.optJSONArray("subtasks");
        if (subs != null && subs.length() > 0) {
            LinearLayout subWrap = new LinearLayout(this);
            subWrap.setOrientation(LinearLayout.VERTICAL);
            subWrap.setPadding(dp(76), dp(10), 0, 0);
            for (int i = 0; i < subs.length(); i++) {
                final JSONObject s = subs.optJSONObject(i);
                if (s == null) continue;
                final int idx = i;
                final boolean done = s.optBoolean("done");
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(0, dp(5), 0, dp(5));
                FrameLayout circle = new FrameLayout(this);
                GradientDrawable cd = new GradientDrawable();
                cd.setShape(GradientDrawable.OVAL);
                cd.setColor(done ? (darkMode ? GREEN : GREEN_TEXT) : CARD);
                if (!done) cd.setStroke(dp(1) + 1, LINE);
                circle.setBackground(cd);
                if (done) {
                    ImageView ck = icon(R.drawable.ic_check, darkMode ? 0xFF0B0B0D : Color.WHITE, 13);
                    FrameLayout.LayoutParams ckLp = new FrameLayout.LayoutParams(dp(13), dp(13));
                    ckLp.gravity = Gravity.CENTER;
                    circle.addView(ck, ckLp);
                }
                FrameLayout subHit = new FrameLayout(this);
                FrameLayout.LayoutParams subLp =
                        new FrameLayout.LayoutParams(dp(22), dp(22));
                subLp.gravity = Gravity.CENTER;
                subHit.addView(circle, subLp);
                subHit.setBackground(ripple(rounded(0, dp(24), 0), accentAlpha(0x1A)));
                feedback(subHit);
                subHit.setContentDescription((done ? "取消完成子任务 " : "完成子任务 ")
                        + s.optString("text"));
                row.addView(subHit, new LinearLayout.LayoutParams(dp(48), dp(48)));
                TextView st = tv(s.optString("text"), 14, done ? FAINT : INK, false);
                st.setPadding(dp(10), 0, 0, 0);
                if (done) st.setPaintFlags(st.getPaintFlags()
                        | android.graphics.Paint.STRIKE_THRU_TEXT_FLAG);
                // weight: long subtask text wraps inside the card (v6.1)
                row.addView(st, new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                row.setBackground(ripple(rounded(0x00000000, dp(12), 0), accentAlpha(0x14)));
                feedback(row);
                row.setContentDescription(s.optString("text") + "，查看规划详情");
                row.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { showPlanActions(p); }
                });
                final boolean[] doneRef = {done};
                subHit.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        // v5.4 in place: circle + text only, no render.
                        JSONObject r = Store.load(MainActivity.this);
                        JSONObject plan = Store.findPlan(r, p.optString("id"));
                        if (plan == null) return;
                        JSONArray arr = plan.optJSONArray("subtasks");
                        if (arr == null || idx >= arr.length()) return;
                        doneRef[0] = !doneRef[0];
                        try {
                            arr.optJSONObject(idx).put("done", doneRef[0]);
                        } catch (Exception ignored) {}
                        Store.save(MainActivity.this, r);
                        GradientDrawable ncd = new GradientDrawable();
                        ncd.setShape(GradientDrawable.OVAL);
                        ncd.setColor(doneRef[0]
                                ? (darkMode ? GREEN : GREEN_TEXT) : CARD);
                        if (!doneRef[0]) ncd.setStroke(dp(1) + 1, LINE);
                        circle.setBackground(ncd);
                        circle.removeAllViews();
                        if (doneRef[0]) {
                            ImageView ck2 = icon(R.drawable.ic_check,
                                    darkMode ? 0xFF0B0B0D : Color.WHITE, 13);
                            FrameLayout.LayoutParams ck2Lp =
                                    new FrameLayout.LayoutParams(dp(13), dp(13));
                            ck2Lp.gravity = Gravity.CENTER;
                            circle.addView(ck2, ck2Lp);
                            popCheckVisual(circle);
                        }
                        st.setTextColor(doneRef[0] ? FAINT : INK);
                        st.setPaintFlags(doneRef[0]
                                ? st.getPaintFlags()
                                        | android.graphics.Paint.STRIKE_THRU_TEXT_FLAG
                                : st.getPaintFlags()
                                        & ~android.graphics.Paint.STRIKE_THRU_TEXT_FLAG);
                    }
                });
                subWrap.addView(row);
            }
            card.addView(subWrap);
        }

        // actions: 现在去做 / 晚点提醒我 / 今天跳过 (or undo row when skipped)
        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setPadding(0, dp(14), 0, 0);
        if (skipped) {
            actions.addView(pillButton(R.drawable.ic_check, "补做完成", true,
                    new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            Scheduler.completePlan(MainActivity.this, p.optString("id"));
                            toast("已完成");
                            refreshPlanCardLocal(p.optString("id"));
                        }
                    }));
            View gapS = new View(this);
            actions.addView(gapS, new LinearLayout.LayoutParams(dp(10), 1));
            actions.addView(pillButton(0, "改回待处理", false,
                    new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            restorePlanPending(p);
                            refreshPlanCardLocal(p.optString("id"));
                        }
                    }));
        } else {
            actions.addView(pillButton(R.drawable.ic_check, lblDo, true,
                    new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            Scheduler.completePlan(MainActivity.this, p.optString("id"));
                            toast("已完成");
                            refreshPlanCardLocal(p.optString("id"));
                        }
                    }));
            View gap = new View(this);
            actions.addView(gap, new LinearLayout.LayoutParams(dp(10), 1));
            actions.addView(pillButton(0,
                    lblSnooze, false,
                    new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            Scheduler.snoozePlan(MainActivity.this, p.optString("id"),
                                    Store.planSnooze(p));
                            toast(Store.planSnooze(p) + " 分钟后再提醒你");
                            refreshPlanCardLocal(p.optString("id"));
                        }
                    }));
            View gap2 = new View(this);
            actions.addView(gap2, new LinearLayout.LayoutParams(dp(10), 1));
            actions.addView(pillButton(0,
                    due < Store.startOfDay(now) + 24L * 3600 * 1000 ? lblSkip : "跳过这次", false,
                    new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            Scheduler.skipPlan(MainActivity.this, p.optString("id"));
                            toast("已跳过");
                            refreshPlanCardLocal(p.optString("id"));
                        }
                    }));
        }
        card.addView(actions);
        // body/padding opens detail; buttons, subtask circles, more keep
        // their own targets (children consume first).
        feedback(card);
        card.setContentDescription(p.optString("title") + "，查看规划详情");
        card.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showPlanActions(p); }
        });
        return card;
    }

    /** Read-only detail sheet: card body tap lands here, action buttons
     *  on the card keep their own targets. */
    private void showTextDetail(String title, String body) {
        final Dialog dialog = bottomSheet();
        LinearLayout sheet = sheetLayout(dialog);
        TextView t = tv(title, 17, INK, true);
        t.setPadding(dp(4), dp(2), dp(4), dp(8));
        sheet.addView(t);
        TextView b = tv(body, 15.5f, INK, false);
        b.setLineSpacing(dp(5), 1f);
        b.setPadding(dp(4), 0, dp(4), dp(8));
        sheet.addView(b);
        showSheet(dialog, sheet);
    }

    private void showPlanActions(final JSONObject p) {
        final Dialog dialog = bottomSheet();
        LinearLayout sheet = sheetLayout(dialog);
        boolean skipped = Store.isSkippedState(p);
        boolean pastDue = !skipped && p.optLong("due") < System.currentTimeMillis();
        // Header: icon tile + title + status chip (v4.8 component sheet)
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(2), dp(2), dp(2), dp(4));
        FrameLayout tile = new FrameLayout(this);
        tile.setBackground(tileGradient(TEAL, dp(13)));
        ImageView tileIcon = icon(R.drawable.ic_calendar, Color.WHITE, 20);
        FrameLayout.LayoutParams tileIconLp =
                new FrameLayout.LayoutParams(dp(20), dp(20));
        tileIconLp.gravity = Gravity.CENTER;
        tile.addView(tileIcon, tileIconLp);
        head.addView(tile, new LinearLayout.LayoutParams(dp(44), dp(44)));
        LinearLayout headTexts = new LinearLayout(this);
        headTexts.setOrientation(LinearLayout.VERTICAL);
        headTexts.setPadding(dp(12), 0, dp(8), 0);
        TextView title = tv(p.optString("title"), 17, INK, true);
        title.setPadding(0, 0, 0, 0);
        title.setMaxLines(2);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        headTexts.addView(title);
        String summary = Store.fmtDateTime(p.optLong("due")) + " · "
                + p.optString("category", "其他") + " · " + Store.repeatLabel(p);
        TextView summaryTv = tv(summary, 12.5f, MUTED, false);
        summaryTv.setPadding(0, dp(2), 0, 0);
        summaryTv.setMaxLines(1);
        summaryTv.setEllipsize(android.text.TextUtils.TruncateAt.END);
        headTexts.addView(summaryTv);
        head.addView(headTexts, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        head.addView(chipView(skipped ? "已跳过" : pastDue ? "还没做" : "待处理",
                skipped ? SOFT2 : pastDue ? RED_SOFT : SOFT,
                skipped ? MUTED : pastDue ? RED_TEXT : TEAL_DEEP));
        sheet.addView(head);
        String note = p.optString("note").trim();
        if (!note.isEmpty()) {
            TextView noteTv = tv(note, 13.5f, MUTED, false);
            noteTv.setLineSpacing(dp(3), 1f);
            noteTv.setPadding(dp(14), dp(10), dp(14), dp(10));
            noteTv.setBackground(rounded(SOFT, dp(14), 0));
            LinearLayout.LayoutParams noteLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            noteLp.setMargins(0, dp(4), 0, dp(6));
            noteTv.setLayoutParams(noteLp);
            sheet.addView(noteTv);
        }
        sheet.addView(sheetRow(R.drawable.ic_check, "修改状态",
                "当前：" + (skipped ? "已跳过" : pastDue ? "还没做" : "待处理"),
                INK, new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        dialog.dismiss();
                        showPlanStatusSheet(p);
                    }
                }));
        sheet.addView(sheetRow(R.drawable.ic_edit, "编辑规划",
                "时间、重复、提醒都能改", INK, new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        dialog.dismiss();
                        showPlanEditor(p);
                    }
                }));
        sheet.addView(sheetRow(R.drawable.ic_calendar_add, "同步到系统日历",
                "在手机日历里也显示一条", INK, new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        dialog.dismiss();
                        syncToCalendar(p);
                    }
                }));
        sheet.addView(sheetRow(R.drawable.ic_share, "分享到钉钉 / 微信",
                "把这条规划发给别人", INK, new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        dialog.dismiss();
                        sharePlan(p);
                    }
                }));
        sheet.addView(sheetRow(R.drawable.ic_trash, "删除规划",
                "删掉后可以撤销", RED_TEXT, new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        dialog.dismiss();
                        confirmDeletePlan(p);
                    }
                }));
        showSheet(dialog, sheet);
    }

    private View timerCard(final JSONObject t) {
        final boolean skipped = Store.isSkippedState(t);
        LinearLayout card = cardLayout();
        card.setTag("timerCard:" + t.optString("id"));
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout iconWrap = new FrameLayout(this);
        iconWrap.setBackground(rounded(SOFT, dp(22), 0));
        ImageView iv = icon(R.drawable.ic_timer, TEAL, 22);
        FrameLayout.LayoutParams ivLp = new FrameLayout.LayoutParams(dp(22), dp(22));
        ivLp.gravity = Gravity.CENTER;
        iconWrap.addView(iv, ivLp);
        top.addView(iconWrap, new LinearLayout.LayoutParams(dp(44), dp(44)));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPadding(dp(14), 0, 0, 0);
        TextView title = tv(t.optString("title"), 16, skipped ? MUTED : INK, true);
        if (skipped) title.setPaintFlags(title.getPaintFlags()
                | android.graphics.Paint.STRIKE_THRU_TEXT_FLAG);
        title.setPadding(0, 0, 0, 0);
        texts.addView(title);
        String repeat = t.optInt("intervalMinutes", 0) > 0
                ? " · 每" + t.optInt("intervalMinutes") + "分钟（"
                + fmtMinuteOfDay(t.optInt("windowStartMin", 540)) + "–"
                + fmtMinuteOfDay(t.optInt("windowEndMin", 1080)) + "）"
                : "";
        long tSnoozed = t.optLong("snoozedUntil");
        String stateText = skipped ? "已跳过"
                : tSnoozed > System.currentTimeMillis()
                ? lblSnooze + " · " + Store.fmtTime(tSnoozed) + "再提醒" + repeat
                : "下次 " + Store.fmtDateTime(t.optLong("triggerAt")) + repeat
                + " · 晚点" + Store.timerSnooze(t) + "分钟";
        long liveDue = tSnoozed > System.currentTimeMillis()
                ? tSnoozed : t.optLong("triggerAt");
        TextView sub = tv(skipped ? stateText
                : stateText + " · " + relativeSecText(liveDue,
                        System.currentTimeMillis(), tSnoozed > System.currentTimeMillis()),
                12.5f, MUTED, false);
        sub.setPadding(0, dp(2), 0, 0);
        sub.setMaxLines(1);
        sub.setEllipsize(android.text.TextUtils.TruncateAt.END);
        if (!skipped) bindLive(tSnoozed > System.currentTimeMillis() ? 4 : 3,
                sub, null, liveDue, stateText + " · ", "");
        texts.addView(sub);
        top.addView(texts, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        feedback(top);
        top.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showTimerStatusSheet(t); }
        });
        card.addView(top);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setPadding(0, dp(14), 0, 0);
        if (skipped) {
            actions.addView(pillButton(R.drawable.ic_check, "补做完成", true,
                    new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            Scheduler.completeTimer(MainActivity.this, t.optString("id"));
                            toast("已完成");
                            refreshTimerCardLocal(t.optString("id"));
                        }
                    }));
            View gapS = new View(this);
            actions.addView(gapS, new LinearLayout.LayoutParams(dp(10), 1));
            actions.addView(pillButton(0, "改回待处理", false,
                    new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            restoreTimerPending(t);
                            refreshTimerCardLocal(t.optString("id"));
                        }
                    }));
        } else {
            actions.addView(pillButton(R.drawable.ic_check, lblDo, true,
                    new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            Scheduler.completeTimer(MainActivity.this, t.optString("id"));
                            toast("已完成");
                            refreshTimerCardLocal(t.optString("id"));
                        }
                    }));
            View gap = new View(this);
            actions.addView(gap, new LinearLayout.LayoutParams(dp(10), 1));
            actions.addView(pillButton(0,
                    lblSnooze, false,
                    new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            Scheduler.snoozeTimer(MainActivity.this, t.optString("id"),
                                    Store.timerSnooze(t));
                            toast(Store.timerSnooze(t) + " 分钟后再提醒");
                            refreshTimerCardLocal(t.optString("id"));
                        }
                    }));
            View gap2 = new View(this);
            actions.addView(gap2, new LinearLayout.LayoutParams(dp(10), 1));
            actions.addView(pillButton(0, lblSkip, false,
                    new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            Scheduler.skipTimer(MainActivity.this, t.optString("id"));
                            toast("已跳过");
                            refreshTimerCardLocal(t.optString("id"));
                        }
                    }));
        }
        card.addView(actions);
        LinearLayout cancelRow = new LinearLayout(this);
        cancelRow.setOrientation(LinearLayout.HORIZONTAL);
        cancelRow.setPadding(0, dp(8), 0, 0);
        cancelRow.addView(pillButton(0, "取消这个提醒", false, new View.OnClickListener() {
            @Override public void onClick(View v) {
                final JSONObject root = Store.load(MainActivity.this);
                deleteWithUndo(root, Store.timers(root), t, new Runnable() {
                    @Override public void run() {
                        if (Store.findById(Store.timers(root), t.optString("id")) != null) {
                            Scheduler.scheduleTimer(MainActivity.this, t);
                        } else {
                            Scheduler.cancelTimer(MainActivity.this, t.optString("id"));
                        }
                        WidgetProvider.updateAll(MainActivity.this);
                    }
                });
            }
        }));
        card.addView(cancelRow);
        feedback(card);
        card.setContentDescription(t.optString("title") + "，修改状态");
        card.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showTimerStatusSheet(t); }
        });
        return card;
    }

    // ---------- editable status: 待处理 / 已完成 / 已跳过 ----------

    private void restorePlanPending(JSONObject p) {
        JSONObject root = Store.load(this);
        JSONObject h = Store.findHistory(root, p.optString("id"), p.optLong("due"), "plan");
        if (h != null) {
            Scheduler.setHistoryStatus(this, h.optString("id"), Store.ST_PENDING);
        } else {
            JSONObject plan = Store.findPlan(root, p.optString("id"));
            if (plan != null) {
                try {
                    plan.remove("state");
                    plan.put("noFireForDue", plan.optLong("due"));
                } catch (Exception ignored) {
                }
                Store.save(this, root);
                Scheduler.schedulePlan(this, plan);
            }
        }
        toast("已改回待处理");
    }

    private void restoreTimerPending(JSONObject t) {
        JSONObject root = Store.load(this);
        JSONObject h = Store.findHistory(root, t.optString("id"),
                t.optLong("triggerAt"), "timer");
        if (h != null) {
            Scheduler.setHistoryStatus(this, h.optString("id"), Store.ST_PENDING);
        } else {
            JSONObject timer = Store.findTimer(root, t.optString("id"));
            if (timer != null) {
                try {
                    timer.remove("state");
                    timer.put("noFireForDue", timer.optLong("triggerAt"));
                } catch (Exception ignored) {
                }
                Store.save(this, root);
                Scheduler.scheduleTimer(this, timer);
            }
        }
        toast("已改回待处理");
    }

    /** index: 0 待处理, 1 已完成, 2 已跳过 */
    private void showStatusSheet(String title, String current, final ChoiceCallback callback) {
        final Dialog dialog = bottomSheet();
        LinearLayout sheet = sheetLayout(dialog);
        TextView t = tv(title, 17, INK, true);
        t.setPadding(dp(4), dp(2), dp(4), dp(4));
        sheet.addView(t);
        TextView sub = tv("改完后历史和统计会一起更新", 12.5f, MUTED, false);
        sub.setPadding(dp(4), 0, dp(4), dp(10));
        sheet.addView(sub);
        String[] labels = {"待处理", "已完成", "已跳过"};
        int[] icons = {R.drawable.ic_clock, R.drawable.ic_check, R.drawable.ic_close};
        String[] values = {Store.ST_PENDING, Store.ST_DONE, Store.ST_SKIPPED};
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            boolean cur = values[i].equals(current);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(14), dp(14), dp(14), dp(14));
            row.setBackground(ripple(rounded(cur ? SOFT : SOFT2, dp(16), 0),
                    accentAlpha(0x14)));
            ImageView iv = icon(icons[i], cur ? TEAL : MUTED, 20);
            row.addView(iv, new LinearLayout.LayoutParams(dp(20), dp(20)));
            TextView label = tv(labels[i] + (cur ? "（当前）" : ""), 15.5f,
                    cur ? TEAL_DEEP : INK, cur);
            label.setPadding(dp(12), 0, 0, 0);
            row.addView(label, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            if (cur) {
                ImageView ck = icon(R.drawable.ic_check, TEAL, 18);
                row.addView(ck, new LinearLayout.LayoutParams(dp(18), dp(18)));
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, dp(3), 0, dp(3));
            row.setLayoutParams(lp);
            feedback(row);
            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    dialog.dismiss();
                    callback.onChoice(idx);
                }
            });
            sheet.addView(row);
        }
        showSheet(dialog, sheet);
    }

    private void showPlanStatusSheet(final JSONObject p) {
        String current = Store.isSkippedState(p) ? Store.ST_SKIPPED : Store.ST_PENDING;
        showStatusSheet(p.optString("title"), current, new ChoiceCallback() {
            @Override public void onChoice(int idx) {
                if (idx == 0) {
                    if (Store.isSkippedState(p)) restorePlanPending(p);
                    else toast("已经是待处理");
                } else if (idx == 1) {
                    Scheduler.completePlan(MainActivity.this, p.optString("id"));
                    toast("已完成");
                } else {
                    Scheduler.skipPlan(MainActivity.this, p.optString("id"));
                    toast("已跳过");
                }
                refreshAfterPlanChange(p.optString("id"));
            }
        });
    }

    private void showTimerStatusSheet(final JSONObject t) {
        String current = Store.isSkippedState(t) ? Store.ST_SKIPPED : Store.ST_PENDING;
        showStatusSheet(t.optString("title"), current, new ChoiceCallback() {
            @Override public void onChoice(int idx) {
                if (idx == 0) {
                    if (Store.isSkippedState(t)) restoreTimerPending(t);
                    else toast("已经是待处理");
                } else if (idx == 1) {
                    Scheduler.completeTimer(MainActivity.this, t.optString("id"));
                    toast("已完成");
                } else {
                    Scheduler.skipTimer(MainActivity.this, t.optString("id"));
                    toast("已跳过");
                }
                refreshAfterTimerChange(t.optString("id"));
            }
        });
    }

    private void showHistoryStatusSheet(final JSONObject h) {
        showStatusSheet(h.optString("title"), Store.historyStatus(h),
                new ChoiceCallback() {
                    @Override public void onChoice(int idx) {
                        String[] values = {Store.ST_PENDING, Store.ST_DONE, Store.ST_SKIPPED};
                        Scheduler.setHistoryStatus(MainActivity.this,
                                h.optString("id"), values[idx]);
                        toast(idx == 0 ? "已改回待处理"
                                : idx == 1 ? "已改成已完成，统计已更新"
                                : "已改成已跳过，统计已更新");
                        refreshAfterHistoryChange(h);
                    }
                });
    }

    // ---------- 短时 ----------

    private void renderTimers(JSONObject root) {
        tabHead("规划", "快捷提醒 · " + Store.sortedTimers(root).size() + " 个进行中", false);
        content.addView(planSegment(10));

        // 2x2 preset cards
        LinearLayout row1 = new LinearLayout(this);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        row1.addView(presetCard(R.drawable.ic_drop, "喝水", "30 分钟后", "喝水", 30));
        row1.addView(presetCard(R.drawable.ic_activity, "起来活动", "1 小时后", "起来活动一下", 60));
        content.addView(row1);
        LinearLayout row2 = new LinearLayout(this);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams row2Lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        row2Lp.setMargins(0, dp(12), 0, 0);
        row2.setLayoutParams(row2Lp);
        row2.addView(presetCard(R.drawable.ic_eye, "休息眼睛", "2 小时后", "休息眼睛", 120));
        row2.addView(presetCard(R.drawable.ic_timer, "自定义", "任意时长 · 可重复", null, 0));
        content.addView(row2);

        content.addView(sectionTitle("进行中"));
        List<JSONObject> timers = Store.sortedTimers(root);
        if (timers.isEmpty()) {
            content.addView(emptyCard(R.drawable.ic_timer,
                    "还没有快捷提醒", "新建快捷提醒"));
        } else {
            for (JSONObject t : timers) content.addView(timerCard(t));
        }
    }

    private View presetCard(int iconRes, String label, String sub,
                            final String presetTitle, final int presetMinutes) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(14), dp(14), dp(14), dp(12));
        card.setBackground(ripple(rounded(CARD, dp(16), LINE), accentAlpha(0x1A)));
        card.setElevation(0);
        FrameLayout iconWrap = new FrameLayout(this);
        iconWrap.setBackground(rounded(SOFT, dp(24), 0));
        ImageView iv = icon(iconRes, TEAL, 24);
        FrameLayout.LayoutParams ivLp = new FrameLayout.LayoutParams(dp(24), dp(24));
        ivLp.gravity = Gravity.CENTER;
        iconWrap.addView(iv, ivLp);
        card.addView(iconWrap, new LinearLayout.LayoutParams(dp(40), dp(40)));
        TextView l = tv(label, 16, INK, true);
        l.setPadding(0, dp(10), 0, 0);
        card.addView(l);
        TextView s = tv(sub, 12.5f, MUTED, false);
        s.setPadding(0, dp(2), 0, 0);
        card.addView(s);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMargins(dp(5), 0, dp(5), 0);
        card.setLayoutParams(lp);
        feedback(card);
        card.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showTimerDialog(presetTitle, presetMinutes); }
        });
        return card;
    }

    // ---------- 日历统计 ----------

    /** Calendar view switcher: 周 / 月 / 年 (v4.1). */
    private View calViewSegment() {
        LinearLayout track = new LinearLayout(this);
        track.setOrientation(LinearLayout.HORIZONTAL);
        track.setPadding(dp(3), dp(3), dp(3), dp(3));
        track.setBackground(rounded(SOFT2, dp(13), 0));
        String[] names = {"周", "月", "年"};
        for (int i = 0; i < names.length; i++) {
            final int mode = i;
            boolean selected = mode == calViewMode;
            TextView seg = tv(names[i], 14, selected ? INK : MUTED, selected);
            seg.setGravity(Gravity.CENTER);
            seg.setPadding(0, dp(8), 0, dp(8));
            seg.setMinHeight(dp(42));
            if (selected) {
                seg.setBackground(rounded(darkMode ? LINE : CARD, dp(10), 0));
                seg.setScaleX(0.96f); seg.setScaleY(0.96f);
                seg.animate().scaleX(1f).scaleY(1f).setDuration(dur(280))
                        .setInterpolator(SPRING).start();
            }
            else seg.setBackground(ripple(rounded(0, dp(10), 0), accentAlpha(0x14)));
            feedback(seg);
            seg.setSelected(selected);
            if (Build.VERSION.SDK_INT >= 30)
                seg.setStateDescription(selected ? "已选中" : null);
            seg.setContentDescription(names[i] + "视图" + (selected ? "，已选中" : ""));
            seg.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (mode != calViewMode) { calViewMode = mode; render(); }
                }
            });
            track.addView(seg, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, dp(10));
        track.setLayoutParams(lp);
        return track;
    }

    private View calProgressBar(float frac, int color) {
        FrameLayout track = new FrameLayout(this);
        track.setBackground(rounded(SOFT2, dp(4), 0));
        final View fill = new View(this);
        GradientDrawable fillBg = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{tint(color, 0.25f), color});
        fillBg.setCornerRadius(dp(4));
        fill.setBackground(fillBg);
        FrameLayout.LayoutParams fillLp = new FrameLayout.LayoutParams(0, dp(8));
        // width set after layout via weight trick: use percent through post
        final float f = Math.max(0f, Math.min(1f, frac));
        track.addView(fill, fillLp);
        track.post(new Runnable() {
            @Override public void run() {
                ViewGroup.LayoutParams lp = fill.getLayoutParams();
                int target = (int) (track.getWidth() * f);
                if (f > 0 && target < dp(8)) target = dp(8);
                if (dur(1) == 0 || target <= 0) {
                    lp.width = target;
                    fill.setLayoutParams(lp);
                    return;
                }
                final int tw = target;
                android.animation.ValueAnimator va =
                        android.animation.ValueAnimator.ofInt(0, tw);
                va.setDuration(dur(560));
                va.setInterpolator(EASE_OUT);
                va.addUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener() {
                    @Override public void onAnimationUpdate(android.animation.ValueAnimator a) {
                        ViewGroup.LayoutParams l2 = fill.getLayoutParams();
                        l2.width = (Integer) a.getAnimatedValue();
                        fill.setLayoutParams(l2);
                    }
                });
                va.start();
            }
        });
        track.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(8)));
        return track;
    }

    /** 本周/本月/本年完成: rate over what is already due only, future
     *  pending items listed separately (v4.3). */
    private void addRangeOutline(JSONObject root, String label,
                                 long start, long end, long now) {
        JSONObject st = Store.rangeStats(root, start, end, now);
        int done = st.optInt("done"), total = st.optInt("total");
        int overdue = st.optInt("overdue");
        int skipped = st.optInt("skipped");
        int future = st.optInt("future"), dueTotal = st.optInt("dueTotal");
        LinearLayout card = cardLayout();
        card.setPadding(dp(16), dp(12), dp(16), dp(12));
        LinearLayout.LayoutParams cardLp =
                (LinearLayout.LayoutParams) card.getLayoutParams();
        cardLp.setMargins(0, dp(10), 0, dp(12));
        if (total == 0) {
            TextView empty = tv(label + "完成 · 无规划",
                    13.5f, MUTED, false);
            empty.setPadding(0, 0, 0, 0);
            card.addView(empty);
            content.addView(card);
            return;
        }
        int rate = dueTotal == 0 ? 0 : Math.round(100f * done / dueTotal);
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = tv(label + "完成", 13, MUTED, true);
        title.setPadding(0, 0, 0, 0);
        top.addView(title);
        TextView rateTv = tv(dueTotal == 0 ? "  —" : "  " + rate + "%",
                20, TEAL_DEEP, true);
        rateTv.setPadding(0, 0, 0, 0);
        top.addView(rateTv);
        TextView counts = tv("完成 " + done + "/" + dueTotal
                + (overdue > 0 ? " · 还没做 " + overdue : "")
                + (skipped > 0 ? " · 跳过 " + skipped : "")
                + (future > 0 ? " · 未来 " + future : ""),
                12.5f, MUTED, false);
        counts.setPadding(dp(8), dp(3), 0, 0);
        counts.setMaxLines(1);
        counts.setEllipsize(android.text.TextUtils.TruncateAt.END);
        top.addView(counts, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(top);
        View bar = calProgressBar(dueTotal == 0 ? 0 : (float) done / dueTotal, TEAL);
        LinearLayout.LayoutParams barLp = (LinearLayout.LayoutParams) bar.getLayoutParams();
        barLp.height = dp(6);
        barLp.setMargins(0, dp(8), 0, 0);
        card.addView(bar);
        JSONObject cats = st.optJSONObject("categories");
        if (cats != null && cats.length() > 0) {
            java.util.List<String> keys = new java.util.ArrayList<>();
            java.util.Iterator<String> it = cats.keys();
            while (it.hasNext()) keys.add(it.next());
            Collections.sort(keys, new Comparator<String>() {
                @Override public int compare(String a, String b) {
                    return cats.optInt(b) - cats.optInt(a);
                }
            });
            StringBuilder sb = new StringBuilder();
            for (String k : keys) {
                if (sb.length() > 0) sb.append(" · ");
                sb.append(k).append(" ").append(cats.optInt(k));
            }
            TextView catTv = tv(sb.toString(), 12, FAINT, false);
            catTv.setPadding(0, dp(7), 0, 0);
            catTv.setMaxLines(1);
            catTv.setEllipsize(android.text.TextUtils.TruncateAt.END);
            card.addView(catTv);
        }
        content.addView(card);
    }

    private View outlineStat(String value, String label, int color) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER);
        TextView v = tv(value, 19, color, true);
        v.setGravity(Gravity.CENTER);
        v.setPadding(0, 0, 0, 0);
        v.setMaxLines(1);
        col.addView(v);
        TextView l = tv(label, 12, MUTED, false);
        l.setGravity(Gravity.CENTER);
        l.setPadding(0, dp(2), 0, 0);
        col.addView(l);
        col.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return col;
    }

    /** Apple-Calendar style one-line top bar (v4.4): title left (tap =
     *  jump/pick), optional plain-text 今天, plain ‹ › glyphs right.
     *  No grey pills, no big circles; 48dp hit areas kept. */
    private LinearLayout calTopBar(String title, String prevCd, String nextCd,
                                   View.OnClickListener prev,
                                   View.OnClickListener next,
                                   View.OnClickListener titleClick,
                                   String todayLabel,
                                   View.OnClickListener todayClick) {
        LinearLayout nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        nav.setGravity(Gravity.CENTER_VERTICAL);
        nav.setMinimumHeight(dp(48));
        LinearLayout titleWrap = new LinearLayout(this);
        titleWrap.setOrientation(LinearLayout.HORIZONTAL);
        titleWrap.setGravity(Gravity.CENTER_VERTICAL);
        titleWrap.setMinimumHeight(dp(48));
        titleWrap.setPadding(dp(2), 0, dp(10), 0);
        TextView t = tv(title, 20, INK, true);
        t.setPadding(0, 0, 0, 0);
        t.setMaxLines(1);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        titleWrap.addView(t);
        if (titleClick != null) {
            TextView caret = tv(" ▾", 12, TEAL_DEEP, true);
            caret.setPadding(0, dp(2), 0, 0);
            titleWrap.addView(caret);
            titleWrap.setBackground(ripple(rounded(0, dp(12), 0), accentAlpha(0x14)));
            feedback(titleWrap);
            titleWrap.setContentDescription(title + "，点按跳转日期");
            titleWrap.setOnClickListener(titleClick);
        }
        nav.addView(titleWrap, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (todayClick != null) {
            TextView today = tv(todayLabel, 15, TEAL_DEEP, true);
            today.setGravity(Gravity.CENTER);
            today.setPadding(dp(10), 0, dp(10), 0);
            today.setMinHeight(dp(48));
            today.setBackground(ripple(rounded(0, dp(12), 0), accentAlpha(0x14)));
            feedback(today);
            today.setContentDescription(todayLabel);
            today.setOnClickListener(todayClick);
            nav.addView(today);
        }
        nav.addView(calArrow("‹", prevCd, prev));
        nav.addView(calArrow("›", nextCd, next));
        return nav;
    }

    private View calArrow(String glyph, String cd,
                          View.OnClickListener listener) {
        TextView btn = tv(glyph, 24, MUTED, false);
        btn.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 24);
        btn.setGravity(Gravity.CENTER);
        btn.setPadding(0, 0, 0, dp(3));
        btn.setBackground(ripple(rounded(0, dp(24), 0), accentAlpha(0x1A)));
        btn.setContentDescription(cd);
        feedback(btn);
        btn.setOnClickListener(listener);
        btn.setLayoutParams(new LinearLayout.LayoutParams(dp(44), dp(48)));
        return btn;
    }

    private String monthDayLabel(long dayStart) {
        Calendar c = Store.cal(dayStart);
        return (c.get(Calendar.MONTH) + 1) + "月" + c.get(Calendar.DAY_OF_MONTH) + "日";
    }

    /** Week view: seven day rows with that day's plans + week outline. */
    private void renderCalendarWeek(final JSONObject root) {
        final long now = System.currentTimeMillis();
        final int weekStartSetting = Store.weekStart(Store.settings(root));
        final long weekStart = Store.weekStartOf(selectedDay, weekStartSetting);
        final long weekEnd = weekStart + 7L * 24 * 3600 * 1000;
        final long startToday = Store.startOfDay(now);
        tabHead("规划", "日历 · 周", false);
        content.addView(planSegment(1));
        content.addView(calViewSegment());

        SwipeLayout card = new SwipeLayout();
        card.setPadding(dp(14), dp(4), dp(14), dp(6));
        card.setBackground(cardBg(dp(20)));
        elevateCard(card);
        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cardLp.setMargins(0, 0, 0, dp(12));
        card.setLayoutParams(cardLp);
        boolean thisWeek = weekStart == Store.weekStartOf(startToday, weekStartSetting);
        card.addView(calTopBar(monthDayLabel(weekStart) + " – "
                        + monthDayLabel(weekEnd - 24L * 3600 * 1000),
                "上一周", "下一周",
                new View.OnClickListener() {
                    @Override public void onClick(View v) { shiftCalWeek(-1); }
                },
                new View.OnClickListener() {
                    @Override public void onClick(View v) { shiftCalWeek(1); }
                },
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        showDateSheet("跳转日期", selectedDay, new DatePickCallback() {
                            @Override public void onDate(long dayStartMillis) {
                                selectedDay = dayStartMillis;
                                displayedMonth = Store.cal(dayStartMillis);
                                displayedMonth.set(Calendar.DAY_OF_MONTH, 1);
                                render();
                            }
                        });
                    }
                },
                thisWeek ? null : "本周",
                thisWeek ? null : new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        monthAnimDir = weekStart > startToday ? -1 : 1;
                        selectedDay = startToday;
                        displayedMonth = Store.cal(startToday);
                        displayedMonth.set(Calendar.DAY_OF_MONTH, 1);
                        render();
                    }
                }));
        String[] namesMon = {"周一", "周二", "周三", "周四", "周五", "周六", "周日"};
        String[] namesSun = {"周日", "周一", "周二", "周三", "周四", "周五", "周六"};
        String[] names = weekStartSetting == 7 ? namesSun : namesMon;
        for (int i = 0; i < 7; i++) {
            final long day = weekStart + i * 24L * 3600 * 1000;
            boolean isToday = day == startToday;
            boolean isSelected = day == selectedDay;
            if (i > 0) {
                View hair = new View(this);
                hair.setBackgroundColor(LINE);
                LinearLayout.LayoutParams hairLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1) / 2));
                hairLp.setMargins(dp(52), dp(2), 0, dp(2));
                card.addView(hair, hairLp);
            }
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setPadding(dp(4), dp(3), dp(4), dp(3));
            row.setMinimumHeight(dp(54));
            if (isSelected) row.setBackground(rounded(SOFT, dp(14), 0));
            // date column: weekday grey + number (selected deep circle,
            // today teal + dot) — same language as the home week strip
            LinearLayout dateCol = new LinearLayout(this);
            dateCol.setOrientation(LinearLayout.VERTICAL);
            dateCol.setGravity(Gravity.CENTER_HORIZONTAL);
            TextView wd = tv(names[i], 10.5f, FAINT, false);
            wd.setGravity(Gravity.CENTER);
            wd.setPadding(0, 0, 0, 0);
            dateCol.addView(wd);
            FrameLayout numWrap = new FrameLayout(this);
            if (isSelected) {
                GradientDrawable circle = new GradientDrawable();
                circle.setShape(GradientDrawable.OVAL);
                circle.setColor(ACCENT_FILL);
                numWrap.setBackground(circle);
            }
            TextView num = tv(String.valueOf(
                    Store.cal(day).get(Calendar.DAY_OF_MONTH)), 15,
                    isSelected ? ON_ACCENT : isToday ? TEAL_DEEP : INK,
                    isSelected || isToday);
            num.setGravity(Gravity.CENTER);
            num.setPadding(0, 0, 0, 0);
            FrameLayout.LayoutParams numLp =
                    new FrameLayout.LayoutParams(dp(32), dp(32));
            numLp.gravity = Gravity.CENTER;
            numWrap.addView(num, numLp);
            LinearLayout.LayoutParams nwLp =
                    new LinearLayout.LayoutParams(dp(32), dp(32));
            nwLp.setMargins(0, dp(2), 0, 0);
            nwLp.gravity = Gravity.CENTER_HORIZONTAL;
            dateCol.addView(numWrap, nwLp);
            FrameLayout dotWrap = new FrameLayout(this);
            if (isToday) {
                View dot = new View(this);
                GradientDrawable dd = new GradientDrawable();
                dd.setShape(GradientDrawable.OVAL);
                dd.setColor(TEAL_DEEP);
                dot.setBackground(dd);
                FrameLayout.LayoutParams dotLp =
                        new FrameLayout.LayoutParams(dp(5), dp(5));
                dotLp.gravity = Gravity.CENTER;
                dotWrap.addView(dot, dotLp);
            }
            dateCol.addView(dotWrap, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(6)));
            row.addView(dateCol, new LinearLayout.LayoutParams(dp(44),
                    ViewGroup.LayoutParams.WRAP_CONTENT));
            LinearLayout entriesCol = new LinearLayout(this);
            entriesCol.setOrientation(LinearLayout.VERTICAL);
            entriesCol.setPadding(dp(8), 0, 0, 0);
            entriesCol.setGravity(Gravity.CENTER_VERTICAL);
            List<JSONObject> entries = Store.scheduleEntriesOnDay(root, day);
            if (entries.isEmpty()) {
                TextView none = tv(isToday ? "今天还没有安排" : "无安排",
                        13, FAINT, false);
                none.setPadding(0, dp(4), 0, dp(4));
                entriesCol.addView(none);
            } else {
                int shown = 0;
                for (final JSONObject e : entries) {
                    if (shown >= (entries.size() > 2 ? 1 : 2)) break;
                    shown++;
                    entriesCol.addView(weekEntryRow(e, now));
                }
                if (entries.size() > shown) {
                    TextView more = tv("还有 " + (entries.size() - shown) + " 条 ›",
                            12.5f, TEAL_DEEP, true);
                    more.setPadding(dp(14), dp(2), 0, dp(2));
                    more.setMinHeight(dp(24));
                    feedback(more);
                    more.setOnClickListener(new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            selectedDay = day;
                            calViewMode = 1;
                            displayedMonth = Store.cal(day);
                            displayedMonth.set(Calendar.DAY_OF_MONTH, 1);
                            render();
                        }
                    });
                    entriesCol.addView(more);
                }
            }
            row.addView(entriesCol, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            feedback(row);
            row.setSelected(isSelected);
            if (Build.VERSION.SDK_INT >= 30)
                row.setStateDescription(isSelected ? "已选中" : null);
            row.setContentDescription(monthDayLabel(day) + " " + names[i]
                    + (isToday ? "，今天" : "")
                    + (isSelected ? "，已选中" : "")
                    + (entries.isEmpty() ? "，无安排"
                            : "，" + entries.size() + " 条安排"));
            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (selectedDay != day) { selectedDay = day; render(); }
                }
            });
            card.addView(row);
        }
        card.onSwipeLeft = new Runnable() {
            @Override public void run() { shiftCalWeek(1); }
        };
        card.onSwipeRight = new Runnable() {
            @Override public void run() { shiftCalWeek(-1); }
        };
        if (monthAnimDir != 0) {
            pendingSlideView = card;
            pendingSlideDir = monthAnimDir;
        }
        content.addView(card);

        LinearLayout addRow = new LinearLayout(this);
        addRow.setOrientation(LinearLayout.HORIZONTAL);
        addRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView addTitle = tv(monthDayLabel(selectedDay) + " · "
                + Store.weekdayName(Store.dowMon1(Store.cal(selectedDay))),
                16, INK, true);
        addTitle.setPadding(dp(2), 0, 0, 0);
        addRow.addView(addTitle, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView addBtn = tv("＋ 添加规划", 13.5f, TEAL_DEEP, true);
        addBtn.setPadding(dp(12), dp(7), dp(12), dp(7));
        addBtn.setMinHeight(dp(48));
        addBtn.setGravity(Gravity.CENTER);
        addBtn.setBackground(ripple(rounded(SOFT2, dp(15), 0), accentAlpha(0x14)));
        feedback(addBtn);
        addBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showPlanEditor(null, selectedDay); }
        });
        addRow.addView(addBtn);
        content.addView(addRow);

        addRangeOutline(root, weekStart == Store.weekStartOf(startToday, weekStartSetting) ? "本周" : monthDayLabel(weekStart) + "起一周", weekStart, weekEnd, now);
    }

    private void shiftCalWeek(int dir) {
        selectedDay += dir * 7L * 24 * 3600 * 1000;
        displayedMonth = Store.cal(selectedDay);
        displayedMonth.set(Calendar.DAY_OF_MONTH, 1);
        monthAnimDir = dir;
        render();
    }

    private View weekEntryRow(final JSONObject e, long now) {
        String status = e.optString("status", Store.ST_PENDING);
        boolean done = Store.ST_DONE.equals(status);
        boolean skipped = Store.ST_SKIPPED.equals(status);
        boolean overdue = !done && !skipped && e.optLong("due") < now;
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(4), dp(2), dp(4), dp(2));
        row.setMinimumHeight(dp(24));
        View dot = new View(this);
        GradientDrawable dd = new GradientDrawable();
        dd.setShape(GradientDrawable.OVAL);
        dd.setColor(done ? GREEN : skipped ? FAINT : overdue ? RED : TEAL_BRIGHT);
        dot.setBackground(dd);
        LinearLayout.LayoutParams dotLp =
                new LinearLayout.LayoutParams(dp(7), dp(7));
        dotLp.setMargins(dp(2), 0, dp(8), 0);
        row.addView(dot, dotLp);
        TextView time = tv(Store.fmtTime(e.optLong("due")), 12.5f,
                overdue ? RED_TEXT : MUTED, overdue);
        time.setPadding(0, 0, 0, 0);
        row.addView(time, new LinearLayout.LayoutParams(dp(46),
                ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView title = tv(e.optString("title"), 13.5f,
                done || skipped ? MUTED : INK, false);
        title.setPadding(0, 0, 0, 0);
        title.setMaxLines(1);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        if (done || skipped) {
            title.setPaintFlags(title.getPaintFlags()
                    | android.graphics.Paint.STRIKE_THRU_TEXT_FLAG);
        }
        row.addView(title, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (done || skipped || overdue) {
            TextView st = tv(done ? "已完成" : skipped ? "已跳过" : "还没做",
                    11.5f, done ? GREEN_TEXT : skipped ? FAINT : RED_TEXT, true);
            st.setPadding(dp(6), 0, 0, 0);
            row.addView(st);
        }
        feedback(row);
        row.setContentDescription(e.optString("title") + "，查看规划详情");
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                JSONObject plan = e.optJSONObject("plan");
                JSONObject hist = e.optJSONObject("history");
                if (plan != null) showPlanActions(plan);
                else if (hist != null) {
                    JSONObject found = Store.findPlan(
                            Store.load(MainActivity.this), hist.optString("planId"));
                    if (found != null) showPlanActions(found);
                    else showHistoryStatusSheet(hist);
                }
            }
        });
        return row;
    }

    /** Year view: 12 month cards (rate + done/total), tap into month. */
    private void renderCalendarYear(final JSONObject root) {
        final long now = System.currentTimeMillis();
        final int year = displayedMonth.get(Calendar.YEAR);
        tabHead("规划", "日历 · 年", false);
        content.addView(planSegment(1));
        content.addView(calViewSegment());

        SwipeLayout card = new SwipeLayout();
        card.setPadding(dp(14), dp(4), dp(14), dp(12));
        card.setBackground(cardBg(dp(20)));
        elevateCard(card);
        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cardLp.setMargins(0, 0, 0, dp(12));
        card.setLayoutParams(cardLp);
        boolean thisYear = year == Store.cal(now).get(Calendar.YEAR);
        card.addView(calTopBar(year + "年", "上一年", "下一年",
                new View.OnClickListener() {
                    @Override public void onClick(View v) { shiftCalYear(-1); }
                },
                new View.OnClickListener() {
                    @Override public void onClick(View v) { shiftCalYear(1); }
                },
                new View.OnClickListener() {
                    @Override public void onClick(View v) { showYearMonthPicker(); }
                },
                thisYear ? null : "今年",
                thisYear ? null : new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        monthAnimDir = year > Store.cal(now).get(Calendar.YEAR) ? -1 : 1;
                        displayedMonth = Calendar.getInstance();
                        displayedMonth.set(Calendar.DAY_OF_MONTH, 1);
                        selectedDay = Store.startOfDay(now);
                        render();
                    }
                }));
        for (int r = 0; r < 4; r++) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setPadding(0, dp(8), 0, 0);
            for (int c = 0; c < 3; c++) {
                final int month = r * 3 + c;
                Calendar mStart = Calendar.getInstance();
                mStart.set(year, month, 1, 0, 0, 0);
                mStart.set(Calendar.MILLISECOND, 0);
                Calendar mEnd = (Calendar) mStart.clone();
                mEnd.add(Calendar.MONTH, 1);
                JSONObject st = Store.rangeStats(root,
                        mStart.getTimeInMillis(), mEnd.getTimeInMillis(), now);
                int done = st.optInt("done"), total = st.optInt("total");
                int dueTotal = st.optInt("dueTotal"), future = st.optInt("future");
                boolean isThisMonth = year == Store.cal(now).get(Calendar.YEAR)
                        && month == Store.cal(now).get(Calendar.MONTH);
                LinearLayout cell = new LinearLayout(this);
                cell.setOrientation(LinearLayout.VERTICAL);
                cell.setPadding(dp(10), dp(8), dp(10), dp(8));
                cell.setBackground(ripple(rounded(
                        isThisMonth ? SOFT : SOFT2, dp(14), 0), accentAlpha(0x14)));
                TextView name = tv((month + 1) + "月" + (isThisMonth ? " · 本月" : ""),
                        14.5f, isThisMonth ? TEAL_DEEP : INK, true);
                name.setPadding(0, 0, 0, 0);
                name.setMaxLines(1);
                cell.addView(name);
                TextView rate = tv(dueTotal == 0 ? "—"
                        : Math.round(100f * done / dueTotal) + "%",
                        17, total == 0 ? FAINT : TEAL_DEEP, true);
                rate.setPadding(0, dp(1), 0, 0);
                cell.addView(rate);
                View bar = calProgressBar(
                        dueTotal == 0 ? 0 : (float) done / dueTotal, TEAL);
                LinearLayout.LayoutParams barLp =
                        (LinearLayout.LayoutParams) bar.getLayoutParams();
                barLp.height = dp(5);
                barLp.setMargins(0, dp(5), 0, dp(5));
                cell.addView(bar);
                TextView sub = tv(total == 0 ? "无规划"
                        : "完成 " + done + "/" + dueTotal
                                + (future > 0 ? " · 未来 " + future : ""),
                        11.5f, MUTED, false);
                sub.setPadding(0, 0, 0, 0);
                sub.setMaxLines(1);
                sub.setEllipsize(android.text.TextUtils.TruncateAt.END);
                cell.addView(sub);
                feedback(cell);
                boolean isDisplayed = year == displayedMonth.get(Calendar.YEAR)
                        && month == displayedMonth.get(Calendar.MONTH);
                cell.setSelected(isDisplayed);
                if (Build.VERSION.SDK_INT >= 30)
                    cell.setStateDescription(isDisplayed ? "已选中" : null);
                cell.setContentDescription(year + "年" + (month + 1) + "月"
                        + (isThisMonth ? "，本月" : "")
                        + (isDisplayed ? "，已选中" : "")
                        + (total == 0 ? "，无规划"
                                : "，完成 " + done + "/" + dueTotal
                                        + (future > 0 ? "，未来 " + future + " 条" : ""))
                        + "，查看当月规划");
                cell.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        displayedMonth.set(Calendar.YEAR, year);
                        displayedMonth.set(Calendar.MONTH, month);
                        displayedMonth.set(Calendar.DAY_OF_MONTH, 1);
                        boolean thisMonth = year == Store.cal(now).get(Calendar.YEAR)
                                && month == Store.cal(now).get(Calendar.MONTH);
                        selectedDay = thisMonth ? Store.startOfDay(now)
                                : Store.startOfDay(displayedMonth.getTimeInMillis());
                        calViewMode = 1;
                        render();
                    }
                });
                LinearLayout.LayoutParams cellLp = new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                cellLp.setMargins(c == 0 ? 0 : dp(5), 0, c == 2 ? 0 : dp(5), 0);
                row.addView(cell, cellLp);
            }
            card.addView(row);
        }
        card.onSwipeLeft = new Runnable() {
            @Override public void run() { shiftCalYear(1); }
        };
        card.onSwipeRight = new Runnable() {
            @Override public void run() { shiftCalYear(-1); }
        };
        if (monthAnimDir != 0) {
            pendingSlideView = card;
            pendingSlideDir = monthAnimDir;
        }
        content.addView(card);

        Calendar yStart = Calendar.getInstance();
        yStart.set(year, 0, 1, 0, 0, 0);
        yStart.set(Calendar.MILLISECOND, 0);
        Calendar yEnd = (Calendar) yStart.clone();
        yEnd.add(Calendar.YEAR, 1);
        addRangeOutline(root, year == Store.cal(now).get(Calendar.YEAR) ? "本年" : year + "年", yStart.getTimeInMillis(),
                yEnd.getTimeInMillis(), now);
    }

    private void shiftCalYear(int dir) {
        displayedMonth.add(Calendar.YEAR, dir);
        monthAnimDir = dir;
        render();
    }

    private void renderCalendarStats(final JSONObject root) {
        final JSONArray history = Store.history(root);
        final long now = System.currentTimeMillis();
        final int weekStart = Store.weekStart(Store.settings(this)); // 1 Mon, 7 Sun

        if (calViewMode == 0) { renderCalendarWeek(root); return; }
        if (calViewMode == 2) { renderCalendarYear(root); return; }
        tabHead("规划", "日历 · 月", false);
        content.addView(planSegment(1));
        content.addView(calViewSegment());

        // visible grid range: 6 weeks starting at week-start on/before the 1st
        Calendar firstOfMonth = (Calendar) displayedMonth.clone();
        firstOfMonth.set(Calendar.DAY_OF_MONTH, 1);
        int offset = weekStart == 1
                ? Store.dowMon1(firstOfMonth) - 1
                : firstOfMonth.get(Calendar.DAY_OF_WEEK) - 1;
        final Calendar gridStart = (Calendar) firstOfMonth.clone();
        gridStart.add(Calendar.DAY_OF_YEAR, -offset);
        long rangeStart = Store.startOfDay(gridStart.getTimeInMillis());
        long rangeEnd = rangeStart + 42L * 24 * 3600 * 1000;

        // markers: [completed, pending, overdue, skipped] per day
        final Map<Long, int[]> markers = new HashMap<>();
        for (int i = 0; i < history.length(); i++) {
            JSONObject h = history.optJSONObject(i);
            if (h == null) continue;
            long day = Store.startOfDay(h.optLong("due"));
            if (day >= rangeStart && day < rangeEnd) {
                int[] m = markers.get(day);
                if (m == null) { m = new int[4]; markers.put(day, m); }
                if (Store.ST_SKIPPED.equals(Store.historyStatus(h))) m[3]++;
                else m[0]++;
            }
        }
        for (JSONObject plan : Store.sortedPlans(root)) {
            if (Store.isSkippedState(plan)) continue; // counted via history
            for (long occAt : Store.occurrencesIn(plan, rangeStart, rangeEnd)) {
                long day = Store.startOfDay(occAt);
                int[] m = markers.get(day);
                if (m == null) { m = new int[4]; markers.put(day, m); }
                if (occAt < now) m[2]++; else m[1]++;
            }
        }

        SwipeLayout calCard = new SwipeLayout();
        calCard.setPadding(dp(14), dp(4), dp(14), dp(10));
        calCard.setBackground(rounded(CARD, dp(16), LINE));
        calCard.setElevation(0);
        LinearLayout.LayoutParams calCardLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        calCardLp.setMargins(0, 0, 0, dp(12));
        calCard.setLayoutParams(calCardLp);

        // month header (v4.4): one line — title (tap = pick/jump),
        // plain 今天 text when away, plain ‹ › glyphs. No grey pills.
        boolean thisMonth = displayedMonth.get(Calendar.YEAR)
                        == Store.cal(now).get(Calendar.YEAR)
                && displayedMonth.get(Calendar.MONTH)
                        == Store.cal(now).get(Calendar.MONTH);
        calCard.addView(calTopBar(displayedMonth.get(Calendar.YEAR) + "年"
                        + (displayedMonth.get(Calendar.MONTH) + 1) + "月",
                "上个月", "下个月",
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        displayedMonth.add(Calendar.MONTH, -1);
                        selectedDay = Store.startOfDay(displayedMonth.getTimeInMillis());
                        monthAnimDir = -1;
                        render();
                    }
                },
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        displayedMonth.add(Calendar.MONTH, 1);
                        selectedDay = Store.startOfDay(displayedMonth.getTimeInMillis());
                        monthAnimDir = 1;
                        render();
                    }
                },
                new View.OnClickListener() {
                    @Override public void onClick(View v) { showYearMonthPicker(); }
                },
                thisMonth ? null : "今天",
                thisMonth ? null : new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        displayedMonth = Calendar.getInstance();
                        displayedMonth.set(Calendar.DAY_OF_MONTH, 1);
                        selectedDay = Store.startOfDay(System.currentTimeMillis());
                        render();
                    }
                }));

        // week header
        LinearLayout weekHeader = new LinearLayout(this);
        weekHeader.setOrientation(LinearLayout.HORIZONTAL);
        weekHeader.setPadding(0, dp(4), 0, 0);
        String[] wkMon = {"一", "二", "三", "四", "五", "六", "日"};
        String[] wkSun = {"日", "一", "二", "三", "四", "五", "六"};
        String[] wk = weekStart == 1 ? wkMon : wkSun;
        for (int i = 0; i < 7; i++) {
            boolean weekend = weekStart == 1 ? i >= 5 : (i == 0 || i == 6);
            TextView t = tv(wk[i], 12, weekend ? RED_TEXT : FAINT, true);
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, dp(4), 0, dp(2));
            weekHeader.addView(t, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        calCard.addView(weekHeader);

        // grid incl. adjacent-month days; only as many weeks as the month needs
        int daysInMonth = firstOfMonth.getActualMaximum(Calendar.DAY_OF_MONTH);
        int gridRows = (offset + daysInMonth + 6) / 7;
        for (int r = 0; r < gridRows; r++) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for (int c = 0; c < 7; c++) {
                Calendar dayCal = (Calendar) gridStart.clone();
                dayCal.add(Calendar.DAY_OF_YEAR, r * 7 + c);
                final long dayStart = Store.startOfDay(dayCal.getTimeInMillis());
                final int dayYear = dayCal.get(Calendar.YEAR);
                final int dayMonth = dayCal.get(Calendar.MONTH);
                boolean inMonth = dayMonth == displayedMonth.get(Calendar.MONTH)
                        && dayYear == displayedMonth.get(Calendar.YEAR);
                boolean isToday = Store.sameDay(dayStart, now);
                boolean isSelected = dayStart == selectedDay;

                FrameLayout cellWrap = new FrameLayout(this);
                LinearLayout cell = new LinearLayout(this);
                cell.setOrientation(LinearLayout.VERTICAL);
                cell.setGravity(Gravity.CENTER);
                int numColor = isSelected ? ON_ACCENT
                        : !inMonth ? FAINT
                        : isToday ? TEAL_DEEP : INK;
                TextView num = tv(String.valueOf(dayCal.get(Calendar.DAY_OF_MONTH)),
                        15, numColor, isToday || isSelected);
                num.setGravity(Gravity.CENTER);
                num.setPadding(0, 0, 0, 0);
                cell.addView(num);
                LinearLayout dots = new LinearLayout(this);
                dots.setOrientation(LinearLayout.HORIZONTAL);
                dots.setGravity(Gravity.CENTER);
                dots.setPadding(0, dp(3), 0, 0);
                if (isToday) {
                    View todayDot = new View(this);
                    GradientDrawable td = new GradientDrawable();
                    td.setShape(GradientDrawable.OVAL);
                    td.setColor(isSelected ? Color.WHITE : TEAL_DEEP);
                    todayDot.setBackground(td);
                    LinearLayout.LayoutParams tdlp =
                            new LinearLayout.LayoutParams(dp(5), dp(5));
                    tdlp.setMargins(dp(1), 0, dp(1), 0);
                    dots.addView(todayDot, tdlp);
                }
                int[] m = markers.get(dayStart);
                if (m != null) {
                    int[] cols = {GREEN, TEAL_BRIGHT, RED, FAINT};
                    for (int k = 0; k < 4; k++) {
                        if (m[k] <= 0) continue;
                        View dot = new View(this);
                        GradientDrawable dd = new GradientDrawable();
                        dd.setShape(GradientDrawable.OVAL);
                        dd.setColor(isSelected ? Color.WHITE : cols[k]);
                        dot.setBackground(dd);
                        LinearLayout.LayoutParams dlp =
                                new LinearLayout.LayoutParams(dp(5), dp(5));
                        dlp.setMargins(dp(1), 0, dp(1), 0);
                        dots.addView(dot, dlp);
                    }
                }
                cell.addView(dots, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, dp(8)));
                if (isSelected) {
                    GradientDrawable circle = new GradientDrawable();
                    circle.setShape(GradientDrawable.OVAL);
                    circle.setColor(ACCENT_FILL);
                    cell.setBackground(circle);
                    cell.setElevation(dp(3));
                }
                FrameLayout.LayoutParams cellLp = new FrameLayout.LayoutParams(dp(40), dp(40));
                cellLp.gravity = Gravity.CENTER;
                cellWrap.addView(cell, cellLp);
                cellWrap.setBackground(ripple(rounded(0x00000000, dp(22), 0),
                        accentAlpha(0x1A)));
                feedback(cellWrap);
                cellWrap.setSelected(isSelected);
                if (Build.VERSION.SDK_INT >= 30)
                    cellWrap.setStateDescription(isSelected ? "已选中" : null);
                StringBuilder cellCd = new StringBuilder()
                        .append(dayYear).append("年").append(dayMonth + 1)
                        .append("月").append(dayCal.get(Calendar.DAY_OF_MONTH))
                        .append("日 ").append(Store.weekdayName(
                                Store.dowMon1(dayCal)));
                if (isToday) cellCd.append("，今天");
                if (isSelected) cellCd.append("，已选中");
                if (m != null) {
                    if (m[0] > 0) cellCd.append("，已完成 ").append(m[0]);
                    if (m[1] > 0) cellCd.append("，待完成 ").append(m[1]);
                    if (m[2] > 0) cellCd.append("，还没做 ").append(m[2]);
                    if (m[3] > 0) cellCd.append("，已跳过 ").append(m[3]);
                }
                cellWrap.setContentDescription(cellCd.toString());
                cellWrap.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        selectedDay = dayStart;
                        displayedMonth.set(Calendar.YEAR, dayYear);
                        displayedMonth.set(Calendar.MONTH, dayMonth);
                        displayedMonth.set(Calendar.DAY_OF_MONTH, 1);
                        render();
                    }
                });
                row.addView(cellWrap, new LinearLayout.LayoutParams(0, dp(44), 1f));
            }
            calCard.addView(row);
        }

        LinearLayout legend = new LinearLayout(this);
        legend.setOrientation(LinearLayout.HORIZONTAL);
        legend.setGravity(Gravity.CENTER);
        legend.setPadding(0, dp(4), 0, 0);
        legend.addView(legendItem(GREEN, "已完成"));
        legend.addView(legendItem(TEAL_BRIGHT, "待完成"));
        legend.addView(legendItem(RED, "还没做"));
        legend.addView(legendItem(FAINT, "已跳过"));
        calCard.addView(legend);

        calCard.onSwipeLeft = new Runnable() {
            @Override public void run() {
                displayedMonth.add(Calendar.MONTH, 1);
                selectedDay = Store.startOfDay(displayedMonth.getTimeInMillis());
                monthAnimDir = 1;
                render();
            }
        };
        calCard.onSwipeRight = new Runnable() {
            @Override public void run() {
                displayedMonth.add(Calendar.MONTH, -1);
                selectedDay = Store.startOfDay(displayedMonth.getTimeInMillis());
                monthAnimDir = -1;
                render();
            }
        };
        if (monthAnimDir != 0) {
            pendingSlideView = calCard;
            pendingSlideDir = monthAnimDir;
        }
        content.addView(calCard);

        Calendar outlineStart = (Calendar) displayedMonth.clone();
        outlineStart.set(Calendar.DAY_OF_MONTH, 1);
        outlineStart.set(Calendar.HOUR_OF_DAY, 0);
        outlineStart.set(Calendar.MINUTE, 0);
        outlineStart.set(Calendar.SECOND, 0);
        outlineStart.set(Calendar.MILLISECOND, 0);
        Calendar outlineEnd = (Calendar) outlineStart.clone();
        outlineEnd.add(Calendar.MONTH, 1);
        addRangeOutline(root, thisMonth ? "本月" : displayedMonth.get(Calendar.YEAR) + "年" + (displayedMonth.get(Calendar.MONTH) + 1) + "月", outlineStart.getTimeInMillis(),
                outlineEnd.getTimeInMillis(), now);

        // selected day detail + add for this day
        LinearLayout dayHead = new LinearLayout(this);
        dayHead.setOrientation(LinearLayout.HORIZONTAL);
        dayHead.setGravity(Gravity.CENTER_VERTICAL);
        dayHead.setPadding(0, dp(14), 0, dp(12));
        TextView dayTitle = tv(Store.fmtDate(selectedDay) + " · "
                + Store.weekdayName(Store.dowMon1(Store.cal(selectedDay))),
                17.5f, INK, true);
        dayTitle.setPadding(dp(2), 0, 0, 0);
        dayHead.addView(dayTitle, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView addBtn = tv("＋ 添加规划", 13.5f, TEAL_DEEP, true);
        addBtn.setPadding(dp(12), dp(7), dp(12), dp(7));
        addBtn.setMinHeight(dp(48));
        addBtn.setGravity(Gravity.CENTER);
        addBtn.setBackground(ripple(rounded(SOFT2, dp(15), 0), accentAlpha(0x14)));
        feedback(addBtn);
        addBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showPlanEditor(null, selectedDay); }
        });
        dayHead.addView(addBtn);
        content.addView(dayHead);

        JSONObject dayDiary = Store.diaryForDay(root, selectedDay);
        JSONObject dayHealth = Store.healthForDay(root, selectedDay);
        if (dayDiary != null || dayHealth != null) {
            LinearLayout wbCard = cardLayout();
            if (dayDiary != null) {
                TextView dt = tv("复盘 · " + dayDiary.optString("mood"), 15, INK, true);
                dt.setPadding(0, 0, 0, 0);
                wbCard.addView(dt);
                if (!dayDiary.optString("text").isEmpty()) {
                    TextView ds = tv(dayDiary.optString("text"), 14, MUTED, false);
                    ds.setPadding(0, dp(4), 0, 0);
                    wbCard.addView(ds);
                }
            }
            if (dayHealth != null) {
                TextView ht = tv("健康 · 睡眠 " + fmtSleep(dayHealth) + " · 步数 "
                        + (dayHealth.optInt("steps") > 0 ? dayHealth.optInt("steps") : "—")
                        + " · 喝水 " + dayHealth.optInt("water") + " 杯", 13.5f, MUTED, false);
                ht.setPadding(0, dp(6), 0, 0);
                wbCard.addView(ht);
            }
            content.addView(wbCard);
        }
        boolean any = false;
        for (int i = history.length() - 1; i >= 0; i--) {
            JSONObject h = history.optJSONObject(i);
            if (h == null) continue;
            if (Store.startOfDay(h.optLong("due")) != selectedDay) continue;
            any = true;
            content.addView(historyRow(h, true));
        }
        long dayEnd = selectedDay + 24L * 3600 * 1000;
        for (final JSONObject plan : Store.sortedPlans(root)) {
            if (Store.isSkippedState(plan)) continue;
            for (final long occAt : Store.occurrencesIn(plan, selectedDay, dayEnd)) {
                any = true;
                boolean overdue = occAt < now;
                LinearLayout card = cardLayout();
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                FrameLayout iconWrap = new FrameLayout(this);
                iconWrap.setBackground(rounded(overdue ? RED_SOFT : SOFT, dp(20), 0));
                ImageView iv = icon(R.drawable.ic_clock, overdue ? RED : TEAL, 20);
                FrameLayout.LayoutParams ivLp = new FrameLayout.LayoutParams(dp(20), dp(20));
                ivLp.gravity = Gravity.CENTER;
                iconWrap.addView(iv, ivLp);
                row.addView(iconWrap, new LinearLayout.LayoutParams(dp(40), dp(40)));
                LinearLayout texts = new LinearLayout(this);
                texts.setOrientation(LinearLayout.VERTICAL);
                texts.setPadding(dp(14), 0, 0, 0);
                TextView t = tv(plan.optString("title"), 15.5f, INK, true);
                t.setPadding(0, 0, 0, 0);
                texts.addView(t);
                String s2Base = plan.optString("category", "其他") + " · "
                        + Store.fmtTime(occAt) + " · ";
                boolean s2Live = Math.abs(occAt - now) < 24L * 3600 * 1000;
                TextView s2 = tv(s2Base + (s2Live
                        ? relativeSecText(occAt, now, false)
                        : Store.repeatLabel(plan)
                        + (overdue ? " · 还没做" : " · 待完成")), 12.5f,
                        overdue ? RED_TEXT : MUTED, false);
                s2.setPadding(0, dp(2), 0, 0);
                s2.setMaxLines(1);
                s2.setEllipsize(android.text.TextUtils.TruncateAt.END);
                if (s2Live) bindLive(3, s2, null, occAt, s2Base, "");
                texts.addView(s2);
                row.addView(texts, new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                TextView stChip = chipView(overdue ? "还没做 ▾" : "待处理 ▾",
                        overdue ? RED_SOFT : SOFT, overdue ? RED_TEXT : TEAL_DEEP);
                stChip.setMinHeight(dp(48));
                stChip.setGravity(Gravity.CENTER);
                feedback(stChip);
                stChip.setContentDescription("修改状态 " + plan.optString("title"));
                stChip.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        if (occAt == plan.optLong("due")) {
                            showPlanStatusSheet(plan);
                        } else {
                            toast("还没到时间");
                        }
                    }
                });
                row.addView(stChip);
                card.addView(row);
                feedback(card);
                card.setContentDescription(plan.optString("title") + "，查看规划详情");
                card.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { showPlanActions(plan); }
                });
                content.addView(card);
            }
        }
        if (!any) {
            content.addView(emptyCard(R.drawable.ic_calendar,
                    "这一天没有规划", "添加规划"));
        }

        content.addView(sectionTitle("最近记录"));
        if (history.length() == 0) {
            content.addView(emptyCard(R.drawable.ic_check,
                    "还没有完成记录", ""));
        } else {
            int shown = 0;
            for (int i = history.length() - 1; i >= 0 && shown < 30; i--, shown++) {
                JSONObject h = history.optJSONObject(i);
                if (h == null) continue;
                content.addView(historyRow(h, false));
            }
        }
    }

    /** Fast year/month picker: paged year grid (12/page) + month grid. */
    private void showYearMonthPicker() {
        final Dialog dialog = bottomSheet();
        LinearLayout sheet = sheetLayout(dialog);
        sheet.addView(sheetTitle("选择年月"));
        sheet.addView(sheetRow(R.drawable.ic_calendar, "跳转到具体日期", INK,
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        dialog.dismiss();
                        showDateSheet("跳转日期", selectedDay, new DatePickCallback() {
                            @Override public void onDate(long dayStartMillis) {
                                selectedDay = dayStartMillis;
                                displayedMonth = Store.cal(dayStartMillis);
                                displayedMonth.set(Calendar.DAY_OF_MONTH, 1);
                                render();
                            }
                        });
                    }
                }));
        TextView sub = tv("选好年份，再点月份跳转", 12.5f, MUTED, false);
        sub.setPadding(dp(4), 0, dp(4), dp(6));
        sheet.addView(sub);

        final int[] year = {displayedMonth.get(Calendar.YEAR)};
        final List<TextView> monthChips = new ArrayList<>();
        final Runnable[] refreshRef = new Runnable[1];

        final YearPager pager = new YearPager(year[0], new YearPickCallback() {
            @Override public void onYear(int y) {
                year[0] = y;
                refreshRef[0].run();
            }
        });
        sheet.addView(pager.root);
        sheet.addView(pickerSectionLabel("月份"));
        for (int r = 0; r < 3; r++) {
            LinearLayout row = chipRow();
            for (int c = 0; c < 4; c++) {
                final int month = r * 4 + c;
                TextView chip = selectChip((month + 1) + "月", false);
                chip.setPadding(dp(4), dp(9), dp(4), dp(9));
                chip.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        int oldY = displayedMonth.get(Calendar.YEAR);
                        int oldM = displayedMonth.get(Calendar.MONTH);
                        displayedMonth.set(Calendar.YEAR, year[0]);
                        displayedMonth.set(Calendar.MONTH, month);
                        displayedMonth.set(Calendar.DAY_OF_MONTH, 1);
                        monthAnimDir = (year[0] * 12 + month) >= (oldY * 12 + oldM) ? 1 : -1;
                        dialog.dismiss();
                        render();
                    }
                });
                monthChips.add(chip);
                row.addView(chip, chipLp());
            }
            sheet.addView(row);
        }
        refreshRef[0] = new Runnable() {
            @Override public void run() {
                for (int i = 0; i < monthChips.size(); i++) {
                    styleSelectChip(monthChips.get(i),
                            year[0] == displayedMonth.get(Calendar.YEAR)
                                    && i == displayedMonth.get(Calendar.MONTH));
                }
            }
        };
        refreshRef[0].run();
        showSheet(dialog, sheet);
    }

    private View historyRow(final JSONObject h, boolean byDueDay) {
        boolean skipped = Store.ST_SKIPPED.equals(Store.historyStatus(h));
        LinearLayout card = cardLayout();
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout iconWrap = new FrameLayout(this);
        iconWrap.setBackground(rounded(skipped ? SOFT2 : GREEN_SOFT, dp(20), 0));
        ImageView iv = icon(skipped ? R.drawable.ic_close : R.drawable.ic_check,
                skipped ? FAINT : GREEN, 20);
        FrameLayout.LayoutParams ivLp = new FrameLayout.LayoutParams(dp(20), dp(20));
        ivLp.gravity = Gravity.CENTER;
        iconWrap.addView(iv, ivLp);
        row.addView(iconWrap, new LinearLayout.LayoutParams(dp(40), dp(40)));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPadding(dp(14), 0, 0, 0);
        TextView t = tv(h.optString("title"), 15.5f, skipped ? MUTED : INK, true);
        t.setPadding(0, 0, 0, 0);
        if (skipped) t.setPaintFlags(t.getPaintFlags()
                | android.graphics.Paint.STRIKE_THRU_TEXT_FLAG);
        texts.addView(t);
        String detail;
        if (skipped) {
            detail = h.optString("category", "其他") + " · 计划 "
                    + Store.fmtDateTime(h.optLong("due")) + " · 已跳过";
        } else if (byDueDay) {
            detail = h.optString("category", "其他") + " · 计划 "
                    + Store.fmtTime(h.optLong("due"))
                    + " · 完成于 " + Store.fmtDateTime(h.optLong("completedAt"));
        } else {
            detail = h.optString("category", "其他") + " · 完成于 "
                    + Store.fmtDateTime(h.optLong("completedAt"));
        }
        TextView s = tv(detail, 12.5f, MUTED, false);
        s.setPadding(0, dp(2), 0, 0);
        texts.addView(s);
        row.addView(texts, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView statusChip = chipView(skipped ? "已跳过 ▾" : "已完成 ▾",
                skipped ? SOFT2 : GREEN_SOFT, skipped ? MUTED : GREEN_TEXT);
        statusChip.setMinHeight(dp(48));
        statusChip.setGravity(Gravity.CENTER);
        feedback(statusChip);
        statusChip.setContentDescription("修改状态 " + h.optString("title"));
        statusChip.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showHistoryStatusSheet(h); }
        });
        row.addView(statusChip);
        card.addView(row);
        feedback(card);
        card.setContentDescription(h.optString("title") + "，查看详情");
        card.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                JSONObject plan = Store.findPlan(
                        Store.load(MainActivity.this), h.optString("planId"));
                if (plan != null) showPlanActions(plan);
                else showTextDetail(h.optString("title"),
                        h.optString("category", "其他") + " · 计划 "
                                + Store.fmtDateTime(h.optLong("due")));
            }
        });
        return card;
    }

    private View statCard(String value, String label) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER);
        card.setPadding(dp(6), dp(12), dp(6), dp(10));
        card.setBackground(cardBg(dp(20)));
        elevateCard(card);
        TextView v = tv(value, 22, TEAL_DEEP, true);
        v.setGravity(Gravity.CENTER);
        v.setSingleLine(true);
        v.setEllipsize(android.text.TextUtils.TruncateAt.END);
        v.setPadding(0, 0, 0, 0);
        card.addView(v);
        animateNumber(v, value);
        TextView l = tv(label, 12, MUTED, false);
        l.setGravity(Gravity.CENTER);
        l.setPadding(0, dp(3), 0, 0);
        card.addView(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMargins(dp(4), 0, dp(4), dp(12));
        card.setLayoutParams(lp);
        return card;
    }

    private View navArrow(String glyph, View.OnClickListener listener) {
        FrameLayout btn = new FrameLayout(this);
        btn.setBackground(ripple(rounded(0, dp(24), 0), accentAlpha(0x1A)));
        btn.setContentDescription(glyph.contains("›") || glyph.contains("\u203a")
                ? "下一页" : "上一页");
        TextView t = tv(glyph, 24, MUTED, false);
        t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 24);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, 0, 0, dp(2));
        btn.addView(t, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        btn.setLayoutParams(new LinearLayout.LayoutParams(dp(48), dp(48)));
        feedback(btn);
        btn.setOnClickListener(listener);
        return btn;
    }

    private View legendItem(int color, String label) {
        LinearLayout item = new LinearLayout(this);
        item.setOrientation(LinearLayout.HORIZONTAL);
        item.setGravity(Gravity.CENTER_VERTICAL);
        item.setPadding(dp(8), 0, dp(8), 0);
        View dot = new View(this);
        GradientDrawable dd = new GradientDrawable();
        dd.setShape(GradientDrawable.OVAL);
        dd.setColor(color);
        dot.setBackground(dd);
        item.addView(dot, new LinearLayout.LayoutParams(dp(7), dp(7)));
        TextView t = tv(label, 12, MUTED, false);
        t.setPadding(dp(5), 0, 0, 0);
        item.addView(t);
        return item;
    }

    // ---------- 设置 ----------

    // ---------- 设置 ----------

    private interface ChoiceCallback {
        void onChoice(int index);
    }

    private void saveSetting(String key, Object value) {
        JSONObject root = Store.load(this);
        try {
            JSONObject settings = Store.settings(root);
            settings.put(key, value);
            root.put("settings", settings);
        } catch (Exception ignored) {
        }
        Store.save(this, root);
        Scheduler.ensureChannel(this);
    }

    /** Hidden developer-mode unlock: tap the version number 7 times
     *  (like Android developer options). State persists in settings. */
    private void onVersionTap() {
        JSONObject settings = Store.settings(Store.load(this));
        if (Store.devUnlocked(settings)) {
            toast("开发者模式已开启");
            return;
        }
        long now = System.currentTimeMillis();
        if (now - devTapLastAt > 2000) devTapCount = 0;
        devTapLastAt = now;
        devTapCount++;
        int remaining = 7 - devTapCount;
        if (remaining <= 0) {
            devTapCount = 0;
            saveSetting("devUnlocked", true);
            toast("开发者模式已开启");
            render();
        } else if (remaining <= 4) {
            toast("再点 " + remaining + " 次开启开发者模式");
        }
    }

    private void renderSettings(final JSONObject root) {
        final JSONObject settings = Store.settings(root);
        subPageHead("设置", Store.devUnlocked(settings) ? "开发者模式已开启" : "");

        if (Store.devUnlocked(settings)) {
            LinearLayout devCard = new LinearLayout(this);
            devCard.setOrientation(LinearLayout.VERTICAL);
            devCard.setPadding(dp(18), dp(16), dp(18), dp(16));
            devCard.setBackground(gradient(ACCENT_FILL, ACCENT_FILL, dp(24)));
            devCard.setElevation(0);
            TextView devTitle = tv("开发者参数中心", 19, ON_ACCENT, true);
            devTitle.setPadding(0, 0, 0, 0);
            devCard.addView(devTitle);
            TextView devSub = tv("全部参数可自定义：提醒间隔、番茄、健康目标、字体/动画、按钮文案等，改完即时生效",
                    13, ON_ACCENT, false);
            devSub.setPadding(0, dp(4), 0, dp(12));
            devSub.setLineSpacing(dp(3), 1f);
            devCard.addView(devSub);
            LinearLayout devBtns = new LinearLayout(this);
            devBtns.setOrientation(LinearLayout.HORIZONTAL);
            TextView b1 = tv("打开参数中心 ›", 14.5f, TEAL_DEEP, true);
            b1.setGravity(Gravity.CENTER);
            b1.setPadding(0, dp(11), 0, dp(11)); b1.setMinHeight(dp(48)); b1.setGravity(Gravity.CENTER);
            b1.setBackground(ripple(rounded(Color.WHITE, dp(20), 0), accentAlpha(0x22)));
            feedback(b1);
            b1.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { switchTab(17); }
            });
            devBtns.addView(b1, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            View devGap = new View(this);
            devBtns.addView(devGap, new LinearLayout.LayoutParams(dp(10), 1));
            TextView b2 = tv("开发者工具 ›", 14.5f, ON_ACCENT, true);
            b2.setGravity(Gravity.CENTER);
            b2.setPadding(0, dp(11), 0, dp(11)); b2.setMinHeight(dp(48)); b2.setGravity(Gravity.CENTER);
            b2.setBackground(ripple(rounded(0x33FFFFFF, dp(20), 0), 0x33FFFFFF));
            feedback(b2);
            b2.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { switchTab(18); }
            });
            devBtns.addView(b2, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            devCard.addView(devBtns);
            LinearLayout.LayoutParams devLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            devLp.setMargins(0, dp(10), 0, dp(4));
            devCard.setLayoutParams(devLp);
            content.addView(devCard);
        }

        // ---- 个人 ----
        content.addView(sectionTitle("个人"));
        LinearLayout personal = groupCard();
        personal.addView(labelRow(settings, "称呼", "displayName", "jin"));
        content.addView(personal);

        // ---- 提醒 ----
        content.addView(sectionTitle("提醒"));
        LinearLayout remind = groupCard();
        remind.addView(toggleRow(R.drawable.ic_volume, 0xFF1D6FD1, "提醒声音",
                "到点时播放通知声音", Store.soundOn(settings),
                new ChoiceCallback() {
                    @Override public void onChoice(int v) {
                        saveSetting("sound", v == 1);
                        render();
                    }
                }));
        remind.addView(rowDivider());
        remind.addView(toggleRow(R.drawable.ic_vibrate, 0xFF7C4DBE, "震动",
                "到点时震动提醒", Store.vibrateOn(settings),
                new ChoiceCallback() {
                    @Override public void onChoice(int v) {
                        saveSetting("vibrate", v == 1);
                        render();
                    }
                }));
        remind.addView(rowDivider());
        remind.addView(toggleRow(R.drawable.ic_bell, TEAL, "全屏弹窗提醒",
                "锁屏时弹窗，需手动关闭；关掉则只发通知", Store.popupOn(settings),
                new ChoiceCallback() {
                    @Override public void onChoice(int v) {
                        saveSetting("popup", v == 1);
                        render();
                    }
                }));
        remind.addView(rowDivider());
        final int[] snoozeOpts = {5, 10, 15, 30, 60};
        remind.addView(valueRow(R.drawable.ic_snooze, 0xFFD97A16, "新建任务默认晚点间隔",
                Store.snoozeMinutes(settings) + " 分钟",
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        String[] labels = {"5分", "10分", "15分", "30分", "60分"};
                        int sel = 3;
                        for (int i = 0; i < snoozeOpts.length; i++) {
                            if (snoozeOpts[i] == Store.snoozeMinutes(settings)) sel = i;
                        }
                        showChoiceSheet("新建任务默认晚点间隔", labels, sel, new ChoiceCallback() {
                            @Override public void onChoice(int index) {
                                saveSetting("snoozeMinutes", snoozeOpts[index]);
                                render();
                            }
                        });
                    }
                }));
        remind.addView(rowDivider());
        final int[] advanceOpts = {0, 5, 10, 30, 60};
        int curAdvance = Store.defaultAdvance(settings);
        remind.addView(valueRow(R.drawable.ic_clock, 0xFF12A594, "新建规划默认提前提醒",
                curAdvance == 0 ? "不提前" : "提前 " + curAdvance + " 分钟",
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        String[] labels = {"不提前", "提前 5 分钟", "提前 10 分钟",
                                "提前 30 分钟", "提前 1 小时"};
                        int sel = 0;
                        for (int i = 0; i < advanceOpts.length; i++) {
                            if (advanceOpts[i] == Store.defaultAdvance(settings)) sel = i;
                        }
                        showChoiceSheet("默认提前提醒", labels, sel, new ChoiceCallback() {
                            @Override public void onChoice(int index) {
                                saveSetting("defaultAdvance", advanceOpts[index]);
                                render();
                            }
                        });
                    }
                }));
        remind.addView(rowDivider());
        remind.addView(valueRow(R.drawable.ic_bell, TEAL, "测试提醒 · 10 秒后",
                "锁屏等待，验证弹窗", new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        Scheduler.scheduleTest(MainActivity.this, 10);
                        toast("10 秒后提醒");
                    }
                }));
        remind.addView(rowDivider());
        remind.addView(valueRow(R.drawable.ic_timer, 0xFF12A594, "测试提醒 · 1 分钟后",
                "留时间锁屏/切后台", new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        Scheduler.scheduleTest(MainActivity.this, 60);
                        toast("1 分钟后提醒");
                    }
                }));
        content.addView(remind);

        // ---- 外观 ----
        content.addView(sectionTitle("外观"));
        LinearLayout appearance = groupCard();
        String theme = Store.themeMode(settings);
        String themeLabel = "dark".equals(theme) ? "深色"
                : "light".equals(theme) ? "浅色" : "跟随系统";
        appearance.addView(valueRow(R.drawable.ic_moon, 0xFF3B4A6B, "主题",
                themeLabel, new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        String[] labels = {"浅色", "跟随系统", "深色"};
                        String[] values = {"light", "system", "dark"};
                        int sel = 0;
                        for (int i = 0; i < values.length; i++) {
                            if (values[i].equals(Store.themeMode(settings))) sel = i;
                        }
                        showChoiceSheet("主题", labels, sel, new ChoiceCallback() {
                            @Override public void onChoice(int index) {
                                saveSetting("theme", values[index]);
                                recreate();
                            }
                        });
                    }
                }));
        appearance.addView(rowDivider());
        appearance.addView(valueRow(R.drawable.ic_palette, 0xFFD14D6B, "主题色",
                Store.ACCENT_NAMES[Store.accentIndex(settings)],
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        showAccentSheet(settings);
                    }
                }));
        appearance.addView(rowDivider());
        appearance.addView(valueRow(R.drawable.ic_calendar, TEAL, "每周第一天",
                Store.weekStart(settings) == 7 ? "周日" : "周一",
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        String[] labels = {"周一", "周日"};
                        int sel = Store.weekStart(settings) == 7 ? 1 : 0;
                        showChoiceSheet("每周第一天", labels, sel, new ChoiceCallback() {
                            @Override public void onChoice(int index) {
                                saveSetting("weekStart", index == 1 ? 7 : 1);
                                render();
                            }
                        });
                    }
                }));
        appearance.addView(rowDivider());
        appearance.addView(paramRow(settings, "字体大小", "fontScale", 100, 80, 120, 5, "%", 1));
        appearance.addView(rowDivider());
        appearance.addView(paramRow(settings, "界面密度（间距）", "density", 100, 85, 115, 5, "%", 1));
        appearance.addView(rowDivider());
        appearance.addView(paramRow(settings, "卡片圆角", "cornerRadius", 100, 50, 150, 10, "%", 1));
        appearance.addView(rowDivider());
        appearance.addView(paramRow(settings, "动画速度", "animSpeed", 100, 50, 200, 10, "%", 1));
        content.addView(appearance);

        // ---- 权限 ----
        boolean notifOk = Build.VERSION.SDK_INT < 33
                || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED;
        boolean exactOk = Scheduler.canExact(this);
        boolean fullScreenOk = true;
        if (Build.VERSION.SDK_INT >= 34) {
            NotificationManager nm = (NotificationManager)
                    getSystemService(NOTIFICATION_SERVICE);
            fullScreenOk = nm != null && nm.canUseFullScreenIntent();
        }
        content.addView(sectionTitle("权限状态"));
        LinearLayout perm = groupCard();
        perm.addView(permRow(R.drawable.ic_bell, 0xFFD9534A, "通知权限",
                notifOk ? "已允许，提醒能正常弹出" : "未允许，提醒可能弹不出来", notifOk,
                new View.OnClickListener() {
                    @Override public void onClick(View v) { openNotificationSettings(); }
                }));
        perm.addView(rowDivider());
        perm.addView(permRow(R.drawable.ic_clock, 0xFF1D6FD1, "精确闹钟",
                exactOk ? "已允许，到点准时提醒" : "未允许，提醒可能延迟几分钟", exactOk,
                new View.OnClickListener() {
                    @Override public void onClick(View v) { openExactAlarmSettings(); }
                }));
        perm.addView(rowDivider());
        perm.addView(permRow(R.drawable.ic_sun, 0xFFD97A16, "全屏弹窗",
                fullScreenOk ? "已允许，锁屏时能弹窗" : "未允许，锁屏时只显示通知",
                fullScreenOk, new View.OnClickListener() {
                    @Override public void onClick(View v) { openFullScreenSettings(); }
                }));
        perm.addView(rowDivider());
        boolean batteryOk = true;
        try {
            android.os.PowerManager pm = (android.os.PowerManager)
                    getSystemService(POWER_SERVICE);
            batteryOk = pm == null || pm.isIgnoringBatteryOptimizations(getPackageName());
        } catch (Exception ignored) {
        }
        perm.addView(permRow(R.drawable.ic_activity, 0xFF12A594, "电池优化",
                batteryOk ? "已放行，后台提醒更可靠" : "未放行，系统可能延迟提醒（可点此设置）",
                batteryOk, new View.OnClickListener() {
                    @Override public void onClick(View v) { openAppSettings(); }
                }));
        perm.addView(rowDivider());
        perm.addView(permRow(R.drawable.ic_settings, 0xFF6E8380, "应用设置",
                "自启动 / 后台弹出 / 电池策略", null,
                new View.OnClickListener() {
                    @Override public void onClick(View v) { openAppSettings(); }
                }));
        content.addView(perm);
        boolean healthOk = notifOk && exactOk && fullScreenOk;
        TextView verdict = tv(healthOk
                ? "✓ 提醒健康检查通过：通知、精确闹钟、全屏弹窗都已允许。再用上面的测试提醒锁屏验一次就稳了。"
                : "⚠ 提醒健康检查未通过：上面有未允许项，点对应行去开启，再用测试提醒验证。",
                13, healthOk ? GREEN_TEXT : RED_TEXT, true);
        verdict.setBackground(rounded(healthOk ? GREEN_SOFT : RED_SOFT, dp(14), 0));
        verdict.setPadding(dp(14), dp(11), dp(14), dp(11));
        verdict.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams verdictLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        verdictLp.setMargins(0, dp(10), 0, dp(4));
        verdict.setLayoutParams(verdictLp);
        content.addView(verdict);
        TextView permHint = tv("提醒由系统闹钟触发，关掉 App 也能响，不必常驻后台。"
                + "若测出只来通知不弹窗，再到应用设置里开自启动、后台弹出和锁屏通知。",
                12.5f, MUTED, false);
        permHint.setPadding(dp(6), dp(2), dp(6), 0);
        permHint.setLineSpacing(dp(3), 1f);
        content.addView(permHint);

        // ---- 数据 ----
        content.addView(sectionTitle("数据"));
        LinearLayout data = groupCard();
        long lastBackup = settings.optLong("lastBackupAt", 0);
        LinearLayout localRow = setRowBase(R.drawable.ic_shield, 0xFF1FA97A, "本地数据占用",
                fmtBytes(localDataBytes(root)) + " · 共 " + totalRecordCount(root)
                        + " 条记录 · 纯文本很小，不占空间"
                        + (lastBackup > 0 ? " · 上次备份 " + Store.fmtDateTime(lastBackup)
                        : " · 还没备份过"));
        ImageView localChev = icon(R.drawable.ic_chevron, FAINT, 17);
        LinearLayout.LayoutParams localChevLp =
                new LinearLayout.LayoutParams(dp(17), dp(17));
        localChevLp.setMargins(dp(5), 0, 0, 0);
        localRow.addView(localChev, localChevLp);
        localRow.setBackground(ripple(null, accentAlpha(0x0E)));
        feedback(localRow);
        localRow.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showDataUsageSheet(root); }
        });
        data.addView(localRow);
        data.addView(rowDivider());
        data.addView(valueRow(R.drawable.ic_backup, TEAL, "导出备份",
                "JSON 文件", new View.OnClickListener() {
                    @Override public void onClick(View v) { exportBackup(); }
                }));
        data.addView(rowDivider());
        data.addView(valueRow(R.drawable.ic_backup, 0xFF1D6FD1, "导入恢复",
                "覆盖当前数据", new View.OnClickListener() {
                    @Override public void onClick(View v) { importBackup(); }
                }));
        if (Store.hasPreImportSnapshot(this)) {
            data.addView(rowDivider());
            data.addView(valueRow(R.drawable.ic_backup, 0xFF12A594,
                    "恢复导入前数据", "上次导入前的快照",
                    new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            showConfirmSheet("恢复导入前数据？",
                                    "会用上次导入前的快照覆盖当前数据。",
                                    "恢复", new Runnable() {
                                        @Override public void run() {
                                            if (Store.restorePreImportSnapshot(
                                                    MainActivity.this) != null) {
                                                Scheduler.rescheduleAll(
                                                        MainActivity.this);
                                                toast("已恢复");
                                                recreate();
                                            } else {
                                                toast("快照已损坏，无法恢复");
                                            }
                                        }
                                    });
                        }
                    }));
        }
        data.addView(rowDivider());
        data.addView(valueRow(R.drawable.ic_trash, RED, "清除历史记录",
                Store.history(root).length() + " 条", new View.OnClickListener() {
                    @Override public void onClick(View v) { confirmClearHistory(root); }
                }));
        content.addView(data);
        int backupDays = Store.paramInt(settings, "backupRemindDays", 30, 0, 365);
        boolean backupDue = backupDays > 0 && (lastBackup == 0
                || System.currentTimeMillis() - lastBackup > backupDays * 24L * 3600 * 1000);
        if (backupDue) {
            TextView due = tv("⏰ " + (lastBackup == 0 ? "还没备份过" : "距上次备份已超过 " + backupDays + " 天")
                    + "，建议导出一份备份。", 13, AMBER_TEXT, true);
            due.setBackground(rounded(AMBER_SOFT, dp(14), 0));
            due.setPadding(dp(14), dp(11), dp(14), dp(11));
            LinearLayout.LayoutParams dueLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            dueLp.setMargins(0, dp(10), 0, 0);
            due.setLayoutParams(dueLp);
            content.addView(due);
        }
        TextView dataHint = tv("导出 JSON 文件存到文件/网盘，换手机导入即可恢复。导入会覆盖当前数据。",
                12.5f, MUTED, false);
        dataHint.setPadding(dp(6), dp(2), dp(6), 0);
        dataHint.setLineSpacing(dp(3), 1f);
        content.addView(dataHint);



        // ---- 数据同步 (GitHub private repo, off by default) ----
        content.addView(sectionTitle("数据同步"));
        final JSONObject syncCfg = Store.loadSyncConfig(this);
        LinearLayout syncCard = groupCard();
        syncCard.addView(toggleRow(R.drawable.ic_backup, TEAL, "GitHub 私有仓库同步",
                "默认关闭。开启后仅连接 api.github.com，把数据同步到你自己的私有仓库 data.json",
                syncCfg.optBoolean("enabled", false), new ChoiceCallback() {
                    @Override public void onChoice(int v) {
                        JSONObject c = Store.loadSyncConfig(MainActivity.this);
                        try { c.put("enabled", v == 1); } catch (Exception ignored) {}
                        Store.saveSyncConfig(MainActivity.this, c);
                        render();
                    }
                }));
        syncCard.addView(rowDivider());
        syncCard.addView(valueRow(R.drawable.ic_edit, 0xFF1D6FD1, "GitHub 用户名",
                syncCfg.optString("username", "").isEmpty() ? "未填写"
                        : syncCfg.optString("username"),
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        showSyncFieldSheet("GitHub 用户名", "username",
                                syncCfg.optString("username", ""), false,
                                "如 Jinxin-heart");
                    }
                }));
        syncCard.addView(rowDivider());
        syncCard.addView(valueRow(R.drawable.ic_list, 0xFF7C4DBE, "私有仓库名",
                syncCfg.optString("repo", "qingyou-data"),
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        showSyncFieldSheet("私有仓库名", "repo",
                                syncCfg.optString("repo", "qingyou-data"), false,
                                "先在 GitHub 建一个私有仓库，如 qingyou-data");
                    }
                }));
        syncCard.addView(rowDivider());
        syncCard.addView(valueRow(R.drawable.ic_calendar, 0xFF12A594, "分支",
                syncCfg.optString("branch", "main"),
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        showSyncFieldSheet("分支", "branch",
                                syncCfg.optString("branch", "main"), false, "一般是 main");
                    }
                }));
        syncCard.addView(rowDivider());
        syncCard.addView(valueRow(R.drawable.ic_shield, 0xFFD97A16, "Personal Access Token",
                syncCfg.optString("token", "").isEmpty() ? "未填写"
                        : "•••••••• 已保存（不进备份）",
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        showSyncFieldSheet("Personal Access Token", "token", "", true,
                                "只存手机私有存储，不进备份导出、不打日志。建议用 fine-grained token，仅授权该私有仓库 Contents 读写");
                    }
                }));
        if (!syncCfg.optString("token", "").isEmpty()) {
            syncCard.addView(rowDivider());
            syncCard.addView(valueRow(R.drawable.ic_trash, RED, "清除 Token",
                    "同时关闭同步", new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            showConfirmSheet("清除 Token？",
                                    "清除后同步会关闭，本地和仓库里的数据不受影响。",
                                    "清除", new Runnable() {
                                        @Override public void run() {
                                            JSONObject c = Store.loadSyncConfig(
                                                    MainActivity.this);
                                            c.remove("token");
                                            try { c.put("enabled", false); }
                                            catch (Exception ignored) {}
                                            c.remove("syncFailCount");
                                            c.remove("syncLastFailAt");
                                            Store.saveSyncConfig(MainActivity.this, c);
                                            toast("已清除 Token");
                                            render();
                                        }
                                    });
                        }
                    }));
        }
        syncCard.addView(rowDivider());
        syncCard.addView(toggleRow(R.drawable.ic_clock, 0xFF1D6FD1, "打开 App 自动拉取",
                "启动时检查远程，有新数据就拉下来",
                syncCfg.optBoolean("autoPull", true), new ChoiceCallback() {
                    @Override public void onChoice(int v) {
                        JSONObject c = Store.loadSyncConfig(MainActivity.this);
                        try { c.put("autoPull", v == 1); } catch (Exception ignored) {}
                        Store.saveSyncConfig(MainActivity.this, c);
                        render();
                    }
                }));
        syncCard.addView(rowDivider());
        syncCard.addView(toggleRow(R.drawable.ic_backup, 0xFF12A594, "数据变更后自动推送",
                "改完数据几秒后自动同步到仓库",
                syncCfg.optBoolean("autoPush", true), new ChoiceCallback() {
                    @Override public void onChoice(int v) {
                        JSONObject c = Store.loadSyncConfig(MainActivity.this);
                        try { c.put("autoPush", v == 1); } catch (Exception ignored) {}
                        Store.saveSyncConfig(MainActivity.this, c);
                        render();
                    }
                }));
        syncCard.addView(rowDivider());
        syncCard.addView(valueRow(R.drawable.ic_backup, TEAL,
                syncing ? "同步中…" : "立即同步",
                GitHubSync.isConfigured(syncCfg) ? "手动同步一次" : "先填用户名、仓库和 Token 并开启",
                new View.OnClickListener() {
                    @Override public void onClick(View v) { syncNow(true); }
                }));
        content.addView(syncCard);
        long lastSync = syncCfg.optLong("lastSyncAt", 0);
        String syncStatus = syncCfg.optString("status", "");
        String syncExtra = "";
        if (syncCfg.optBoolean("conflictPending", false)) {
            syncExtra = "\n有未处理的同步冲突，自动同步已暂停，点「立即同步」处理。";
        } else if (syncCfg.optInt("syncFailCount", 0) > 0) {
            syncExtra = "\n同步失败 " + syncCfg.optInt("syncFailCount", 0)
                    + " 次，自动同步会间隔重试；点「立即同步」可马上再试。";
        }
        TextView syncInfo = tv((lastSync > 0
                        ? "上次同步：" + Store.fmtDateTime(lastSync) : "还没同步过")
                + (syncStatus.isEmpty() ? "" : "\n" + syncStatus)
                + syncExtra
                + "\n同步文件是明文 JSON，没有加密，仓库里能直接看到全部记录，请确保仓库是私有的。"
                + "\n网络权限仅用于此同步（api.github.com）；关闭同步后 App 不联网。"
                + "两边都改过时会保留远程副本为冲突文件并让你选择，不会静默覆盖。",
                12.5f, MUTED, false);
        syncInfo.setPadding(dp(6), dp(8), dp(6), 0);
        syncInfo.setLineSpacing(dp(3), 1f);
        content.addView(syncInfo);

        // ---- 关于 ----
        content.addView(sectionTitle("关于"));
        LinearLayout about = groupCard();
        about.addView(valueRow(R.drawable.ic_leaf, TEAL, "青悠记",
                "版本 6.3", new View.OnClickListener() {
                    @Override public void onClick(View v) { onVersionTap(); }
                }));
        about.addView(rowDivider());
        about.addView(valueRow(R.drawable.ic_info, 0xFF6E8380, "使用说明",
                "", new View.OnClickListener() {
                    @Override public void onClick(View v) { showHelpSheet(); }
                }));
        about.addView(rowDivider());
        about.addView(valueRow(R.drawable.ic_list, TEAL, "更新记录",
                "v6.3", new View.OnClickListener() {
                    @Override public void onClick(View v) { showChangelogSheet(); }
                }));
        about.addView(rowDivider());
        about.addView(valueRow(R.drawable.ic_shield, 0xFF1FA97A, "隐私",
                "本地存储 · 同步默认关闭", null));
        content.addView(about);

        TextView version = tv("青悠记 v6.3 · 本地规划提醒", 12, FAINT, false);
        version.setGravity(Gravity.CENTER);
        version.setPadding(0, dp(18), 0, dp(12));
        version.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { onVersionTap(); }
        });
        content.addView(version);
    }



    // ---------- GitHub private-repo sync (off by default) ----------
    private void showSyncFieldSheet(final String title, final String key,
                                    String current, final boolean secret,
                                    String hint) {
        final Dialog dialog = bottomSheet();
        LinearLayout sheet = sheetLayout(dialog);
        sheet.addView(sheetTitle(title));
        TextView sub = tv(hint, 13, MUTED, false);
        sub.setPadding(dp(4), 0, dp(4), dp(10));
        sub.setLineSpacing(dp(3), 1f);
        sheet.addView(sub);
        final EditText input = modernInput(secret ? "粘贴 Token" : title, current, 16, false);
        input.setSingleLine(true);
        if (secret) {
            input.setInputType(InputType.TYPE_CLASS_TEXT
                    | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        }
        
        sheet.addView(input);
        sheet.addView(btnRow(
                pillButton(0, "取消", false, new View.OnClickListener() {
                    @Override public void onClick(View v) { dialog.dismiss(); }
                }),
                pillButton(R.drawable.ic_check, "保存", true, new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        String value = input.getText().toString().trim();
                        if (("username".equals(key) || "repo".equals(key))
                                && !value.isEmpty() && !GitHubSync.validName(value)) {
                            toast("只能包含字母、数字、点、横线、下划线");
                            return;
                        }
                        JSONObject c = Store.loadSyncConfig(MainActivity.this);
                        try {
                            if (secret && value.isEmpty()) {
                                // keep existing token when left blank
                            } else {
                                c.put(key, value);
                            }
                            // changing target invalidates sync base
                            if ("username".equals(key) || "repo".equals(key)
                                    || "branch".equals(key)) {
                                c.remove("baseLocalHash");
                                c.remove("baseRemoteHash");
                                c.remove("remoteSha");
                                c.remove("conflictPending");
                                c.remove("conflictAt");
                            }
                            c.remove("syncFailCount");
                            c.remove("syncLastFailAt");
                        } catch (Exception ignored) {}
                        Store.saveSyncConfig(MainActivity.this, c);
                        dialog.dismiss();
                        toast(title + "已保存");
                        render();
                    }
                })));
        showSheet(dialog, sheet);
    }

    private void setSyncStatus(String status, boolean success) {
        recordSyncOutcome(status, success, false, false);
    }

    /** Persist sync outcome: success clears failure/conflict state;
     *  failure records time + count for exponential backoff; an unresolved
     *  conflict blocks automatic sync until the user picks a side. */
    private void recordSyncOutcome(String status, boolean success,
                                   boolean failed, boolean conflict) {
        JSONObject c = Store.loadSyncConfig(this);
        try {
            c.put("status", status);
            if (success) {
                c.put("lastSyncAt", System.currentTimeMillis());
                c.remove("syncFailCount");
                c.remove("syncLastFailAt");
                c.remove("conflictPending");
                c.remove("conflictAt");
            } else if (conflict) {
                c.put("conflictPending", true);
                c.put("conflictAt", System.currentTimeMillis());
            } else if (failed) {
                c.put("syncFailCount", c.optInt("syncFailCount", 0) + 1);
                c.put("syncLastFailAt", System.currentTimeMillis());
            }
        } catch (Exception ignored) {}
        Store.saveSyncConfig(this, c);
    }

    /** Manual or automatic sync. Conflict => keep remote copy as a
     *  conflict file in the repo and ask the user; never silent overwrite. */
    private void syncNow(final boolean manual) {
        if (syncing) {
            if (manual) toast("正在同步中…");
            return;
        }
        final JSONObject cfg = Store.loadSyncConfig(this);
        if (!GitHubSync.isConfigured(cfg)) {
            if (manual) toast("先开启同步并填好用户名、私有仓库和 Token");
            return;
        }
        if (!manual && Store.syncAutoBlocked(cfg, System.currentTimeMillis())) {
            return; // backoff / breaker / unresolved conflict: no auto sync
        }
        syncing = true;
        if (manual) toast("同步中…");
        new Thread(new Runnable() {
            @Override public void run() {
                String result;
                boolean ok = false;
                boolean failed = false;
                String conflictRemote = null;
                String conflictSha = null;
                try {
                    JSONObject local = Store.load(MainActivity.this);
                    String localHash = Store.dataHash(local);
                    GitHubSync.Remote remote = GitHubSync.fetch(cfg);
                    String remoteHash = "";
                    JSONObject remoteParsed = null;
                    if (remote.exists) {
                        remoteParsed = new JSONObject(remote.content);
                        remoteHash = Store.dataHash(remoteParsed);
                    }
                    int decision = Store.decideSync(localHash, remoteHash,
                            cfg.optString("baseLocalHash", ""),
                            cfg.optString("baseRemoteHash", ""),
                            remote.exists, Store.isDataEmpty(local));
                    if (decision == Store.SYNC_UP_TO_DATE) {
                        saveSyncBase(localHash, remoteHash, remote.sha);
                        result = "已是最新，无需同步";
                        ok = true;
                    } else if (decision == Store.SYNC_UPLOAD) {
                        JSONObject copy = new JSONObject(local.toString());
                        copy.remove("reminderQueue");
                        String sha = GitHubSync.put(cfg, GitHubSync.DATA_PATH,
                                copy.toString(2), remote.exists ? remote.sha : "",
                                "qingyouji sync " + Store.fmtDateTime(
                                        System.currentTimeMillis()));
                        saveSyncBase(localHash, localHash, sha);
                        result = "已推送到 GitHub 私有仓库";
                        ok = true;
                    } else if (decision == Store.SYNC_DOWNLOAD) {
                        final JSONObject clean = sanitizeBackup(remoteParsed);
                        Store.save(MainActivity.this, clean);
                        saveSyncBase(Store.dataHash(clean), remoteHash, remote.sha);
                        result = "已从 GitHub 拉取最新数据";
                        ok = true;
                        mainHandler.post(new Runnable() {
                            @Override public void run() {
                                Scheduler.rescheduleAll(MainActivity.this);
                                render();
                            }
                        });
                    } else {
                        // conflict: preserve remote copy, ask user
                        String stamp = new java.text.SimpleDateFormat(
                                "yyyyMMdd-HHmmss", java.util.Locale.CHINA)
                                .format(new java.util.Date());
                        GitHubSync.put(cfg, "data-conflict-" + stamp + ".json",
                                remote.content, "",
                                "qingyouji conflict copy " + stamp);
                        conflictRemote = remote.content;
                        conflictSha = remote.sha;
                        result = "本地和远程都改过：远程副本已保存为冲突文件 "
                                + "data-conflict-" + stamp + ".json，请选择保留哪边";
                    }
                } catch (Exception e) {
                    failed = true;
                    result = "同步失败：" + (e.getMessage() == null
                            ? "网络异常" : e.getMessage());
                }
                final String finalResult = result;
                final boolean finalOk = ok;
                final boolean finalFailed = failed;
                final String fConflictRemote = conflictRemote;
                final String fConflictSha = conflictSha;
                mainHandler.post(new Runnable() {
                    @Override public void run() {
                        syncing = false;
                        recordSyncOutcome(finalResult, finalOk, finalFailed,
                                fConflictRemote != null);
                        if (manual || fConflictRemote != null) toast(finalResult);
                        if (fConflictRemote != null) {
                            showSyncConflictSheet(fConflictRemote, fConflictSha);
                        }
                        render();
                    }
                });
            }
        }).start();
    }

    private void saveSyncBase(String baseLocal, String baseRemote, String sha) {
        JSONObject c = Store.loadSyncConfig(this);
        try {
            c.put("baseLocalHash", baseLocal);
            c.put("baseRemoteHash", baseRemote);
            if (sha != null && !sha.isEmpty()) c.put("remoteSha", sha);
        } catch (Exception ignored) {}
        Store.saveSyncConfig(this, c);
    }

    private void showSyncConflictSheet(final String remoteContent,
                                       final String remoteSha) {
        final Dialog dialog = bottomSheet();
        LinearLayout sheet = sheetLayout(dialog);
        sheet.addView(sheetTitle("同步冲突：保留哪边？"));
        TextView sub = tv("本地和 GitHub 远程都改过。远程副本已另存为冲突文件，"
                + "选哪边都不会丢另一边的数据。", 14, MUTED, false);
        sub.setPadding(dp(4), 0, dp(4), dp(14));
        sub.setLineSpacing(dp(3), 1f);
        sheet.addView(sub);
        sheet.addView(btnRow(
                pillButton(0, "用远程覆盖本地", false, new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        dialog.dismiss();
                        try {
                            JSONObject parsed = new JSONObject(remoteContent);
                            JSONObject clean = sanitizeBackup(parsed);
                            Store.save(MainActivity.this, clean);
                            saveSyncBase(Store.dataHash(clean),
                                    Store.dataHash(parsed), remoteSha);
                            setSyncStatus("冲突已处理：使用远程数据", true);
                            Scheduler.rescheduleAll(MainActivity.this);
                            toast("已使用远程数据");
                        } catch (Exception e) {
                            toast("远程数据解析失败：" + e.getMessage());
                        }
                        render();
                    }
                }),
                pillButton(0, "用本地覆盖远程", true, new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        dialog.dismiss();
                        forceUpload(remoteSha);
                    }
                })));
        sheet.addView(btnRow(pillButton(0, "稍后再说", false,
                new View.OnClickListener() {
                    @Override public void onClick(View v) { dialog.dismiss(); }
                })));
        showSheet(dialog, sheet);
    }

    private void forceUpload(final String remoteSha) {
        if (syncing) return;
        final JSONObject cfg = Store.loadSyncConfig(this);
        if (!GitHubSync.isConfigured(cfg)) return;
        syncing = true;
        new Thread(new Runnable() {
            @Override public void run() {
                String result;
                boolean ok = false;
                try {
                    JSONObject local = Store.load(MainActivity.this);
                    String localHash = Store.dataHash(local);
                    JSONObject copy = new JSONObject(local.toString());
                    copy.remove("reminderQueue");
                    String sha = GitHubSync.put(cfg, GitHubSync.DATA_PATH,
                            copy.toString(2), remoteSha,
                            "qingyouji sync (keep local) " + Store.fmtDateTime(
                                    System.currentTimeMillis()));
                    saveSyncBase(localHash, localHash, sha);
                    result = "冲突已处理：本地数据已推送，远程副本在冲突文件里";
                    ok = true;
                } catch (Exception e) {
                    result = "推送失败：" + e.getMessage();
                }
                final String fr = result;
                final boolean fok = ok;
                final boolean ffailed = !ok;
                mainHandler.post(new Runnable() {
                    @Override public void run() {
                        syncing = false;
                        recordSyncOutcome(fr, fok, ffailed, false);
                        toast(fr);
                        render();
                    }
                });
            }
        }).start();
    }

    // ---------- developer flavor: parameter center ----------
    private void showConfirmSheet(String title, String sub, String action,
                                  final Runnable onConfirm) {
        final Dialog dialog = bottomSheet();
        LinearLayout sheet = sheetLayout(dialog);
        TextView t = tv(title, 18, INK, true);
        t.setPadding(dp(4), dp(2), dp(4), dp(4));
        sheet.addView(t);
        TextView s2 = tv(sub, 14, MUTED, false);
        s2.setPadding(dp(4), 0, dp(4), dp(14));
        s2.setLineSpacing(dp(3), 1f);
        sheet.addView(s2);
        sheet.addView(btnRow(
                pillButton(0, "取消", false, new View.OnClickListener() {
                    @Override public void onClick(View v) { dialog.dismiss(); }
                }),
                pillButton(0, action, true, new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        dialog.dismiss();
                        onConfirm.run();
                    }
                })));
        showSheet(dialog, sheet);
    }

    private void renderDevParams(final JSONObject root) {
        final JSONObject settings = Store.settings(root);
        subPageHead("开发者参数中心", "");
        content.addView(sectionTitle("参数中心 · 提醒"));
        LinearLayout g1 = groupCard();
        g1.addView(paramRow(settings, "默认晚点提醒间隔", "snoozeMinutes", 30, 1, 240, 5, "分钟", 1));
        g1.addView(rowDivider());
        g1.addView(paramRow(settings, "默认提前提醒", "defaultAdvance", 0, 0, 180, 5, "分钟（0=不提前）", 1));
        g1.addView(rowDivider());
        g1.addView(paramRow(settings, "新建规划默认时间（现在+N分钟）", "newPlanLeadMin", 5, 0, 120, 1, "分钟", 1));
        g1.addView(rowDivider());
        g1.addView(paramRow(settings, "今日页焦点条数", "todayFocusCount", 5, 3, 10, 1, "条", 1));
        content.addView(g1);

        content.addView(sectionTitle("参数中心 · 专注与计时"));
        LinearLayout g2 = groupCard();
        g2.addView(paramRow(settings, "番茄专注时长", "pomoFocus", 25, 5, 120, 5, "分钟", 1));
        g2.addView(rowDivider());
        g2.addView(paramRow(settings, "番茄休息时长", "pomoBreak", 5, 1, 60, 1, "分钟", 1));
        g2.addView(rowDivider());
        g2.addView(paramRow(settings, "番茄轮数", "pomoCycles", 4, 1, 12, 1, "轮", 1));
        for (int i = 1; i <= 5; i++) {
            g2.addView(rowDivider());
            int def = new int[]{10, 25, 30, 45, 60}[i - 1];
            g2.addView(paramRow(settings, "倒计时预设 " + i, "timerPreset" + i, def, 1, 240, 5, "分钟", 1));
        }
        content.addView(g2);

        content.addView(sectionTitle("参数中心 · 健康与生活目标"));
        LinearLayout g3 = groupCard();
        g3.addView(paramRow(settings, "每日喝水目标", "waterGoal", 8, 1, 20, 1, "杯", 1));
        g3.addView(rowDivider());
        g3.addView(paramRow(settings, "睡眠目标", "sleepGoalX10", 75, 40, 120, 5, "小时", 10));
        g3.addView(rowDivider());
        g3.addView(paramRow(settings, "每日步数目标", "stepsGoal", 8000, 1000, 30000, 500, "步", 1));
        g3.addView(rowDivider());
        g3.addView(paramRow(settings, "月预算（0=不设）", "monthlyBudget", 0, 0, 100000, 100, "元", 1));
        content.addView(g3);

        content.addView(sectionTitle("参数中心 · 显示与动画"));
        LinearLayout g4 = groupCard();
        g4.addView(paramRow(settings, "字体缩放", "fontScale", 100, 80, 120, 5, "%", 1));
        g4.addView(rowDivider());
        g4.addView(paramRow(settings, "动画速度", "animSpeed", 100, 50, 200, 10, "%", 1));
        g4.addView(rowDivider());
        g4.addView(paramRow(settings, "习惯热力图周数", "heatmapWeeks", 12, 4, 26, 1, "周", 1));
        g4.addView(rowDivider());
        g4.addView(paramRow(settings, "桌面组件刷新间隔", "widgetRefreshMin", 30, 5, 240, 5, "分钟", 1));
        content.addView(g4);
        TextView widgetNote = tv("组件在数据变化时立即刷新；上面的间隔是系统周期刷新的目标值。", 12.5f, MUTED, false);
        widgetNote.setPadding(dp(6), dp(6), dp(6), 0);
        content.addView(widgetNote);

        content.addView(sectionTitle("参数中心 · 数据"));
        LinearLayout g5 = groupCard();
        g5.addView(paramRow(settings, "备份提醒间隔（0=关）", "backupRemindDays", 30, 0, 365, 5, "天", 1));
        content.addView(g5);

        content.addView(sectionTitle("提醒按钮文案"));
        LinearLayout g6 = groupCard();
        g6.addView(labelRow(settings, "主按钮文案", "labelDo", "现在去做"));
        g6.addView(rowDivider());
        g6.addView(labelRow(settings, "晚点按钮文案", "labelSnooze", "晚点提醒我"));
        g6.addView(rowDivider());
        g6.addView(labelRow(settings, "跳过按钮文案", "labelSkip", "今天跳过"));
        content.addView(g6);

    }

    private void renderDevTools(final JSONObject root) {
        final JSONObject settings = Store.settings(root);
        subPageHead("开发者工具", "");
        content.addView(sectionTitle("开发者选项"));
        LinearLayout g7 = groupCard();
        long kb = Math.max(1, root.toString().length() / 1024);
        g7.addView(valueRow(R.drawable.ic_info, 0xFF6E8380, "数据占用详情",
                "约 " + kb + " KB", new View.OnClickListener() {
                    @Override public void onClick(View v) { showDataUsageSheet(root); }
                }));
        g7.addView(rowDivider());
        g7.addView(valueRow(R.drawable.ic_backup, TEAL, "导出原始 JSON",
                "完整数据", new View.OnClickListener() {
                    @Override public void onClick(View v) { exportBackup(); }
                }));
        g7.addView(rowDivider());
        g7.addView(valueRow(R.drawable.ic_trash, RED, "重置模块数据",
                "选模块清空", new View.OnClickListener() {
                    @Override public void onClick(View v) { showResetModuleSheet(); }
                }));
        g7.addView(rowDivider());
        g7.addView(paramRow(settings, "测试提醒延迟", "testDelaySec", 10, 3, 600, 5, "秒", 1));
        g7.addView(rowDivider());
        g7.addView(valueRow(R.drawable.ic_bell, TEAL, "按上面延迟发测试提醒",
                "锁屏等待", new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        int sec = Store.paramInt(Store.settings(Store.load(MainActivity.this)),
                                "testDelaySec", 10, 3, 600);
                        Scheduler.scheduleTest(MainActivity.this, sec);
                        toast(sec + " 秒后提醒");
                    }
                }));
        g7.addView(rowDivider());
        g7.addView(valueRow(R.drawable.ic_settings, 0xFFD97A16, "恢复全部参数默认",
                "不动数据", new View.OnClickListener() {
                    @Override public void onClick(View v) { restoreParamDefaults(); }
                }));
        g7.addView(rowDivider());
        g7.addView(valueRow(R.drawable.ic_shield, RED, "关闭开发者模式",
                "隐藏入口", new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        saveSetting("devUnlocked", false);
                        devTapCount = 0;
                        toast("开发者模式已关闭");
                        switchTab(3);
                    }
                }));
        content.addView(g7);
    }

    private View paramRow(final JSONObject settings, final String title, final String key,
                          final int def, final int min, final int max, final int step,
                          final String unit, final int divisor) {
        int cur = Store.paramInt(settings, key, def, min, max);
        String shown = (divisor == 1 ? String.valueOf(cur)
                : String.valueOf(cur / (double) divisor)) + " " + unit;
        return valueRow(R.drawable.ic_settings, TEAL, title, shown,
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        showParamSheet(title, key, def, min, max, step, unit, divisor);
                    }
                });
    }

    private void showParamSheet(final String title, final String key, final int def,
                                final int min, final int max, final int step,
                                final String unit, final int divisor) {
        final Dialog dialog = bottomSheet();
        LinearLayout sheet = sheetLayout(dialog);
        TextView t = tv(title, 18, INK, true);
        t.setPadding(dp(4), dp(2), dp(4), dp(4));
        sheet.addView(t);
        final int[] value = {Store.paramInt(Store.settings(Store.load(this)), key, def, min, max)};
        final TextView big = tv("", 30, TEAL_DEEP, true);
        big.setGravity(Gravity.CENTER);
        big.setPadding(0, dp(8), 0, dp(4));
        sheet.addView(big);
        final SeekBar seek = new SeekBar(this);
        seek.setMax((max - min) / step);
        seek.setProgress((value[0] - min) / step);
        styleSeekBar(seek);
        sheet.addView(seek);
        LinearLayout stepper = new LinearLayout(this);
        stepper.setOrientation(LinearLayout.HORIZONTAL);
        stepper.setGravity(Gravity.CENTER);
        final EditText input = numInput("输入数值", "", divisor != 1);
        final Runnable refresh = new Runnable() {
            @Override public void run() {
                big.setText((divisor == 1 ? String.valueOf(value[0])
                        : String.valueOf(value[0] / (double) divisor)) + " " + unit);
                seek.setProgress((value[0] - min) / step);
            }
        };
        LinearLayout minus = pillButton(0, "－", false, new View.OnClickListener() {
            @Override public void onClick(View v) {
                value[0] = Math.max(min, value[0] - step);
                refresh.run();
            }
        });
        LinearLayout plus = pillButton(0, "＋", false, new View.OnClickListener() {
            @Override public void onClick(View v) {
                value[0] = Math.min(max, value[0] + step);
                refresh.run();
            }
        });
        stepper.addView(minus, new LinearLayout.LayoutParams(dp(72), dp(48)));
        LinearLayout.LayoutParams inLp = new LinearLayout.LayoutParams(dp(130), dp(48));
        inLp.setMargins(dp(10), 0, dp(10), 0);
        stepper.addView(input, inLp);
        stepper.addView(plus, new LinearLayout.LayoutParams(dp(72), dp(48)));
        sheet.addView(stepper);
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                if (fromUser) {
                    value[0] = min + progress * step;
                    big.setText((divisor == 1 ? String.valueOf(value[0])
                            : String.valueOf(value[0] / (double) divisor)) + " " + unit);
                }
            }
            @Override public void onStartTrackingTouch(SeekBar sb) { }
            @Override public void onStopTrackingTouch(SeekBar sb) { }
        });
        refresh.run();
        sheet.addView(btnRow(
                pillButton(0, "恢复默认", false, new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        value[0] = def;
                        refresh.run();
                    }
                }),
                pillButton(R.drawable.ic_check, "保存", true, new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        String typed = input.getText().toString().trim();
                        if (!typed.isEmpty()) {
                            try {
                                value[0] = (int) Math.round(
                                        Double.parseDouble(typed) * divisor);
                            } catch (Exception ignored) {
                            }
                        }
                        value[0] = Math.max(min, Math.min(max, value[0]));
                        saveSetting(key, value[0]);
                        dialog.dismiss();
                        toast(title + "已保存");
                        render();
                    }
                })));
        showSheet(dialog, sheet);
    }

    private View labelRow(final JSONObject settings, final String title,
                          final String key, final String def) {
        String cur = settings.optString(key, "").trim();
        if (cur.isEmpty()) cur = def;
        final String shown = cur;
        return valueRow(R.drawable.ic_edit, 0xFF7C4DBE, title, shown,
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        showLabelSheet(title, key, def, shown);
                    }
                });
    }

    private void showLabelSheet(final String title, final String key,
                                final String def, String current) {
        final Dialog dialog = bottomSheet();
        LinearLayout sheet = sheetLayout(dialog);
        TextView t = tv(title, 18, INK, true);
        t.setPadding(dp(4), dp(2), dp(4), dp(10));
        sheet.addView(t);
        final EditText input = modernInput("如：" + def, current, 16, false);
        sheet.addView(input);
        sheet.addView(btnRow(
                pillButton(0, "恢复默认", false, new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        saveSetting(key, def);
                        dialog.dismiss();
                        render();
                    }
                }),
                pillButton(R.drawable.ic_check, "保存", true, new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        String text = input.getText().toString().trim();
                        if (text.isEmpty()) text = def;
                        int capLen = "displayName".equals(key) ? 12 : 8;
                        if (text.length() > capLen) text = text.substring(0, capLen);
                        saveSetting(key, text);
                        dialog.dismiss();
                        toast("已保存");
                        render();
                    }
                })));
        showSheet(dialog, sheet);
    }

    private void showDataUsageSheet(JSONObject root) {
        final Dialog dialog = bottomSheet();
        LinearLayout sheet = sheetLayout(dialog);
        TextView t = tv("数据占用详情", 18, INK, true);
        t.setPadding(dp(4), dp(2), dp(4), dp(10));
        sheet.addView(t);
        String[] names = {"规划", "历史", "快捷提醒", "健康", "健身", "学习", "复盘",
                "计时", "习惯", "记账", "倒数日", "随手记"};
        String[] keys = {"plans", "history", "timers", "health", "workouts", "courses",
                "diary", "timings", "habits", "expenses", "countdowns", "notes"};
        long maxBytes = 1;
        long[] sizes = new long[names.length];
        for (int i = 0; i < names.length; i++) {
            org.json.JSONArray arr = root.optJSONArray(keys[i]);
            try { sizes[i] = arr == null ? 0 : arr.toString().getBytes("UTF-8").length; }
            catch (Exception e) { sizes[i] = arr == null ? 0 : arr.toString().length(); }
            if (sizes[i] > maxBytes) maxBytes = sizes[i];
        }
        for (int i = 0; i < names.length; i++) {
            org.json.JSONArray arr = root.optJSONArray(keys[i]);
            int count = arr == null ? 0 : arr.length();
            TextView row = tv(names[i] + "：" + count + " 条 · " + fmtBytes(sizes[i]),
                    14.5f, INK, false);
            row.setPadding(dp(6), dp(7), dp(6), dp(3));
            sheet.addView(row);
            sheet.addView(calProgressBar((float) sizes[i] / maxBytes, TEAL));
        }
        TextView total = tv("总计 " + fmtBytes(localDataBytes(root)) + " · 共 "
                + totalRecordCount(root) + " 条 · 全部存手机本地，纯文本不占空间",
                14.5f, TEAL_DEEP, true);
        total.setPadding(dp(6), dp(10), dp(6), dp(4));
        sheet.addView(total);
        showSheet(dialog, sheet);
    }

    private void showResetModuleSheet() {
        final String[] names = {"规划", "历史记录", "快捷提醒", "健康记录", "健身记录",
                "学习课程", "每日复盘", "行为计时", "习惯打卡", "记账", "倒数日", "随手记"};
        final String[] keys = {"plans", "history", "timers", "health", "workouts", "courses",
                "diary", "timings", "habits", "expenses", "countdowns", "notes"};
        showChoiceSheet("重置哪个模块？清空后不可恢复", names, -1, new ChoiceCallback() {
            @Override public void onChoice(final int index) {
                showConfirmSheet("清空「" + names[index] + "」？",
                        "该模块数据会被删除，其他模块不受影响。建议先导出备份。",
                        "清空", new Runnable() {
                            @Override public void run() {
                                JSONObject root = Store.load(MainActivity.this);
                                try {
                                    root.put(keys[index], new org.json.JSONArray());
                                    if ("timings".equals(keys[index])) {
                                        root.put("activeTimer", JSONObject.NULL);
                                        root.put("activePomodoro", JSONObject.NULL);
                                    }
                                } catch (Exception ignored) {
                                }
                                Store.save(MainActivity.this, root);
                                Scheduler.rescheduleAll(MainActivity.this);
                                toast(names[index] + "已清空");
                                render();
                            }
                        });
            }
        });
    }

    private void restoreParamDefaults() {
        showConfirmSheet("恢复全部参数默认？",
                "参数中心和按钮文案回到默认值，你的数据不受影响。",
                "恢复默认", new Runnable() {
                    @Override public void run() {
                        String[] keys = {"snoozeMinutes", "defaultAdvance", "newPlanLeadMin",
                                "todayFocusCount", "pomoFocus", "pomoBreak", "pomoCycles",
                                "timerPreset1", "timerPreset2", "timerPreset3", "timerPreset4",
                                "timerPreset5", "waterGoal", "sleepGoalX10", "stepsGoal",
                                "monthlyBudget", "fontScale", "animSpeed", "heatmapWeeks",
                                "widgetRefreshMin", "backupRemindDays", "testDelaySec",
                                "labelDo", "labelSnooze", "labelSkip"};
                        JSONObject root = Store.load(MainActivity.this);
                        JSONObject st = Store.settings(root);
                        for (String k : keys) st.remove(k);
                        try {
                            root.put("settings", st);
                        } catch (Exception ignored) {
                        }
                        Store.save(MainActivity.this, root);
                        toast("参数已恢复默认");
                        render();
                    }
                });
    }

    private LinearLayout groupCard() {
        // iOS inset-grouped list container
        LinearLayout card = cardLayout();
        card.setPadding(dp(16), dp(2), dp(16), dp(2));
        return card;
    }

    private LinearLayout setRowBase(int iconRes, int iconColor, String title, String sub) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(52));
        row.setPadding(dp(2), dp(9), dp(2), dp(9));
        FrameLayout iconWrap = new FrameLayout(this);
        int tile = darkenForContrast(iconColor, Color.WHITE, 3.1);
        GradientDrawable iconBg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{tile, tile});
        iconBg.setCornerRadius(dp(8));
        iconWrap.setBackground(iconBg);
        ImageView iv = icon(iconRes, Color.WHITE, 17);
        FrameLayout.LayoutParams ivLp = new FrameLayout.LayoutParams(dp(17), dp(17));
        ivLp.gravity = Gravity.CENTER;
        iconWrap.addView(iv, ivLp);
        row.addView(iconWrap, new LinearLayout.LayoutParams(dp(30), dp(30)));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPadding(dp(13), 0, 0, 0);
        TextView t = tv(title, 17, INK, false);
        t.setPadding(0, 0, 0, 0);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        texts.addView(t);
        if (sub != null && !sub.isEmpty()) {
            TextView s2 = tv(sub, 12.5f, MUTED, false);
            s2.setMaxLines(2);
            s2.setEllipsize(android.text.TextUtils.TruncateAt.END);
            s2.setLineSpacing(dp(2), 1f);
            s2.setPadding(0, dp(2), 0, 0);
            texts.addView(s2);
        }
        row.addView(texts, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return row;
    }

    private View toggleRow(int iconRes, int iconColor, String title, String sub,
                           final boolean on, final ChoiceCallback callback) {
        LinearLayout row = setRowBase(iconRes, iconColor, title, sub);
        final FrameLayout track = new FrameLayout(this);
        final View knob = new View(this);
        GradientDrawable knobBg = new GradientDrawable();
        knobBg.setShape(GradientDrawable.OVAL);
        knobBg.setColor(Color.WHITE);
        knob.setBackground(knobBg);
        knob.setElevation(dpf(2f));
        track.addView(knob, new FrameLayout.LayoutParams(dp(26), dp(26)));
        final boolean[] state = {on};
        final Runnable style = new Runnable() {
            @Override public void run() {
                if (state[0]) {
                    track.setBackground(accentGradient(dp(16)));
                } else {
                    GradientDrawable trackBg = new GradientDrawable();
                    trackBg.setColor(darkMode ? 0xFF3A3A3E : 0xFFD9DEE2);
                    trackBg.setCornerRadius(dp(16));
                    track.setBackground(trackBg);
                }
            }
        };
        style.run();
        knob.setTranslationX(state[0] ? dp(20) : 0);
        FrameLayout.LayoutParams knobLp0 =
                (FrameLayout.LayoutParams) knob.getLayoutParams();
        knobLp0.gravity = Gravity.CENTER_VERTICAL | Gravity.START;
        knobLp0.setMargins(dp(3), 0, 0, 0);
        knob.setLayoutParams(knobLp0);
        track.setClickable(false);
        row.setContentDescription(title + "，" + (on ? "已开启" : "已关闭"));
        feedback(row);
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                state[0] = !state[0];
                row.setContentDescription(title + "，"
                        + (state[0] ? "已开启" : "已关闭"));
                style.run();
                knob.animate().translationX(state[0] ? dp(20) : 0)
                        .setDuration(dur(280))
                        .setInterpolator(SPRING)
                        .start();
                callback.onChoice(state[0] ? 1 : 0);
            }
        });
        row.addView(track, new LinearLayout.LayoutParams(dp(52), dp(32)));
        return row;
    }

    private View valueRow(int iconRes, int iconColor, String title, String value,
                          View.OnClickListener listener) {
        LinearLayout row = setRowBase(iconRes, iconColor, title, null);
        if (value != null && !value.isEmpty()) {
            TextView v = tv(value, 14, MUTED, false);
            v.setPadding(dp(10), 0, 0, 0);
            v.setSingleLine(true);
            v.setMaxLines(1);
            v.setEllipsize(android.text.TextUtils.TruncateAt.END);
            v.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
            v.setMaxWidth(dp(168));
            row.addView(v);
        }
        if (listener != null) {
            ImageView chev = icon(R.drawable.ic_chevron, FAINT, 17);
            LinearLayout.LayoutParams chevLp = new LinearLayout.LayoutParams(dp(17), dp(17));
            chevLp.setMargins(dp(5), 0, 0, 0);
            row.addView(chev, chevLp);
            row.setBackground(ripple(null, accentAlpha(0x0E)));
            feedback(row);
            row.setOnClickListener(listener);
        }
        return row;
    }

    private View permRow(int iconRes, int iconColor, String title, String sub, Boolean ok,
                         View.OnClickListener listener) {
        LinearLayout row = setRowBase(iconRes, iconColor, title, sub);
        if (ok != null) {
            row.addView(chipView(ok ? "已允许" : "去开启",
                    ok ? GREEN_SOFT : AMBER_SOFT, ok ? GREEN_TEXT : AMBER_TEXT));
        }
        ImageView chev = icon(R.drawable.ic_chevron, FAINT, 17);
        LinearLayout.LayoutParams chevLp = new LinearLayout.LayoutParams(dp(17), dp(17));
        chevLp.setMargins(dp(5), 0, 0, 0);
        row.addView(chev, chevLp);
        row.setBackground(ripple(null, accentAlpha(0x0E)));
        feedback(row);
        row.setOnClickListener(listener);
        return row;
    }

    private void showChoiceSheet(String title, String[] labels, int selected,
                                 final ChoiceCallback callback) {
        final Dialog dialog = bottomSheet();
        LinearLayout sheet = sheetLayout(dialog);
        TextView t = tv(title, 18, INK, true);
        t.setPadding(dp(4), dp(2), dp(4), dp(12));
        sheet.addView(t);
        for (int i = 0; i < labels.length; i++) {
            final int index = i;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(14), dp(15), dp(14), dp(15));
            row.setBackground(ripple(rounded(i == selected ? SOFT : SOFT2, dp(16), 0),
                    accentAlpha(0x14)));
            TextView label = tv(labels[i], 15.5f, i == selected ? TEAL_DEEP : INK,
                    i == selected);
            label.setPadding(0, 0, 0, 0);
            row.addView(label, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            if (i == selected) {
                ImageView ck = icon(R.drawable.ic_check, TEAL, 19);
                row.addView(ck, new LinearLayout.LayoutParams(dp(19), dp(19)));
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, dp(3), 0, dp(3));
            row.setLayoutParams(lp);
            feedback(row);
            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    dialog.dismiss();
                    callback.onChoice(index);
                }
            });
            sheet.addView(row);
        }
        showSheet(dialog, sheet);
    }

    private void showAccentSheet(final JSONObject settings) {
        final Dialog dialog = bottomSheet();
        LinearLayout sheet = sheetLayout(dialog);
        TextView t = tv("主题色", 18, INK, true);
        t.setPadding(dp(4), dp(2), dp(4), dp(12));
        sheet.addView(t);
        for (int i = 0; i < Store.ACCENT_NAMES.length; i++) {
            final int index = i;
            boolean selected = i == Store.accentIndex(settings);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(14), dp(13), dp(14), dp(13));
            row.setBackground(ripple(rounded(selected ? SOFT : SOFT2, dp(16), 0),
                    accentAlpha(0x14)));
            View dot = new View(this);
            GradientDrawable dotBg = new GradientDrawable(
                    GradientDrawable.Orientation.TL_BR,
                    new int[]{Store.ACCENTS[i][0], Store.ACCENTS[i][2]});
            dotBg.setShape(GradientDrawable.OVAL);
            dot.setBackground(dotBg);
            row.addView(dot, new LinearLayout.LayoutParams(dp(26), dp(26)));
            TextView label = tv(Store.ACCENT_NAMES[i], 15.5f, INK, selected);
            label.setPadding(dp(13), 0, 0, 0);
            row.addView(label, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            if (selected) {
                ImageView ck = icon(R.drawable.ic_check, TEAL, 19);
                row.addView(ck, new LinearLayout.LayoutParams(dp(19), dp(19)));
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, dp(3), 0, dp(3));
            row.setLayoutParams(lp);
            feedback(row);
            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    dialog.dismiss();
                    saveSetting("accent", index);
                    recreate();
                }
            });
            sheet.addView(row);
        }
        showSheet(dialog, sheet);
    }

    private void confirmClearHistory(final JSONObject root) {
        if (Store.history(root).length() == 0) {
            toast("还没有历史记录");
            return;
        }
        final Dialog dialog = bottomSheet();
        LinearLayout sheet = sheetLayout(dialog);
        TextView title = tv("清除全部历史记录？", 18, INK, true);
        title.setPadding(dp(4), dp(2), dp(4), dp(4));
        sheet.addView(title);
        TextView sub = tv("共 " + Store.history(root).length()
                + " 条完成记录将被删除，统计会清零，规划本身不受影响。",
                14, MUTED, false);
        sub.setPadding(dp(4), 0, dp(4), dp(16));
        sub.setLineSpacing(dp(3), 1f);
        sheet.addView(sub);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.addView(pillButton(0, "取消", false, new View.OnClickListener() {
            @Override public void onClick(View v) { dialog.dismiss(); }
        }));
        View gap = new View(this);
        row.addView(gap, new LinearLayout.LayoutParams(dp(12), 1));
        LinearLayout del = new LinearLayout(this);
        del.setOrientation(LinearLayout.HORIZONTAL);
        del.setGravity(Gravity.CENTER);
        del.setPadding(dp(18), dp(13), dp(18), dp(13));
        del.setBackground(ripple(rounded(darkMode ? RED : RED_TEXT, dp(26), 0), 0x33FFFFFF));
        TextView dt = tv("清除", 15, Color.WHITE, true);
        dt.setPadding(0, 0, 0, 0);
        del.addView(dt);
        del.setLayoutParams(new LinearLayout.LayoutParams(0, dp(48), 1f));
        del.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                JSONObject r = Store.load(MainActivity.this);
                try {
                    r.put("history", new JSONArray());
                } catch (Exception ignored) {
                }
                Store.save(MainActivity.this, r);
                dialog.dismiss();
                toast("历史记录已清除");
                render();
            }
        });
        row.addView(del);
        sheet.addView(row);
        showSheet(dialog, sheet);
    }

    private void showChangelogSheet() {
        final Dialog dialog = bottomSheet();
        LinearLayout sheet = sheetLayout(dialog);
        TextView title = tv("更新记录", 18, INK, true);
        title.setPadding(dp(4), dp(2), dp(4), dp(10));
        sheet.addView(title);
        String[][] entries = {
                {"v6.3", "称呼可以自定义了：设置「个人」里改，默认 jin，今日问候语跟着变，备份也会带上。"},
                {"v6.2", "启动画面改好：浅青背景、图标居中、底部有青悠记名字，不再一圈黑边。"},
                {"v6.1", "规划卡右上角三点改正常图标，不再散成几个点；标签太多时自动换行，不再被卡片边缘切掉一半。英雄卡保持没框。"},
                {"v6.0", "「接下来」去掉白框，改回没框：接下来的任务直接是列表行，用分隔线分开，没有白底和边框，贴着英雄卡背景。完成仍原地变状态不闪。"},
                {"v5.9", "「接下来」框只在真的有接下来任务时才出现，有几件显示几行；没有下一件或今天都完成时不再框出一块空地，英雄卡变紧凑。"},
                {"v5.8", "今天还没有安排时英雄卡变简洁：一句话加新建按钮，不再显示大大的 0 件和空的接下来框；有安排和全部完成时高度不变，完成不跳动。"},
                {"v5.7", "勾选不再闪：点完成立刻原地变状态，英雄卡、接下来和清单只改文字颜色，不再整块刷新淡入。"},
                {"v5.6", "英雄卡大数字秒数实时跳动：还没到显示还有几分几秒，过了显示已过几分几秒，不用刷新页面；今日时间轴的现在标记也跟着走。"},
                {"v5.5", "英雄卡没做完和全部完成时一样高、一样的结构，只换文字和按钮，完成时页面不再跳动闪动；「接下来」没有下一件时直接写没有了。"},
                {"v5.4", "完成任务只动英雄卡和今天安排这一块区域，页面不整页刷新、不一顿一顿；规划卡、习惯、子任务原地更新。"},
                {"v5.3", "完成任务只动那一行和英雄卡，整个页面不再跟着动；英雄卡描边和「接下来」框恢复，全部完成时框也在。"},
                {"v5.2", "打勾、弹窗、横幅、底栏、分段、开关统一弹性动效。"},
                {"v5.1", "修底栏图标压文字、提醒日期时间换行；改时间弹窗变小，一屏就能确认不用下滑；提醒横幅点外面也能收起，不必只能滑动。"},
                {"v5.0", "提醒隐去不再卡：先流畅收起、后台处理，隐去的提醒收在左下角小浮标，点开能恢复，5 分钟后再提醒。今日英雄卡加框显示接下来的多件规划，每件时间标题都看得清，点哪件看哪件。"},
                {"v4.9", "修隐去弹窗闪退：隐去/完成等操作改到下一帧执行，不再在触摸中途改界面。修打开就默认弹提醒：隐去后 5 分钟内不再冒头，过了时间的规划只提醒一次，旧提醒自动清理。图标换谷歌官方 Material Symbols 图标系统（底栏、新建、提醒），包体涨到正常 App 大小。"},
                {"v4.8", "规划卡加描边，在浅色背景上看得清；过了时间统一说「还没做」，不再说过期逾期。弹出选择框全换新版组件：描边卡片行、渐变图标、副标题和箭头。提醒弹窗点外面或下滑就能先隐去，5 分钟后再提醒，不必非点按钮；前台横幅上滑也能隐去。"},
                {"v4.7", "修输入框占位符又粗又大、光标压字：占位符改正常字重浅灰，输入后才变正文样式，光标改青色细条。加好看组件：全 App 统一内置思源黑体、空状态插画、柱状图渐变轨道加生长动画。包变大是字体资源，正常 App 大小。"},
                {"v4.6", "组件统一美化：输入框聚焦青边、滑杆/开关/进度条渐变、空状态光晕插画、玻璃提示、弹窗圆角加大；设置数据页显示本地占用大小和记录条数，纯文本不占空间。"},
                {"v4.5", "界面大升级：悬浮玻璃底栏、青色氛围背景、卡片分层阴影、英雄卡加深加光晕；完成打勾有弹出动画，数字会滚动，新建按钮会旋转。"},
                {"v4.4", "规划模块重构：日历顶栏一行式，点标题跳转日期；桌面小组件 2×1 到 4×4 六种尺寸，内容随大小变化；诗词文学用内置宋体。"},
                {"v4.3", "同步失败会自动间隔重试，有冲突时暂停自动同步；导入前先确认并保存快照，可恢复；修复导入丢收藏等问题；默认浅色主题；完成率只算已到期的，未来单列；文案精简。"},
                {"v4.2", "今日时间轴常驻显示；日期条连续滑动选日期；日历周/月/年紧凑一屏。"},
                {"v4.1", "日历新增周/月/年三视图，每种视图下方有完成统计；今日日期条可滑动切周。"},
                {"v4.0", "模块页改列表优先，编辑改弹窗；英雄卡时间轴改全天 0–24；全部页改分组列表。"},
                {"v3.5", "点击统一：点主体看详情，勾选和按钮单独操作。"},
                {"v3.4", "今日概览改紧凑列表；新建面板改宫格。"},
                {"v3.3", "底部固定五 Tab：今日/规划/专注/记录/全部；右下角新建按钮。"},
                {"v3.2", "文字对比度、触控区和读屏状态修复；动画跟随系统设置。"},
                {"v3.1", "今日英雄卡重做：大标题、剩余时间、底部时间轴。"},
                {"v3.0", "配色提亮；英雄卡时间轴加任务标记。"},
                {"v2.9", "弹窗限高并加关闭按钮；界面改系统灰分组样式。"},
                {"v2.8", "新图标「波纹圆环」。"},
                {"v2.7", "同名诗词收藏不再串扰；删除后可撤销；习惯、课程等可编辑。"},
                {"v2.6", "诗词和文学详情改整页；弹窗宽度统一。"},
                {"v2.5", "搜一句诗就能找到全文；字体、密度、圆角可在设置里调；文库扩容。"},
                {"v2.4", "今日页重做；新增诗词和文学模块，离线可用。"},
                {"v2.3", "合并为单一版本，开发者模式改为隐藏入口。"},
                {"v2.2", "今日完成/跳过保留显示；计时可打点；新增 GitHub 私有仓库同步（默认关）。"},
                {"v2.1", "按钮改名现在去做/晚点提醒我/今天跳过；新建规划立即在今日显示。"},
                {"v2.0", "新增习惯、番茄、记账、倒数日、随手记、周复盘。"},
                {"v1.9", "侧边栏分组导航，每个功能独立入口。"},
                {"v1.8", "底部「短时」换成「工作台」。"},
                {"v1.7", "新增健康、健身、学习、复盘和行为计时，全部本地。"},
                {"v1.6", "年月选择改分页式；深色配色打磨。"},
                {"v1.5", "年份选择居中当前年；卡片按钮等高单行。"},
                {"v1.4", "修复底栏遮挡；新增测试提醒和提醒健康检查；删除可撤销。"},
                {"v1.3", "日期/时间改底部面板；重复预设加自定义；点击反馈。"},
                {"v1.2", "今日 5 条规则；日历快速切年月；状态可改。"},
                {"v1.1", "现代风格改版。"},
                {"v1.0", "首版：规划、弹窗提醒、快捷提醒、日历统计、桌面组件、本地备份。"},
        };
        for (String[] e : entries) {
            TextView t = tv(e[0] + "　" + e[1], 14, INK, false);
            t.setPadding(dp(4), dp(7), dp(4), dp(7));
            t.setLineSpacing(dp(3), 1f);
            sheet.addView(t);
        }
        showSheet(dialog, sheet);
    }

    private void showHelpSheet() {
        final Dialog dialog = bottomSheet();
        LinearLayout sheet = sheetLayout(dialog);
        TextView title = tv("使用说明", 18, INK, true);
        title.setPadding(dp(4), dp(2), dp(4), dp(10));
        sheet.addView(title);
        String[] lines = {
                "点右下角 ＋ 新建规划、快捷提醒、记账等。规划可设每天、每几天、每周、每月重复。",
                "到点会弹窗，选「现在去做 / 晚点提醒我 / 今天跳过」。事后补做了，可回 App 改状态。",
                "今日页显示今天的安排，不足 5 条用之后的补齐；完成和跳过的保留在当天清单里。",
                "App 在前台时提醒是顶部横幅；多个提醒会排队逐个处理。",
                "日历有周/月/年三视图，下方是本周/本月/本年完成统计，完成率只算已到期的。",
                "底部五 Tab：今日、规划、专注、记录、全部。所有功能在「全部」里，也可搜索。",
                "数据只存手机本地。设置里可导出备份、导入恢复；导入前会自动保存快照。",
                "设置「数据同步」可开启 GitHub 私有仓库同步（默认关）。同步文件是明文，请确保仓库私有。",
                "规划可同步到系统日历，也可分享到钉钉、微信。桌面长按可添加小组件，2×1 到 4×4 都有，可拖动调整大小。",
        };
        for (String line : lines) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setPadding(dp(4), dp(7), dp(4), dp(7));
            View dot = new View(this);
            GradientDrawable dd = new GradientDrawable();
            dd.setShape(GradientDrawable.OVAL);
            dd.setColor(TEAL_BRIGHT);
            dot.setBackground(dd);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dp(6), dp(6));
            dlp.setMargins(0, dp(7), dp(11), 0);
            row.addView(dot, dlp);
            TextView t = tv(line, 14, INK, false);
            t.setPadding(0, 0, 0, 0);
            t.setLineSpacing(dp(3), 1f);
            row.addView(t, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            sheet.addView(row);
        }
        showSheet(dialog, sheet);
    }

    private void openFullScreenSettings() {
        if (Build.VERSION.SDK_INT >= 34) {
            try {
                Intent i = new Intent("android.settings.MANAGE_APP_USE_FULL_SCREEN_INTENT");
                i.setData(Uri.parse("package:" + getPackageName()));
                startActivity(i);
                return;
            } catch (Exception ignored) {
            }
        }
        openNotificationSettings();
    }

    private View settingRow(int iconRes, String title, String sub, Boolean ok,
                            View.OnClickListener listener) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(2), dp(12), dp(2), dp(12));
        row.setBackground(ripple(null, accentAlpha(0x14)));
        FrameLayout iconWrap = new FrameLayout(this);
        iconWrap.setBackground(rounded(SOFT, dp(21), 0));
        ImageView iv = icon(iconRes, TEAL, 21);
        FrameLayout.LayoutParams ivLp = new FrameLayout.LayoutParams(dp(21), dp(21));
        ivLp.gravity = Gravity.CENTER;
        iconWrap.addView(iv, ivLp);
        row.addView(iconWrap, new LinearLayout.LayoutParams(dp(42), dp(42)));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPadding(dp(14), 0, 0, 0);
        TextView t = tv(title, 15.5f, INK, true);
        t.setPadding(0, 0, 0, 0);
        texts.addView(t);
        TextView s = tv(sub, 12.5f, ok == null ? MUTED : (ok ? MUTED : RED_TEXT), false);
        s.setPadding(0, dp(2), 0, 0);
        texts.addView(s);
        row.addView(texts, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (ok != null) {
            TextView status = chipView(ok ? "已允许" : "去开启",
                    ok ? GREEN_SOFT : AMBER_SOFT, ok ? GREEN_TEXT : AMBER_TEXT);
            row.addView(status);
        }
        ImageView chev = icon(R.drawable.ic_chevron, FAINT, 18);
        LinearLayout.LayoutParams chevLp = new LinearLayout.LayoutParams(dp(18), dp(18));
        chevLp.setMargins(dp(6), 0, 0, 0);
        row.addView(chev, chevLp);
        row.setOnClickListener(listener);
        return row;
    }

    private View rowDivider() {
        View v = new View(this);
        v.setBackgroundColor(LINE);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
        lp.setMargins(dp(45), 0, 0, 0);
        v.setLayoutParams(lp);
        return v;
    }
    private void openNotificationSettings() {
        try {
            Intent i = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
            i.putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
            startActivity(i);
        } catch (Exception e) {
            openAppSettings();
        }
    }

    private void openExactAlarmSettings() {
        if (Build.VERSION.SDK_INT >= 31) {
            try {
                Intent i = new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM);
                i.setData(Uri.parse("package:" + getPackageName()));
                startActivity(i);
                return;
            } catch (Exception ignored) {
            }
        }
        toast("当前系统不需要单独允许精确闹钟");
    }

    private void openAppSettings() {
        try {
            Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
            i.setData(Uri.parse("package:" + getPackageName()));
            startActivity(i);
        } catch (Exception ignored) {
        }
    }

    private void exportBackup() {
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("application/json");
        i.putExtra(Intent.EXTRA_TITLE, "qingyouji-backup.json");
        try {
            startActivityForResult(i, REQ_EXPORT);
        } catch (Exception e) {
            toast("无法打开文件选择器");
        }
    }

    private void importBackup() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        try {
            startActivityForResult(i, REQ_IMPORT);
        } catch (Exception e) {
            toast("无法打开文件选择器");
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (requestCode == REQ_EXPORT) {
            try {
                JSONObject root = Store.load(this);
                root.remove("reminderQueue"); // local-only; sync token lives in a separate private file and is never exported
                OutputStream out = getContentResolver().openOutputStream(uri);
                if (out == null) throw new Exception("no stream");
                out.write(root.toString(2).getBytes(StandardCharsets.UTF_8));
                out.flush();
                out.close();
                saveSetting("lastBackupAt", System.currentTimeMillis());
                toast("备份已导出");
            } catch (Exception e) {
                toast("导出失败：" + e.getMessage());
            }
        } else if (requestCode == REQ_IMPORT) {
            try {
                InputStream in = getContentResolver().openInputStream(uri);
                if (in == null) throw new Exception("no stream");
                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) {
                    bos.write(buf, 0, n);
                    if (bos.size() > 10 * 1024 * 1024) {
                        in.close();
                        throw new Exception("备份文件过大");
                    }
                }
                in.close();
                JSONObject parsed = new JSONObject(bos.toString("UTF-8"));
                final JSONObject root = sanitizeBackup(parsed);
                // confirm before overwriting; snapshot current data first
                showConfirmSheet("导入这份备份？",
                        "备份里有 " + Store.plans(root).length() + " 条规划、"
                                + Store.history(root).length() + " 条历史记录。"
                                + "导入会覆盖当前数据，导入前会自动保存一份当前数据的快照，"
                                + "可在设置「数据」里恢复。",
                        "导入", new Runnable() {
                            @Override public void run() {
                                Store.savePreImportSnapshot(MainActivity.this);
                                Store.save(MainActivity.this, root);
                                Scheduler.rescheduleAll(MainActivity.this);
                                toast("已导入");
                                recreate();
                            }
                        });
            } catch (Exception e) {
                toast("导入失败：" + e.getMessage());
            }
        }
    }

    /**
     * Validate an imported backup and rebuild it with only known fields,
     * bounded counts and string lengths. Anything malformed is rejected.
     */
    private JSONObject sanitizeBackup(JSONObject parsed) throws Exception {
        if (parsed == null || !(parsed.opt("plans") instanceof JSONArray)) {
            throw new Exception("不是青悠记备份文件");
        }
        JSONObject root = new JSONObject();
        root.put("version", 1);
        JSONArray plansIn = parsed.optJSONArray("plans");
        JSONArray plansOut = new JSONArray();
        if (plansIn.length() > 5000) throw new Exception("规划数量异常");
        for (int i = 0; i < plansIn.length(); i++) {
            JSONObject in = plansIn.optJSONObject(i);
            if (in == null) continue;
            String title = cap(in.optString("title"), 200);
            long due = in.optLong("due", 0);
            if (title.isEmpty() || due <= 0) continue;
            JSONObject out = new JSONObject();
            String id = cap(in.optString("id"), 64);
            out.put("id", id.isEmpty() ? Store.newId() : id);
            out.put("title", title);
            out.put("note", cap(in.optString("note"), 2000));
            String cat = in.optString("category", "其他");
            boolean catOk = false;
            for (String c : Store.CATEGORIES) if (c.equals(cat)) catOk = true;
            out.put("category", catOk ? cat : "其他");
            out.put("priority", "重要".equals(in.optString("priority")) ? "重要" : "普通");
            out.put("due", due);
            String repeat = in.optString("repeat", Store.R_ONCE);
            if (!repeat.equals(Store.R_DAILY) && !repeat.equals(Store.R_EVERYN)
                    && !repeat.equals(Store.R_WEEKLY) && !repeat.equals(Store.R_MONTHLY)) {
                repeat = Store.R_ONCE;
            }
            out.put("repeat", repeat);
            out.put("intervalDays", clamp(in.optInt("intervalDays", 3), 1, 365));
            JSONArray daysOut = new JSONArray();
            JSONArray daysIn = in.optJSONArray("weekdays");
            if (daysIn != null) {
                for (int k = 0; k < daysIn.length() && k < 7; k++) {
                    int d = daysIn.optInt(k, 0);
                    if (d >= 1 && d <= 7) daysOut.put(d);
                }
            }
            out.put("weekdays", daysOut);
            out.put("advanceMinutes", clamp(in.optInt("advanceMinutes", 0), 0, 1440));
            out.put("snoozeMinutes", clamp(in.optInt("snoozeMinutes", 30), 1, 1440));
            if (Store.ST_SKIPPED.equals(in.optString("state"))) {
                out.put("state", Store.ST_SKIPPED);
            }
            if (in.optLong("snoozedUntil", 0) > 0) {
                out.put("snoozedUntil", in.optLong("snoozedUntil"));
            }
            if (in.optLong("noFireForDue", 0) > 0) {
                out.put("noFireForDue", in.optLong("noFireForDue"));
            }
            JSONArray subsOut = new JSONArray();
            JSONArray subsIn = in.optJSONArray("subtasks");
            if (subsIn != null) {
                for (int k = 0; k < subsIn.length() && k < 100; k++) {
                    JSONObject subIn = subsIn.optJSONObject(k);
                    if (subIn == null) continue;
                    String text = cap(subIn.optString("text"), 200);
                    if (text.isEmpty()) continue;
                    JSONObject subOut = new JSONObject();
                    subOut.put("text", text);
                    subOut.put("done", subIn.optBoolean("done"));
                    subsOut.put(subOut);
                }
            }
            out.put("subtasks", subsOut);
            out.put("createdAt", in.optLong("createdAt", System.currentTimeMillis()));
            plansOut.put(out);
        }
        root.put("plans", plansOut);

        JSONArray timersOut = new JSONArray();
        JSONArray timersIn = parsed.optJSONArray("timers");
        if (timersIn != null) {
            if (timersIn.length() > 1000) throw new Exception("快捷提醒数量异常");
            for (int i = 0; i < timersIn.length(); i++) {
                JSONObject in = timersIn.optJSONObject(i);
                if (in == null) continue;
                long trigger = in.optLong("triggerAt", 0);
                if (trigger <= 0) continue;
                JSONObject out = new JSONObject();
                String id = cap(in.optString("id"), 64);
                out.put("id", id.isEmpty() ? Store.newId() : id);
                String title = cap(in.optString("title"), 200);
                out.put("title", title.isEmpty() ? "快捷提醒" : title);
                out.put("triggerAt", trigger);
                out.put("intervalMinutes", clamp(in.optInt("intervalMinutes", 0), 0, 10080));
                out.put("windowStartMin", clamp(in.optInt("windowStartMin", 540), 0, 1439));
                out.put("windowEndMin", clamp(in.optInt("windowEndMin", 1080), 0, 1439));
                out.put("snoozeMinutes", clamp(in.optInt("snoozeMinutes", 30), 1, 1440));
                if (in.optBoolean("internal")) out.put("internal", true);
                if (Store.ST_SKIPPED.equals(in.optString("state"))) {
                    out.put("state", Store.ST_SKIPPED);
                }
                if (in.optLong("snoozedUntil", 0) > 0) {
                    out.put("snoozedUntil", in.optLong("snoozedUntil"));
                }
                if (in.optLong("noFireForDue", 0) > 0) {
                    out.put("noFireForDue", in.optLong("noFireForDue"));
                }
                out.put("createdAt", in.optLong("createdAt", System.currentTimeMillis()));
                timersOut.put(out);
            }
        }
        root.put("timers", timersOut);

        JSONArray historyOut = new JSONArray();
        JSONArray historyIn = parsed.optJSONArray("history");
        if (historyIn != null) {
            if (historyIn.length() > 50000) throw new Exception("历史记录数量异常");
            for (int i = 0; i < historyIn.length(); i++) {
                JSONObject in = historyIn.optJSONObject(i);
                if (in == null) continue;
                JSONObject out = new JSONObject();
                String id = cap(in.optString("id"), 64);
                out.put("id", id.isEmpty() ? Store.newId() : id);
                out.put("planId", cap(in.optString("planId"), 64));
                out.put("title", cap(in.optString("title"), 200));
                out.put("category", cap(in.optString("category", "其他"), 32));
                out.put("due", in.optLong("due", 0));
                out.put("completedAt", in.optLong("completedAt", 0));
                out.put("status", Store.ST_SKIPPED.equals(in.optString("status"))
                        ? Store.ST_SKIPPED : Store.ST_DONE);
                String kind = "timer".equals(in.optString("kind")) ? "timer" : "plan";
                out.put("kind", kind);
                JSONObject snapIn = in.optJSONObject("snapshot");
                if (snapIn != null) {
                    try {
                        JSONObject wrap = new JSONObject();
                        wrap.put("plans", "plan".equals(kind)
                                ? new JSONArray().put(snapIn) : new JSONArray());
                        if ("timer".equals(kind)) {
                            wrap.put("timers", new JSONArray().put(snapIn));
                        }
                        JSONObject clean = sanitizeBackup(wrap);
                        JSONArray arr = "plan".equals(kind)
                                ? clean.optJSONArray("plans")
                                : clean.optJSONArray("timers");
                        if (arr != null && arr.length() > 0) {
                            out.put("snapshot", arr.optJSONObject(0));
                        }
                    } catch (Exception ignored) {
                    }
                }
                historyOut.put(out);
            }
        }
        root.put("history", historyOut);


        JSONArray healthOut = new JSONArray();
        JSONArray healthIn = parsed.optJSONArray("health");
        if (healthIn != null) {
            if (healthIn.length() > 10000) throw new Exception("健康记录数量异常");
            for (int i = 0; i < healthIn.length(); i++) {
                JSONObject in = healthIn.optJSONObject(i);
                if (in == null || in.optLong("date") <= 0) continue;
                JSONObject out = new JSONObject();
                String id = cap(in.optString("id"), 64);
                out.put("id", id.isEmpty() ? Store.newId() : id);
                out.put("date", Store.startOfDay(in.optLong("date")));
                out.put("sleepMin", clamp(in.optInt("sleepMin", 0), 0, 1440));
                out.put("steps", clamp(in.optInt("steps", 0), 0, 200000));
                out.put("water", clamp(in.optInt("water", 0), 0, 50));
                double w = in.optDouble("weight", 0);
                out.put("weight", (w > 0 && w <= 500) ? w : 0);
                healthOut.put(out);
            }
        }
        root.put("health", healthOut);
        JSONArray workoutsOut = new JSONArray();
        JSONArray workoutsIn = parsed.optJSONArray("workouts");
        if (workoutsIn != null) {
            if (workoutsIn.length() > 20000) throw new Exception("健身记录数量异常");
            for (int i = 0; i < workoutsIn.length(); i++) {
                JSONObject in = workoutsIn.optJSONObject(i);
                if (in == null || in.optLong("at") <= 0) continue;
                JSONObject out = new JSONObject();
                String id = cap(in.optString("id"), 64);
                out.put("id", id.isEmpty() ? Store.newId() : id);
                out.put("at", in.optLong("at"));
                out.put("title", cap(in.optString("title"), 100));
                out.put("minutes", clamp(in.optInt("minutes", 0), 0, 1440));
                out.put("note", cap(in.optString("note"), 500));
                workoutsOut.put(out);
            }
        }
        root.put("workouts", workoutsOut);
        JSONArray coursesOut = new JSONArray();
        JSONArray coursesIn = parsed.optJSONArray("courses");
        if (coursesIn != null) {
            if (coursesIn.length() > 1000) throw new Exception("课程数量异常");
            for (int i = 0; i < coursesIn.length(); i++) {
                JSONObject in = coursesIn.optJSONObject(i);
                if (in == null || cap(in.optString("title"), 100).isEmpty()) continue;
                JSONObject out = new JSONObject();
                String id = cap(in.optString("id"), 64);
                out.put("id", id.isEmpty() ? Store.newId() : id);
                out.put("title", cap(in.optString("title"), 100));
                int total = clamp(in.optInt("total", 1), 1, 100000);
                out.put("total", total);
                out.put("done", clamp(in.optInt("done", 0), 0, total));
                out.put("examAt", Math.max(0, in.optLong("examAt", 0)));
                out.put("createdAt", in.optLong("createdAt", System.currentTimeMillis()));
                coursesOut.put(out);
            }
        }
        root.put("courses", coursesOut);
        JSONArray diaryOut = new JSONArray();
        JSONArray diaryIn = parsed.optJSONArray("diary");
        if (diaryIn != null) {
            if (diaryIn.length() > 10000) throw new Exception("复盘记录数量异常");
            for (int i = 0; i < diaryIn.length(); i++) {
                JSONObject in = diaryIn.optJSONObject(i);
                if (in == null || in.optLong("date") <= 0) continue;
                JSONObject out = new JSONObject();
                String id = cap(in.optString("id"), 64);
                out.put("id", id.isEmpty() ? Store.newId() : id);
                out.put("date", Store.startOfDay(in.optLong("date")));
                out.put("mood", cap(in.optString("mood"), 32));
                out.put("text", cap(in.optString("text"), 1000));
                diaryOut.put(out);
            }
        }
        root.put("diary", diaryOut);


        JSONArray timingsOut = new JSONArray();
        JSONArray timingsIn = parsed.optJSONArray("timings");
        if (timingsIn != null) {
            if (timingsIn.length() > 50000) throw new Exception("计时记录数量异常");
            for (int i = 0; i < timingsIn.length(); i++) {
                JSONObject in = timingsIn.optJSONObject(i);
                if (in == null || in.optLong("startedAt") <= 0) continue;
                JSONObject out = new JSONObject();
                String id = cap(in.optString("id"), 64);
                out.put("id", id.isEmpty() ? Store.newId() : id);
                out.put("title", cap(in.optString("title", "专注"), 100));
                out.put("mode", "countdown".equals(in.optString("mode"))
                        ? "countdown" : "up");
                out.put("startedAt", in.optLong("startedAt"));
                out.put("endedAt", Math.max(in.optLong("startedAt"),
                        in.optLong("endedAt")));
                out.put("seconds", Math.max(0, Math.min(7L * 24 * 3600,
                        in.optLong("seconds"))));
                out.put("status", "cancelled".equals(in.optString("status"))
                        ? "cancelled" : "done");
                out.put("checkpoints", sanitizeCheckpoints(in.optJSONArray("checkpoints")));
                timingsOut.put(out);
            }
        }
        root.put("timings", timingsOut);
        JSONObject activeOut = new JSONObject();
        JSONObject activeIn = parsed.optJSONObject("activeTimer");
        if (activeIn != null && activeIn.optLong("startedAt") > 0) {
            activeOut.put("mode", "countdown".equals(activeIn.optString("mode"))
                    ? "countdown" : "up");
            activeOut.put("title", cap(activeIn.optString("title", "专注"), 100));
            activeOut.put("startedAt", activeIn.optLong("startedAt"));
            activeOut.put("endsAt", Math.max(0, activeIn.optLong("endsAt")));
            activeOut.put("checkpoints",
                    sanitizeCheckpoints(activeIn.optJSONArray("checkpoints")));
            String notifyId = cap(activeIn.optString("notifyTimerId"), 64);
            if (!notifyId.isEmpty()) activeOut.put("notifyTimerId", notifyId);
        }
        root.put("activeTimer", activeOut);

        JSONArray habitsOut = new JSONArray();
        JSONArray habitsIn = parsed.optJSONArray("habits");
        if (habitsIn != null) {
            if (habitsIn.length() > 500) throw new Exception("习惯数量异常");
            for (int i = 0; i < habitsIn.length(); i++) {
                JSONObject in = habitsIn.optJSONObject(i);
                if (in == null || cap(in.optString("title"), 60).isEmpty()) continue;
                JSONObject out = new JSONObject();
                String id = cap(in.optString("id"), 64);
                out.put("id", id.isEmpty() ? Store.newId() : id);
                out.put("title", cap(in.optString("title"), 60));
                out.put("weeklyTarget", clamp(in.optInt("weeklyTarget", 7), 1, 7));
                JSONArray checksOut = new JSONArray();
                JSONArray checksIn = in.optJSONArray("checks");
                if (checksIn != null) {
                    if (checksIn.length() > 10000) throw new Exception("打卡记录数量异常");
                    java.util.Set<Long> seen = new java.util.HashSet<>();
                    for (int k = 0; k < checksIn.length(); k++) {
                        long d = checksIn.optLong(k);
                        if (d <= 0) continue;
                        long day = Store.startOfDay(d);
                        if (seen.add(day)) checksOut.put(day);
                    }
                }
                out.put("checks", checksOut);
                out.put("createdAt", in.optLong("createdAt", System.currentTimeMillis()));
                habitsOut.put(out);
            }
        }
        root.put("habits", habitsOut);
        JSONArray expensesOut = new JSONArray();
        JSONArray expensesIn = parsed.optJSONArray("expenses");
        if (expensesIn != null) {
            if (expensesIn.length() > 100000) throw new Exception("账目数量异常");
            for (int i = 0; i < expensesIn.length(); i++) {
                JSONObject in = expensesIn.optJSONObject(i);
                if (in == null || in.optLong("at") <= 0) continue;
                JSONObject out = new JSONObject();
                String id = cap(in.optString("id"), 64);
                out.put("id", id.isEmpty() ? Store.newId() : id);
                out.put("at", in.optLong("at"));
                out.put("kind", "income".equals(in.optString("kind")) ? "income" : "expense");
                out.put("cents", Math.max(0, Math.min(100000000L, in.optLong("cents"))));
                String cat = in.optString("category", "其他");
                boolean catOk = false;
                for (String c : Store.EXPENSE_CATEGORIES) if (c.equals(cat)) catOk = true;
                out.put("category", catOk ? cat : "其他");
                out.put("note", cap(in.optString("note"), 100));
                expensesOut.put(out);
            }
        }
        root.put("expenses", expensesOut);
        JSONArray countdownsOut = new JSONArray();
        JSONArray countdownsIn = parsed.optJSONArray("countdowns");
        if (countdownsIn != null) {
            if (countdownsIn.length() > 1000) throw new Exception("倒数日数量异常");
            for (int i = 0; i < countdownsIn.length(); i++) {
                JSONObject in = countdownsIn.optJSONObject(i);
                if (in == null || in.optLong("date") <= 0
                        || cap(in.optString("title"), 60).isEmpty()) continue;
                JSONObject out = new JSONObject();
                String id = cap(in.optString("id"), 64);
                out.put("id", id.isEmpty() ? Store.newId() : id);
                out.put("title", cap(in.optString("title"), 60));
                out.put("date", Store.startOfDay(in.optLong("date")));
                out.put("yearly", in.optBoolean("yearly"));
                out.put("pinned", in.optBoolean("pinned"));
                out.put("createdAt", in.optLong("createdAt", System.currentTimeMillis()));
                countdownsOut.put(out);
            }
        }
        root.put("countdowns", countdownsOut);
        JSONArray notesOut = new JSONArray();
        JSONArray notesIn = parsed.optJSONArray("notes");
        if (notesIn != null) {
            if (notesIn.length() > 20000) throw new Exception("想法记录数量异常");
            for (int i = 0; i < notesIn.length(); i++) {
                JSONObject in = notesIn.optJSONObject(i);
                if (in == null || cap(in.optString("text"), 1000).isEmpty()) continue;
                JSONObject out = new JSONObject();
                String id = cap(in.optString("id"), 64);
                out.put("id", id.isEmpty() ? Store.newId() : id);
                out.put("text", cap(in.optString("text"), 1000));
                out.put("at", Math.max(0, in.optLong("at")));
                out.put("done", in.optBoolean("done"));
                notesOut.put(out);
            }
        }
        root.put("notes", notesOut);
        JSONObject pomoOut = new JSONObject();
        JSONObject pomoIn = parsed.optJSONObject("activePomodoro");
        if (pomoIn != null && pomoIn.optLong("startedAt") > 0) {
            pomoOut.put("phase", "break".equals(pomoIn.optString("phase")) ? "break" : "focus");
            pomoOut.put("title", cap(pomoIn.optString("title", "专注"), 60));
            pomoOut.put("startedAt", pomoIn.optLong("startedAt"));
            pomoOut.put("endsAt", Math.max(0, pomoIn.optLong("endsAt")));
            pomoOut.put("cycle", clamp(pomoIn.optInt("cycle", 1), 1, 12));
            pomoOut.put("totalCycles", clamp(pomoIn.optInt("totalCycles", 4), 1, 12));
            pomoOut.put("focusMin", clamp(pomoIn.optInt("focusMin", 25), 5, 120));
            pomoOut.put("breakMin", clamp(pomoIn.optInt("breakMin", 5), 1, 60));
            String pomoNotifyId = cap(pomoIn.optString("notifyTimerId"), 64);
            if (!pomoNotifyId.isEmpty()) pomoOut.put("notifyTimerId", pomoNotifyId);
        }
        root.put("activePomodoro", pomoOut);

        // literature favourites / pushed / history (were dropped on import)
        root.put("poemFavs", sanitizeStringArray(
                parsed.optJSONArray("poemFavs"), 2000, 500));
        root.put("litFavs", sanitizeStringArray(
                parsed.optJSONArray("litFavs"), 2000, 500));
        root.put("poemPushed", sanitizeStringArray(
                parsed.optJSONArray("poemPushed"), 1000, 500));
        JSONArray poemHistOut = new JSONArray();
        JSONArray poemHistIn = parsed.optJSONArray("poemHistory");
        if (poemHistIn != null) {
            if (poemHistIn.length() > 10000) throw new Exception("诗词历史数量异常");
            for (int i = 0; i < poemHistIn.length(); i++) {
                JSONObject in = poemHistIn.optJSONObject(i);
                if (in == null || cap(in.optString("line"), 200).isEmpty()) continue;
                JSONObject out = new JSONObject();
                out.put("date", cap(in.optString("date"), 32));
                out.put("line", cap(in.optString("line"), 200));
                out.put("author", cap(in.optString("author"), 100));
                out.put("work", cap(in.optString("work"), 100));
                poemHistOut.put(out);
            }
        }
        root.put("poemHistory", poemHistOut);

        JSONObject settingsOut = new JSONObject();
        JSONObject settingsIn = parsed.optJSONObject("settings");
        if (settingsIn != null) {
            settingsOut.put("sound", settingsIn.optBoolean("sound", true));
            settingsOut.put("vibrate", settingsIn.optBoolean("vibrate", true));
            settingsOut.put("popup", settingsIn.optBoolean("popup", true));
            int snooze = settingsIn.optInt("snoozeMinutes", 10);
            settingsOut.put("snoozeMinutes", Store.snoozeMinutes(settingsIn));
            int advance = settingsIn.optInt("defaultAdvance", 0);
            settingsOut.put("defaultAdvance",
                    (advance == 5 || advance == 10 || advance == 30 || advance == 60)
                            ? advance : 0);
            settingsOut.put("weekStart", settingsIn.optInt("weekStart", 1) == 7 ? 7 : 1);
            String theme = settingsIn.optString("theme", "light");
            settingsOut.put("theme",
                    ("system".equals(theme) || "dark".equals(theme)) ? theme : "light");
            settingsOut.put("accent", clamp(settingsIn.optInt("accent", 0),
                    0, Store.ACCENTS.length - 1));
            JSONArray tagsOut = new JSONArray();
            JSONArray tagsIn = settingsIn.optJSONArray("timingTags");
            if (tagsIn != null) {
                for (int i = 0; i < tagsIn.length() && i < 12; i++) {
                    String t = cap(tagsIn.optString(i), 32);
                    if (!t.isEmpty()) tagsOut.put(t);
                }
            }
            settingsOut.put("timingTags", tagsOut);
            settingsOut.put("monthlyBudget", clamp(settingsIn.optInt("monthlyBudget", 0), 0, 10000000));
            settingsOut.put("pomoFocus", clamp(settingsIn.optInt("pomoFocus", 25), 5, 120));
            settingsOut.put("pomoBreak", clamp(settingsIn.optInt("pomoBreak", 5), 1, 60));
            settingsOut.put("pomoCycles", clamp(settingsIn.optInt("pomoCycles", 4), 1, 12));
            settingsOut.put("newPlanLeadMin", clamp(settingsIn.optInt("newPlanLeadMin", 5), 0, 120));
            settingsOut.put("todayFocusCount", clamp(settingsIn.optInt("todayFocusCount", 5), 3, 10));
            for (int i = 1; i <= 5; i++) {
                int def = new int[]{10, 25, 30, 45, 60}[i - 1];
                settingsOut.put("timerPreset" + i,
                        clamp(settingsIn.optInt("timerPreset" + i, def), 1, 240));
            }
            settingsOut.put("waterGoal", clamp(settingsIn.optInt("waterGoal", 8), 1, 20));
            settingsOut.put("sleepGoalX10", clamp(settingsIn.optInt("sleepGoalX10", 75), 40, 120));
            settingsOut.put("stepsGoal", clamp(settingsIn.optInt("stepsGoal", 8000), 1000, 30000));
            settingsOut.put("fontScale", clamp(settingsIn.optInt("fontScale", 100), 80, 120));
            settingsOut.put("animSpeed", clamp(settingsIn.optInt("animSpeed", 100), 50, 200));
            settingsOut.put("heatmapWeeks", clamp(settingsIn.optInt("heatmapWeeks", 12), 4, 26));
            settingsOut.put("widgetRefreshMin", clamp(settingsIn.optInt("widgetRefreshMin", 30), 5, 240));
            settingsOut.put("backupRemindDays", clamp(settingsIn.optInt("backupRemindDays", 30), 0, 365));
            settingsOut.put("testDelaySec", clamp(settingsIn.optInt("testDelaySec", 10), 3, 600));
            settingsOut.put("displayName", cap(settingsIn.optString("displayName", "jin"), 12));
            settingsOut.put("labelDo", cap(settingsIn.optString("labelDo", "现在去做"), 8));
            settingsOut.put("labelSnooze", cap(settingsIn.optString("labelSnooze", "晚点提醒我"), 8));
            settingsOut.put("labelSkip", cap(settingsIn.optString("labelSkip", "今天跳过"), 8));
            settingsOut.put("density", clamp(settingsIn.optInt("density", 100), 85, 115));
            settingsOut.put("cornerRadius",
                    clamp(settingsIn.optInt("cornerRadius", 100), 50, 150));
            settingsOut.put("devUnlocked", settingsIn.optBoolean("devUnlocked", false));
            settingsOut.put("lastBackupAt",
                    Math.max(0, settingsIn.optLong("lastBackupAt", 0)));
        }
        root.put("settings", settingsOut);
        dedupeImportedIds(root);
        return root;
    }

    /** String array with caps + de-duplication (favourites, pushed lists). */
    private JSONArray sanitizeStringArray(JSONArray in, int maxCount, int maxLen)
            throws Exception {
        JSONArray out = new JSONArray();
        if (in == null) return out;
        if (in.length() > maxCount) throw new Exception("记录数量异常");
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (int i = 0; i < in.length(); i++) {
            String v = cap(in.optString(i), maxLen);
            if (!v.isEmpty() && seen.add(v)) out.put(v);
        }
        return out;
    }

    /** Duplicate ids inside one imported array get a fresh id (first wins,
     *  so existing references keep pointing at the first record). */
    private void dedupeImportedIds(JSONObject root) {
        String[] keys = {"plans", "timers", "history", "health", "workouts",
                "courses", "diary", "timings", "habits", "expenses",
                "countdowns", "notes"};
        for (String key : keys) {
            JSONArray a = root.optJSONArray(key);
            if (a == null) continue;
            java.util.Set<String> seen = new java.util.HashSet<>();
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.optJSONObject(i);
                if (o == null) continue;
                String id = o.optString("id");
                if (id.isEmpty() || !seen.add(id)) {
                    try { o.put("id", Store.newId()); } catch (Exception ignored) {}
                    seen.add(o.optString("id"));
                }
            }
        }
    }

    private JSONArray sanitizeCheckpoints(JSONArray in) throws Exception {
        JSONArray out = new JSONArray();
        if (in == null) return out;
        for (int i = 0; i < in.length() && i < 1000; i++) {
            JSONObject cpIn = in.optJSONObject(i);
            if (cpIn == null || cpIn.optLong("at") <= 0) continue;
            JSONObject cp = new JSONObject();
            cp.put("at", cpIn.optLong("at"));
            cp.put("elapsedSec", Math.max(0, Math.min(7L * 24 * 3600,
                    cpIn.optLong("elapsedSec"))));
            cp.put("lapSec", Math.max(0, Math.min(7L * 24 * 3600,
                    cpIn.optLong("lapSec"))));
            out.put(cp);
        }
        return out;
    }

    private String cap(String value, int max) {
        if (value == null) return "";
        return value.length() > max ? value.substring(0, max) : value;
    }

    private int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    // ---------- calendar sync & share ----------

    private void syncToCalendar(JSONObject p) {
        try {
            long begin = p.optLong("due");
            Intent i = new Intent(Intent.ACTION_INSERT);
            i.setData(CalendarContract.Events.CONTENT_URI);
            i.putExtra(CalendarContract.Events.TITLE, p.optString("title"));
            i.putExtra(CalendarContract.Events.DESCRIPTION,
                    p.optString("note") + "\n（来自青悠记 · " + Store.repeatLabel(p) + "）");
            i.putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, begin);
            i.putExtra(CalendarContract.EXTRA_EVENT_END_TIME, begin + 3600_000L);
            i.putExtra(CalendarContract.Events.ALL_DAY, false);
            String r = p.optString("repeat", Store.R_ONCE);
            String rrule = null;
            if (Store.R_DAILY.equals(r)) rrule = "FREQ=DAILY";
            else if (Store.R_EVERYN.equals(r))
                rrule = "FREQ=DAILY;INTERVAL=" + Math.max(1, p.optInt("intervalDays", 3));
            else if (Store.R_MONTHLY.equals(r)) rrule = "FREQ=MONTHLY";
            else if (Store.R_WEEKLY.equals(r)) {
                JSONArray days = p.optJSONArray("weekdays");
                String[] codes = {"MO", "TU", "WE", "TH", "FR", "SA", "SU"};
                StringBuilder sb = new StringBuilder("FREQ=WEEKLY;BYDAY=");
                if (days != null) {
                    for (int k = 0; k < days.length(); k++) {
                        if (k > 0) sb.append(",");
                        int d = days.optInt(k);
                        if (d >= 1 && d <= 7) sb.append(codes[d - 1]);
                    }
                }
                rrule = sb.toString();
            }
            if (rrule != null) i.putExtra(CalendarContract.Events.RRULE, rrule);
            startActivity(i);
        } catch (Exception e) {
            toast("无法打开系统日历");
        }
    }

    private void sharePlan(JSONObject p) {
        String text = "【青悠记规划】" + p.optString("title") + "\n"
                + "时间：" + Store.fmtDateTime(p.optLong("due")) + "（" + Store.repeatLabel(p) + "）\n"
                + "分类：" + p.optString("category", "其他")
                + (p.optString("note").isEmpty() ? "" : "\n备注：" + p.optString("note"));
        Intent i = new Intent(Intent.ACTION_SEND);
        i.setType("text/plain");
        i.putExtra(Intent.EXTRA_TEXT, text);
        try {
            startActivity(Intent.createChooser(i, "分享到钉钉 / 微信等"));
        } catch (Exception e) {
            toast("无法打开分享");
        }
    }


    /** Delete obj from arr, save+render, offer 6s undo restoring at same index. */
    private void deleteWithUndo(final JSONObject root, final JSONArray arr,
                                final JSONObject obj, final Runnable after) {
        int idx = -1;
        for (int i = 0; i < arr.length(); i++) {
            if (obj.optString("id").equals(arr.optJSONObject(i) == null ? ""
                    : arr.optJSONObject(i).optString("id"))) { idx = i; break; }
        }
        final int at = idx;
        Store.removeById(arr, obj.optString("id"));
        if (after != null) after.run();
        saveAndRender(root);
        final Dialog dialog = bottomSheet();
        LinearLayout sheet = sheetLayout(dialog);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        String name = obj.optString("title");
        if (name.isEmpty()) name = obj.optString("text");
        TextView t = tv("已删除" + (name.isEmpty() ? "" : "「" + name + "」"), 15, INK, false);
        row.addView(t, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView undo = tv("撤销", 15.5f, TEAL_DEEP, true);
        undo.setPadding(dp(16), dp(10), dp(16), dp(10));
        undo.setMinHeight(dp(48));
        undo.setGravity(Gravity.CENTER);
        undo.setBackground(ripple(rounded(SOFT, dp(18), 0), accentAlpha(0x22)));
        feedback(undo);
        undo.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                try {
                    JSONArray cur = arr;
                    if (Store.findById(cur, obj.optString("id")) == null) {
                        JSONArray out = new JSONArray();
                        int insertAt = at < 0 ? cur.length() : Math.min(at, cur.length());
                        for (int i = 0; i < cur.length(); i++) {
                            if (i == insertAt) out.put(obj);
                            out.put(cur.optJSONObject(i));
                        }
                        if (insertAt >= cur.length()) out.put(obj);
                        // replace contents in place (arr is the live array in root)
                        while (cur.length() > 0) cur.remove(0);
                        for (int i = 0; i < out.length(); i++) cur.put(out.optJSONObject(i));
                    }
                } catch (Exception ignored) {}
                if (after != null) after.run();
                dialog.dismiss();
                toast("已恢复");
                saveAndRender(root);
            }
        });
        row.addView(undo);
        sheet.addView(row);
        showSheet(dialog, sheet);
        new android.os.Handler(android.os.Looper.getMainLooper())
                .postDelayed(new Runnable() {
                    @Override public void run() {
                        if (dialog.isShowing()) dialog.dismiss();
                    }
                }, 6000);
    }

    private void scrollFormIntoView(final View form) {
        form.post(new Runnable() {
            @Override public void run() {
                if (pageScroll != null) pageScroll.smoothScrollTo(0, form.getTop());
            }
        });
    }

    private void confirmDeletePlan(final JSONObject p) {
        final Dialog dialog = bottomSheet();
        LinearLayout sheet = sheetLayout(dialog);
        TextView title = tv("删除这条规划？", 18, INK, true);
        title.setPadding(dp(4), dp(2), dp(4), dp(4));
        sheet.addView(title);
        TextView sub = tv("「" + p.optString("title") + "」将被删除，历史记录会保留。",
                14, MUTED, false);
        sub.setPadding(dp(4), 0, dp(4), dp(16));
        sheet.addView(sub);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.addView(pillButton(0, "取消", false, new View.OnClickListener() {
            @Override public void onClick(View v) { dialog.dismiss(); }
        }));
        View gap = new View(this);
        row.addView(gap, new LinearLayout.LayoutParams(dp(12), 1));
        // destructive pill
        LinearLayout del = new LinearLayout(this);
        del.setOrientation(LinearLayout.HORIZONTAL);
        del.setGravity(Gravity.CENTER);
        del.setPadding(dp(18), dp(13), dp(18), dp(13));
        del.setBackground(ripple(rounded(darkMode ? RED : RED_TEXT, dp(26), 0), 0x33FFFFFF));
        TextView dt = tv("删除", 15, Color.WHITE, true);
        dt.setPadding(0, 0, 0, 0);
        del.addView(dt);
        del.setLayoutParams(new LinearLayout.LayoutParams(0, dp(48), 1f));
        del.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                final JSONObject root = Store.load(MainActivity.this);
                dialog.dismiss();
                deleteWithUndo(root, Store.plans(root), p, new Runnable() {
                    @Override public void run() {
                        if (Store.findPlan(root, p.optString("id")) != null) {
                            Scheduler.schedulePlan(MainActivity.this, p);
                        } else {
                            Scheduler.cancelPlan(MainActivity.this, p.optString("id"));
                        }
                        WidgetProvider.updateAll(MainActivity.this);
                    }
                });
            }
        });
        row.addView(del);
        sheet.addView(row);
        showSheet(dialog, sheet);
    }

    private void showUndoDelete(final JSONObject snapshot) {
        if (snapshot == null) { toast("已删除"); return; }
        final Dialog dialog = bottomSheet();
        LinearLayout sheet = sheetLayout(dialog);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView t = tv("已删除「" + snapshot.optString("title") + "」", 15, INK, false);
        row.addView(t, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView undo = tv("撤销", 15.5f, TEAL_DEEP, true);
        undo.setPadding(dp(16), dp(10), dp(16), dp(10));
        undo.setMinHeight(dp(48));
        undo.setGravity(Gravity.CENTER);
        undo.setBackground(ripple(rounded(SOFT, dp(18), 0), accentAlpha(0x22)));
        feedback(undo);
        undo.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                JSONObject root = Store.load(MainActivity.this);
                if (Store.findPlan(root, snapshot.optString("id")) == null) {
                    Store.plans(root).put(snapshot);
                    Store.save(MainActivity.this, root);
                    Scheduler.schedulePlan(MainActivity.this, snapshot);
                    WidgetProvider.updateAll(MainActivity.this);
                }
                dialog.dismiss();
                toast("已恢复");
                render(); // delete-undo restore (not a completion path)
            }
        });
        row.addView(undo);
        sheet.addView(row);
        showSheet(dialog, sheet);
        new android.os.Handler(android.os.Looper.getMainLooper())
                .postDelayed(new Runnable() {
                    @Override public void run() {
                        if (dialog.isShowing()) dialog.dismiss();
                    }
                }, 6000);
    }

    // ---------- plan editor (modern grouped-card form) ----------

    private void showPlanEditor(final JSONObject existing) {
        showPlanEditor(existing, 0L);
    }

    private void showPlanEditor(final JSONObject existing, final long presetDayMillis) {
        final boolean isNew = existing == null;
        final Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout rootLayout = new LinearLayout(this);
        rootLayout.setOrientation(LinearLayout.VERTICAL);
        rootLayout.setBackgroundColor(BG);

        // header: close + title
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(16), dp(16), dp(20), dp(8));
        FrameLayout close = new FrameLayout(this);
        close.setBackground(ripple(rounded(CARD, dp(16), LINE), accentAlpha(0x1A)));
        close.setElevation(0);
        ImageView closeIcon = icon(R.drawable.ic_close, INK, 18);
        FrameLayout.LayoutParams ciLp = new FrameLayout.LayoutParams(dp(18), dp(18));
        ciLp.gravity = Gravity.CENTER;
        close.addView(closeIcon, ciLp);
        feedback(close);
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { dialog.dismiss(); }
        });
        header.addView(close, new LinearLayout.LayoutParams(dp(48), dp(48)));
        TextView headerTitle = tv(isNew ? "新建规划" : "编辑规划", 21, INK, true);
        headerTitle.setPadding(dp(14), 0, 0, 0);
        header.addView(headerTitle);
        rootLayout.addView(header);

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        int editorSide = isLandscape() ? dp(72) : dp(20);
        form.setPadding(editorSide, dp(8), editorSide, dp(24));
        scroll.addView(form);
        rootLayout.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // state
        final String[] selCategory = {isNew ? "生活" : existing.optString("category", "生活")};
        final String[] selPriority = {isNew ? "普通" : existing.optString("priority", "普通")};
        final String[] selRepeat = {isNew ? Store.R_ONCE
                : existing.optString("repeat", Store.R_ONCE)};
        final int[] selInterval = {isNew ? 3 : Math.max(1, existing.optInt("intervalDays", 3))};
        final boolean[] customRepeat = {!isNew && Store.R_EVERYN.equals(selRepeat[0])
                && selInterval[0] > 5};
        final int[] selAdvance = {isNew
                ? Store.defaultAdvance(Store.settings(this))
                : existing.optInt("advanceMinutes", 0)};
        final int[] selSnooze = {isNew
                ? Store.snoozeMinutes(Store.settings(this))
                : Store.planSnooze(existing)};
        final boolean wasSkipped = !isNew && Store.isSkippedState(existing);
        final long oldDue = isNew ? 0 : existing.optLong("due");
        final Set<Integer> selWeekdays = new HashSet<>();
        if (!isNew) {
            JSONArray days = existing.optJSONArray("weekdays");
            if (days != null) for (int i = 0; i < days.length(); i++) selWeekdays.add(days.optInt(i));
        }
        if (selWeekdays.isEmpty()) selWeekdays.add(Store.dowMon1(Calendar.getInstance()));

        // card 1: title + note + category
        LinearLayout card1 = formCard();
        card1.addView(formLabel("规划标题"));
        final EditText titleInput = modernInput("如：写小说 / 运动 / 交材料",
                isNew ? "" : existing.optString("title"), 17, true);
        card1.addView(titleInput);
        card1.addView(formDivider());
        card1.addView(formLabel("备注"));
        final EditText noteInput = modernInput("补充说明（可选）",
                isNew ? "" : existing.optString("note"), 15, false);
        noteInput.setMinLines(1);
        card1.addView(noteInput);
        card1.addView(formDivider());
        card1.addView(formLabel("分类"));
        final LinearLayout catRow1 = chipRow();
        final LinearLayout catRow2 = chipRow();
        final List<TextView> catChips = new ArrayList<>();
        for (int i = 0; i < Store.CATEGORIES.length; i++) {
            final String cat = Store.CATEGORIES[i];
            TextView chip = selectChip(cat, cat.equals(selCategory[0]));
            catChips.add(chip);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    selCategory[0] = cat;
                    for (int k = 0; k < catChips.size(); k++) {
                        styleSelectChip(catChips.get(k),
                                Store.CATEGORIES[k].equals(selCategory[0]));
                    }
                }
            });
            (i < 3 ? catRow1 : catRow2).addView(chip, chipLp());
        }
        card1.addView(catRow1);
        card1.addView(catRow2);
        form.addView(card1);

        // card 2: date/time + repeat + advance
        LinearLayout card2 = formCard();
        card2.addView(formLabel("提醒时间"));
        final Calendar dueCal = Calendar.getInstance();
        if (!isNew) {
            dueCal.setTimeInMillis(existing.optLong("due"));
        } else if (presetDayMillis > 0
                && !Store.sameDay(presetDayMillis, System.currentTimeMillis())) {
            // created from a calendar day: that date at 09:00 (past day -> now+5)
            dueCal.setTimeInMillis(presetDayMillis);
            dueCal.set(Calendar.HOUR_OF_DAY, 9);
            dueCal.set(Calendar.MINUTE, 0);
            dueCal.set(Calendar.SECOND, 0);
            dueCal.set(Calendar.MILLISECOND, 0);
            if (dueCal.getTimeInMillis() <= System.currentTimeMillis()) {
                dueCal.setTimeInMillis(System.currentTimeMillis()
                        + Store.paramInt(Store.settings(Store.load(this)), "newPlanLeadMin", 5, 0, 120) * 60000L);
                dueCal.set(Calendar.SECOND, 0);
                dueCal.set(Calendar.MILLISECOND, 0);
            }
        } else {
            // new plan (or from today's calendar cell): current time + 5 minutes
            dueCal.setTimeInMillis(System.currentTimeMillis()
                        + Store.paramInt(Store.settings(Store.load(this)), "newPlanLeadMin", 5, 0, 120) * 60000L);
            dueCal.set(Calendar.SECOND, 0);
            dueCal.set(Calendar.MILLISECOND, 0);
        }
        LinearLayout dateRow = new LinearLayout(this);
        dateRow.setOrientation(LinearLayout.HORIZONTAL);
        final LinearLayout datePill = pillField(R.drawable.ic_calendar, "");
        final LinearLayout timePill = pillField(R.drawable.ic_clock, "");
        final TextView dateText = (TextView) datePill.getChildAt(1);
        final TextView timeText = (TextView) timePill.getChildAt(1);
        final Runnable refreshDate = new Runnable() {
            @Override public void run() {
                Calendar nowCal = Calendar.getInstance();
                String dateLabel = dueCal.get(Calendar.YEAR) == nowCal.get(Calendar.YEAR)
                        ? (dueCal.get(Calendar.MONTH) + 1) + "月"
                        + dueCal.get(Calendar.DAY_OF_MONTH) + "日"
                        : Store.fmtDate(dueCal.getTimeInMillis());
                dateText.setText(dateLabel + " " + Store.weekdayName(Store.dowMon1(dueCal)));
                timeText.setText(Store.fmtTime(dueCal.getTimeInMillis()));
            }
        };
        refreshDate.run();
        datePill.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                showDateSheet("选择日期", dueCal.getTimeInMillis(),
                        new DatePickCallback() {
                            @Override public void onDate(long dayStartMillis) {
                                Calendar picked = Store.cal(dayStartMillis);
                                dueCal.set(Calendar.YEAR, picked.get(Calendar.YEAR));
                                dueCal.set(Calendar.MONTH, picked.get(Calendar.MONTH));
                                dueCal.set(Calendar.DAY_OF_MONTH,
                                        picked.get(Calendar.DAY_OF_MONTH));
                                refreshDate.run();
                            }
                        });
            }
        });
        timePill.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                showTimeSheet("选择时间", dueCal.get(Calendar.HOUR_OF_DAY),
                        dueCal.get(Calendar.MINUTE), null, dueCal.getTimeInMillis(),
                        null, new DateTimePickCallback() {
                            @Override public void onDateTime(long millis) {
                                dueCal.setTimeInMillis(millis);
                                refreshDate.run();
                            }
                        });
            }
        });
        LinearLayout.LayoutParams dateLp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1.5f);
        dateLp.setMargins(0, 0, dp(10), 0);
        dateRow.addView(datePill, dateLp);
        dateRow.addView(timePill, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        card2.addView(dateRow);

        card2.addView(formDivider());
        card2.addView(formLabel("重复"));
        // presets up to 每5天, then 自定义… (任意天数 / 每周选星期 / 每月)
        final String[] repeatLabels = {"仅一次", "每天", "每2天", "每3天",
                "每4天", "每5天", "每周", "每月"};
        final String[] repeatValues = {Store.R_ONCE, Store.R_DAILY, Store.R_EVERYN,
                Store.R_EVERYN, Store.R_EVERYN, Store.R_EVERYN,
                Store.R_WEEKLY, Store.R_MONTHLY};
        final int[] repeatPresetDays = {0, 0, 2, 3, 4, 5, 0, 0};
        final LinearLayout repeatRow1 = chipRow();
        final LinearLayout repeatRow2 = chipRow();
        final LinearLayout repeatRow3 = chipRow();
        final List<TextView> repeatChips = new ArrayList<>();
        final TextView customChip = selectChip("自定义…", customRepeat[0]);
        final TextView repeatSummary = tv("", 13, MUTED, false);
        repeatSummary.setPadding(dp(4), dp(10), dp(4), 0);
        final Runnable[] refreshRepeatRef = new Runnable[1];

        // weekday circles (visible for weekly)
        final LinearLayout weekdayWrap = new LinearLayout(this);
        weekdayWrap.setOrientation(LinearLayout.HORIZONTAL);
        weekdayWrap.setPadding(0, dp(12), 0, 0);
        String[] wkShort = {"一", "二", "三", "四", "五", "六", "日"};
        final List<TextView> weekdayViews = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            final int day = i + 1;
            TextView circle = tv(wkShort[i], 14, INK, true);
            circle.setGravity(Gravity.CENTER);
            circle.setPadding(0, 0, 0, 0);
            weekdayViews.add(circle);
            FrameLayout holder = new FrameLayout(this);
            FrameLayout.LayoutParams cLp = new FrameLayout.LayoutParams(dp(40), dp(40));
            cLp.gravity = Gravity.CENTER;
            holder.addView(circle, cLp);
            feedback(holder);
            holder.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (selWeekdays.contains(day)) selWeekdays.remove(day);
                    else selWeekdays.add(day);
                    for (int k = 0; k < 7; k++) {
                        styleWeekday(weekdayViews.get(k), selWeekdays.contains(k + 1));
                    }
                    if (refreshRepeatRef[0] != null) refreshRepeatRef[0].run();
                }
            });
            weekdayWrap.addView(holder, new LinearLayout.LayoutParams(0, dp(48), 1f));
        }
        for (int k = 0; k < 7; k++) styleWeekday(weekdayViews.get(k), selWeekdays.contains(k + 1));

        refreshRepeatRef[0] = new Runnable() {
            @Override public void run() {
                for (int i = 0; i < repeatChips.size(); i++) {
                    boolean selected = !customRepeat[0]
                            && repeatValues[i].equals(selRepeat[0])
                            && (!Store.R_EVERYN.equals(selRepeat[0])
                            || repeatPresetDays[i] == selInterval[0]);
                    styleSelectChip(repeatChips.get(i), selected);
                }
                styleSelectChip(customChip, customRepeat[0]);
                customChip.setText(customRepeat[0]
                        && Store.R_EVERYN.equals(selRepeat[0])
                        ? "每" + selInterval[0] + "天 · 自定义" : "自定义…");
                weekdayWrap.setVisibility(Store.R_WEEKLY.equals(selRepeat[0])
                        ? View.VISIBLE : View.GONE);
                String summary;
                if (Store.R_ONCE.equals(selRepeat[0])) summary = "只提醒这一次";
                else if (Store.R_DAILY.equals(selRepeat[0])) summary = "每天同一时间提醒";
                else if (Store.R_EVERYN.equals(selRepeat[0])) {
                    summary = "每 " + selInterval[0] + " 天提醒一次";
                } else if (Store.R_MONTHLY.equals(selRepeat[0])) {
                    summary = "每月同一天提醒";
                } else {
                    StringBuilder sb = new StringBuilder("每周");
                    boolean first = true;
                    for (int d = 1; d <= 7; d++) {
                        if (!selWeekdays.contains(d)) continue;
                        if (!first) sb.append("、");
                        first = false;
                        sb.append(Store.weekdayName(d));
                    }
                    summary = selWeekdays.isEmpty() ? "请选择每周哪几天" : sb.toString() + "提醒";
                }
                repeatSummary.setText("当前：" + summary);
            }
        };
        for (int i = 0; i < repeatLabels.length; i++) {
            final int idx = i;
            TextView chip = selectChip(repeatLabels[i], false);
            repeatChips.add(chip);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    customRepeat[0] = false;
                    selRepeat[0] = repeatValues[idx];
                    if (repeatPresetDays[idx] > 0) selInterval[0] = repeatPresetDays[idx];
                    refreshRepeatRef[0].run();
                }
            });
            (i < 4 ? repeatRow1 : repeatRow2).addView(chip, chipLp());
        }
        customChip.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                showCustomRepeatSheet(selRepeat[0], selInterval[0], selWeekdays,
                        dueCal.get(Calendar.DAY_OF_MONTH),
                        new CustomRepeatCallback() {
                            @Override public void onCustom(String repeat, int intervalDays,
                                                           Set<Integer> weekdays) {
                                selRepeat[0] = repeat;
                                selInterval[0] = intervalDays;
                                selWeekdays.clear();
                                selWeekdays.addAll(weekdays);
                                customRepeat[0] = true;
                                for (int k = 0; k < 7; k++) {
                                    styleWeekday(weekdayViews.get(k),
                                            selWeekdays.contains(k + 1));
                                }
                                refreshRepeatRef[0].run();
                            }
                        });
            }
        });
        repeatRow3.addView(customChip, chipLp());
        card2.addView(repeatRow1);
        card2.addView(repeatRow2);
        card2.addView(repeatRow3);
        card2.addView(weekdayWrap);
        card2.addView(repeatSummary);
        refreshRepeatRef[0].run();

        card2.addView(formDivider());
        card2.addView(formLabel("提醒"));
        final String[] advanceLabels = {"不提前", "5分", "10分", "30分", "1小时"};
        final int[] advanceValues = {0, 5, 10, 30, 60};
        LinearLayout advanceRow = chipRow();
        final List<TextView> advanceChips = new ArrayList<>();
        for (int i = 0; i < advanceLabels.length; i++) {
            final int value = advanceValues[i];
            TextView chip = selectChip(advanceLabels[i], value == selAdvance[0]);
            advanceChips.add(chip);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    selAdvance[0] = value;
                    for (int k = 0; k < advanceChips.size(); k++) {
                        styleSelectChip(advanceChips.get(k), advanceValues[k] == selAdvance[0]);
                    }
                }
            });
            advanceRow.addView(chip, chipLp());
        }
        card2.addView(advanceRow);

        card2.addView(formDivider());
        card2.addView(formLabel("晚点间隔（点「" + lblSnooze + "」后）"));
        final int[] snoozeValues = {5, 10, 15, 30, 60};
        final String[] snoozeLabels = {"5分", "10分", "15分", "30分", "60分"};
        LinearLayout snoozeRow = chipRow();
        final List<TextView> snoozeChips = new ArrayList<>();
        final EditText snoozeCustom = modernInput("自定义分钟数，如 45",
                containsInt(snoozeValues, selSnooze[0]) ? "" : String.valueOf(selSnooze[0]),
                15, false);
        snoozeCustom.setInputType(InputType.TYPE_CLASS_NUMBER);
        snoozeCustom.setPadding(dp(16), dp(13), dp(16), dp(13));
        for (int i = 0; i < snoozeValues.length; i++) {
            final int value = snoozeValues[i];
            TextView chip = selectChip(snoozeLabels[i], value == selSnooze[0]);
            snoozeChips.add(chip);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    selSnooze[0] = value;
                    snoozeCustom.setText("");
                    for (int k = 0; k < snoozeChips.size(); k++) {
                        styleSelectChip(snoozeChips.get(k), snoozeValues[k] == selSnooze[0]);
                    }
                }
            });
            snoozeRow.addView(chip, chipLp());
        }
        card2.addView(snoozeRow);
        LinearLayout.LayoutParams snoozeCustomLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        snoozeCustomLp.setMargins(0, dp(10), 0, 0);
        snoozeCustom.setLayoutParams(snoozeCustomLp);
        card2.addView(snoozeCustom);

        card2.addView(formDivider());
        card2.addView(formLabel("优先级"));
        LinearLayout priorityRow = chipRow();
        final String[] priorities = {"普通", "重要"};
        final List<TextView> priorityChips = new ArrayList<>();
        for (int i = 0; i < priorities.length; i++) {
            final String value = priorities[i];
            TextView chip = selectChip(value, value.equals(selPriority[0]));
            priorityChips.add(chip);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    selPriority[0] = value;
                    for (int k = 0; k < priorityChips.size(); k++) {
                        styleSelectChip(priorityChips.get(k),
                                priorities[k].equals(selPriority[0]));
                    }
                }
            });
            priorityRow.addView(chip, chipLp());
        }
        card2.addView(priorityRow);
        form.addView(card2);

        // card 3: subtasks dynamic rows
        LinearLayout card3 = formCard();
        card3.addView(formLabel("子任务清单"));
        final LinearLayout subtaskList = new LinearLayout(this);
        subtaskList.setOrientation(LinearLayout.VERTICAL);
        card3.addView(subtaskList);
        final List<EditText> subtaskInputs = new ArrayList<>();
        if (!isNew) {
            JSONArray subs = existing.optJSONArray("subtasks");
            if (subs != null) {
                for (int i = 0; i < subs.length(); i++) {
                    JSONObject s = subs.optJSONObject(i);
                    if (s != null) addSubtaskRow(subtaskList, subtaskInputs, s.optString("text"));
                }
            }
        }
        LinearLayout addSub = new LinearLayout(this);
        addSub.setOrientation(LinearLayout.HORIZONTAL);
        addSub.setGravity(Gravity.CENTER_VERTICAL);
        addSub.setPadding(dp(2), dp(12), 0, dp(2));
        ImageView addIcon = icon(R.drawable.ic_plus, TEAL, 17);
        addSub.addView(addIcon, new LinearLayout.LayoutParams(dp(17), dp(17)));
        TextView addText = tv("添加子任务", 14.5f, TEAL_DEEP, true);
        addText.setPadding(dp(8), 0, 0, 0);
        addSub.addView(addText);
        addSub.setBackground(ripple(rounded(0x00000000, dp(12), 0), accentAlpha(0x14)));
        feedback(addSub);
        addSub.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                EditText input = addSubtaskRow(subtaskList, subtaskInputs, "");
                input.requestFocus();
            }
        });
        card3.addView(addSub);
        form.addView(card3);

        // sticky bottom save
        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        bottom.setPadding(editorSide, dp(10), editorSide, dp(20));
        bottom.setBackgroundColor(BG);
        LinearLayout save = new LinearLayout(this);
        save.setOrientation(LinearLayout.HORIZONTAL);
        save.setGravity(Gravity.CENTER);
        save.setPadding(0, dp(16), 0, dp(16));
        save.setBackground(ripple(rounded(ACCENT_FILL, dp(14), 0), 0x33FFFFFF));
        save.setElevation(0);
        ImageView saveIcon = icon(R.drawable.ic_check, ON_ACCENT, 19);
        save.addView(saveIcon, new LinearLayout.LayoutParams(dp(19), dp(19)));
        TextView saveText = tv(isNew ? "保存规划" : "保存修改", 16.5f, ON_ACCENT, true);
        saveText.setPadding(dp(8), 0, 0, 0);
        save.addView(saveText);
        bottom.addView(save, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        rootLayout.addView(bottom);

        feedback(save);
        save.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String title = titleInput.getText().toString().trim();
                if (title.isEmpty()) {
                    toast("请先写规划标题");
                    titleInput.requestFocus();
                    return;
                }
                if (Store.R_WEEKLY.equals(selRepeat[0]) && selWeekdays.isEmpty()) {
                    toast("请选择每周哪几天");
                    return;
                }
                String snoozeCustomText = snoozeCustom.getText().toString().trim();
                if (!snoozeCustomText.isEmpty()) {
                    try {
                        selSnooze[0] = Integer.parseInt(snoozeCustomText);
                    } catch (Exception e) {
                        toast("晚点间隔请填写正确的分钟数");
                        return;
                    }
                }
                if (selSnooze[0] < 1) selSnooze[0] = 1;
                if (selSnooze[0] > 1440) selSnooze[0] = 1440;
                JSONArray weekdays = new JSONArray();
                for (int d = 1; d <= 7; d++) if (selWeekdays.contains(d)) weekdays.put(d);
                long due = dueCal.getTimeInMillis();
                JSONObject root = Store.load(MainActivity.this);
                JSONObject plan;
                if (isNew) {
                    plan = new JSONObject();
                    try { plan.put("id", Store.newId()); } catch (Exception ignored) {}
                    Store.plans(root).put(plan);
                } else {
                    plan = Store.findPlan(root, existing.optString("id"));
                    if (plan == null) { dialog.dismiss(); return; }
                }
                try {
                    plan.put("title", title);
                    plan.put("note", noteInput.getText().toString().trim());
                    plan.put("category", selCategory[0]);
                    plan.put("priority", selPriority[0]);
                    plan.put("repeat", selRepeat[0]);
                    plan.put("intervalDays", selInterval[0]);
                    plan.put("weekdays", weekdays);
                    plan.put("advanceMinutes", selAdvance[0]);
                    plan.put("snoozeMinutes", selSnooze[0]);
                    plan.remove("state");
                    plan.remove("snoozedUntil");
                    plan.remove("noFireForDue");
                    Map<String, Boolean> oldDone = new HashMap<>();
                    JSONArray oldSubs = plan.optJSONArray("subtasks");
                    if (oldSubs != null) {
                        for (int i = 0; i < oldSubs.length(); i++) {
                            JSONObject s = oldSubs.optJSONObject(i);
                            if (s != null) oldDone.put(s.optString("text"), s.optBoolean("done"));
                        }
                    }
                    JSONArray subs = new JSONArray();
                    for (EditText input : subtaskInputs) {
                        String t = input.getText().toString().trim();
                        if (t.isEmpty()) continue;
                        JSONObject s = new JSONObject();
                        s.put("text", t);
                        Boolean done = oldDone.get(t);
                        s.put("done", done != null && done);
                        subs.put(s);
                    }
                    plan.put("subtasks", subs);
                    plan.put("due", due);
                    if (!Store.R_ONCE.equals(selRepeat[0]) && due <= System.currentTimeMillis()
                            && !Store.sameDay(due, System.currentTimeMillis())) {
                        long next = Store.nextOccurrence(plan, System.currentTimeMillis());
                        if (next > 0) plan.put("due", next);
                    }
                    if (!plan.has("createdAt")) plan.put("createdAt", System.currentTimeMillis());
                } catch (Exception ignored) {}
                if (wasSkipped) {
                    JSONObject skippedEntry = Store.findHistory(root,
                            plan.optString("id"), oldDue, "plan");
                    if (skippedEntry != null) {
                        Store.removeById(Store.history(root), skippedEntry.optString("id"));
                    }
                }
                Store.save(MainActivity.this, root);
                Scheduler.cancelAlarm(MainActivity.this, "plan",
                        plan.optString("id"), "snooze");
                Scheduler.schedulePlan(MainActivity.this, plan);
                WidgetProvider.updateAll(MainActivity.this);
                toast("已保存");
                dialog.dismiss();
                if (isNew) {
                    long dueDay = Store.startOfDay(plan.optLong("due"));
                    schedDay = dueDay == Store.startOfDay(System.currentTimeMillis())
                            ? 0 : dueDay;
                    // Force re-render even when already on the today tab:
                    // switchTab(0) early-returns there, which left the new
                    // plan invisible in 今天安排 until leaving the page.
                    if (currentTab != 0) previousTab = currentTab;
                    currentTab = 0;
                    render();
                    if (pageScroll != null) pageScroll.smoothScrollTo(0, 0);
                } else {
                    render();
                }
            }
        });

        dialog.setContentView(rootLayout);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT);
            window.setBackgroundDrawableResource(android.R.color.transparent);
        }
        dialog.show();
    }

    private EditText addSubtaskRow(final LinearLayout list, final List<EditText> inputs,
                                   String value) {
        final LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(4), 0, dp(4));
        View dot = new View(this);
        GradientDrawable dd = new GradientDrawable();
        dd.setShape(GradientDrawable.OVAL);
        dd.setColor(CARD);
        dd.setStroke(dp(1) + 1, LINE);
        dot.setBackground(dd);
        row.addView(dot, new LinearLayout.LayoutParams(dp(20), dp(20)));
        final EditText input = modernInput("子任务内容", value, 15, false);
        input.setPadding(dp(14), dp(10), dp(10), dp(10));
        row.addView(input, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        FrameLayout remove = new FrameLayout(this);
        remove.setContentDescription("删除子任务");
        FrameLayout removeCircle = new FrameLayout(this);
        removeCircle.setBackground(rounded(SOFT2, dp(15), 0));
        FrameLayout.LayoutParams rcLp = new FrameLayout.LayoutParams(dp(30), dp(30));
        rcLp.gravity = Gravity.CENTER;
        remove.addView(removeCircle, rcLp);
        ImageView removeIcon = icon(R.drawable.ic_close, FAINT, 14);
        FrameLayout.LayoutParams riLp = new FrameLayout.LayoutParams(dp(14), dp(14));
        riLp.gravity = Gravity.CENTER;
        remove.addView(removeIcon, riLp);
        feedback(remove);
        remove.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                list.removeView(row);
                inputs.remove(input);
            }
        });
        row.addView(remove, new LinearLayout.LayoutParams(dp(48), dp(48)));
        list.addView(row);
        inputs.add(input);
        return input;
    }

    // ---------- short timer dialog (modern sheet) ----------

    private void showTimerDialog(String presetTitle, int presetMinutes) {
        final Dialog dialog = bottomSheet();
        LinearLayout sheet = sheetLayout(dialog);

        TextView title = tv("快捷提醒", 19, INK, true);
        title.setPadding(dp(4), dp(2), dp(4), dp(14));
        sheet.addView(title);

        sheet.addView(formLabel("提醒内容"));
        final EditText titleInput = modernInput("如：喝水 / 起来活动",
                presetTitle == null ? "" : presetTitle, 16, true);
        
        sheet.addView(titleInput);

        sheet.addView(formLabel("多久后提醒"));
        final int[] selMinutes = {presetMinutes > 0 ? presetMinutes : 30};
        final int[] minuteOptions = {15, 30, 60, 120, 180};
        final String[] minuteLabels = {"15分", "30分", "1小时", "2小时", "3小时"};
        LinearLayout minuteRow = chipRow();
        final List<TextView> minuteChips = new ArrayList<>();
        final EditText customInput = modernInput("自定义分钟数，如 45",
                presetMinutes > 0 && !containsInt(minuteOptions, presetMinutes)
                        ? String.valueOf(presetMinutes) : "", 15, false);
        customInput.setInputType(InputType.TYPE_CLASS_NUMBER);
        
        for (int i = 0; i < minuteOptions.length; i++) {
            final int value = minuteOptions[i];
            TextView chip = selectChip(minuteLabels[i], value == selMinutes[0]);
            minuteChips.add(chip);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    selMinutes[0] = value;
                    customInput.setText("");
                    for (int k = 0; k < minuteChips.size(); k++) {
                        styleSelectChip(minuteChips.get(k), minuteOptions[k] == selMinutes[0]);
                    }
                }
            });
            minuteRow.addView(chip, chipLp());
        }
        sheet.addView(minuteRow);
        LinearLayout.LayoutParams customLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        customLp.setMargins(0, dp(10), 0, 0);
        customInput.setLayoutParams(customLp);
        sheet.addView(customInput);

        sheet.addView(formLabel("晚点间隔（点「" + lblSnooze + "」后）"));
        final int[] selTimerSnooze = {Store.snoozeMinutes(Store.settings(this))};
        final int[] timerSnoozeValues = {5, 10, 30, 60};
        final String[] timerSnoozeLabels = {"5分", "10分", "30分", "60分"};
        LinearLayout timerSnoozeRow = chipRow();
        final List<TextView> timerSnoozeChips = new ArrayList<>();
        for (int i = 0; i < timerSnoozeValues.length; i++) {
            final int value = timerSnoozeValues[i];
            TextView chip = selectChip(timerSnoozeLabels[i], value == selTimerSnooze[0]);
            timerSnoozeChips.add(chip);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    selTimerSnooze[0] = value;
                    for (int k = 0; k < timerSnoozeChips.size(); k++) {
                        styleSelectChip(timerSnoozeChips.get(k),
                                timerSnoozeValues[k] == selTimerSnooze[0]);
                    }
                }
            });
            timerSnoozeRow.addView(chip, chipLp());
        }
        sheet.addView(timerSnoozeRow);

        // repeat toggle row
        final boolean[] repeatOn = {false};
        LinearLayout repeatRow = new LinearLayout(this);
        repeatRow.setOrientation(LinearLayout.HORIZONTAL);
        repeatRow.setGravity(Gravity.CENTER_VERTICAL);
        repeatRow.setPadding(dp(2), dp(18), dp(2), dp(4));
        LinearLayout repeatTexts = new LinearLayout(this);
        repeatTexts.setOrientation(LinearLayout.VERTICAL);
        TextView repeatTitle = tv("重复提醒", 15.5f, INK, true);
        repeatTitle.setPadding(0, 0, 0, 0);
        repeatTexts.addView(repeatTitle);
        TextView repeatSub = tv("按上面的间隔反复提醒，如每小时喝水", 12.5f, MUTED, false);
        repeatSub.setPadding(0, dp(2), 0, 0);
        repeatTexts.addView(repeatSub);
        repeatRow.addView(repeatTexts, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final FrameLayout toggle = new FrameLayout(this);
        final View knob = new View(this);
        GradientDrawable knobBg = new GradientDrawable();
        knobBg.setShape(GradientDrawable.OVAL);
        knobBg.setColor(Color.WHITE);
        knob.setBackground(knobBg);
        knob.setElevation(0);
        toggle.addView(knob, new FrameLayout.LayoutParams(dp(24), dp(24)));
        repeatRow.addView(toggle, new LinearLayout.LayoutParams(dp(52), dp(30)));
        sheet.addView(repeatRow);

        // default window includes TODAY: from now until 23:59
        Calendar nowCal = Calendar.getInstance();
        int nowMinute = nowCal.get(Calendar.HOUR_OF_DAY) * 60
                + nowCal.get(Calendar.MINUTE);
        final int[] windowStart = {Math.min(nowMinute, 23 * 60 + 58)};
        final int[] windowEnd = {23 * 60 + 59};
        final LinearLayout windowWrap = new LinearLayout(this);
        windowWrap.setOrientation(LinearLayout.VERTICAL);
        windowWrap.addView(formLabel("只在这个时段内提醒"));
        TextView windowHint = tv("默认从今天现在开始、包含今天，之后每天在这个时段内重复",
                12.5f, MUTED, false);
        windowHint.setPadding(dp(4), 0, dp(4), dp(10));
        windowWrap.addView(windowHint);
        LinearLayout windowRow = new LinearLayout(this);
        windowRow.setOrientation(LinearLayout.HORIZONTAL);
        final LinearLayout startPill = pillField(R.drawable.ic_clock, "");
        final LinearLayout endPill = pillField(R.drawable.ic_clock, "");
        final TextView startText = (TextView) startPill.getChildAt(1);
        final TextView endText = (TextView) endPill.getChildAt(1);
        final Runnable refreshWindow = new Runnable() {
            @Override public void run() {
                startText.setText("从 " + fmtMinuteOfDay(windowStart[0]));
                endText.setText("到 " + fmtMinuteOfDay(windowEnd[0]));
            }
        };
        refreshWindow.run();
        startPill.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                showTimeSheet("开始时间", windowStart[0] / 60, windowStart[0] % 60,
                        "每天从", 0, new TimePickCallback() {
                            @Override public void onTime(int hour, int minute) {
                                windowStart[0] = hour * 60 + minute;
                                refreshWindow.run();
                            }
                        }, null);
            }
        });
        endPill.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                showTimeSheet("结束时间", windowEnd[0] / 60, windowEnd[0] % 60,
                        "每天到", 0, new TimePickCallback() {
                            @Override public void onTime(int hour, int minute) {
                                windowEnd[0] = hour * 60 + minute;
                                refreshWindow.run();
                            }
                        }, null);
            }
        });
        LinearLayout.LayoutParams startLp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        startLp.setMargins(0, 0, dp(10), 0);
        windowRow.addView(startPill, startLp);
        windowRow.addView(endPill, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        windowWrap.addView(windowRow);
        windowWrap.setVisibility(View.GONE);
        sheet.addView(windowWrap);

        final Runnable refreshToggle = new Runnable() {
            @Override public void run() {
                toggle.setBackground(rounded(repeatOn[0] ? TEAL : LINE, dp(15), 0));
                FrameLayout.LayoutParams knobLp = new FrameLayout.LayoutParams(dp(24), dp(24));
                knobLp.gravity = Gravity.CENTER_VERTICAL
                        | (repeatOn[0] ? Gravity.END : Gravity.START);
                knobLp.setMargins(dp(3), 0, dp(3), 0);
                knob.setLayoutParams(knobLp);
                windowWrap.setVisibility(repeatOn[0] ? View.VISIBLE : View.GONE);
            }
        };
        refreshToggle.run();
        feedback(toggle);
        toggle.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                repeatOn[0] = !repeatOn[0];
                refreshToggle.run();
            }
        });

        LinearLayout startBtn = new LinearLayout(this);
        startBtn.setOrientation(LinearLayout.HORIZONTAL);
        startBtn.setGravity(Gravity.CENTER);
        startBtn.setPadding(0, dp(16), 0, dp(16));
        startBtn.setBackground(ripple(rounded(ACCENT_FILL, dp(14), 0), 0x33FFFFFF));
        startBtn.setElevation(0);
        ImageView startIcon = icon(R.drawable.ic_bell, ON_ACCENT, 19);
        startBtn.addView(startIcon, new LinearLayout.LayoutParams(dp(19), dp(19)));
        TextView startTextView = tv("开始提醒", 16.5f, ON_ACCENT, true);
        startTextView.setPadding(dp(8), 0, 0, 0);
        startBtn.addView(startTextView);
        LinearLayout.LayoutParams startBtnLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        startBtnLp.setMargins(0, dp(20), 0, 0);
        startBtn.setLayoutParams(startBtnLp);
        sheet.addView(startBtn);

        feedback(startBtn);
        startBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String title = titleInput.getText().toString().trim();
                if (title.isEmpty()) title = "快捷提醒";
                int minutes = selMinutes[0];
                String custom = customInput.getText().toString().trim();
                if (!custom.isEmpty()) {
                    try {
                        minutes = Integer.parseInt(custom);
                    } catch (Exception e) {
                        toast("请填写正确的分钟数");
                        return;
                    }
                }
                if (minutes < 1) minutes = 1;
                boolean repeat = repeatOn[0];
                if (repeat && windowEnd[0] <= windowStart[0]) {
                    toast("结束时间要晚于开始时间");
                    return;
                }
                JSONObject root = Store.load(MainActivity.this);
                JSONObject timer = new JSONObject();
                final long[] triggerFinal = {0};
                try {
                    timer.put("id", Store.newId());
                    timer.put("title", title);
                    timer.put("intervalMinutes", repeat ? minutes : 0);
                    timer.put("snoozeMinutes", selTimerSnooze[0]);
                    timer.put("windowStartMin", windowStart[0]);
                    timer.put("windowEndMin", windowEnd[0]);
                    long trigger = System.currentTimeMillis() + minutes * 60000L;
                    if (repeat) {
                        Calendar c = Store.cal(trigger);
                        int mod = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE);
                        if (mod > windowEnd[0]) {
                            c.add(Calendar.DAY_OF_YEAR, 1);
                            c.set(Calendar.HOUR_OF_DAY, windowStart[0] / 60);
                            c.set(Calendar.MINUTE, windowStart[0] % 60);
                            c.set(Calendar.SECOND, 0);
                            trigger = c.getTimeInMillis();
                        } else if (mod < windowStart[0]) {
                            c.set(Calendar.HOUR_OF_DAY, windowStart[0] / 60);
                            c.set(Calendar.MINUTE, windowStart[0] % 60);
                            c.set(Calendar.SECOND, 0);
                            trigger = c.getTimeInMillis();
                        }
                    }
                    timer.put("triggerAt", trigger);
                    triggerFinal[0] = trigger;
                    timer.put("createdAt", System.currentTimeMillis());
                } catch (Exception ignored) {}
                Store.timers(root).put(timer);
                Store.save(MainActivity.this, root);
                Scheduler.scheduleTimer(MainActivity.this, timer);
                WidgetProvider.updateAll(MainActivity.this);
                toast(repeat
                        ? "已开始：每" + minutes + "分钟一次，第一次 "
                        + Store.fmtDateTime(triggerFinal[0])
                        : minutes + " 分钟后提醒你（"
                        + Store.fmtTime(triggerFinal[0]) + "）");
                dialog.dismiss();
                render();
            }
        });

        showSheet(dialog, sheet);
    }

    private boolean containsInt(int[] arr, int value) {
        for (int v : arr) if (v == value) return true;
        return false;
    }

    // ---------- modern date / time pickers (v1.3, replaces system dialogs) ----------

    private interface DatePickCallback {
        void onDate(long dayStartMillis);
    }

    private interface TimePickCallback {
        void onTime(int hour, int minute);
    }

    private interface DateTimePickCallback {
        void onDateTime(long millis);
    }

    private interface YearPickCallback {
        void onYear(int year);
    }

    private interface CustomRepeatCallback {
        void onCustom(String repeat, int intervalDays, Set<Integer> weekdays);
    }

    /** Press feedback: subtle scale-down + light haptic tick. Keeps click/ripple. */
    private void feedback(final View v) {
        if (v == null) return;
        v.setFocusable(true);
        v.setOnTouchListener(new View.OnTouchListener() {
            @Override public boolean onTouch(View view, MotionEvent e) {
                int action = e.getActionMasked();
                if (action == MotionEvent.ACTION_DOWN) {
                    view.animate().cancel();
                    // Interrupt safety: if this view was still in its entrance
                    // tween (alpha/translation), cancel() would freeze it
                    // translucent/offset. Snap to the resting state first;
                    // press scale then animates from the current scale.
                    view.setAlpha(1f);
                    view.setTranslationX(0);
                    view.setTranslationY(0);
                    view.animate().scaleX(0.978f).scaleY(0.978f).setDuration(dur(90))
                            .setInterpolator(EASE_OUT).start();
                    view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                } else if (action == MotionEvent.ACTION_UP
                        || action == MotionEvent.ACTION_CANCEL) {
                    view.animate().cancel();
                    view.animate().scaleX(1f).scaleY(1f).setDuration(dur(220))
                            .setInterpolator(SPRING).start();
                }
                return false;
            }
        });
    }

    private boolean isLandscape() {
        return getResources().getConfiguration().orientation
                == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
    }

    private LinearLayout sheetConfirmRow(final Dialog dialog, String confirmLabel,
                                         View.OnClickListener confirmListener) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rowLp.setMargins(0, dp(12), 0, 0);
        row.setLayoutParams(rowLp);
        row.setTag("sheetFooter");
        row.addView(pillButton(0, "取消", false, new View.OnClickListener() {
            @Override public void onClick(View v) { dialog.dismiss(); }
        }));
        View gap = new View(this);
        row.addView(gap, new LinearLayout.LayoutParams(dp(12), 1));
        row.addView(pillButton(R.drawable.ic_check, confirmLabel, true, confirmListener));
        return row;
    }

    private TextView sheetTitle(String text) {
        TextView t = tv(text, 18, INK, true);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        t.setPadding(dp(4), dp(1), dp(4), dp(6));
        return t;
    }

    /**
     * Paged year picker: 12 years per page (4x3), the page containing the
     * selected year is shown first — selected year is visible by construction,
     * no scroll positioning. Arrows flip pages with a slide animation.
     */
    private class YearPager {
        final LinearLayout root;
        private final LinearLayout grid;
        private final TextView title;
        private final TextView range;
        private final LinearLayout dots;
        private final YearPickCallback callback;
        private int selected;
        private int pageStart;

        YearPager(int initialYear, YearPickCallback callback) {
            this.callback = callback;
            this.selected = Math.max(2000, Math.min(2100, initialYear));
            this.pageStart = pageOf(selected);
            root = new LinearLayout(MainActivity.this);
            root.setOrientation(LinearLayout.VERTICAL);

            LinearLayout head = new LinearLayout(MainActivity.this);
            head.setOrientation(LinearLayout.HORIZONTAL);
            head.setGravity(Gravity.CENTER_VERTICAL);
            head.setPadding(0, dp(4), 0, dp(2));
            head.addView(navArrow("\u2039", new View.OnClickListener() {
                @Override public void onClick(View v) { flip(-1); }
            }));
            LinearLayout center = new LinearLayout(MainActivity.this);
            center.setOrientation(LinearLayout.VERTICAL);
            center.setGravity(Gravity.CENTER);
            title = tv(selected + " 年", 19, INK, true);
            title.setGravity(Gravity.CENTER);
            title.setPadding(0, 0, 0, 0);
            range = tv("", 11.5f, FAINT, false);
            range.setGravity(Gravity.CENTER);
            range.setPadding(0, dp(1), 0, 0);
            center.addView(title);
            center.addView(range);
            head.addView(center, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            head.addView(navArrow("\u203a", new View.OnClickListener() {
                @Override public void onClick(View v) { flip(1); }
            }));
            root.addView(head);

            grid = new LinearLayout(MainActivity.this);
            grid.setOrientation(LinearLayout.VERTICAL);
            root.addView(grid);

            dots = new LinearLayout(MainActivity.this);
            dots.setOrientation(LinearLayout.HORIZONTAL);
            dots.setGravity(Gravity.CENTER);
            dots.setPadding(0, dp(8), 0, dp(2));
            root.addView(dots);
            rebuild(0);
        }

        private int pageOf(int year) {
            return 2000 + ((year - 2000) / 12) * 12;
        }

        /** External sync (no callback). Flips page if needed. */
        void setYear(int year) {
            year = Math.max(2000, Math.min(2100, year));
            if (year == selected && pageOf(year) == pageStart) return;
            int dir = year > selected ? 1 : -1;
            selected = year;
            if (pageOf(year) != pageStart) {
                pageStart = pageOf(year);
                rebuild(dir);
            } else {
                rebuild(0);
            }
        }

        private void flip(int dir) {
            int next = pageStart + dir * 12;
            if (next < 2000 || next > 2100) {
                root.animate().translationX(dir * dp(6)).setDuration(dur(70))
                        .withEndAction(new Runnable() {
                            @Override public void run() {
                                root.animate().translationX(0).setDuration(dur(120))
                                        .setInterpolator(EASE_OUT).start();
                            }
                        }).start();
                return;
            }
            pageStart = next;
            rebuild(dir);
        }

        private void rebuild(final int dir) {
            title.setText(selected + " 年");
            int pageEnd = Math.min(2100, pageStart + 11);
            range.setText(pageStart + " – " + pageEnd);
            grid.removeAllViews();
            for (int r = 0; r < 3; r++) {
                LinearLayout row = chipRow();
                for (int c = 0; c < 4; c++) {
                    final int y = pageStart + r * 4 + c;
                    if (y > 2100) {
                        row.addView(new View(MainActivity.this), chipLp());
                        continue;
                    }
                    TextView chip = selectChip(String.valueOf(y), y == selected);
                    chip.setPadding(dp(4), dp(9), dp(4), dp(9));
                    chip.setOnClickListener(new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            if (y != selected) {
                                selected = y;
                                rebuild(0);
                                callback.onYear(y);
                            }
                        }
                    });
                    row.addView(chip, chipLp());
                }
                grid.addView(row);
            }
            dots.removeAllViews();
            int pages = (2100 - 2000) / 12 + 1;
            int cur = (pageStart - 2000) / 12;
            for (int i = 0; i < pages; i++) {
                View dot = new View(MainActivity.this);
                GradientDrawable dd = new GradientDrawable();
                dd.setShape(GradientDrawable.OVAL);
                dd.setColor(i == cur ? TEAL : LINE);
                dot.setBackground(dd);
                LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                        i == cur ? dp(16) : dp(6), dp(6));
                if (i == cur) dd.setCornerRadius(dp(3));
                dlp.setMargins(dp(3), 0, dp(3), 0);
                dots.addView(dot, dlp);
            }
            if (dir != 0) {
                grid.setAlpha(0.15f);
                grid.setTranslationX(dir * dp(40));
                grid.animate().alpha(1f).translationX(0).setDuration(dur(260))
                        .setInterpolator(EASE_OUT)
                        .start();
                title.setAlpha(0.3f);
                title.animate().alpha(1f).setDuration(dur(220))
                        .setInterpolator(EASE_OUT).start();
            }
        }
    }

    private TextView pickerSectionLabel(String text) {
        TextView t = tv(text, 12.5f, FAINT, true);
        t.setPadding(dp(6), dp(12), dp(4), dp(4));
        t.setLetterSpacing(0.08f);
        return t;
    }

    private String relativeDayLabel(long dayStart) {
        long today = Store.startOfDay(System.currentTimeMillis());
        long diffDays = Math.round((dayStart - today) / 86400000.0);
        if (diffDays == 0) return "今天";
        if (diffDays == 1) return "明天";
        if (diffDays == 2) return "后天";
        if (diffDays == -1) return "昨天";
        return "";
    }

    /**
     * Modern date sheet: quick chips, swipeable month grid, tap year-month for
     * a 2000–2100 year grid + month grid. Dark-mode / accent aware.
     */
    private void showDateSheet(String title, long initialMillis,
                               final DatePickCallback callback) {
        final Dialog dialog = bottomSheet();
        LinearLayout sheet = sheetLayout(dialog);
        sheet.addView(sheetTitle(title));
        final TextView summary = tv("", 14, TEAL_DEEP, true);
        summary.setPadding(dp(4), 0, dp(4), dp(12));
        sheet.addView(summary);

        final long[] selDay = {Store.startOfDay(initialMillis)};
        final Calendar shownMonth = Store.cal(selDay[0]);
        shownMonth.set(Calendar.DAY_OF_MONTH, 1);
        final boolean[] yearPanelOpen = {false};

        // quick chips
        final String[] quickLabels = {"今天", "明天", "后天", "下周"};
        final int[] quickOffsets = {0, 1, 2, 7};
        final List<TextView> quickChips = new ArrayList<>();
        LinearLayout quickRow = chipRow();
        sheet.addView(quickRow);

        // month nav
        LinearLayout nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        nav.setGravity(Gravity.CENTER_VERTICAL);
        nav.setPadding(0, dp(8), 0, dp(4));
        final TextView monthTitle = tv("", 18, INK, true);
        monthTitle.setPadding(0, 0, 0, 0);
        LinearLayout monthTitleWrap = new LinearLayout(this);
        monthTitleWrap.setOrientation(LinearLayout.HORIZONTAL);
        monthTitleWrap.setGravity(Gravity.CENTER);
        monthTitleWrap.setPadding(dp(10), dp(9), dp(10), dp(9));
        monthTitleWrap.setBackground(ripple(rounded(SOFT2, dp(16), 0), accentAlpha(0x14)));
        feedback(monthTitleWrap);
        monthTitleWrap.addView(monthTitle);
        TextView caret = tv(" ▾", 14, TEAL_DEEP, true);
        caret.setPadding(0, 0, 0, 0);
        monthTitleWrap.addView(caret);
        monthTitleWrap.setContentDescription("选择年份和月份");

        final SwipeLayout gridWrap = new SwipeLayout();
        final LinearLayout yearPanel = new LinearLayout(this);
        yearPanel.setOrientation(LinearLayout.VERTICAL);
        yearPanel.setVisibility(View.GONE);

        final Runnable[] refreshRef = new Runnable[1];
        nav.addView(navArrow("‹", new View.OnClickListener() {
            @Override public void onClick(View v) {
                shownMonth.add(Calendar.MONTH, -1);
                gridWrap.setTag(-1);
                refreshRef[0].run();
            }
        }));
        LinearLayout.LayoutParams mtLp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        mtLp.setMargins(dp(8), 0, dp(8), 0);
        nav.addView(monthTitleWrap, mtLp);
        nav.addView(navArrow("›", new View.OnClickListener() {
            @Override public void onClick(View v) {
                shownMonth.add(Calendar.MONTH, 1);
                gridWrap.setTag(1);
                refreshRef[0].run();
            }
        }));
        sheet.addView(nav);

        final YearPager[] pagerRef = new YearPager[1];
        monthTitleWrap.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                yearPanelOpen[0] = !yearPanelOpen[0];
                View show = yearPanelOpen[0] ? yearPanel : gridWrap;
                View hide = yearPanelOpen[0] ? gridWrap : yearPanel;
                hide.setVisibility(View.GONE);
                show.setVisibility(View.VISIBLE);
                motionEnter(show, 0);
                if (yearPanelOpen[0] && pagerRef[0] != null) {
                    pagerRef[0].setYear(shownMonth.get(Calendar.YEAR));
                }
            }
        });

        // year panel: paged year picker, then month section
        pagerRef[0] = new YearPager(shownMonth.get(Calendar.YEAR),
                new YearPickCallback() {
                    @Override public void onYear(int year) {
                        shownMonth.set(Calendar.YEAR, year);
                        refreshRef[0].run();
                    }
                });
        yearPanel.addView(pagerRef[0].root);
        yearPanel.addView(pickerSectionLabel("月份"));
        final List<TextView> monthChips = new ArrayList<>();
        for (int r = 0; r < 3; r++) {
            LinearLayout row = chipRow();
            for (int c = 0; c < 4; c++) {
                final int month = r * 4 + c;
                TextView chip = selectChip((month + 1) + "月", false);
                chip.setPadding(dp(4), dp(9), dp(4), dp(9));
                chip.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        shownMonth.set(Calendar.MONTH, month);
                        yearPanelOpen[0] = false;
                        yearPanel.setVisibility(View.GONE);
                        gridWrap.setVisibility(View.VISIBLE);
                        motionEnter(gridWrap, 0);
                        refreshRef[0].run();
                    }
                });
                monthChips.add(chip);
                row.addView(chip, chipLp());
            }
            yearPanel.addView(row);
        }
        sheet.addView(yearPanel);
        sheet.addView(gridWrap);

        gridWrap.onSwipeLeft = new Runnable() {
            @Override public void run() {
                shownMonth.add(Calendar.MONTH, 1);
                gridWrap.setTag(1);
                refreshRef[0].run();
            }
        };
        gridWrap.onSwipeRight = new Runnable() {
            @Override public void run() {
                shownMonth.add(Calendar.MONTH, -1);
                gridWrap.setTag(-1);
                refreshRef[0].run();
            }
        };

        for (int i = 0; i < quickLabels.length; i++) {
            final int offset = quickOffsets[i];
            TextView chip = selectChip(quickLabels[i], false);
            chip.setPadding(dp(4), dp(10), dp(4), dp(10));
            chip.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    Calendar c = Calendar.getInstance();
                    c.add(Calendar.DAY_OF_YEAR, offset);
                    selDay[0] = Store.startOfDay(c.getTimeInMillis());
                    shownMonth.setTimeInMillis(selDay[0]);
                    shownMonth.set(Calendar.DAY_OF_MONTH, 1);
                    refreshRef[0].run();
                }
            });
            quickChips.add(chip);
            quickRow.addView(chip, chipLp());
        }

        refreshRef[0] = new Runnable() {
            @Override public void run() {
                Calendar sel = Store.cal(selDay[0]);
                String rel = relativeDayLabel(selDay[0]);
                summary.setText(Store.fmtDate(selDay[0]) + " · "
                        + Store.weekdayName(Store.dowMon1(sel))
                        + (rel.isEmpty() ? "" : "（" + rel + "）"));
                monthTitle.setText(shownMonth.get(Calendar.YEAR) + "年"
                        + (shownMonth.get(Calendar.MONTH) + 1) + "月");
                long today = Store.startOfDay(System.currentTimeMillis());
                for (int i = 0; i < quickChips.size(); i++) {
                    Calendar c = Store.cal(today);
                    c.add(Calendar.DAY_OF_YEAR, quickOffsets[i]);
                    styleSelectChip(quickChips.get(i),
                            Store.startOfDay(c.getTimeInMillis()) == selDay[0]);
                }
                if (pagerRef[0] != null) pagerRef[0].setYear(shownMonth.get(Calendar.YEAR));
                for (int i = 0; i < monthChips.size(); i++) {
                    styleSelectChip(monthChips.get(i),
                            i == shownMonth.get(Calendar.MONTH));
                }
                // rebuild month grid
                gridWrap.removeAllViews();
                int weekStart = Store.weekStart(Store.settings(MainActivity.this));
                LinearLayout weekHeader = new LinearLayout(MainActivity.this);
                weekHeader.setOrientation(LinearLayout.HORIZONTAL);
                String[] wkMon = {"一", "二", "三", "四", "五", "六", "日"};
                String[] wkSun = {"日", "一", "二", "三", "四", "五", "六"};
                String[] wk = weekStart == 1 ? wkMon : wkSun;
                for (int i = 0; i < 7; i++) {
                    boolean weekend = weekStart == 1 ? i >= 5 : (i == 0 || i == 6);
                    TextView t = tv(wk[i], 12, weekend ? RED_TEXT : FAINT, true);
                    t.setGravity(Gravity.CENTER);
                    t.setPadding(0, dp(6), 0, dp(4));
                    weekHeader.addView(t, new LinearLayout.LayoutParams(0,
                            ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                }
                gridWrap.addView(weekHeader);
                Calendar first = (Calendar) shownMonth.clone();
                first.set(Calendar.DAY_OF_MONTH, 1);
                int offset = weekStart == 1
                        ? Store.dowMon1(first) - 1
                        : first.get(Calendar.DAY_OF_WEEK) - 1;
                Calendar gridStart = (Calendar) first.clone();
                gridStart.add(Calendar.DAY_OF_YEAR, -offset);
                long now = System.currentTimeMillis();
                for (int r = 0; r < 6; r++) {
                    LinearLayout row = new LinearLayout(MainActivity.this);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    for (int c = 0; c < 7; c++) {
                        Calendar dayCal = (Calendar) gridStart.clone();
                        dayCal.add(Calendar.DAY_OF_YEAR, r * 7 + c);
                        final long dayStart = Store.startOfDay(dayCal.getTimeInMillis());
                        final int dayYear = dayCal.get(Calendar.YEAR);
                        final int dayMonth = dayCal.get(Calendar.MONTH);
                        boolean inMonth = dayMonth == shownMonth.get(Calendar.MONTH)
                                && dayYear == shownMonth.get(Calendar.YEAR);
                        boolean isToday = Store.sameDay(dayStart, now);
                        boolean isSelected = dayStart == selDay[0];
                        FrameLayout cellWrap = new FrameLayout(MainActivity.this);
                        TextView num = tv(String.valueOf(dayCal.get(Calendar.DAY_OF_MONTH)),
                                15, isSelected ? ON_ACCENT
                                        : !inMonth ? FAINT
                                        : isToday ? TEAL_DEEP : INK,
                                isToday || isSelected);
                        num.setGravity(Gravity.CENTER);
                        num.setPadding(0, 0, 0, 0);
                        if (isSelected) {
                            num.setBackground(rounded(ACCENT_FILL, dp(16), 0));
                            num.setElevation(dp(3));
                        } else if (isToday) {
                            GradientDrawable ring = new GradientDrawable();
                            ring.setShape(GradientDrawable.OVAL);
                            ring.setColor(SOFT);
                            ring.setStroke(dp(1) + 1, TEAL_BRIGHT);
                            num.setBackground(ring);
                        }
                        FrameLayout.LayoutParams numLp =
                                new FrameLayout.LayoutParams(dp(38), dp(38));
                        numLp.gravity = Gravity.CENTER;
                        cellWrap.addView(num, numLp);
                        cellWrap.setBackground(ripple(rounded(0x00000000, dp(21), 0),
                                accentAlpha(0x1A)));
                        feedback(cellWrap);
                        cellWrap.setContentDescription(dayYear + "年" + (dayMonth + 1)
                                + "月" + dayCal.get(Calendar.DAY_OF_MONTH) + "日");
                        cellWrap.setOnClickListener(new View.OnClickListener() {
                            @Override public void onClick(View v) {
                                selDay[0] = dayStart;
                                shownMonth.set(Calendar.YEAR, dayYear);
                                shownMonth.set(Calendar.MONTH, dayMonth);
                                shownMonth.set(Calendar.DAY_OF_MONTH, 1);
                                refreshRef[0].run();
                            }
                        });
                        row.addView(cellWrap, new LinearLayout.LayoutParams(0, dp(44), 1f));
                    }
                    gridWrap.addView(row);
                }
                Object dirTag = gridWrap.getTag();
                if (dirTag instanceof Integer && (Integer) dirTag != 0) {
                    gridWrap.setTag(0);
                    gridWrap.setAlpha(0.2f);
                    gridWrap.setTranslationX((Integer) dirTag * dp(32));
                    gridWrap.animate().alpha(1f).translationX(0).setDuration(dur(260))
                            .setInterpolator(EASE_OUT)
                            .start();
                }
            }
        };
        refreshRef[0].run();

        sheet.addView(sheetConfirmRow(dialog, "确定", new View.OnClickListener() {
            @Override public void onClick(View v) {
                dialog.dismiss();
                callback.onDate(selDay[0]);
            }
        }));
        showSheet(dialog, sheet);
    }

    /** Wrapping row for chips (v6.1): children flow left-to-right and
     *  wrap to the next line instead of overflowing off the card edge.
     *  A child wider than the row is measured capped to the row width,
     *  so its own ellipsize applies instead of mid-character clipping. */
    private class FlowLayout extends ViewGroup {
        FlowLayout() { super(MainActivity.this); }

        @Override protected void onMeasure(int widthSpec, int heightSpec) {
            int avail = MeasureSpec.getSize(widthSpec)
                    - getPaddingLeft() - getPaddingRight();
            int x = 0, y = 0, rowH = 0, maxX = 0;
            for (int i = 0; i < getChildCount(); i++) {
                View c = getChildAt(i);
                if (c.getVisibility() == GONE) continue;
                MarginLayoutParams lp = (MarginLayoutParams) c.getLayoutParams();
                c.measure(MeasureSpec.makeMeasureSpec(
                                Math.max(0, avail - lp.leftMargin - lp.rightMargin),
                                MeasureSpec.AT_MOST),
                        MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
                int w = c.getMeasuredWidth() + lp.leftMargin + lp.rightMargin;
                int h = c.getMeasuredHeight() + lp.topMargin + lp.bottomMargin;
                if (x > 0 && x + w > avail) {
                    y += rowH;
                    x = 0;
                    rowH = 0;
                }
                x += w;
                maxX = Math.max(maxX, x);
                rowH = Math.max(rowH, h);
            }
            int width = MeasureSpec.getMode(widthSpec) == MeasureSpec.EXACTLY
                    ? MeasureSpec.getSize(widthSpec)
                    : maxX + getPaddingLeft() + getPaddingRight();
            setMeasuredDimension(width,
                    y + rowH + getPaddingTop() + getPaddingBottom());
        }

        @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
            int avail = r - l - getPaddingLeft() - getPaddingRight();
            int x = getPaddingLeft(), y = getPaddingTop(), rowH = 0;
            for (int i = 0; i < getChildCount(); i++) {
                View c = getChildAt(i);
                if (c.getVisibility() == GONE) continue;
                MarginLayoutParams lp = (MarginLayoutParams) c.getLayoutParams();
                int w = c.getMeasuredWidth() + lp.leftMargin + lp.rightMargin;
                int h = c.getMeasuredHeight() + lp.topMargin + lp.bottomMargin;
                if (x > getPaddingLeft() && x - getPaddingLeft() + w > avail) {
                    y += rowH;
                    x = getPaddingLeft();
                    rowH = 0;
                }
                c.layout(x + lp.leftMargin, y + lp.topMargin,
                        x + lp.leftMargin + c.getMeasuredWidth(),
                        y + lp.topMargin + c.getMeasuredHeight());
                x += w;
                rowH = Math.max(rowH, h);
            }
        }

        @Override protected LayoutParams generateDefaultLayoutParams() {
            return new MarginLayoutParams(LayoutParams.WRAP_CONTENT,
                    LayoutParams.WRAP_CONTENT);
        }

        @Override protected LayoutParams generateLayoutParams(LayoutParams p) {
            return new MarginLayoutParams(p);
        }

        @Override public LayoutParams generateLayoutParams(
                android.util.AttributeSet attrs) {
            return new MarginLayoutParams(getContext(), attrs);
        }
    }

    /** Horizontal-swipe container (month switching), intercepts only clear swipes. */
    private class SwipeLayout extends LinearLayout {
        Runnable onSwipeLeft;
        Runnable onSwipeRight;
        private float downX, downY;
        private boolean intercepting;

        SwipeLayout() {
            super(MainActivity.this);
            setOrientation(LinearLayout.VERTICAL);
        }

        @Override public boolean onInterceptTouchEvent(MotionEvent e) {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                downX = e.getX();
                downY = e.getY();
                intercepting = false;
            } else if (e.getActionMasked() == MotionEvent.ACTION_MOVE) {
                float dx = e.getX() - downX;
                float dy = e.getY() - downY;
                if (Math.abs(dx) > dp(24) && Math.abs(dx) > Math.abs(dy) * 1.6f) {
                    intercepting = true;
                    if (getParent() != null) {
                        getParent().requestDisallowInterceptTouchEvent(true);
                    }
                    return true;
                }
            }
            return false;
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            if (intercepting && e.getActionMasked() == MotionEvent.ACTION_UP) {
                float dx = e.getX() - downX;
                if (Math.abs(dx) > dp(52)) {
                    if (dx < 0 && onSwipeLeft != null) onSwipeLeft.run();
                    if (dx > 0 && onSwipeRight != null) onSwipeRight.run();
                }
                intercepting = false;
                return true;
            }
            if (e.getActionMasked() == MotionEvent.ACTION_CANCEL) intercepting = false;
            return intercepting || super.onTouchEvent(e);
        }
    }

    /** iOS-style scrolling wheel column (hour / minute), wrap-around, snap. */
    private class WheelView extends View {
        private final int count;
        private float scrollPos;
        private int lastValue;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float downY, lastY, velocityItems;
        private long lastTime;
        private boolean moved;
        private Runnable animRunnable;
        private float animTarget = Float.NaN;
        Runnable onChange;

        WheelView(int count, int initial) {
            super(MainActivity.this);
            this.count = count;
            this.scrollPos = initial;
            this.lastValue = initial;
            paint.setTextAlign(Paint.Align.CENTER);
            setFocusable(true);
        }

        int getValue() {
            float pos = Float.isNaN(animTarget) ? scrollPos : animTarget;
            int v = Math.round(pos) % count;
            return v < 0 ? v + count : v;
        }

        void setValueAnimated(int value) {
            float target = Math.round(scrollPos) + shortestDelta(getValue(), value);
            animateTo(target);
        }

        private int shortestDelta(int from, int to) {
            int d = to - from;
            if (d > count / 2) d -= count;
            if (d < -count / 2) d += count;
            return d;
        }

        private float sp(float size) {
            return size * getResources().getDisplayMetrics().scaledDensity;
        }

        @Override protected void onMeasure(int widthSpec, int heightSpec) {
            setMeasuredDimension(MeasureSpec.getSize(widthSpec), dp(192));
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float itemH = dp(44);
            float centerY = getHeight() / 2f;
            float centerX = getWidth() / 2f;
            // hairlines around the center band
            paint.setColor(LINE);
            paint.setStrokeWidth(Math.max(1f, dp(1) * 0.7f));
            canvas.drawLine(dp(10), centerY - dp(26), getWidth() - dp(10),
                    centerY - dp(26), paint);
            canvas.drawLine(dp(10), centerY + dp(26), getWidth() - dp(10),
                    centerY + dp(26), paint);
            int base = (int) Math.floor(scrollPos);
            for (int pos = base - 3; pos <= base + 3; pos++) {
                float dist = Math.abs(pos - scrollPos);
                if (dist > 2.6f) continue;
                int idx = ((pos % count) + count) % count;
                float y = centerY + (pos - scrollPos) * itemH;
                if (dist < 0.5f) {
                    paint.setColor(INK);
                    paint.setTextSize(sp(26));
                    paint.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                    paint.setAlpha(255);
                } else if (dist < 1.5f) {
                    paint.setColor(MUTED);
                    paint.setTextSize(sp(21));
                    paint.setTypeface(Typeface.DEFAULT);
                    paint.setAlpha(210);
                } else {
                    paint.setColor(FAINT);
                    paint.setTextSize(sp(18));
                    paint.setTypeface(Typeface.DEFAULT);
                    paint.setAlpha(130);
                }
                Paint.FontMetrics fm = paint.getFontMetrics();
                float baseline = y - (fm.ascent + fm.descent) / 2f;
                canvas.drawText(String.format("%02d", idx), centerX, baseline, paint);
            }
            paint.setAlpha(255);
        }

        private void notifyIfChanged() {
            int v = getValue();
            if (v != lastValue) {
                lastValue = v;
                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                if (onChange != null) onChange.run();
            }
        }

        private void cancelAnim() {
            if (animRunnable != null) {
                removeCallbacks(animRunnable);
                animRunnable = null;
            }
            animTarget = Float.NaN;
        }

        private void animateTo(final float target) {
            cancelAnim();
            final int durationMs = dur(240);
            if (durationMs == 0) {
                // Reduced motion: settle instantly, no travelling numbers.
                scrollPos = target;
                notifyIfChanged();
                if (onChange != null) onChange.run();
                invalidate();
                return;
            }
            animTarget = target;
            final float start = scrollPos;
            final long startTime = System.currentTimeMillis();
            animRunnable = new Runnable() {
                @Override public void run() {
                    float t = Math.min(1f,
                            (System.currentTimeMillis() - startTime) / (float) durationMs);
                    float eased = 1f - (1f - t) * (1f - t) * (1f - t);
                    scrollPos = start + (target - start) * eased;
                    notifyIfChanged();
                    invalidate();
                    if (t < 1f) postDelayed(this, 16);
                    else {
                        scrollPos = target;
                        animTarget = Float.NaN;
                        notifyIfChanged();
                        if (onChange != null) onChange.run();
                        invalidate();
                    }
                }
            };
            post(animRunnable);
        }

        private void fling(float velocity) {
            if (dur(240) == 0) {
                animateTo(Math.round(scrollPos));
                return;
            }
            cancelAnim();
            animTarget = Float.NaN;
            final float[] vel = {velocity};
            animRunnable = new Runnable() {
                @Override public void run() {
                    scrollPos += vel[0] * 0.016f;
                    vel[0] *= 0.92f;
                    notifyIfChanged();
                    invalidate();
                    if (Math.abs(vel[0]) > 0.9f) {
                        postDelayed(this, 16);
                    } else {
                        animateTo(Math.round(scrollPos));
                    }
                }
            };
            post(animRunnable);
        }

        @Override protected void onDetachedFromWindow() {
            // Stop the frame loop when the sheet goes away (no off-screen work).
            cancelAnim();
            super.onDetachedFromWindow();
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            float itemH = dp(48);
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    cancelAnim();
                    downY = e.getY();
                    lastY = e.getY();
                    velocityItems = 0;
                    moved = false;
                    lastTime = System.currentTimeMillis();
                    if (getParent() != null) {
                        getParent().requestDisallowInterceptTouchEvent(true);
                    }
                    return true;
                case MotionEvent.ACTION_MOVE: {
                    float dy = e.getY() - lastY;
                    lastY = e.getY();
                    if (Math.abs(e.getY() - downY) > dp(6)) moved = true;
                    long now = System.currentTimeMillis();
                    long dt = Math.max(1, now - lastTime);
                    lastTime = now;
                    float instant = -dy / itemH * (1000f / dt);
                    velocityItems = velocityItems * 0.6f + instant * 0.4f;
                    scrollPos -= dy / itemH;
                    notifyIfChanged();
                    invalidate();
                    return true;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    if (!moved) {
                        float centerY = getHeight() / 2f;
                        if (e.getY() < centerY - dp(26)) {
                            animateTo(Math.round(scrollPos) - 1);
                        } else if (e.getY() > centerY + dp(26)) {
                            animateTo(Math.round(scrollPos) + 1);
                        }
                    } else if (Math.abs(velocityItems) > 1.2f) {
                        fling(Math.max(-14f, Math.min(14f, velocityItems)));
                    } else {
                        animateTo(Math.round(scrollPos));
                    }
                    return true;
                default:
                    return super.onTouchEvent(e);
            }
        }
    }

    /**
     * Modern time sheet: iOS-style hour/minute wheels. When dateTimeCallback is
     * given, quick chips (+5分钟 / 今晚20:00 / 明早9:00 …) can also move the date.
     */
    private void showTimeSheet(String title, int hour, int minute,
                               final String summaryPrefix, long baseMillis,
                               final TimePickCallback timeCallback,
                               final DateTimePickCallback dateTimeCallback) {
        final Dialog dialog = bottomSheet();
        LinearLayout sheet = sheetLayout(dialog);
        sheet.addView(sheetTitle(title));
        final TextView summary = tv("", 14, TEAL_DEEP, true);
        summary.setGravity(Gravity.CENTER);
        summary.setSingleLine(true);
        summary.setEllipsize(android.text.TextUtils.TruncateAt.END);
        summary.setPadding(dp(4), dp(1), dp(4), dp(6));
        sheet.addView(summary);

        final long[] baseDay = {Store.startOfDay(baseMillis > 0
                ? baseMillis : System.currentTimeMillis())};
        final WheelView hourWheel = new WheelView(24, hour);
        final WheelView minuteWheel = new WheelView(60, minute);
        hourWheel.setContentDescription("小时");
        minuteWheel.setContentDescription("分钟");

        final Runnable refreshSummary = new Runnable() {
            @Override public void run() {
                String time = String.format("%02d:%02d",
                        hourWheel.getValue(), minuteWheel.getValue());
                if (dateTimeCallback != null) {
                    String rel = relativeDayLabel(baseDay[0]);
                    Calendar c = Store.cal(baseDay[0]);
                    summary.setText((rel.isEmpty() ? Store.fmtDate(baseDay[0])
                            : rel + " " + (c.get(Calendar.MONTH) + 1) + "月"
                            + c.get(Calendar.DAY_OF_MONTH) + "日")
                            + " " + Store.weekdayName(Store.dowMon1(c))
                            + " " + time + " 提醒");
                } else {
                    summary.setText((summaryPrefix == null ? "" : summaryPrefix + " ")
                            + time);
                }
            }
        };
        hourWheel.onChange = refreshSummary;
        minuteWheel.onChange = refreshSummary;

        if (dateTimeCallback != null) {
            final String[] quickLabels = {"+5分", "+30分", "+1小时", "今晚8点", "明早9点"};
            LinearLayout quickRow1 = chipRow();
            for (int i = 0; i < quickLabels.length; i++) {
                final int idx = i;
                TextView chip = selectChip(quickLabels[i], false);
                chip.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 12.5f);
                chip.setPadding(dp(2), dp(6), dp(2), dp(6));
                chip.setMinHeight(dp(42));
                chip.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        Calendar c = Calendar.getInstance();
                        if (idx == 0) c.add(Calendar.MINUTE, 5);
                        else if (idx == 1) c.add(Calendar.MINUTE, 30);
                        else if (idx == 2) c.add(Calendar.HOUR_OF_DAY, 1);
                        else if (idx == 3) {
                            c.set(Calendar.HOUR_OF_DAY, 20);
                            c.set(Calendar.MINUTE, 0);
                            if (c.getTimeInMillis() <= System.currentTimeMillis()) {
                                c.add(Calendar.DAY_OF_YEAR, 1);
                            }
                        } else {
                            c.add(Calendar.DAY_OF_YEAR, 1);
                            c.set(Calendar.HOUR_OF_DAY, 9);
                            c.set(Calendar.MINUTE, 0);
                        }
                        c.set(Calendar.SECOND, 0);
                        c.set(Calendar.MILLISECOND, 0);
                        baseDay[0] = Store.startOfDay(c.getTimeInMillis());
                        hourWheel.setValueAnimated(c.get(Calendar.HOUR_OF_DAY));
                        minuteWheel.setValueAnimated(c.get(Calendar.MINUTE));
                        refreshSummary.run();
                    }
                });
                quickRow1.addView(chip, chipLp());
            }
            sheet.addView(quickRow1);
        }

        FrameLayout wheelWrap = new FrameLayout(this);
        View band = new View(this);
        band.setBackground(rounded(SOFT, dp(18), 0));
        FrameLayout.LayoutParams bandLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(48));
        bandLp.gravity = Gravity.CENTER_VERTICAL;
        bandLp.setMargins(dp(6), 0, dp(6), 0);
        wheelWrap.addView(band, bandLp);
        LinearLayout wheels = new LinearLayout(this);
        wheels.setOrientation(LinearLayout.HORIZONTAL);
        wheels.setGravity(Gravity.CENTER_VERTICAL);
        wheels.addView(hourWheel, new LinearLayout.LayoutParams(0, dp(192), 1f));
        TextView colon = tv(":", 26, INK, true);
        colon.setGravity(Gravity.CENTER);
        colon.setPadding(0, 0, 0, dp(4));
        wheels.addView(colon, new LinearLayout.LayoutParams(dp(24),
                ViewGroup.LayoutParams.WRAP_CONTENT));
        wheels.addView(minuteWheel, new LinearLayout.LayoutParams(0, dp(192), 1f));
        wheelWrap.addView(wheels, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(192)));
        LinearLayout.LayoutParams wheelWrapLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(192));
        wheelWrapLp.setMargins(0, dp(4), 0, 0);
        wheelWrap.setLayoutParams(wheelWrapLp);
        sheet.addView(wheelWrap);
        refreshSummary.run();

        sheet.addView(sheetConfirmRow(dialog, "确定", new View.OnClickListener() {
            @Override public void onClick(View v) {
                int h = hourWheel.getValue();
                int m = minuteWheel.getValue();
                dialog.dismiss();
                if (dateTimeCallback != null) {
                    Calendar c = Store.cal(baseDay[0]);
                    c.set(Calendar.HOUR_OF_DAY, h);
                    c.set(Calendar.MINUTE, m);
                    c.set(Calendar.SECOND, 0);
                    c.set(Calendar.MILLISECOND, 0);
                    dateTimeCallback.onDateTime(c.getTimeInMillis());
                } else if (timeCallback != null) {
                    timeCallback.onTime(h, m);
                }
            }
        }));
        showSheet(dialog, sheet);
    }

    /**
     * Custom repeat sheet (like the snooze selector, but in days):
     * 每N天 stepper + quick chips + custom input / 每周选星期 / 每月同一天.
     */
    private void showCustomRepeatSheet(String currentRepeat, int currentInterval,
                                       Set<Integer> currentWeekdays, int dueDayOfMonth,
                                       final CustomRepeatCallback callback) {
        final Dialog dialog = bottomSheet();
        LinearLayout sheet = sheetLayout(dialog);
        sheet.addView(sheetTitle("自定义重复"));
        TextView sub = tv("选一种适合你的节奏", 13, MUTED, false);
        sub.setPadding(dp(4), 0, dp(4), dp(12));
        sheet.addView(sub);

        final String[] modes = {"每N天", "每周", "每月"};
        final int[] selMode = {Store.R_WEEKLY.equals(currentRepeat) ? 1
                : Store.R_MONTHLY.equals(currentRepeat) ? 2 : 0};
        final int[] selDays = {Store.R_EVERYN.equals(currentRepeat)
                ? Math.max(1, Math.min(365, currentInterval)) : 7};
        final Set<Integer> selDaysOfWeek = new HashSet<>(currentWeekdays);
        if (selDaysOfWeek.isEmpty()) {
            selDaysOfWeek.add(Store.dowMon1(Calendar.getInstance()));
        }

        final List<TextView> modeChips = new ArrayList<>();
        LinearLayout modeRow = chipRow();
        sheet.addView(modeRow);

        // panel: every N days
        final LinearLayout daysPanel = new LinearLayout(this);
        daysPanel.setOrientation(LinearLayout.VERTICAL);
        daysPanel.setPadding(0, dp(10), 0, 0);
        LinearLayout stepper = new LinearLayout(this);
        stepper.setOrientation(LinearLayout.HORIZONTAL);
        stepper.setGravity(Gravity.CENTER);
        TextView everyText = tv("每", 16, INK, false);
        everyText.setPadding(0, 0, dp(14), 0);
        stepper.addView(everyText);
        final TextView daysValue = tv(String.valueOf(selDays[0]), 26, TEAL_DEEP, true);
        daysValue.setGravity(Gravity.CENTER);
        daysValue.setPadding(0, 0, 0, 0);
        final EditText daysInput = modernInput("自定义天数，如 10", "", 15, false);
        daysInput.setInputType(InputType.TYPE_CLASS_NUMBER);
        
        final List<TextView> dayChips = new ArrayList<>();
        final int[] dayOptions = {6, 7, 10, 14, 30};
        final Runnable refreshDays = new Runnable() {
            @Override public void run() {
                daysValue.setText(String.valueOf(selDays[0]));
                for (int i = 0; i < dayChips.size(); i++) {
                    styleSelectChip(dayChips.get(i), dayOptions[i] == selDays[0]);
                }
            }
        };
        stepper.addView(stepButton("−", new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (selDays[0] > 1) selDays[0]--;
                daysInput.setText("");
                refreshDays.run();
            }
        }));
        stepper.addView(daysValue, new LinearLayout.LayoutParams(dp(64),
                ViewGroup.LayoutParams.WRAP_CONTENT));
        stepper.addView(stepButton("＋", new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (selDays[0] < 365) selDays[0]++;
                daysInput.setText("");
                refreshDays.run();
            }
        }));
        TextView unitText = tv("天提醒一次", 16, INK, false);
        unitText.setPadding(dp(14), 0, 0, 0);
        stepper.addView(unitText);
        daysPanel.addView(stepper);
        LinearLayout dayChipRow = chipRow();
        dayChipRow.setPadding(0, dp(14), 0, dp(4));
        for (int i = 0; i < dayOptions.length; i++) {
            final int value = dayOptions[i];
            TextView chip = selectChip(value + "天", value == selDays[0]);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    selDays[0] = value;
                    daysInput.setText("");
                    refreshDays.run();
                }
            });
            dayChips.add(chip);
            dayChipRow.addView(chip, chipLp());
        }
        daysPanel.addView(dayChipRow);
        LinearLayout.LayoutParams daysInputLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        daysInputLp.setMargins(0, dp(8), 0, 0);
        daysInput.setLayoutParams(daysInputLp);
        daysPanel.addView(daysInput);
        sheet.addView(daysPanel);

        // panel: weekly weekdays
        final LinearLayout weeklyPanel = new LinearLayout(this);
        weeklyPanel.setOrientation(LinearLayout.VERTICAL);
        weeklyPanel.setPadding(0, dp(10), 0, 0);
        TextView weeklyHint = tv("选择每周哪几天提醒", 13.5f, MUTED, false);
        weeklyHint.setPadding(dp(4), 0, dp(4), dp(10));
        weeklyPanel.addView(weeklyHint);
        LinearLayout weekdayRow = new LinearLayout(this);
        weekdayRow.setOrientation(LinearLayout.HORIZONTAL);
        String[] wkShort = {"一", "二", "三", "四", "五", "六", "日"};
        final List<TextView> weekdayViews = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            final int day = i + 1;
            TextView circle = tv(wkShort[i], 14, INK, true);
            circle.setGravity(Gravity.CENTER);
            circle.setPadding(0, 0, 0, 0);
            weekdayViews.add(circle);
            FrameLayout holder = new FrameLayout(this);
            FrameLayout.LayoutParams cLp = new FrameLayout.LayoutParams(dp(40), dp(40));
            cLp.gravity = Gravity.CENTER;
            holder.addView(circle, cLp);
            feedback(holder);
            holder.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (selDaysOfWeek.contains(day)) selDaysOfWeek.remove(day);
                    else selDaysOfWeek.add(day);
                    for (int k = 0; k < 7; k++) {
                        styleWeekday(weekdayViews.get(k), selDaysOfWeek.contains(k + 1));
                    }
                }
            });
            weekdayRow.addView(holder, new LinearLayout.LayoutParams(0, dp(48), 1f));
        }
        for (int k = 0; k < 7; k++) {
            styleWeekday(weekdayViews.get(k), selDaysOfWeek.contains(k + 1));
        }
        weeklyPanel.addView(weekdayRow);
        sheet.addView(weeklyPanel);

        // panel: monthly
        final LinearLayout monthlyPanel = new LinearLayout(this);
        monthlyPanel.setOrientation(LinearLayout.VERTICAL);
        monthlyPanel.setPadding(0, dp(10), 0, 0);
        TextView monthlyText = tv("每月 " + dueDayOfMonth + " 日同一时间提醒"
                + "（当月没有这一天时，顺延到该月最后一天附近）", 14.5f, INK, false);
        monthlyText.setPadding(dp(14), dp(14), dp(14), dp(14));
        monthlyText.setLineSpacing(dp(3), 1f);
        monthlyPanel.addView(monthlyText);
        sheet.addView(monthlyPanel);

        final Runnable refreshMode = new Runnable() {
            @Override public void run() {
                for (int i = 0; i < modeChips.size(); i++) {
                    styleSelectChip(modeChips.get(i), i == selMode[0]);
                }
                daysPanel.setVisibility(selMode[0] == 0 ? View.VISIBLE : View.GONE);
                weeklyPanel.setVisibility(selMode[0] == 1 ? View.VISIBLE : View.GONE);
                monthlyPanel.setVisibility(selMode[0] == 2 ? View.VISIBLE : View.GONE);
            }
        };
        for (int i = 0; i < modes.length; i++) {
            final int idx = i;
            TextView chip = selectChip(modes[i], i == selMode[0]);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    selMode[0] = idx;
                    refreshMode.run();
                }
            });
            modeChips.add(chip);
            modeRow.addView(chip, chipLp());
        }
        refreshDays.run();
        refreshMode.run();

        sheet.addView(sheetConfirmRow(dialog, "确定", new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (selMode[0] == 1 && selDaysOfWeek.isEmpty()) {
                    toast("请选择每周哪几天");
                    return;
                }
                if (selMode[0] == 0) {
                    String text = daysInput.getText().toString().trim();
                    if (!text.isEmpty()) {
                        try {
                            selDays[0] = Integer.parseInt(text);
                        } catch (Exception e) {
                            toast("请填写正确的天数");
                            return;
                        }
                    }
                    if (selDays[0] < 1) selDays[0] = 1;
                    if (selDays[0] > 365) selDays[0] = 365;
                }
                dialog.dismiss();
                String repeat = selMode[0] == 1 ? Store.R_WEEKLY
                        : selMode[0] == 2 ? Store.R_MONTHLY : Store.R_EVERYN;
                callback.onCustom(repeat, selDays[0], new HashSet<>(selDaysOfWeek));
            }
        }));
        showSheet(dialog, sheet);
    }

    // ---------- bottom sheet helpers ----------

    /** v4.8 sheet component material: soft gradient + clear outline. */
    private GradientDrawable sheetBg() {
        GradientDrawable d = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                darkMode ? new int[]{0xFF26262A, CARD}
                        : new int[]{0xFFFFFFFF, tint(TEAL_BRIGHT, 0.95f)});
        float r = dp(28);
        d.setCornerRadii(new float[]{r, r, r, r, r, r, r, r});
        d.setStroke(Math.max(1, (int) dpf(1.2f)),
                darkMode ? 0x4DFFFFFF : 0x2E0B6B6B);
        return d;
    }

    private Dialog bottomSheet() {
        Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        return dialog;
    }

    private LinearLayout sheetLayout(final Dialog dialog) {
        final LinearLayout sheet = new LinearLayout(this);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setPadding(dp(20), dp(8), dp(20), dp(22));
        GradientDrawable bg = sheetBg();
        sheet.setBackground(bg);
        // header row: grab handle (drag down to dismiss) + close button.
        // v2.9: panels must be easy to close — X, outside tap, swipe down.
        FrameLayout head = new FrameLayout(this);
        View handle = new View(this);
        handle.setBackground(rounded(LINE, dp(3), 0));
        FrameLayout.LayoutParams handleLp = new FrameLayout.LayoutParams(dp(40), dp(5));
        handleLp.gravity = Gravity.CENTER;
        head.addView(handle, handleLp);
        TextView close = tv("\u2715", 15, MUTED, true);
        close.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 15);
        close.setGravity(Gravity.CENTER);
        close.setBackground(ripple(rounded(SOFT2, dp(24), 0), accentAlpha(0x14)));
        close.setContentDescription("关闭");
        feedback(close);
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { dismissSheet(dialog, sheet); }
        });
        FrameLayout.LayoutParams closeLp = new FrameLayout.LayoutParams(dp(48), dp(48));
        closeLp.gravity = Gravity.END | Gravity.CENTER_VERTICAL;
        head.addView(close, closeLp);
        head.setOnTouchListener(new View.OnTouchListener() {
            float downY = 0;
            @Override public boolean onTouch(View v, MotionEvent ev) {
                if (ev.getActionMasked() == MotionEvent.ACTION_DOWN) {
                    downY = ev.getRawY();
                    // Grabbing mid-entrance: stop the slide-in tween and snap
                    // to rest so the drag (1:1 from dy=0) does not fight it.
                    View host = (View) sheet.getParent();
                    if (host != null && host.getParent() instanceof View) {
                        View outer = (View) host.getParent();
                        outer.animate().cancel();
                        outer.setAlpha(1f);
                        outer.setTranslationY(0);
                    }
                    return true;
                }
                if (ev.getActionMasked() == MotionEvent.ACTION_MOVE) {
                    float dy = Math.max(0, ev.getRawY() - downY);
                    View host = (View) sheet.getParent();
                    if (host != null && host.getParent() instanceof View)
                        ((View) host.getParent()).setTranslationY(dy);
                    return true;
                }
                if (ev.getActionMasked() == MotionEvent.ACTION_UP
                        || ev.getActionMasked() == MotionEvent.ACTION_CANCEL) {
                    float dy = ev.getRawY() - downY;
                    if (dy > dp(72)) dismissSheet(dialog, sheet);
                    else {
                        View host = (View) sheet.getParent();
                        if (host != null && host.getParent() instanceof View)
                            ((View) host.getParent()).animate().translationY(0)
                                    .setDuration(dur(220))
                                    .setInterpolator(EASE_OUT).start();
                    }
                    return true;
                }
                return false;
            }
        });
        LinearLayout.LayoutParams headLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(48));
        headLp.setMargins(0, 0, 0, dp(4));
        sheet.addView(head, headLp);
        return sheet;
    }

    private void dismissSheet(final Dialog dialog, View sheet) {
        View host = sheet;
        if (sheet.getParent() instanceof View
                && ((View) sheet.getParent()).getParent() instanceof View)
            host = (View) ((View) sheet.getParent()).getParent();
        host.animate().cancel();
        float exitY = Math.max(dp(96), host.getHeight() > 0 ? host.getHeight() : dp(96));
        host.animate().translationY(exitY).alpha(0f).setDuration(dur(220))
                .setInterpolator(EASE_IN)
                .withEndAction(new Runnable() {
                    @Override public void run() {
                        if (dialog.isShowing()) dialog.dismiss();
                    }
                }).start();
    }

    private void showSheet(Dialog dialog, View sheet) {
        // Header (handle + close) stays fixed above the scroll area so
        // long panels never scroll the close paths away (v2.9 QA).
        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setPadding(dp(20), dp(6), dp(20), dp(16));
        GradientDrawable outerBg = sheetBg();
        outer.setBackground(outerBg);
        if (sheet instanceof LinearLayout
                && ((LinearLayout) sheet).getChildCount() > 0) {
            LinearLayout lin = (LinearLayout) sheet;
            View head = lin.getChildAt(0);
            lin.removeView(head);
            lin.setPadding(0, 0, 0, 0);
            lin.setBackground(null);
            outer.addView(head);
        }
        // v5.1: confirm/save row sticks to the sheet bottom, outside
        // the scroll area — opening a picker/form must show its
        // confirm button without scrolling (user feedback).
        View footer = null;
        if (sheet instanceof LinearLayout) {
            LinearLayout lin = (LinearLayout) sheet;
            if (lin.getChildCount() > 0) {
                View last = lin.getChildAt(lin.getChildCount() - 1);
                if ("sheetFooter".equals(last.getTag())) {
                    lin.removeView(last); footer = last;
                } else if (last instanceof LinearLayout
                        && ((LinearLayout) last).getChildCount() > 0) {
                    LinearLayout form = (LinearLayout) last;
                    View fl = form.getChildAt(form.getChildCount() - 1);
                    if ("sheetFooter".equals(fl.getTag())) {
                        form.removeView(fl); footer = fl;
                    }
                }
            }
        }
        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(true);
        scroll.setScrollbarFadingEnabled(true);
        scroll.addView(sheet);
        outer.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        if (footer != null) outer.addView(footer);
        dialog.setContentView(outer);
        dialog.setCancelable(true);
        dialog.setCanceledOnTouchOutside(true);
        Window window = dialog.getWindow();
        if (window != null) {
            int screenWidth = getResources().getDisplayMetrics().widthPixels;
            // Unified dialog width: screen minus 12dp margins each side,
            // capped at 560dp (landscape/tablet). Never wrap-content width:
            // bypassing this collapsed poem detail into a narrow strip (v2.5).
            int sheetW = Math.min(screenWidth - dp(24), dp(560));
            // Cap height at 86% of screen (v5.1, was 72%): picker
            // sheets must show their confirm row without scrolling;
            // the dimmed strip above stays tappable to close.
            int screenHeight = getResources().getDisplayMetrics().heightPixels;
            outer.measure(View.MeasureSpec.makeMeasureSpec(sheetW,
                    View.MeasureSpec.EXACTLY), View.MeasureSpec.UNSPECIFIED);
            int sheetH = Math.min(outer.getMeasuredHeight(),
                    (int) (screenHeight * 0.86f));
            window.setLayout(sheetW, sheetH);
            window.setGravity(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
            android.view.WindowManager.LayoutParams attrs = window.getAttributes();
            attrs.y = dp(12);
            window.setAttributes(attrs);
            window.setBackgroundDrawableResource(android.R.color.transparent);
            window.addFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            window.setDimAmount(0.45f);
            window.setWindowAnimations(0);
            window.setSoftInputMode(android.view.WindowManager.LayoutParams
                    .SOFT_INPUT_ADJUST_RESIZE);
        }
        dialog.show();
        // v4.8: rows cascade in (first 8), transform/opacity only.
        if (sheet instanceof LinearLayout) {
            LinearLayout lin2 = (LinearLayout) sheet;
            for (int i = 0; i < Math.min(8, lin2.getChildCount()); i++) {
                View child = lin2.getChildAt(i);
                child.setAlpha(0f);
                child.setTranslationY(dp(12));
                child.animate().alpha(1f).translationY(0)
                        .setStartDelay(dur(30 + i * 24))
                        .setDuration(dur(240)).setInterpolator(EASE_OUT).start();
            }
        }
        outer.setTranslationY(dp(44));
        outer.setAlpha(0f);
        outer.setScaleX(0.985f); outer.setScaleY(0.985f);
        outer.animate().translationY(0).alpha(1f).scaleX(1f).scaleY(1f)
                .setDuration(dur(340))
                .setInterpolator(EASE_OUT)
                .start();
    }

    private View sheetRow(int iconRes, String label, int color,
                          View.OnClickListener listener) {
        return sheetRow(iconRes, label, null, color, listener);
    }

    /** v4.8 action-sheet row component: outlined card material, gradient
     *  icon tile, optional subtitle, chevron. Used by every sheet. */
    private View sheetRow(int iconRes, String label, String sub, int color,
                          View.OnClickListener listener) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(56));
        row.setPadding(dp(12), dp(9), dp(10), dp(9));
        row.setBackground(ripple(color == RED_TEXT
                ? outlinedCardBg(dp(16), darkMode ? 0x59FF6961 : 0x33D70015, 1.2f)
                : cardBg(dp(16)), accentAlpha(0x14)));
        elevateCard(row);
        int tileColor = color == RED_TEXT ? RED : TEAL;
        FrameLayout tile = new FrameLayout(this);
        tile.setBackground(tileGradient(tileColor, dp(11)));
        ImageView iv = icon(iconRes, Color.WHITE, 18);
        FrameLayout.LayoutParams ivLp = new FrameLayout.LayoutParams(dp(18), dp(18));
        ivLp.gravity = Gravity.CENTER;
        tile.addView(iv, ivLp);
        row.addView(tile, new LinearLayout.LayoutParams(dp(38), dp(38)));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPadding(dp(12), 0, dp(6), 0);
        TextView t = tv(label, 15.5f, color, color == RED_TEXT);
        t.setPadding(0, 0, 0, 0);
        t.setMaxLines(1);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        texts.addView(t);
        if (sub != null && !sub.isEmpty()) {
            TextView st = tv(sub, 12, MUTED, false);
            st.setPadding(0, dp(1), 0, 0);
            st.setMaxLines(1);
            st.setEllipsize(android.text.TextUtils.TruncateAt.END);
            texts.addView(st);
        }
        row.addView(texts, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        ImageView chev = icon(R.drawable.ic_chevron, FAINT, 16);
        row.addView(chev, new LinearLayout.LayoutParams(dp(16), dp(16)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(4), 0, dp(4));
        row.setLayoutParams(lp);
        feedback(row);
        row.setContentDescription(label);
        row.setOnClickListener(listener);
        return row;
    }

    // ---------- small UI helpers ----------

    private int dp(int value) {
        float scale = (value == 8 || value == 12 || value == 16 || value == 20 || value == 24)
                ? densityPct / 100f : 1f;
        return (int) (value * scale * getResources().getDisplayMetrics().density + 0.5f);
    }

    private float dpf(float value) {
        return value * getResources().getDisplayMetrics().density;
    }

    /** Type scale (4 tiers): Display 28 / Title 20 / Body 16 / Caption 13.
     *  Requests snap to the nearest tier so pages never drift into
     *  near-duplicate sizes. The timer clock (>=40) is the one exception. */
    private float typeTier(float sizeSp) {
        // SF Pro scale (Apple HIG): LargeTitle34 Title1 28 Title2 22
        // Title3 20 Headline/Body17 Callout16 Subhead15 Footnote13
        // Caption12 Caption2 11. Requests snap to the nearest tier.
        if (sizeSp >= 40) return 48f;
        if (sizeSp >= 30) return 34f;
        if (sizeSp >= 26) return 28f;
        if (sizeSp >= 23) return 22f;
        if (sizeSp >= 19) return 20f;
        if (sizeSp >= 16.5f) return 17f;
        if (sizeSp >= 15.5f) return 16f;
        if (sizeSp >= 14) return 15f;
        if (sizeSp >= 12.5f) return 13f;
        if (sizeSp >= 11.5f) return 12f;
        return 11f;
    }

    private TextView tv(String text, float sizeSp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(typeTier(sizeSp) * fontScalePct / 100f);
        t.setTextColor(color);
        applySans(t, bold);
        if (sizeSp >= 20) t.setLetterSpacing(-0.015f); // SF Display tracking
        t.setFontFeatureSettings("tnum"); // tabular figures: timers don't jitter
        t.setIncludeFontPadding(false); // v5.1 predictable line height
        t.setPadding(0, dp(1), 0, dp(1));
        return t;
    }

    private static Typeface symbolFont;
    /** Google Material Symbols Rounded glyph (Apache-2.0, bundled full
     *  variable font res/font/material_symbols.ttf) — the same icon
     *  system Google/Meta-style apps ship, replacing hand-drawn vectors
     *  on the most visible surfaces (nav, FAB, create sheet, banner). */
    private TextView symbolIcon(String glyph, int tint, int sizeDp) {
        TextView t = new TextView(this);
        t.setText(glyph);
        // DIP, not SP: icons must not grow with the system font
        // scale, or glyphs overflow their boxes onto labels (v5.1).
        t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, sizeDp);
        t.setTextColor(tint);
        t.setGravity(Gravity.CENTER);
        t.setIncludeFontPadding(false);
        t.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        try {
            if (symbolFont == null)
                symbolFont = getResources().getFont(R.font.material_symbols);
            t.setTypeface(symbolFont);
            if (Build.VERSION.SDK_INT >= 26)
                t.setFontVariationSettings("'FILL' 0,'wght' 500,'opsz' 24");
        } catch (Exception ignored) {}
        return t;
    }

    private ImageView icon(int resId, int tint, int sizeDp) {
        ImageView iv = new ImageView(this);
        // decorative: every icon sits beside text or inside a labelled
        // container, so keep it out of the accessibility tree
        iv.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        Drawable d = getResources().getDrawable(resId, getTheme()).mutate();
        d.setTint(tint);
        iv.setImageDrawable(d);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        return iv;
    }

    /** Darken a color toward black (factor<1) for contrast-capped gradients. */
    /** Mix color toward white; f=0 original, f=1 white. */
    private int tint(int color, float f) {
        return Color.rgb(
                (int) (Color.red(color) + (255 - Color.red(color)) * f),
                (int) (Color.green(color) + (255 - Color.green(color)) * f),
                (int) (Color.blue(color) + (255 - Color.blue(color)) * f));
    }

    private int shade(int color, float factor) {
        return Color.rgb((int) (Color.red(color) * factor),
                (int) (Color.green(color) * factor),
                (int) (Color.blue(color) * factor));
    }


    // ---------- v4.5 visible material system ----------
    private GradientDrawable tileGradient(int color, int radiusPx) {
        int base = darkenForContrast(color, Color.WHITE, 3.1);
        GradientDrawable d = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{shade(base, 1.25f), base});
        d.setCornerRadius(radiusPx);
        return d;
    }
    private GradientDrawable glassBg(int radiusPx) {
        GradientDrawable d = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                darkMode ? new int[]{0xE63A3A3E, 0xE61C1C1E}
                        : new int[]{0xF2FFFFFF, 0xD9FFFFFF});
        d.setCornerRadius(radiusPx);
        d.setStroke(Math.max(1, dp(1)), darkMode ? 0x40FFFFFF : 0x99FFFFFF);
        return d;
    }
    private GradientDrawable accentGradient(int radiusPx) {
        GradientDrawable d = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{darkMode ? TEAL_BRIGHT : shade(ACCENT_FILL, 1.18f), ACCENT_FILL});
        d.setCornerRadius(radiusPx * cornerPct / 100f);
        return d;
    }
    private GradientDrawable cardBg(int radiusPx) {
        GradientDrawable d = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                darkMode ? new int[]{0xFF26262A, CARD}
                        : new int[]{0xFFFFFFFF, tint(TEAL_BRIGHT, 0.94f)});
        d.setCornerRadius(radiusPx * cornerPct / 100f);
        // v4.8: clear outline so white cards read against the pale
        // ambient background (user screenshot: borderless plan card).
        d.setStroke(Math.max(1, (int) dpf(1.2f)),
                darkMode ? 0x4DFFFFFF : 0x380B6B6B);
        return d;
    }
    /** Card material with an explicit outline color/width (e.g. a
     *  not-yet-done plan gets a warm outline, normal plans teal-gray). */
    private GradientDrawable outlinedCardBg(int radiusPx, int strokeColor,
                                            float strokeDp) {
        GradientDrawable d = cardBg(radiusPx);
        d.setStroke(Math.max(1, (int) dpf(strokeDp)), strokeColor);
        return d;
    }
    private void elevateCard(View v) {
        v.setElevation(dpf(darkMode ? 2f : 3f));
        if (Build.VERSION.SDK_INT >= 28)
            v.setOutlineSpotShadowColor(accentAlpha(0x40));
    }
    private View ambientBackground() {
        View v = new View(this) {
            @Override protected void onDraw(Canvas canvas) {
                super.onDraw(canvas);
                float w = getWidth(), h = getHeight();
                if (w <= 0 || h <= 0) return;
                Paint base = new Paint();
                base.setShader(new android.graphics.LinearGradient(0, 0, 0, h,
                        darkMode ? 0xFF0A1214 : tint(TEAL_BRIGHT, 0.90f),
                        BG, android.graphics.Shader.TileMode.CLAMP));
                canvas.drawRect(0, 0, w, h, base);
                Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
                glow.setShader(new android.graphics.RadialGradient(
                        w * 0.92f, -h * 0.04f, w * 0.85f,
                        accentAlpha(darkMode ? 0x59 : 0x4D), 0x00000000,
                        android.graphics.Shader.TileMode.CLAMP));
                canvas.drawRect(0, 0, w, h, glow);
                Paint glow2 = new Paint(Paint.ANTI_ALIAS_FLAG);
                glow2.setShader(new android.graphics.RadialGradient(
                        -w * 0.1f, h * 1.02f, w * 0.8f,
                        accentAlpha(darkMode ? 0x33 : 0x2E), 0x00000000,
                        android.graphics.Shader.TileMode.CLAMP));
                canvas.drawRect(0, 0, w, h, glow2);
                Paint arc = new Paint(Paint.ANTI_ALIAS_FLAG);
                arc.setStyle(Paint.Style.STROKE);
                arc.setStrokeWidth(dpf(1f));
                for (int i = 0; i < 5; i++) {
                    arc.setColor(accentAlpha(darkMode ? 0x1F : 0x1A));
                    canvas.drawCircle(w * 1.02f, -h * 0.06f, w * (0.35f + i * 0.16f), arc);
                }
            }
        };
        v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return v;
    }
    private void animateNumber(final TextView tv, final String value) {
        try {
            final long target = Long.parseLong(value.trim());
            if (target <= 0 || target > 100000 || dur(1) == 0) return;
            android.animation.ValueAnimator va =
                    android.animation.ValueAnimator.ofInt(0, (int) target);
            va.setDuration(dur(600));
            va.setInterpolator(EASE_OUT);
            va.addUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener() {
                @Override public void onAnimationUpdate(android.animation.ValueAnimator a) {
                    tv.setText(String.valueOf(a.getAnimatedValue()));
                }
            });
            va.start();
        } catch (Exception ignored) { }
    }
    /** v5.4 in-place habit circle repaint (no refresh). */
    private void updateHabitCircle(FrameLayout circle, boolean on) {
        GradientDrawable cd = new GradientDrawable();
        cd.setShape(GradientDrawable.OVAL);
        cd.setColor(on ? ACCENT_FILL : CARD);
        cd.setStroke(dp(2), TEAL_DEEP);
        circle.setBackground(cd);
        circle.removeAllViews();
        popGuard.remove(circle);
        if (on) {
            ImageView ck = icon(R.drawable.ic_check, ON_ACCENT, 15);
            FrameLayout.LayoutParams ckLp =
                    new FrameLayout.LayoutParams(dp(15), dp(15));
            ckLp.gravity = Gravity.CENTER;
            circle.addView(ck, ckLp);
        }
    }
    /** Check pop visual only (state already applied in place). */
    private void popCheckVisual(final FrameLayout circle) {
        circle.setScaleX(0.55f); circle.setScaleY(0.55f);
        circle.animate().scaleX(1f).scaleY(1f).setDuration(dur(300))
                .setInterpolator(SPRING).start();
        circle.performHapticFeedback(Build.VERSION.SDK_INT >= 30
                ? HapticFeedbackConstants.CONFIRM
                : HapticFeedbackConstants.VIRTUAL_KEY);
    }
    private void popCheck(final FrameLayout circle, final Runnable after) {
        if (popGuard.contains(circle)) return;
        popGuard.add(circle);
        GradientDrawable cd = new GradientDrawable();
        cd.setShape(GradientDrawable.OVAL);
        cd.setColor(darkMode ? GREEN : GREEN_TEXT);
        circle.setBackground(cd);
        circle.removeAllViews();
        ImageView ck = icon(R.drawable.ic_check,
                darkMode ? 0xFF0B0B0D : Color.WHITE, 15);
        FrameLayout.LayoutParams ckLp = new FrameLayout.LayoutParams(dp(15), dp(15));
        ckLp.gravity = Gravity.CENTER;
        circle.addView(ck, ckLp);
        // check is visible instantly (no delayed fade that the
        // same-frame state fill would cut off); only the circle
        // itself pops.
        circle.setScaleX(0.55f); circle.setScaleY(0.55f);
        circle.animate().scaleX(1f).scaleY(1f).setDuration(dur(300))
                .setInterpolator(SPRING).start();
        circle.performHapticFeedback(Build.VERSION.SDK_INT >= 30
                ? HapticFeedbackConstants.CONFIRM : HapticFeedbackConstants.VIRTUAL_KEY);
        // v5.7: apply state NOW, in the same frame as the tick.
        // The old 300ms delay meant: tick shows, then the page
        // suddenly updates (flash). Check animation keeps playing
        // on this same circle while texts/colors already settled.
        if (after != null) after.run();
    }

    /** v4.8 component material: former flat gray fills (SOFT2/SOFT/CARD)
     *  render as a soft gradient with a hairline outline, so every legacy
     *  button/track/chip caller upgrades without touching call sites. */
    private GradientDrawable rounded(int fill, int radiusPx, int strokeColor) {
        GradientDrawable d;
        if (fill == SOFT2 || fill == SOFT || fill == CARD) {
            d = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                    darkMode ? new int[]{shade(fill, 1.18f), fill}
                            : new int[]{0xFFFFFFFF, fill});
            if (strokeColor == 0)
                strokeColor = darkMode ? 0x2EFFFFFF : 0x1F0B6B6B;
        } else {
            d = new GradientDrawable();
            d.setColor(fill);
        }
        d.setCornerRadius(radiusPx * cornerPct / 100f);
        if (strokeColor != 0) d.setStroke(Math.max(1, dp(1)), strokeColor);
        return d;
    }

    private GradientDrawable gradient(int start, int end, int radiusPx) {
        GradientDrawable d = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR, new int[]{start, end});
        d.setCornerRadius(radiusPx * cornerPct / 100f);
        return d;
    }

    private Drawable ripple(Drawable content, int rippleColor) {
        if (content == null) {
            GradientDrawable mask = new GradientDrawable();
            mask.setColor(Color.WHITE);
            mask.setCornerRadius(dp(16));
            return new RippleDrawable(ColorStateList.valueOf(rippleColor), null, mask);
        }
        return new RippleDrawable(ColorStateList.valueOf(rippleColor), content, null);
    }

    private static Typeface serifRegular, serifBold, sansRegular, sansBold;
    /** Bundled Noto Sans CJK SC subset (OFL, GB2312+source chars): one
     *  consistent UI typeface on every phone instead of OEM defaults. */
    private void applySans(TextView t, boolean bold) {
        try {
            // v4.9: full Noto Sans SC variable font (OFL, wght 100-900,
            // 30,890 glyphs) — real weight axis like big-company type
            // systems instead of two static subsets.
            if (sansRegular == null)
                sansRegular = getResources().getFont(R.font.noto_sans_sc);
            t.setTypeface(sansRegular);
            if (Build.VERSION.SDK_INT >= 26)
                t.setFontVariationSettings(bold ? "'wght' 700" : "'wght' 400");
        } catch (Exception ignored) {
            t.setTypeface(bold ? Typeface.create("sans-serif-medium", Typeface.BOLD)
                    : Typeface.DEFAULT);
        }
    }
    /** Bundled Noto Serif CJK SC subset (OFL) for poetry/literature. */
    private void applySerif(TextView t, boolean bold) {
        try {
            if (bold) {
                if (serifBold == null)
                    serifBold = getResources().getFont(R.font.qingyou_serif_bold);
                t.setTypeface(serifBold);
            } else {
                if (serifRegular == null)
                    serifRegular = getResources().getFont(R.font.qingyou_serif);
                t.setTypeface(serifRegular);
            }
        } catch (Exception ignored) {}
    }

    private View sectionTitle(String text) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(2), dp(20), 0, dp(8));
        View bar = new View(this);
        bar.setBackground(accentGradient(dp(3)));
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(dp(5), dp(20));
        barLp.setMargins(0, 0, dp(9), 0);
        row.addView(bar, barLp);
        TextView t = tv(text, 19, INK, true);
        t.setPadding(0, 0, 0, 0);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        row.addView(t, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return row;
    }

    private View spacer(int heightDp) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(heightDp)));
        return v;
    }

    private LinearLayout cardLayout() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(15), dp(14), dp(15), dp(14));
        card.setBackground(cardBg(dp(20)));
        elevateCard(card);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, dp(12));
        card.setLayoutParams(lp);
        return card;
    }

    private View emptyCard(int iconRes, String title, String sub) {
        LinearLayout card = cardLayout();
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setPadding(dp(20), dp(16), dp(20), dp(18));
        int[] illus = {R.drawable.illus_empty_leaf, R.drawable.illus_empty_dawn,
                R.drawable.illus_empty_mist};
        ImageView art = new ImageView(this);
        art.setImageResource(illus[Math.abs(title.hashCode()) % illus.length]);
        art.setScaleType(ImageView.ScaleType.CENTER_CROP);
        art.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        GradientDrawable clip = new GradientDrawable();
        clip.setColor(Color.WHITE); clip.setCornerRadius(dp(16));
        art.setBackground(clip);
        art.setClipToOutline(true);
        LinearLayout.LayoutParams artLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(88));
        artLp.setMargins(0, 0, 0, dp(4));
        card.addView(art, artLp);
        FrameLayout iconWrap = new FrameLayout(this);
        iconWrap.setBackground(new Drawable() {
            @Override public void draw(Canvas canvas) {
                Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
                ring.setStyle(Paint.Style.STROKE);
                float cx = getBounds().centerX(), cy = getBounds().centerY();
                for (int i = 0; i < 3; i++) {
                    ring.setColor(accentAlpha(0x2E - i * 0x0C));
                    ring.setStrokeWidth(dpf(1.2f));
                    canvas.drawCircle(cx, cy, dpf(24 + i * 9), ring);
                }
                Paint core = new Paint(Paint.ANTI_ALIAS_FLAG);
                core.setShader(new android.graphics.RadialGradient(cx, cy, dpf(30),
                        accentAlpha(0x59), accentAlpha(0x14),
                        android.graphics.Shader.TileMode.CLAMP));
                canvas.drawCircle(cx, cy, dpf(30), core);
            }
            @Override public void setAlpha(int a) { }
            @Override public void setColorFilter(android.graphics.ColorFilter f) { }
            @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
        });
        ImageView iv = icon(iconRes, TEAL_DEEP, 26);
        FrameLayout.LayoutParams ivLp = new FrameLayout.LayoutParams(dp(26), dp(26));
        ivLp.gravity = Gravity.CENTER;
        iconWrap.addView(iv, ivLp);
        if (dur(1) > 0) {
            iconWrap.animate().translationY(-dpf(4f)).setDuration(dur(1400))
                    .setInterpolator(new android.view.animation.AccelerateDecelerateInterpolator())
                    .withEndAction(new Runnable() {
                        @Override public void run() {
                            iconWrap.animate().translationY(0)
                                    .setDuration(dur(1400)).start();
                        }
                    }).start();
        }
        LinearLayout.LayoutParams wrapLp = new LinearLayout.LayoutParams(dp(72), dp(72));
        wrapLp.gravity = Gravity.CENTER_HORIZONTAL;
        card.addView(iconWrap, wrapLp);
        TextView t = tv(title, 16, INK, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, dp(14), 0, 0);
        card.addView(t);
        if (sub != null && !sub.isEmpty()) {
            TextView s = tv(sub, 13, MUTED, false);
            s.setGravity(Gravity.CENTER);
            s.setPadding(0, dp(4), 0, 0);
            card.addView(s);
        }
        return card;
    }

    private TextView chipView(String text, int bg, int fg) {
        TextView chip = tv(text, 11.5f, fg, true);
        chip.setSingleLine(true);
        chip.setEllipsize(android.text.TextUtils.TruncateAt.END);
        chip.setPadding(dp(8), dp(3), dp(8), dp(3));
        chip.setBackground(rounded(bg, dp(8), 0));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, dp(6), dp(4));
        chip.setLayoutParams(lp);
        return chip;
    }

    private LinearLayout pillButton(int iconRes, String text, boolean primary,
                                    View.OnClickListener listener) {
        LinearLayout btn = new LinearLayout(this);
        btn.setOrientation(LinearLayout.HORIZONTAL);
        btn.setGravity(Gravity.CENTER);
        btn.setPadding(dp(5), 0, dp(5), 0);
        if (primary) {
            btn.setBackground(ripple(accentGradient(dp(14)), 0x33FFFFFF));
            btn.setElevation(dpf(4f));
        } else {
            btn.setBackground(ripple(rounded(SOFT, dp(14), 0), accentAlpha(0x1A)));
        }
        if (iconRes != 0) {
            ImageView iv = icon(iconRes, primary ? ON_ACCENT : TEAL_DEEP, 15);
            btn.addView(iv, new LinearLayout.LayoutParams(dp(15), dp(15)));
        }
        TextView t = tv(text, 13.5f, primary ? ON_ACCENT : TEAL_DEEP, true);
        t.setPadding(iconRes != 0 ? dp(5) : 0, 0, 0, 0);
        t.setSingleLine(true);
        t.setMaxLines(1);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        t.setAutoSizeTextTypeUniformWithConfiguration(11, 14, 1,
                android.util.TypedValue.COMPLEX_UNIT_SP);
        t.setGravity(Gravity.CENTER);
        btn.addView(t);
        btn.setLayoutParams(new LinearLayout.LayoutParams(0, dp(48), 1f));
        feedback(btn);
        btn.setOnClickListener(listener);
        return btn;
    }

    // form helpers
    private LinearLayout formCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(15), dp(14), dp(15), dp(14));
        card.setBackground(cardBg(dp(20)));
        elevateCard(card);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, dp(14));
        card.setLayoutParams(lp);
        return card;
    }

    private TextView formLabel(String text) {
        TextView t = tv(text, 12.5f, MUTED, true);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        t.setPadding(dp(2), dp(3), 0, dp(6));
        t.setLetterSpacing(0.04f);
        return t;
    }

    private View formDivider() {
        View v = new View(this);
        v.setBackgroundColor(LINE);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
        lp.setMargins(0, dp(11), 0, dp(8));
        v.setLayoutParams(lp);
        return v;
    }

    /** Hint must never inherit the field's bold/large text style (v4.7 fix:
     *  plan-title placeholder rendered bold 17sp with cursor over text).
     *  Empty field = normal weight, capped size, light gray; typed text
     *  switches to the field's real size/weight. */
    private void styleInputHint(final EditText e, final float sizeSp,
                                final boolean bold) {
        Runnable apply = new Runnable() {
            @Override public void run() {
                boolean empty = e.getText() == null || e.getText().length() == 0;
                if (empty) {
                    applySans(e, false);
                    e.setTextSize(Math.min(sizeSp, 15f) * fontScalePct / 100f);
                } else {
                    applySans(e, bold);
                    e.setTextSize(sizeSp * fontScalePct / 100f);
                }
            }
        };
        apply.run();
        e.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable s) { apply.run(); }
        });
    }

    private EditText modernInput(String hint, String value, float sizeSp, boolean bold) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setHintTextColor(darkMode ? 0xFFAEAEB2 : 0xFF8E8E93);
        e.setText(value == null ? "" : value);
        e.setMinHeight(dp(50));
        e.setFontFeatureSettings("tnum");
        e.setTextColor(INK);
        e.setBackground(inputBg(false));
        e.setPadding(dp(16), dp(10), dp(14), dp(10));
        e.setSingleLine(false);
        styleInputHint(e, sizeSp, bold);
        if (Build.VERSION.SDK_INT >= 29) {
            GradientDrawable cursor = new GradientDrawable();
            cursor.setColor(TEAL);
            cursor.setCornerRadius(dp(1));
            cursor.setSize(Math.max(2, dp(2)), dp(20));
            e.setTextCursorDrawable(cursor);
        }
        e.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View v, boolean hasFocus) {
                v.setBackground(inputBg(hasFocus));
                // border color only: scaling magnified placeholder text
            }
        });
        return e;
    }

    private LinearLayout chipRow() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(3), 0, dp(3));
        return row;
    }

    private LinearLayout.LayoutParams chipLp() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMargins(dp(3), 0, dp(3), 0);
        return lp;
    }

    private TextView selectChip(String text, boolean selected) {
        TextView chip = tv(text, 14, INK, false);
        chip.setGravity(Gravity.CENTER);
        chip.setSingleLine(true);
        chip.setEllipsize(android.text.TextUtils.TruncateAt.END);
        chip.setAutoSizeTextTypeUniformWithConfiguration(11, 15, 1,
                android.util.TypedValue.COMPLEX_UNIT_SP);
        chip.setPadding(dp(3), dp(7), dp(3), dp(7));
        chip.setIncludeFontPadding(false);
        chip.setMinHeight(dp(46));
        styleSelectChip(chip, selected);
        feedback(chip);
        return chip;
    }

    private void styleSelectChip(TextView chip, boolean selected) {
        Object prev = chip.getTag();
        chip.setTag(selected);
        chip.setSelected(selected);
        if (Build.VERSION.SDK_INT >= 30)
            chip.setStateDescription(selected ? "已选中" : null);
        if (selected && prev != null && !Boolean.TRUE.equals(prev)) {
            chip.setScaleX(0.94f); chip.setScaleY(0.94f);
            chip.animate().scaleX(1f).scaleY(1f).setDuration(dur(260))
                    .setInterpolator(SPRING)
                    .start();
        }
        if (selected) {
            chip.setBackground(ripple(accentGradient(dp(12)), 0x33FFFFFF));
            chip.setTextColor(ON_ACCENT);
            applySans(chip, true);
            chip.setElevation(0);
        } else {
            chip.setBackground(ripple(rounded(SOFT2, dp(10), 0), accentAlpha(0x1A)));
            chip.setTextColor(INK);
            applySans(chip, false);
            chip.setElevation(0);
        }
    }

    private void styleWeekday(TextView circle, boolean selected) {
        if (selected) {
            circle.setBackground(ripple(rounded(ACCENT_FILL, dp(20), 0), 0x33FFFFFF));
            circle.setTextColor(ON_ACCENT);
            circle.setElevation(0);
        } else {
            circle.setBackground(ripple(rounded(SOFT2, dp(16), 0), accentAlpha(0x1A)));
            circle.setTextColor(MUTED);
            circle.setElevation(0);
        }
    }

    private LinearLayout pillField(int iconRes, String text) {
        LinearLayout pill = new LinearLayout(this);
        pill.setOrientation(LinearLayout.HORIZONTAL);
        pill.setGravity(Gravity.CENTER_VERTICAL);
        pill.setPadding(dp(12), dp(13), dp(10), dp(13));
        pill.setBackground(ripple(inputBg(false), accentAlpha(0x1A)));
        ImageView iv = icon(iconRes, TEAL, 18);
        pill.addView(iv, new LinearLayout.LayoutParams(dp(18), dp(18)));
        TextView t = tv(text, 15, INK, true);
        // v5.1: date/time must never wrap ("12月30日 周/三", "16:5/6"):
        // one line, shrink to fit instead of breaking.
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        t.setIncludeFontPadding(false);
        t.setAutoSizeTextTypeUniformWithConfiguration(12, 15, 1,
                android.util.TypedValue.COMPLEX_UNIT_SP);
        t.setPadding(dp(8), 0, dp(2), 0);
        pill.addView(t, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        ImageView chev = icon(R.drawable.ic_chevron, FAINT, 16);
        pill.addView(chev, new LinearLayout.LayoutParams(dp(16), dp(16)));
        feedback(pill);
        return pill;
    }

    private View stepButton(String glyph, View.OnClickListener listener) {
        FrameLayout btn = new FrameLayout(this);
        btn.setBackground(ripple(rounded(SOFT, dp(24), 0), accentAlpha(0x1A)));
        btn.setContentDescription("＋".equals(glyph) ? "增加" : "减少");
        TextView t = tv(glyph, 19, TEAL_DEEP, true);
        t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 19);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, 0, 0, dp(2));
        btn.addView(t, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        btn.setLayoutParams(new LinearLayout.LayoutParams(dp(48), dp(48)));
        feedback(btn);
        btn.setOnClickListener(listener);
        return btn;
    }

    private String fmtMinuteOfDay(int minuteOfDay) {
        return String.format("%02d:%02d", minuteOfDay / 60, minuteOfDay % 60);
    }

    // ---------- v4.6 unified component library ----------
    private GradientDrawable inputBg(boolean focused) {
        GradientDrawable d = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                darkMode ? new int[]{0xFF2A2A2E, 0xFF232327}
                        : new int[]{0xFFFFFFFF, tint(TEAL_BRIGHT, 0.93f)});
        d.setCornerRadius(dp(14) * cornerPct / 100f);
        d.setStroke(Math.max(1, dp(focused ? 2 : 1)),
                focused ? TEAL : (darkMode ? 0x33FFFFFF : 0x240B6B6B));
        return d;
    }
    /** Styled slider: thick rounded track + big white thumb with teal ring. */
    private void styleSeekBar(SeekBar seek) {
        try {
            GradientDrawable track = new GradientDrawable();
            track.setColor(darkMode ? 0xFF3A3A3E : SOFT2);
            track.setCornerRadius(dp(4));
            track.setSize(0, dp(8));
            GradientDrawable fill = new GradientDrawable(
                    GradientDrawable.Orientation.LEFT_RIGHT,
                    new int[]{TEAL_BRIGHT, ACCENT_FILL});
            fill.setCornerRadius(dp(4));
            fill.setSize(0, dp(8));
            android.graphics.drawable.ClipDrawable clip =
                    new android.graphics.drawable.ClipDrawable(fill,
                            Gravity.START, android.graphics.drawable.ClipDrawable.HORIZONTAL);
            android.graphics.drawable.LayerDrawable layers =
                    new android.graphics.drawable.LayerDrawable(
                            new Drawable[]{track, clip});
            layers.setId(0, android.R.id.background);
            layers.setId(1, android.R.id.progress);
            seek.setProgressDrawable(layers);
            GradientDrawable thumb = new GradientDrawable();
            thumb.setShape(GradientDrawable.OVAL);
            thumb.setColor(Color.WHITE);
            thumb.setStroke(dp(3), TEAL);
            thumb.setSize(dp(26), dp(26));
            seek.setThumb(thumb);
            seek.setSplitTrack(false);
            seek.setPadding(dp(14), dp(14), dp(14), dp(14));
            seek.setMinimumHeight(dp(48));
        } catch (Exception ignored) { }
    }
    private String fmtBytes(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024)
            return String.format("%.0f KB", bytes / 1024.0);
        return String.format("%.2f MB", bytes / 1048576.0);
    }
    private long localDataBytes(JSONObject root) {
        try {
            java.io.File f = new java.io.File(getFilesDir(), "qingyouji.json");
            if (f.exists() && f.length() > 0) return f.length();
        } catch (Exception ignored) { }
        try { return root.toString().getBytes("UTF-8").length; }
        catch (Exception e) { return root.toString().length(); }
    }
    private int totalRecordCount(JSONObject root) {
        String[] keys = {"plans","history","timers","health","workouts","courses",
                "diary","timings","habits","expenses","countdowns","notes"};
        int n = 0;
        for (String k : keys) {
            org.json.JSONArray a = root.optJSONArray(k);
            if (a != null) n += a.length();
        }
        return n;
    }

    private void toast(String text) {
        try {
            LinearLayout box = new LinearLayout(this);
            box.setOrientation(LinearLayout.HORIZONTAL);
            box.setGravity(Gravity.CENTER_VERTICAL);
            box.setPadding(dp(16), dp(12), dp(18), dp(12));
            box.setBackground(glassBg(dp(24)));
            box.setElevation(dpf(6f));
            boolean error = text.contains("失败") || text.contains("错误")
                    || text.contains("无法") || text.contains("请先")
                    || text.contains("请填写") || text.contains("先写")
                    || text.contains("先填");
            FrameLayout dot = new FrameLayout(this);
            if (error) {
                GradientDrawable rd = new GradientDrawable(
                        GradientDrawable.Orientation.TL_BR,
                        new int[]{0xFFE5484D, 0xFFC62F35});
                rd.setCornerRadius(dp(12));
                dot.setBackground(rd);
            } else {
                dot.setBackground(accentGradient(dp(12)));
            }
            ImageView ck = icon(error ? R.drawable.ic_close : R.drawable.ic_check,
                    ON_ACCENT, 13);
            FrameLayout.LayoutParams ckLp = new FrameLayout.LayoutParams(dp(13), dp(13));
            ckLp.gravity = Gravity.CENTER;
            dot.addView(ck, ckLp);
            box.addView(dot, new LinearLayout.LayoutParams(dp(24), dp(24)));
            TextView t = tv(text, 14.5f, INK, true);
            t.setPadding(dp(10), 0, 0, 0);
            box.addView(t);
            Toast toast = new Toast(this);
            toast.setDuration(text.length() > 18 ? Toast.LENGTH_LONG : Toast.LENGTH_SHORT);
            toast.setView(box);
            toast.setGravity(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL, 0, dp(110));
            toast.show();
        } catch (Exception e) {
            Toast.makeText(this, text, Toast.LENGTH_SHORT).show();
        }
    }
}
