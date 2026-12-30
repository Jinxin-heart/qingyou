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

/** Full-screen reminder popup. The user must manually choose an action to close it. */
public class PopupActivity extends Activity {
    private String type;
    private String id;
    private int[] accent = Store.ACCENTS[0];
    private boolean dark = false;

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
            detail = "提醒链路正常：闹钟触发、通知和弹窗都到了。\n点「" + Store.labelDo(settings) + "」或「" + Store.labelSkip(settings) + "」关闭，点「" + Store.labelSnooze(settings) + "」1 分钟后再测一次。";
        } else if ("timer".equals(type)) {
            JSONObject t = Store.findTimer(root, id);
            if (t != null) {
                title = t.optString("title", "短时提醒");
                detail = "短时提醒 · " + Store.fmtDateTime(t.optLong("triggerAt"))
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

        // modern popup: deep teal gradient backdrop + white card
        FrameLayout backdrop = new FrameLayout(this);
        GradientDrawable backdropBg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{accent[1], accent[0], accent[2]});
        backdrop.setBackground(backdropBg);
        backdrop.setPadding(dp(24), dp(24), dp(24), dp(24));

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setPadding(dp(26), dp(30), dp(26), dp(24));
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

        FrameLayout bellWrap = new FrameLayout(this);
        GradientDrawable bellBg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR, new int[]{accent[0], accent[2]});
        bellBg.setShape(GradientDrawable.OVAL);
        bellWrap.setBackground(bellBg);
        bellWrap.setElevation(dp(6));
        android.widget.ImageView bellIcon = new android.widget.ImageView(this);
        android.graphics.drawable.Drawable bellDrawable =
                getResources().getDrawable(R.drawable.ic_bell, getTheme()).mutate();
        bellDrawable.setTint(Color.WHITE);
        bellIcon.setImageDrawable(bellDrawable);
        FrameLayout.LayoutParams bellLp = new FrameLayout.LayoutParams(dp(34), dp(34));
        bellLp.gravity = Gravity.CENTER;
        bellWrap.addView(bellIcon, bellLp);
        LinearLayout.LayoutParams bellWrapLp = new LinearLayout.LayoutParams(dp(76), dp(76));
        bellWrapLp.gravity = Gravity.CENTER_HORIZONTAL;
        card.addView(bellWrap, bellWrapLp);

        TextView kicker = new TextView(this);
        kicker.setText("青悠记提醒");
        kicker.setTextSize(13);
        kicker.setTextColor(accent[0]);
        kicker.setTypeface(Typeface.DEFAULT_BOLD);
        kicker.setGravity(Gravity.CENTER);
        kicker.setPadding(0, dp(18), 0, 0);
        card.addView(kicker);

        TextView titleView = new TextView(this);
        titleView.setText(title);
        titleView.setTextSize(27);
        titleView.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        titleView.setTextColor(dark ? 0xFFE8F1EF : 0xFF1C2E2C);
        titleView.setGravity(Gravity.CENTER);
        titleView.setPadding(0, dp(6), 0, dp(8));
        card.addView(titleView);

        TextView detailView = new TextView(this);
        detailView.setText(detail);
        detailView.setTextSize(15);
        detailView.setTextColor(dark ? 0xFF9DB3AF : 0xFF6E8380);
        detailView.setGravity(Gravity.CENTER);
        detailView.setLineSpacing(dp(3), 1f);
        detailView.setPadding(0, 0, 0, dp(24));
        card.addView(detailView);

        card.addView(makeButton(Store.labelDo(settings), true, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if ("test".equals(type)) Scheduler.cancelTest(PopupActivity.this);
                else if ("timer".equals(type)) Scheduler.completeTimer(PopupActivity.this, id);
                else Scheduler.completePlan(PopupActivity.this, id);
                Toast.makeText(PopupActivity.this,
                        "test".equals(type) ? "测试完成" : "已记录完成，记入统计",
                        Toast.LENGTH_SHORT).show();
                finish();
            }
        }));
        card.addView(makeButton(Store.labelSnooze(settings) + " · " + snoozeMin + " 分钟", false,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        if ("test".equals(type)) {
                            Scheduler.snoozeTest(PopupActivity.this);
                        } else if ("timer".equals(type)) {
                            Scheduler.snoozeTimer(PopupActivity.this, id, snoozeMin);
                        } else {
                            Scheduler.snoozePlan(PopupActivity.this, id, snoozeMin);
                        }
                        Toast.makeText(PopupActivity.this,
                                snoozeMin + " 分钟后再提醒你", Toast.LENGTH_SHORT).show();
                        finish();
                    }
                }));
        card.addView(makeButton(Store.labelSkip(settings), false, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if ("test".equals(type)) Scheduler.cancelTest(PopupActivity.this);
                else if ("timer".equals(type)) Scheduler.skipTimer(PopupActivity.this, id);
                else Scheduler.skipPlan(PopupActivity.this, id);
                Toast.makeText(PopupActivity.this,
                        "test".equals(type) ? "测试已关闭" : "好，今天跳过它",
                        Toast.LENGTH_SHORT).show();
                finish();
            }
        }));

        LinearLayout rootLayout = new LinearLayout(this);
        rootLayout.addView(backdrop, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT));

        setContentView(rootLayout);
        card.setAlpha(0f);
        card.setScaleX(0.92f);
        card.setScaleY(0.92f);
        card.setTranslationY(dp(24));
        card.animate().alpha(1f).scaleX(1f).scaleY(1f).translationY(0)
                .setDuration(340)
                .setInterpolator(new android.view.animation.DecelerateInterpolator(1.7f))
                .start();
        bellWrap.setScaleX(0.6f);
        bellWrap.setScaleY(0.6f);
        bellWrap.animate().scaleX(1f).scaleY(1f).setDuration(420).setStartDelay(90)
                .setInterpolator(new android.view.animation.OvershootInterpolator(1.6f))
                .start();
        if (Store.vibrateOn(settings)) vibrate();
    }

    @Override
    public void onBackPressed() {
        // Must pick an action — no silent dismissal.
        JSONObject st = Store.settings(Store.load(this));
        Toast.makeText(this, "请选择：" + Store.labelDo(st) + "、" + Store.labelSnooze(st) + "，或" + Store.labelSkip(st), Toast.LENGTH_SHORT).show();
    }

    private TextView makeButton(String text, boolean primary, View.OnClickListener listener) {
        TextView b = new TextView(this);
        b.setGravity(Gravity.CENTER);
        b.setSingleLine(true);
        b.setText(text);
        b.setTextSize(16.5f);
        b.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        GradientDrawable d;
        if (primary) {
            d = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                    new int[]{accent[0], accent[2]});
            b.setTextColor(Color.WHITE);
            b.setElevation(dp(4));
        } else {
            d = new GradientDrawable();
            d.setColor(dark ? 0xFF1C2E36 : 0xFFEFF7F5);
            b.setTextColor(dark ? 0xFFBFE3DE : accent[1]);
        }
        d.setCornerRadius(dp(28));
        b.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(
                        primary ? 0x33FFFFFF : 0x220FB5BA), d, null));
        b.setOnTouchListener(new View.OnTouchListener() {
            @Override public boolean onTouch(View view, MotionEvent e) {
                int action = e.getActionMasked();
                if (action == MotionEvent.ACTION_DOWN) {
                    view.animate().scaleX(0.97f).scaleY(0.97f).setDuration(90).start();
                    view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                } else if (action == MotionEvent.ACTION_UP
                        || action == MotionEvent.ACTION_CANCEL) {
                    view.animate().scaleX(1f).scaleY(1f).setDuration(140).start();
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

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }
}
