package com.hark.yazak;

import android.animation.*;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.media.*;
import android.os.*;
import android.text.*;
import android.text.style.*;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import org.json.*;
import java.security.*;
import java.util.*;

public class MainActivity extends Activity implements Mqtt.Listener {
    static final String P = "yzk1/";
    static final String[] DEFAULT_ROOMS = {"Yazak Lobby:1", "Iran:1", "Friends:1", "Music:1", "Games:1", "Romance:1", "Yahoo! Chat Help:1"};
    // host, port, mode(tcp|tls|ws|wss), path, label
    static final String[][] SERVERS = {
            {"", "0", "auto", "", "Auto (find a route)"},
            {"yazak.yicide8111.workers.dev", "443", "wss", "/mqtt", "Yazak! main server"},
            {"broker.emqx.io", "8084", "wss", "/mqtt", "cs1.yazak  (secure web 8084)"},
            {"broker.emqx.io", "8083", "ws", "/mqtt", "cs2.yazak  (web 8083)"},
            {"broker.emqx.io", "1883", "tcp", "", "cs3.yazak  (direct 1883)"},
            {"broker.emqx.io", "8883", "tls", "", "cs4.yazak  (secure 8883)"},
            {"broker.hivemq.com", "8884", "wss", "/mqtt", "cs5.hive  (secure web 8884)"},
            {"broker.hivemq.com", "8000", "ws", "/mqtt", "cs6.hive  (web 8000)"},
            {"broker.hivemq.com", "1883", "tcp", "", "cs7.hive  (direct 1883)"},
            {"test.mosquitto.org", "8081", "wss", "/", "cs8.mosq  (secure web 8081)"},
            {"test.mosquitto.org", "8080", "ws", "/", "cs9.mosq  (web 8080)"},
            {"test.mosquitto.org", "1883", "tcp", "", "cs10.mosq (direct 1883)"}};
    int activeSrv = 1;

    void connectSrv(Mqtt m, int i, String cid, boolean clean, String wt, byte[] wm) throws Exception {
        String[] v = SERVERS[i]; String mode = v[2];
        m.connect(v[0], Integer.parseInt(v[1]), mode.equals("tls") || mode.equals("wss"), mode.startsWith("ws") ? v[3] : null, cid, clean, wt, wm, null, null);
    }
    static final int[] COLORS = {0xFF000000, 0xFF0000CC, 0xFFCC0000, 0xFF008800, 0xFF800080, 0xFFFF6600, 0xFF008080,
            0xFFCC0066, 0xFF663300, 0xFF0099FF, 0xFF999900, 0xFF666666};
    static final String[] STATUSES = {"Available", "Busy", "Be Right Back", "Away", "On the Phone", "Invisible"};

    static final int XPBG = 0xFFF4F3EE, BORDER = 0xFFA996C8, BLUE = 0xFF0A246A;

    Handler ui = new Handler(Looper.getMainLooper());
    SharedPreferences sp;
    Mqtt mq; volatile boolean online = false; boolean registering = false;
    volatile boolean wantOnline = false, reconnecting = false;
    void keepAlive(boolean on) {
        try {
            android.content.Intent it = new android.content.Intent(this, KeepAlive.class);
            if (!on) { stopService(it); return; }
            if (android.os.Build.VERSION.SDK_INT >= 26) startForegroundService(it); else startService(it);
        } catch (Exception e) { }
    }
    final Runnable reconnectNow = new Runnable() { public void run() {
        ui.removeCallbacks(this);
        if (!wantOnline || online || signing) return;
        final String n = uName.getText().toString().trim(), p = uPass.getText().toString();
        final int si = server.getSelectedItemPosition();
        reconnecting = true; signing = true; setStatusBar("Reconnecting ...");
        new Thread(new Runnable() { public void run() { loginWork(n, p, false, si); } }).start();
    } };
    final Runnable watchdog = new Runnable() { public void run() {
        if (!wantOnline) return;
        if (!online && !signing) reconnectNow.run();
        ui.postDelayed(this, 15000);
    } };
    @Override protected void onResume() { super.onResume(); if (wantOnline && !online && !signing) reconnectNow.run(); }
    String me = "", meKey = "", room = "", status = "Available", smsg = "";
    long loginAt = 0;
    JSONObject myProfile = new JSONObject();

    // state
    final Map<String, JSONObject> presence = new HashMap<>(); // key -> json + _rx
    final Map<String, JSONObject> rooms = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
    final Set<String> ignored = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
    final Set<String> buddies = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
    final Map<String, SpannableStringBuilder> pmLogs = new HashMap<>();
    final Set<String> unreadPm = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
    final Map<String, JSONObject> pendingAcct = new HashMap<>();
    boolean bold, italic, underline, scrollOn = true, pmOn = true, showArrive = true, sounds = true;
    int color = 0xFF0000CC, fsize = 15;

    // views
    FrameLayout root;
    View loginView, chatView, friendsView;
    TextView loginStatus, chatTitle, banner, userHdr, statusBar, scrollBtn, pmBtn, fontSizeTv;
    TextView bBtn, iBtn, uBtn, colorBtn;
    TextView chatLog; ScrollView chatScroll;
    EditText input;
    ListView userList; ArrayAdapter<String> userAd; final List<String> roomUsers = new ArrayList<>();
    // PM window
    View pmView; String pmWith = null; TextView pmLog, pmTyping, pmTitle; ScrollView pmScroll; EditText pmInput;
    Dialog buddyDlg; ArrayAdapter<String> buddyAd; final List<String> buddyRows = new ArrayList<>();
    ToneGenerator tone;
    long lastTypingSent = 0;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        sp = getSharedPreferences("yz", 0);
        ignored.addAll(sp.getStringSet("ign", new HashSet<String>()));
        bold = sp.getBoolean("b", false); italic = sp.getBoolean("i", false); underline = sp.getBoolean("u", false);
        color = sp.getInt("color", 0xFF0000CC); fsize = sp.getInt("fs", 15); sounds = sp.getBoolean("snd", true);
        showArrive = sp.getBoolean("arr", true);
        fetchEmoticons(); checkUpdate(false);
        try { tone = new ToneGenerator(AudioManager.STREAM_NOTIFICATION, 80); } catch (Exception e) { }
        getWindow().setStatusBarColor(0xFF5B5675);
        root = new FrameLayout(this);
        root.setBackground(grad(new int[]{0xFF7E7A97, 0xFF5B5675}, 0, 0, 0));
        setContentView(root);
        buildLogin();
        buildChat();
        buildPm();
        show(loginView);
    }

    // ---------- helpers ----------
    int dp(float v) { return (int) (v * getResources().getDisplayMetrics().density + 0.5f); }

    GradientDrawable grad(int[] c, int radius, int stroke, int strokeColor) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, c);
        g.setCornerRadius(dp(radius)); if (stroke > 0) g.setStroke(dp(stroke), strokeColor); return g;
    }

    TextView xpBtn(String t, View.OnClickListener l) {
        TextView v = new TextView(this);
        v.setText(t); v.setTextColor(0xFF000000); v.setTextSize(12.5f); v.setGravity(Gravity.CENTER);
        v.setPadding(dp(8), dp(3), dp(8), dp(3)); v.setSingleLine(true);
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_pressed}, grad(new int[]{0xFFE6DAF5, 0xFFCDB8EA}, 4, 1, 0xFF7A5AA6));
        s.addState(new int[]{}, grad(new int[]{0xFFFFFFFF, 0xFFF3EFF9, 0xFFE0D6EE}, 4, 1, 0xFF9C88BD));
        v.setBackground(s); v.setClickable(true); v.setOnClickListener(l);
        return v;
    }

    LinearLayout.LayoutParams lp(int w, int h, float wt) { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h, wt); return p; }
    LinearLayout.LayoutParams mar(LinearLayout.LayoutParams p, int l, int t, int r, int b) { p.setMargins(dp(l), dp(t), dp(r), dp(b)); return p; }
    static final int M = ViewGroup.LayoutParams.MATCH_PARENT, W = ViewGroup.LayoutParams.WRAP_CONTENT;

    LinearLayout row() { LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.HORIZONTAL); l.setGravity(Gravity.CENTER_VERTICAL); return l; }
    LinearLayout col() { LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); return l; }

    TextView label(String t, float size, int color) {
        TextView v = new TextView(this); v.setText(t); v.setTextSize(size); v.setTextColor(color); return v;
    }

    View titleBar(String t, final TextView[] out, View.OnClickListener close) {
        LinearLayout bar = row();
        bar.setBackground(grad(new int[]{0xFF8A4FB5, 0xFF6B2C91, 0xFF5B2380}, 0, 0, 0));
        bar.setPadding(dp(6), dp(5), dp(4), dp(5));
        ImageView icon = new ImageView(this); icon.setImageDrawable(emoDrawable(":)", dp(18), false));
        bar.addView(icon, mar(lp(dp(20), dp(20), 0), 0, 0, 6, 0));
        TextView tv = label(t, 14.5f, 0xFFFFFFFF); tv.setTypeface(Typeface.DEFAULT_BOLD); tv.setSingleLine(true);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        bar.addView(tv, lp(0, W, 1)); if (out != null) out[0] = tv;
        if (close != null) {
            TextView min = winBtn("_", 0); bar.addView(min, mar(lp(dp(24), dp(22), 0), 0, 0, 3, 0));
            min.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { moveTaskToBack(true); } });
            TextView x = winBtn("✕", 0); x.setOnClickListener(close);
            bar.addView(x, lp(dp(24), dp(22), 0));
        }
        return bar;
    }

    TextView winBtn(String t, int c) {
        TextView x = label(t, 12, 0xFF333333); x.setGravity(Gravity.CENTER); x.setTypeface(Typeface.DEFAULT_BOLD);
        x.setBackground(grad(new int[]{0xFFFFFFFF, 0xFFE4E2EC}, 2, 1, 0xFF8A86A0)); x.setClickable(true); return x;
    }

    int lighten(int c) { return Color.rgb(Math.min(255, Color.red(c) + 70), Math.min(255, Color.green(c) + 70), Math.min(255, Color.blue(c) + 70)); }

    GradientDrawable sunken() { GradientDrawable g = new GradientDrawable(); g.setColor(0xFFFFFFFF); g.setStroke(dp(1), BORDER); return g; }

    EditText field(String hint, boolean pass) {
        EditText e = new EditText(this); e.setHint(hint); e.setTextSize(14); e.setSingleLine(true);
        e.setTextColor(0xFF000000); e.setHintTextColor(0xFF999999);
        e.setBackground(sunken()); e.setPadding(dp(6), dp(5), dp(6), dp(5));
        if (pass) e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        else e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        return e;
    }

    CheckBox check(String t, boolean on) {
        CheckBox c = new CheckBox(this); c.setText(t); c.setTextSize(12.5f); c.setTextColor(0xFF000000); c.setChecked(on);
        return c;
    }

    boolean showing(View v) {
        if (v == null) return false; android.view.ViewParent q = v.getParent();
        for (int i = 0; i < 3 && q != null; i++) { if (q == root) return true; q = q.getParent(); }
        return false;
    }
    boolean splitMode = false;
    View winFrame(View v, int[] radii) {
        if (v.getParent() != null) ((ViewGroup) v.getParent()).removeView(v);
        FrameLayout frame = new FrameLayout(this);
        GradientDrawable g = new GradientDrawable(); g.setColor(0xFF8F8AA8); g.setCornerRadius(dp(8));
        frame.setBackground(g); frame.setPadding(dp(1), dp(1), dp(1), dp(1));
        frame.addView(v, new FrameLayout.LayoutParams(M, M));
        return frame;
    }
    void showSplit() {
        root.removeAllViews();
        LinearLayout two = new LinearLayout(this); two.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams a = new LinearLayout.LayoutParams(M, 0, 1); a.setMargins(0, 0, 0, dp(4));
        two.addView(winFrame(chatView, null), a);
        two.addView(winFrame(pmView, null), new LinearLayout.LayoutParams(M, 0, 1));
        FrameLayout.LayoutParams fp = new FrameLayout.LayoutParams(M, M); fp.setMargins(dp(6), dp(6), dp(6), dp(8));
        root.addView(two, fp);
        if (chatScroll != null) scrollEnd(chatScroll, chatLog);
        if (pmScroll != null) scrollEnd(pmScroll, pmLog);
    }
    void show(View v) {
        if (splitMode && (v == chatView || v == pmView) && pmWith != null && !room.isEmpty() && chatView != null && pmView != null) { showSplit(); return; }
        root.removeAllViews();
        if (v.getParent() != null) ((ViewGroup) v.getParent()).removeView(v);
        FrameLayout frame = new FrameLayout(this);
        GradientDrawable g = new GradientDrawable(); g.setColor(0xFF8F8AA8); g.setCornerRadii(new float[]{dp(8), dp(8), dp(8), dp(8), 0, 0, 0, 0});
        frame.setBackground(g); frame.setPadding(dp(1), dp(1), dp(1), dp(1));
        frame.addView(v, new FrameLayout.LayoutParams(M, M));
        FrameLayout.LayoutParams fp = new FrameLayout.LayoutParams(M, M); fp.setMargins(dp(8), dp(8), dp(8), dp(10));
        root.addView(frame, fp);
    }

    void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    static String sha(String s) {
        try {
            MessageDigest d = MessageDigest.getInstance("SHA-256"); byte[] h = d.digest(s.getBytes("UTF-8"));
            StringBuilder b = new StringBuilder(); for (byte x : h) b.append(String.format("%02x", x)); return b.toString();
        } catch (Exception e) { return ""; }
    }

    static String roomKey(String r) {
        try { byte[] b = r.toLowerCase(Locale.ROOT).getBytes("UTF-8"); StringBuilder s = new StringBuilder(); for (byte x : b) s.append(String.format("%02x", x)); return s.toString(); }
        catch (Exception e) { return "x"; }
    }

    // ---------- LOGIN (Yazak Status window) ----------
    EditText uName, uPass; CheckBox remember, invis, autoJoin; Spinner server;

    ImageView bigLogo, coinV; volatile boolean signing, cancelled; ValueAnimator coinAnim;
    LinearLayout formBox, signBox; TextView signId, signStep, signDots; int dotN = 0;

    // YM sign-in animation (as in the PC client): the smiley coin flips up off the logo,
    // then hovers over its shadow, rocking and bobbing until the sign-in ends
    View coinShadow, sparkV; Bitmap coinBmp; android.animation.AnimatorSet coinSet;
    void stopCoin() {
        if (coinSet != null) { coinSet.removeAllListeners(); coinSet.cancel(); coinSet = null; }
        if (coinAnim != null) { coinAnim.cancel(); coinAnim = null; }
        if (coinV == null) return;
        coinV.animate().cancel(); coinV.setRotation(0); coinV.setRotationX(0); coinV.setRotationY(0); coinV.setTranslationY(0); coinV.setScaleX(1); coinV.setScaleY(1);
        coinV.clearColorFilter(); if (coinBmp != null) coinV.setImageBitmap(coinBmp);
        if (sparkV != null) sparkV.setVisibility(View.INVISIBLE);
        if (coinShadow != null) { coinShadow.animate().cancel(); coinShadow.setAlpha(0f); coinShadow.setScaleX(1); coinShadow.setScaleY(1); }
    }
    void spinCoin(final int times) {
        if (coinV == null) return;
        stopCoin();
        coinV.setCameraDistance(getResources().getDisplayMetrics().density * 8000f);
        coinV.setPivotX(coinV.getWidth() / 2f); coinV.setPivotY(coinV.getHeight() / 2f);
        if (times > 0) { // a single flip on screen open / after sign-in
            coinAnim = ValueAnimator.ofFloat(0f, 360f); coinAnim.setDuration(900); coinAnim.setRepeatCount(times - 1);
            coinAnim.setInterpolator(new android.view.animation.AccelerateDecelerateInterpolator());
            coinAnim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() { public void onAnimationUpdate(ValueAnimator a) { float c = (float) Math.cos(Math.toRadians((Float) a.getAnimatedValue())); coinV.setScaleX(Math.abs(c) < 0.06f ? 0.06f : Math.abs(c)); } });
            coinAnim.start(); return;
        }
        // while connecting the silver coin sits still and a sparkle circles the "!" (as in YM)
        if (sparkV == null) return;
        sparkV.setAlpha(0f); sparkV.setVisibility(View.VISIBLE);
        final float cx = sparkV.getLeft(), cy = sparkV.getTop(), r = coinV.getWidth() * 0.28f;
        coinAnim = ValueAnimator.ofFloat(0f, 1f); coinAnim.setDuration(1400); coinAnim.setRepeatCount(ValueAnimator.INFINITE);
        coinAnim.setInterpolator(new android.view.animation.LinearInterpolator());
        coinAnim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() { public void onAnimationUpdate(ValueAnimator a) {
            float t = (Float) a.getAnimatedValue(); double ang = t * Math.PI * 2;
            sparkV.setTranslationX((float) (Math.cos(ang) * r * 0.55f)); sparkV.setTranslationY((float) (Math.sin(ang) * r));
            sparkV.setAlpha((float) (0.35 + 0.65 * Math.abs(Math.sin(ang * 1.5)))); sparkV.setRotation(t * 180f);
            float sc = 0.7f + 0.5f * (float) Math.abs(Math.sin(ang)); sparkV.setScaleX(sc); sparkV.setScaleY(sc);
        } });
        coinAnim.start();
    }

    // sign-in succeeded: the coin turns gold, hops and flips over its shadow, lands as the laughing smiley and blinks
    void celebrate(final Runnable then) {
        if (coinV == null || coinV.getWidth() == 0) { then.run(); return; }
        stopCoin();
        final ImageView c = coinV; final float h = c.getHeight();
        final ValueAnimator gold = ValueAnimator.ofFloat(0f, 1f); gold.setDuration(450);
        gold.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() { public void onAnimationUpdate(ValueAnimator a) {
            float t = (Float) a.getAnimatedValue();
            int mul = (Integer) new android.animation.ArgbEvaluator().evaluate(t, 0xFFFFFFFF, 0xFFFFC21A);
            int add = (Integer) new android.animation.ArgbEvaluator().evaluate(t, 0xFF000000, 0xFF3A2000);
            c.setColorFilter(new android.graphics.LightingColorFilter(mul & 0xFFFFFF, add & 0xFFFFFF));
        } });
        android.animation.ObjectAnimator squash = android.animation.ObjectAnimator.ofPropertyValuesHolder(c,
                android.animation.PropertyValuesHolder.ofFloat("scaleY", 1f, 0.55f), android.animation.PropertyValuesHolder.ofFloat("scaleX", 1f, 1.15f),
                android.animation.PropertyValuesHolder.ofFloat("translationY", 0f, h * 0.2f));
        squash.setDuration(160);
        ValueAnimator hop = ValueAnimator.ofFloat(0f, 1f); hop.setDuration(620);
        hop.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() { public void onAnimationUpdate(ValueAnimator a) {
            float t = (Float) a.getAnimatedValue();
            c.setTranslationY((float) (-Math.sin(t * Math.PI) * h * 0.45f));
            float k = (float) Math.abs(Math.cos(t * Math.PI * 2)); c.setScaleX(Math.max(0.06f, k)); c.setScaleY(1f);
            if (coinShadow != null) { coinShadow.setAlpha(0.4f + 0.6f * (float) Math.sin(t * Math.PI)); float ss = 1f - 0.35f * (float) Math.sin(t * Math.PI); coinShadow.setScaleX(ss); coinShadow.setScaleY(ss); }
        } });
        hop.addListener(new android.animation.AnimatorListenerAdapter() { public void onAnimationEnd(android.animation.Animator a) {
            c.clearColorFilter(); c.setImageBitmap(smiley(c.getWidth(), false));
            if (coinShadow != null) coinShadow.setAlpha(0f);
        } });
        android.animation.ObjectAnimator land = android.animation.ObjectAnimator.ofPropertyValuesHolder(c,
                android.animation.PropertyValuesHolder.ofFloat("scaleY", 0.85f, 1.08f, 1f), android.animation.PropertyValuesHolder.ofFloat("scaleX", 1.1f, 0.96f, 1f),
                android.animation.PropertyValuesHolder.ofFloat("translationY", 0f));
        land.setDuration(280);
        coinSet = new android.animation.AnimatorSet(); coinSet.playSequentially(gold, squash, hop, land);
        coinSet.addListener(new android.animation.AnimatorListenerAdapter() { public void onAnimationEnd(android.animation.Animator a) {
            ui.postDelayed(new Runnable() { public void run() { c.setImageBitmap(smiley(c.getWidth(), true)); } }, 350);
            ui.postDelayed(new Runnable() { public void run() { c.setImageBitmap(smiley(c.getWidth(), false)); } }, 480);
            ui.postDelayed(then, 900);
        } });
        coinSet.start();
    }

    Bitmap smiley(int sz, boolean blink) {
        Bitmap b = Bitmap.createBitmap(sz, sz, Bitmap.Config.ARGB_8888); Canvas cv = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); float r = sz * 0.46f, cx = sz / 2f, cy = sz / 2f;
        p.setColor(0x40000000); cv.drawOval(new RectF(cx - r * 0.8f, cy + r * 0.86f, cx + r * 0.8f, cy + r * 1.06f), p);
        p.setShader(new RadialGradient(cx - r * 0.3f, cy - r * 0.4f, r * 1.5f, new int[]{0xFFFFF6A0, 0xFFFFD21C, 0xFFE89A00}, new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        cv.drawCircle(cx, cy, r, p); p.setShader(null);
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(sz * 0.018f); p.setColor(0xFFB06A00); cv.drawCircle(cx, cy, r, p); p.setStyle(Paint.Style.FILL);
        p.setColor(0xFF1A2440);
        if (blink) { p.setStrokeWidth(sz * 0.035f); p.setStrokeCap(Paint.Cap.ROUND); cv.drawLine(cx - r * 0.42f, cy - r * 0.3f, cx - r * 0.16f, cy - r * 0.3f, p); cv.drawLine(cx + r * 0.16f, cy - r * 0.3f, cx + r * 0.42f, cy - r * 0.3f, p); }
        else { cv.drawOval(new RectF(cx - r * 0.36f, cy - r * 0.5f, cx - r * 0.2f, cy - r * 0.12f), p); cv.drawOval(new RectF(cx + r * 0.2f, cy - r * 0.5f, cx + r * 0.36f, cy - r * 0.12f), p); }
        RectF m = new RectF(cx - r * 0.62f, cy - r * 0.08f, cx + r * 0.62f, cy + r * 0.74f);
        Path mouth = new Path(); mouth.moveTo(m.left, cy + r * 0.02f); mouth.quadTo(cx, cy + r * 0.14f, m.right, cy + r * 0.02f); mouth.quadTo(cx, cy + r * 1.05f, m.left, cy + r * 0.02f); mouth.close();
        p.setColor(0xFF7A0E00); cv.drawPath(mouth, p);
        cv.save(); cv.clipPath(mouth);
        p.setShader(new LinearGradient(0, cy, 0, cy + r * 0.7f, 0xFFFF3B1E, 0xFFC40E00, Shader.TileMode.CLAMP)); cv.drawRect(m.left, cy, m.right, cy + r, p); p.setShader(null);
        p.setColor(0xFFFFFFFF); cv.drawRect(m.left, cy - r * 0.1f, m.right, cy + r * 0.2f, p);
        cv.restore();
        return b;
    }


    TextView menuText(String t, View.OnClickListener l) {
        TextView v = label(t, 13, 0xFF000000); v.setPadding(dp(8), dp(4), dp(8), dp(4)); v.setClickable(true); v.setOnClickListener(l);
        StateListDrawable s = new StateListDrawable(); s.addState(new int[]{android.R.attr.state_pressed}, grad(new int[]{0xFFD9C7F0, 0xFFD9C7F0}, 3, 1, 0xFF8E6CC0));
        s.addState(new int[]{}, new ColorDrawable(0x00000000)); v.setBackground(s); return v;
    }

    Bitmap yLogo(int w) {
        int h = Math.round(w * 0.92f);
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        int PUR = 0xFF7D0FA0;
        // flat purple speech bubble (YM9)
        RectF ov = new RectF(0, h * 0.08f, w * 0.80f, h * 0.66f);
        p.setColor(PUR); c.drawOval(ov, p);
        Path tail = new Path(); tail.moveTo(w * 0.12f, h * 0.55f); tail.lineTo(w * 0.04f, h * 0.73f); tail.lineTo(w * 0.30f, h * 0.63f); tail.close(); c.drawPath(tail, p);
        // Y
        p.setColor(0xFFFFFFFF); p.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD)); p.setTextSize(h * 0.42f); p.setTextAlign(Paint.Align.CENTER);
        Paint.FontMetrics fm = p.getFontMetrics();
        c.drawText("Y", w * 0.36f, ov.centerY() - (fm.ascent + fm.descent) / 2f, p);
        // exclamation stroke, slanted, its dot hidden behind the coin
        p.setColor(PUR);
        Path ex = new Path(); ex.moveTo(w * 0.855f, 0); ex.lineTo(w * 0.995f, 0); ex.lineTo(w * 0.915f, h * 0.56f); ex.lineTo(w * 0.855f, h * 0.56f); ex.close(); c.drawPath(ex, p);
        return b;
    }

    Bitmap yCoin(int w) {
        int sz = Math.round(w * 0.245f * 2.7f);
        Bitmap b = Bitmap.createBitmap(sz, sz, Bitmap.Config.ARGB_8888); Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        float r = w * 0.245f, cx = sz / 2f - r * 0.08f, cy = sz / 2f - r * 0.15f;
        // silver coin: shadow, thick edge, face
        p.setShader(new RadialGradient(cx + r * 0.12f, cy + r * 0.25f, r * 1.25f, new int[]{0x55000000, 0x00000000}, null, Shader.TileMode.CLAMP));
        c.drawCircle(cx + r * 0.12f, cy + r * 0.25f, r * 1.25f, p); p.setShader(null);
        p.setShader(new LinearGradient(cx - r, cy - r, cx + r, cy + r, 0xFFB9B9BC, 0xFF6F6F75, Shader.TileMode.CLAMP));
        c.drawCircle(cx + r * 0.06f, cy + r * 0.10f, r, p);
        p.setShader(new RadialGradient(cx - r * 0.35f, cy - r * 0.40f, r * 1.5f, new int[]{0xFFF4F4F4, 0xFFD2D2D4, 0xFFA9A9AE}, new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, r * 0.97f, p); p.setShader(null);
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(r * 0.05f); p.setColor(0xFFE9E9EB); c.drawCircle(cx, cy, r * 0.88f, p);
        // engraved smiley, turned on its side (top of the face to the right)
        c.save(); c.rotate(90, cx, cy);
        p.setStrokeCap(Paint.Cap.ROUND);
        for (int pass = 0; pass < 2; pass++) {
            float o = pass == 0 ? r * 0.05f : 0f; p.setColor(pass == 0 ? 0xFFFBFBFB : 0xFF8A8A90);
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(r * 0.10f);
            c.drawArc(new RectF(cx - r * 0.55f + o, cy - r * 0.50f + o, cx + r * 0.55f + o, cy + r * 0.55f + o), 25, 130, false, p);
            p.setStrokeWidth(r * 0.12f);
            c.drawLine(cx - r * 0.27f + o, cy - r * 0.40f + o, cx - r * 0.27f + o, cy - r * 0.12f + o, p);
            c.drawLine(cx + r * 0.27f + o, cy - r * 0.40f + o, cx + r * 0.27f + o, cy - r * 0.12f + o, p);
        }
        c.restore(); p.setStyle(Paint.Style.FILL);
        return b;
    }

    void buildLogin() {
        LinearLayout win = col(); win.setBackgroundColor(XPBG);
        TextView[] t = new TextView[1];
        win.addView(titleBar("Yazak! Messenger", t, new View.OnClickListener() { public void onClick(View v) { finish(); } }));
        LinearLayout menu = row(); menu.setPadding(dp(4), dp(3), dp(4), dp(3)); menu.setBackgroundColor(0xFFF4F3EE);
        menu.addView(menuText("Messenger", new View.OnClickListener() { public void onClick(View v) { prefsDlg(); } }));
        menu.addView(menuText("Help", new View.OnClickListener() { public void onClick(View v) { about(); } }));
        win.addView(menu);

        View sep = new View(this); sep.setBackgroundColor(0xFFD6D3C8); win.addView(sep, lp(M, 1, 0));
        ScrollView sv = new ScrollView(this);
        LinearLayout body = col(); body.setPadding(dp(14), dp(6), dp(14), dp(10)); body.setGravity(Gravity.CENTER_HORIZONTAL);
        body.setBackgroundColor(0xFFF4F3EE);
        sv.addView(body); win.addView(sv, lp(M, 0, 1));

        BitmapFactory.Options bo = new BitmapFactory.Options(); bo.inScaled = false;
        Bitmap lb = BitmapFactory.decodeResource(getResources(), R.drawable.ylogo, bo);
        Bitmap cb = BitmapFactory.decodeResource(getResources(), R.drawable.ycoin, bo);
        int LW = dp(175), LH = Math.round(LW * lb.getHeight() / (float) lb.getWidth());
        FrameLayout logoF = new FrameLayout(this);
        ImageView big = new ImageView(this); big.setImageBitmap(lb); big.setScaleType(ImageView.ScaleType.FIT_XY); bigLogo = big;
        logoF.addView(big, new FrameLayout.LayoutParams(LW, LH));
        ImageView coin = new ImageView(this); coin.setImageBitmap(cb); coin.setScaleType(ImageView.ScaleType.FIT_XY); coinV = coin;
        int coinSz = Math.round(LW * 82f / 180f);
        FrameLayout.LayoutParams cl = new FrameLayout.LayoutParams(coinSz, coinSz);
        cl.leftMargin = Math.round(LW * 85f / 180f); cl.topMargin = Math.round(LH * 64f / 164f);
        View shadow = new View(this); GradientDrawable shd = new GradientDrawable(); shd.setShape(GradientDrawable.OVAL);
        shd.setGradientType(GradientDrawable.RADIAL_GRADIENT); shd.setColors(new int[]{0x66000000, 0x00000000}); shd.setGradientRadius(coinSz * 0.36f);
        shadow.setBackground(shd); shadow.setAlpha(0f); coinShadow = shadow;
        FrameLayout.LayoutParams shl = new FrameLayout.LayoutParams(Math.round(coinSz * 0.75f), dp(9));
        shl.leftMargin = cl.leftMargin + Math.round(coinSz * 0.12f); shl.topMargin = cl.topMargin + coinSz - dp(2);
        logoF.addView(shadow, shl);
        logoF.addView(coin, cl); coinBmp = cb;
        View spark = new View(this); GradientDrawable spd = new GradientDrawable(); spd.setShape(GradientDrawable.OVAL);
        spd.setGradientType(GradientDrawable.RADIAL_GRADIENT); spd.setColors(new int[]{0xFFFFFFFF, 0xCCF2A6E6, 0x00E070D0}); spd.setGradientRadius(dp(9));
        spark.setBackground(spd); spark.setVisibility(View.INVISIBLE); sparkV = spark;
        FrameLayout.LayoutParams spl = new FrameLayout.LayoutParams(dp(18), dp(18));
        spl.leftMargin = Math.round(LW * 150f / 180f) - dp(9); spl.topMargin = Math.round(LH * 40f / 164f) - dp(9);
        logoF.addView(spark, spl);
        int LHx = Math.max(LH, shl.topMargin + dp(10));
        body.addView(logoF, mar(lp(LW, LHx, 0), 0, 22, 0, 22));
        coin.post(new Runnable() { public void run() { spinCoin(1); } });

        LinearLayout box = col(); box.setPadding(dp(4), dp(4), dp(4), dp(4));
        body.addView(box, lp(dp(250), W, 0)); formBox = box;

        // YM9 "Signing in..." state: the form is replaced by the ID, a status line and a Cancel button
        LinearLayout sbx = col(); sbx.setGravity(Gravity.CENTER_HORIZONTAL); sbx.setPadding(dp(4), dp(10), dp(4), dp(4)); sbx.setVisibility(View.GONE);
        signId = label("", 1, 0xFF000000); signId.setVisibility(View.GONE); sbx.addView(signId);
        signDots = label("Connecting to Yazak!", 13.5f, 0xFF1C4FA8); signDots.setGravity(Gravity.CENTER);
        sbx.addView(signDots, mar(lp(M, W, 0), 0, 0, 0, 8));
        signStep = label("", 11.5f, 0xFF777777); signStep.setGravity(Gravity.CENTER);
        sbx.addView(signStep, mar(lp(M, W, 0), 0, 0, 0, 22));
        TextView cancel = label("Cancel", 14, 0xFF000000); cancel.setGravity(Gravity.CENTER);
        StateListDrawable cb2 = new StateListDrawable();
        cb2.addState(new int[]{android.R.attr.state_pressed}, grad(new int[]{0xFFE3E2DA, 0xFFCDCAC3}, 3, 1, 0xFF003C74));
        cb2.addState(new int[]{}, grad(new int[]{0xFFFFFFFF, 0xFFF0F0EA, 0xFFD6D0C5}, 3, 1, 0xFF003C74));
        cancel.setBackground(cb2); cancel.setPadding(0, dp(6), 0, dp(6)); cancel.setClickable(true);
        cancel.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { cancelSignIn(); } });
        sbx.addView(cancel, lp(dp(110), W, 0));

        body.addView(sbx, lp(dp(250), W, 0)); signBox = sbx;

        uName = field("", false); uPass = field("", true);
        uName.setText(sp.getString("user", ""));
        if (sp.getBoolean("rem", true)) uPass.setText(sp.getString("pass", ""));
        GradientDrawable fb = new GradientDrawable(); fb.setColor(0xFFFFFFFF); fb.setStroke(dp(1), 0xFF7F9DB9);
        uName.setBackground(fb); GradientDrawable fb2 = new GradientDrawable(); fb2.setColor(0xFFFFFFFF); fb2.setStroke(dp(1), 0xFF7F9DB9); uPass.setBackground(fb2);
        TextView l1 = label("Yazak! ID:", 13, 0xFF000000); box.addView(l1, mar(lp(M, W, 0), 3, 0, 0, 2));
        box.addView(uName, lp(M, W, 0));
        TextView l2 = label("Password:", 13, 0xFF000000); box.addView(l2, mar(lp(M, W, 0), 3, 10, 0, 2));
        box.addView(uPass, lp(M, W, 0));

        TextView newId = label("Get a new Yazak! ID...", 13.5f, 0xFF1C6BC8); newId.setGravity(Gravity.CENTER);
        newId.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { newIdDlg(); } });
        box.addView(newId, mar(lp(M, W, 0), 0, 20, 0, 14));

        remember = check("Remember my ID & password", sp.getBoolean("rem", true)); box.addView(remember);
        autoJoin = check("Sign in automatically", sp.getBoolean("aj", true)); box.addView(autoJoin);
        invis = check("Sign in as invisible to everyone", sp.getBoolean("inv", false)); box.addView(invis);

        TextView logIn = label("Sign In", 14, 0xFF000000); logIn.setGravity(Gravity.CENTER);
        StateListDrawable sb = new StateListDrawable();
        sb.addState(new int[]{android.R.attr.state_pressed}, grad(new int[]{0xFFE3E2DA, 0xFFCDCAC3}, 3, 1, 0xFF003C74));
        sb.addState(new int[]{}, grad(new int[]{0xFFFFFFFF, 0xFFF0F0EA, 0xFFD6D0C5}, 3, 1, 0xFF003C74));
        logIn.setBackground(sb); logIn.setPadding(0, dp(6), 0, dp(6)); logIn.setClickable(true);
        logIn.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { doLogin(false); } });
        LinearLayout lr = row(); lr.setGravity(Gravity.CENTER_HORIZONTAL);
        lr.addView(logIn, lp(dp(110), W, 0));
        box.addView(lr, mar(lp(M, W, 0), 0, 22, 0, 16));

        TextView fg = label("Forgot password?", 12.5f, 0xFF1C6BC8); fg.setGravity(Gravity.CENTER);
        fg.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { forgotDlg(); } });
        box.addView(fg, mar(lp(M, W, 0), 0, 0, 0, 6));
        TextView lo = label("Sign Out", 12.5f, 0xFF1C6BC8); lo.setGravity(Gravity.CENTER);
        lo.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { logout(); } });
        box.addView(lo, mar(lp(M, W, 0), 0, 0, 0, 14));
        TextView dev = label("Yazak! Messenger V" + ver() + " · by vahid (076one)", 11, 0xFF888888); dev.setGravity(Gravity.CENTER);
        dev.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { about(); } });
        box.addView(dev, mar(lp(M, W, 0), 0, 0, 0, 8));

        TextView cs = label("Connection:", 11.5f, 0xFF666666); box.addView(cs, mar(lp(M, W, 0), 0, 6, 0, 2));
        server = new Spinner(this);
        String[] names = new String[SERVERS.length]; for (int i = 0; i < SERVERS.length; i++) names[i] = SERVERS[i][4];
        ArrayAdapter<String> sa = new ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, names) {
            public View getView(int p, View c, ViewGroup g) { TextView v = (TextView) super.getView(p, c, g); v.setTextColor(0xFF000000); v.setTextSize(12.5f); return v; }
        };
        sa.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        server.setAdapter(sa); server.setSelection(Math.min(sp.getInt("srv", 0), SERVERS.length - 1));
        server.setBackground(sunken()); box.addView(server, lp(M, dp(34), 0));

        loginStatus = label("", 11.5f, 0xFF555555);
        loginStatus.setPadding(dp(2), dp(8), dp(2), dp(4));
        box.addView(loginStatus, lp(M, W, 0));
        logL("Yazak! Messenger for Android V1.3");
        loginView = win;
    }

    View formRow(String l, View f) {
        LinearLayout r = row(); r.setPadding(0, dp(3), 0, dp(3));
        TextView t = label(l, 13, 0xFF000000); r.addView(t, lp(dp(78), W, 0)); r.addView(f, lp(0, W, 1)); return r;
    }

    final Runnable dotsTick = new Runnable() { public void run() {
        if (signDots == null || signBox == null || signBox.getVisibility() != View.VISIBLE) return;
        signDots.setText("Connecting to Yazak! as " + signId.getText()); ui.postDelayed(this, 450);
    } };
    void showSigning(final boolean on, final String id) {
        ui.post(new Runnable() { public void run() {
            if (formBox == null || signBox == null) return;
            ui.removeCallbacks(dotsTick);
            formBox.setVisibility(on ? View.GONE : View.VISIBLE);
            signBox.setVisibility(on ? View.VISIBLE : View.GONE);
            if (!on && coinSet == null) stopCoin();
            if (on) { signId.setText(id); signStep.setText(""); dotN = 0; signDots.setText("Connecting to Yazak! as " + id); ui.post(dotsTick); }
        } });
    }
    void cancelSignIn() {
        cancelled = true; signing = false; wantOnline = false; reconnecting = false;
        ui.removeCallbacks(reconnectNow); ui.removeCallbacks(watchdog);
        final Mqtt m = mq; mq = null; online = false;
        if (m != null) new Thread(new Runnable() { public void run() { try { m.disconnect(); } catch (Exception e) { } } }).start();
        showSigning(false, ""); logL("Sign in cancelled.");
    }

    void logL(final String s) {
        ui.post(new Runnable() { public void run() {
            if (loginStatus == null) return;
            String cur = loginStatus.getText().toString();
            String[] lines = (cur.isEmpty() ? s : cur + "\n" + s).split("\n");
            StringBuilder b = new StringBuilder(); for (int i = Math.max(0, lines.length - 8); i < lines.length; i++) { if (b.length() > 0) b.append("\n"); b.append(lines[i]); }
            loginStatus.setText(b.toString());
            if (signStep != null && signBox != null && signBox.getVisibility() == View.VISIBLE) signStep.setText(s.trim());
        } });
    }

    // ---------- accounts: replicated on every broker, newest wins ----------
    void putAcct(String key, JSONObject j) {
        if (j == null) return;
        synchronized (pendingAcct) {
            JSONObject old = pendingAcct.get(key);
            if (old == null || !old.has("h") || j.optLong("t") >= old.optLong("t")) pendingAcct.put(key, j);
        }
    }

    // connect (in parallel) to the other broker families, subscribe to the account topic
    List<Mqtt> sideConnect(final String key, final String mainHost) {
        final List<Mqtt> out = new ArrayList<>();
        Map<String, List<Integer>> fam = new LinkedHashMap<>();
        for (int i = 1; i < SERVERS.length; i++) { if (SERVERS[i][0].equals(mainHost)) continue; List<Integer> l = fam.get(SERVERS[i][0]); if (l == null) { l = new ArrayList<>(); fam.put(SERVERS[i][0], l); } l.add(i); }
        // try the same kind of route that worked for us first
        final String okMode = SERVERS[activeSrv][2];
        List<Thread> ts = new ArrayList<>();
        for (final List<Integer> routes : fam.values()) {
            Collections.sort(routes, new Comparator<Integer>() { public int compare(Integer a, Integer b) { return (SERVERS[a][2].equals(okMode) ? 0 : 1) - (SERVERS[b][2].equals(okMode) ? 0 : 1); } });
            Thread t = new Thread(new Runnable() { public void run() {
                for (int i : routes) {
                    Mqtt m = new Mqtt(new Mqtt.Listener() {
                        public void onMessage(String topic, byte[] payload, boolean retained) {
                            try { if (topic.startsWith(P + "a/")) putAcct(topic.substring(P.length() + 2), new JSONObject(new String(payload, "UTF-8"))); } catch (Exception e) { }
                        }
                        public void onLost(String why) { }
                    });
                    m.connectTimeout = 5000;
                    try { connectSrv(m, i, "yzk1_" + key + "_s" + i + "_" + (System.nanoTime() % 10000), true, null, null); m.subscribe(P + "a/" + key, 1); synchronized (out) { out.add(m); } return; }
                    catch (Exception e) { }
                }
            } });
            t.start(); ts.add(t);
        }
        for (Thread t : ts) try { t.join(12000); } catch (Exception e) { }
        return out;
    }

    void closeSides(final List<Mqtt> sides) {
        for (final Mqtt m : sides) try { m.disconnect(); } catch (Exception e) { }
    }

    JSONObject waitAcct(String key, int ms) throws Exception {
        JSONObject a = null;
        for (int i = 0; i < ms / 100; i++) { Thread.sleep(100); synchronized (pendingAcct) { a = pendingAcct.get(key); } if (a != null && a.has("h") && i > 15) break; }
        synchronized (pendingAcct) { return pendingAcct.get(key); }
    }

    void publishAcct(Mqtt main, List<Mqtt> sides, String key, JSONObject a) throws Exception {
        byte[] b = a.toString().getBytes("UTF-8");
        if (main != null) main.publish(P + "a/" + key, b, 1, true);
        sp.edit().putString("acc_" + key, a.toString()).apply();
        for (Mqtt m : sides) try { m.publish(P + "a/" + key, b, 1, true); } catch (Exception e) { }
        putAcct(key, a);
    }

    static final String[] QUESTIONS = {"What is the name of your first pet?", "Where did you meet your spouse?", "What was your first school?", "Who was your favorite teacher?", "What is your favorite food?", "What city were you born in?"};
    String regQ = "", regA = "";

    void newIdDlg() {
        final String n = uName.getText().toString().trim();
        LinearLayout f = col();
        f.addView(label("Pick a Yazak! ID and a password, then a security question. You'll need the answer to recover your account.", 12, 0xFF444444), mar(lp(M, W, 0), 0, 0, 0, 6));
        final EditText id = field("Yazak! ID", false); id.setText(n); f.addView(id, mar(lp(M, W, 0), 0, 0, 0, 4));
        final EditText p1 = field("Password (min 4)", true); p1.setHint("Password (min 4)"); f.addView(p1, mar(lp(M, W, 0), 0, 0, 0, 4));
        final EditText p2 = field("Re-type password", true); p2.setHint("Re-type password"); f.addView(p2, mar(lp(M, W, 0), 0, 0, 0, 8));
        f.addView(label("Security question:", 12, 0xFF4B0F80));
        final Spinner q = new Spinner(this);
        ArrayAdapter<String> qa = new ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, QUESTIONS) {
            public View getView(int p, View c, ViewGroup g) { TextView v = (TextView) super.getView(p, c, g); v.setTextColor(0xFF000000); v.setTextSize(12.5f); return v; } };
        qa.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item); q.setAdapter(qa); q.setBackground(sunken());
        f.addView(q, lp(M, dp(36), 0));
        final EditText ans = field("Your answer", false); f.addView(ans, mar(lp(M, W, 0), 0, 4, 0, 0));
        xpAsk("Get a new Yazak! ID", f, "Create", new Runnable() { public void run() {
            String nid = id.getText().toString().trim();
            if (!nid.matches("[A-Za-z0-9_.\\-]{3,20}")) { toast("ID: 3-20 letters/numbers/_ . -"); return; }
            String bad = idRuleError(nid); if (bad != null) { toast(bad); return; }
            if (p1.getText().length() < 4) { toast("Password too short"); return; }
            if (!p1.getText().toString().equals(p2.getText().toString())) { toast("Passwords don't match"); return; }
            if (ans.getText().toString().trim().length() < 2) { toast("Answer the security question"); return; }
            regQ = QUESTIONS[q.getSelectedItemPosition()]; regA = normAns(ans.getText().toString());
            uName.setText(nid); uPass.setText(p1.getText().toString());
            doLogin(true);
        } });
    }

    static String normAns(String a) { return a.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " "); }

    void forgotDlg() {
        LinearLayout f = col();
        f.addView(label("Enter your Yazak! ID. We'll ask your security question.", 12, 0xFF444444), mar(lp(M, W, 0), 0, 0, 0, 6));
        final EditText id = field("Yazak! ID", false); id.setText(uName.getText().toString().trim()); f.addView(id);
        xpAsk("Forgot password?", f, "Next", new Runnable() { public void run() {
            final String n = id.getText().toString().trim();
            if (!n.matches("[A-Za-z0-9_.\\-]{3,20}")) { toast("Enter a valid Yazak! ID"); return; }
            if (online) { toast("Sign out first"); return; }
            logL("Looking up " + n + " ...");
            final int si = server.getSelectedItemPosition();
            new Thread(new Runnable() { public void run() { recoverLookup(n, si); } }).start();
        } });
    }

    Mqtt connectAny(String key, int si, String suffix) throws Exception {
        List<Integer> cand = new ArrayList<>();
        if (si == 0) { int last = sp.getInt("lastok", 1); if (last > 0 && last < SERVERS.length) cand.add(last); for (int i = 1; i < SERVERS.length; i++) if (!cand.contains(i)) cand.add(i); }
        else cand.add(si);
        String err = "";
        for (int i : cand) {
            Mqtt t = new Mqtt(new Mqtt.Listener() {
                public void onMessage(String topic, byte[] payload, boolean retained) { try { if (topic.startsWith(P + "a/")) putAcct(topic.substring(P.length() + 2), new JSONObject(new String(payload, "UTF-8"))); } catch (Exception e) { } }
                public void onLost(String why) { } });
            t.connectTimeout = si == 0 ? 7000 : 12000;
            try { connectSrv(t, i, "yzk1_" + key + suffix, true, null, null); activeSrv = i; return t; } catch (Exception e) { err = String.valueOf(e.getMessage()); }
        }
        throw new Exception(err);
    }

    void recoverLookup(final String n, int si) {
        final String key = n.toLowerCase(Locale.ROOT);
        Mqtt m = null; List<Mqtt> sides = new ArrayList<>();
        try {
            synchronized (pendingAcct) { pendingAcct.remove(key); }
            m = connectAny(key, si, "_rc");
            m.subscribe(P + "a/" + key, 1);
            sides = sideConnect(key, SERVERS[activeSrv][0]);
            final JSONObject a = waitAcct(key, 3000);
            final Mqtt fm = m; final List<Mqtt> fs = sides;
            if (a == null || !a.has("h")) { logL("Error! Yazak! ID \"" + n + "\" does not exist."); m.disconnect(); closeSides(sides); return; }
            if (a.optString("q").isEmpty()) { logL("Sorry, " + n + " has no security question (made before V0.9). It can't be recovered."); m.disconnect(); closeSides(sides); return; }
            ui.post(new Runnable() { public void run() {
                LinearLayout f = col();
                TextView qv = label(a.optString("q"), 13.5f, 0xFF4B0F80); qv.setTypeface(Typeface.DEFAULT_BOLD); f.addView(qv, mar(lp(M, W, 0), 0, 0, 0, 4));
                final EditText ans = field("Your answer", false); f.addView(ans, mar(lp(M, W, 0), 0, 0, 0, 8));
                final EditText p1 = field("New password", true); p1.setHint("New password (min 4)"); f.addView(p1, mar(lp(M, W, 0), 0, 0, 0, 4));
                final EditText p2 = field("Re-type", true); p2.setHint("Re-type new password"); f.addView(p2);
                xpAsk("Reset password — " + a.optString("n", n), f, "Reset", new Runnable() { public void run() {
                    final String an = normAns(ans.getText().toString()); final String np = p1.getText().toString();
                    if (np.length() < 4 || !np.equals(p2.getText().toString())) { toast("New passwords don't match (min 4)"); return; }
                    new Thread(new Runnable() { public void run() {
                        try {
                            if (!a.optString("qa").equals(sha(a.optString("s") + ":" + key + ":q:" + an))) { logL("Error! Wrong answer to the security question."); return; }
                            String salt = Long.toHexString(new SecureRandom().nextLong());
                            JSONObject na = new JSONObject(a.toString()).put("s2", salt).put("t", System.currentTimeMillis() / 1000);
                            // keep the question hash under its own salt, change the password hash
                            na.put("h", sha(a.optString("s") + ":" + key + ":" + np));
                            publishAcct(fm, fs, key, na);
                            Thread.sleep(400);
                            logL("Password changed for " + a.optString("n", n) + ". Sign in with the new password.");
                            ui.post(new Runnable() { public void run() { uName.setText(a.optString("n", n)); uPass.setText(""); } });
                        } catch (Exception e) { logL("Error! " + e.getMessage()); }
                        finally { try { fm.disconnect(); } catch (Exception e) { } closeSides(fs); }
                    } }).start();
                } });
            } });
        } catch (Exception e) {
            logL("Error! Can't reach the server: " + e.getMessage());
            try { if (m != null) m.disconnect(); } catch (Exception x) { } closeSides(sides);
        }
    }

    void doLogin(final boolean reg) {
        final String n = uName.getText().toString().trim(); final String p = uPass.getText().toString();
        if (!n.matches("[A-Za-z0-9_.\\-]{3,20}")) { logL("Error! Yazak ID must be 3-20 letters/numbers/_ . -"); return; }
        if (p.length() < 4) { logL("Error! Password too short (min 4)"); return; }
        if (online) { logL("Already logged in as " + me); showFriends(); return; }
        final int si = server.getSelectedItemPosition();
        sp.edit().putString("user", n).putString("pass", remember.isChecked() ? p : "").putBoolean("rem", remember.isChecked())
                .putBoolean("inv", invis.isChecked()).putBoolean("aj", autoJoin.isChecked()).putInt("srv", si).apply();
        registering = reg;
        logL((reg ? "Creating Yazak ID " : "Connecting as ") + n + " via " + SERVERS[si][4] + " ...");
        cancelled = false; signing = true; spinCoin(0); showSigning(true, n);
        new Thread(new Runnable() { public void run() { loginWork(n, p, reg, si); } }).start();
    }

    void loginWork(String n, String p, boolean reg, int si) {
        String key = n.toLowerCase(Locale.ROOT);
        try {
            synchronized (earlyQ) { earlyQ.clear(); }
            JSONObject will = new JSONObject().put("n", n).put("st", "Offline").put("ts", System.currentTimeMillis() / 1000);
            List<Integer> cand = new ArrayList<>();
            if (si == 0) {
                int last = sp.getInt("lastok", 1); if (last > 0 && last < SERVERS.length) cand.add(last);
                for (int i = 1; i < SERVERS.length; i++) if (!cand.contains(i)) cand.add(i);
            } else cand.add(si);
            Mqtt m = null; String lastErr = "";
            for (int i : cand) {
                Mqtt t = new Mqtt(this); t.connectTimeout = si == 0 ? 7000 : 12000;
                if (si == 0) logL("Trying " + SERVERS[i][4] + " ...");
                try { connectSrv(t, i, "yzk1_" + key, false, P + "u/" + key, will.toString().getBytes("UTF-8")); m = t; activeSrv = i; break; }
                catch (Exception e) { lastErr = String.valueOf(e.getMessage()); if (si == 0) logL("  ✘ " + (lastErr.length() > 60 ? lastErr.substring(0, 60) : lastErr)); }
            }
            if (m == null) throw new Exception(lastErr);
            if (cancelled) { try { m.disconnect(); } catch (Exception x) { } return; }
            sp.edit().putInt("lastok", activeSrv).apply();
            final int used = activeSrv;
            mq = m; meKey = key; me = n;
            if (n.equalsIgnoreCase("vahid")) sp.edit().putBoolean("adm", true).apply();
            logL("Connected via " + SERVERS[activeSrv][4] + ". Checking ID ...");
            synchronized (pendingAcct) { pendingAcct.clear(); }
            m.subscribe(P + "a/" + key, 1);
            JSONObject acct = waitAcct(key, 3000);
            if (reg) {
                logL("Checking that " + n + " is free on every server ...");
                List<Mqtt> sides = sideConnect(key, SERVERS[activeSrv][0]);
                acct = waitAcct(key, 2500);
                if (acct != null && acct.has("h")) { closeSides(sides); fail(m, "Error! The ID \"" + acct.optString("n", n) + "\" is already taken. Pick another, or use Forgot password."); return; }
                String salt = Long.toHexString(new SecureRandom().nextLong());
                JSONObject a = new JSONObject().put("n", n).put("s", salt).put("h", sha(salt + ":" + key + ":" + p)).put("t", System.currentTimeMillis() / 1000)
                        .put("q", regQ).put("qa", sha(salt + ":" + key + ":q:" + regA));
                publishAcct(m, sides, key, a);
                Thread.sleep(300); closeSides(sides);
                logL("New Yazak! ID created: " + n + " (saved on " + (1 + sides.size()) + " servers)");
            } else {
                boolean ok = acct != null && acct.has("h") && acct.optString("h").equals(sha(acct.optString("s") + ":" + key + ":" + p));
                if (!ok) {
                    // maybe the ID lives on another server, or the password was changed there
                    logL("Checking other servers ...");
                    List<Mqtt> sides = sideConnect(key, SERVERS[activeSrv][0]);
                    acct = waitAcct(key, 2500);
                    ok = acct != null && acct.has("h") && acct.optString("h").equals(sha(acct.optString("s") + ":" + key + ":" + p));
                    if (ok) publishAcct(m, sides, key, acct); // copy it here so next time is fast
                    Thread.sleep(200); closeSides(sides);
                }
                if (acct == null || !acct.has("h")) {
                    // public servers sometimes wipe saved IDs: restore it from this phone, or re-create it with this password
                    JSONObject loc = null; try { loc = new JSONObject(sp.getString("acc_" + key, "")); } catch (Exception e) { }
                    if (loc != null && loc.has("h") && !loc.optString("h").equals(sha(loc.optString("s") + ":" + key + ":" + p))) { fail(m, "Error 1212: Wrong password for " + loc.optString("n", n) + "."); return; }
                    if (loc == null || !loc.has("h")) {
                        String salt = Long.toHexString(new SecureRandom().nextLong());
                        loc = new JSONObject().put("n", n).put("s", salt).put("h", sha(salt + ":" + key + ":" + p)).put("t", System.currentTimeMillis() / 1000);
                    }
                    List<Mqtt> sides = sideConnect(key, SERVERS[activeSrv][0]); Thread.sleep(800);
                    publishAcct(m, sides, key, loc); Thread.sleep(300); closeSides(sides);
                    logL("Yazak! ID " + n + " was restored on the servers.");
                    acct = loc; ok = true;
                }
                if (acct == null || !acct.has("h")) { fail(m, "Error! Yazak! ID \"" + n + "\" does not exist. Check the spelling, or tap Get a new Yazak! ID."); return; }
                if (!ok) { fail(m, "Error 1212: Wrong password for " + acct.optString("n", n) + ". Tap Forgot password?"); return; }
                { final JSONObject keep = acct; final String kk = key; new Thread(new Runnable() { public void run() { try { List<Mqtt> sd = sideConnect(kk, SERVERS[activeSrv][0]); Thread.sleep(1500); publishAcct(mq, sd, kk, keep); Thread.sleep(300); closeSides(sd); } catch (Exception e) { } } }).start(); }
                me = acct.optString("n", n);
                if (acct.optString("q").isEmpty()) ui.post(new Runnable() { public void run() { toast("Tip: set a security question in Preferences > General"); } });
            }
            if (cancelled) { try { m.disconnect(); } catch (Exception x) { } mq = null; return; }
            m.unsubscribe(P + "a/" + key);
            loadLocal();
            pmLogs.clear(); loadAllHist();
            status = invis.isChecked() ? "Invisible" : sp.getString("st_" + key, "Available");
            if (status.equals("Invisible") && !invis.isChecked()) status = "Available";
            smsg = sp.getString("sm_" + key, "");
            online = true; wantOnline = true; loginAt = System.currentTimeMillis();
            replayEarly();
            m.subscribe(P + "u/+", 0);
            m.subscribe(P + "r/+/i", 0);
            m.subscribe(P + "pf/" + key, 0);
            m.subscribe(P + "p/" + key, 1);
            for (String r : DEFAULT_ROOMS) if (!rooms.containsKey(r)) rooms.put(r, new JSONObject().put("name", r).put("topic", "Welcome to " + r));
            pubPresence();
            logL("Logged in as " + me + ".");
            final String last = sp.getString("room_" + key, DEFAULT_ROOMS[0]);
            ui.post(new Runnable() { public void run() {
                chatLog.setText(""); appendWelcome();
                setStatusBar("Connected to " + SERVERS[used][4]);
                keepAlive(true); ui.removeCallbacks(watchdog); ui.postDelayed(watchdog, 15000);
                if (reconnecting) {
                    reconnecting = false; signing = false; sysLine("Reconnected.", 0xFF008000);
                    final String rr = room; final Mqtt mm = mq;
                    if (!rr.isEmpty() && mm != null) new Thread(new Runnable() { public void run() {
                        try { mm.subscribe(P + "r/" + roomKey(rr) + "/m", 0); mm.subscribe(P + "r/" + roomKey(rr) + "/c", 0); mm.subscribe(P + "r/" + roomKey(rr) + "/i", 0); } catch (Exception e) { }
                    } }).start();
                    pubPresence();
                } else { celebrate(new Runnable() { public void run() { signing = false; showSigning(false, ""); showFriends(); } }); }
            } });
            startHeartbeat();
        } catch (Exception e) {
            logL("Error! Can't connect: " + e.getMessage() + (server.getSelectedItemPosition() == 0 ? " — no route worked. Try with VPN on/off." : " — pick Auto or another Chat Server."));
            try { if (mq != null) mq.disconnect(); } catch (Exception x) { }
            mq = null; online = false; signing = false;
            if (cancelled) return;
            showSigning(false, "");
            if (wantOnline) ui.postDelayed(reconnectNow, 10000);
        }
    }

    void fail(Mqtt m, String s) { showSigning(false, ""); signing = false; synchronized (earlyQ) { earlyQ.clear(); } logL(s); m.disconnect(); mq = null; online = false; }

    void loadLocal() {
        buddies.clear(); buddies.addAll(sp.getStringSet("bud_" + meKey, new HashSet<String>()));
        pendingReq.clear(); pendingReq.addAll(sp.getStringSet("pend_" + meKey, new HashSet<String>()));
        try { myProfile = new JSONObject(sp.getString("pf_" + meKey, "{}")); } catch (Exception e) { myProfile = new JSONObject(); }
    }

    final Set<String> pendingReq = new HashSet<>();
    void savePending() { sp.edit().putStringSet("pend_" + meKey, new HashSet<String>(pendingReq)).apply(); }
    void sendCtl(final String to, final String t) {
        new Thread(new Runnable() { public void run() { try { pub(P + "p/" + to.toLowerCase(Locale.ROOT), new JSONObject().put("t", t).put("from", me), 1, false); } catch (Exception e) { } } }).start();
    }
    String pendKey(String n) { for (String k : pendingReq) if (k.equalsIgnoreCase(n)) return k; return null; }
    void acceptFriend(String from) {
        if (!buddies.contains(from)) buddies.add(from);
        String k = pendKey(from); if (k != null) { pendingReq.remove(k); savePending(); }
        saveBuddies(); refreshBuddies(); refreshUsers();
    }
    void saveBuddies() { sp.edit().putStringSet("bud_" + meKey, new HashSet<String>(buddies)).apply(); }

    Thread hb;
    void startHeartbeat() {
        hb = new Thread(new Runnable() { public void run() {
            while (online) {
                try { Thread.sleep(55000); } catch (Exception e) { break; }
                if (online) pubPresence();
                ui.post(new Runnable() { public void run() { refreshUsers(); refreshBuddies(); updateStatusBarTime(); } });
            }
        } });
        hb.start();
    }

    void pubPresence() {
        ui.post(new Runnable() { public void run() { refreshMyFace(); } });
        final Mqtt m = mq; if (m == null) return;
        try {
            JSONObject j = new JSONObject().put("n", me).put("st", status).put("msg", smsg).put("room", status.equals("Invisible") ? "" : room)
                    .put("sex", myProfile.optString("sex")).put("ts", System.currentTimeMillis() / 1000);
            final byte[] b = j.toString().getBytes("UTF-8");
            new Thread(new Runnable() { public void run() { try { m.publish(P + "u/" + meKey, b, 1, true); } catch (Exception e) { } } }).start();
        } catch (Exception e) { }
    }

    void pub(final String topic, final JSONObject j, final int qos, final boolean retain) {
        final Mqtt m = mq; if (m == null) { toast("Not connected"); return; }
        new Thread(new Runnable() { public void run() {
            try { m.publish(topic, j.toString().getBytes("UTF-8"), qos, retain); }
            catch (Exception e) { ui.post(new Runnable() { public void run() { toast("Send failed"); } }); }
        } }).start();
    }

    void logout() {
        wantOnline = false; reconnecting = false; ui.removeCallbacks(watchdog); ui.removeCallbacks(reconnectNow); keepAlive(false);
        if (!online && mq == null) { logL("Not logged in."); return; }
        online = false;
        final Mqtt m = mq; mq = null;
        new Thread(new Runnable() { public void run() {
            try {
                JSONObject j = new JSONObject().put("n", me).put("st", "Offline").put("ts", System.currentTimeMillis() / 1000);
                m.publish(P + "u/" + meKey, j.toString().getBytes("UTF-8"), 1, true);
                Thread.sleep(300);
            } catch (Exception e) { }
            m.disconnect();
        } }).start();
        presence.clear(); room = ""; pmLogs.clear(); unreadPm.clear();
        logL("Logged out.");
        show(loginView);
    }

    // ---------- MQTT callbacks ----------
    @Override public void onMessage(final String topic, final byte[] payload, final boolean retained) {
        String s; JSONObject j;
        try { s = new String(payload, "UTF-8"); j = s.isEmpty() ? new JSONObject() : new JSONObject(s); } catch (Exception e) { return; }
        final JSONObject jj = j;
        if (topic.startsWith(P + "a/")) { putAcct(topic.substring(P.length() + 2), j); return; }
        if (!online) { synchronized (earlyQ) { earlyQ.add(new Object[]{topic, jj, retained}); } return; }
        ui.post(new Runnable() { public void run() { handle(topic, jj, retained); } });
    }
    final List<Object[]> earlyQ = new ArrayList<>();
    void replayEarly() {
        final List<Object[]> l; synchronized (earlyQ) { l = new ArrayList<>(earlyQ); earlyQ.clear(); }
        ui.post(new Runnable() { public void run() { for (Object[] o : l) handle((String) o[0], (JSONObject) o[1], (Boolean) o[2]); } });
    }

    @Override public void onLost(final String why) {
        if (!online) return;
        ui.post(new Runnable() { public void run() {
            sysLine("Disconnected (" + why + "). Reconnecting ...", 0xFFCC0000);
            setStatusBar("Disconnected - reconnecting");
            online = false; mq = null;
            ui.postDelayed(reconnectNow, 3000);
        } });
    }

    void handle(String topic, JSONObject j, boolean retained) {
        long now = System.currentTimeMillis() / 1000;
        if (topic.startsWith(P + "u/")) {
            String k = topic.substring(P.length() + 2);
            JSONObject old = presence.get(k);
            try { j.put("_rx", retained ? j.optLong("ts", 0) : now); } catch (Exception e) { }
            presence.put(k, j);
            if (k.equals(meKey)) return;
            String name = j.optString("n", k);
            boolean wasHere = old != null && fresh(old) && room.equals(old.optString("room")) && !old.optString("st").equals("Invisible");
            boolean isHere = fresh(j) && !room.isEmpty() && room.equals(j.optString("room")) && !j.optString("st").equals("Invisible");
            if (!retained && !room.isEmpty()) {
                if (!wasHere && isHere) arrive(name, true);
                else if (wasHere && !isHere) arrive(name, false);
            }
            boolean wasOn = old != null && fresh(old) && !old.optString("st").equals("Invisible");
            boolean isOn = fresh(j) && !j.optString("st").equals("Invisible");
            if (!retained && buddies.contains(name) && wasOn != isOn) {
                sysLine("Buddy " + name + (isOn ? " is now online" : " went offline"), 0xFF808080);
                ymSound(isOn ? R.raw.ym_online : R.raw.ym_offline); buddyPopup(name, isOn);
            }
            refreshUsers(); refreshBuddies();
            return;
        }
        if (topic.startsWith(P + "r/") && topic.endsWith("/i")) {
            String n = j.optString("name"); if (n.isEmpty()) return;
            rooms.put(n, j);
            if (n.equalsIgnoreCase(room)) {
                if (!retained && j.has("topic")) sysLine("Topic: " + j.optString("topic"), 0xFF008000);
                JSONArray ban = j.optJSONArray("ban");
                if (ban != null) for (int i = 0; i < ban.length(); i++) if (ban.optString(i).equalsIgnoreCase(me)) { kickedOut(j.optString("owner"), true); break; }
                chatTitle.setText(room + roomOwnerTag() + " -- Chat");
            }
            return;
        }
        if (topic.startsWith(P + "r/") && topic.endsWith("/m")) {
            String u = j.optString("u"); if (ignored.contains(u)) return;
            if (!roomKey(room).equals(topic.substring(P.length() + 2, topic.length() - 2))) return;
            roomMsg(u, j.optString("text"), j.optJSONObject("style"), j.optBoolean("emote"));
            return;
        }
        if (topic.startsWith(P + "r/") && topic.endsWith("/c")) {
            String target = j.optString("kick");
            JSONObject ri = rooms.get(room);
            String owner = ri == null ? "" : ri.optString("owner");
            if (!j.optString("by").equalsIgnoreCase(owner) || owner.isEmpty()) return;
            if (target.equalsIgnoreCase(me)) kickedOut(owner, j.optBoolean("ban"));
            else sysLine(target + (j.optBoolean("ban") ? " was banned by " : " was kicked by ") + owner, 0xFFCC0000);
            return;
        }
        if (topic.equals(P + "pf/" + meKey)) {
            if (j.length() > 0) { myProfile = j; sp.edit().putString("pf_" + meKey, j.toString()).apply(); }
            return;
        }
        if (topic.equals(P + "p/" + meKey)) { incomingPm(j); }
    }

    boolean fresh(JSONObject j) {
        if (j == null || j.optString("st").equals("Offline")) return false;
        return System.currentTimeMillis() / 1000 - j.optLong("_rx", 0) < 160;
    }

    boolean isOnline(String name) {
        JSONObject j = presence.get(name.toLowerCase(Locale.ROOT));
        return fresh(j) && !j.optString("st").equals("Invisible");
    }

    // ---------- CHAT WINDOW ----------
    void buildChat() {
        LinearLayout win = col(); win.setBackgroundColor(XPBG);
        TextView[] t = new TextView[1];
        win.addView(titleBar("Yazak", t, new View.OnClickListener() { public void onClick(View v) { leaveRoom(); } }));
        chatTitle = t[0];

        LinearLayout menu = row(); menu.setPadding(dp(2), dp(2), dp(2), dp(2)); menu.setBackgroundColor(0xFFF4F3EE);
        String[] items = {"Chat", "Edit", "View", "Actions", "Help"};
        for (final String it : items) menu.addView(menuText(it, new View.OnClickListener() { public void onClick(View v) { menu(it, v); } }));
        win.addView(menu, lp(M, W, 0));

        LinearLayout mid = row(); mid.setGravity(Gravity.TOP);
        LinearLayout left = col();
        banner = label(" ", 12.5f, 0xFF4B0F80); banner.setTypeface(Typeface.DEFAULT_BOLD); banner.setBackground(grad(new int[]{0xFFF3ECFB, 0xFFE3D5F3}, 0, 0, 0));
        banner.setPadding(dp(8), dp(2), dp(4), dp(2)); banner.setSingleLine(true); banner.setEllipsize(TextUtils.TruncateAt.END);
        left.addView(banner, lp(M, W, 0));
        chatScroll = new ScrollView(this); chatScroll.setBackgroundColor(0xFFFFFFFF);
        chatLog = new TextView(this); chatLog.setTextColor(0xFF000000); chatLog.setTextSize(fsize); chatLog.setPadding(dp(5), dp(4), dp(5), dp(8));
        chatLog.setTextIsSelectable(true); chatLog.setLineSpacing(0, 1.08f);
        chatScroll.addView(chatLog);
        left.addView(chatScroll, lp(M, 0, 1));
        FrameLayout lf = new FrameLayout(this); lf.setBackground(sunken()); lf.setPadding(dp(1), dp(1), dp(1), dp(1));
        lf.addView(left);
        mid.addView(lf, mar(lp(0, M, 63), 6, 2, 4, 0));

        LinearLayout right = col();
        userHdr = label("Chatters (0)", 12, 0xFF4B0F80); userHdr.setTypeface(Typeface.DEFAULT_BOLD); userHdr.setPadding(dp(4), dp(3), dp(4), dp(3));
        userHdr.setBackground(grad(new int[]{0xFFF3ECFB, 0xFFE3D5F3}, 0, 1, 0xFFB9A6D6));
        right.addView(userHdr, mar(lp(M, W, 0), 0, 0, 0, 2));
        userList = new ListView(this); userList.setBackground(sunken()); userList.setDividerHeight(0);
        userAd = new ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, roomUsers) {
            public View getView(int p, View c, ViewGroup g) {
                TextView v = c instanceof TextView ? (TextView) c : new TextView(MainActivity.this);
                String n = roomUsers.get(p);
                v.setTextSize(13.5f); v.setPadding(dp(4), dp(4), dp(2), dp(4)); v.setSingleLine(true); v.setEllipsize(TextUtils.TruncateAt.END);
                JSONObject ri = rooms.get(room); String owner = ri == null ? "" : ri.optString("owner");
                JSONObject pj = presence.get(n.toLowerCase(Locale.ROOT));
                String sex = pj == null ? "" : pj.optString("sex");
                String icon = "  ";
                SpannableStringBuilder sb = new SpannableStringBuilder(icon + n);
                Drawable fd = emoDrawable(ignored.contains(n) ? ":-$" : n.equalsIgnoreCase(me) ? ":D" : ":)", dp(22), false);
                if (fd != null) sb.setSpan(new ImageSpan(fd, ImageSpan.ALIGN_BOTTOM), 0, 1, 0);
                int col = n.equalsIgnoreCase(me) ? 0xFF008000 : ignored.contains(n) ? 0xFFAAAAAA : buddies.contains(n) ? 0xFF0000CC : 0xFF000080;
                sb.setSpan(new ForegroundColorSpan(col), icon.length(), sb.length(), 0);
                if (n.equalsIgnoreCase(me)) { sb.setSpan(new StyleSpan(Typeface.BOLD), icon.length(), sb.length(), 0); appendC(sb, "  (you)", 0xFF888888); }
                if (n.equalsIgnoreCase(owner)) appendC(sb, " ★", 0xFFFF9900);
                String st = pj == null ? "" : pj.optString("st");
                if (!st.isEmpty() && !st.equals("Available") && !n.equalsIgnoreCase(me)) appendC(sb, " (" + st + ")", 0xFF999999);
                v.setText(sb); v.setBackgroundColor(0xFFFFFFFF);
                return v;
            }
        };
        userList.setAdapter(userAd);
        userList.setOnItemClickListener(new AdapterView.OnItemClickListener() { public void onItemClick(AdapterView<?> a, View v, int p, long id) { userMenu(roomUsers.get(p)); } });
        right.addView(userList, lp(M, 0, 1));
        LinearLayout ind = row(); ind.setPadding(0, dp(3), 0, dp(1));
        scrollBtn = indicator("Scroll On", true); pmBtn = indicator("Pm ON", false);
        scrollBtn.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { scrollOn = !scrollOn; scrollBtn.setText(scrollOn ? "Scroll On" : "Scroll Off");  } });
        pmBtn.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { pmOn = !pmOn; pmBtn.setText(pmOn ? "Pm ON" : "Pm OFF"); toast(pmOn ? "PMs from everyone" : "PMs only from buddies"); } });
        ind.addView(scrollBtn, mar(lp(0, W, 1), 0, 0, 3, 0)); ind.addView(pmBtn, lp(0, W, 1));
        right.addView(ind);
        mid.addView(right, mar(lp(0, M, 37), 0, 0, 6, 0));
        win.addView(mid, lp(M, 0, 1));

        // format/action toolbar
        LinearLayout tb = row(); tb.setPadding(dp(4), dp(4), dp(4), dp(2));
        TextView nv = label("N\nV", 8, 0xFF0000AA); nv.setTypeface(Typeface.DEFAULT_BOLD); nv.setBackgroundColor(0xFFBFD3FF); nv.setPadding(dp(2), 0, dp(2), 0);

        bBtn = fmtBtn("B", Typeface.BOLD, false); iBtn = fmtBtn("I", Typeface.ITALIC, false); uBtn = fmtBtn("U", Typeface.NORMAL, true);
        bBtn.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { bold = !bold; saveFmt(); } });
        iBtn.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { italic = !italic; saveFmt(); } });
        uBtn.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { underline = !underline; saveFmt(); } });
        tb.addView(bBtn, mar(lp(dp(26), dp(26), 0), 0, 0, 2, 0)); tb.addView(iBtn, mar(lp(dp(26), dp(26), 0), 0, 0, 2, 0)); tb.addView(uBtn, mar(lp(dp(26), dp(26), 0), 0, 0, 3, 0));
        TextView sm = xpBtn("", new View.OnClickListener() { public void onClick(View v) { smileyPicker(input); } }); sm.setPadding(dp(3), 0, dp(3), 0); sm.setText(smilify(":)"));
        tb.addView(sm, mar(lp(W, dp(26), 0), 0, 0, 2, 0));
        colorBtn = xpBtn("  ", new View.OnClickListener() { public void onClick(View v) { colorPicker(); } });
        tb.addView(colorBtn, mar(lp(dp(26), dp(26), 0), 0, 0, 2, 0));
        TextView rainbow = xpBtn("", new View.OnClickListener() { public void onClick(View v) { symbols(input); } }); rainbow.setPadding(dp(3), 0, dp(3), 0); rainbow.setText(smilify("B-)"));
        tb.addView(rainbow, mar(lp(W, dp(26), 0), 0, 0, 4, 0));
        TextView font = xpBtn("Font", new View.OnClickListener() { public void onClick(View v) { colorPicker(); } }); font.setTypeface(Typeface.DEFAULT_BOLD);
        tb.addView(font, mar(lp(W, dp(26), 0), 0, 0, 3, 0));
        fontSizeTv = label(fsize + " ▾", 13, 0xFF000000); fontSizeTv.setBackground(sunken()); fontSizeTv.setPadding(dp(5), dp(2), dp(5), dp(2));
        fontSizeTv.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { sizePicker(); } });
        tb.addView(fontSizeTv, mar(lp(W, W, 0), 0, 0, 3, 0));
        TextView alert = label("❗", 14, 0xFFCC0000); alert.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { showArrive = !showArrive; sp.edit().putBoolean("arr", showArrive).apply(); toast(showArrive ? "Arrive/Leave messages ON" : "Arrive/Leave messages OFF"); } });

        tb.addView(new View(this), lp(0, 1, 1));
        win.addView(tb, lp(M, W, 0));
        String[] acts = {"Rooms", "PM", "Profile", "Ignore", "Buddies"};
        LinearLayout ar = null;
        for (int i = 0; i < acts.length; i++) {
            final String a = acts[i].equals("Rooms") ? "Change\nRoom" : acts[i];
            if (acts[i].equals("Rooms")) acts[i] = "Change Room";
            if (i % 5 == 0) { ar = row(); ar.setPadding(dp(4), dp(1), dp(2), dp(2)); win.addView(ar, lp(M, W, 0)); }
            TextView b = xpBtn(acts[i], new View.OnClickListener() { public void onClick(View v) { action(a); } });
            b.setTextSize(11); b.setPadding(0, 0, 0, 0); b.setTextColor(a.equals("Ignore") || a.equals("PM") ? 0xFF000099 : a.equals("Buttons") ? 0xFFCC0000 : 0xFF000000);
            b.setBackground(grad(new int[]{0xFFFFFFFF, 0xFFF1EAFA, 0xFFDCCDEF}, 4, 1, 0xFF9C88BD)); b.setTextColor(0xFF3A1060);
            ar.addView(b, mar(lp(0, dp(30), acts[i].equals("Change Room") ? 1.6f : 1), 0, 0, 3, 0));
        }

        LinearLayout inRow = row(); inRow.setPadding(dp(4), dp(2), dp(4), dp(3));
        View bar = new View(this); bar.setBackgroundColor(0xFF000000);
        inRow.addView(bar, lp(dp(5), M, 0));
        input = new EditText(this); input.setTextSize(15); input.setTextColor(0xFF000000); input.setBackgroundColor(0xFFFFFFFF);
        input.setPadding(dp(6), dp(6), dp(6), dp(6)); input.setMinLines(2); input.setMaxLines(4); input.setGravity(Gravity.TOP);
        input.setImeOptions(EditorInfo.IME_ACTION_SEND); input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        input.setOnEditorActionListener(new TextView.OnEditorActionListener() { public boolean onEditorAction(TextView v, int a, KeyEvent e) { if (a == EditorInfo.IME_ACTION_SEND) { sendRoom(); return true; } return false; } });
        FrameLayout inf = new FrameLayout(this); inf.setBackground(sunken()); inf.setPadding(dp(1), dp(1), dp(1), dp(1)); inf.addView(input);
        inRow.addView(inf, lp(0, W, 1));
        TextView send = label("Send", 14, 0xFF3A1060); send.setGravity(Gravity.CENTER); send.setTypeface(Typeface.DEFAULT_BOLD);
        send.setBackground(grad(new int[]{0xFFFFFFFF, 0xFFEDE3F8, 0xFFD5C3EC}, 4, 1, 0xFF8E6CC0)); send.setClickable(true);
        send.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { sendRoom(); } });
        inRow.addView(send, mar(lp(dp(64), M, 0), 3, 0, 0, 0));
        win.addView(inRow, lp(M, W, 0));
        applyFmtButtons();

        LinearLayout sb = row(); sb.setPadding(dp(4), dp(2), dp(4), dp(2)); sb.setBackgroundColor(0xFFEDE4F7);
        statusBar = label("Please wait starting room, and getting chatter list!", 11, 0xFF000000); statusBar.setSingleLine(true);
        sb.addView(statusBar, lp(0, W, 1));
        View g = new View(this); g.setBackgroundColor(0xFF22CC22); sb.addView(g, lp(dp(10), dp(12), 0));
        win.addView(sb);
        chatView = win;
    }

    TextView indicator(String t, boolean green) {
        TextView v = label(t, 11, 0xFF000000); v.setGravity(Gravity.CENTER); v.setPadding(0, dp(2), 0, dp(2));
        v.setBackground(grad(new int[]{0xFFFFFFFF, 0xFFE8DEF5}, 3, 1, 0xFF9C88BD));
        v.setClickable(true); return v;
    }

    TextView fmtBtn(String t, int style, boolean ul) {
        TextView v = xpBtn(t, null); v.setPadding(0, 0, 0, 0); v.setTypeface(Typeface.SERIF, style == Typeface.NORMAL ? Typeface.BOLD : style == Typeface.ITALIC ? Typeface.BOLD_ITALIC : Typeface.BOLD);
        if (ul) v.setPaintFlags(v.getPaintFlags() | Paint.UNDERLINE_TEXT_FLAG); return v;
    }

    void saveFmt() {
        sp.edit().putBoolean("b", bold).putBoolean("i", italic).putBoolean("u", underline).putInt("color", color).putInt("fs", fsize).apply();
        applyFmtButtons();
    }

    void applyFmtButtons() {
        TextView[] bs = {bBtn, iBtn, uBtn}; boolean[] on = {bold, italic, underline};
        for (int i = 0; i < 3; i++) bs[i].setBackground(on[i] ? grad(new int[]{0xFFFFE9A8, 0xFFF5C24A}, 3, 1, 0xFF996600) : grad(new int[]{0xFFFFFFFF, 0xFFF0F0EA, 0xFFD6D0C5}, 3, 1, 0xFF003C74));
        colorBtn.setBackground(grad(new int[]{color, color}, 3, 2, 0xFF003C74));
        fontSizeTv.setText(fsize + " ▾");
        chatLog.setTextSize(fsize);
        if (pmLog != null) pmLog.setTextSize(fsize);
        input.setTextColor(color);
        input.setTypeface(null, (bold ? Typeface.BOLD : 0) | (italic ? Typeface.ITALIC : 0));
    }

    String roomOwnerTag() {
        JSONObject ri = rooms.get(room); if (ri == null || ri.optString("owner").isEmpty()) return "";
        return ri.optString("owner").equalsIgnoreCase(me) ? "  (your room)" : "";
    }

    void appendWelcome() {
        SpannableStringBuilder sb = new SpannableStringBuilder();
        int s0 = sb.length(); sb.append("Welcome to Yazak! Chat\n");
        sb.setSpan(new StyleSpan(Typeface.BOLD), s0, sb.length(), 0); sb.setSpan(new ForegroundColorSpan(0xFF6A1FA8), s0, sb.length(), 0); sb.setSpan(new RelativeSizeSpan(1.25f), s0, sb.length(), 0);
        int s1 = sb.length(); sb.append("Be nice, have fun. Type /help for commands.\n\n");
        sb.setSpan(new ForegroundColorSpan(0xFF888888), s1, sb.length(), 0);
        chatLog.append(sb);
    }

    void appendC(SpannableStringBuilder sb, String t, int c) { int s = sb.length(); sb.append(t); sb.setSpan(new ForegroundColorSpan(c), s, sb.length(), 0); }

    // Yahoo! emoticons: fetched from Yahoo's own server (s.yimg.com) at runtime and cached.
    java.io.File emoDir() { java.io.File d = new java.io.File(getFilesDir(), "emo7"); d.mkdirs(); return d; }
    volatile boolean emoFetching = false;
    void fetchEmoticons() {
        if (emoFetching) return; emoFetching = true;
        new Thread(new Runnable() { public void run() {
            int got = 0;
            for (String[] s : Smileys.LIST) {
                int n = Smileys.yahooNum(s[0]); if (n <= 0) continue;
                java.io.File f = new java.io.File(emoDir(), n + ".gif"); if (f.length() > 0) continue;
                try {
                    java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL("https://s.yimg.com/lq/i/mesg/emoticons7/" + n + ".gif").openConnection();
                    c.setConnectTimeout(8000); c.setReadTimeout(8000);
                    if (c.getResponseCode() != 200) continue;
                    java.io.InputStream in = c.getInputStream(); java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream(); byte[] b = new byte[4096]; int r;
                    while ((r = in.read(b)) > 0) bo.write(b, 0, r); in.close();
                    java.io.File tmp = new java.io.File(emoDir(), n + ".tmp"); java.io.FileOutputStream fo = new java.io.FileOutputStream(tmp); fo.write(bo.toByteArray()); fo.close(); tmp.renameTo(f); got++;
                } catch (Exception e) { }
            }
            emoFetching = false;
        } }).start();
    }

    final Drawable.Callback animCb = new Drawable.Callback() {
        public void invalidateDrawable(Drawable who) { if (chatLog != null) chatLog.invalidate(); if (pmLog != null) pmLog.invalidate(); }
        public void scheduleDrawable(Drawable who, Runnable what, long when) { ui.postAtTime(what, who, when); }
        public void unscheduleDrawable(Drawable who, Runnable what) { ui.removeCallbacks(what, who); }
    };

    Drawable emoDrawable(String code, int px, boolean animate) {
        int n = Smileys.yahooNum(code);
        if (n > 0) {
            java.io.File f = new java.io.File(emoDir(), n + ".gif");
            if (f.length() > 0) {
                try {
                    if (Build.VERSION.SDK_INT >= 28) {
                        final int fpx = px;
                        final int[] sz = new int[2];
                        Drawable d = ImageDecoder.decodeDrawable(ImageDecoder.createSource(f), new ImageDecoder.OnHeaderDecodedListener() {
                            public void onHeaderDecoded(ImageDecoder dec, ImageDecoder.ImageInfo info, ImageDecoder.Source src) {
                                float sc = fpx / 18f; int w = Math.round(info.getSize().getWidth() * sc), h = Math.round(info.getSize().getHeight() * sc);
                                if (h > fpx * 1.6f) { w = w * fpx / h; h = fpx; }
                                sz[0] = Math.max(1, w); sz[1] = Math.max(1, h);
                                dec.setTargetSize(sz[0], sz[1]);
                            } });
                        d.setBounds(0, 0, sz[0], sz[1]);
                        if (animate && d instanceof AnimatedImageDrawable) { AnimatedImageDrawable a = (AnimatedImageDrawable) d; a.setRepeatCount(4); a.setCallback(animCb); a.start(); }
                        return d;
                    } else {
                        Bitmap bm = BitmapFactory.decodeFile(f.getPath());
                        if (bm != null) { BitmapDrawable d = new BitmapDrawable(getResources(), bm); float sc = px / 18f; d.setBounds(0, 0, Math.round(bm.getWidth() * sc), Math.round(bm.getHeight() * sc)); return d; }
                    }
                } catch (Exception e) { }
            }
        }
        Bitmap bm = Smileys.get(code, px); if (bm == null) return null;
        BitmapDrawable d = new BitmapDrawable(getResources(), bm); d.setBounds(0, 0, px, px); return d;
    }

    CharSequence smilify(String t) {
        SpannableStringBuilder out = new SpannableStringBuilder(); int i = 0;
        int px = dp(Math.max(26, fsize * 2.0f));
        while (i < t.length()) {
            String[] sm = Smileys.match(t, i);
            boolean okStart = i == 0 || !Character.isLetterOrDigit(t.charAt(i - 1)) || !Character.isLetter(sm == null ? ' ' : sm[0].charAt(0));
            if (sm != null && okStart) {
                Drawable d = emoDrawable(sm[0], px, true);
                int st = out.length(); out.append(t, i, i + sm[0].length());
                if (d != null) out.setSpan(new ImageSpan(d, ImageSpan.ALIGN_BOTTOM), st, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                i += sm[0].length(); continue;
            }
            out.append(t.charAt(i)); i++;
        }
        return out;
    }

    SpannableStringBuilder styled(String text, JSONObject st) {
        SpannableStringBuilder sb = new SpannableStringBuilder(smilify(text));
        if (st != null) {
            int c = st.optInt("c", 0xFF000000); sb.setSpan(new ForegroundColorSpan(c), 0, sb.length(), 0);
            int sty = (st.optBoolean("b") ? Typeface.BOLD : 0) | (st.optBoolean("i") ? Typeface.ITALIC : 0);
            if (sty != 0) sb.setSpan(new StyleSpan(sty), 0, sb.length(), 0);
            if (st.optBoolean("u")) sb.setSpan(new UnderlineSpan(), 0, sb.length(), 0);
            int fs = st.optInt("s", 0); if (fs >= 10 && fs <= 24) sb.setSpan(new RelativeSizeSpan(fs / 15f), 0, sb.length(), 0);
        }
        return sb;
    }

    JSONObject myStyle() {
        try { return new JSONObject().put("c", color).put("b", bold).put("i", italic).put("u", underline).put("s", fsize); } catch (Exception e) { return null; }
    }

    void roomMsg(String u, String text, JSONObject st, boolean emote) {
        SpannableStringBuilder sb = new SpannableStringBuilder();
        if (emote) {
            int s = sb.length(); sb.append("* ").append(u).append(" ").append(smilify(text));
            sb.setSpan(new ForegroundColorSpan(0xFF800080), s, sb.length(), 0); sb.setSpan(new StyleSpan(Typeface.ITALIC), s, sb.length(), 0);
        } else {
            int s = sb.length(); sb.append(u).append(": ");
            sb.setSpan(new StyleSpan(Typeface.BOLD), s, sb.length(), 0);
            sb.setSpan(new ForegroundColorSpan(u.equalsIgnoreCase(me) ? 0xFF6A1FA8 : 0xFF000000), s, sb.length(), 0);
            sb.append(styled(text, st));
        }
        sb.append("\n");
        appendLog(sb);
        if (!u.equalsIgnoreCase(me) && text.toLowerCase().contains(me.toLowerCase())) beep(ToneGenerator.TONE_PROP_BEEP, 80);
    }

    void sysLine(String t, int c) {
        SpannableStringBuilder sb = new SpannableStringBuilder(); appendC(sb, t + "\n", c);
        sb.setSpan(new StyleSpan(Typeface.BOLD), 0, sb.length(), 0);
        appendLog(sb);
    }

    void scrollEnd(final ScrollView sv, final TextView tv) {
        try { CharSequence c = tv.getText(); if (c instanceof android.text.Spannable) android.text.Selection.setSelection((android.text.Spannable) c, c.length()); } catch (Exception e) { }
        Runnable r = new Runnable() { public void run() { View ch = sv.getChildAt(0); if (ch != null) sv.scrollTo(0, Math.max(0, ch.getBottom() - sv.getHeight())); } };
        sv.post(r); sv.postDelayed(r, 150); sv.postDelayed(r, 400);
    }

    void appendLog(CharSequence cs) {
        chatLog.append(cs);
        Editable e = chatLog.getEditableText();
        if (chatLog.getText().length() > 40000) {
            CharSequence cur = chatLog.getText(); chatLog.setText(cur.subSequence(cur.length() - 30000, cur.length()));
        }
        if (scrollOn) scrollEnd(chatScroll, chatLog);
    }

    final List<String> bannerQ = new ArrayList<>();
    void arrive(String n, boolean in) {
        if (ignored.contains(n)) return;
        String t = n + (in ? "  Arrives" : "  Leaves");
        banner.setText(t);
        ui.removeCallbacks(clearBanner); ui.postDelayed(clearBanner, 6000);
        if (showArrive) sysLine(t, in ? 0xFF0066CC : 0xFF888888);
        if (in) beep(ToneGenerator.TONE_PROP_PROMPT, 60);
    }

    Runnable clearBanner = new Runnable() { public void run() { banner.setText(" "); } };

    void setStatusBar(String s) { statusBar.setText(s); }

    void updateStatusBarTime() {
        if (!online) return;
        long mins = (System.currentTimeMillis() - loginAt) / 60000;
        statusBar.setText(me + " · " + status + (room.isEmpty() ? "" : " · " + room) + " · " + mins + " Mins");
    }

    void refreshUsers() {
        roomUsers.clear();
        if (!room.isEmpty()) {
            for (JSONObject j : presence.values()) {
                if (fresh(j) && room.equalsIgnoreCase(j.optString("room")) && !j.optString("st").equals("Invisible")) roomUsers.add(j.optString("n"));
            }
            if (!status.equals("Invisible") && !containsIgnoreCase(roomUsers, me)) roomUsers.add(me);
        }
        Collections.sort(roomUsers, String.CASE_INSENSITIVE_ORDER);
        userAd.notifyDataSetChanged();
        int ig = 0; for (String u : roomUsers) if (ignored.contains(u)) ig++;
        userHdr.setText("Chatters (" + roomUsers.size() + ")" + (ig > 0 ? "  · " + ig + " ignored" : ""));
    }

    static final String[] COUNTRIES = "afghanistan albania algeria andorra angola antigua argentina armenia australia austria azerbaijan bahamas bahrain bangladesh barbados belarus belgium belize benin bhutan bolivia bosnia botswana brazil brunei bulgaria burkina burundi cambodia cameroon canada capeverde chad chile china colombia comoros congo costarica croatia cuba cyprus czechia czech denmark djibouti dominica dominican ecuador egypt elsalvador eritrea estonia eswatini ethiopia fiji finland france gabon gambia georgia germany ghana greece grenada guatemala guinea guyana haiti honduras hungary iceland india indonesia iran iraq ireland israel italy ivorycoast jamaica japan jordan kazakhstan kenya kiribati korea kosovo kuwait kyrgyzstan laos latvia lebanon lesotho liberia libya liechtenstein lithuania luxembourg madagascar malawi malaysia maldives mali malta mauritania mauritius mexico micronesia moldova monaco mongolia montenegro morocco mozambique myanmar namibia nauru nepal netherlands holland newzealand nicaragua niger nigeria northkorea southkorea macedonia norway oman pakistan palau palestine panama papua paraguay peru philippines poland portugal qatar romania russia rwanda samoa sanmarino saudi saudiarabia senegal serbia seychelles sierraleone singapore slovakia slovenia somalia southafrica southsudan spain srilanka sudan suriname sweden switzerland syria taiwan tajikistan tanzania thailand timor togo tonga trinidad tunisia turkey turkiye turkmenistan tuvalu uganda ukraine uae emirates uk england scotland wales britain usa america unitedstates unitedkingdom uruguay uzbekistan vanuatu vatican venezuela vietnam yemen zambia zimbabwe persia afghan".split(" ");
    static final String[] BANNED = "admin administrator yahoo yazak moderator support official system root owner staff hark vahid fuck shit bitch sex porn kir kos kun koon jende jakesh madar khar gay nigger dick pussy asshole".split(" ");
    String idRuleError(String id) {
        if (sp.getBoolean("adm", false)) return null; // admin (vahid) is exempt
        if (id.length() < 4) return "ID must be at least 4 characters";
        if (!Character.isLetter(id.charAt(0))) return "ID must start with a letter";
        String low = id.toLowerCase(Locale.ROOT), flat = low.replaceAll("[^a-z]", "");
        for (String w : BANNED) if (w.length() >= 4 ? low.contains(w) : flat.equals(w) || low.startsWith(w + "_") || low.startsWith(w + ".")) return "This ID is not allowed";
        for (String c : COUNTRIES) if (flat.equals(c)) return "Country names can't be used as an ID";
        return null;
    }

    static boolean containsIgnoreCase(List<String> l, String s) { for (String x : l) if (x.equalsIgnoreCase(s)) return true; return false; }

    int roomCount(String r) {
        int c = 0; for (JSONObject j : presence.values()) if (fresh(j) && r.equalsIgnoreCase(j.optString("room")) && !j.optString("st").equals("Invisible")) c++;
        return c;
    }

    void sendRoom() {
        String t = input.getText().toString().trim();
        if (t.isEmpty()) return;
        if (!online) { toast("Not connected"); return; }
        if (t.startsWith("/")) { if (command(t)) { input.setText(""); return; } }
        if (room.isEmpty()) { toast("Join a room first"); showRooms(); return; }
        boolean emote = false;
        if (t.startsWith("/me ")) { emote = true; t = t.substring(4); }
        try {
            JSONObject j = new JSONObject().put("u", me).put("text", t).put("style", myStyle()).put("emote", emote).put("ts", System.currentTimeMillis() / 1000);
            pub(P + "r/" + roomKey(room) + "/m", j, 0, false);
        } catch (Exception e) { }
        input.setText("");
    }

    boolean command(String t) {
        String[] a = t.split("\\s+", 2);
        String c = a[0].toLowerCase(); String arg = a.length > 1 ? a[1].trim() : "";
        if (c.equals("/join") && !arg.isEmpty()) { joinRoom(arg); return true; }
        if (c.equals("/pm") && !arg.isEmpty()) { openPm(arg.split("\\s+")[0]); return true; }
        if (c.equals("/kick") && !arg.isEmpty()) { ownerAct(arg, false); return true; }
        if (c.equals("/ban") && !arg.isEmpty()) { ownerAct(arg, true); return true; }
        if (c.equals("/ignore") && !arg.isEmpty()) { toggleIgnore(arg); return true; }
        if (c.equals("/clear")) { chatLog.setText(""); return true; }
        if (c.equals("/help")) { menuPick("Commands"); return true; }
        if (c.equals("/topic") && !arg.isEmpty()) { setTopic(arg); return true; }
        return false;
    }

    // ---------- rooms ----------
    void joinRoom(String r) {
        String real = r;
        for (String k : rooms.keySet()) if (k.equalsIgnoreCase(r)) real = k;
        JSONObject ri = rooms.get(real);
        if (ri != null) {
            JSONArray ban = ri.optJSONArray("ban");
            if (ban != null) for (int i = 0; i < ban.length(); i++) if (ban.optString(i).equalsIgnoreCase(me)) { toast("You are banned from " + real); return; }
        }
        if (!me.equalsIgnoreCase("vahid") && !room.equalsIgnoreCase(real) && roomCount(real) >= 50) { toast(real + " is full (50/50). Try another room."); return; }
        final String old = room;
        final String nr = real;
        if (!old.isEmpty() && !old.equalsIgnoreCase(nr)) {
            final Mqtt m = mq;
            new Thread(new Runnable() { public void run() { try { m.unsubscribe(P + "r/" + roomKey(old) + "/m"); m.unsubscribe(P + "r/" + roomKey(old) + "/c"); } catch (Exception e) { } } }).start();
        }
        room = nr;
        show(chatView);
        sp.edit().putString("room_" + meKey, nr).apply();
        final Mqtt m = mq;
        new Thread(new Runnable() { public void run() {
            try { m.subscribe(P + "r/" + roomKey(nr) + "/m", 0); m.subscribe(P + "r/" + roomKey(nr) + "/c", 0); m.subscribe(P + "r/" + roomKey(nr) + "/i", 0); } catch (Exception e) { }
        } }).start();
        pubPresence();
        chatTitle.setText(nr + roomOwnerTag() + " -- Chat");
        String topic = ri == null ? "Welcome to " + nr : ri.optString("topic", "");
        SpannableStringBuilder sb = new SpannableStringBuilder();
        appendC(sb, "You are in \"" + nr + "\"", 0xFF008000);
        sb.setSpan(new StyleSpan(Typeface.BOLD), 0, sb.length(), 0);
        int s = sb.length(); sb.append(" ( " + topic + " )\n\n"); sb.setSpan(new StyleSpan(Typeface.BOLD), s, sb.length(), 0);
        appendLog("\n"); appendLog(sb);
        refreshUsers(); updateStatusBarTime();
    }

    void showRooms() {
        final Dialog d = xpDialog("Yazak Room List");
        LinearLayout body = (LinearLayout) d.findViewById(1);
        final List<String> names = new ArrayList<>(rooms.keySet());
        Collections.sort(names, new Comparator<String>() { public int compare(String a, String b) { int c = roomCount(b) - roomCount(a); return c != 0 ? c : a.compareToIgnoreCase(b); } });
        final List<String> rows = new ArrayList<>();
        for (String n : names) {
            JSONObject ri = rooms.get(n);
            rows.add(n + "   (" + roomCount(n) + ")" + (ri.optString("owner").isEmpty() ? "" : "   ★ " + ri.optString("owner")));
        }
        ListView lv = new ListView(this); lv.setBackground(sunken());
        lv.setAdapter(new ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, rows) {
            public View getView(int p, View c, ViewGroup g) { TextView v = (TextView) super.getView(p, c, g); v.setTextColor(0xFF000080); v.setTextSize(14); v.setMinHeight(dp(40)); return v; }
        });
        lv.setOnItemClickListener(new AdapterView.OnItemClickListener() { public void onItemClick(AdapterView<?> a, View v, int p, long id) { d.dismiss(); joinRoom(names.get(p)); } });
        body.addView(lv, lp(M, dp(340), 0));
        LinearLayout r = row(); r.setPadding(0, dp(8), 0, 0);
        r.addView(xpBtn("Create Room", new View.OnClickListener() { public void onClick(View v) { d.dismiss(); createRoom(); } }), mar(lp(0, W, 1), 0, 0, 6, 0));
        r.addView(xpBtn("Join by name", new View.OnClickListener() { public void onClick(View v) { d.dismiss(); prompt("Join Room", "Room name", "", new Cb() { public void ok(String s) { if (!s.isEmpty()) joinRoom(s); } }); } }), mar(lp(0, W, 1), 0, 0, 6, 0));
        r.addView(xpBtn("Close", new View.OnClickListener() { public void onClick(View v) { d.dismiss(); } }), lp(0, W, 1));
        body.addView(r);
        d.show();
    }

    void createRoom() {
        LinearLayout f = col();
        final EditText n = field("Room name", false), t = field("Topic / welcome message", false);
        f.addView(n); f.addView(t, mar(lp(M, W, 0), 0, 8, 0, 0));
        xpAsk("Create a Room", f, "Create", new Runnable() { public void run() {
            String r = n.getText().toString().trim().replaceAll("[/+#]", "");
            if (r.length() < 2) { toast("Room name too short"); return; }
            for (String k : rooms.keySet()) if (k.equalsIgnoreCase(r)) {
                if (!rooms.get(k).optString("owner").isEmpty() || Arrays.asList(DEFAULT_ROOMS).contains(k)) { toast("Room already exists"); return; }
            }
            try {
                JSONObject ri = new JSONObject().put("name", r).put("owner", me).put("topic", t.getText().toString().trim().isEmpty() ? "Welcome to " + r : t.getText().toString().trim()).put("ban", new JSONArray()).put("ts", System.currentTimeMillis() / 1000);
                rooms.put(r, ri); pub(P + "r/" + roomKey(r) + "/i", ri, 1, true);
                joinRoom(r);
            } catch (Exception e) { }
        } });
    }

    boolean amOwner() { JSONObject ri = rooms.get(room); return ri != null && ri.optString("owner").equalsIgnoreCase(me); }

    void ownerAct(String who, boolean ban) {
        if (!amOwner()) { toast("Only the room owner can do that"); return; }
        if (who.equalsIgnoreCase(me)) return;
        try {
            if (ban) {
                JSONObject ri = rooms.get(room); JSONArray b = ri.optJSONArray("ban"); if (b == null) { b = new JSONArray(); ri.put("ban", b); }
                b.put(who); pub(P + "r/" + roomKey(room) + "/i", ri, 1, true);
            }
            pub(P + "r/" + roomKey(room) + "/c", new JSONObject().put("kick", who).put("ban", ban).put("by", me), 0, false);
        } catch (Exception e) { }
    }

    void unban(String who) {
        try {
            JSONObject ri = rooms.get(room); JSONArray b = ri.optJSONArray("ban"); JSONArray nb = new JSONArray();
            if (b != null) for (int i = 0; i < b.length(); i++) if (!b.optString(i).equalsIgnoreCase(who)) nb.put(b.optString(i));
            ri.put("ban", nb); pub(P + "r/" + roomKey(room) + "/i", ri, 1, true); toast(who + " unbanned");
        } catch (Exception e) { }
    }

    void setTopic(String t) {
        if (!amOwner()) { toast("Only the room owner can change the topic"); return; }
        try { JSONObject ri = rooms.get(room); ri.put("topic", t); pub(P + "r/" + roomKey(room) + "/i", ri, 1, true); } catch (Exception e) { }
    }

    void kickedOut(String by, boolean ban) {
        if (room.isEmpty()) return;
        String r = room;
        sysLine("You were " + (ban ? "banned" : "kicked") + " from " + r + " by " + by, 0xFFCC0000);
        beep(ToneGenerator.TONE_CDMA_ABBR_ALERT, 300);
        joinRoom(DEFAULT_ROOMS[0].equalsIgnoreCase(r) ? DEFAULT_ROOMS[1] : DEFAULT_ROOMS[0]);
    }

    // ---------- user menu ----------
    void userMenu(final String n) {
        if (n.equalsIgnoreCase(me)) {
            new AlertDialog.Builder(this).setTitle(n + " (you)").setItems(new String[]{"PM myself (test)", "My Profile", buddies.contains(n) ? "Remove from Buddy List" : "Add myself to Buddy List"}, new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) {
                if (w == 0) openPm(me); else if (w == 1) myProfileDlg();
                else if (buddies.contains(me)) { buddies.remove(me); saveBuddies(); refreshBuddies(); } else { buddies.add(me); saveBuddies(); toast("You're on your Buddy List"); refreshBuddies(); }
            } }).show();
            return;
        }
        List<String> opts = new ArrayList<>(Arrays.asList("PM", "View Profile", buddies.contains(n) ? "Remove Buddy" : "Add Buddy", ignored.contains(n) ? "Unignore" : "Ignore"));
        if (amOwner()) { opts.add("Kick"); opts.add("Ban"); }
        final String[] arr = opts.toArray(new String[0]);
        new AlertDialog.Builder(this).setTitle(n).setItems(arr, new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) {
            String a = arr[w];
            if (a.equals("PM")) openPm(n);
            else if (a.equals("View Profile")) viewProfile(n);
            else if (a.equals("Add Buddy")) addBuddy(n);
            else if (a.equals("Remove Buddy")) { buddies.remove(n); saveBuddies(); refreshUsers(); }
            else if (a.equals("Ignore") || a.equals("Unignore")) toggleIgnore(n);
            else if (a.equals("Kick")) ownerAct(n, false);
            else if (a.equals("Ban")) ownerAct(n, true);
        } }).show();
    }

    void toggleIgnore(String n) {
        if (ignored.contains(n)) { ignored.remove(n); toast(n + " unignored"); } else { ignored.add(n); toast(n + " ignored"); }
        sp.edit().putStringSet("ign", new HashSet<String>(ignored)).apply(); refreshUsers();
    }

    void addBuddy(String n) {
        if (n.equalsIgnoreCase(me)) { buddies.add(me); saveBuddies(); toast("You're on your Buddy List"); refreshBuddies(); return; }
        if (containsIgnoreCase(new ArrayList<String>(buddies), n)) { toast(n + " is already your friend"); return; }
        pendingReq.add(n); savePending(); toast("Friend request sent to " + n);
        sendCtl(n, "breq");
        refreshUsers(); refreshBuddies();
    }

    // ---------- profile ----------
    void viewProfile(final String n) {
        final Mqtt m = mq; if (m == null) return;
        final String k = n.toLowerCase(Locale.ROOT);
        final Mqtt.Listener prev = this;
        new Thread(new Runnable() { public void run() {
            final JSONObject[] got = {null};
            try {
                Mqtt tmp = new Mqtt(new Mqtt.Listener() {
                    public void onMessage(String t, byte[] p, boolean r) { try { got[0] = new JSONObject(new String(p, "UTF-8")); } catch (Exception e) { } }
                    public void onLost(String w) { }
                });
                connectSrv(tmp, activeSrv, "yzk1v_" + Long.toHexString(new Random().nextLong()), true, null, null);
                tmp.subscribe(P + "pf/" + k, 0);
                for (int i = 0; i < 25 && got[0] == null; i++) Thread.sleep(100);
                tmp.disconnect();
            } catch (Exception e) { }
            ui.post(new Runnable() { public void run() {
                JSONObject p = got[0] == null ? new JSONObject() : got[0];
                JSONObject pr = presence.get(k);
                StringBuilder b = new StringBuilder();
                b.append("Yazak ID: ").append(n).append("\n");
                b.append("Status: ").append(isOnline(n) ? pr.optString("st") + (pr.optString("msg").isEmpty() ? "" : " - " + pr.optString("msg")) : "Offline").append("\n");
                if (isOnline(n) && !pr.optString("room").isEmpty()) b.append("In room: ").append(pr.optString("room")).append("\n");
                b.append("\nReal Name: ").append(p.optString("realname", "-")).append("\nAge: ").append(p.optString("age", "-"))
                        .append("\nSex: ").append(p.optString("sex", "-")).append("\nLocation: ").append(p.optString("location", "-"))
                        .append("\n\n").append(p.optString("about", ""));
                Bitmap pic = picOf(p);
                AlertDialog.Builder ab = new AlertDialog.Builder(MainActivity.this).setTitle("Profile - " + n).setMessage(b.toString());
                if (pic != null) ab.setIcon(new BitmapDrawable(getResources(), Bitmap.createScaledBitmap(pic, dp(56), dp(56), true)));
                ab
                        .setPositiveButton("PM", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) { openPm(n); } })
                        .setNeutralButton(buddies.contains(n) ? "Close" : "Add Buddy", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) { if (!buddies.contains(n)) addBuddy(n); } })
                        .show();
            } });
        } }).start();
    }

    // ---------- profile picture ----------
    static Bitmap picOf(JSONObject p) {
        try { String b = p.optString("pic"); if (b.isEmpty()) return null; byte[] d = android.util.Base64.decode(b, 0); return BitmapFactory.decodeByteArray(d, 0, d.length); } catch (Exception e) { return null; }
    }
    ImageView picPreview;
    void pickPic() {
        try { Intent i = new Intent(Intent.ACTION_GET_CONTENT); i.setType("image/*"); startActivityForResult(Intent.createChooser(i, "Choose a picture"), 77); }
        catch (Exception e) { toast("No gallery app"); }
    }
    @Override protected void onActivityResult(int rq, int rs, Intent data) {
        super.onActivityResult(rq, rs, data);
        if (rq != 77 || rs != RESULT_OK || data == null || data.getData() == null) return;
        try {
            android.net.Uri u = data.getData();
            BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true;
            java.io.InputStream in = getContentResolver().openInputStream(u); BitmapFactory.decodeStream(in, null, o); in.close();
            int smp = 1; while (Math.min(o.outWidth, o.outHeight) / (smp * 2) >= 128) smp *= 2;
            o = new BitmapFactory.Options(); o.inSampleSize = smp;
            in = getContentResolver().openInputStream(u); Bitmap b = BitmapFactory.decodeStream(in, null, o); in.close();
            int side = Math.min(b.getWidth(), b.getHeight());
            Bitmap sq = Bitmap.createBitmap(b, (b.getWidth() - side) / 2, (b.getHeight() - side) / 2, side, side);
            Bitmap sm = Bitmap.createScaledBitmap(sq, 96, 96, true);
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream(); sm.compress(Bitmap.CompressFormat.JPEG, 72, bo);
            myProfile.put("pic", android.util.Base64.encodeToString(bo.toByteArray(), android.util.Base64.NO_WRAP));
            sp.edit().putString("pf_" + meKey, myProfile.toString()).apply();
            if (online) pub(P + "pf/" + meKey, myProfile, 1, true);
            if (picPreview != null) picPreview.setImageBitmap(sm);
            if (fAvatar != null) fAvatar.setImageBitmap(sm);
            if (pmMyPic != null) pmMyPic.setImageBitmap(sm);
            toast("Picture saved");
        } catch (Exception e) { toast("Couldn't load that picture"); }
    }

    void myProfileDlg() {
        LinearLayout f = col();
        final EditText rn = field("Real name", false), age = field("Age", false), loc = field("Location", false), about = field("About me", false);
        final Spinner sex = new Spinner(this);
        sex.setAdapter(new ArrayAdapter<String>(this, android.R.layout.simple_spinner_dropdown_item, new String[]{"-", "Male", "Female"}));
        rn.setText(myProfile.optString("realname")); age.setText(myProfile.optString("age")); loc.setText(myProfile.optString("location")); about.setText(myProfile.optString("about"));
        String sx = myProfile.optString("sex"); sex.setSelection(sx.equals("Male") ? 1 : sx.equals("Female") ? 2 : 0);
        about.setSingleLine(false); about.setMinLines(2);
        LinearLayout pr = row(); pr.setGravity(Gravity.CENTER_VERTICAL);
        picPreview = new ImageView(this); Bitmap cur = picOf(myProfile); picPreview.setImageBitmap(cur != null ? cur : Smileys.get(":)", dp(56)));
        picPreview.setScaleType(ImageView.ScaleType.CENTER_CROP); picPreview.setBackgroundColor(0xFFFFFFFF); picPreview.setPadding(dp(2), dp(2), dp(2), dp(2));
        pr.addView(picPreview, lp(dp(64), dp(64), 0));
        pr.addView(xpBtn("Change picture...", new View.OnClickListener() { public void onClick(View v) { pickPic(); } }), mar(lp(W, W, 0), 10, 0, 0, 0));
        f.addView(pr, mar(lp(M, W, 0), 0, 0, 0, 8));
        f.addView(formRow("Name", rn)); f.addView(formRow("Age", age)); f.addView(formRow("Sex", sex)); f.addView(formRow("Location", loc)); f.addView(formRow("About", about));
        xpAsk("My Profile - " + me, f, "Save", new Runnable() { public void run() {
            try {
                String pic = myProfile.optString("pic");
                myProfile = new JSONObject().put("pic", pic).put("realname", rn.getText().toString()).put("age", age.getText().toString())
                        .put("sex", sex.getSelectedItemPosition() == 0 ? "" : sex.getSelectedItem().toString())
                        .put("location", loc.getText().toString()).put("about", about.getText().toString());
                sp.edit().putString("pf_" + meKey, myProfile.toString()).apply();
                pub(P + "pf/" + meKey, myProfile, 1, true); pubPresence(); toast("Profile saved");
            } catch (Exception e) { }
        } });
    }

    // ---------- status ----------
    void statusDlg() {
        LinearLayout f = col();
        final Spinner s = new Spinner(this);
        s.setAdapter(new ArrayAdapter<String>(this, android.R.layout.simple_spinner_dropdown_item, STATUSES));
        s.setSelection(Math.max(0, Arrays.asList(STATUSES).indexOf(status)));
        final EditText m = field("Custom status message", false); m.setText(smsg);
        f.addView(s); f.addView(m, mar(lp(M, W, 0), 0, 8, 0, 0));
        xpAsk("My Status", f, "OK", new Runnable() { public void run() {
            status = STATUSES[s.getSelectedItemPosition()]; smsg = m.getText().toString().trim();
            sp.edit().putString("st_" + meKey, status).putString("sm_" + meKey, smsg).apply();
            if (friendsView != null && showing(friendsView)) showFriends();
            pubPresence(); refreshUsers(); updateStatusBarTime();
        } });
    }

    // ---------- buddies ----------
    // ---------- FRIENDS (Yahoo! Messenger main window) ----------
    LinearLayout friendsList; TextView fStatus, fName, fGroupHdr; EditText fSearch; ImageView fAvatar;

    void leaveRoom() {
        if (!room.isEmpty()) {
            final String old = room; final Mqtt m = mq;
            if (m != null) new Thread(new Runnable() { public void run() { try { m.unsubscribe(P + "r/" + roomKey(old) + "/m"); m.unsubscribe(P + "r/" + roomKey(old) + "/c"); m.unsubscribe(P + "r/" + roomKey(old) + "/i"); } catch (Exception e) { } } }).start();
            room = ""; pubPresence();
            chatLog.setText(""); appendWelcome();
        }
        showFriends();
    }

    void showFriends() {
        if (friendsView == null) buildFriends();
        fName.setText(me);
        String st = status == null || status.isEmpty() ? "Available" : status;
        String msg = smsg == null ? "" : smsg;
        fStatus.setText((msg.isEmpty() ? (st.equals("Available") ? "I'm Available" : st) : msg) + "  ▾");
        show(friendsView); refreshMyFace();
        renderFriends(); fetchBuddyPics();
    }

    void buildFriends() {
        LinearLayout win = col(); win.setBackgroundColor(0xFFFFFFFF);
        TextView[] t = new TextView[1];
        win.addView(titleBar("Yazak! Messenger", t, new View.OnClickListener() { public void onClick(View v) { confirmExit(); } }));
        LinearLayout menu = row(); menu.setPadding(dp(2), dp(2), dp(2), dp(2)); menu.setBackgroundColor(0xFFF4F3EE);
        menu.addView(menuText("Messenger", new View.OnClickListener() { public void onClick(View v) {
            PopupMenu pm = new PopupMenu(MainActivity.this, v); Menu m = pm.getMenu();
            m.add("My Status..."); m.add("My Profile..."); m.add("Preferences..."); m.add("Log Out"); m.add("Exit");
            pm.setOnMenuItemClickListener(new PopupMenu.OnMenuItemClickListener() { public boolean onMenuItemClick(MenuItem mi) { menuPick(mi.getTitle().toString()); return true; } }); pm.show(); } }));
        menu.addView(menuText("Contacts", new View.OnClickListener() { public void onClick(View v) {
            PopupMenu pm = new PopupMenu(MainActivity.this, v); Menu m = pm.getMenu();
            m.add("Add Buddy..."); m.add("Find a Friend..."); m.add("View Profile of..."); m.add("Ignore List");
            pm.setOnMenuItemClickListener(new PopupMenu.OnMenuItemClickListener() { public boolean onMenuItemClick(MenuItem mi) { menuPick(mi.getTitle().toString()); return true; } }); pm.show(); } }));
        menu.addView(menuText("Actions", new View.OnClickListener() { public void onClick(View v) {
            PopupMenu pm = new PopupMenu(MainActivity.this, v); Menu m = pm.getMenu();
            m.add("Send PM to..."); m.add("Join a Chat Room"); m.add("Join my last room"); m.add("Create Room..."); m.add("Who's Online");
            pm.setOnMenuItemClickListener(new PopupMenu.OnMenuItemClickListener() { public boolean onMenuItemClick(MenuItem mi) { menuPick(mi.getTitle().toString()); return true; } }); pm.show(); } }));
        menu.addView(menuText("Help", new View.OnClickListener() { public void onClick(View v) { menuPick("Commands"); } }));
        win.addView(menu);

        // header: avatar, name, status
        LinearLayout hdr = row(); hdr.setPadding(dp(10), dp(10), dp(10), dp(10));
        hdr.setBackground(grad(new int[]{0xFFFFFFFF, 0xFFF1ECF7}, 0, 0, 0));
        fAvatar = new ImageView(this); Bitmap myPic = picOf(myProfile); fAvatar.setImageBitmap(myPic != null ? myPic : Smileys.get(":)", dp(52))); fAvatar.setScaleType(ImageView.ScaleType.CENTER_CROP);
        GradientDrawable ab = new GradientDrawable(); ab.setColor(0xFFFFFFFF); ab.setCornerRadius(dp(6)); ab.setStroke(dp(2), 0xFFFFD84A);
        fAvatar.setBackground(ab); fAvatar.setPadding(dp(4), dp(4), dp(4), dp(4));
        fAvatar.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { myProfileDlg(); } });
        hdr.addView(fAvatar, lp(dp(62), dp(62), 0));
        LinearLayout nc = col(); nc.setPadding(dp(10), 0, 0, 0);
        fName = label("", 17, 0xFF222222); fName.setTypeface(Typeface.DEFAULT_BOLD); nc.addView(fName);
        fStatus = label("I'm Available  ▾", 13, 0xFF555555); fStatus.setPadding(0, dp(3), 0, 0);
        fStatus.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { statusDlg(); } });
        nc.addView(fStatus);
        hdr.addView(nc, lp(0, W, 1));
        win.addView(hdr);

        // search
        fSearch = field("Find a contact...", false);
        fSearch.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence a, int b, int c, int d) { }
            public void onTextChanged(CharSequence a, int b, int c, int d) { renderFriends(); }
            public void afterTextChanged(android.text.Editable e) { } });
        LinearLayout sr = row(); sr.setPadding(dp(6), dp(6), dp(6), dp(6)); sr.setBackgroundColor(0xFFF4F0FA);
        sr.addView(fSearch, lp(0, W, 1));
        win.addView(sr);

        ScrollView sv = new ScrollView(this);
        friendsList = col(); sv.addView(friendsList);
        win.addView(sv, lp(M, 0, 1));

        // bottom bar
        LinearLayout bb = row(); bb.setPadding(dp(4), dp(5), dp(4), dp(5)); bb.setBackground(grad(new int[]{0xFFF3ECFB, 0xFFDCCDEF}, 0, 0, 0));
        String[] bs = {"Send IM", "Add Contact", "Chat Rooms"};
        for (final String b : bs) {
            TextView bt = label(b, 13, 0xFF3A1060); bt.setGravity(Gravity.CENTER); bt.setTypeface(Typeface.DEFAULT_BOLD); bt.setClickable(true);
            bt.setBackground(b.equals("Chat Rooms") ? grad(new int[]{0xFFFFF4B0, 0xFFFFD84A, 0xFFFFC107}, 14, 1, 0xFFB98A00) : grad(new int[]{0xFFFFFFFF, 0xFFF1EAFA, 0xFFDCCDEF}, 14, 1, 0xFF9C88BD));
            bt.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                if (b.equals("Send IM")) menuPick("Send PM to...");
                else if (b.equals("Add Contact")) menuPick("Add Buddy...");
                else showRooms();
            } });
            bb.addView(bt, mar(lp(0, dp(38), 1), 2, 0, 2, 0));
        }
        win.addView(bb);
        friendsView = win;
    }

    View friendRow(final String n, boolean on, JSONObject j) {
        LinearLayout r = row(); r.setPadding(dp(14), dp(8), dp(10), dp(8)); r.setClickable(true);
        StateListDrawable sd = new StateListDrawable(); sd.addState(new int[]{android.R.attr.state_pressed}, new ColorDrawable(0xFFEDE4F7)); sd.addState(new int[]{}, new ColorDrawable(0xFFFFFFFF)); r.setBackground(sd);
        ImageView ic = new ImageView(this);
        String st = on && j != null ? j.optString("st") : "";
        Bitmap bp = picCache.get(n.toLowerCase(Locale.ROOT));
        if (!on) ic.setImageBitmap(offlineFace(dp(26)));
        else if (bp != null) ic.setImageBitmap(bp);
        else ic.setImageDrawable(emoDrawable(st.equals("Busy") ? ":-&" : st.equals("Away") || st.equals("Idle") ? "I-)" : ":)", dp(26), false));
        ic.setScaleType(ImageView.ScaleType.FIT_CENTER);
        r.addView(ic, lp(dp(28), dp(28), 0));
        LinearLayout c = col(); c.setPadding(dp(10), 0, 0, 0);
        TextView nm = label(n, 15, on ? 0xFF000000 : 0xFF999999); if (on) nm.setTypeface(Typeface.DEFAULT_BOLD); c.addView(nm);
        if (on && j != null) {
            String msg = j.optString("msg"); String rm = j.optString("room");
            String line = (msg.isEmpty() ? st : msg) + (rm.isEmpty() ? "" : "  ·  in " + rm);
            c.addView(label(line, 12, 0xFF6A1FA8));
        }
        r.addView(c, lp(0, W, 1));
        if (unreadPm.contains(n)) r.addView(label("✉", 18, 0xFFCC0000));
        r.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { openPm(n); } });
        r.setOnLongClickListener(new View.OnLongClickListener() { public boolean onLongClick(View v) { buddyOpts(n); return true; } });
        return r;
    }

    TextView groupHdr(String t) {
        TextView h = label("▾  " + t, 13.5f, 0xFF4B0F80); h.setTypeface(Typeface.DEFAULT_BOLD); h.setPadding(dp(8), dp(6), dp(8), dp(6));
        h.setBackground(grad(new int[]{0xFFF3ECFB, 0xFFE6DAF5}, 0, 0, 0)); return h;
    }

    void renderFriends() {
        if (friendsList == null || friendsView == null || !showing(friendsView)) return;
        friendsList.removeAllViews();
        String q = fSearch.getText().toString().trim().toLowerCase(Locale.ROOT);
        List<String> on = new ArrayList<>(), off = new ArrayList<>();
        for (String b : buddies) { if (!q.isEmpty() && !b.toLowerCase(Locale.ROOT).contains(q)) continue; (isOnline(b) ? on : off).add(b); }
        friendsList.addView(groupHdr("Friends (" + on.size() + "/" + (on.size() + off.size()) + ")"));
        for (String b : on) friendsList.addView(friendRow(b, true, presence.get(b.toLowerCase(Locale.ROOT))));
        for (String b : off) friendsList.addView(friendRow(b, false, null));
        if (buddies.isEmpty()) {
            TextView e = label("No friends yet.\nTap “Add Contact” to add a Yazak! ID, or long-press someone in a chat room.", 13, 0xFF777777);
            e.setGravity(Gravity.CENTER); e.setPadding(dp(16), dp(24), dp(16), dp(24)); friendsList.addView(e, lp(M, W, 0));
        }
        if (!pendingReq.isEmpty() && q.isEmpty()) {
            friendsList.addView(groupHdr("Pending requests (" + pendingReq.size() + ")"));
            for (String b : pendingReq) friendsList.addView(friendRow(b, false, null));
        }
        // online now (not in friends)
        List<String> others = new ArrayList<>();
        for (JSONObject j : presence.values()) { String n = j.optString("n"); if (n.isEmpty() || n.equalsIgnoreCase(me) || buddies.contains(n) || !fresh(j) || j.optString("st").equals("Invisible")) continue; if (!q.isEmpty() && !n.toLowerCase(Locale.ROOT).contains(q)) continue; others.add(n); }
        if (q.isEmpty()) others.clear(); // non-friends only appear when searched
        if (!others.isEmpty()) {
            friendsList.addView(groupHdr("Search results (" + others.size() + ")"));
            for (String n : others) friendsList.addView(friendRow(n, true, presence.get(n.toLowerCase(Locale.ROOT))));
        }
    }

    void showBuddies() {
        buddyDlg = xpDialog("Buddies - " + me);
        LinearLayout body = (LinearLayout) buddyDlg.findViewById(1);
        ListView lv = new ListView(this); lv.setBackground(sunken());
        buddyAd = new ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, buddyRows) {
            public View getView(int p, View c, ViewGroup g) {
                TextView v = c instanceof TextView ? (TextView) c : new TextView(MainActivity.this);
                String n = buddyRows.get(p); JSONObject j = presence.get(n.toLowerCase(Locale.ROOT)); boolean on = isOnline(n);
                SpannableStringBuilder sb = new SpannableStringBuilder(on ? (j.optString("st").equals("Available") ? "🙂 " : "😶 ") : "💤 ");
                int s = sb.length(); sb.append(n); sb.setSpan(new ForegroundColorSpan(on ? 0xFF000000 : 0xFF999999), s, sb.length(), 0);
                if (on) sb.setSpan(new StyleSpan(Typeface.BOLD), s, sb.length(), 0);
                if (on) { String st = j.optString("st"); String msg = j.optString("msg"); appendC(sb, "\n    " + (msg.isEmpty() ? st : msg) + (j.optString("room").isEmpty() ? "" : "  · " + j.optString("room")), 0xFF666666); }
                if (unreadPm.contains(n)) appendC(sb, "  ✉", 0xFFCC0000);
                v.setText(sb); v.setTextSize(14); v.setPadding(dp(8), dp(7), dp(8), dp(7)); v.setTextColor(0xFF000000);
                return v;
            }
        };
        lv.setAdapter(buddyAd);
        lv.setOnItemClickListener(new AdapterView.OnItemClickListener() { public void onItemClick(AdapterView<?> a, View v, int p, long id) { openPm(buddyRows.get(p)); buddyDlg.dismiss(); } });
        lv.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() { public boolean onItemLongClick(AdapterView<?> a, View v, int p, long id) { buddyOpts(buddyRows.get(p)); return true; } });
        body.addView(lv, lp(M, dp(320), 0));
        LinearLayout r = row(); r.setPadding(0, dp(6), 0, 0);
        String[] bs = {"Profile", "PM", "Add Bud", "Remove", "Status"};
        for (final String b : bs) r.addView(xpBtn(b, new View.OnClickListener() { public void onClick(View v) {
            if (b.equals("Add Bud")) prompt("Add Buddy", "Yazak ID", "", new Cb() { public void ok(String s) { if (s.matches("[A-Za-z0-9_.\\-]{3,20}")) addBuddy(s); } });
            else if (b.equals("Status")) statusDlg();
            else if (b.equals("PM")) prompt("Send PM", "Yazak ID", "", new Cb() { public void ok(String s) { if (!s.isEmpty()) { buddyDlg.dismiss(); openPm(s); } } });
            else if (b.equals("Profile")) prompt("View Profile", "Yazak ID", "", new Cb() { public void ok(String s) { if (!s.isEmpty()) viewProfile(s); } });
            else if (b.equals("Remove")) toast("Long-press a buddy to remove");
        } }), mar(lp(0, W, 1), 0, 0, 3, 0));
        body.addView(r);
        refreshBuddies();
        buddyDlg.show();
    }

    void buddyOpts(final String n) {
        new AlertDialog.Builder(this).setTitle(n).setItems(new String[]{"PM", "View Profile", "Remove Buddy"}, new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) {
            if (w == 0) { if (buddyDlg != null) buddyDlg.dismiss(); openPm(n); }
            else if (w == 1) viewProfile(n);
            else { buddies.remove(n); saveBuddies(); refreshBuddies(); }
        } }).show();
    }

    void refreshBuddies() {
        buddyRows.clear(); List<String> on = new ArrayList<>(), off = new ArrayList<>();
        for (String b : buddies) (isOnline(b) ? on : off).add(b);
        buddyRows.addAll(on); buddyRows.addAll(off);
        if (buddyAd != null) buddyAd.notifyDataSetChanged();
        renderFriends();
    }

    // ---------- PM ----------
    TextView pmName; long lastBuzz; ImageView pmPeerPic, pmMyPic;
    final Map<String, Bitmap> picCache = new HashMap<>();
    Bitmap offlineFace(int sz) {
        Bitmap b = Bitmap.createBitmap(sz, sz, Bitmap.Config.ARGB_8888); Canvas c = new Canvas(b);
        android.graphics.Paint pt = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        float r = sz * .46f, cx = sz / 2f;
        pt.setShader(new RadialGradient(cx - r * .3f, cx - r * .35f, r * 1.3f, 0xFFF4F4F4, 0xFFA9A9A9, Shader.TileMode.CLAMP));
        c.drawCircle(cx, cx, r, pt); pt.setShader(null);
        pt.setStyle(android.graphics.Paint.Style.STROKE); pt.setColor(0xFF8A8A8A); pt.setStrokeWidth(Math.max(1f, sz * .04f)); c.drawCircle(cx, cx, r, pt);
        pt.setColor(0xFF6E6E6E); pt.setStrokeWidth(Math.max(1.2f, sz * .06f)); pt.setStrokeCap(android.graphics.Paint.Cap.ROUND);
        c.drawLine(sz * .30f, sz * .42f, sz * .43f, sz * .42f, pt); c.drawLine(sz * .57f, sz * .42f, sz * .70f, sz * .42f, pt);
        c.drawLine(sz * .40f, sz * .66f, sz * .60f, sz * .66f, pt);
        return b;
    }
    long lastPicFetch;
    void fetchBuddyPics() {
        if (mq == null || buddies.isEmpty() || System.currentTimeMillis() - lastPicFetch < 60000) return;
        lastPicFetch = System.currentTimeMillis();
        final List<String> ks = new ArrayList<>(); for (String b : buddies) ks.add(b.toLowerCase(Locale.ROOT));
        new Thread(new Runnable() { public void run() {
            final Map<String, Bitmap> got = new HashMap<>();
            try {
                Mqtt tmp = new Mqtt(new Mqtt.Listener() {
                    public void onMessage(String t, byte[] p, boolean r) { try { Bitmap b = picOf(new JSONObject(new String(p, "UTF-8"))); if (b != null) synchronized (got) { got.put(t.substring(t.lastIndexOf('/') + 1), b); } } catch (Exception e) { } }
                    public void onLost(String w) { }
                });
                connectSrv(tmp, activeSrv, "yzk1v_" + Long.toHexString(new Random().nextLong()), true, null, null);
                for (String k : ks) tmp.subscribe(P + "pf/" + k, 0);
                Thread.sleep(3000); tmp.disconnect();
            } catch (Exception e) { }
            ui.post(new Runnable() { public void run() { synchronized (got) { picCache.putAll(got); } renderFriends(); } });
        } }).start();
    }
    void buddyPopup(String n, boolean on) {
        LinearLayout v = row(); v.setPadding(dp(10), dp(8), dp(14), dp(8));
        v.setBackground(grad(new int[]{0xFFFFFFFF, 0xFFF1ECF7}, 6, 1, 0xFF8E6BB8));
        ImageView ic = new ImageView(this); Bitmap bp = picCache.get(n.toLowerCase(Locale.ROOT));
        if (!on) ic.setImageBitmap(offlineFace(dp(24))); else if (bp != null) ic.setImageBitmap(bp); else ic.setImageDrawable(emoDrawable(":)", dp(24), false));
        v.addView(ic, lp(dp(26), dp(26), 0));
        TextView t = label(n + " is now " + (on ? "online" : "offline"), 14, 0xFF000000); t.setPadding(dp(8), 0, 0, 0); v.addView(t);
        Toast tt = new Toast(this); tt.setView(v); tt.setDuration(Toast.LENGTH_SHORT); tt.setGravity(Gravity.BOTTOM | Gravity.RIGHT, dp(12), dp(60)); tt.show();
    }
    boolean invisible() { return "Invisible".equals(status); }
    void refreshMyFace() {
        Bitmap mine = picOf(myProfile);
        if (fAvatar != null) { if (invisible()) fAvatar.setImageBitmap(offlineFace(dp(52))); else if (mine != null) fAvatar.setImageBitmap(mine); else fAvatar.setImageBitmap(Smileys.get(":)", dp(52))); }
        if (pmMyPic != null) pmMyPic.setImageBitmap(invisible() ? offlineFace(dp(60)) : mine != null ? mine : blankAvatar(dp(60)));
    }
    String ver() { try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Exception e) { return "?"; } }
    static int[] vnum(String v) { String[] a = v.replaceAll("[^0-9.]", "").split("\\."); int[] o = new int[4]; for (int i = 0; i < a.length && i < 4; i++) try { o[i] = Integer.parseInt(a[i]); } catch (Exception e) { } return o; }
    static boolean newer(String a, String b) { int[] x = vnum(a), y = vnum(b); for (int i = 0; i < 4; i++) if (x[i] != y[i]) return x[i] > y[i]; return false; }
    void checkUpdate(final boolean manual) {
        if (manual) toast("Checking for updates...");
        new Thread(new Runnable() { public void run() {
            try {
                java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL("https://api.github.com/repos/076one/Yazak/releases/latest").openConnection();
                c.setConnectTimeout(8000); c.setReadTimeout(8000); c.setRequestProperty("Accept", "application/vnd.github+json");
                java.io.InputStream in = c.getInputStream(); java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream(); byte[] buf = new byte[8192]; int k; while ((k = in.read(buf)) > 0) bo.write(buf, 0, k); in.close();
                JSONObject j = new JSONObject(bo.toString("UTF-8"));
                final String tag = j.optString("tag_name"), notes = j.optString("body");
                String url = j.optString("html_url"); JSONArray as = j.optJSONArray("assets");
                if (as != null) for (int i = 0; i < as.length(); i++) if (as.getJSONObject(i).optString("name").endsWith(".apk")) url = as.getJSONObject(i).optString("browser_download_url");
                final String dl = url;
                ui.post(new Runnable() { public void run() {
                    if (!newer(tag, ver())) { if (manual) toast("You have the latest version (V" + ver() + ")."); return; }
                    new AlertDialog.Builder(MainActivity.this).setTitle("Yazak! " + tag + " is available")
                            .setMessage("You have V" + ver() + ".\n\n" + (notes.length() > 600 ? notes.substring(0, 600) + "..." : notes))
                            .setPositiveButton("Update now", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) { downloadUpdate(dl, tag); } })
                            .setNegativeButton("Later", null).show();
                } });
            } catch (final Exception e) { if (manual) ui.post(new Runnable() { public void run() { toast("Update check failed: " + e.getMessage()); } }); }
        } }).start();
    }
    void downloadUpdate(String url, String tag) {
        try {
            DownloadManager dm = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
            DownloadManager.Request rq = new DownloadManager.Request(android.net.Uri.parse(url));
            rq.setTitle("Yazak " + tag); rq.setMimeType("application/vnd.android.package-archive");
            rq.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            rq.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "Yazak-" + tag + ".apk");
            final long id = dm.enqueue(rq);
            toast("Downloading " + tag + "... tap the notification to install.");
            registerReceiver(new BroadcastReceiver() { public void onReceive(Context cx, Intent in) {
                if (in.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1) != id) return;
                try { unregisterReceiver(this); } catch (Exception e) { }
                try { android.net.Uri u = ((DownloadManager) getSystemService(DOWNLOAD_SERVICE)).getUriForDownloadedFile(id);
                    Intent it = new Intent(Intent.ACTION_VIEW); it.setDataAndType(u, "application/vnd.android.package-archive");
                    it.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK); startActivity(it);
                } catch (Exception e) { toast("Open Downloads and tap Yazak-" + "apk to install."); }
            } }, new IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE));
        } catch (Exception e) { startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url))); }
    }
    Bitmap blankAvatar(int sz) {
        Bitmap b = Bitmap.createBitmap(sz, sz, Bitmap.Config.ARGB_8888); Canvas c = new Canvas(b);
        android.graphics.Paint pt = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        pt.setColor(0xFFD6CFE0); c.drawRect(0, 0, sz, sz, pt);
        pt.setColor(0xFFFFFFFF);
        c.drawOval(new android.graphics.RectF(sz * .30f, sz * .26f, sz * .40f, sz * .44f), pt);
        c.drawOval(new android.graphics.RectF(sz * .60f, sz * .26f, sz * .70f, sz * .44f), pt);
        pt.setStyle(android.graphics.Paint.Style.STROKE); pt.setStrokeWidth(sz * .07f); pt.setStrokeCap(android.graphics.Paint.Cap.ROUND);
        c.drawArc(new android.graphics.RectF(sz * .24f, sz * .30f, sz * .76f, sz * .74f), 25, 130, false, pt);
        return b;
    }
    void setPmPics() {
        Bitmap mine = picOf(myProfile); refreshMyFace();
        final String n = pmWith; if (n == null) return;
        final String k = n.toLowerCase(Locale.ROOT);
        Bitmap c = picCache.get(k); pmPeerPic.setImageBitmap(c != null ? c : blankAvatar(dp(84)));
        if (n.equalsIgnoreCase(me)) { if (mine != null) pmPeerPic.setImageBitmap(mine); return; }
        if (mq == null) return;
        new Thread(new Runnable() { public void run() {
            final JSONObject[] got = {null};
            try {
                Mqtt tmp = new Mqtt(new Mqtt.Listener() {
                    public void onMessage(String t, byte[] p, boolean r) { try { got[0] = new JSONObject(new String(p, "UTF-8")); } catch (Exception e) { } }
                    public void onLost(String w) { }
                });
                connectSrv(tmp, activeSrv, "yzk1v_" + Long.toHexString(new Random().nextLong()), true, null, null);
                tmp.subscribe(P + "pf/" + k, 0);
                for (int i = 0; i < 25 && got[0] == null; i++) Thread.sleep(100);
                tmp.disconnect();
            } catch (Exception e) { }
            final Bitmap b = got[0] == null ? null : picOf(got[0]);
            if (b != null) ui.post(new Runnable() { public void run() { picCache.put(k, b); if (n.equals(pmWith)) pmPeerPic.setImageBitmap(b); } });
        } }).start();
    }
    TextView ymIco(String ic, String t, View.OnClickListener l) {
        TextView v = new TextView(this); v.setText(ic + "\n" + t); v.setTextColor(0xFFFFFFFF); v.setTextSize(11); v.setGravity(Gravity.CENTER);
        v.setPadding(dp(8), dp(2), dp(8), dp(2)); v.setClickable(true); v.setOnClickListener(l); return v;
    }
    TextView fmtBtn(String t, int style, View.OnClickListener l) {
        TextView v = xpBtn(t, l); v.setTextColor(0xFF333333); v.setTypeface(Typeface.SERIF, style); v.setPadding(dp(6), 0, dp(6), 0); return v;
    }
    void buildPm() {
        final int PUR = 0xFF6B2C91;
        LinearLayout win = col(); win.setBackgroundColor(PUR);
        TextView[] t = new TextView[1];
        win.addView(titleBar("Instant Message", t, new View.OnClickListener() { public void onClick(View v) { closePm(); } }));
        pmTitle = t[0];
        LinearLayout menu = row(); menu.setPadding(dp(4), dp(1), dp(4), dp(1));
        String[] ms = {"Conversation", "Edit", "View", "Actions", "Help"};
        for (final String mn : ms) {
            TextView mt = label(mn, 13, 0xFFFFFFFF); mt.setPadding(dp(7), dp(3), dp(7), dp(3)); mt.setClickable(true);
            mt.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                PopupMenu pm = new PopupMenu(MainActivity.this, v); Menu m = pm.getMenu();
                if (mn.equals("Conversation")) { m.add("Other PMs"); if (!room.isEmpty()) m.add(splitMode ? "Full Screen" : "Split with Room"); m.add("Back to Room"); m.add("Close"); }
                else if (mn.equals("Edit")) { m.add("Clear Window"); }
                else if (mn.equals("View")) { m.add("View Profile"); m.add("Font & Color..."); }
                else if (mn.equals("Actions")) { m.add("BUZZ!"); m.add("Add to Buddy List"); m.add("Ignore"); }
                else m.add("Commands");
                pm.setOnMenuItemClickListener(new PopupMenu.OnMenuItemClickListener() { public boolean onMenuItemClick(MenuItem mi) {
                    String a = mi.getTitle().toString();
                    if (a.equals("Other PMs")) pmSwitcher(); else if (a.equals("Split with Room")) { splitMode = true; show(pmView); } else if (a.equals("Full Screen")) { splitMode = false; show(pmView); scrollEnd(pmScroll, pmLog); } else if (a.equals("Back to Room") || a.equals("Close")) closePm();
                    else if (a.equals("Clear Window")) { if (pmWith != null) { pmLogs.put(pmWith, new SpannableStringBuilder()); pmLog.setText(""); clearHist(pmWith); } }
                    else if (a.equals("View Profile")) { if (pmWith != null) viewProfile(pmWith); }
                    else if (a.equals("Font & Color...")) colorPicker();
                    else if (a.equals("BUZZ!")) doBuzz();
                    else if (a.equals("Add to Buddy List")) { if (pmWith != null) addBuddy(pmWith); }
                    else if (a.equals("Ignore")) { if (pmWith != null) toggleIgnore(pmWith); }
                    else menuPick("Commands");
                    return true; } });
                pm.show(); } });
            menu.addView(mt);
        }
        win.addView(menu);
        View.OnClickListener soon = new View.OnClickListener() { public void onClick(View v) { toast("Coming in a later version"); } };
        LinearLayout tb = row(); tb.setPadding(dp(4), dp(2), dp(4), dp(2)); tb.setGravity(Gravity.CENTER_VERTICAL);
        tb.addView(ymIco("📹", "Video Call", soon)); tb.addView(ymIco("🎙", "Voice Call", soon));
        tb.addView(new View(this), lp(0, 1, 1));
        tb.addView(ymIco("🍃", "IMVironments", soon));
        tb.addView(ymIco("♟", "Activities", soon));
        tb.addView(ymIco("🖼", "Photos", soon));
        win.addView(tb);
        pmName = label("", 14, 0xFFFFFFFF); pmName.setTypeface(Typeface.DEFAULT_BOLD); pmName.setPadding(dp(8), dp(3), dp(8), dp(4));
        pmName.setClickable(true); pmName.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { if (pmWith != null) viewProfile(pmWith); } });
        win.addView(pmName);
        LinearLayout body = col(); body.setBackgroundColor(0xFFF2EDF7);
        pmScroll = new ScrollView(this); pmScroll.setBackgroundColor(0xFFFFFFFF);
        pmLog = new TextView(this); pmLog.setTextSize(fsize); pmLog.setTextColor(0xFF000000); pmLog.setPadding(dp(8), dp(6), dp(8), dp(6)); pmLog.setTextIsSelectable(true);
        pmScroll.addView(pmLog);
        body.addView(pmScroll, lp(M, 0, 1));
        pmTyping = label(" ", 11, 0xFF666666); pmTyping.setPadding(dp(8), dp(1), 0, dp(1)); pmTyping.setBackgroundColor(0xFFFFFFFF); body.addView(pmTyping);
        // format bar: B I U, color, font, size
        LinearLayout fb = row(); fb.setPadding(dp(4), dp(3), dp(4), dp(3)); fb.setGravity(Gravity.CENTER_VERTICAL); fb.setBackgroundColor(0xFFEDE7F3);
        fb.addView(fmtBtn("B", Typeface.BOLD, new View.OnClickListener() { public void onClick(View v) { bold = !bold; toast(bold ? "Bold on" : "Bold off"); } }), mar(lp(W, dp(26), 0), 0, 0, 3, 0));
        fb.addView(fmtBtn("I", Typeface.ITALIC, new View.OnClickListener() { public void onClick(View v) { italic = !italic; toast(italic ? "Italic on" : "Italic off"); } }), mar(lp(W, dp(26), 0), 0, 0, 3, 0));
        TextView ub = fmtBtn("U", Typeface.NORMAL, new View.OnClickListener() { public void onClick(View v) { underline = !underline; toast(underline ? "Underline on" : "Underline off"); } });
        ub.setPaintFlags(ub.getPaintFlags() | android.graphics.Paint.UNDERLINE_TEXT_FLAG); fb.addView(ub, mar(lp(W, dp(26), 0), 0, 0, 3, 0));
        fb.addView(fmtBtn("🎨", Typeface.NORMAL, new View.OnClickListener() { public void onClick(View v) { colorPicker(); } }), mar(lp(W, dp(26), 0), 0, 0, 3, 0));
        TextView font = label("Arial  ▾", 12, 0xFF000000); font.setBackground(sunken()); font.setPadding(dp(6), dp(3), dp(6), dp(3));
        font.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { colorPicker(); } });
        fb.addView(font, mar(lp(0, W, 1), 0, 0, 3, 0));
        TextView sz = label((int) fsize + " ▾", 12, 0xFF000000); sz.setBackground(sunken()); sz.setPadding(dp(6), dp(3), dp(6), dp(3));
        sz.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { colorPicker(); } });
        fb.addView(sz);
        body.addView(fb);
        // icon bar: smiley, BUZZ, T, attach
        LinearLayout ftb = row(); ftb.setPadding(dp(4), dp(2), dp(4), dp(2)); ftb.setGravity(Gravity.CENTER_VERTICAL); ftb.setBackgroundColor(0xFFEDE7F3);
        TextView psm = fmtBtn("", Typeface.NORMAL, new View.OnClickListener() { public void onClick(View v) { smileyPicker(pmInput); } }); psm.setText(smilify(":) ▾"));
        psm.setBackground(null); ftb.addView(psm, mar(lp(W, dp(30), 0), 0, 0, 4, 0));
        TextView buzz = label("BUZZ!", 13, 0xFFCC0000); buzz.setTypeface(Typeface.DEFAULT_BOLD); buzz.setPadding(dp(8), dp(4), dp(8), dp(4)); buzz.setClickable(true);
        buzz.setBackground(grad(new int[]{0xFFFFFFFF, 0xFFFFE7E7}, 4, 1, 0xFFCC6666));
        buzz.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { doBuzz(); } });
        ftb.addView(buzz, mar(lp(W, W, 0), 0, 0, 6, 0));
        TextView tt = label("T", 18, 0xFF555555); tt.setTypeface(Typeface.SERIF, Typeface.BOLD); tt.setPadding(dp(8), 0, dp(8), 0); tt.setClickable(true);
        tt.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { colorPicker(); } }); ftb.addView(tt);
        ftb.addView(new View(this), lp(0, 1, 1));
        TextView op = label("👤", 16, 0xFF555555); op.setPadding(dp(8), 0, dp(4), 0); op.setClickable(true);
        op.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { if (pmWith != null) viewProfile(pmWith); } }); ftb.addView(op);
        body.addView(ftb);
        LinearLayout inRow = row(); inRow.setPadding(dp(4), dp(3), dp(4), dp(5)); inRow.setBackgroundColor(0xFFF2EDF7);
        pmInput = new EditText(this); pmInput.setBackground(sunken()); pmInput.setTextColor(0xFF000000); pmInput.setTextSize(15);
        pmInput.setPadding(dp(6), dp(6), dp(6), dp(6)); pmInput.setMinLines(2); pmInput.setMaxLines(4); pmInput.setGravity(Gravity.TOP);
        pmInput.setImeOptions(EditorInfo.IME_ACTION_SEND); pmInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        pmInput.setOnEditorActionListener(new TextView.OnEditorActionListener() { public boolean onEditorAction(TextView v, int a, KeyEvent e) { if (a == EditorInfo.IME_ACTION_SEND) { sendPmFromInput(); return true; } return false; } });
        pmInput.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) {
                if (pmWith != null && s.length() > 0 && System.currentTimeMillis() - lastTypingSent > 4000) {
                    lastTypingSent = System.currentTimeMillis();
                    try { pub(P + "p/" + pmWith.toLowerCase(Locale.ROOT), new JSONObject().put("t", "typing").put("from", me), 0, false); } catch (Exception e) { }
                }
            }
            public void afterTextChanged(Editable e) { }
        });
        inRow.addView(pmInput, lp(0, W, 1));
        TextView send = label("Send", 14, 0xFF3A1060); send.setGravity(Gravity.CENTER); send.setClickable(true);
        send.setBackground(grad(new int[]{0xFFFFFFFF, 0xFFE9DDF6, 0xFFD3C0EC}, 4, 1, 0xFF8E6BB8));
        send.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { sendPmFromInput(); } });
        inRow.addView(send, mar(lp(dp(66), M, 0), 4, 0, 0, 0));
        body.addView(inRow);
        LinearLayout split = row(); split.setGravity(Gravity.TOP);
        split.addView(body, lp(0, M, 1));
        LinearLayout side = col(); side.setBackgroundColor(0xFFE4DDEC); side.setPadding(dp(4), dp(4), dp(4), dp(4)); side.setGravity(Gravity.CENTER_HORIZONTAL);
        pmPeerPic = new ImageView(this); pmPeerPic.setScaleType(ImageView.ScaleType.CENTER_CROP); pmPeerPic.setImageBitmap(blankAvatar(dp(84)));
        pmPeerPic.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { if (pmWith != null) viewProfile(pmWith); } });
        side.addView(pmPeerPic, lp(dp(84), dp(84), 0));
        side.addView(new View(this), lp(1, 0, 1));
        pmMyPic = new ImageView(this); pmMyPic.setScaleType(ImageView.ScaleType.CENTER_CROP);
        pmMyPic.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { myProfileDlg(); } });
        side.addView(pmMyPic, lp(dp(60), dp(60), 0));
        split.addView(side, mar(lp(dp(92), M, 0), 3, 0, 0, 0));
        win.addView(split, mar(lp(M, 0, 1), 4, 0, 4, 4));
        pmView = win;
    }

    void doBuzz() {
        if (pmWith == null) return;
        if (System.currentTimeMillis() - lastBuzz < 3000) { toast("Wait a moment before buzzing again"); return; }
        lastBuzz = System.currentTimeMillis();
        sendPm("BUZZ!!!", true);
        buzzFx(pmView);
    }

    void buzzFx(View v) {
        playBuzz();
        try { ((Vibrator) getSystemService(VIBRATOR_SERVICE)).vibrate(new long[]{0, 200, 100, 200, 100, 300}, -1); } catch (Exception e) { }
        shake(v);
    }

    void playBuzz() { ymSound(R.raw.ym_buzz); }

    void openPm(String n) {
        for (String k : pmLogs.keySet()) if (k.equalsIgnoreCase(n)) n = k;
        pmWith = n; unreadPm.remove(n);
        if (!pmLogs.containsKey(n)) pmLogs.put(n, loadHist(n));
        pmTitle.setText(n + " - Instant Message" + (isOnline(n) ? "" : "  (offline)"));
        pmName.setText((isOnline(n) ? "🟡 " : "⚪ ") + n);
        pmLog.setText(pmLogs.get(n)); pmTyping.setText(isOnline(n) ? " " : n + " is offline — messages will be delivered when they sign in.");
        show(pmView); setPmPics();
        scrollEnd(pmScroll, pmLog);
        updatePmBadge();
    }

    void closePm() { splitMode = false; pmWith = null; if (room.isEmpty()) showFriends(); else show(chatView); updatePmBadge(); }

    void pmSwitcher() {
        final List<String> names = new ArrayList<>(pmLogs.keySet());
        if (names.isEmpty()) { toast("No other PMs"); return; }
        String[] arr = new String[names.size()];
        for (int i = 0; i < arr.length; i++) arr[i] = names.get(i) + (unreadPm.contains(names.get(i)) ? "  ✉ new" : "");
        new AlertDialog.Builder(this).setTitle("Open PMs").setItems(arr, new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) { openPm(names.get(w)); } }).show();
    }

    void sendPmFromInput() {
        String t = pmInput.getText().toString().trim(); if (t.isEmpty()) return;
        sendPm(t, false); pmInput.setText("");
    }

    void sendPm(String t, boolean buzz) {
        if (pmWith == null) return;
        if (pmWith.equalsIgnoreCase(me)) { addPmLine(pmWith, me, t, myStyle(), buzz, 0); return; }
        if (!online) { toast("Not connected"); return; }
        try {
            JSONObject j = new JSONObject().put("t", "pm").put("from", me).put("text", t).put("style", myStyle()).put("buzz", buzz).put("ts", System.currentTimeMillis() / 1000);
            pub(P + "p/" + pmWith.toLowerCase(Locale.ROOT), j, 1, false);
            addPmLine(pmWith, me, t, myStyle(), buzz, 0);
        } catch (Exception e) { }
    }

    java.io.File histFile(String with) {
        java.io.File d = new java.io.File(getFilesDir(), "hist/" + me.toLowerCase(Locale.ROOT)); d.mkdirs();
        return new java.io.File(d, with.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_.\\-]", "_") + ".jsonl");
    }
    void saveHist(String with, String from, String text, JSONObject st, boolean buzz, long ts) {
        try {
            JSONObject j = new JSONObject().put("w", with).put("f", from).put("x", text).put("b", buzz).put("ts", ts > 0 ? ts : System.currentTimeMillis() / 1000);
            if (st != null) j.put("s", st);
            java.io.FileOutputStream o = new java.io.FileOutputStream(histFile(with), true);
            o.write((j.toString() + "\n").getBytes("UTF-8")); o.close();
        } catch (Exception e) { }
    }
    SpannableStringBuilder loadHist(String with) {
        SpannableStringBuilder log = new SpannableStringBuilder();
        try {
            java.io.File f = histFile(with); if (!f.exists()) return log;
            List<String> lines = new ArrayList<>();
            java.io.BufferedReader r = new java.io.BufferedReader(new java.io.InputStreamReader(new java.io.FileInputStream(f), "UTF-8"));
            String l; while ((l = r.readLine()) != null) if (l.trim().length() > 0) lines.add(l); r.close();
            int from = Math.max(0, lines.size() - 400);
            if (lines.size() > 600) { StringBuilder keep = new StringBuilder(); for (int i = from; i < lines.size(); i++) keep.append(lines.get(i)).append("\n"); java.io.FileOutputStream o = new java.io.FileOutputStream(f, false); o.write(keep.toString().getBytes("UTF-8")); o.close(); }
            for (int i = from; i < lines.size(); i++) {
                JSONObject j = new JSONObject(lines.get(i));
                log.append(pmLineText(j.optString("f"), j.optString("x"), j.optJSONObject("s"), j.optBoolean("b"), j.optLong("ts"), true));
            }
        } catch (Exception e) { }
        return log;
    }
    void loadAllHist() {
        try {
            java.io.File d = new java.io.File(getFilesDir(), "hist/" + me.toLowerCase(Locale.ROOT));
            java.io.File[] fs = d.listFiles(); if (fs == null) return;
            for (java.io.File f : fs) {
                String first = null;
                java.io.BufferedReader r = new java.io.BufferedReader(new java.io.InputStreamReader(new java.io.FileInputStream(f), "UTF-8"));
                first = r.readLine(); r.close();
                if (first == null) continue;
                String w = new JSONObject(first).optString("w"); if (w.isEmpty()) continue;
                if (pmKey(w) == null) pmLogs.put(w, loadHist(w));
            }
        } catch (Exception e) { }
    }
    String pmKey(String n) { for (String k : pmLogs.keySet()) if (k.equalsIgnoreCase(n)) return k; return null; }
    void clearHist(String with) { try { histFile(with).delete(); } catch (Exception e) { } }

    void addPmLine(String with, String from, String text, JSONObject st, boolean buzz, long ts) {
        String ek = pmKey(with); if (ek != null) with = ek;
        SpannableStringBuilder log = pmLogs.get(with);
        if (log == null) { log = loadHist(with); pmLogs.put(with, log); }
        saveHist(with, from, text, st, buzz, ts);
        log.append(pmLineText(from, text, st, buzz, ts, false));
        if (with.equals(pmWith) && showing(pmView)) {
            pmLog.setText(log);
            scrollEnd(pmScroll, pmLog);
        }
    }

    SpannableStringBuilder pmLineText(String from, String text, JSONObject st, boolean buzz, long ts, boolean old) {
        SpannableStringBuilder sb = new SpannableStringBuilder();
        if (old && ts > 0) {
            appendC(sb, "[" + android.text.format.DateFormat.format("MMM d HH:mm", ts * 1000) + "] ", 0xFF888888);
        } else
        if (ts > 0 && System.currentTimeMillis() / 1000 - ts > 120) {
            appendC(sb, "[" + android.text.format.DateFormat.format("MMM d HH:mm", ts * 1000) + "] ", 0xFF888888);
        }
        if (buzz) { int s = sb.length(); sb.append("BUZZ!!!"); sb.setSpan(new ForegroundColorSpan(0xFFCC0000), s, sb.length(), 0); sb.setSpan(new StyleSpan(Typeface.BOLD), s, sb.length(), 0); }
        else {
            int s = sb.length(); sb.append(from).append(": ");
            sb.setSpan(new StyleSpan(Typeface.BOLD), s, sb.length(), 0);
            sb.setSpan(new ForegroundColorSpan(from.equalsIgnoreCase(me) ? 0xFF6A1FA8 : 0xFF000000), s, sb.length(), 0);
            sb.append(styled(text, st));
        }
        sb.append("\n");
        return sb;
    }

    void incomingPm(JSONObject j) {
        String t = j.optString("t", "pm"); final String from = j.optString("from");
        if (from.isEmpty() || from.equalsIgnoreCase(me) || ignored.contains(from)) return;
        if (t.equals("typing")) {
            if (from.equalsIgnoreCase(pmWith)) { pmTyping.setText(from + " is typing..."); ui.removeCallbacks(clearTyping); ui.postDelayed(clearTyping, 5000); }
            return;
        }
        if (t.equals("breq")) {
            if (containsIgnoreCase(new ArrayList<String>(buddies), from) || pendKey(from) != null) { acceptFriend(from); sendCtl(from, "bacc"); return; }
            ymSound(R.raw.ym_message);
            new AlertDialog.Builder(this).setTitle("Friend Request").setMessage(from + " wants to add you to their Friends list.")
                .setPositiveButton("Accept", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) { acceptFriend(from); sendCtl(from, "bacc"); toast(from + " is now your friend"); } })
                .setNegativeButton("Decline", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) { sendCtl(from, "bdec"); } })
                .setCancelable(false).show();
            return;
        }
        if (t.equals("bacc")) { if (pendKey(from) != null) { acceptFriend(from); ymSound(R.raw.ym_message); sysLine(from + " accepted your friend request.", 0xFF008000); toast(from + " accepted your friend request"); } return; }
        if (t.equals("bdec")) { String k = pendKey(from); if (k != null) { pendingReq.remove(k); savePending(); refreshBuddies(); toast(from + " declined your friend request"); } return; }
        if (!pmOn && !buddies.contains(from)) return;
        String with = from; for (String k : pmLogs.keySet()) if (k.equalsIgnoreCase(from)) with = k;
        addPmLine(with, from, j.optString("text"), j.optJSONObject("style"), j.optBoolean("buzz"), j.optLong("ts"));
        pmTyping.setText(" ");
        boolean viewing = with.equals(pmWith) && showing(pmView);
        if (j.optBoolean("buzz")) {
            buzzFx(viewing ? pmView : root.getChildAt(0));
        } else ymSound(R.raw.ym_message);
        if (!viewing) {
            unreadPm.add(with); updatePmBadge();
            final String w = with;
            sysLine("✉ PM from " + from + ": " + smilify(j.optString("text")), 0xFFCC6600);
            Toast tt = Toast.makeText(this, "PM from " + from, Toast.LENGTH_SHORT); tt.show();
        }
        refreshBuddies();
    }

    Runnable clearTyping = new Runnable() { public void run() { pmTyping.setText(" "); } };

    void updatePmBadge() {
        if (unreadPm.isEmpty()) updateStatusBarTime();
        else setStatusBar("✉ " + unreadPm.size() + " unread PM(s) - tap PM: " + TextUtils.join(", ", unreadPm));
    }

    void shake(View v) {
        final java.util.Random rnd = new java.util.Random();
        for (int i = 0; i < 20; i++) {
            final boolean last = i == 19;
            ui.postDelayed(new Runnable() { public void run() {
                View c = root.getChildAt(0); if (c == null) return;
                if (last) { c.setTranslationX(0); c.setTranslationY(0); }
                else { c.setTranslationX((rnd.nextInt(3) - 1) * dp(9)); c.setTranslationY((rnd.nextInt(3) - 1) * dp(9)); }
            } }, i * 40);
        }
    }

    void ymSound(final int res) {
        if (!sounds) return;
        try { android.media.MediaPlayer mp = android.media.MediaPlayer.create(this, res); if (mp == null) return;
            mp.setOnCompletionListener(new android.media.MediaPlayer.OnCompletionListener() { public void onCompletion(android.media.MediaPlayer m) { m.release(); } }); mp.start(); } catch (Exception e) { }
    }
    void beep(int t, int ms) { if (sounds && tone != null) try { tone.startTone(t, ms); } catch (Exception e) { } }

    // ---------- menus & actions ----------
    void menu(String it, View anchor) {
        PopupMenu pm = new PopupMenu(this, anchor);
        Menu m = pm.getMenu();
        if (it.equals("Chat")) { m.add("Leave Room"); m.add("Join Room by name..."); m.add("Room List"); m.add("Create Room..."); m.add("Who's Online"); if (amOwner()) { m.add("Room Topic..."); m.add("Unban user..."); } m.add("Log Out"); m.add("Exit"); }
        else if (it.equals("Edit")) { m.add("Clear Chat"); m.add("Copy Chat Log"); m.add("Preferences..."); }
        else if (it.equals("View")) { m.add("Font Color..."); m.add("Font Size..."); m.add(bold ? "Bold: ON" : "Bold: OFF"); m.add(italic ? "Italic: ON" : "Italic: OFF"); m.add(showArrive ? "Join/Leave messages: ON" : "Join/Leave messages: OFF"); m.add(sounds ? "Sounds: ON" : "Sounds: OFF"); }
        else if (it.equals("Actions")) { m.add("Send PM to..."); m.add("Buddy List"); m.add("Add Buddy..."); m.add("View Profile of..."); m.add("Find a Friend..."); m.add("Ignore List"); m.add("Symbols"); m.add("Quick Buttons"); m.add("My Status..."); m.add("My Profile..."); }
        else if (it.equals("Help")) { m.add("Commands"); m.add("Preferences..."); m.add("Check for Updates..."); m.add("About Yazak! Messenger"); }
        pm.setOnMenuItemClickListener(new PopupMenu.OnMenuItemClickListener() { public boolean onMenuItemClick(MenuItem mi) { menuPick(mi.getTitle().toString()); return true; } });
        pm.show();
    }

    void menuPick(String t) {
        if (t.startsWith("My Status")) statusDlg();
        else if (t.startsWith("Sounds")) { sounds = !sounds; sp.edit().putBoolean("snd", sounds).apply(); toast(sounds ? "Sounds ON" : "Sounds OFF"); }
        else if (t.equals("Log Out")) logout();
        else if (t.equals("Exit")) confirmExit();
        else if (t.equals("Clear Chat")) chatLog.setText("");
        else if (t.equals("Copy Chat Log")) { ((android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("chat", chatLog.getText())); toast("Copied"); }
        else if (t.equals("Buddy List")) showBuddies();
        else if (t.startsWith("Add Buddy")) prompt("Add Buddy", "Yazak ID", "", new Cb() { public void ok(String s) { if (s.matches("[A-Za-z0-9_.\\-]{3,20}")) addBuddy(s); } });
        else if (t.startsWith("Send PM")) prompt("Send PM", "Yazak ID", "", new Cb() { public void ok(String s) { if (!s.isEmpty()) openPm(s); } });
        else if (t.startsWith("View Profile")) prompt("View Profile", "Yazak ID", "", new Cb() { public void ok(String s) { if (!s.isEmpty()) viewProfile(s); } });
        else if (t.equals("Ignore List")) ignoreList();
        else if (t.startsWith("Font Color")) colorPicker();
        else if (t.startsWith("Font Size")) sizePicker();
        else if (t.startsWith("Bold")) { bold = !bold; saveFmt(); }
        else if (t.startsWith("Italic")) { italic = !italic; saveFmt(); }
        else if (t.equals("Room List")) showRooms();
        else if (t.startsWith("Join Room")) prompt("Join Room", "Room name", "", new Cb() { public void ok(String s) { if (!s.isEmpty()) joinRoom(s); } });
        else if (t.startsWith("Create Room")) createRoom();
        else if (t.startsWith("My Profile")) myProfileDlg();
        else if (t.startsWith("Join/Leave")) { showArrive = !showArrive; sp.edit().putBoolean("arr", showArrive).apply(); }
        else if (t.equals("Who's Online")) gossip();
        else if (t.equals("Leave Room")) leaveRoom();
        else if (t.equals("Join a Chat Room")) showRooms();
        else if (t.equals("Join my last room")) joinRoom(sp.getString("room_" + meKey, DEFAULT_ROOMS[0]));
        else if (t.startsWith("Find a Friend")) findUser();
        else if (t.equals("Symbols")) symbols(input);
        else if (t.equals("Quick Buttons")) quickButtons();
        else if (t.startsWith("Preferences")) prefsDlg();
        else if (t.startsWith("Arrive")) { showArrive = !showArrive; sp.edit().putBoolean("arr", showArrive).apply(); }
        else if (t.startsWith("Room Topic")) prompt("Room Topic", "Topic", rooms.get(room).optString("topic"), new Cb() { public void ok(String s) { setTopic(s); } });
        else if (t.startsWith("Unban")) {
            JSONArray b = rooms.get(room).optJSONArray("ban");
            if (b == null || b.length() == 0) { toast("Nobody is banned"); return; }
            final String[] arr = new String[b.length()]; for (int i = 0; i < arr.length; i++) arr[i] = b.optString(i);
            new AlertDialog.Builder(this).setTitle("Unban").setItems(arr, new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) { unban(arr[w]); } }).show();
        }
        else if (t.equals("Commands")) new AlertDialog.Builder(this).setTitle("Commands").setMessage("/join room\n/pm id\n/me action\n/ignore id\n/kick id   (room owner)\n/ban id    (room owner)\n/topic text (room owner)\n/clear").setPositiveButton("OK", null).show();
        else if (t.startsWith("Check for Updates")) checkUpdate(true);
        else if (t.startsWith("About")) about();
    }

    void action(String a) {
        if (a.startsWith("Change")) showRooms();
        else if (a.equals("Find")) findUser();
        else if (a.equals("Buddies")) showBuddies();
        else if (a.equals("Gossip")) gossip();
        else if (a.equals("Ignore")) ignoreList();
        else if (a.equals("Filter")) { showArrive = !showArrive; sp.edit().putBoolean("arr", showArrive).apply(); toast(showArrive ? "Filter OFF: showing Arrive/Leave" : "Filter ON: hiding Arrive/Leave"); }
        else if (a.equals("Symbols")) symbols(input);
        else if (a.equals("Buttons")) quickButtons();
        else if (a.equals("Profile")) myProfileDlg();
        else if (a.equals("PM")) {
            if (!unreadPm.isEmpty()) openPm(unreadPm.iterator().next());
            else if (!pmLogs.isEmpty()) pmSwitcher();
            else prompt("Send PM", "Yazak ID", "", new Cb() { public void ok(String s) { if (!s.isEmpty()) openPm(s); } });
        }
    }

    void findUser() {
        prompt("Find", "Yazak ID", "", new Cb() { public void ok(String s) {
            if (s.isEmpty()) return;
            JSONObject j = presence.get(s.toLowerCase(Locale.ROOT));
            if (fresh(j) && !j.optString("st").equals("Invisible")) {
                final String r = j.optString("room"); final String n = j.optString("n");
                new AlertDialog.Builder(MainActivity.this).setTitle(n).setMessage(n + " is online" + (r.isEmpty() ? "" : " in " + r))
                        .setPositiveButton("PM", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) { openPm(n); } })
                        .setNeutralButton(r.isEmpty() ? "Profile" : "Go to room", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) { if (r.isEmpty()) viewProfile(n); else joinRoom(r); } }).show();
            } else toast(s + " is not online");
        } });
    }

    void gossip() {
        // who's online across all rooms
        List<String> rows = new ArrayList<>();
        for (JSONObject j : presence.values()) if (fresh(j) && !j.optString("st").equals("Invisible")) rows.add(j.optString("n") + (j.optString("room").isEmpty() ? "" : "  →  " + j.optString("room")));
        Collections.sort(rows, String.CASE_INSENSITIVE_ORDER);
        final String[] arr = rows.toArray(new String[0]);
        new AlertDialog.Builder(this).setTitle("Gossip - " + arr.length + " online").setItems(arr, new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) { userMenu(arr[w].split("  →  ")[0]); } }).setPositiveButton("Close", null).show();
    }

    void prefsDlg() {
        final Dialog d = xpDialog("Preferences");
        LinearLayout body = (LinearLayout) d.findViewById(1);
        LinearLayout two = row(); two.setGravity(Gravity.TOP);
        final LinearLayout cats = col(); cats.setBackground(sunken()); cats.setPadding(dp(2), dp(2), dp(2), dp(2));
        final LinearLayout pane = col(); pane.setPadding(dp(10), dp(2), dp(2), dp(2));
        ScrollView ps = new ScrollView(this); ps.addView(pane);
        two.addView(cats, lp(dp(108), W, 0)); two.addView(ps, lp(0, dp(330), 1));
        body.addView(two, lp(M, W, 0));
        final String[] names = {"General", "Appearance", "Chat", "Alerts & Sounds", "Connection", "Emoticons", "Ignore List"};
        final TextView[] tvs = new TextView[names.length];
        for (int i = 0; i < names.length; i++) {
            final int k = i;
            TextView t = label(names[i], 12.5f, 0xFF000000); t.setPadding(dp(6), dp(7), dp(4), dp(7)); tvs[i] = t;
            t.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                for (TextView x : tvs) { x.setBackgroundColor(0x00000000); x.setTextColor(0xFF000000); }
                tvs[k].setBackgroundColor(0xFF6A1FA8); tvs[k].setTextColor(0xFFFFFFFF);
                prefsPane(pane, names[k]);
            } });
            cats.addView(t, lp(M, W, 0));
        }
        tvs[0].performClick();
        LinearLayout r = row(); r.setGravity(Gravity.END); r.setPadding(0, dp(8), 0, 0);
        TextView ok = xpBtn("   OK   ", new View.OnClickListener() { public void onClick(View v) { d.dismiss(); } });
        r.addView(ok); body.addView(r, lp(M, W, 0));
        d.show();
    }

    CheckBox prefCheck(LinearLayout pane, String t, boolean on, CompoundButton.OnCheckedChangeListener l) {
        CheckBox c = check(t, on); c.setOnCheckedChangeListener(l); pane.addView(c, lp(M, W, 0)); return c;
    }

    void setQuestionDlg() {
        LinearLayout f = col();
        f.addView(label("Used to reset your password if you forget it.", 12, 0xFF444444), mar(lp(M, W, 0), 0, 0, 0, 6));
        final EditText pw = field("Current password", true); pw.setHint("Current password"); f.addView(pw, mar(lp(M, W, 0), 0, 0, 0, 6));
        final Spinner q = new Spinner(this);
        ArrayAdapter<String> qa = new ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, QUESTIONS) {
            public View getView(int p, View c, ViewGroup g) { TextView v = (TextView) super.getView(p, c, g); v.setTextColor(0xFF000000); v.setTextSize(12.5f); return v; } };
        qa.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item); q.setAdapter(qa); q.setBackground(sunken());
        f.addView(q, lp(M, dp(36), 0));
        final EditText ans = field("Your answer", false); f.addView(ans, mar(lp(M, W, 0), 0, 4, 0, 0));
        xpAsk("Security question", f, "Save", new Runnable() { public void run() {
            final String p = pw.getText().toString(); final String an = normAns(ans.getText().toString()); final String qq = QUESTIONS[q.getSelectedItemPosition()];
            if (an.length() < 2) { toast("Answer the question"); return; }
            final String key = meKey; final Mqtt main = mq;
            new Thread(new Runnable() { public void run() {
                try {
                    JSONObject a; synchronized (pendingAcct) { a = pendingAcct.get(key); }
                    if (a == null || !a.optString("h").equals(sha(a.optString("s") + ":" + key + ":" + p))) { ui.post(new Runnable() { public void run() { toast("Wrong password"); } }); return; }
                    JSONObject na = new JSONObject(a.toString()).put("q", qq).put("qa", sha(a.optString("s") + ":" + key + ":q:" + an)).put("t", System.currentTimeMillis() / 1000);
                    List<Mqtt> sides = sideConnect(key, SERVERS[activeSrv][0]);
                    publishAcct(main, sides, key, na); Thread.sleep(300); closeSides(sides);
                    ui.post(new Runnable() { public void run() { toast("Security question saved"); } });
                } catch (Exception e) { }
            } }).start();
        } });
    }

    void prefsPane(final LinearLayout pane, String cat) {
        pane.removeAllViews();
        TextView h = label(cat, 15, 0xFF4B0F80); h.setTypeface(Typeface.DEFAULT_BOLD); pane.addView(h, mar(lp(M, W, 0), 0, 0, 0, 6));
        if (cat.equals("General")) {
            prefCheck(pane, "Remember my ID & password", sp.getBoolean("rem", true), new CompoundButton.OnCheckedChangeListener() { public void onCheckedChanged(CompoundButton b, boolean v) { sp.edit().putBoolean("rem", v).apply(); if (remember != null) remember.setChecked(v); if (!v) sp.edit().remove("pass").apply(); } });
            prefCheck(pane, "Sign in automatically & join my last room", sp.getBoolean("aj", true), new CompoundButton.OnCheckedChangeListener() { public void onCheckedChanged(CompoundButton b, boolean v) { sp.edit().putBoolean("aj", v).apply(); if (autoJoin != null) autoJoin.setChecked(v); } });
            prefCheck(pane, "Sign in as invisible to everyone", sp.getBoolean("inv", false), new CompoundButton.OnCheckedChangeListener() { public void onCheckedChanged(CompoundButton b, boolean v) { sp.edit().putBoolean("inv", v).apply(); if (invis != null) invis.setChecked(v); } });
            pane.addView(xpBtn("My Status...", new View.OnClickListener() { public void onClick(View v) { statusDlg(); } }), mar(lp(W, W, 0), 0, 8, 0, 0));
            if (online) pane.addView(xpBtn("Security question...", new View.OnClickListener() { public void onClick(View v) { setQuestionDlg(); } }), mar(lp(W, W, 0), 0, 6, 0, 0));
            pane.addView(xpBtn("My Profile...", new View.OnClickListener() { public void onClick(View v) { myProfileDlg(); } }), mar(lp(W, W, 0), 0, 6, 0, 0));
        } else if (cat.equals("Appearance")) {
            prefCheck(pane, "Bold", bold, new CompoundButton.OnCheckedChangeListener() { public void onCheckedChanged(CompoundButton b, boolean v) { bold = v; saveFmt(); } });
            prefCheck(pane, "Italic", italic, new CompoundButton.OnCheckedChangeListener() { public void onCheckedChanged(CompoundButton b, boolean v) { italic = v; saveFmt(); } });
            prefCheck(pane, "Underline", underline, new CompoundButton.OnCheckedChangeListener() { public void onCheckedChanged(CompoundButton b, boolean v) { underline = v; saveFmt(); } });
            pane.addView(xpBtn("Font Color...", new View.OnClickListener() { public void onClick(View v) { colorPicker(); } }), mar(lp(W, W, 0), 0, 8, 0, 0));
            pane.addView(xpBtn("Font Size... (" + fsize + ")", new View.OnClickListener() { public void onClick(View v) { sizePicker(); } }), mar(lp(W, W, 0), 0, 6, 0, 0));
        } else if (cat.equals("Chat")) {
            prefCheck(pane, "Show when people join or leave", showArrive, new CompoundButton.OnCheckedChangeListener() { public void onCheckedChanged(CompoundButton b, boolean v) { showArrive = v; sp.edit().putBoolean("arr", v).apply(); } });
            prefCheck(pane, "Auto-scroll the chat", scrollOn, new CompoundButton.OnCheckedChangeListener() { public void onCheckedChanged(CompoundButton b, boolean v) { scrollOn = v; if (scrollBtn != null) scrollBtn.setText(v ? "Scroll On" : "Scroll Off"); } });
            prefCheck(pane, "Accept PMs from everyone (off = buddies only)", pmOn, new CompoundButton.OnCheckedChangeListener() { public void onCheckedChanged(CompoundButton b, boolean v) { pmOn = v; if (pmBtn != null) pmBtn.setText(v ? "Pm ON" : "Pm OFF"); } });
            pane.addView(xpBtn("Quick Buttons...", new View.OnClickListener() { public void onClick(View v) { quickButtons(); } }), mar(lp(W, W, 0), 0, 8, 0, 0));
        } else if (cat.equals("Alerts & Sounds")) {
            prefCheck(pane, "Play sounds (PM, BUZZ!, buddy sign-in)", sounds, new CompoundButton.OnCheckedChangeListener() { public void onCheckedChanged(CompoundButton b, boolean v) { sounds = v; sp.edit().putBoolean("snd", v).apply(); } });
            pane.addView(xpBtn("Test sound", new View.OnClickListener() { public void onClick(View v) { ymSound(R.raw.ym_buzz); } }), mar(lp(W, W, 0), 0, 8, 0, 0));
        } else if (cat.equals("Connection")) {
            TextView t = label("Chat server (takes effect at next sign in):", 12, 0xFF333333); pane.addView(t, mar(lp(M, W, 0), 0, 0, 0, 4));
            RadioGroup rg = new RadioGroup(this);
            int cur = sp.getInt("srv", 0);
            for (int i = 0; i < SERVERS.length; i++) { RadioButton rb = new RadioButton(this); rb.setId(1000 + i); rb.setText(SERVERS[i][4]); rb.setTextSize(12); rb.setTextColor(0xFF000000); rg.addView(rb); if (i == cur) rb.setChecked(true); }
            rg.setOnCheckedChangeListener(new RadioGroup.OnCheckedChangeListener() { public void onCheckedChanged(RadioGroup g, int id) { int i = id - 1000; sp.edit().putInt("srv", i).apply(); if (server != null) server.setSelection(i); } });
            pane.addView(rg);
            if (online) pane.addView(label("Now connected via " + SERVERS[activeSrv][4], 11.5f, 0xFF2E7D32), mar(lp(M, W, 0), 0, 6, 0, 0));
        } else if (cat.equals("Emoticons")) {
            String[] f = emoDir().list(); int n = 0; if (f != null) for (String x : f) if (x.endsWith(".gif")) n++;
            pane.addView(label("Yahoo! emoticons cached: " + n + " / 95\nThey load from Yahoo's own server (s.yimg.com). Until then, drawn look-alikes are used.", 12, 0xFF333333));
            pane.addView(xpBtn("Download now", new View.OnClickListener() { public void onClick(View v) { fetchEmoticons(); toast("Downloading emoticons..."); } }), mar(lp(W, W, 0), 0, 8, 0, 0));
        } else if (cat.equals("Ignore List")) {
            pane.addView(label(ignored.isEmpty() ? "Nobody is ignored." : TextUtils.join(", ", ignored), 12.5f, 0xFF333333));
            pane.addView(xpBtn("Edit Ignore List...", new View.OnClickListener() { public void onClick(View v) { ignoreList(); } }), mar(lp(W, W, 0), 0, 8, 0, 0));
        }
    }

    void quickButtons() {
        final String[] q = {"Salam be hame 👋", "Khobi? 🙂", "Asl plz?", "Kasi PM nade, merci", "Brb ☕", "Bye bye 👋", "LOL 😂", "Welcome to the room!"};
        new AlertDialog.Builder(this).setTitle("Buttons").setItems(q, new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) { input.setText(q[w]); sendRoom(); } }).show();
    }

    void ignoreList() {
        if (ignored.isEmpty()) { toast("Ignore list is empty. Tap a user to ignore."); return; }
        final String[] arr = ignored.toArray(new String[0]);
        new AlertDialog.Builder(this).setTitle("Ignored (tap to unignore)").setItems(arr, new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) { toggleIgnore(arr[w]); } }).show();
    }

    void smileyPicker(final EditText target) {
        final Dialog d = xpDialog("Smileys");
        LinearLayout body = (LinearLayout) d.findViewById(1);
        final LinearLayout tabs = row();
        final TextView t1 = xpBtn("Smileys", null), t2 = xpBtn("Hidden ★", null);
        tabs.addView(t1, mar(lp(0, W, 1), 0, 0, 3, 0)); tabs.addView(t2, lp(0, W, 1));
        body.addView(tabs, mar(lp(M, W, 0), 0, 0, 0, 4));
        final TextView hint = label(" ", 12, 0xFF000080); hint.setGravity(Gravity.CENTER);
        body.addView(hint, mar(lp(M, W, 0), 0, 0, 0, 4));
        final ScrollView sv = new ScrollView(this);
        body.addView(sv, lp(M, dp(300), 0));
        final int cell = dp(52);
        final View.OnClickListener[] showTab = new View.OnClickListener[1];
        showTab[0] = new View.OnClickListener() { public void onClick(View v) {
            final boolean hidden = v == t2;
            t1.setTypeface(null, hidden ? Typeface.NORMAL : Typeface.BOLD); t2.setTypeface(null, hidden ? Typeface.BOLD : Typeface.NORMAL);
            GridLayout g = new GridLayout(MainActivity.this); g.setColumnCount(5);
            for (final String[] s : Smileys.LIST) {
                if (s[3].equals("1") != hidden) continue;
                ImageView iv = new ImageView(MainActivity.this); iv.setImageDrawable(emoDrawable(s[0], dp(36), false)); iv.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
                iv.setPadding(dp(6), dp(6), dp(6), dp(6)); iv.setBackground(grad(new int[]{0xFFFFFFFF, 0xFFF2F2EC}, 3, 1, 0xFFD0D0C0));
                iv.setOnClickListener(new View.OnClickListener() { public void onClick(View vv) { int pos = target.getSelectionStart(); target.getText().insert(pos < 0 ? target.length() : pos, s[0] + " "); d.dismiss(); } });
                iv.setOnLongClickListener(new View.OnLongClickListener() { public boolean onLongClick(View vv) { hint.setText(s[1] + "   " + s[0]); return true; } });
                GridLayout.LayoutParams gp = new GridLayout.LayoutParams(); gp.width = cell; gp.height = cell; gp.setMargins(dp(2), dp(2), dp(2), dp(2));
                g.addView(iv, gp);
            }
            sv.removeAllViews(); sv.addView(g);
            hint.setText(hidden ? "Hidden Yahoo! codes — long-press to see the code" : "Long-press a smiley to see its name and code");
        } };
        t1.setOnClickListener(showTab[0]); t2.setOnClickListener(showTab[0]);
        showTab[0].onClick(t1);
        d.show();
    }

    void symbols(final EditText target) {
        final String[] sy = {"♥", "★", "☆", "♪", "♫", "☺", "☻", "✿", "❀", "☀", "☂", "☎", "✈", "✉", "✔", "✘", "∞", "♛", "♚", "☯", "☮", "⚡", "🌹", "💋", "🔥", "💯", "🎵", "🌙", "⭐", "💔"};
        final Dialog d = xpDialog("Symbols");
        LinearLayout body = (LinearLayout) d.findViewById(1);
        GridLayout g = new GridLayout(this); g.setColumnCount(6);
        for (final String s : sy) {
            TextView t = label(s, 22, 0xFFCC0066); t.setGravity(Gravity.CENTER); t.setPadding(dp(8), dp(4), dp(8), dp(4));
            t.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { target.getText().insert(Math.max(0, target.getSelectionStart()), s); d.dismiss(); } });
            g.addView(t);
        }
        body.addView(g); d.show();
    }

    void colorPicker() {
        final Dialog d = xpDialog("Font");
        LinearLayout body = (LinearLayout) d.findViewById(1);
        GridLayout g = new GridLayout(this); g.setColumnCount(6);
        for (final int c : COLORS) {
            View v = new View(this); v.setBackground(grad(new int[]{c, c}, 3, c == color ? 3 : 1, c == color ? 0xFFFFCC00 : 0xFF333333));
            GridLayout.LayoutParams p = new GridLayout.LayoutParams(); p.width = dp(38); p.height = dp(38); p.setMargins(dp(4), dp(4), dp(4), dp(4));
            v.setOnClickListener(new View.OnClickListener() { public void onClick(View x) { color = c; saveFmt(); d.dismiss(); } });
            g.addView(v, p);
        }
        body.addView(g);
        LinearLayout r = row(); r.setPadding(0, dp(8), 0, 0);
        final CheckBox cb = check("Bold", bold), ci = check("Italic", italic), cu = check("Underline", underline);
        r.addView(cb); r.addView(ci); r.addView(cu); body.addView(r);
        body.addView(xpBtn("OK", new View.OnClickListener() { public void onClick(View v) { bold = cb.isChecked(); italic = ci.isChecked(); underline = cu.isChecked(); saveFmt(); d.dismiss(); } }), mar(lp(M, W, 0), 0, 8, 0, 0));
        d.show();
    }

    void sizePicker() {
        final String[] s = {"10", "11", "12", "13", "14", "15", "16", "18", "20", "22"};
        new AlertDialog.Builder(this).setTitle("Font size").setItems(s, new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) { fsize = Integer.parseInt(s[w]); saveFmt(); } }).show();
    }

    void about() {
        new AlertDialog.Builder(this).setTitle("About Yazak! Messenger")
                .setMessage("Yazak! Messenger V" + ver() + " for Android\n\nDeveloper: vahid  (076one)\nGitHub: github.com/076one/Yazak\n\nYahoo!-style messenger on our own Yazak server.\nRooms, PM, Friends, Yahoo! emoticons, Fonts, Ignore, Kick/Ban, Offline messages, password recovery.\n\nServer: free public MQTT brokers (rooms are public).\nLocal Host: " + (online ? me : "-") + "\nProtocol: YazServ/MQTT 3.1.1")
                .setNeutralButton("GitHub", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) { try { startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://github.com/076one/Yazak"))); } catch (Exception e) { } } })
                .setPositiveButton("OK", null).show();
    }

    void confirmExit() {
        new AlertDialog.Builder(this).setMessage("Log out and exit Yazak?")
                .setPositiveButton("Exit", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) { logout(); finish(); } })
                .setNeutralButton("Minimize", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) { moveTaskToBack(true); } })
                .setNegativeButton("Cancel", null).show();
    }

    // ---------- dialogs ----------
    Dialog xpDialog(String title) {
        final Dialog d = new Dialog(this, android.R.style.Theme_Holo_Light_Dialog_NoActionBar);
        LinearLayout w = col(); w.setBackground(grad(new int[]{XPBG, XPBG}, 0, 2, 0xFF0046D5));
        final Dialog dd = d;
        w.addView(titleBar(title, null, new View.OnClickListener() { public void onClick(View v) { dd.dismiss(); } }));
        LinearLayout body = col(); body.setId(1); body.setPadding(dp(8), dp(8), dp(8), dp(8));
        w.addView(body);
        d.setContentView(w);
        if (d.getWindow() != null) d.getWindow().setLayout((int) (getResources().getDisplayMetrics().widthPixels * 0.92), W);
        return d;
    }

    interface Cb { void ok(String s); }

    void prompt(String title, String hint, String val, final Cb cb) {
        final EditText e = field(hint, false); e.setText(val);
        LinearLayout f = col(); f.addView(e);
        xpAsk(title, f, "OK", new Runnable() { public void run() { cb.ok(e.getText().toString().trim()); } });
    }

    void xpAsk(String title, View content, String okText, final Runnable ok) {
        final Dialog d = xpDialog(title);
        LinearLayout body = (LinearLayout) d.findViewById(1);
        body.addView(content);
        LinearLayout r = row(); r.setPadding(0, dp(10), 0, 0); r.setGravity(Gravity.END);
        r.addView(xpBtn(okText, new View.OnClickListener() { public void onClick(View v) { d.dismiss(); ok.run(); } }), mar(lp(dp(90), W, 0), 0, 0, 8, 0));
        r.addView(xpBtn("Cancel", new View.OnClickListener() { public void onClick(View v) { d.dismiss(); } }), lp(dp(90), W, 0));
        body.addView(r);
        d.show();
    }

    @Override public void onBackPressed() {
        View c = root.getChildAt(0);
        if (c == pmView) closePm();
        else if (c == chatView) leaveRoom();
        else if (c == friendsView) moveTaskToBack(true);
        else super.onBackPressed();
    }

    @Override protected void onDestroy() {
        wantOnline = false; keepAlive(false);
        if (online) { online = false; final Mqtt m = mq; if (m != null) new Thread(new Runnable() { public void run() {
            try { m.publish(P + "u/" + meKey, new JSONObject().put("n", me).put("st", "Offline").put("ts", System.currentTimeMillis() / 1000).toString().getBytes("UTF-8"), 1, true); Thread.sleep(200); } catch (Exception e) { }
            m.disconnect(); } }).start(); }
        super.onDestroy();
    }
}
