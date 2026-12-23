package au.h6gt.audiotuner;

import android.app.Activity;
import android.content.ComponentName;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.EnumSet;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import au.h6gt.audiotuner.DtsSwitch.Scope;

public final class CheckActivity extends Activity {
    private static final String SLOT_B = "custom_args_b";
    private static final String SLOT_C = "custom_args_c";
    private static final String KEY_STOCK_BASELINE = "stock_baseline_read";
    private static final String KEY_DISCLAIMER_ACK = "disclaimer_ack_v1";

    private static final int BG_PAGE = 0xFF000000;
    private static final int BG_CARD = 0xFF111316;
    private static final int BG_INSET = 0xFF0A0C0E;
    private static final int BORDER_CARD = 0xFF232830;
    private static final int ACCENT = 0xFF1E2228;
    private static final int ACCENT_BORDER = 0xFFB71C1C;
    private static final int ACCENT_BRIGHT = 0xFFC62828;
    private static final int TEXT_PRIMARY = 0xFFF2F5F7;
    private static final int TEXT_MUTED = 0xFFA7B3BE;
    private static final int STATUS_OK = 0xFF81C784;
    private static final int STATUS_WAIT = 0xFFFFB74D;
    private static final int STATUS_ERR = 0xFFE57373;

    private static final float[] MIN_HZ = { 20f, 150f, 1000f };
    private static final float[] MAX_HZ = { 200f, 2500f, 12000f };
    private static final float[] STEP_HZ = { 10f, 50f, 500f };
    private static final float[] MIN_DB = { -6f, -6f, -6f };
    private static final float[] MAX_DB = { 10f, 14f, 10f };
    private static final String[] BAND_NAMES = { "Bass", "Mid", "Treble" };
    private static final Scope[] BAND_SCOPES = { Scope.BASS, Scope.MID, Scope.TREBLE };

    private static final class Preset {
        final String name;
        final int mode;
        final float bHz, bQ, bDb, mHz, mQ, mDb, tHz, tQ, tDb;
        final int cf, ph, om, tb, ale, cm;
        final float fr, rr, lim, fg;

        Preset(String name, int mode,
               float bHz, float bQ, float bDb,
               float mHz, float mQ, float mDb,
               float tHz, float tQ, float tDb,
               int cf, int ph, int om, int tb,
               float fr, float rr, int ale, float lim, int cm, float fg) {
            this.name = name; this.mode = mode;
            this.bHz = bHz; this.bQ = bQ; this.bDb = bDb;
            this.mHz = mHz; this.mQ = mQ; this.mDb = mDb;
            this.tHz = tHz; this.tQ = tQ; this.tDb = tDb;
            this.cf = cf; this.ph = ph; this.om = om; this.tb = tb;
            this.fr = fr; this.rr = rr; this.ale = ale; this.lim = lim; this.cm = cm;
            this.fg = fg;
        }
    }

    private static final Preset[] PRESETS = {
        new Preset("Recommended Hi-Fi", 2, 75f, 0.6f, 3.5f, 250f, 1.0f, -2.5f, 9000f, 0.6f, 2.5f, 1, 1, 1, 0, 1.3f, 1.0f, 1, -3f, 1, 0.5f),
        new Preset("Warm Vocal", 2, 65f, 0.7f, 2.0f, 900f, 0.8f, 2.0f, 8000f, 0.7f, 1.0f, 1, 1, 1, 0, 1.3f, 1.0f, 1, -3f, 1, 0.5f),
        new Preset("Deep Punch", 2, 55f, 0.8f, 5.5f, 350f, 0.9f, -1.5f, 10000f, 0.6f, 3.0f, 1, 1, 1, 0, 1.3f, 1.0f, 1, -3f, 1, 0.5f),
        new Preset("Late Night", 2, 70f, 0.7f, 2.5f, 400f, 0.8f, -1.0f, 8500f, 0.7f, 1.5f, 1, 1, 1, 0, 1.3f, 1.0f, 1, -4.5f, 1, 0.5f),
        new Preset("Studio Flat", 2, 60f, 0.7f, 0f, 500f, 0.7f, 0f, 8000f, 0.7f, 0f, 1, 1, 1, 0, 1.3f, 1.0f, 1, -3f, 1, 0.5f),
        new Preset("Cinema Wide", 0, 80f, 0.6f, 4.0f, 300f, 1.0f, -3.0f, 9500f, 0.6f, 2.5f, 1, 1, 1, 0, 1.3f, 1.0f, 1, -3f, 1, 0.7f)
    };

    private SharedPreferences prefs;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService applyExecutor = Executors.newSingleThreadExecutor();
    private Runnable pendingApply;
    private final EnumSet<Scope> pendingScopes = EnumSet.noneOf(Scope.class);

    private int mode = 2;
    private float bassHz = 20f, bassQ = 0.1f, bassDb = 0f;
    private float midHz = 200f, midQ = 0.1f, midDb = 0f;
    private float trebHz = 1000f, trebQ = 0.1f, trebDb = 0f;
    private int centerFocus = 0, phantom = 0, outMode = 0, truBass = 0, centerMode = 1;
    private float frDelay = 0f, rrDelay = 0f;
    private float flDelay = 0f, rlDelay = 0f, centerDelay = 0f, subDelay = 0f;
    private int frontFocus = 1, rearFocus = 1, speedComp = 2;
    private float inputGain = 1.0f, aleRef = -3.0f, aleSmooth = 0.3f;
    private int truBassRear = 0, truBassSub = 0, autoLeveler = 1;
    private int aleOn = 1;
    private float aleLim = -3f;
    private float focusGain = 0.5f;
    private int balance = 0, fade = 0;
    private String label = "Recommended Hi-Fi";
    private String lastSnapshotArgs = BootCheck.DEFAULT_ARGS;
    private String activeSlot = null;
    private int selectedBand = 0;
    private boolean showAdvanced = false;
    private boolean updatingUi = false;
    private float d = 1f;

    // Top bar, toast & modal views
    private TextView profileBadge, bootBtn, statusPill, resetBtn, toastPill, tabTuneBtn, tabAdvBtn;
    private LinearLayout tuneCols, advCols;
    private FrameLayout modalOverlay;
    private LinearLayout modalCard;
    private LinearLayout modalContent;
    private Runnable hideToastTask;
    // EQ views
    private EqCurveView eqCurve;
    private final TextView[] bandTabs = new TextView[3];
    private final TextView[] gainVals = new TextView[3];
    private final SeekBar[] gainSliders = new SeekBar[3];
    private TextView freqLabel, freqVal, qVal;
    private SeekBar freqSlider, qSlider;
    // DSP views
    private final TextView[] modeBtns = new TextView[5];
    private static final int[] MODE_VALUES = { 2, 0, 1, 3, 4 };
    private static final String[] MODE_LABELS = { "MUSIC", "CINEMA", "PRO", "MONO", "LCRS" };
    private TextView spatialBtn, centerBtn, truBassBtn, autoLvlBtn;
    private TextView aleToggleBtn, aleVal, focusGainVal;
    private SeekBar aleSlider, focusGainSlider;
    private TextView frVal, rrVal, balVal, fadeVal;
    private SeekBar frSlider, rrSlider, balSlider, fadeSlider;
    // Presets & A/B/C views
    private final TextView[] presetBtns = new TextView[PRESETS.length];
    private TextView slotAMeta, slotBMeta, slotCMeta;
    private final TextView[] slotTitleViews = new TextView[3];
    // Advanced views
    private final SeekBar[] advDelaySliders = new SeekBar[6];
    private final TextView[] advDelayVals = new TextView[6];
    private TextView frontFocusBtn, advCenterFocusBtn, rearFocusBtn, liveReadText;
    private TextView tbFrontAdvBtn, tbRearAdvBtn, tbSubAdvBtn;
    private SeekBar inputGainSlider, aleRefSlider, aleSmoothSlider;
    private TextView inputGainVal, aleRefVal, aleSmoothVal;
    private final TextView[] speedBtns = new TextView[4];

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        prefs = getSharedPreferences(BootCheck.PREFS, MODE_PRIVATE);
        loadFromPrefs();
        d = getResources().getDisplayMetrics().density;

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BG_PAGE);
        scroll.setFillViewport(true);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(96), dp(8), dp(20), dp(14));

        root.addView(buildTopBar());

        tuneCols = new LinearLayout(this);
        tuneCols.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams colsLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        colsLp.topMargin = dp(6);
        tuneCols.setLayoutParams(colsLp);

        tuneCols.addView(buildEqColumn(), colLp(5f, 0, dp(8)));
        tuneCols.addView(buildDspColumn(), colLp(4f, dp(4), dp(8)));
        tuneCols.addView(buildPresetColumn(), colLp(3f, dp(4), 0));

        advCols = buildAdvancedPage();
        LinearLayout.LayoutParams advLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        advLp.topMargin = dp(6);
        advCols.setLayoutParams(advLp);
        advCols.setVisibility(View.GONE);

        root.addView(tuneCols);
        root.addView(advCols);
        scroll.addView(root);

        FrameLayout frame = new FrameLayout(this);
        frame.setBackgroundColor(BG_PAGE);
        frame.addView(scroll, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        toastPill = new TextView(this);
        toastPill.setTextColor(TEXT_PRIMARY);
        toastPill.setTextSize(15);
        toastPill.setTypeface(Typeface.DEFAULT_BOLD);
        toastPill.setBackground(box(0xF016191E, ACCENT_BORDER, 10));
        toastPill.setPadding(dp(20), dp(11), dp(20), dp(11));
        toastPill.setElevation(dp(8));
        toastPill.setVisibility(View.GONE);
        FrameLayout.LayoutParams tLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        tLp.bottomMargin = dp(24);
        tLp.leftMargin = dp(76);
        frame.addView(toastPill, tLp);

        modalOverlay = new FrameLayout(this);
        modalOverlay.setBackgroundColor(0xC8000000);
        modalOverlay.setVisibility(View.GONE);
        modalOverlay.setClickable(true);
        modalOverlay.setFocusable(true);
        modalOverlay.setOnClickListener(v -> hideModal());

        modalCard = new LinearLayout(this);
        modalCard.setOrientation(LinearLayout.VERTICAL);
        modalCard.setBackground(box(BG_CARD, ACCENT_BORDER, 12));
        modalCard.setPadding(dp(20), dp(18), dp(20), dp(28));
        modalCard.setElevation(dp(12));
        modalCard.setClickable(true);
        modalContent = new LinearLayout(this);
        modalContent.setOrientation(LinearLayout.VERTICAL);
        ScrollView modalInner = new ScrollView(this);
        modalInner.addView(modalContent, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        modalCard.addView(modalInner, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        ScrollView modalScroll = new ScrollView(this);
        LinearLayout modalCenter = new LinearLayout(this);
        modalCenter.setOrientation(LinearLayout.VERTICAL);
        modalCenter.setGravity(Gravity.CENTER);
        modalCenter.setPadding(0, 0, 0, 0);
        modalCenter.addView(modalCard, new LinearLayout.LayoutParams(
                dp(600), getResources().getDisplayMetrics().heightPixels - dp(24)));
        modalScroll.addView(modalCenter, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.MATCH_PARENT));
        modalScroll.setFillViewport(true);
        modalScroll.setOnClickListener(v -> hideModal());
        modalOverlay.addView(modalScroll, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        ((FrameLayout.LayoutParams) modalScroll.getLayoutParams()).setMargins(0, dp(16), 0, dp(16));
        frame.addView(modalOverlay, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        setContentView(frame);
        refreshUI(null);
        captureStockBaselineIfNeeded();
        if (!prefs.getBoolean(KEY_DISCLAIMER_ACK, false)) {
            showIntroModal(true);
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (pendingApply != null) mainHandler.removeCallbacks(pendingApply);
        if (hideToastTask != null) mainHandler.removeCallbacks(hideToastTask);
        applyExecutor.shutdown();
    }

    private LinearLayout buildTopBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(12), dp(6), dp(12), dp(6));
        bar.setBackground(box(BG_CARD, BORDER_CARD, 10));

        TextView title = new TextView(this);
        title.setText("Audio Tuner");
        title.setTextColor(TEXT_PRIMARY);
        title.setTextSize(19);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        bar.addView(title);

        profileBadge = pill("", BG_INSET, TEXT_PRIMARY, ACCENT_BORDER);
        setMargins(profileBadge, dp(10), 0, 0, 0);
        bar.addView(profileBadge);

        LinearLayout pageSeg = new LinearLayout(this);
        pageSeg.setOrientation(LinearLayout.HORIZONTAL);
        pageSeg.setBackground(box(BG_INSET, BORDER_CARD, 8));
        pageSeg.setPadding(dp(3), dp(3), dp(3), dp(3));
        setMargins(pageSeg, dp(10), 0, 0, 0);
        tabTuneBtn = segBtn("Audio settings", () -> { showAdvanced = false; refreshUI(null); });
        tabAdvBtn = segBtn("Advanced", () -> { showAdvanced = true; refreshUI(null); });
        pageSeg.addView(tabTuneBtn);
        pageSeg.addView(tabAdvBtn);
        bar.addView(pageSeg);

        resetBtn = pill("Reset", BG_INSET, TEXT_MUTED, BORDER_CARD);
        setMargins(resetBtn, dp(8), 0, 0, 0);
        resetBtn.setOnClickListener(v -> resetToSnapshot());
        bar.addView(resetBtn);

        View spacer = new View(this);
        spacer.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f));
        bar.addView(spacer);

        TextView reapplyBtn = pill("↻ Re-apply audio settings", BG_INSET, TEXT_PRIMARY, BORDER_CARD);
        reapplyBtn.setOnClickListener(v -> saveAndApply(EnumSet.allOf(Scope.class), 0));
        bar.addView(reapplyBtn);

        bootBtn = pill("Boot • Off", BG_INSET, TEXT_PRIMARY, BORDER_CARD);
        setMargins(bootBtn, dp(8), 0, 0, 0);
        bootBtn.setOnClickListener(v -> chooseBootMode());
        bar.addView(bootBtn);

        statusPill = pill("● Ready", BG_INSET, STATUS_OK, BORDER_CARD);
        setMargins(statusPill, dp(8), 0, 0, 0);
        statusPill.setOnClickListener(v -> showStatusModal());
        bar.addView(statusPill);

        TextView infoBtn = pill("ⓘ", BG_INSET, TEXT_MUTED, BORDER_CARD);
        setMargins(infoBtn, dp(8), 0, 0, 0);
        infoBtn.setOnClickListener(v -> showAboutModal(false));
        bar.addView(infoBtn);

        return bar;
    }

    private LinearLayout buildEqColumn() {
        LinearLayout card = cardLayout();

        LinearLayout hdr = row(Gravity.CENTER_VERTICAL);
        TextView title = sectionLabel("PARAMETRIC EQ");
        title.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        hdr.addView(title);

        TextView flatBtn = pill("Flat EQ", BG_INSET, TEXT_MUTED, BORDER_CARD);
        setMargins(flatBtn, 0, 0, dp(8), 0);
        flatBtn.setOnClickListener(v -> flattenEq());
        hdr.addView(flatBtn);

        LinearLayout tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        tabs.setBackground(box(BG_INSET, BORDER_CARD, 8));
        tabs.setPadding(dp(3), dp(3), dp(3), dp(3));
        for (int i = 0; i < 3; i++) {
            final int band = i;
            TextView t = new TextView(this);
            t.setText(BAND_NAMES[i]);
            t.setTextSize(15);
            t.setTypeface(Typeface.DEFAULT_BOLD);
            t.setPadding(dp(14), dp(7), dp(14), dp(7));
            t.setOnClickListener(v -> {
                selectedBand = band;
                refreshUI(null);
            });
            bandTabs[i] = t;
            tabs.addView(t);
        }
        hdr.addView(tabs);
        card.addView(hdr);

        eqCurve = new EqCurveView(this);
        eqCurve.setBackground(box(BG_INSET, BORDER_CARD, 8));
        LinearLayout.LayoutParams eqLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        eqLp.topMargin = dp(8);
        eqLp.bottomMargin = dp(8);
        eqCurve.setLayoutParams(eqLp);
        eqCurve.setListener(new EqCurveView.Listener() {
            @Override
            public void onBandSelected(int band) {
                selectedBand = band;
                refreshUI(null);
            }

            @Override
            public void onBandChanged(int band, float hz, float db) {
                if (updatingUi) return;
                selectedBand = band;
                setBandHz(band, hz);
                setBandDb(band, db);
                tweak(BAND_SCOPES[band], () -> {});
            }
        });
        card.addView(eqCurve);

        // Always-visible 3-band Gain faders
        LinearLayout gainsRow = row(Gravity.CENTER_VERTICAL);
        for (int i = 0; i < 3; i++) {
            final int band = i;
            LinearLayout box = new LinearLayout(this);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setBackground(box(BG_INSET, BORDER_CARD, 8));
            box.setPadding(dp(8), dp(6), dp(8), dp(6));
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) blp.leftMargin = dp(6);
            box.setLayoutParams(blp);

            LinearLayout top = row(Gravity.CENTER_VERTICAL);
            TextView lbl = smallMuted(BAND_NAMES[i]);
            lbl.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            top.addView(lbl);
            gainVals[i] = smallValue("+0.0 dB");
            top.addView(gainVals[i]);
            box.addView(top);

            int maxSteps = Math.round((MAX_DB[i] - MIN_DB[i]) / 0.5f);
            SeekBar sb = styledSeekBar(maxSteps);
            sb.setOnSeekBarChangeListener(simpleSeek(progress -> {
                selectedBand = band;
                setBandDb(band, MIN_DB[band] + progress * 0.5f);
                tweak(BAND_SCOPES[band], () -> {});
            }));
            gainSliders[i] = sb;
            box.addView(withNudges(sb, true,
                    () -> { selectedBand = band; tweak(BAND_SCOPES[band], () -> setBandDb(band, getBandDb(band) - 0.5f)); },
                    () -> { selectedBand = band; tweak(BAND_SCOPES[band], () -> setBandDb(band, getBandDb(band) + 0.5f)); }));
            gainsRow.addView(box);
        }
        card.addView(gainsRow);

        // Selected band Freq & Q
        LinearLayout fqRow = row(Gravity.CENTER_VERTICAL);
        setMargins(fqRow, 0, dp(8), 0, 0);

        LinearLayout freqBox = new LinearLayout(this);
        freqBox.setOrientation(LinearLayout.VERTICAL);
        freqBox.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout fTop = row(Gravity.CENTER_VERTICAL);
        freqLabel = smallMuted("Bass Freq");
        freqLabel.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        fTop.addView(freqLabel);
        freqVal = smallValue("75 Hz");
        fTop.addView(freqVal);
        freqBox.addView(fTop);

        LinearLayout fCtrl = row(Gravity.CENTER_VERTICAL);
        fCtrl.addView(nudgeBtn("−", () -> nudgeActiveBandHz(-1)));
        freqSlider = styledSeekBar(100);
        freqSlider.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        freqSlider.setOnSeekBarChangeListener(simpleSeek(progress -> {
            float val = MIN_HZ[selectedBand] + progress * STEP_HZ[selectedBand];
            setBandHz(selectedBand, val);
            tweak(BAND_SCOPES[selectedBand], () -> {});
        }));
        fCtrl.addView(freqSlider);
        fCtrl.addView(nudgeBtn("+", () -> nudgeActiveBandHz(1)));
        freqBox.addView(fCtrl);
        fqRow.addView(freqBox);

        LinearLayout qBox = new LinearLayout(this);
        qBox.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams qlp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        qlp.leftMargin = dp(10);
        qBox.setLayoutParams(qlp);
        LinearLayout qTop = row(Gravity.CENTER_VERTICAL);
        TextView qLbl = smallMuted("Q Width");
        qLbl.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        qTop.addView(qLbl);
        qVal = smallValue("0.6");
        qTop.addView(qVal);
        qBox.addView(qTop);

        LinearLayout qCtrl = row(Gravity.CENTER_VERTICAL);
        qCtrl.addView(nudgeBtn("−", () -> nudgeActiveBandQ(-0.1f)));
        qSlider = styledSeekBar(19);
        qSlider.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        qSlider.setOnSeekBarChangeListener(simpleSeek(progress -> {
            setBandQ(selectedBand, 0.1f + progress * 0.1f);
            tweak(BAND_SCOPES[selectedBand], () -> {});
        }));
        qCtrl.addView(qSlider);
        qCtrl.addView(nudgeBtn("+", () -> nudgeActiveBandQ(0.1f)));
        qBox.addView(qCtrl);
        fqRow.addView(qBox);

        card.addView(fqRow);
        return card;
    }

    private LinearLayout buildDspColumn() {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);

        // Card 1: DSP Processing
        LinearLayout dsp = cardLayout();
        dsp.addView(sectionLabel("DTS PROCESSING"));

        LinearLayout modeSeg = new LinearLayout(this);
        modeSeg.setOrientation(LinearLayout.HORIZONTAL);
        modeSeg.setBackground(box(BG_INSET, BORDER_CARD, 8));
        modeSeg.setPadding(dp(3), dp(3), dp(3), dp(3));
        LinearLayout.LayoutParams msLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        msLp.topMargin = dp(8);
        modeSeg.setLayoutParams(msLp);
        for (int i = 0; i < MODE_VALUES.length; i++) {
            final int mVal = MODE_VALUES[i];
            TextView mb = segBtn(MODE_LABELS[i], () -> tweak(Scope.MODE, () -> mode = mVal));
            mb.setGravity(Gravity.CENTER);
            mb.setPadding(dp(4), dp(7), dp(4), dp(7));
            mb.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            modeBtns[i] = mb;
            modeSeg.addView(mb);
        }
        dsp.addView(modeSeg);

        LinearLayout tiles = row(Gravity.CENTER_VERTICAL);
        setMargins(tiles, 0, dp(10), 0, dp(10));
        spatialBtn = tileToggle("Spatial", () -> tweak(Scope.SPATIAL, () -> {
            int next = (centerFocus == 1 && phantom == 1 && outMode == 1) ? 0 : 1;
            centerFocus = next; phantom = next; outMode = next;
        }));
        centerBtn = tileToggle("Center", () -> tweak(Scope.CENTER, () -> centerMode = 1 - centerMode));
        truBassBtn = tileToggle("TruBass", () -> tweak(Scope.TRUBASS, () -> truBass = 1 - truBass));
        autoLvlBtn = tileToggle("AutoLvl", () -> tweak(Scope.AUTO_LEVELER, () -> autoLeveler = 1 - autoLeveler));
        tiles.addView(spatialBtn, tileLp(0));
        tiles.addView(centerBtn, tileLp(dp(6)));
        tiles.addView(truBassBtn, tileLp(dp(6)));
        autoLvlBtn.setOnLongClickListener(v -> {
            tweak(Scope.AUTO_LEVELER, () -> autoLeveler = 0);
            showToast("AutoLvl OFF requested • DSP state unknown");
            return true;
        });
        tiles.addView(autoLvlBtn, tileLp(dp(6)));
        dsp.addView(tiles);

        // ALE Limiter + Focus Gain
        LinearLayout limFocusRow = row(Gravity.CENTER_VERTICAL);

        LinearLayout aleBox = new LinearLayout(this);
        aleBox.setOrientation(LinearLayout.VERTICAL);
        aleBox.setBackground(box(BG_INSET, BORDER_CARD, 8));
        aleBox.setPadding(dp(10), dp(8), dp(10), dp(8));
        aleBox.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        LinearLayout aleTop = row(Gravity.CENTER_VERTICAL);
        aleToggleBtn = pill("ALE: ON", ACCENT, TEXT_PRIMARY, ACCENT_BORDER);
        aleToggleBtn.setOnClickListener(v -> tweak(Scope.ALE_MASTER, () -> aleOn = 1 - aleOn));
        aleTop.addView(aleToggleBtn);
        View aleSpacer = new View(this);
        aleSpacer.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f));
        aleTop.addView(aleSpacer);
        aleVal = smallValue("-3.0 dB");
        aleTop.addView(aleVal);
        aleBox.addView(aleTop);

        aleSlider = styledSeekBar(12); // -6.0 to 0.0 in 0.5 dB steps
        aleSlider.setOnSeekBarChangeListener(simpleSeek(progress -> {
            aleLim = -6.0f + progress * 0.5f;
            tweak(Scope.LIMITER, () -> {});
        }));
        LinearLayout aleCtrl = withNudges(aleSlider, true,
                () -> tweak(Scope.LIMITER, () -> { aleLim = clamp(aleLim - 0.5f, -6.0f, 0f); }),
                () -> tweak(Scope.LIMITER, () -> { aleLim = clamp(aleLim + 0.5f, -6.0f, 0f); }));
        setMargins(aleCtrl, 0, dp(4), 0, 0);
        aleBox.addView(aleCtrl);
        limFocusRow.addView(aleBox);

        LinearLayout focusBox = new LinearLayout(this);
        focusBox.setOrientation(LinearLayout.VERTICAL);
        focusBox.setBackground(box(BG_INSET, BORDER_CARD, 8));
        focusBox.setPadding(dp(10), dp(8), dp(10), dp(8));
        LinearLayout.LayoutParams fbLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f);
        fbLp.leftMargin = dp(8);
        focusBox.setLayoutParams(fbLp);

        LinearLayout focusTop = row(Gravity.CENTER_VERTICAL);
        TextView fLbl = smallMuted("Focus Gain");
        fLbl.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        focusTop.addView(fLbl);
        focusGainVal = smallValue("0.5");
        focusTop.addView(focusGainVal);
        focusBox.addView(focusTop);

        focusGainSlider = styledSeekBar(10); // 0.0 to 1.0 in 0.1 steps
        focusGainSlider.setOnSeekBarChangeListener(simpleSeek(progress -> {
            focusGain = clamp(progress * 0.1f, 0f, 1.0f);
            tweak(Scope.SPATIAL, () -> {});
        }));
        LinearLayout fgCtrl = withNudges(focusGainSlider, true,
                () -> tweak(Scope.SPATIAL, () -> focusGain = clamp(focusGain - 0.1f, 0f, 1.0f)),
                () -> tweak(Scope.SPATIAL, () -> focusGain = clamp(focusGain + 0.1f, 0f, 1.0f)));
        setMargins(fgCtrl, 0, dp(6), 0, 0);
        focusBox.addView(fgCtrl);
        limFocusRow.addView(focusBox);

        dsp.addView(limFocusRow);
        col.addView(dsp, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        // Card 2: Speaker Delays & Balance/Fade
        LinearLayout delays = cardLayout();
        LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        dLp.topMargin = dp(6);
        delays.setLayoutParams(dLp);
        LinearLayout stageHdr = row(Gravity.CENTER_VERTICAL);
        TextView stTitle = sectionLabel("DELAY & SOUNDSTAGE");
        stTitle.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        stageHdr.addView(stTitle);
        TextView centerStageBtn = pill("Center Stage", BG_INSET, TEXT_MUTED, BORDER_CARD);
        centerStageBtn.setOnClickListener(v -> {
            balance = 0; fade = 0;
            showToast("Balance & Fade centered");
            saveAndApply(EnumSet.of(Scope.BALANCE, Scope.FADE), 0);
        });
        stageHdr.addView(centerStageBtn);
        delays.addView(stageHdr);

        LinearLayout frTop = row(Gravity.CENTER_VERTICAL);
        setMargins(frTop, 0, dp(6), 0, 0);
        TextView frLbl = smallMuted("Front-Right");
        frLbl.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        frTop.addView(frLbl);
        frVal = smallValue("1.3 ms");
        frTop.addView(frVal);
        delays.addView(frTop);

        LinearLayout frCtrl = row(Gravity.CENTER_VERTICAL);
        frCtrl.addView(nudgeBtn("−", () -> tweak(Scope.FRONT_DELAY, () -> frDelay = clamp(frDelay - 0.1f, 0f, 3.0f))));
        frSlider = styledSeekBar(30);
        frSlider.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        frSlider.setOnSeekBarChangeListener(simpleSeek(p -> tweak(Scope.FRONT_DELAY, () -> frDelay = clamp(p * 0.1f, 0f, 3.0f))));
        frCtrl.addView(frSlider);
        frCtrl.addView(nudgeBtn("+", () -> tweak(Scope.FRONT_DELAY, () -> frDelay = clamp(frDelay + 0.1f, 0f, 3.0f))));
        delays.addView(frCtrl);

        LinearLayout rrTop = row(Gravity.CENTER_VERTICAL);
        setMargins(rrTop, 0, dp(4), 0, 0);
        TextView rrLbl = smallMuted("Rear-Right");
        rrLbl.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        rrTop.addView(rrLbl);
        rrVal = smallValue("1.0 ms");
        rrTop.addView(rrVal);
        delays.addView(rrTop);

        LinearLayout rrCtrl = row(Gravity.CENTER_VERTICAL);
        rrCtrl.addView(nudgeBtn("−", () -> tweak(Scope.REAR_DELAY, () -> rrDelay = clamp(rrDelay - 0.1f, 0f, 3.0f))));
        rrSlider = styledSeekBar(30);
        rrSlider.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        rrSlider.setOnSeekBarChangeListener(simpleSeek(p -> tweak(Scope.REAR_DELAY, () -> rrDelay = clamp(p * 0.1f, 0f, 3.0f))));
        rrCtrl.addView(rrSlider);
        rrCtrl.addView(nudgeBtn("+", () -> tweak(Scope.REAR_DELAY, () -> rrDelay = clamp(rrDelay + 0.1f, 0f, 3.0f))));
        delays.addView(rrCtrl);

        // Balance & Fade row
        LinearLayout bfRow = row(Gravity.CENTER_VERTICAL);
        setMargins(bfRow, 0, dp(6), 0, 0);

        LinearLayout balBox = new LinearLayout(this);
        balBox.setOrientation(LinearLayout.VERTICAL);
        balBox.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout balTop = row(Gravity.CENTER_VERTICAL);
        TextView bLbl = smallMuted("Balance");
        bLbl.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        balTop.addView(bLbl);
        balVal = smallValue("0");
        balTop.addView(balVal);
        balBox.addView(balTop);
        balSlider = styledSeekBar(20); // -10 to +10
        balSlider.setOnSeekBarChangeListener(simpleSeek(p -> tweak(Scope.BALANCE, () -> balance = p - 10)));
        balBox.addView(withNudges(balSlider, true,
                () -> tweak(Scope.BALANCE, () -> balance = Math.max(-10, balance - 1)),
                () -> tweak(Scope.BALANCE, () -> balance = Math.min(10, balance + 1))));
        bfRow.addView(balBox);

        LinearLayout fadeBox = new LinearLayout(this);
        fadeBox.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams fdbLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        fdbLp.leftMargin = dp(10);
        fadeBox.setLayoutParams(fdbLp);
        LinearLayout fadeTop = row(Gravity.CENTER_VERTICAL);
        TextView fdLbl = smallMuted("Fade");
        fdLbl.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        fadeTop.addView(fdLbl);
        fadeVal = smallValue("0");
        fadeTop.addView(fadeVal);
        fadeBox.addView(fadeTop);
        fadeSlider = styledSeekBar(20); // -10 to +10
        fadeSlider.setOnSeekBarChangeListener(simpleSeek(p -> tweak(Scope.FADE, () -> fade = p - 10)));
        fadeBox.addView(withNudges(fadeSlider, true,
                () -> tweak(Scope.FADE, () -> fade = Math.max(-10, fade - 1)),
                () -> tweak(Scope.FADE, () -> fade = Math.min(10, fade + 1))));
        bfRow.addView(fadeBox);

        delays.addView(bfRow);
        col.addView(delays);
        return col;
    }

    private LinearLayout buildPresetColumn() {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);

        LinearLayout presetsCard = cardLayout();
        presetsCard.addView(sectionLabel("PRESETS"));
        for (int r = 0; r < 3; r++) {
            LinearLayout pRow = row(Gravity.CENTER_VERTICAL);
            setMargins(pRow, 0, dp(8), 0, 0);
            for (int c = 0; c < 2; c++) {
                final int idx = r * 2 + c;
                TextView pBtn = new TextView(this);
                pBtn.setText(effectivePreset(idx).name);
                pBtn.setTextSize(14);
                pBtn.setTypeface(Typeface.DEFAULT_BOLD);
                pBtn.setPadding(dp(10), dp(14), dp(10), dp(14));
                pBtn.setGravity(Gravity.CENTER);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                if (c > 0) lp.leftMargin = dp(6);
                pBtn.setLayoutParams(lp);
                pBtn.setOnClickListener(v -> applyPreset(effectivePreset(idx)));
                pBtn.setOnLongClickListener(v -> { showPresetModal(idx); return true; });
                presetBtns[idx] = pBtn;
                pRow.addView(pBtn);
            }
            presetsCard.addView(pRow);
        }
        col.addView(presetsCard, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        LinearLayout abCard = cardLayout();
        LinearLayout.LayoutParams abLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        abLp.topMargin = dp(8);
        abCard.setLayoutParams(abLp);

        LinearLayout abHdr = row(Gravity.CENTER_VERTICAL);
        TextView abTitle = sectionLabel("A / B / C COMPARE");
        abTitle.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        abHdr.addView(abTitle);
        TextView swapBtn = pill("Cycle", ACCENT, TEXT_PRIMARY, ACCENT_BORDER);
        swapBtn.setOnClickListener(v -> swapAb());
        abHdr.addView(swapBtn);
        abCard.addView(abHdr);

        slotAMeta = addSlotRow(abCard, "Slot A", "A", BootCheck.KEY_CUSTOM_ARGS);
        slotBMeta = addSlotRow(abCard, "Slot B", "B", SLOT_B);
        slotCMeta = addSlotRow(abCard, "Slot C", "C", SLOT_C);

        col.addView(abCard);
        return col;
    }

    private LinearLayout buildAdvancedPage() {
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.HORIZONTAL);

        // Col 1: 6-Channel Speaker Delays
        LinearLayout col1 = cardLayout();
        LinearLayout dHdr = row(Gravity.CENTER_VERTICAL);
        TextView dTitle = sectionLabel("6-CH SPEAKER DELAYS");
        dTitle.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        dHdr.addView(dTitle);
        TextView readBtn = pill("↻ Read current audio settings", BG_INSET, TEXT_PRIMARY, ACCENT_BORDER);
        readBtn.setOnClickListener(v -> readLiveDsp());
        dHdr.addView(readBtn);
        col1.addView(dHdr);

        String[] chNames = { "Front-Left [0]", "Front-Right [1]", "Rear-Left [2]", "Rear-Right [3]", "Center [4]", "Subwoofer [5]" };
        for (int i = 0; i < 6; i++) {
            final int ch = i;
            LinearLayout top = row(Gravity.CENTER_VERTICAL);
            setMargins(top, 0, dp(6), 0, 0);
            TextView lbl = smallMuted(chNames[i]);
            lbl.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            top.addView(lbl);
            advDelayVals[i] = smallValue("0.0 ms");
            top.addView(advDelayVals[i]);
            col1.addView(top);

            SeekBar sb = styledSeekBar(50); // 0.0 to 5.0 ms
            sb.setOnSeekBarChangeListener(simpleSeek(p -> {
                float val = clamp(p * 0.1f, 0f, 5.0f);
                setChannelDelay(ch, val);
                tweak(Scope.ALL_DELAYS, () -> {});
            }));
            advDelaySliders[i] = sb;
            col1.addView(withNudges(sb, true,
                    () -> tweak(Scope.ALL_DELAYS, () -> setChannelDelay(ch, clamp(getChannelDelay(ch) - 0.1f, 0f, 5.0f))),
                    () -> tweak(Scope.ALL_DELAYS, () -> setChannelDelay(ch, clamp(getChannelDelay(ch) + 0.1f, 0f, 5.0f)))));
        }
        page.addView(col1, colLp(4f, 0, dp(8)));

        // Col 2: Focus Positions, Speed Compensation & TruBass
        LinearLayout col2 = cardLayout();
        col2.addView(sectionLabel("FOCUS POSITIONS"));
        LinearLayout fTiles = row(Gravity.CENTER_VERTICAL);
        setMargins(fTiles, 0, dp(8), 0, dp(12));
        frontFocusBtn = tileToggle("Front [0]", () -> tweak(Scope.FOCUS_POS, () -> frontFocus = 1 - frontFocus));
        advCenterFocusBtn = tileToggle("Centre [2]", () -> tweak(Scope.SPATIAL, () -> {
            int next = (centerFocus == 1 && phantom == 1 && outMode == 1) ? 0 : 1;
            centerFocus = next; phantom = next; outMode = next;
        }));
        rearFocusBtn = tileToggle("Rear [1]", () -> tweak(Scope.FOCUS_POS, () -> rearFocus = 1 - rearFocus));
        fTiles.addView(frontFocusBtn, tileLp(0));
        fTiles.addView(advCenterFocusBtn, tileLp(dp(6)));
        fTiles.addView(rearFocusBtn, tileLp(dp(6)));
        col2.addView(fTiles);

        col2.addView(sectionLabel("SPEED COMPENSATION"));
        LinearLayout scRow = new LinearLayout(this);
        scRow.setOrientation(LinearLayout.HORIZONTAL);
        scRow.setBackground(box(BG_INSET, BORDER_CARD, 8));
        scRow.setPadding(dp(3), dp(3), dp(3), dp(3));
        LinearLayout.LayoutParams scLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        scLp.topMargin = dp(8);
        scRow.setLayoutParams(scLp);
        String[] scLabels = { "Off", "Low", "Mid", "High" };
        for (int i = 0; i < 4; i++) {
            final int lvl = i;
            TextView sb = segBtn(scLabels[i], () -> tweak(Scope.SPEED_COMP, () -> speedComp = lvl));
            sb.setGravity(Gravity.CENTER);
            sb.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            speedBtns[i] = sb;
            scRow.addView(sb);
        }
        col2.addView(scRow);

        TextView tbTitle = sectionLabel("TRUBASS (CRACKLE CAUTION)");
        setMargins(tbTitle, 0, dp(12), 0, 0);
        col2.addView(tbTitle);
        LinearLayout tbTiles = row(Gravity.CENTER_VERTICAL);
        setMargins(tbTiles, 0, dp(8), 0, 0);
        tbFrontAdvBtn = tileToggle("Front [0]", () -> tweak(Scope.TRUBASS, () -> truBass = 1 - truBass));
        tbRearAdvBtn = tileToggle("Rear [1]", () -> tweak(Scope.TRUBASS_REAR_SUB, () -> truBassRear = 1 - truBassRear));
        tbSubAdvBtn = tileToggle("Sub [2]", () -> tweak(Scope.TRUBASS_REAR_SUB, () -> truBassSub = 1 - truBassSub));
        tbTiles.addView(tbFrontAdvBtn, tileLp(0));
        tbTiles.addView(tbRearAdvBtn, tileLp(dp(6)));
        tbTiles.addView(tbSubAdvBtn, tileLp(dp(6)));
        col2.addView(tbTiles);
        page.addView(col2, colLp(4f, dp(4), dp(8)));

        // Col 3: Input Gain, ALE Dynamics, Stock Reset & Readback
        LinearLayout col3 = cardLayout();
        LinearLayout gHdr = row(Gravity.CENTER_VERTICAL);
        TextView gTitle = sectionLabel("TRIM & MUSIC RESET");
        gTitle.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        gHdr.addView(gTitle);
        TextView stockBtn = pill("Stock reset", BG_INSET, TEXT_MUTED, ACCENT_BORDER);
        stockBtn.setOnClickListener(v -> showConfirmModal(
                "Restore AU stock defaults?",
                prefs.contains(KEY_STOCK_BASELINE)
                        ? "Restore your unit's captured first-run baseline (delays, balance/fade, speed comp) plus AutoLvl ON, TruBass OFF, Input Gain 1.0, ALE Ref -3.0, Smooth 0.3?"
                        : "Restore B03G_R stock defaults (delays 0.1/1.0/0/1.4, Focus ON, AutoLvl ON, TruBass OFF, Input Gain 1.0, ALE Ref -3.0, Smooth 0.3)?",
                "Restore stock", this::resetAuDefaults));
        gHdr.addView(stockBtn);
        col3.addView(gHdr);

        LinearLayout igTop = row(Gravity.CENTER_VERTICAL);
        setMargins(igTop, 0, dp(8), 0, 0);
        TextView igLbl = smallMuted("DTS Input Gain");
        igLbl.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        igTop.addView(igLbl);
        inputGainVal = smallValue("1.0");
        igTop.addView(inputGainVal);
        col3.addView(igTop);
        inputGainSlider = styledSeekBar(7); // 0.5 to 1.2 in 0.1 steps
        inputGainSlider.setOnSeekBarChangeListener(simpleSeek(p -> tweak(Scope.INPUT_GAIN, () -> inputGain = clamp(0.5f + p * 0.1f, 0.5f, 1.2f))));
        col3.addView(withNudges(inputGainSlider, true,
                () -> tweak(Scope.INPUT_GAIN, () -> inputGain = clamp(inputGain - 0.1f, 0.5f, 1.2f)),
                () -> tweak(Scope.INPUT_GAIN, () -> inputGain = clamp(inputGain + 0.1f, 0.5f, 1.2f))));

        LinearLayout arTop = row(Gravity.CENTER_VERTICAL);
        setMargins(arTop, 0, dp(4), 0, 0);
        TextView arLbl = smallMuted("ALE Ref Level");
        arLbl.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        arTop.addView(arLbl);
        aleRefVal = smallValue("-3.0 dB");
        arTop.addView(aleRefVal);
        col3.addView(arTop);
        aleRefSlider = styledSeekBar(12); // -12.0 to 0.0 dB
        aleRefSlider.setOnSeekBarChangeListener(simpleSeek(p -> tweak(Scope.ALE_DYN, () -> aleRef = -12.0f + p)));
        col3.addView(withNudges(aleRefSlider, true,
                () -> tweak(Scope.ALE_DYN, () -> aleRef = clamp(aleRef - 1.0f, -12.0f, 0f)),
                () -> tweak(Scope.ALE_DYN, () -> aleRef = clamp(aleRef + 1.0f, -12.0f, 0f))));

        LinearLayout asTop = row(Gravity.CENTER_VERTICAL);
        setMargins(asTop, 0, dp(4), 0, 0);
        TextView asLbl = smallMuted("ALE Smooth Time");
        asLbl.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        asTop.addView(asLbl);
        aleSmoothVal = smallValue("0.3");
        asTop.addView(aleSmoothVal);
        col3.addView(asTop);
        aleSmoothSlider = styledSeekBar(9); // 0.1 to 1.0
        aleSmoothSlider.setOnSeekBarChangeListener(simpleSeek(p -> tweak(Scope.ALE_DYN, () -> aleSmooth = clamp(0.1f + p * 0.1f, 0.1f, 1.0f))));
        col3.addView(withNudges(aleSmoothSlider, true,
                () -> tweak(Scope.ALE_DYN, () -> aleSmooth = clamp(aleSmooth - 0.1f, 0.1f, 1.0f)),
                () -> tweak(Scope.ALE_DYN, () -> aleSmooth = clamp(aleSmooth + 0.1f, 0.1f, 1.0f))));

        liveReadText = new TextView(this);
        liveReadText.setText("Tap '↻ Read current tuning' to query delays, balance, fade, and speed comp.");
        liveReadText.setTextColor(TEXT_MUTED);
        liveReadText.setTextSize(14);
        liveReadText.setBackground(box(BG_INSET, BORDER_CARD, 8));
        liveReadText.setPadding(dp(10), dp(10), dp(10), dp(10));
        LinearLayout.LayoutParams lrLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        lrLp.topMargin = dp(8);
        liveReadText.setLayoutParams(lrLp);
        col3.addView(liveReadText);
        page.addView(col3, colLp(4f, dp(4), 0));

        return page;
    }

    private void captureStockBaselineIfNeeded() {
        if (prefs.contains(KEY_STOCK_BASELINE)) return;
        final boolean seedFresh = !prefs.contains(BootCheck.KEY_ARGS);
        applyExecutor.execute(() -> {
            String apkPath = getApplicationInfo().sourceDir;
            String cmd = "CLASSPATH=" + apkPath + ":/system/framework/aptiv.support.car.jar "
                    + "app_process /system/bin au.h6gt.audiotuner.DtsSwitch --read 2>&1";
            try {
                String out = LocalAdbShell.exec(cmd, 8000).trim();
                if (out.startsWith("READ ")) {
                    String[] p = out.split("\\s+");
                    if (p.length >= 10) {
                        prefs.edit().putString(KEY_STOCK_BASELINE, out).apply();
                        if (seedFresh) {
                            mainHandler.post(() -> {
                                applyReadArray(p);
                                refreshUI(null);
                            });
                        }
                    }
                }
            } catch (Exception ignored) {}
        });
    }

    private void applyReadArray(String[] p) {
        flDelay = Float.parseFloat(p[1]);
        frDelay = Float.parseFloat(p[2]);
        rlDelay = Float.parseFloat(p[3]);
        rrDelay = Float.parseFloat(p[4]);
        centerDelay = Float.parseFloat(p[5]);
        subDelay = Float.parseFloat(p[6]);
        balance = Integer.parseInt(p[7]);
        fade = Integer.parseInt(p[8]);
        speedComp = Math.max(0, Math.min(3, Integer.parseInt(p[9])));
    }

    private void readLiveDsp() {
        showToast("Reading live DSP state…");
        applyExecutor.execute(() -> {
            String apkPath = getApplicationInfo().sourceDir;
            String cmd = "CLASSPATH=" + apkPath + ":/system/framework/aptiv.support.car.jar "
                    + "app_process /system/bin au.h6gt.audiotuner.DtsSwitch --read 2>&1";
            try {
                String out = LocalAdbShell.exec(cmd, 8000).trim();
                mainHandler.post(() -> {
                    if (out.startsWith("READ ")) {
                        String[] p = out.split("\\s+");
                        if (p.length >= 10) {
                            applyReadArray(p);
                            String ts = new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date());
                            liveReadText.setTextColor(TEXT_PRIMARY);
                            liveReadText.setText(String.format(Locale.US,
                                    "Captured at %s\n\nFL: %.2f ms   FR: %.2f ms\nRL: %.2f ms   RR: %.2f ms\nCenter: %.2f ms   Sub: %.2f ms\n\nBalance: %d   Fade: %d\nSpeed Comp: %d",
                                    ts, flDelay, frDelay, rlDelay, rrDelay, centerDelay, subDelay, balance, fade, speedComp));
                            showToast("Live DSP state loaded");
                            refreshUI(null);
                            return;
                        }
                    }
                    liveReadText.setTextColor(STATUS_ERR);
                    liveReadText.setText("Read failed:\n" + out);
                    showToast("Read failed");
                });
            } catch (Exception e) {
                mainHandler.post(() -> {
                    liveReadText.setTextColor(STATUS_ERR);
                    liveReadText.setText("Read error: " + e.getMessage());
                });
            }
        });
    }

    private float getChannelDelay(int ch) {
        switch (ch) {
            case 0: return flDelay;
            case 1: return frDelay;
            case 2: return rlDelay;
            case 3: return rrDelay;
            case 4: return centerDelay;
            default: return subDelay;
        }
    }

    private void setChannelDelay(int ch, float val) {
        switch (ch) {
            case 0: flDelay = val; break;
            case 1: frDelay = val; break;
            case 2: rlDelay = val; break;
            case 3: rrDelay = val; break;
            case 4: centerDelay = val; break;
            default: subDelay = val; break;
        }
    }

    private TextView addSlotRow(LinearLayout parent, String title, String slot, String key) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.HORIZONTAL);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setBackground(box(BG_INSET, BORDER_CARD, 8));
        box.setPadding(dp(10), dp(8), dp(10), dp(8));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        lp.topMargin = dp(8);
        box.setLayoutParams(lp);

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams infoLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        infoLp.rightMargin = dp(8);
        info.setLayoutParams(infoLp);
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextColor(TEXT_PRIMARY);
        t.setTextSize(15);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        info.addView(t);
        slotTitleViews[slot.charAt(0) - 'A'] = t;
        TextView meta = smallMuted("Empty");
        meta.setTextColor(0xFFC5CFD8);
        meta.setTextSize(14);
        meta.setSingleLine(true);
        info.addView(meta);
        box.addView(info);

        box.setOnLongClickListener(v -> { showSlotRenameModal(slot, key); return true; });

        TextView loadBtn = pill("Load", BG_CARD, TEXT_PRIMARY, BORDER_CARD);
        loadBtn.setOnClickListener(v -> loadSlot(slot, key));
        box.addView(loadBtn);

        TextView saveBtn = pill("Save", BG_CARD, TEXT_PRIMARY, BORDER_CARD);
        setMargins(saveBtn, dp(6), 0, 0, 0);
        saveBtn.setOnClickListener(v -> saveSlot(slot, key));
        box.addView(saveBtn);

        parent.addView(box);
        return meta;
    }

    private void applyPreset(Preset p) {
        label = p.name; mode = p.mode;
        bassHz = p.bHz; bassQ = p.bQ; bassDb = p.bDb;
        midHz = p.mHz; midQ = p.mQ; midDb = p.mDb;
        trebHz = p.tHz; trebQ = p.tQ; trebDb = p.tDb;
        centerFocus = p.cf; phantom = p.ph; outMode = p.om; truBass = p.tb;
        frDelay = p.fr; rrDelay = p.rr; aleOn = p.ale; aleLim = p.lim; centerMode = p.cm;
        focusGain = p.fg;
        frontFocus = 1; rearFocus = 1; autoLeveler = 1;
        lastSnapshotArgs = encodeArgs();
        activeSlot = null;
        showToast("Selected " + p.name);
        saveAndApply(EnumSet.allOf(Scope.class), 0);
    }

    /** The preset in slot idx: the user's override if saved, else the factory preset. */
    private Preset effectivePreset(int idx) {
        String args = prefs.getString("preset_args_" + idx, null);
        if (args == null) return PRESETS[idx];
        String name = prefs.getString("preset_name_" + idx, PRESETS[idx].name);
        try {
            String[] p = args.trim().split("\\s+");
            return new Preset(name,
                    Integer.parseInt(p[0]),
                    Float.parseFloat(p[1]), Float.parseFloat(p[2]), Float.parseFloat(p[3]),
                    Float.parseFloat(p[4]), Float.parseFloat(p[5]), Float.parseFloat(p[6]),
                    Float.parseFloat(p[7]), Float.parseFloat(p[8]), Float.parseFloat(p[9]),
                    Integer.parseInt(p[10]), Integer.parseInt(p[11]),
                    Integer.parseInt(p[12]), Integer.parseInt(p[13]),
                    Float.parseFloat(p[14]), Float.parseFloat(p[15]),
                    Integer.parseInt(p[16]), Float.parseFloat(p[17]),
                    Integer.parseInt(p[18]), Float.parseFloat(p[19]));
        } catch (Throwable t) {
            return PRESETS[idx];
        }
    }

    /** Long-press a preset slot: rename/overwrite it with the current tune, or reset to factory. */
    private void showPresetModal(final int idx) {
        final Preset ep = effectivePreset(idx);
        modalContent.removeAllViews();
        TextView hdr = new TextView(this);
        hdr.setText("Preset slot " + (idx + 1));
        hdr.setTextColor(TEXT_PRIMARY);
        hdr.setTextSize(18);
        hdr.setTypeface(Typeface.DEFAULT_BOLD);
        modalContent.addView(hdr);

        TextView sub = smallMuted(ep.name.equals(PRESETS[idx].name)
                ? "Factory preset: " + PRESETS[idx].name
                : "Custom preset, currently named \"" + ep.name + "\"");
        setMargins(sub, 0, dp(4), 0, dp(10));
        modalContent.addView(sub);

        EditText nameField = new EditText(this);
        nameField.setText(ep.name);
        nameField.setTextColor(TEXT_PRIMARY);
        nameField.setHintTextColor(TEXT_MUTED);
        nameField.setTextSize(14);
        nameField.setSingleLine(true);
        nameField.setBackground(box(BG_INSET, BORDER_CARD, 8));
        nameField.setPadding(dp(10), dp(8), dp(10), dp(8));
        modalContent.addView(nameField, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        TextView hint = smallMuted("Save stores your current audio settings under this name. Reset restores the factory settings.");
        setMargins(hint, 0, dp(6), 0, dp(10));
        modalContent.addView(hint);

        LinearLayout footer = row(Gravity.END);
        TextView reset = pill("Reset to factory", BG_INSET, TEXT_MUTED, BORDER_CARD);
        reset.setOnClickListener(v -> {
            prefs.edit().remove("preset_name_" + idx).remove("preset_args_" + idx).apply();
            hideModal();
            showToast("Preset reset to factory");
            refreshUI(null);
        });
        footer.addView(reset);
        TextView save = pill("Save current audio settings", ACCENT, TEXT_PRIMARY, ACCENT_BORDER);
        save.setOnClickListener(v -> {
            String nm = nameField.getText().toString().trim();
            if (nm.isEmpty()) nm = PRESETS[idx].name;
            prefs.edit()
                    .putString("preset_name_" + idx, nm)
                    .putString("preset_args_" + idx, encodeArgs())
                    .apply();
            hideModal();
            showToast("Saved preset \"" + nm + "\"");
            refreshUI(null);
        });
        LinearLayout.LayoutParams saveLp = footer.getLayoutParams() instanceof LinearLayout.LayoutParams
                ? (LinearLayout.LayoutParams) footer.getLayoutParams() : new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        saveLp.leftMargin = dp(8);
        footer.addView(save, saveLp);
        modalContent.addView(footer);
        modalOverlay.setVisibility(View.VISIBLE);
    }

    private void flattenEq() {
        bassDb = 0f; midDb = 0f; trebDb = 0f;
        if (!label.equals("Custom") && !label.endsWith(" • Modified")) {
            label = label + " • Modified";
        }
        showToast("EQ flattened (0.0 dB)");
        saveAndApply(EnumSet.of(Scope.BASS, Scope.MID, Scope.TREBLE), 0);
    }

    private void resetToSnapshot() {
        BootCheck.Mode boot = BootCheck.Mode.read(prefs);
        String bootArgs = prefs.getString(BootCheck.KEY_BOOT_PROFILE, null);
        if (boot == BootCheck.Mode.PROFILE && bootArgs != null) {
            decodeArgs(bootArgs);
            label = "Boot audio settings";
            lastSnapshotArgs = encodeArgs();
            showToast("Restored saved boot settings");
        } else {
            decodeArgs(lastSnapshotArgs);
            if (label.endsWith(" • Modified")) label = label.replace(" • Modified", "");
            showToast("Reset to " + label);
        }
        saveAndApply(EnumSet.allOf(Scope.class), 0);
    }

    private void resetAuDefaults() {
        String baseline = prefs.getString(KEY_STOCK_BASELINE, null);
        if (baseline != null) {
            String[] p = baseline.trim().split("\\s+");
            if (p.length >= 10) {
                try {
                    applyReadArray(p);
                } catch (Exception ignored) {}
            }
            showToast("Restored captured stock baseline");
        } else {
            flDelay = 0.1f; frDelay = 1.0f; rlDelay = 0f; rrDelay = 1.4f; centerDelay = 0f; subDelay = 0f;
            balance = 0; fade = 0; speedComp = 2;
            showToast("Restored B03G_R stock defaults");
        }
        frontFocus = 1; rearFocus = 1;
        inputGain = 1.0f; aleRef = -3.0f; aleSmooth = 0.3f;
        truBass = 0; truBassRear = 0; truBassSub = 0; autoLeveler = 1;
        saveAndApply(EnumSet.of(Scope.ALL_DELAYS, Scope.BALANCE, Scope.FADE, Scope.FOCUS_POS,
                Scope.SPEED_COMP, Scope.INPUT_GAIN, Scope.ALE_DYN, Scope.TRUBASS, Scope.TRUBASS_REAR_SUB, Scope.AUTO_LEVELER), 0);
    }

    private void swapAb() {
        boolean hasA = prefs.contains(BootCheck.KEY_CUSTOM_ARGS);
        boolean hasB = prefs.contains(SLOT_B);
        boolean hasC = prefs.contains(SLOT_C);
        if (!hasA && !hasB && !hasC) {
            showToast("All slots are empty");
            return;
        }
        if ("A".equals(activeSlot)) {
            if (hasB) loadSlot("B", SLOT_B);
            else if (hasC) loadSlot("C", SLOT_C);
            else loadSlot("A", BootCheck.KEY_CUSTOM_ARGS);
        } else if ("B".equals(activeSlot)) {
            if (hasC) loadSlot("C", SLOT_C);
            else if (hasA) loadSlot("A", BootCheck.KEY_CUSTOM_ARGS);
            else loadSlot("B", SLOT_B);
        } else {
            if (hasA) loadSlot("A", BootCheck.KEY_CUSTOM_ARGS);
            else if (hasB) loadSlot("B", SLOT_B);
            else loadSlot("C", SLOT_C);
        }
    }

    private String slotName(String slot, String key) {
        return prefs.getString("slot_name_" + key, "Slot " + slot);
    }

    /** Long-press a slot row: rename it, or drop the custom name back to the default. */
    private void showSlotRenameModal(final String slot, final String key) {
        modalContent.removeAllViews();
        TextView hdr = new TextView(this);
        hdr.setText("Rename slot " + slot);
        hdr.setTextColor(TEXT_PRIMARY);
        hdr.setTextSize(18);
        hdr.setTypeface(Typeface.DEFAULT_BOLD);
        modalContent.addView(hdr);

        EditText nameField = new EditText(this);
        nameField.setText(slotName(slot, key));
        nameField.setTextColor(TEXT_PRIMARY);
        nameField.setHintTextColor(TEXT_MUTED);
        nameField.setTextSize(14);
        nameField.setSingleLine(true);
        nameField.setBackground(box(BG_INSET, BORDER_CARD, 8));
        nameField.setPadding(dp(10), dp(8), dp(10), dp(8));
        LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        nl.topMargin = dp(10);
        modalContent.addView(nameField, nl);

        LinearLayout footer = row(Gravity.END);
        TextView reset = pill("Default name", BG_INSET, TEXT_MUTED, BORDER_CARD);
        reset.setOnClickListener(v -> {
            prefs.edit().remove("slot_name_" + key).apply();
            hideModal();
            showToast("Slot " + slot + " renamed to default");
            refreshUI(null);
        });
        footer.addView(reset);
        TextView save = pill("Rename", ACCENT, TEXT_PRIMARY, ACCENT_BORDER);
        save.setOnClickListener(v -> {
            String nm = nameField.getText().toString().trim();
            if (nm.isEmpty()) nm = "Slot " + slot;
            prefs.edit().putString("slot_name_" + key, nm).apply();
            hideModal();
            showToast("Renamed to \"" + nm + "\"");
            refreshUI(null);
        });
        LinearLayout.LayoutParams saveLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        saveLp.leftMargin = dp(8);
        footer.addView(save, saveLp);
        modalContent.addView(footer);
        modalOverlay.setVisibility(View.VISIBLE);
    }

    private void saveSlot(String slot, String key) {
        final String args = encodeArgs();
        if (prefs.contains(key)) {
            showConfirmModal("Replace Slot " + slot + "?",
                    "Overwrite the existing audio settings saved in Slot " + slot + " with your current ones?",
                    "Replace", () -> storeSlot(slot, key, args));
        } else {
            storeSlot(slot, key, args);
        }
    }

    private void storeSlot(String slot, String key, String args) {
        activeSlot = slot;
        lastSnapshotArgs = args;
        prefs.edit().putString(key, args).putString(BootCheck.KEY_STATUS, "Saved profile " + slot).apply();
        showToast("Saved Slot " + slot);
        refreshUI(null);
    }

    private void loadSlot(String slot, String key) {
        String saved = prefs.getString(key, null);
        if (saved == null) {
            showToast("Slot " + slot + " is empty");
            return;
        }
        decodeArgs(saved);
        label = slotName(slot, key);
        activeSlot = slot;
        lastSnapshotArgs = encodeArgs();
        showToast("Loaded Slot " + slot);
        saveAndApply(EnumSet.allOf(Scope.class), 0);
    }

    private void tweak(Scope scope, Runnable change) {
        change.run();
        if (!label.equals("Custom") && !label.endsWith(" • Modified")) {
            label = label + " • Modified";
        }
        saveAndApply(EnumSet.of(scope), 250);
    }

/** Fixed height only for the long help bubble; short alerts wrap to content. */
    private void sizeModal(boolean fixed) {
        android.view.ViewGroup.LayoutParams lp = modalCard.getLayoutParams();
        lp.height = fixed
                ? getResources().getDisplayMetrics().heightPixels - dp(24)
                : android.view.ViewGroup.LayoutParams.WRAP_CONTENT;
        modalCard.setLayoutParams(lp);
    }

    private void chooseBootMode() {
        sizeModal(false);
        modalContent.removeAllViews();
        TextView hdr = new TextView(this);
        hdr.setText("Boot Startup Audio");
        hdr.setTextColor(TEXT_PRIMARY);
        hdr.setTextSize(18);
        hdr.setTypeface(Typeface.DEFAULT_BOLD);
        modalContent.addView(hdr);

        TextView sub = smallMuted("Choose what runs automatically when the head unit boots:");
        setMargins(sub, 0, dp(4), 0, dp(12));
        modalContent.addView(sub);

        BootCheck.Mode currentMode = BootCheck.Mode.read(prefs);
        String savedProfile = prefs.getString(BootCheck.KEY_BOOT_PROFILE, "");
        boolean matchesCurrent = currentMode == BootCheck.Mode.PROFILE && encodeArgs().equals(savedProfile);

        addBootOption(BootCheck.Mode.OFF, "Off",
                "Leave stock head-unit audio untouched on boot.",
                currentMode == BootCheck.Mode.OFF);
        addBootOption(BootCheck.Mode.MUSIC, "MUSIC mode only",
                "Switch DTS to MUSIC on boot without touching EQ or delays.",
                currentMode == BootCheck.Mode.MUSIC);

        String profileTitle = (currentMode == BootCheck.Mode.PROFILE && !matchesCurrent)
                ? "Update boot settings to current"
                : "Restore current settings on boot";
        String profileDesc = (currentMode == BootCheck.Mode.PROFILE)
                ? (matchesCurrent ? "Active: current settings are saved for boot." : "Saved boot settings differ from your current tweaks. Tap to update.")
                : "Save your current EQ, DSP switches, and delays for boot.";
        addBootOption(BootCheck.Mode.PROFILE, profileTitle, profileDesc,
                currentMode == BootCheck.Mode.PROFILE);

        LinearLayout footer = row(Gravity.END);
        setMargins(footer, 0, dp(12), 0, 0);
        TextView closeBtn = pill("Close", BG_INSET, TEXT_MUTED, BORDER_CARD);
        closeBtn.setOnClickListener(v -> hideModal());
        footer.addView(closeBtn);
        modalContent.addView(footer);

        modalOverlay.setVisibility(View.VISIBLE);
    }

    private void addBootOption(BootCheck.Mode targetMode, String title, String desc, boolean active) {
        LinearLayout opt = new LinearLayout(this);
        opt.setOrientation(LinearLayout.VERTICAL);
        opt.setBackground(box(active ? ACCENT : BG_INSET, active ? ACCENT_BORDER : BORDER_CARD, 10));
        opt.setPadding(dp(14), dp(12), dp(14), dp(12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        opt.setLayoutParams(lp);

        TextView t = new TextView(this);
        t.setText((active ? "● " : "") + title);
        t.setTextColor(TEXT_PRIMARY);
        t.setTextSize(16);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        opt.addView(t);

        TextView dTv = smallMuted(desc);
        setMargins(dTv, 0, dp(3), 0, 0);
        opt.addView(dTv);

        opt.setOnClickListener(v -> {
            hideModal();
            saveBootMode(targetMode);
        });
        modalContent.addView(opt);
    }

    private int introPage;

    /** Two-page first-launch intro: how it works, then the disclaimer. Dots show the page; Back/Next navigate; the last page finishes with Got it. */
    private void showIntroModal(final boolean requireAck) {
        introPage = 0;
        renderIntroModal(requireAck);
        modalOverlay.setVisibility(View.VISIBLE);
    }

    private void renderIntroModal(final boolean requireAck) {
        sizeModal(false);
        modalContent.removeAllViews();
        TextView hdr = new TextView(this);
        hdr.setText(introPage == 0 ? "How it works" : "Before you start");
        hdr.setTextColor(TEXT_PRIMARY);
        hdr.setTextSize(18);
        hdr.setTypeface(Typeface.DEFAULT_BOLD);
        modalContent.addView(hdr);

        TextView body = smallMuted(introPage == 0
                ? "Audio Tuner changes the car's sound while you listen. Your audio settings live in memory, "
                  + "not on disk or in the car's software.\n\n"
                  + "• Turn on Boot → Saved profile and your audio settings come back by themselves after every start.\n"
                  + "• Switch between Bluetooth, media or the camera and your audio settings stay put; the app re-applies them for you.\n"
                  + "• The ⓘ button always has the full control list and this intro again."
                : "Audio Tuner adjusts the factory sound in memory only. It never writes to the car's computers, "
                  + "network or system software.\n\n"
                  + "A reboot returns everything to stock unless boot persistence is on (Boot → Saved profile), "
                  + "in which case the app re-applies your audio settings at startup. Persistence is reversible in "
                  + "the app (Boot → Off) or by uninstalling.\n\n"
                  + "Be careful with your adjustments. The presets are safe and tested. Manual changes should be "
                  + "slow and intentional: certain settings, jumped to maximum in one step, can blow your speakers "
                  + ", and your ears.\n\n"
                  + "• Make changes while parked.\n"
                  + "• Before a dealership visit, uninstall the app and turn ADB off.");
        body.setTextColor(TEXT_PRIMARY);
        LinearLayout.LayoutParams bodyLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        bodyLp.setMargins(0, 0, 0, dp(14));
        modalContent.addView(body, bodyLp);

        LinearLayout footer = row(Gravity.CENTER_VERTICAL);
        LinearLayout leftSlot = new LinearLayout(this);
        leftSlot.setOrientation(LinearLayout.HORIZONTAL);
        leftSlot.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        if (introPage > 0) {
            TextView back = pill("Back", BG_INSET, TEXT_MUTED, BORDER_CARD);
            back.setOnClickListener(v -> { introPage--; renderIntroModal(requireAck); });
            leftSlot.addView(back);
        }
        footer.addView(leftSlot, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        LinearLayout dots = row(Gravity.CENTER);
        for (int i = 0; i < 2; i++) {
            TextView d = new TextView(this);
            d.setText("●");
            d.setTextColor(i == introPage ? ACCENT : BORDER_CARD);
            d.setTextSize(10);
            LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            dl.setMargins(dp(4), 0, dp(4), 0);
            dots.addView(d, dl);
        }
        footer.addView(dots, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        LinearLayout rightSlot = new LinearLayout(this);
        rightSlot.setOrientation(LinearLayout.HORIZONTAL);
        rightSlot.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        TextView next = pill(introPage == 0 ? "Next" : "Got it", ACCENT, TEXT_PRIMARY, ACCENT_BORDER);
        next.setOnClickListener(v -> {
            if (introPage == 0) {
                introPage++;
                renderIntroModal(requireAck);
            } else {
                if (requireAck) prefs.edit().putBoolean(KEY_DISCLAIMER_ACK, true).apply();
                hideModal();
            }
        });
        rightSlot.addView(next);
        footer.addView(rightSlot, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        modalContent.addView(footer);
    }

    private void showAboutModal(final boolean requireAck) {
        sizeModal(true);
        modalContent.removeAllViews();
        String ver = "0";
        try { ver = getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Throwable ignored) {}
        TextView hdr = new TextView(this);
        hdr.setText("Audio Tuner v" + ver + " • by oxwc");
        hdr.setTextColor(TEXT_PRIMARY);
        hdr.setTextSize(18);
        hdr.setTypeface(Typeface.DEFAULT_BOLD);
        modalContent.addView(hdr);

        TextView msg = smallMuted(
                "Audio Tuner adjusts the factory sound in memory only. It never writes to the car's computers, "
                + "network or system software.\n\n"
                + "A reboot returns everything to stock unless boot persistence is on (Boot → Saved profile), "
                + "in which case the app re-applies your audio settings at startup. Persistence is reversible in the app "
                + "(Boot → Off) or by uninstalling.\n\n"
                + "Be careful with your adjustments. The presets are safe and tested. Manual changes should be "
                + "slow and intentional: certain settings, jumped to maximum in one step, can blow your speakers "
                + ", and your ears.\n\n"
                + "• Make changes while parked.\n"
                + "• Before a dealership visit, uninstall the app and turn ADB off.");
        msg.setTextColor(TEXT_PRIMARY);
        setMargins(msg, 0, 0, 0, dp(12));
        modalContent.addView(msg);

        TextView helpHdr = sectionLabel("HOW TO USE");
        setMargins(helpHdr, 0, 0, 0, dp(4));
        modalContent.addView(helpHdr);

        TextView help = smallMuted(
                "• Adjust in the Audio settings and Advanced views; presets and the A/B/C comparison slots live in the Audio settings view.\n"
                + "• Persist with Boot → Saved profile. After a reboot the pill shows Boot (1/2), then Boot (2/2); Manual means you applied it by hand.\n"
                + "• If stock audio services overwrite your audio settings, tap ↻ Re-apply audio settings.\n"
                + "• Needs local TCP ADB (127.0.0.1:5556). Enable: adb shell setprop persist.adb.tcp.port 5556. Undo: setprop persist.adb.tcp.port \"\".\n"
                + "• Undo everything: adb uninstall au.h6gt.audiotuner. A reboot clears all RAM tuning anyway.");
        help.setTextColor(TEXT_PRIMARY);
        setMargins(help, 0, 0, 0, dp(12));
        modalContent.addView(help);

        TextView ctrlHdr = sectionLabel("CONTROLS");
        setMargins(ctrlHdr, 0, 0, 0, dp(4));
        modalContent.addView(ctrlHdr);

        TextView controls = smallMuted(
                "PARAMETRIC EQ: Bass/Mid/Treble each have Freq, Q Width and gain; live DSP bands, not a tone curve. Flat EQ resets them.\n"
                + "PRESETS: six factory presets; long-press one to overwrite it with your current audio settings and a name of your own, or reset it to factory. A/B/C COMPARE: three scratch slots; long-press one to rename it.\n"
                + "DTS modes: MUSIC, CINEMA, PRO, MONO, LCRS (left/center/right/surround processing).\n"
                + "Spatial, Focus Gain (inferred), Center Stage (inferred), TruBass (crackle caution), ALE Limiter: DTS spatialisation and bass/level shaping.\n"
                + "6-CH DELAYS: per-speaker time alignment in ms; sets the stage at the seat.\n"
                + "FOCUS POSITIONS: shift the stage toward Front/Centre/Rear (inferred).\n"
                + "SPEED COMPENSATION: adapts the audio settings to vehicle speed (inferred).\n"
                + "DTS Input Gain, Balance, Fade: processor input level and L/R, F/R balance.\n"
                + "ALE Ref Level / Smooth Time: Auto-Leveler reference and smoothing; head-room pinned at -24.0 dB for quiet listening.\n"
                + "TRIM & MUSIC RESET: tuning trim and music-setting reset (partly inferred).\n"
                + "↻ Read current audio settings: snapshot the current DSP into the UI. ↻ Re-apply audio settings: re-assert your settings after stock services overwrite them.\n"
                + "Boot: Off, MUSIC mode only, or Saved profile, applied in two passes at startup.");
        controls.setTextColor(TEXT_PRIMARY);
        setMargins(controls, 0, 0, 0, dp(14));
        modalContent.addView(controls);

        LinearLayout footer = row(Gravity.END);
        TextView ok = pill(requireAck ? "Got it" : "Close", ACCENT, TEXT_PRIMARY, ACCENT_BORDER);
        ok.setOnClickListener(v -> {
            if (requireAck) {
                prefs.edit().putBoolean(KEY_DISCLAIMER_ACK, true).apply();
            }
            hideModal();
        });
        footer.addView(ok);
        modalContent.addView(footer);
        modalOverlay.setVisibility(View.VISIBLE);
    }

    private void showStatusModal() {
        sizeModal(false);
        modalContent.removeAllViews();
        TextView hdr = new TextView(this);
        hdr.setText("Last Apply Status");
        hdr.setTextColor(TEXT_PRIMARY);
        hdr.setTextSize(18);
        hdr.setTypeface(Typeface.DEFAULT_BOLD);
        modalContent.addView(hdr);

        TextView msg = smallMuted(prefs.getString(BootCheck.KEY_STATUS, "Ready"));
        msg.setTextColor(TEXT_PRIMARY);
        setMargins(msg, 0, dp(10), 0, dp(14));
        modalContent.addView(msg);

        LinearLayout footer = row(Gravity.END);
        TextView ok = pill("OK", ACCENT, TEXT_PRIMARY, ACCENT_BORDER);
        ok.setOnClickListener(v -> hideModal());
        footer.addView(ok);
        modalContent.addView(footer);
        modalOverlay.setVisibility(View.VISIBLE);
    }

    private void showConfirmModal(String title, String message, String confirmLabel, Runnable onConfirm) {
        sizeModal(false);
        modalContent.removeAllViews();
        TextView hdr = new TextView(this);
        hdr.setText(title);
        hdr.setTextColor(TEXT_PRIMARY);
        hdr.setTextSize(18);
        hdr.setTypeface(Typeface.DEFAULT_BOLD);
        modalContent.addView(hdr);

        TextView msg = smallMuted(message);
        setMargins(msg, 0, dp(8), 0, dp(16));
        modalContent.addView(msg);

        LinearLayout footer = row(Gravity.END);
        TextView cancel = pill("Cancel", BG_INSET, TEXT_MUTED, BORDER_CARD);
        cancel.setOnClickListener(v -> hideModal());
        footer.addView(cancel);

        TextView confirm = pill(confirmLabel, ACCENT, TEXT_PRIMARY, ACCENT_BORDER);
        setMargins(confirm, dp(10), 0, 0, 0);
        confirm.setOnClickListener(v -> {
            hideModal();
            onConfirm.run();
        });
        footer.addView(confirm);
        modalContent.addView(footer);
        modalOverlay.setVisibility(View.VISIBLE);
    }

    private void hideModal() {
        if (modalOverlay != null) modalOverlay.setVisibility(View.GONE);
    }

    private void saveBootMode(BootCheck.Mode mode) {
        SharedPreferences.Editor edit = prefs.edit()
                .putString(BootCheck.KEY_BOOT_MODE, mode.name())
                .putBoolean(BootCheck.KEY_ENABLED, mode == BootCheck.Mode.PROFILE)
                .putString(BootCheck.KEY_STATUS, mode == BootCheck.Mode.PROFILE
                        ? "Startup snapshot saved" : "Startup saved: " + mode.label);
        if (mode == BootCheck.Mode.PROFILE) {
            edit.putString(BootCheck.KEY_BOOT_PROFILE, encodeArgs());
        }
        edit.apply();
        showToast(mode == BootCheck.Mode.PROFILE ? "Saved current audio settings for boot" : "Boot: " + mode.label);
        refreshUI(null);
    }

    private String encodeArgs() {
        return String.format(Locale.US,
                "%d %.1f %.2f %.1f %.1f %.2f %.1f %.1f %.2f %.1f %d %d %d %d %.1f %.1f %d %.1f %d %.1f %d %d %.1f %.1f %.1f %.1f %d %d %d %.1f %.1f %.1f %d %d %d",
                mode, bassHz, bassQ, bassDb, midHz, midQ, midDb, trebHz, trebQ, trebDb,
                centerFocus, phantom, outMode, truBass, frDelay, rrDelay, aleOn, aleLim, centerMode,
                focusGain, balance, fade, flDelay, rlDelay, centerDelay, subDelay, frontFocus, rearFocus, speedComp,
                inputGain, aleRef, aleSmooth, truBassRear, truBassSub, autoLeveler);
    }

    private void saveAndApply(EnumSet<Scope> scopes, long debounceMs) {
        final String args = encodeArgs();
        prefs.edit()
                .putString(BootCheck.KEY_ARGS, args)
                .putString(BootCheck.KEY_LABEL, label)
                .apply();
        refreshUI("Applying…");
        if (pendingApply != null) mainHandler.removeCallbacks(pendingApply);
        pendingScopes.addAll(scopes);
        pendingApply = () -> {
            String scopedArgs = args + " " + TextUtils.join(",", pendingScopes);
            pendingScopes.clear();
            pendingApply = null;
            applyExecutor.execute(() -> {
                String res = BootCheck.applyWithRetry(getApplicationContext(), scopedArgs, 2, 500, false);
                String ts = new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date());
                prefs.edit().putString(BootCheck.KEY_STATUS, ts + " Manual: " + res).apply();
                mainHandler.post(() -> refreshUI(null));
            });
        };
        mainHandler.postDelayed(pendingApply, debounceMs);
    }

    private void loadFromPrefs() {
        label = prefs.getString(BootCheck.KEY_LABEL, "Flat EQ + MUSIC");
        if (label.equals("Default + MUSIC")) label = "Flat EQ + MUSIC";
        if (label.equals("CINEMA (Stock)")) label = "Flat EQ + CINEMA";
        String args = prefs.getString(BootCheck.KEY_ARGS, BootCheck.DEFAULT_ARGS);
        decodeArgs(args);
        lastSnapshotArgs = encodeArgs();
    }

    private void decodeArgs(String raw) {
        String[] p = raw.trim().split("\\s+");
        if (p.length >= 18) {
            try {
                mode = Integer.parseInt(p[0]);
                bassHz = Float.parseFloat(p[1]); bassQ = Float.parseFloat(p[2]); bassDb = Float.parseFloat(p[3]);
                midHz = Float.parseFloat(p[4]); midQ = Float.parseFloat(p[5]); midDb = Float.parseFloat(p[6]);
                trebHz = Float.parseFloat(p[7]); trebQ = Float.parseFloat(p[8]); trebDb = Float.parseFloat(p[9]);
                centerFocus = Integer.parseInt(p[10]); phantom = Integer.parseInt(p[11]);
                outMode = Integer.parseInt(p[12]); truBass = Integer.parseInt(p[13]);
                frDelay = Float.parseFloat(p[14]); rrDelay = Float.parseFloat(p[15]);
                aleOn = Integer.parseInt(p[16]); aleLim = Float.parseFloat(p[17]);
                if (p.length >= 19) centerMode = Integer.parseInt(p[18]);
                focusGain = (p.length >= 20) ? Float.parseFloat(p[19]) : 0.5f;
                balance = (p.length >= 21) ? Integer.parseInt(p[20]) : 0;
                fade = (p.length >= 22) ? Integer.parseInt(p[21]) : 0;
                flDelay = (p.length >= 23) ? Float.parseFloat(p[22]) : 0f;
                rlDelay = (p.length >= 24) ? Float.parseFloat(p[23]) : 0f;
                centerDelay = (p.length >= 25) ? Float.parseFloat(p[24]) : 0f;
                subDelay = (p.length >= 26) ? Float.parseFloat(p[25]) : 0f;
                frontFocus = (p.length >= 27) ? Integer.parseInt(p[26]) : 1;
                rearFocus = (p.length >= 28) ? Integer.parseInt(p[27]) : 1;
                speedComp = (p.length >= 29) ? Integer.parseInt(p[28]) : 2;
                inputGain = (p.length >= 30) ? Float.parseFloat(p[29]) : 1.0f;
                aleRef = (p.length >= 31) ? Float.parseFloat(p[30]) : -3.0f;
                aleSmooth = (p.length >= 32) ? Float.parseFloat(p[31]) : 0.3f;
                truBassRear = (p.length >= 33) ? Integer.parseInt(p[32]) : 0;
                truBassSub = (p.length >= 34) ? Integer.parseInt(p[33]) : 0;
                autoLeveler = (p.length >= 35) ? Integer.parseInt(p[34]) : 1;
            } catch (Exception ignored) {}
        }
    }

    private void refreshUI(String override) {
        updatingUi = true;
        try {
            profileBadge.setText(label);
            boolean modified = label.endsWith(" • Modified");
            resetBtn.setVisibility(modified ? View.VISIBLE : View.GONE);

            tuneCols.setVisibility(showAdvanced ? View.GONE : View.VISIBLE);
            advCols.setVisibility(showAdvanced ? View.VISIBLE : View.GONE);
            styleSeg(tabTuneBtn, !showAdvanced);
            styleSeg(tabAdvBtn, showAdvanced);

            BootCheck.Mode boot = BootCheck.Mode.read(prefs);
            if (boot == BootCheck.Mode.OFF) {
                bootBtn.setText("Boot • Off");
                bootBtn.setTextColor(TEXT_MUTED);
                bootBtn.setBackground(box(BG_INSET, BORDER_CARD, 8));
            } else if (boot == BootCheck.Mode.MUSIC) {
                bootBtn.setText("Boot • MUSIC");
                bootBtn.setTextColor(TEXT_PRIMARY);
                bootBtn.setBackground(box(BG_INSET, BORDER_CARD, 8));
            } else {
                String savedBoot = prefs.getString(BootCheck.KEY_BOOT_PROFILE, "");
                boolean matchesBoot = !savedBoot.isEmpty() && encodeArgs().equals(savedBoot);
                if (matchesBoot) {
                    bootBtn.setText("Boot • Synced");
                    bootBtn.setTextColor(STATUS_OK);
                    bootBtn.setBackground(box(BG_INSET, BORDER_CARD, 8));
                } else {
                    bootBtn.setText("Boot • Needs save");
                    bootBtn.setTextColor(STATUS_WAIT);
                    bootBtn.setBackground(box(BG_INSET, ACCENT_BORDER, 8));
                }
            }

            String status = (override != null) ? override : prefs.getString(BootCheck.KEY_STATUS, "Ready");
            if (override != null && override.contains("Applying")) {
                statusPill.setText("◐ Applying…");
                statusPill.setTextColor(STATUS_WAIT);
            } else if (status.contains("ERR")) {
                statusPill.setText(status.contains("Boot") ? "✕ Boot error" : "✕ Error");
                statusPill.setTextColor(STATUS_ERR);
            } else if (status.contains("OK")) {
                statusPill.setText("✓ " + status.replace(": OK", ""));
                statusPill.setTextColor(STATUS_OK);
            } else {
                statusPill.setText("● " + status);
                statusPill.setTextColor(TEXT_MUTED);
            }

            eqCurve.setState(selectedBand, bassHz, bassQ, bassDb, midHz, midQ, midDb, trebHz, trebQ, trebDb);

            for (int i = 0; i < 3; i++) {
                boolean active = (i == selectedBand);
                bandTabs[i].setBackground(active ? box(ACCENT, ACCENT_BORDER, 6) : null);
                bandTabs[i].setTextColor(active ? TEXT_PRIMARY : TEXT_MUTED);

                float db = getBandDb(i);
                gainVals[i].setText(String.format(Locale.US, "%+.1f dB", db));
                gainSliders[i].setProgress(Math.round((db - MIN_DB[i]) / 0.5f));
            }

            float curHz = getBandHz(selectedBand);
            float curQ = getBandQ(selectedBand);
            freqLabel.setText(BAND_NAMES[selectedBand] + " Freq");
            freqVal.setText(String.format(Locale.US, "%.0f Hz", curHz));
            int fSteps = Math.round((MAX_HZ[selectedBand] - MIN_HZ[selectedBand]) / STEP_HZ[selectedBand]);
            freqSlider.setMax(fSteps);
            freqSlider.setProgress(Math.round((curHz - MIN_HZ[selectedBand]) / STEP_HZ[selectedBand]));

            qVal.setText(String.format(Locale.US, "%.1f", curQ));
            qSlider.setProgress(Math.round((curQ - 0.1f) / 0.1f));

            for (int i = 0; i < MODE_VALUES.length; i++) {
                styleSeg(modeBtns[i], mode == MODE_VALUES[i]);
            }

            boolean spatialOn = (centerFocus == 1 && phantom == 1 && outMode == 1);
            styleTile(spatialBtn, "Spatial", spatialOn ? "ON" : "OFF", spatialOn);
            styleTile(centerBtn, "Center", centerMode == 1 ? "ON" : "OFF", centerMode == 1);
            styleTile(truBassBtn, "TruBass", truBass == 1 ? "ON" : "OFF", truBass == 1);
            styleTile(autoLvlBtn, "AutoLvl", autoLeveler == 1 ? "ON" : "OFF", autoLeveler == 1);

            aleToggleBtn.setText(aleOn == 1 ? "ALE: ON" : "ALE: OFF");
            aleToggleBtn.setBackground(box(aleOn == 1 ? ACCENT : BG_CARD, aleOn == 1 ? ACCENT_BORDER : BORDER_CARD, 8));
            aleToggleBtn.setTextColor(aleOn == 1 ? TEXT_PRIMARY : TEXT_MUTED);
            aleVal.setText(aleOn == 1 ? String.format(Locale.US, "%.1f dB", aleLim) : "Bypassed");
            aleSlider.setEnabled(aleOn == 1);
            aleSlider.setAlpha(aleOn == 1 ? 1f : 0.4f);
            aleSlider.setProgress(Math.max(0, Math.min(12, Math.round((aleLim + 6.0f) / 0.5f))));

            focusGainVal.setText(String.format(Locale.US, "%.1f", focusGain));
            focusGainSlider.setEnabled(spatialOn);
            focusGainSlider.setAlpha(spatialOn ? 1f : 0.4f);
            focusGainSlider.setProgress(Math.max(0, Math.min(10, Math.round(focusGain / 0.1f))));

            frVal.setText(String.format(Locale.US, "%.1f ms", frDelay));
            frSlider.setProgress(Math.round(frDelay / 0.1f));
            rrVal.setText(String.format(Locale.US, "%.1f ms", rrDelay));
            rrSlider.setProgress(Math.round(rrDelay / 0.1f));
            balVal.setText(balance == 0 ? "C" : (balance < 0 ? "L" + (-balance) : "R" + balance));
            balSlider.setProgress(Math.max(0, Math.min(20, balance + 10)));
            fadeVal.setText(fade == 0 ? "C" : (fade > 0 ? "F" + fade : "R" + (-fade)));
            fadeSlider.setProgress(Math.max(0, Math.min(20, fade + 10)));

            for (int i = 0; i < PRESETS.length; i++) {
                Preset ep = effectivePreset(i);
                boolean active = !modified && label.equals(ep.name);
                presetBtns[i].setBackground(box(active ? ACCENT : BG_INSET, active ? ACCENT_BORDER : BORDER_CARD, 8));
                presetBtns[i].setTextColor(TEXT_PRIMARY);
                presetBtns[i].setText(ep.name);
            }

            slotAMeta.setText(slotSummary("A", BootCheck.KEY_CUSTOM_ARGS));
            slotBMeta.setText(slotSummary("B", SLOT_B));
            slotCMeta.setText(slotSummary("C", SLOT_C));
            slotTitleViews[0].setText(slotName("A", BootCheck.KEY_CUSTOM_ARGS));
            slotTitleViews[1].setText(slotName("B", SLOT_B));
            slotTitleViews[2].setText(slotName("C", SLOT_C));

            for (int i = 0; i < 6; i++) {
                float dVal = getChannelDelay(i);
                advDelayVals[i].setText(String.format(Locale.US, "%.1f ms", dVal));
                advDelaySliders[i].setProgress(Math.max(0, Math.min(50, Math.round(dVal / 0.1f))));
            }
            styleTile(frontFocusBtn, "Front [0]", frontFocus == 1 ? "ON" : "OFF", frontFocus == 1);
            styleTile(advCenterFocusBtn, "Centre [2]", spatialOn ? "ON" : "OFF", spatialOn);
            styleTile(rearFocusBtn, "Rear [1]", rearFocus == 1 ? "ON" : "OFF", rearFocus == 1);
            for (int i = 0; i < 4; i++) {
                styleSeg(speedBtns[i], speedComp == i);
            }
            styleTile(tbFrontAdvBtn, "Front [0]", truBass == 1 ? "ON" : "OFF", truBass == 1);
            styleTile(tbRearAdvBtn, "Rear [1]", truBassRear == 1 ? "ON" : "OFF", truBassRear == 1);
            styleTile(tbSubAdvBtn, "Sub [2]", truBassSub == 1 ? "ON" : "OFF", truBassSub == 1);

            inputGainVal.setText(String.format(Locale.US, "%.1f", inputGain));
            inputGainSlider.setProgress(Math.max(0, Math.min(7, Math.round((inputGain - 0.5f) / 0.1f))));
            aleRefVal.setText(String.format(Locale.US, "%.1f dB", aleRef));
            aleRefSlider.setProgress(Math.max(0, Math.min(12, Math.round(aleRef + 12.0f))));
            aleSmoothVal.setText(String.format(Locale.US, "%.1f", aleSmooth));
            aleSmoothSlider.setProgress(Math.max(0, Math.min(9, Math.round((aleSmooth - 0.1f) / 0.1f))));
        } finally {
            updatingUi = false;
        }
    }

    private String slotSummary(String slot, String key) {
        String raw = prefs.getString(key, null);
        if (raw == null) return "Empty";
        String[] p = raw.trim().split("\\s+");
        if (p.length >= 13) {
            try {
                float b = Float.parseFloat(p[3]), m = Float.parseFloat(p[6]), t = Float.parseFloat(p[9]);
                boolean sp = "1".equals(p[10]) && "1".equals(p[11]) && "1".equals(p[12]);
                return String.format(Locale.US, "%+.1f / %+.1f / %+.1f%s",
                        b, m, t, sp ? " • Sp" : "");
            } catch (Exception ignored) {}
        }
        return slot.equals(activeSlot) ? "Saved • Active" : "Saved";
    }

    private float getBandHz(int b) { return b == 0 ? bassHz : (b == 1 ? midHz : trebHz); }
    private float getBandQ(int b) { return b == 0 ? bassQ : (b == 1 ? midQ : trebQ); }
    private float getBandDb(int b) { return b == 0 ? bassDb : (b == 1 ? midDb : trebDb); }

    private void setBandHz(int b, float v) {
        float c = clamp(v, MIN_HZ[b], MAX_HZ[b]);
        if (b == 0) bassHz = c; else if (b == 1) midHz = c; else trebHz = c;
    }

    private void setBandQ(int b, float v) {
        float c = clamp(v, 0.1f, 2.0f);
        if (b == 0) bassQ = c; else if (b == 1) midQ = c; else trebQ = c;
    }

    private void setBandDb(int b, float v) {
        float c = clamp(v, MIN_DB[b], MAX_DB[b]);
        if (b == 0) bassDb = c; else if (b == 1) midDb = c; else trebDb = c;
    }

    private void nudgeActiveBandHz(int dir) {
        tweak(BAND_SCOPES[selectedBand], () ->
                setBandHz(selectedBand, getBandHz(selectedBand) + dir * STEP_HZ[selectedBand]));
    }

    private void nudgeActiveBandQ(float delta) {
        tweak(BAND_SCOPES[selectedBand], () ->
                setBandQ(selectedBand, getBandQ(selectedBand) + delta));
    }

    // --- UI Helpers ---

    private LinearLayout cardLayout() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackground(box(BG_CARD, BORDER_CARD, 12));
        l.setPadding(dp(12), dp(10), dp(12), dp(10));
        return l;
    }

    private LinearLayout row(int gravity) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(gravity);
        r.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        return r;
    }

    private LinearLayout.LayoutParams colLp(float weight, int left, int right) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.MATCH_PARENT, weight);
        lp.leftMargin = left;
        lp.rightMargin = right;
        return lp;
    }

    private LinearLayout.LayoutParams tileLp(int left) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        lp.leftMargin = left;
        return lp;
    }

    private TextView sectionLabel(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(TEXT_MUTED);
        tv.setTextSize(14);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        return tv;
    }

    private TextView smallMuted(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(TEXT_MUTED);
        tv.setTextSize(15);
        return tv;
    }

    private TextView smallValue(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(TEXT_PRIMARY);
        tv.setTextSize(15);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setFontFeatureSettings("tnum");
        return tv;
    }

    private TextView pill(String text, int bg, int fg, int border) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(fg);
        tv.setTextSize(14);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setBackground(box(bg, border, 8));
        tv.setPadding(dp(12), dp(7), dp(12), dp(7));
        return tv;
    }

    private TextView segBtn(String text, Runnable onClick) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(14);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setPadding(dp(14), dp(7), dp(14), dp(7));
        tv.setOnClickListener(v -> onClick.run());
        return tv;
    }

    private void styleSeg(TextView tv, boolean active) {
        tv.setBackground(active ? box(ACCENT, ACCENT_BORDER, 6) : null);
        tv.setTextColor(active ? TEXT_PRIMARY : TEXT_MUTED);
    }

    private TextView tileToggle(String label, Runnable onClick) {
        TextView tv = new TextView(this);
        tv.setGravity(Gravity.CENTER);
        tv.setTextSize(15);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setPadding(dp(8), dp(12), dp(8), dp(12));
        tv.setOnClickListener(v -> onClick.run());
        return tv;
    }

    private void styleTile(TextView tv, String name, String state, boolean on) {
        tv.setText(name + "\n" + state);
        tv.setBackground(box(on ? ACCENT : BG_INSET, on ? ACCENT_BORDER : BORDER_CARD, 8));
        tv.setTextColor(on ? TEXT_PRIMARY : TEXT_MUTED);
    }

    private LinearLayout withNudges(SeekBar sb, boolean compact, Runnable dec, Runnable inc) {
        LinearLayout r = row(Gravity.CENTER_VERTICAL);
        r.addView(nudgeBtn("−", compact, dec));
        sb.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        r.addView(sb);
        r.addView(nudgeBtn("+", compact, inc));
        return r;
    }

    private Button nudgeBtn(String text, Runnable action) {
        return nudgeBtn(text, false, action);
    }

    private Button nudgeBtn(String text, boolean compact, Runnable action) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextColor(TEXT_PRIMARY);
        b.setTextSize(compact ? 14 : 16);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setBackground(box(BG_INSET, BORDER_CARD, 8));
        b.setPadding(0, 0, 0, 0);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                dp(compact ? 28 : 40), dp(compact ? 28 : 36));
        b.setLayoutParams(lp);
        attachRepeater(b, action);
        return b;
    }

    private void attachRepeater(View view, Runnable action) {
        final Runnable repeatTask = new Runnable() {
            @Override
            public void run() {
                action.run();
                mainHandler.postDelayed(this, 120);
            }
        };
        view.setOnTouchListener((v, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    v.setPressed(true);
                    action.run();
                    mainHandler.removeCallbacks(repeatTask);
                    mainHandler.postDelayed(repeatTask, 350);
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    v.setPressed(false);
                    mainHandler.removeCallbacks(repeatTask);
                    return true;
            }
            return false;
        });
    }





    private void showToast(String msg) {
        if (toastPill == null) return;
        if (hideToastTask != null) mainHandler.removeCallbacks(hideToastTask);
        toastPill.setText(msg);
        toastPill.setAlpha(0f);
        toastPill.setVisibility(View.VISIBLE);
        toastPill.animate().alpha(1f).setDuration(140).start();
        hideToastTask = () -> toastPill.animate().alpha(0f).setDuration(220)
                .withEndAction(() -> toastPill.setVisibility(View.GONE)).start();
        mainHandler.postDelayed(hideToastTask, 1800);
    }

    private SeekBar styledSeekBar(int max) {
        SeekBar sb = new SeekBar(this);
        sb.setMax(max);
        sb.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        sb.setProgressTintList(ColorStateList.valueOf(ACCENT_BRIGHT));
        sb.setThumbTintList(ColorStateList.valueOf(TEXT_PRIMARY));
        sb.setPadding(dp(8), dp(6), dp(8), dp(6));
        return sb;
    }

    private interface IntConsumer { void accept(int value); }

    private SeekBar.OnSeekBarChangeListener simpleSeek(IntConsumer onProgress) {
        return new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!updatingUi && fromUser) onProgress.accept(progress);
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        };
    }

    private GradientDrawable box(int fill, int stroke, int radiusDp) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(fill);
        gd.setCornerRadius(dp(radiusDp));
        gd.setStroke(Math.max(1, dp(1)), stroke);
        return gd;
    }

    private void setMargins(View v, int l, int t, int r, int b) {
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) v.getLayoutParams();
        if (lp == null) lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(l, t, r, b);
        v.setLayoutParams(lp);
    }

    private int dp(int v) { return Math.round(v * d); }

    private static float clamp(float v, float min, float max) {
        return Math.max(min, Math.min(max, Math.round(v * 10f) / 10f));
    }
}
