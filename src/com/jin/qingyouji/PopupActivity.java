package com.jin.qingyouji;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

/**
 * Full-screen reminder popup (background/locked case). Reminders that fire
 * close together queue up and are shown one by one; handling one reveals
 * the next so none expires unseen. The X closes with a brief snooze.
 */
public class PopupActivity extends Activity {
    private String type;
    private String id;
    private int[] accent = Store.ACCENTS[0];
    private boolean dark = false;
    private TextView queueBadge;
    private static PopupActivity instance;
    /** v4.8 states: do / snooze / skip / close-X / tap-outside /
     *  swipe-down / back. Outside, swipe, X and back all mean the same
     *  human thing: hide for now, remind again in 5 minutes (1 for the
     *  test reminder) — never force a button, never silently expire.
     *  handled guards against double-taps firing two states. */
    private boolean handled = false;
    private long shownAt = 0;
    private View popupCard;
    private int queueCount = 1;
    private String curTitle = "提醒", curBody = "";

    /** If a popup is already open, refresh its queue badge. */
    public static boolean refreshQueueBadge() {
        PopupActivity a = instance;
        if (a == null) return false;
        a.runOnUiThread(new Runnable() {
            @Override public void run() { a.updateQueueBadge(); }
        });
        return true;
    }

    private void updateQueueBadge() {
        if (queueBadge == null) return;
        int n = Store.reminderQueue(Store.load(this)).length();
        queueCount = Math.max(1, n);
        queueBadge.setText(n > 1 ? "后面还有 " + (n - 1) + " 条提醒，处理完这条就轮到它" : "");
        queueBadge.setVisibility(n > 1 ? View.VISIBLE : View.GONE);
    }

    @Override
    protected void onDestroy() {
        if (instance == this) instance = null;
        super.onDestroy();
    }

    /** After handling the current reminder: show next queued, else finish. */
    private boolean claim() {
        if (handled) return false;
        handled = true;
        return true;
    }

    /** Hide-for-now state shared by X / outside tap / swipe / back.
     *  v4.9 crash fix: never finish()/setContentView() synchronously
     *  inside touch/click dispatch (mutating the hierarchy mid-dispatch
     *  crashes on some OEM builds — the reported 隐去闪退). Claim first,
     *  then post the real work to the next frame; any failure still
     *  finishes cleanly instead of taking the process down. */
    private void hideForNow(final String toastText) {
        if (!claim()) return;
        final String t = type, i = id;
        final String title = curTitle, body = curBody;
        final int brief = "test".equals(t) ? 1 : 5;
        final long until = System.currentTimeMillis() + brief * 60000L;
        // v5.0: shrink toward the bottom-left corner (transform/opacity
        // only, hardware layer, 180ms) — the reminder tucks into the
        // corner dock chip in the app instead of vanishing. All
        // load/save/alarm work runs off the UI thread; the old path
        // did it inline and read as 卡顿.
        final View card = popupCard;
        Runnable finishHide = new Runnable() {
            @Override public void run() {
                final boolean single = queueCount <= 1;
                new Thread(new Runnable() {
                    @Override public void run() {
                        try {
                            JSONObject root = Store.load(PopupActivity.this);
                            Store.removeQueuedReminder(root, t, i);
                            Store.setDockedReminder(root, t, i, title, body, until);
                            Store.save(PopupActivity.this, root);
                            if ("test".equals(t)) Scheduler.snoozeTest(PopupActivity.this);
                            else if ("timer".equals(t))
                                Scheduler.snoozeTimer(PopupActivity.this, i, brief);
                            else Scheduler.snoozePlan(PopupActivity.this, i, brief);
                        } catch (Exception ignored) {}
                        if (!single) runOnUiThread(new Runnable() {
                            @Override public void run() { advanceQueue(); }
                        });
                    }
                }).start();
                try {
                    Toast.makeText(PopupActivity.this, toastText,
                            Toast.LENGTH_SHORT).show();
                } catch (Exception ignored) {}
                if (single) { overridePendingTransition(0, 0); finish(); }
            }
        };
        if (card == null || reduceMotion()) {
            finishHide.run();
        } else {
            card.setLayerType(View.LAYER_TYPE_HARDWARE, null);
            card.animate().cancel();
            card.animate().translationX(-dp(140)).translationY(dp(220))
                    .scaleX(0.45f).scaleY(0.45f).alpha(0f)
                    .setDuration(180)
                    .setInterpolator(new android.view.animation
                            .PathInterpolator(0.55f, 0f, 1f, 0.45f))
                    .withEndAction(finishHide).start();
        }
    }

    /** Same deferral for do/snooze/skip buttons. */
    private void actAndAdvance(final Runnable action, final String toastText) {
        if (!claim()) return;
        final View card = popupCard;
        Runnable go = new Runnable() {
            @Override public void run() {
                final boolean single = queueCount <= 1;
                final String t = type, i = id;
                new Thread(new Runnable() {
                    @Override public void run() {
                        try {
                            JSONObject root = Store.load(PopupActivity.this);
                            Store.removeQueuedReminder(root, t, i);
                            Store.clearDockedReminder(root);
                            Store.save(PopupActivity.this, root);
                        } catch (Exception ignored) {}
                        try { action.run(); } catch (Exception ignored) {}
                        if (!single) runOnUiThread(new Runnable() {
                            @Override public void run() { advanceQueue(); }
                        });
                    }
                }).start();
                try {
                    Toast.makeText(PopupActivity.this, toastText,
                            Toast.LENGTH_SHORT).show();
                } catch (Exception ignored) {}
                if (single) { overridePendingTransition(0, 0); finish(); }
            }
        };
        if (card == null || reduceMotion()) {
            go.run();
        } else {
            card.setLayerType(View.LAYER_TYPE_HARDWARE, null);
            card.animate().cancel();
            card.animate().translationY(dp(60)).alpha(0f).setDuration(160)
                    .setInterpolator(new android.view.animation
                            .PathInterpolator(0.55f, 0f, 1f, 0.45f))
                    .withEndAction(go).start();
        }
    }

    private void advanceQueue() {
        if (isFinishing() || isDestroyed()) return;
        try {
            JSONObject root = Store.load(this);
            Store.removeQueuedReminder(root, type, id);
            Store.pruneReminderQueue(root, System.currentTimeMillis());
            JSONObject next = Store.peekReminder(root);
            Store.save(this, root);
            if (next == null) {
                overridePendingTransition(0, 0);
                finish();
            } else {
                type = next.optString("type", "plan");
                id = next.optString("id", "");
                buildUi();
            }
        } catch (Exception e) {
            finish();
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
        }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                | WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);

        type = getIntent().getStringExtra(Scheduler.EXTRA_TYPE);
        id = getIntent().getStringExtra(Scheduler.EXTRA_ID);
        if (type == null) type = "plan";
        if (id == null) id = "";
        instance = this;
        // Drop stale/hidden entries first so opening never greets with an
        // old reminder by default.
        JSONObject root0 = Store.load(this);
        if (Store.pruneReminderQueue(root0, System.currentTimeMillis()))
            Store.save(this, root0);
        // Show the queue head (earliest unhandled), not necessarily this intent.
        JSONObject head = Store.peekReminder(Store.load(this));
        if (head != null) {
            type = head.optString("type", type);
            id = head.optString("id", id);
        }
        buildUi();
    }

    private void buildUi() {
        handled = false;
        shownAt = System.currentTimeMillis();
        // v5.1 single surface: the popup is showing, so its
        // notification (the full-screen launch mechanism) goes away.
        // Handling/hiding also cancels via Scheduler paths.
        Scheduler.cancelNotification(this, type, id);

        JSONObject root = Store.load(this);
        final JSONObject settings = Store.settings(root);
        final int snoozeMin = "test".equals(type) ? 1
                : "timer".equals(type)
                ? Store.timerSnooze(Store.findTimer(root, id))
                : Store.planSnooze(Store.findPlan(root, id));
        accent = Store.ACCENTS[Store.accentIndex(settings)];
        dark = Store.isDark(this, settings);
        String title = "提醒";
        String detail = "";
        if ("test".equals(type)) {
            title = "测试提醒";
            detail = "提醒链路正常：闹钟触发，提醒到了。\n点「" + Store.labelDo(settings) + "」关闭；点外面先隐去，1 分钟后再提醒。";
        } else if ("timer".equals(type)) {
            JSONObject t = Store.findTimer(root, id);
            if (t != null) {
                title = t.optString("title", "快捷提醒");
                detail = "快捷提醒 · " + Store.fmtDateTime(t.optLong("triggerAt"))
                        + (t.optInt("intervalMinutes", 0) > 0
                        ? "\n每" + t.optInt("intervalMinutes") + "分钟重复，"
                        + String.format("%02d:%02d", t.optInt("windowStartMin", 540) / 60,
                        t.optInt("windowStartMin", 540) % 60)
                        + "–"
                        + String.format("%02d:%02d", t.optInt("windowEndMin", 1080) / 60,
                        t.optInt("windowEndMin", 1080) % 60)
                        : "");
            }
        } else {
            JSONObject p = Store.findPlan(root, id);
            if (p != null) {
                title = p.optString("title", "规划提醒");
                detail = Store.fmtDateTime(p.optLong("due")) + " · "
                        + p.optString("category", "其他") + " · " + Store.repeatLabel(p)
                        + ("重要".equals(p.optString("priority")) ? " · 重要" : "")
                        + (p.optString("note").isEmpty() ? "" : "\n\n" + p.optString("note"));
            }
        }

        // v3.2: AA accent fill/label pair, same rule as MainActivity
        accentFill = dark ? accent[2]
                : darkenForContrast(accent[0], Color.WHITE, 5.2);
        onAccent = dark ? 0xFF0B0B0D : Color.WHITE;
        accentText = dark ? accent[2] : accentFill;
        // modern popup: deep teal gradient backdrop + white card
        FrameLayout backdrop = new FrameLayout(this);
        GradientDrawable backdropBg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{accent[1], accent[0], accent[2]});
        backdrop.setBackground(backdropBg);
        backdrop.setPadding(dp(24), dp(24), dp(24), dp(24));

        curTitle = title;
        curBody = detail;
        LinearLayout card = new LinearLayout(this);
        popupCard = card;
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setPadding(dp(24), dp(22), dp(24), dp(18));
        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setColor(dark ? 0xFF16232A : Color.WHITE);
        cardBg.setCornerRadius(dp(30));
        card.setBackground(cardBg);
        card.setElevation(dp(12));
        int screenWidth = getResources().getDisplayMetrics().widthPixels;
        FrameLayout.LayoutParams cardLp = new FrameLayout.LayoutParams(
                Math.min(screenWidth - dp(48), dp(520)),
                FrameLayout.LayoutParams.WRAP_CONTENT);
        cardLp.gravity = Gravity.CENTER;
        backdrop.addView(card, cardLp);
        backdrop.setContentDescription("点外面先隐去，5 分钟后再提醒");
        backdrop.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                // 700ms guard: ignore the tap that was already in flight
                // when the popup appeared (also resets per queued item).
                if (System.currentTimeMillis() - shownAt < 700) return;
                int n = Store.reminderQueue(Store.load(PopupActivity.this)).length();
                hideForNow("先隐去，5 分钟后再提醒你"
                        + (n > 1 ? "（后面还有 " + (n - 1) + " 条）" : ""));
            }
        });
        // Taps on the card itself (title/detail/empty area) stay;
        // a clear downward swipe on the card also hides it.
        card.setOnTouchListener(new View.OnTouchListener() {
            float downY = 0;
            @Override public boolean onTouch(View v, MotionEvent ev) {
                if (ev.getActionMasked() == MotionEvent.ACTION_DOWN) {
                    downY = ev.getRawY();
                    v.setLayerType(View.LAYER_TYPE_HARDWARE, null);
                    return true;
                }
                if (ev.getActionMasked() == MotionEvent.ACTION_MOVE) {
                    float dy = Math.max(0, ev.getRawY() - downY);
                    v.setTranslationY(dy * 0.6f);
                    v.setAlpha(Math.max(0.45f, 1f - dy / (dp(320) * 1f)));
                    return true;
                }
                if (ev.getActionMasked() == MotionEvent.ACTION_UP
                        || ev.getActionMasked() == MotionEvent.ACTION_CANCEL) {
                    float dy = ev.getRawY() - downY;
                    if (dy > dp(88)) {
                        hideForNow("先隐去，5 分钟后再提醒你");
                    } else {
                        v.animate().translationY(0).alpha(1f)
                                .setDuration(reduceMotion() ? 0 : 160)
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

        FrameLayout bellWrap = new FrameLayout(this);
        GradientDrawable bellBg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR, new int[]{accentFill, accentFill});
        bellBg.setShape(GradientDrawable.OVAL);
        bellWrap.setBackground(bellBg);
        bellWrap.setElevation(dp(6));
        // Google Material Symbols Rounded (Apache-2.0), bundled full font
        TextView bellIcon = new TextView(this);
        bellIcon.setText("\ue7f5"); // notifications
        bellIcon.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 36);
        bellIcon.setTextColor(onAccent);
        bellIcon.setGravity(Gravity.CENTER);
        bellIcon.setIncludeFontPadding(false);
        try {
            bellIcon.setTypeface(getResources().getFont(R.font.material_symbols));
            if (Build.VERSION.SDK_INT >= 26)
                bellIcon.setFontVariationSettings("'FILL' 1,'wght' 500,'opsz' 40");
        } catch (Exception ignored) {}
        FrameLayout.LayoutParams bellLp = new FrameLayout.LayoutParams(dp(44), dp(44));
        bellLp.gravity = Gravity.CENTER;
        bellWrap.addView(bellIcon, bellLp);
        LinearLayout.LayoutParams bellWrapLp = new LinearLayout.LayoutParams(dp(64), dp(64));
        bellWrapLp.gravity = Gravity.CENTER_HORIZONTAL;
        card.addView(bellWrap, bellWrapLp);

        TextView kicker = new TextView(this);
        kicker.setText("青悠记提醒");
        kicker.setTextSize(13);
        kicker.setTextColor(accentText);
        kicker.setTypeface(Typeface.DEFAULT_BOLD);
        kicker.setGravity(Gravity.CENTER);
        kicker.setPadding(0, dp(18), 0, 0);
        card.addView(kicker);

        queueBadge = new TextView(this);
        queueBadge.setTextSize(13);
        queueBadge.setTextColor(accentText);
        queueBadge.setTypeface(Typeface.DEFAULT_BOLD);
        queueBadge.setGravity(Gravity.CENTER);
        queueBadge.setPadding(0, dp(6), 0, 0);
        queueBadge.setVisibility(View.GONE);
        card.addView(queueBadge);
        updateQueueBadge();

        // close X: brief snooze, item stays pending (never expires unseen)
        TextView closeX = new TextView(this);
        closeX.setText("✕");
        closeX.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 17);
        closeX.setTextColor(dark ? 0xFF9DB3AF : 0xFF52665F);
        closeX.setGravity(Gravity.CENTER);
        GradientDrawable closeBg = new GradientDrawable();
        closeBg.setShape(GradientDrawable.OVAL);
        closeBg.setColor(dark ? 0xFF1C2E36 : 0xFFEFF7F5);
        closeX.setBackground(closeBg);
        closeX.setContentDescription("关闭，5 分钟后再提醒");
        FrameLayout.LayoutParams closeLp = new FrameLayout.LayoutParams(dp(48), dp(48));
        closeLp.gravity = Gravity.TOP | Gravity.END;
        closeLp.setMargins(0, dp(14), dp(14), 0);
        backdrop.addView(closeX, closeLp);
        closeX.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                hideForNow(("test".equals(type) ? 1 : 5) + " 分钟后再提醒你");
            }
        });

        TextView titleView = new TextView(this);
        titleView.setText(title);
        titleView.setTextSize(27);
        titleView.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        titleView.setTextColor(dark ? 0xFFE8F1EF : 0xFF1C2E2C);
        titleView.setGravity(Gravity.CENTER);
        titleView.setMaxLines(2);
        titleView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        titleView.setPadding(0, dp(6), 0, dp(8));
        card.addView(titleView);

        TextView detailView = new TextView(this);
        detailView.setText(detail);
        detailView.setTextSize(15);
        detailView.setTextColor(dark ? 0xFF9DB3AF : 0xFF52665F);
        detailView.setGravity(Gravity.CENTER);
        detailView.setLineSpacing(dp(3), 1f);
        detailView.setMaxLines(4);
        detailView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        detailView.setPadding(0, 0, 0, dp(18));
        card.addView(detailView);

        card.addView(makeButton(Store.labelDo(settings), true, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                final String t = type, i = id;
                actAndAdvance(new Runnable() {
                    @Override public void run() {
                        if ("test".equals(t)) Scheduler.cancelTest(PopupActivity.this);
                        else if ("timer".equals(t)) Scheduler.completeTimer(PopupActivity.this, i);
                        else Scheduler.completePlan(PopupActivity.this, i);
                    }
                }, "test".equals(t) ? "测试完成" : "已记录完成，保留在今天安排里");
            }
        }));
        card.addView(makeButton(Store.labelSnooze(settings) + " · " + snoozeMin + " 分钟", false,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        final String t = type, i = id;
                        actAndAdvance(new Runnable() {
                            @Override public void run() {
                                if ("test".equals(t)) Scheduler.snoozeTest(PopupActivity.this);
                                else if ("timer".equals(t))
                                    Scheduler.snoozeTimer(PopupActivity.this, i, snoozeMin);
                                else Scheduler.snoozePlan(PopupActivity.this, i, snoozeMin);
                            }
                        }, snoozeMin + " 分钟后再提醒你");
                    }
                }));
        card.addView(makeButton(Store.labelSkip(settings), false, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                final String t = type, i = id;
                actAndAdvance(new Runnable() {
                    @Override public void run() {
                        if ("test".equals(t)) Scheduler.cancelTest(PopupActivity.this);
                        else if ("timer".equals(t)) Scheduler.skipTimer(PopupActivity.this, i);
                        else Scheduler.skipPlan(PopupActivity.this, i);
                    }
                }, "test".equals(t) ? "测试已关闭" : "好，今天跳过它");
            }
        }));

        TextView hint = new TextView(this);
        hint.setText("点外面或下滑卡片，收起到角落，5 分钟后再提醒");
        hint.setTextSize(12.5f);
        hint.setTextColor(dark ? 0xFF9DB3AF : 0xFF7A8B86);
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(0, dp(10), 0, 0);
        card.addView(hint);

        LinearLayout rootLayout = new LinearLayout(this);
        rootLayout.addView(backdrop, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT));

        setContentView(rootLayout);
        boolean reduceMotion = reduceMotion();
        card.setAlpha(0f);
        card.setScaleX(0.95f);
        card.setScaleY(0.95f);
        card.setTranslationY(dp(18));
        card.setLayerType(View.LAYER_TYPE_HARDWARE, null);
        card.animate().alpha(1f).scaleX(1f).scaleY(1f).translationY(0)
                .setDuration(reduceMotion ? 0 : 320)
                .withEndAction(new Runnable() {
                    @Override public void run() {
                        card.setLayerType(View.LAYER_TYPE_NONE, null);
                    }
                })
                .setInterpolator(new android.view.animation.PathInterpolator(
                        0.32f, 0.72f, 0f, 1f))
                .start();
        bellWrap.setScaleX(0.85f);
        bellWrap.setScaleY(0.85f);
        bellWrap.animate().scaleX(1f).scaleY(1f)
                .setDuration(reduceMotion ? 0 : 320)
                .setStartDelay(reduceMotion ? 0 : 60)
                .setInterpolator(new android.view.animation.OvershootInterpolator(1.2f))
                .start();
        if (Store.vibrateOn(settings)) vibrate();
    }

    @Override
    public void onBackPressed() {
        // Back = hide for now (same as X / outside tap), never expiry.
        // If already handled (double back), just leave.
        if (handled) { finish(); return; }
        hideForNow(("test".equals(type) ? 1 : 5) + " 分钟后再提醒你");
    }

    /** System "remove animations" (animator duration scale 0). */
    private boolean reduceMotion() {
        try {
            return android.provider.Settings.Global.getFloat(
                    getContentResolver(),
                    android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
                    1f) == 0f;
        } catch (Exception ignored) {
            return false;
        }
    }

    private TextView makeButton(String text, boolean primary, View.OnClickListener listener) {
        TextView b = new TextView(this);
        b.setGravity(Gravity.CENTER);
        b.setSingleLine(true);
        b.setEllipsize(android.text.TextUtils.TruncateAt.END);
        b.setAutoSizeTextTypeUniformWithConfiguration(13, 17, 1,
                android.util.TypedValue.COMPLEX_UNIT_SP);
        b.setText(text);
        b.setTextSize(16.5f);
        b.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        GradientDrawable d;
        if (primary) {
            d = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                    new int[]{accentFill, accentFill});
            b.setTextColor(onAccent);
            b.setElevation(dp(4));
        } else {
            d = new GradientDrawable();
            d.setColor(dark ? 0xFF1C2E36 : 0xFFEFF7F5);
            b.setTextColor(dark ? 0xFFBFE3DE : accentText);
        }
        d.setCornerRadius(dp(28));
        b.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(
                        primary ? 0x33FFFFFF : 0x220FB5BA), d, null));
        b.setOnTouchListener(new View.OnTouchListener() {
            @Override public boolean onTouch(View view, MotionEvent e) {
                int action = e.getActionMasked();
                // Same press micro-interaction as MainActivity.feedback():
                // 0.975 scale, apple ease, instant under reduced motion.
                if (action == MotionEvent.ACTION_DOWN) {
                    view.animate().cancel();
                    view.animate().scaleX(0.975f).scaleY(0.975f)
                            .setDuration(reduceMotion() ? 0 : 100)
                            .setInterpolator(new android.view.animation
                                    .PathInterpolator(0.32f, 0.72f, 0f, 1f))
                            .start();
                    view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                } else if (action == MotionEvent.ACTION_UP
                        || action == MotionEvent.ACTION_CANCEL) {
                    view.animate().cancel();
                    view.animate().scaleX(1f).scaleY(1f)
                            .setDuration(reduceMotion() ? 0 : 160)
                            .setInterpolator(new android.view.animation
                                    .PathInterpolator(0.32f, 0.72f, 0f, 1f))
                            .start();
                }
                return false;
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(56));
        lp.setMargins(0, dp(5), 0, dp(5));
        b.setLayoutParams(lp);
        b.setOnClickListener(listener);
        return b;
    }

    private void vibrate() {
        try {
            Vibrator v = (Vibrator) getSystemService(VIBRATOR_SERVICE);
            if (v != null) {
                v.vibrate(VibrationEffect.createWaveform(new long[]{0, 400, 200, 400}, -1));
            }
        } catch (Exception ignored) {
        }
    }

    private int accentFill, onAccent, accentText;

    private static int darkenForContrast(int color, int fg, double target) {
        int c = color;
        for (int i = 0; i < 24; i++) {
            double la = luminance(c), lb = luminance(fg);
            if ((Math.max(la, lb) + 0.05) / (Math.min(la, lb) + 0.05) >= target)
                break;
            c = Color.rgb((int) (Color.red(c) * 0.96f),
                    (int) (Color.green(c) * 0.96f),
                    (int) (Color.blue(c) * 0.96f));
        }
        return c;
    }

    private static double luminance(int c) {
        double[] ch = {Color.red(c) / 255.0, Color.green(c) / 255.0,
                Color.blue(c) / 255.0};
        for (int i = 0; i < 3; i++)
            ch[i] = ch[i] <= 0.03928 ? ch[i] / 12.92
                    : Math.pow((ch[i] + 0.055) / 1.055, 2.4);
        return 0.2126 * ch[0] + 0.7152 * ch[1] + 0.0722 * ch[2];
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }
}
