package io.github.sygix.flechettes;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

abstract class GameScreen extends Activity {
    static final int BACKGROUND = Color.rgb(16, 20, 15);
    static final int SURFACE = Color.rgb(25, 32, 24);
    static final int RAISED = Color.rgb(34, 43, 32);
    static final int LINE = Color.rgb(61, 75, 58);
    static final int TEXT = Color.rgb(243, 247, 239);
    static final int MUTED = Color.rgb(174, 190, 169);
    static final int ACCENT = Color.rgb(189, 246, 106);
    static final int INK = Color.rgb(21, 28, 15);
    static final int ALERT = Color.rgb(255, 189, 153);

    LinearLayout content;
    ScrollView scroll;

    void createPage() {
        LinearLayout shell = column();
        shell.setBackgroundColor(BACKGROUND);
        shell.setOnApplyWindowInsetsListener((view, insets) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets bars = insets.getInsets(
                        WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                int keyboard = insets.getInsets(WindowInsets.Type.ime()).bottom;
                view.setPadding(bars.left, bars.top, bars.right, Math.max(bars.bottom, keyboard));
            } else {
                view.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                        insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            }
            return insets;
        });
        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        scroll.setVerticalScrollBarEnabled(false);
        shell.addView(scroll, new LinearLayout.LayoutParams(-1, -1));
        LinearLayout page = column();
        page.setGravity(Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        page.setFocusableInTouchMode(true);
        scroll.addView(page, new ScrollView.LayoutParams(-1, -2));
        content = column();
        int maxWidth = Math.min(getResources().getDisplayMetrics().widthPixels, dp(650));
        page.addView(content, new LinearLayout.LayoutParams(maxWidth, -2));
        content.setPadding(dp(20), dp(12), dp(20), dp(26));
        setContentView(shell);
        shell.requestApplyInsets();
        page.requestFocus();
    }

    TextView button(String label, boolean primary, Runnable click) {
        TextView view = text(label, 15, primary ? INK : TEXT, true);
        view.setGravity(Gravity.CENTER);
        view.setMinHeight(dp(48));
        view.setPadding(dp(13), dp(8), dp(13), dp(8));
        view.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF),
                shape(primary ? ACCENT : RAISED, 12, primary ? ACCENT : LINE), null));
        view.setFocusable(true);
        view.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override
            public void onInitializeAccessibilityNodeInfo(View host,
                    android.view.accessibility.AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName("android.widget.Button");
            }
        });
        view.setOnClickListener(button -> click.run());
        return view;
    }

    TextView text(String value, int size, int color, boolean bold) {
        TextView label = new TextView(this);
        label.setText(value);
        label.setTextSize(size);
        label.setTextColor(color);
        label.setTypeface(Typeface.create("sans-serif", bold ? Typeface.BOLD : Typeface.NORMAL));
        return label;
    }

    GradientDrawable shape(int color, int radius, int stroke) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(radius));
        shape.setStroke(dp(1), stroke);
        return shape;
    }

    LinearLayout row() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.HORIZONTAL);
        layout.setGravity(Gravity.CENTER_VERTICAL);
        return layout;
    }

    LinearLayout column() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    LinearLayout panel() {
        LinearLayout panel = column();
        panel.setBackground(shape(SURFACE, 15, LINE));
        panel.setPadding(dp(14), dp(12), dp(14), dp(12));
        return panel;
    }

    void section(LinearLayout parent, View child, int margin) {
        LinearLayout.LayoutParams bounds = new LinearLayout.LayoutParams(-1, -2);
        bounds.topMargin = dp(margin);
        parent.addView(child, bounds);
    }

    void weighted(LinearLayout row, View child, int gap) {
        LinearLayout.LayoutParams bounds = new LinearLayout.LayoutParams(0, -2, 1);
        if (row.getChildCount() > 0) bounds.setMarginStart(dp(gap));
        row.addView(child, bounds);
    }

    int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
