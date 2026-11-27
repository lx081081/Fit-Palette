// SPDX-License-Identifier: GPL-3.0-only
package com.fit8e.colortuner;

import android.app.Activity;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Minimalist Apple / Fluent-inspired hardware color tuning UI for KONKR Pocket FIT Elite (Fit 8E).
 * Supports responsive landscape two-column handheld layout and portrait single-column layout,
 * real-time SurfaceFlinger 1015/1022 updates, Fit 8E QDCM mode switching, and boot auto-apply.
 */
public final class MainActivity extends Activity {

    private static final int[] CCT_PRESETS = new int[] { 6000, 6500, 6800, 7100 };
    private static final int[] CCT_PRESET_LABELS = new int[] {
            R.string.preset_6000, R.string.preset_6500, R.string.preset_6800, R.string.preset_7100
    };
    private static final int[] MODE_LABELS = new int[] {
            R.string.mode_0, R.string.mode_1, R.string.mode_2, R.string.mode_3
    };

    private final ExecutorService probeExecutor = Executors.newSingleThreadExecutor();

    private TunerPrefs.Config config;
    private int activeHwMode = -1;
    private boolean backendReady = false;
    private boolean calibProbed = false;
    private boolean calibActive = false;
    private boolean calibFilePresent = false;
    private boolean bindingUi = false;
    private boolean compactLayout = false;
    private String lastBackendLabel = "-";
    private String lastSelinux = "-";

    // UI handles
    private TextView statusPill;
    private TextView masterLabel;
    private Switch masterSwitch;

    private View swatchDot;
    private TextView cctReadout;
    private TextView lumChip;
    private TextView tintReadout;
    private final TextView[] presetChips = new TextView[4];
    private GradientSliderView cctSlider;
    private GradientSliderView tintSlider;

    private TextView rgbSummaryChip;
    private TextView rValText, gValText, bValText;
    private GradientSliderView rSlider, gSlider, bSlider;

    private TextView satValText;
    private GradientSliderView satSlider;
    private TextView calibModeBadge;
    private final TextView[] modeChips = new TextView[4];

    private Switch bootSwitch;
    private TextView batteryBadge;
    private TextView sysMetaText;
    private TextView btnReset;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        config = TunerPrefs.load(this);
        TunerPrefs.syncBootReceiver(this, config.bootAutoApply);
        buildLayout();
        configureSystemBars();
        bindStateToUi();
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateBatteryStatus();
        if (config.enabled && !config.isNeutral()) {
            SurfaceFlingerEngine.applyAsync(config, true, (ok, detail) -> refreshProbeAsync());
        } else {
            refreshProbeAsync();
        }
    }

    @Override
    protected void onDestroy() {
        probeExecutor.shutdownNow();
        super.onDestroy();
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        buildLayout();
        configureSystemBars();
        bindStateToUi();
        updateBatteryStatus();
        refreshProbeAsync();
    }

    private boolean isNightMode() {
        int ui = getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return ui == Configuration.UI_MODE_NIGHT_YES;
    }

    private void configureSystemBars() {
        Window w = getWindow();
        if (w == null) return;
        w.setDecorFitsSystemWindows(false);
        w.getDecorView(); // ensure DecorView is initialized before getInsetsController
        WindowInsetsController ctrl = w.getInsetsController();
        if (ctrl != null) {
            int lightFlags = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                    | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            ctrl.setSystemBarsAppearance(isNightMode() ? 0 : lightFlags, lightFlags);
        }
    }

    private int c(int colorRes) {
        return getColor(colorRes);
    }

    private int dp(float v) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()));
    }

    private GradientDrawable roundRect(int fillColor, int strokeColor, float strokeDp, float radiusDp) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(fillColor);
        gd.setCornerRadius(dp(radiusDp));
        if (strokeDp > 0f) {
            gd.setStroke(Math.max(1, dp(strokeDp)), strokeColor);
        }
        return gd;
    }

    private void buildLayout() {
        Configuration cfg = getResources().getConfiguration();
        boolean twoCol = cfg.orientation == Configuration.ORIENTATION_LANDSCAPE
                || cfg.screenWidthDp >= 640;
        compactLayout = twoCol && cfg.screenHeightDp <= 600;

        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setBackgroundColor(c(R.color.bg_canvas));
        outer.setFocusableInTouchMode(true);
        outer.requestFocus();

        outer.setOnApplyWindowInsetsListener((v, insets) -> {
            android.graphics.Insets bars = insets.getInsets(
                    WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });

        // Header bar (pure surface card edge-to-edge)
        outer.addView(buildHeader(twoCol),
                new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Hairline divider
        View div = new View(this);
        div.setBackgroundColor(c(R.color.border_card));
        outer.addView(div, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1));

        // Scrollable content area (zero scroll in landscape; safe fallback in portrait/small screens)
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(!compactLayout);
        scroll.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        outer.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout centerWrap = new LinearLayout(this);
        centerWrap.setOrientation(LinearLayout.VERTICAL);
        centerWrap.setGravity(compactLayout ? Gravity.CENTER : Gravity.CENTER_HORIZONTAL);
        int hPad = dp(twoCol ? 16 : 14);
        int vPad = dp(compactLayout ? 10 : 12);
        centerWrap.setPadding(hPad, vPad, hPad, dp(compactLayout ? 10 : 18));
        scroll.addView(centerWrap, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        View cardWhitepoint = buildWhitepointCard();
        View cardRgb = buildRgbCard();
        View cardSatMode = buildSatModeCard();
        View cardBoot = buildBootSystemCard();

        if (twoCol) {
            LinearLayout cols = new LinearLayout(this);
            cols.setOrientation(LinearLayout.HORIZONTAL);
            cols.setBaselineAligned(false);
            int maxW = Math.min(getResources().getDisplayMetrics().widthPixels - hPad * 2, dp(1040));
            centerWrap.addView(cols, new LinearLayout.LayoutParams(maxW, ViewGroup.LayoutParams.WRAP_CONTENT));

            LinearLayout leftCol = new LinearLayout(this);
            leftCol.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams lpLeft = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.02f);
            lpLeft.rightMargin = dp(10);
            cols.addView(leftCol, lpLeft);

            LinearLayout rightCol = new LinearLayout(this);
            rightCol.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams lpRight = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.98f);
            cols.addView(rightCol, lpRight);

            int gap = compactLayout ? 10 : 12;
            leftCol.addView(cardWhitepoint, cardMargin(gap));
            leftCol.addView(cardSatMode, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

            rightCol.addView(cardRgb, cardMargin(gap));
            rightCol.addView(cardBoot, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        } else {
            LinearLayout stack = new LinearLayout(this);
            stack.setOrientation(LinearLayout.VERTICAL);
            centerWrap.addView(stack, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            stack.addView(cardWhitepoint, cardMargin(12));
            stack.addView(cardRgb, cardMargin(12));
            stack.addView(cardSatMode, cardMargin(12));
            stack.addView(cardBoot, cardMargin(0));
        }

        setContentView(outer);
    }

    private LinearLayout.LayoutParams cardMargin(int bottomDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(bottomDp);
        return lp;
    }

    private View buildHeader(boolean compact) {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(c(R.color.bg_card));
        bar.setPadding(dp(compact ? 18 : 16), dp(compactLayout ? 6 : 10), dp(compact ? 18 : 16), dp(compactLayout ? 6 : 10));

        ImageView icon = new ImageView(this);
        icon.setImageResource(R.drawable.ic_launcher_fg);
        int iconSz = dp(compactLayout ? 28 : 34);
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(iconSz, iconSz);
        iconLp.rightMargin = dp(9);
        bar.addView(icon, iconLp);

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        bar.addView(titleCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        titleCol.addView(titleRow);

        TextView title = new TextView(this);
        title.setText(R.string.app_name);
        title.setTextColor(c(R.color.text_primary));
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, compactLayout ? 15.5f : 17f);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        titleRow.addView(title);

        statusPill = new TextView(this);
        statusPill.setText(R.string.status_checking);
        statusPill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        statusPill.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        statusPill.setPadding(dp(8), dp(2), dp(8), dp(2));
        statusPill.setBackground(roundRect(c(R.color.bg_card_subtle), 0, 0, 100));
        statusPill.setTextColor(c(R.color.text_muted));
        LinearLayout.LayoutParams pillLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pillLp.leftMargin = dp(8);
        titleRow.addView(statusPill, pillLp);

        TextView sub = new TextView(this);
        sub.setText(R.string.app_subtitle);
        sub.setTextColor(c(R.color.text_muted));
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, compactLayout ? 10.5f : 11.5f);
        titleCol.addView(sub);

        // Master bypass/enable switch on right
        LinearLayout toggleWrap = new LinearLayout(this);
        toggleWrap.setOrientation(LinearLayout.HORIZONTAL);
        toggleWrap.setGravity(Gravity.CENTER_VERTICAL);
        toggleWrap.setPadding(dp(10), dp(2), dp(6), dp(2));
        toggleWrap.setBackground(roundRect(c(R.color.bg_card_subtle), c(R.color.border_subtle), 1, 100));

        masterLabel = new TextView(this);
        masterLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        masterLabel.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        LinearLayout.LayoutParams mlLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mlLp.rightMargin = dp(6);
        toggleWrap.addView(masterLabel, mlLp);

        masterSwitch = new Switch(this);
        masterSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (bindingUi) return;
            config = config.withEnabled(isChecked);
            TunerPrefs.save(this, config);
            bindStateToUi();
            applyCurrent(true, false);
        });
        toggleWrap.addView(masterSwitch);
        bar.addView(toggleWrap);

        return bar;
    }

    private LinearLayout createCard(int titleRes, View rightAccessory) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(roundRect(c(R.color.bg_card), c(R.color.border_card), 1f, 16f));
        int vPad = dp(compactLayout ? 10 : 14);
        card.setPadding(dp(14), vPad, dp(14), vPad);

        LinearLayout hdr = new LinearLayout(this);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams hdrLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hdrLp.bottomMargin = dp(compactLayout ? 6 : 10);
        card.addView(hdr, hdrLp);

        TextView title = new TextView(this);
        title.setText(titleRes);
        title.setTextColor(c(R.color.text_primary));
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, compactLayout ? 13f : 14f);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        hdr.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        if (rightAccessory != null) {
            hdr.addView(rightAccessory);
        }
        return card;
    }

    private View buildWhitepointCard() {
        LinearLayout rightInfo = new LinearLayout(this);
        rightInfo.setOrientation(LinearLayout.HORIZONTAL);
        rightInfo.setGravity(Gravity.CENTER_VERTICAL);

        swatchDot = new View(this);
        LinearLayout.LayoutParams swLp = new LinearLayout.LayoutParams(dp(16), dp(16));
        swLp.rightMargin = dp(6);
        rightInfo.addView(swatchDot, swLp);

        cctReadout = new TextView(this);
        cctReadout.setTextColor(c(R.color.text_primary));
        cctReadout.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        cctReadout.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        LinearLayout.LayoutParams crLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        crLp.rightMargin = dp(8);
        rightInfo.addView(cctReadout, crLp);

        lumChip = new TextView(this);
        lumChip.setTextColor(c(R.color.text_secondary));
        lumChip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        lumChip.setPadding(dp(8), dp(3), dp(8), dp(3));
        lumChip.setBackground(roundRect(c(R.color.bg_card_subtle), 0, 0, 100));
        rightInfo.addView(lumChip);

        LinearLayout card = createCard(R.string.sec_whitepoint, rightInfo);

        // 4 preset chips
        LinearLayout presetRow = new LinearLayout(this);
        presetRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams prLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        prLp.bottomMargin = dp(compactLayout ? 6 : 10);
        card.addView(presetRow, prLp);

        for (int i = 0; i < CCT_PRESETS.length; i++) {
            final int targetCct = CCT_PRESETS[i];
            TextView chip = new TextView(this);
            chip.setText(CCT_PRESET_LABELS[i]);
            chip.setGravity(Gravity.CENTER);
            chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
            chip.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            chip.setPadding(dp(4), dp(compactLayout ? 5 : 7), dp(4), dp(compactLayout ? 5 : 7));
            chip.setFocusable(true);
            chip.setOnClickListener(v -> {
                if (!config.enabled) return;
                config = config.withCctAndTint(targetCct, 0);
                TunerPrefs.save(this, config);
                bindStateToUi();
                applyCurrent(true, false);
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i < CCT_PRESETS.length - 1) lp.rightMargin = dp(6);
            presetRow.addView(chip, lp);
            presetChips[i] = chip;
        }

        // CCT label row
        card.addView(buildSliderLabelRow(getString(R.string.lbl_cct),
                getString(R.string.lbl_warm) + "  ↔  " + getString(R.string.lbl_cool), null));

        cctSlider = new GradientSliderView(this);
        cctSlider.setCompact(compactLayout);
        cctSlider.configure(5000, 8500, 50, 6500, true);
        cctSlider.setColors(
                new int[] { 0xFFFDBA74, 0xFFF8FAFC, 0xFF93C5FD },
                c(R.color.accent), c(R.color.slider_thumb_fill),
                c(R.color.slider_tick), c(R.color.slider_disabled), c(R.color.border_card));
        cctSlider.setOnChangeListener((val, fromUser, finished) -> {
            if (!fromUser || bindingUi) return;
            config = config.withCct(val);
            if (finished) TunerPrefs.save(this, config);
            updateComputedReadouts();
            updatePresetChipStyles();
            applyCurrent(finished, false);
        });
        LinearLayout.LayoutParams slLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slLp.bottomMargin = dp(compactLayout ? 2 : 6);
        card.addView(cctSlider, slLp);

        // Tint label row
        tintReadout = new TextView(this);
        card.addView(buildSliderLabelRow(getString(R.string.lbl_tint), null, tintReadout));

        tintSlider = new GradientSliderView(this);
        tintSlider.setCompact(compactLayout);
        tintSlider.configure(-10, 10, 1, 0, true);
        tintSlider.setColors(
                new int[] { 0xFFF472B6, 0xFFF8FAFC, 0xFF34D399 },
                c(R.color.accent), c(R.color.slider_thumb_fill),
                c(R.color.slider_tick), c(R.color.slider_disabled), c(R.color.border_card));
        tintSlider.setOnChangeListener((val, fromUser, finished) -> {
            if (!fromUser || bindingUi) return;
            config = config.withTint(val);
            if (finished) TunerPrefs.save(this, config);
            updateComputedReadouts();
            updatePresetChipStyles();
            applyCurrent(finished, false);
        });
        card.addView(tintSlider);

        return card;
    }

    private View buildRgbCard() {
        rgbSummaryChip = new TextView(this);
        rgbSummaryChip.setTextColor(c(R.color.text_secondary));
        rgbSummaryChip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        rgbSummaryChip.setTypeface(Typeface.MONOSPACE);
        rgbSummaryChip.setPadding(dp(8), dp(3), dp(8), dp(3));
        rgbSummaryChip.setBackground(roundRect(c(R.color.bg_card_subtle), 0, 0, 100));

        LinearLayout card = createCard(R.string.sec_rgb, rgbSummaryChip);

        // Red (inline clean row)
        rValText = new TextView(this);
        rSlider = new GradientSliderView(this);
        rSlider.setCompact(compactLayout);
        rSlider.configure(50, 100, 1, 100, false);
        rSlider.setColors(
                new int[] { 0xFF9F1239, 0xFFF43F5E, 0xFFFDA4AF },
                0xFFE11D48, c(R.color.slider_thumb_fill),
                c(R.color.slider_tick), c(R.color.slider_disabled), c(R.color.border_card));
        rSlider.setOnChangeListener((val, fromUser, finished) -> {
            if (!fromUser || bindingUi) return;
            config = config.withRed(val);
            if (finished) TunerPrefs.save(this, config);
            updateComputedReadouts();
            applyCurrent(finished, false);
        });
        card.addView(buildInlineSliderRow(getString(R.string.lbl_red), 0xFFE11D48, rSlider, rValText),
                marginBottom(compactLayout ? 4 : 6));

        // Green (inline clean row)
        gValText = new TextView(this);
        gSlider = new GradientSliderView(this);
        gSlider.setCompact(compactLayout);
        gSlider.configure(50, 100, 1, 100, false);
        gSlider.setColors(
                new int[] { 0xFF065F46, 0xFF10B981, 0xFF6EE7B7 },
                0xFF059669, c(R.color.slider_thumb_fill),
                c(R.color.slider_tick), c(R.color.slider_disabled), c(R.color.border_card));
        gSlider.setOnChangeListener((val, fromUser, finished) -> {
            if (!fromUser || bindingUi) return;
            config = config.withGreen(val);
            if (finished) TunerPrefs.save(this, config);
            updateComputedReadouts();
            applyCurrent(finished, false);
        });
        card.addView(buildInlineSliderRow(getString(R.string.lbl_green), 0xFF059669, gSlider, gValText),
                marginBottom(compactLayout ? 4 : 6));

        // Blue (inline clean row)
        bValText = new TextView(this);
        bSlider = new GradientSliderView(this);
        bSlider.setCompact(compactLayout);
        bSlider.configure(50, 100, 1, 100, false);
        bSlider.setColors(
                new int[] { 0xFF1E3A8A, 0xFF3B82F6, 0xFF93C5FD },
                0xFF2563EB, c(R.color.slider_thumb_fill),
                c(R.color.slider_tick), c(R.color.slider_disabled), c(R.color.border_card));
        bSlider.setOnChangeListener((val, fromUser, finished) -> {
            if (!fromUser || bindingUi) return;
            config = config.withBlue(val);
            if (finished) TunerPrefs.save(this, config);
            updateComputedReadouts();
            applyCurrent(finished, false);
        });
        card.addView(buildInlineSliderRow(getString(R.string.lbl_blue), 0xFF2563EB, bSlider, bValText));

        return card;
    }

    private LinearLayout buildInlineSliderRow(String label, int badgeColor, GradientSliderView slider, TextView valueView) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        TextView lbl = new TextView(this);
        lbl.setText(label);
        lbl.setTextColor(badgeColor);
        lbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        lbl.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        LinearLayout.LayoutParams lblLp = new LinearLayout.LayoutParams(dp(38), ViewGroup.LayoutParams.WRAP_CONTENT);
        lblLp.rightMargin = dp(4);
        row.addView(lbl, lblLp);

        row.addView(slider, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        valueView.setTextColor(c(R.color.text_primary));
        valueView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        valueView.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        valueView.setGravity(Gravity.END);
        LinearLayout.LayoutParams valLp = new LinearLayout.LayoutParams(dp(42), ViewGroup.LayoutParams.WRAP_CONTENT);
        valLp.leftMargin = dp(4);
        row.addView(valueView, valLp);

        return row;
    }

    private View buildSatModeCard() {
        satValText = new TextView(this);
        satValText.setTextColor(c(R.color.text_primary));
        satValText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        satValText.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));

        LinearLayout card = createCard(R.string.sec_sat_mode, satValText);

        card.addView(buildSliderLabelRow(getString(R.string.lbl_sat), "0%  ↔  150%", null));
        satSlider = new GradientSliderView(this);
        satSlider.setCompact(compactLayout);
        satSlider.configure(0, 150, 1, 100, true);
        satSlider.setColors(
                new int[] { 0xFF94A3B8, 0xFF38BDF8, 0xFF8B5CF6, 0xFFEC4899 },
                c(R.color.accent), c(R.color.slider_thumb_fill),
                c(R.color.slider_tick), c(R.color.slider_disabled), c(R.color.border_card));
        satSlider.setOnChangeListener((val, fromUser, finished) -> {
            if (!fromUser || bindingUi) return;
            config = config.withSat(val);
            if (finished) TunerPrefs.save(this, config);
            satValText.setText(val + "%");
            applyCurrent(finished, false);
        });
        card.addView(satSlider, marginBottom(compactLayout ? 5 : 10));

        // Hairline divider
        View div = new View(this);
        div.setBackgroundColor(c(R.color.border_subtle));
        LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1);
        divLp.bottomMargin = dp(compactLayout ? 6 : 10);
        card.addView(div, divLp);

        LinearLayout modeHdr = new LinearLayout(this);
        modeHdr.setOrientation(LinearLayout.HORIZONTAL);
        modeHdr.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams mtLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mtLp.bottomMargin = dp(compactLayout ? 5 : 8);
        card.addView(modeHdr, mtLp);

        TextView modeTitle = new TextView(this);
        modeTitle.setText(R.string.lbl_hw_mode);
        modeTitle.setTextColor(c(R.color.text_secondary));
        modeTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        modeHdr.addView(modeTitle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        calibModeBadge = new TextView(this);
        calibModeBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        calibModeBadge.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        calibModeBadge.setPadding(dp(7), dp(2), dp(7), dp(2));
        calibModeBadge.setVisibility(View.GONE);
        modeHdr.addView(calibModeBadge);

        LinearLayout modeRow = new LinearLayout(this);
        modeRow.setOrientation(LinearLayout.HORIZONTAL);
        card.addView(modeRow);

        for (int i = 0; i < 4; i++) {
            final int modeId = i;
            TextView pill = new TextView(this);
            pill.setText(MODE_LABELS[i]);
            pill.setGravity(Gravity.CENTER);
            pill.setSingleLine(true);
            pill.setEllipsize(TextUtils.TruncateAt.END);
            pill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
            pill.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            pill.setPadding(dp(2), dp(compactLayout ? 6 : 8), dp(2), dp(compactLayout ? 6 : 8));
            pill.setFocusable(true);
            pill.setOnClickListener(v -> {
                if (!backendReady || !calibProbed) {
                    return;
                }
                if (!calibActive) {
                    int msgRes = calibFilePresent ? R.string.toast_need_reboot : R.string.toast_need_calib;
                    Toast.makeText(this, msgRes, Toast.LENGTH_SHORT).show();
                    return;
                }
                activeHwMode = modeId;
                updateModeChipStyles();
                SurfaceFlingerEngine.setHardwareColorModeAsync(modeId, config, (ok, detail) ->
                        runOnUiThread(() -> {
                            if (ok) {
                                Toast.makeText(this, getString(R.string.toast_mode_set, modeId), Toast.LENGTH_SHORT).show();
                            } else {
                                Toast.makeText(this, getString(R.string.toast_failed, detail), Toast.LENGTH_SHORT).show();
                            }
                        }));
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i < 3) lp.rightMargin = dp(6);
            modeRow.addView(pill, lp);
            modeChips[i] = pill;
        }

        return card;
    }

    private View buildBootSystemCard() {
        LinearLayout card = createCard(R.string.sec_boot, null);

        // Row 1: Boot auto-apply switch
        LinearLayout bootRow = new LinearLayout(this);
        bootRow.setOrientation(LinearLayout.HORIZONTAL);
        bootRow.setGravity(Gravity.CENTER_VERTICAL);
        bootRow.setPadding(dp(10), dp(compactLayout ? 6 : 10), dp(10), dp(compactLayout ? 6 : 10));
        bootRow.setBackground(roundRect(c(R.color.bg_card_subtle), c(R.color.border_subtle), 1, 12));
        LinearLayout.LayoutParams brLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        brLp.bottomMargin = dp(compactLayout ? 6 : 8);
        card.addView(bootRow, brLp);

        LinearLayout bootTextCol = new LinearLayout(this);
        bootTextCol.setOrientation(LinearLayout.VERTICAL);
        bootRow.addView(bootTextCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView bootTitle = new TextView(this);
        bootTitle.setText(R.string.lbl_boot_toggle);
        bootTitle.setTextColor(c(R.color.text_primary));
        bootTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        bootTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        bootTextCol.addView(bootTitle);

        TextView bootDesc = new TextView(this);
        bootDesc.setText(R.string.desc_boot_toggle);
        bootDesc.setTextColor(c(R.color.text_muted));
        bootDesc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        bootTextCol.addView(bootDesc);

        bootSwitch = new Switch(this);
        bootSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (bindingUi) return;
            config = config.withBootAutoApply(isChecked);
            TunerPrefs.save(this, config);
            TunerPrefs.syncBootReceiver(this, isChecked);
        });
        LinearLayout.LayoutParams swLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        swLp.leftMargin = dp(8);
        bootRow.addView(bootSwitch, swLp);

        // Row 2: Battery optimization shortcut
        LinearLayout batRow = new LinearLayout(this);
        batRow.setOrientation(LinearLayout.HORIZONTAL);
        batRow.setGravity(Gravity.CENTER_VERTICAL);
        batRow.setPadding(dp(10), dp(compactLayout ? 6 : 10), dp(10), dp(compactLayout ? 6 : 10));
        batRow.setBackground(roundRect(c(R.color.bg_card_subtle), c(R.color.border_subtle), 1, 12));
        batRow.setFocusable(true);
        batRow.setOnClickListener(v -> requestIgnoreBatteryOptimization());
        LinearLayout.LayoutParams batLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        batLp.bottomMargin = dp(compactLayout ? 6 : 10);
        card.addView(batRow, batLp);

        TextView batTitle = new TextView(this);
        batTitle.setText(R.string.lbl_battery);
        batTitle.setTextColor(c(R.color.text_primary));
        batTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        batRow.addView(batTitle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        batteryBadge = new TextView(this);
        batteryBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        batteryBadge.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        batteryBadge.setPadding(dp(8), dp(2), dp(8), dp(2));
        batRow.addView(batteryBadge);

        // System meta line
        sysMetaText = new TextView(this);
        sysMetaText.setTextColor(c(R.color.text_muted));
        sysMetaText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        sysMetaText.setTypeface(Typeface.MONOSPACE);
        sysMetaText.setSingleLine(true);
        sysMetaText.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams smLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        smLp.bottomMargin = dp(compactLayout ? 6 : 10);
        card.addView(sysMetaText, smLp);

        // Bottom Reset button (clean single action; all tuning applies live automatically)
        if (compactLayout) {
            View spacer = new View(this);
            card.addView(spacer, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        }

        int btnVPad = dp(compactLayout ? 8 : 10);
        btnReset = new TextView(this);
        btnReset.setText(R.string.btn_reset);
        btnReset.setGravity(Gravity.CENTER);
        btnReset.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        btnReset.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        btnReset.setTextColor(c(R.color.err_text));
        btnReset.setBackground(roundRect(c(R.color.err_bg), (c(R.color.err_text) & 0x00FFFFFF) | 0x44000000, 1, 11));
        btnReset.setPadding(dp(12), btnVPad, dp(12), btnVPad);
        btnReset.setFocusable(true);
        btnReset.setOnClickListener(v -> {
            config = TunerPrefs.Config.defaults(config.bootAutoApply);
            TunerPrefs.save(this, config);
            bindStateToUi();
            applyCurrent(true, false);
            Toast.makeText(this, R.string.toast_reset, Toast.LENGTH_SHORT).show();
        });
        card.addView(btnReset, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        return card;
    }

    private LinearLayout buildSliderLabelRow(String leftLabel, String rightHint, TextView rightValueView) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        TextView left = new TextView(this);
        left.setText(leftLabel);
        left.setTextColor(c(R.color.text_secondary));
        left.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        row.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        if (rightValueView != null) {
            rightValueView.setTextColor(c(R.color.text_primary));
            rightValueView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            rightValueView.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            row.addView(rightValueView);
        } else if (rightHint != null) {
            TextView hint = new TextView(this);
            hint.setText(rightHint);
            hint.setTextColor(c(R.color.text_muted));
            hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            row.addView(hint);
        }
        return row;
    }

    private LinearLayout.LayoutParams marginBottom(int dpVal) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(dpVal);
        return lp;
    }

    private void bindStateToUi() {
        bindingUi = true;
        try {
            masterSwitch.setChecked(config.enabled);
            masterLabel.setText(config.enabled ? R.string.master_on : R.string.master_off);
            masterLabel.setTextColor(config.enabled ? c(R.color.accent) : c(R.color.text_muted));

            cctSlider.setEnabled(config.enabled);
            tintSlider.setEnabled(config.enabled);
            rSlider.setEnabled(config.enabled);
            gSlider.setEnabled(config.enabled);
            bSlider.setEnabled(config.enabled);
            satSlider.setEnabled(config.enabled);

            cctSlider.setValue(config.cct);
            tintSlider.setValue(config.tint);
            rSlider.setValue(config.redPct);
            gSlider.setValue(config.greenPct);
            bSlider.setValue(config.bluePct);
            satSlider.setValue(config.satPct);
            satValText.setText(config.satPct + "%");

            bootSwitch.setChecked(config.bootAutoApply);

            updateComputedReadouts();
            updatePresetChipStyles();
            updateModeChipStyles();
        } finally {
            bindingUi = false;
        }
    }

    private void updateComputedReadouts() {
        ColorMath.Result cm = ColorMath.compute(config.cct, config.tint, config.redPct, config.greenPct, config.bluePct);
        cctReadout.setText(config.cct + " K");
        lumChip.setText(getString(R.string.lum_fmt, cm.lumRetentionPct));

        if (config.tint == 0) {
            tintReadout.setText(R.string.tint_zero);
        } else if (config.tint < 0) {
            tintReadout.setText(getString(R.string.tint_mag, config.tint));
        } else {
            tintReadout.setText(getString(R.string.tint_grn, config.tint));
        }

        swatchDot.setBackground(roundRect(cm.swatchColor, c(R.color.border_card), 1f, 100f));

        rValText.setText(config.redPct + "%");
        gValText.setText(config.greenPct + "%");
        bValText.setText(config.bluePct + "%");
        rgbSummaryChip.setText(String.format(Locale.US, "R %.3f · G %.3f · B %.3f", cm.r, cm.g, cm.b));
        if (sysMetaText != null && backendReady) {
            String mat = !config.enabled || cm.isIdentity
                    ? "1.000 / 1.000 / 1.000"
                    : String.format(Locale.US, "%.3f / %.3f / %.3f", cm.r, cm.g, cm.b);
            sysMetaText.setText(getString(R.string.sys_meta_fmt, lastBackendLabel, lastSelinux, mat));
        }
    }

    private void updatePresetChipStyles() {
        for (int i = 0; i < CCT_PRESETS.length; i++) {
            TextView chip = presetChips[i];
            if (chip == null) continue;
            boolean active = config.enabled && config.cct == CCT_PRESETS[i] && config.tint == 0;
            chip.setAlpha(config.enabled ? 1.0f : 0.48f);
            if (active) {
                chip.setBackground(roundRect(c(R.color.accent_soft), c(R.color.accent_border), 1.2f, 10f));
                chip.setTextColor(c(R.color.accent));
            } else {
                chip.setBackground(roundRect(c(R.color.bg_card_subtle), c(R.color.border_subtle), 1f, 10f));
                chip.setTextColor(c(R.color.text_secondary));
            }
        }
    }

    private void updateModeChipStyles() {
        boolean modesUsable = backendReady && calibProbed && calibActive;
        if (calibModeBadge != null) {
            if (!calibProbed || !backendReady) {
                calibModeBadge.setVisibility(View.GONE);
            } else if (calibActive) {
                calibModeBadge.setVisibility(View.VISIBLE);
                calibModeBadge.setText(R.string.calib_active);
                calibModeBadge.setTextColor(c(R.color.ok_text));
                calibModeBadge.setBackground(roundRect(c(R.color.ok_bg), 0, 0, 100));
            } else if (calibFilePresent) {
                calibModeBadge.setVisibility(View.VISIBLE);
                calibModeBadge.setText(R.string.calib_reboot);
                calibModeBadge.setTextColor(c(R.color.warn_text));
                calibModeBadge.setBackground(roundRect(c(R.color.warn_bg), 0, 0, 100));
            } else {
                calibModeBadge.setVisibility(View.VISIBLE);
                calibModeBadge.setText(R.string.calib_missing);
                calibModeBadge.setTextColor(c(R.color.warn_text));
                calibModeBadge.setBackground(roundRect(c(R.color.warn_bg), 0, 0, 100));
            }
        }
        for (int i = 0; i < modeChips.length; i++) {
            TextView pill = modeChips[i];
            if (pill == null) continue;
            pill.setAlpha(modesUsable ? 1.0f : 0.45f);
            boolean active = modesUsable && (i == activeHwMode);
            if (active) {
                pill.setBackground(roundRect(c(R.color.accent_soft), c(R.color.accent_border), 1.2f, 10f));
                pill.setTextColor(c(R.color.accent));
            } else {
                pill.setBackground(roundRect(c(R.color.bg_card_subtle), c(R.color.border_subtle), 1f, 10f));
                pill.setTextColor(modesUsable ? c(R.color.text_secondary) : c(R.color.text_muted));
            }
        }
    }

    private void updateBatteryStatus() {
        if (batteryBadge == null) return;
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        boolean ignored = pm != null && pm.isIgnoringBatteryOptimizations(getPackageName());
        if (ignored) {
            batteryBadge.setText(R.string.battery_ignored);
            batteryBadge.setTextColor(c(R.color.ok_text));
            batteryBadge.setBackground(roundRect(c(R.color.ok_bg), 0, 0, 100));
        } else {
            batteryBadge.setText(R.string.battery_restricted);
            batteryBadge.setTextColor(c(R.color.warn_text));
            batteryBadge.setBackground(roundRect(c(R.color.warn_bg), 0, 0, 100));
        }
    }

    private void requestIgnoreBatteryOptimization() {
        try {
            Intent intent = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
            intent.setData(Uri.parse("package:" + getPackageName()));
            startActivity(intent);
        } catch (Throwable ignored) {
            try {
                startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
            } catch (Throwable ignored2) {}
        }
    }

    private void applyCurrent(boolean immediate, boolean unused) {
        final TunerPrefs.Config snapshot = config;
        SurfaceFlingerEngine.applyAsync(snapshot, immediate, (ok, detail) -> runOnUiThread(() -> {
            if (!ok && immediate) {
                Toast.makeText(this, getString(R.string.toast_failed, detail), Toast.LENGTH_SHORT).show();
            }
        }));
    }

    private void refreshProbeAsync() {
        probeExecutor.execute(() -> {
            RootExecutor.ProbeInfo info = RootExecutor.probe();
            runOnUiThread(() -> {
                backendReady = info.ready;
                calibProbed = true;
                calibActive = info.calibActive;
                calibFilePresent = info.calibFilePresent;
                lastBackendLabel = info.backendLabel;
                lastSelinux = info.selinux;
                if (info.displayColorMode >= 0 && info.displayColorMode <= 3) {
                    activeHwMode = info.displayColorMode;
                }
                updateModeChipStyles();
                if (info.ready) {
                    statusPill.setText(getString(R.string.status_ready_fmt, info.backendLabel));
                    statusPill.setTextColor(c(R.color.ok_text));
                    statusPill.setBackground(roundRect(c(R.color.ok_bg), 0, 0, 100));
                } else {
                    statusPill.setText(R.string.status_unavailable);
                    statusPill.setTextColor(c(R.color.err_text));
                    statusPill.setBackground(roundRect(c(R.color.err_bg), 0, 0, 100));
                }
                sysMetaText.setText(getString(R.string.sys_meta_fmt,
                        info.backendLabel, info.selinux, info.matrixSummary));
            });
        });
    }
}
