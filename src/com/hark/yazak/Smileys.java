package com.hark.yazak;

import android.graphics.*;
import java.util.*;

/** Yahoo-Messenger-style emoticons, drawn in code (original artwork in the classic round-yellow style). */
public class Smileys {
    // code, name, spec, hidden(1)
    public static final String[][] LIST = {
            {":)", "happy", "e=n;m=s", "0", "1"}, {":(", "sad", "e=n;m=sad", "0", "2"}, {";)", "winking", "e=w;m=s", "0", "3"},
            {":D", "big grin", "e=n;m=big", "0", "4"}, {";;)", "batting eyelashes", "e=lash;m=s", "0", "5"}, {">:D<", "big hug", "e=hap;m=big;x=hug", "0", "6"},
            {":-/", "confused", "e=n;m=slant", "0", "7"}, {":x", "love struck", "e=hrt;m=s", "0", "8"}, {":\">", "blushing", "e=hap;m=s;x=blush", "0", "9"},
            {":P", "tongue", "e=n;m=p", "0", "10"}, {":-*", "kiss", "e=hap;m=kiss", "0", "11"}, {"=((", "broken heart", "o=bheart", "0", "12"},
            {":-O", "surprise", "e=big;m=o", "0", "13"}, {"X(", "angry", "e=ang;m=frown;f=r", "0", "14"}, {":>", "smug", "e=half;m=smug", "0", "15"},
            {"B-)", "cool", "e=sun;m=s", "0", "16"}, {":-S", "worried", "e=sad;m=wavy", "0", "17"}, {"#:-S", "whew!", "e=sad;m=wavy;x=sweat", "0", "18"},
            {">:)", "devil", "e=ang;m=grin;x=horns;f=r", "0", "19"}, {":((", "crying", "e=cry;m=frown;x=tears", "0", "20"}, {":))", "laughing", "e=hap;m=laugh", "0", "21"},
            {":|", "straight face", "e=n;m=flat", "0", "22"}, {"/:)", "raised eyebrow", "e=raise;m=flat", "0", "23"}, {"=))", "rolling on the floor", "e=sq;m=laugh;x=tears;r=1", "0", "24"},
            {"O:-)", "angel", "e=n;m=s;x=halo", "0", "25"}, {":-B", "nerd", "e=nerd;m=teeth", "0", "26"}, {"=;", "talk to the hand", "e=half;m=flat;x=hand", "0", "27"},
            {"I-)", "sleepy", "e=sleep;m=o;x=zz", "0", "28"}, {"8-|", "rolling eyes", "e=roll;m=flat", "0", "29"}, {"L-)", "loser", "e=n;m=s;x=L", "0", "30"},
            {":-&", "sick", "e=sleep;m=wavy;f=g", "0", "31"}, {":-$", "don't tell anyone", "e=n;m=zip", "0", "32"}, {"[-(", "not talking", "e=ang;m=zip", "0", "33"},
            {":O)", "clown", "e=n;m=big;x=clown", "0", "34"}, {"8-}", "silly", "e=spiral;m=wavy", "0", "35"}, {"<:-P", "party", "e=n;m=p;x=hat", "0", "36"},
            {"(:|", "yawn", "e=sleep;m=yawn", "0", "37"}, {"=P~", "drooling", "e=hap;m=p;x=drool", "0", "38"}, {":-?", "thinking", "e=dream;m=flat;x=q", "0", "39"},
            {"#-o", "d'oh", "e=x;m=o;x=palm", "0", "40"}, {"=D>", "applause", "e=hap;m=big;x=clap", "0", "41"}, {":-SS", "nail biting", "e=big;m=teeth;x=sweat", "0", "42"},
            {"@-)", "hypnotized", "e=spiral;m=flat", "0", "43"}, {":^o", "liar", "e=n;m=o;x=nose", "0", "44"}, {":-w", "waiting", "e=down;m=flat;x=watch", "0", "45"},
            {":-<", "sigh", "e=sleep;m=sad;x=puff", "0", "46"}, {">:P", "phbbbbt", "e=ang;m=p", "0", "47"}, {"<):)", "cowboy", "e=n;m=s;x=cowboy", "0", "48"},
            {":)]", "on the phone", "e=n;m=s;x=phone", "0", "100"}, {":-c", "call me", "e=n;m=o;x=phone", "0", "101"}, {"~X(", "at wits' end", "e=x;m=frown;x=steam", "0", "102"},
            {":-h", "wave", "e=hap;m=s;x=wave", "0", "103"}, {":-t", "time out", "e=ang;m=flat;x=T", "0", "104"}, {"8->", "daydreaming", "e=dream;m=s;x=cloud", "0", "105"},
            {":-bd", "thumbs up", "e=hap;m=s;x=tup", "0", "113"}, {":-q", "thumbs down", "e=sad;m=sad;x=tdown", "0", "112"}, {"\\m/", "rock on!", "e=ang;m=big;x=rock", "0", "111"},
            // hidden (not in Yahoo's public picker)
            {":@)", "pig", "o=pig", "1", "49"}, {"3:-O", "cow", "o=cow", "1", "50"}, {":(|)", "monkey", "o=monkey", "1", "51"}, {"~:>", "chicken", "o=chicken", "1", "52"},
            {"@};-", "rose", "o=rose", "1", "53"}, {"%%-", "good luck", "o=clover", "1", "54"}, {"**==", "flag", "o=flag", "1", "55"}, {"(~~)", "pumpkin", "o=pumpkin", "1", "56"},
            {"~O)", "coffee", "o=coffee", "1", "57"}, {"*-:)", "idea", "o=idea", "1", "58"}, {"8-X", "skull", "o=skull", "1", "59"}, {"=:)", "bug", "o=bug", "1", "60"},
            {">-)", "alien", "o=alien", "1", "61"}, {":-L", "frustrated", "e=ang;m=wavy;x=steam", "1", "62"}, {"[-O<", "praying", "e=sleep;m=flat;x=pray", "1", "63"},
            {"$-)", "money eyes", "e=dol;m=big", "1", "64"}, {":-\"", "whistling", "e=n;m=whistle;x=note", "1", "65"}, {"b-(", "feeling beat up", "e=bruise;m=sad;x=band", "1", "66"},
            {":)>-", "peace sign", "e=hap;m=s;x=peace", "1", "67"}, {"[-X", "shame on you", "e=ang;m=flat;x=finger", "1", "68"}, {"\\:D/", "dancing", "e=hap;m=big;x=dance", "1", "69"},
            {">:/", "bring it on", "e=ang;m=slant;x=fist", "1", "70"}, {";))", "hee hee", "e=w;m=laugh", "1", "71"}, {":-@", "chatterbox", "e=n;m=chat", "1", "76"},
            {"^:)^", "not worthy", "e=down;m=flat;x=bow", "1", "77"}, {":-j", "oh go on", "e=half;m=smug;x=hand", "1", "78"}, {"(*)", "star", "o=star", "1", "79"},
            {":o3", "puppy dog eyes", "e=puppy;m=sad", "1", "108"}, {"X_X", "I don't want to see", "e=x;m=flat;x=cover", "1", "109"}, {":!!", "hurry up!", "e=big;m=o;x=excl", "1", "110"},
            {"^#(^", "it wasn't me", "e=roll;m=whistle;x=halo", "1", "114"}, {":bz", "bee", "o=bee", "1", "115"}, {"<3", "heart", "o=heart", "1", "0"}, {":-??", "I don't know", "e=raise;m=flat;x=shrug", "1", "106"},
            {"o->", "hiro", "e=n;m=s", "1", "72"}, {"o=>", "billy", "e=n;m=s", "1", "73"}, {"o-+", "april", "e=n;m=s", "1", "74"}, {"(%)", "yin yang", "o=star", "1", "75"},
            {"%-(", "not listening", "e=sleep;m=flat;x=cover", "1", "107"}};

    static final Map<String, String[]> BY = new HashMap<>();
    static final List<String[]> SORTED = new ArrayList<>();
    static {
        for (String[] s : LIST) { BY.put(s[0].toLowerCase(Locale.ROOT), s); SORTED.add(s); }
        Collections.sort(SORTED, new Comparator<String[]>() { public int compare(String[] a, String[] b) { return b[0].length() - a[0].length(); } });
    }
    static final Map<String, Bitmap> cache = new HashMap<>();

    /** Return the emoticon code that starts at position i (case-insensitive), or null. */
    public static String[] match(String t, int i) {
        for (String[] s : SORTED) if (t.regionMatches(true, i, s[0], 0, s[0].length())) return s;
        return null;
    }

    public static int yahooNum(String code) { String[] s = BY.get(code.toLowerCase(Locale.ROOT)); return s == null || s.length < 5 ? 0 : Integer.parseInt(s[4]); }

    public static Bitmap get(String code, int px) {
        String k = code.toLowerCase(Locale.ROOT) + "@" + px;
        Bitmap b = cache.get(k); if (b != null) return b;
        String[] s = BY.get(code.toLowerCase(Locale.ROOT)); if (s == null) return null;
        b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b); c.scale(px / 100f, px / 100f);
        try { draw(c, spec(s[2])); } catch (Exception e) { }
        cache.put(k, b); return b;
    }

    static Map<String, String> spec(String s) {
        Map<String, String> m = new HashMap<>();
        for (String p : s.split(";")) { int i = p.indexOf('='); if (i > 0) m.put(p.substring(0, i), p.substring(i + 1)); }
        return m;
    }

    static Paint fill(int c) { Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); p.setColor(c); p.setStyle(Paint.Style.FILL); return p; }
    static Paint line(int c, float w) { Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); p.setColor(c); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(w); p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeJoin(Paint.Join.ROUND); return p; }
    static final int K = 0xFF000000, Y1 = 0xFFFFF27A, Y2 = 0xFFFFC800, RED = 0xFFE0001B, PINK = 0xFFFF7A9C, W = 0xFFFFFFFF;

    static void face(Canvas c, float cx, float cy, float r, int top, int bot) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new RadialGradient(cx - r * .35f, cy - r * .4f, r * 1.5f, top, bot, Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, r, p);
        c.drawCircle(cx, cy, r, line(K, 3.5f));
    }

    static void arc(Canvas c, float l, float t, float r, float b, float st, float sw, Paint p) { c.drawArc(new RectF(l, t, r, b), st, sw, false, p); }
    static void oval(Canvas c, float l, float t, float r, float b, Paint p) { c.drawOval(new RectF(l, t, r, b), p); }

    static void heart(Canvas c, float cx, float cy, float s, int col, boolean broken) {
        Path h = new Path();
        h.moveTo(cx, cy + s * .9f);
        h.cubicTo(cx - s * 1.3f, cy, cx - s * .9f, cy - s * 1f, cx, cy - s * .35f);
        h.cubicTo(cx + s * .9f, cy - s * 1f, cx + s * 1.3f, cy, cx, cy + s * .9f);
        c.drawPath(h, fill(col)); c.drawPath(h, line(K, 2.5f));
        if (broken) { Path z = new Path(); z.moveTo(cx, cy - s * .35f); z.lineTo(cx - s * .15f, cy); z.lineTo(cx + s * .15f, cy + s * .25f); z.lineTo(cx, cy + s * .9f); c.drawPath(z, line(W, 3.5f)); c.drawPath(z, line(K, 1.5f)); }
    }

    static void star(Canvas c, float cx, float cy, float r, int col) {
        Path p = new Path();
        for (int i = 0; i < 10; i++) { double a = -Math.PI / 2 + i * Math.PI / 5; float rr = i % 2 == 0 ? r : r * .45f; float x = cx + (float) (Math.cos(a) * rr), y = cy + (float) (Math.sin(a) * rr); if (i == 0) p.moveTo(x, y); else p.lineTo(x, y); }
        p.close(); c.drawPath(p, fill(col)); c.drawPath(p, line(K, 2.5f));
    }

    static void hand(Canvas c, float x, float y, float s) {
        oval(c, x - s, y - s * .8f, x + s, y + s * .8f, fill(Y2)); oval(c, x - s, y - s * .8f, x + s, y + s * .8f, line(K, 2.5f));
    }

    static void draw(Canvas c, Map<String, String> m) {
        String o = m.get("o");
        if (o != null) { obj(c, o); return; }
        String f = m.containsKey("f") ? m.get("f") : "y";
        String x = m.containsKey("x") ? m.get("x") : "";
        boolean has[] = new boolean[1];
        float cx = 50, cy = 52, r = 40;
        if (x.contains("hat")) cy = 56;
        if ("1".equals(m.get("r"))) { c.rotate(-25, 50, 50); }
        // under-face extras
        if (x.contains("horns")) { Path h = new Path(); h.moveTo(22, 30); h.lineTo(14, 6); h.lineTo(36, 18); h.moveTo(78, 30); h.lineTo(86, 6); h.lineTo(64, 18); c.drawPath(h, fill(0xFFC00000)); c.drawPath(h, line(K, 2.5f)); }
        if (x.contains("cowboy")) { oval(c, 4, 18, 96, 34, fill(0xFF8B5A2B)); oval(c, 4, 18, 96, 34, line(K, 2.5f)); }
        if (f.equals("r")) face(c, cx, cy, r, 0xFFFF9A9A, 0xFFE02020);
        else if (f.equals("g")) face(c, cx, cy, r, 0xFFD8F5A0, 0xFF8BC34A);
        else face(c, cx, cy, r, Y1, Y2);
        Paint k = fill(K), kl = line(K, 3.5f);
        String e = m.containsKey("e") ? m.get("e") : "n";
        float ey = cy - 10, lx = cx - 14, rx = cx + 14;
        switch (e) {
            case "n": oval(c, lx - 4, ey - 7, lx + 4, ey + 7, k); oval(c, rx - 4, ey - 7, rx + 4, ey + 7, k); break;
            case "w": oval(c, lx - 4, ey - 7, lx + 4, ey + 7, k); arc(c, rx - 8, ey - 2, rx + 8, ey + 10, 200, 140, kl); break;
            case "hap": arc(c, lx - 8, ey - 4, lx + 8, ey + 10, 200, 140, kl); arc(c, rx - 8, ey - 4, rx + 8, ey + 10, 200, 140, kl); break;
            case "sq": c.drawLines(new float[]{lx - 7, ey - 5, lx + 6, ey + 1, lx + 6, ey + 1, lx - 7, ey + 7, rx + 7, ey - 5, rx - 6, ey + 1, rx - 6, ey + 1, rx + 7, ey + 7}, kl); break;
            case "x": c.drawLines(new float[]{lx - 6, ey - 6, lx + 6, ey + 6, lx + 6, ey - 6, lx - 6, ey + 6, rx - 6, ey - 6, rx + 6, ey + 6, rx + 6, ey - 6, rx - 6, ey + 6}, kl); break;
            case "hrt": heart(c, lx, ey, 9, RED, false); heart(c, rx, ey, 9, RED, false); break;
            case "sun": { Path g = new Path(); g.moveTo(cx - 33, ey - 8); g.lineTo(cx + 33, ey - 8); g.lineTo(cx + 30, ey + 4); g.quadTo(rx, ey + 14, cx + 3, ey); g.lineTo(cx - 3, ey); g.quadTo(lx, ey + 14, cx - 30, ey + 4); g.close(); c.drawPath(g, k); c.drawLine(lx - 6, ey - 4, lx, ey - 4, line(W, 2)); c.drawLine(rx - 6, ey - 4, rx, ey - 4, line(W, 2)); break; }
            case "lash": arc(c, lx - 8, ey - 4, lx + 8, ey + 10, 200, 140, kl); arc(c, rx - 8, ey - 4, rx + 8, ey + 10, 200, 140, kl);
                c.drawLines(new float[]{lx - 6, ey - 1, lx - 10, ey - 7, lx, ey - 4, lx, ey - 10, lx + 6, ey - 1, lx + 10, ey - 7, rx - 6, ey - 1, rx - 10, ey - 7, rx, ey - 4, rx, ey - 10, rx + 6, ey - 1, rx + 10, ey - 7}, line(K, 2)); break;
            case "big": case "puppy": { float rr = e.equals("puppy") ? 10 : 8; c.drawCircle(lx, ey, rr, fill(W)); c.drawCircle(rx, ey, rr, fill(W)); c.drawCircle(lx, ey, rr, line(K, 2.5f)); c.drawCircle(rx, ey, rr, line(K, 2.5f));
                c.drawCircle(lx, ey + 1, rr * .55f, k); c.drawCircle(rx, ey + 1, rr * .55f, k); if (e.equals("puppy")) { c.drawCircle(lx - 2, ey - 2, 2.5f, fill(W)); c.drawCircle(rx - 2, ey - 2, 2.5f, fill(W)); c.drawLine(lx - 10, ey - 14, lx + 6, ey - 18, kl); c.drawLine(rx + 10, ey - 14, rx - 6, ey - 18, kl); } break; }
            case "ang": oval(c, lx - 4, ey - 4, lx + 4, ey + 8, k); oval(c, rx - 4, ey - 4, rx + 4, ey + 8, k); c.drawLine(lx - 9, ey - 10, lx + 7, ey - 3, line(K, 4.5f)); c.drawLine(rx + 9, ey - 10, rx - 7, ey - 3, line(K, 4.5f)); break;
            case "sad": oval(c, lx - 4, ey - 5, lx + 4, ey + 8, k); oval(c, rx - 4, ey - 5, rx + 4, ey + 8, k); c.drawLine(lx - 8, ey - 6, lx + 6, ey - 12, kl); c.drawLine(rx + 8, ey - 6, rx - 6, ey - 12, kl); break;
            case "cry": arc(c, lx - 8, ey - 8, lx + 8, ey + 4, 20, 140, kl); arc(c, rx - 8, ey - 8, rx + 8, ey + 4, 20, 140, kl); break;
            case "sleep": c.drawLine(lx - 7, ey + 2, lx + 7, ey + 2, kl); c.drawLine(rx - 7, ey + 2, rx + 7, ey + 2, kl); break;
            case "half": c.drawLine(lx - 8, ey, lx + 8, ey, kl); c.drawLine(rx - 8, ey, rx + 8, ey, kl); arc(c, lx - 7, ey - 7, lx + 7, ey + 7, 0, 180, fill(K)); arc(c, rx - 7, ey - 7, rx + 7, ey + 7, 0, 180, fill(K)); break;
            case "roll": c.drawCircle(lx, ey, 8, fill(W)); c.drawCircle(rx, ey, 8, fill(W)); c.drawCircle(lx, ey, 8, line(K, 2.5f)); c.drawCircle(rx, ey, 8, line(K, 2.5f)); c.drawCircle(lx + 2, ey - 4, 4, k); c.drawCircle(rx + 2, ey - 4, 4, k); break;
            case "dream": oval(c, lx - 3, ey - 9, lx + 5, ey + 3, k); oval(c, rx - 3, ey - 9, rx + 5, ey + 3, k); break;
            case "down": oval(c, lx - 4, ey - 2, lx + 4, ey + 9, k); oval(c, rx - 4, ey - 2, rx + 4, ey + 9, k); break;
            case "raise": oval(c, lx - 4, ey - 5, lx + 4, ey + 8, k); oval(c, rx - 4, ey - 5, rx + 4, ey + 8, k); c.drawLine(lx - 8, ey - 9, lx + 7, ey - 9, kl); arc(c, rx - 9, ey - 18, rx + 9, ey - 4, 200, 140, kl); break;
            case "nerd": c.drawCircle(lx, ey, 10, line(K, 3)); c.drawCircle(rx, ey, 10, line(K, 3)); c.drawLine(lx + 10, ey, rx - 10, ey, line(K, 3)); c.drawCircle(lx, ey, 3.5f, k); c.drawCircle(rx, ey, 3.5f, k); break;
            case "spiral": for (float a : new float[]{lx, rx}) { Path s = new Path(); for (int i = 0; i < 40; i++) { double t = i * .45; float rr = (float) (i * .25); float px = a + (float) Math.cos(t) * rr, py = ey + (float) Math.sin(t) * rr; if (i == 0) s.moveTo(px, py); else s.lineTo(px, py); } c.drawPath(s, line(K, 2.2f)); } break;
            case "dol": { Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG); tp.setColor(0xFF008000); tp.setTextSize(24); tp.setTypeface(Typeface.DEFAULT_BOLD); tp.setTextAlign(Paint.Align.CENTER); c.drawText("$", lx, ey + 9, tp); c.drawText("$", rx, ey + 9, tp); break; }
            case "bruise": c.drawCircle(lx, ey, 10, fill(0xFF7B4BA8)); oval(c, lx - 3, ey - 5, lx + 3, ey + 5, k); oval(c, rx - 4, ey - 6, rx + 4, ey + 7, k); break;
        }
        String mo = m.containsKey("m") ? m.get("m") : "s";
        float my = cy + 14;
        switch (mo) {
            case "s": arc(c, cx - 20, my - 14, cx + 20, my + 8, 25, 130, kl); break;
            case "sad": arc(c, cx - 16, my + 2, cx + 16, my + 20, 210, 120, kl); break;
            case "frown": arc(c, cx - 18, my - 2, cx + 18, my + 22, 200, 140, kl); break;
            case "flat": c.drawLine(cx - 13, my + 3, cx + 13, my + 3, kl); break;
            case "slant": c.drawLine(cx - 13, my + 6, cx + 13, my, kl); break;
            case "smug": arc(c, cx - 6, my - 10, cx + 20, my + 6, 30, 110, kl); break;
            case "big": case "laugh": { Path p = new Path(); float d = mo.equals("laugh") ? 26 : 22; p.moveTo(cx - d, my - 6); p.quadTo(cx, my - 2, cx + d, my - 6); p.quadTo(cx + d * .7f, my + 20, cx, my + 20); p.quadTo(cx - d * .7f, my + 20, cx - d, my - 6); p.close();
                c.drawPath(p, fill(0xFF6A0010)); c.save(); c.clipPath(p); oval(c, cx - 12, my + 8, cx + 12, my + 26, fill(0xFFFF6B7A)); c.drawRect(cx - d, my - 8, cx + d, my - 1, fill(W)); c.restore(); c.drawPath(p, line(K, 3)); break; }
            case "teeth": { RectF rr = new RectF(cx - 15, my - 2, cx + 15, my + 10); c.drawRoundRect(rr, 4, 4, fill(W)); c.drawRoundRect(rr, 4, 4, line(K, 2.5f)); c.drawLine(cx - 15, my + 4, cx + 15, my + 4, line(K, 1.5f)); for (int i = -10; i <= 10; i += 5) c.drawLine(cx + i, my - 2, cx + i, my + 10, line(K, 1.2f)); break; }
            case "grin": arc(c, cx - 20, my - 14, cx + 20, my + 8, 25, 130, kl); c.drawLine(cx + 16, my - 2, cx + 20, my - 6, kl); break;
            case "o": oval(c, cx - 7, my - 4, cx + 7, my + 12, fill(0xFF6A0010)); oval(c, cx - 7, my - 4, cx + 7, my + 12, line(K, 2.5f)); break;
            case "yawn": oval(c, cx - 10, my - 6, cx + 10, my + 18, fill(0xFF6A0010)); oval(c, cx - 10, my - 6, cx + 10, my + 18, line(K, 2.5f)); break;
            case "p": arc(c, cx - 18, my - 12, cx + 18, my + 6, 25, 130, kl); { RectF t = new RectF(cx - 3, my + 1, cx + 13, my + 19); c.drawRoundRect(t, 7, 7, fill(PINK)); c.drawRoundRect(t, 7, 7, line(K, 2.5f)); c.drawLine(cx + 5, my + 4, cx + 5, my + 12, line(0xFFCC3355, 1.5f)); } break;
            case "kiss": { Paint lp = fill(RED); oval(c, cx - 2, my - 4, cx + 12, my + 4, lp); oval(c, cx - 2, my + 2, cx + 12, my + 10, lp); oval(c, cx - 2, my - 4, cx + 12, my + 10, line(K, 2)); heart(c, cx + 26, my - 20, 6, RED, false); break; }
            case "wavy": { Path p = new Path(); p.moveTo(cx - 15, my + 4); p.quadTo(cx - 10, my - 2, cx - 5, my + 4); p.quadTo(cx, my + 10, cx + 5, my + 4); p.quadTo(cx + 10, my - 2, cx + 15, my + 4); c.drawPath(p, kl); break; }
            case "zip": c.drawLine(cx - 16, my + 3, cx + 16, my + 3, kl); for (int i = -12; i <= 12; i += 4) c.drawLine(cx + i, my - 1, cx + i, my + 7, line(K, 1.8f)); c.drawCircle(cx + 18, my + 3, 3, fill(0xFFB0B0B0)); break;
            case "whistle": c.drawCircle(cx + 4, my + 4, 5, line(K, 3)); break;
            case "chat": { Path p = new Path(); p.moveTo(cx - 16, my - 4); p.lineTo(cx + 16, my - 4); p.lineTo(cx, my + 14); p.close(); c.drawPath(p, fill(0xFF6A0010)); c.drawPath(p, line(K, 2.5f)); break; }
        }
        // overlays
        if (x.contains("blush")) { oval(c, lx - 12, ey + 9, lx + 2, ey + 16, fill(0x88FF5070)); oval(c, rx - 2, ey + 9, rx + 12, ey + 16, fill(0x88FF5070)); }
        if (x.contains("tears")) { Paint tb = fill(0xFF3FA9F5); oval(c, lx - 10, ey + 6, lx - 2, ey + 22, tb); oval(c, rx + 2, ey + 6, rx + 10, ey + 22, tb); }
        if (x.contains("sweat")) { oval(c, cx + 26, cy - 34, cx + 36, cy - 16, fill(0xFF6EC6FF)); oval(c, cx + 26, cy - 34, cx + 36, cy - 16, line(K, 1.5f)); }
        if (x.contains("halo")) { oval(c, 22, 2, 78, 16, line(0xFFFFD700, 5)); oval(c, 22, 2, 78, 16, line(K, 1.2f)); }
        if (x.contains("hat")) { Path h = new Path(); h.moveTo(30, 22); h.lineTo(48, -2); h.lineTo(64, 20); h.close(); c.drawPath(h, fill(0xFF1E88E5)); c.drawPath(h, line(K, 2)); c.drawCircle(48, 2, 4, fill(0xFFFF4081)); }
        if (x.contains("cowboy")) { RectF t = new RectF(28, 0, 72, 26); c.drawRoundRect(t, 8, 8, fill(0xFF8B5A2B)); c.drawRoundRect(t, 8, 8, line(K, 2.5f)); c.drawRect(28, 18, 72, 23, fill(0xFF3E2723)); }
        if (x.contains("clown")) { c.drawCircle(cx, cy + 2, 7, fill(RED)); c.drawCircle(cx, cy + 2, 7, line(K, 1.5f)); }
        if (x.contains("nose")) { Path n = new Path(); n.moveTo(cx, cy - 2); n.lineTo(cx + 40, cy + 2); n.lineTo(cx, cy + 6); c.drawPath(n, fill(Y2)); c.drawPath(n, line(K, 2)); }
        if (x.contains("zz")) { Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG); tp.setColor(0xFF1565C0); tp.setTypeface(Typeface.DEFAULT_BOLD); tp.setTextSize(18); c.drawText("z", 76, 22, tp); tp.setTextSize(13); c.drawText("z", 88, 10, tp); }
        if (x.contains("q")) { Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG); tp.setColor(0xFF1565C0); tp.setTypeface(Typeface.DEFAULT_BOLD); tp.setTextSize(30); c.drawText("?", 78, 26, tp); }
        if (x.contains("excl")) { Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG); tp.setColor(RED); tp.setTypeface(Typeface.DEFAULT_BOLD); tp.setTextSize(30); c.drawText("!!", 74, 26, tp); }
        if (x.contains("note")) { Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG); tp.setColor(0xFF6A1B9A); tp.setTextSize(26); c.drawText("♪", 74, 72, tp); }
        if (x.contains("L")) { Path l = new Path(); l.moveTo(10, 10); l.lineTo(10, 38); l.lineTo(26, 38); c.drawPath(l, line(0xFF2E7D32, 6)); }
        if (x.contains("T")) { c.drawLine(64, 74, 92, 74, line(0xFFB71C1C, 6)); c.drawLine(78, 74, 78, 98, line(0xFFB71C1C, 6)); }
        if (x.contains("hand") || x.contains("wave")) { hand(c, 86, 60, 12); c.drawLines(new float[]{80, 50, 78, 40, 86, 48, 86, 37, 92, 50, 94, 40}, line(K, 2.5f)); }
        if (x.contains("palm")) hand(c, 30, 26, 12);
        if (x.contains("clap")) { hand(c, 14, 80, 10); hand(c, 86, 80, 10); c.drawLines(new float[]{4, 62, 0, 56, 96, 62, 100, 56}, line(0xFFFF9800, 2.5f)); }
        if (x.contains("tup") || x.contains("tdown")) { boolean up = x.contains("tup"); hand(c, 84, 78, 11); c.drawRoundRect(new RectF(80, up ? 54 : 84, 88, up ? 72 : 100), 4, 4, fill(Y2)); c.drawRoundRect(new RectF(80, up ? 54 : 84, 88, up ? 72 : 100), 4, 4, line(K, 2.5f)); }
        if (x.contains("rock")) { hand(c, 14, 80, 10); hand(c, 86, 80, 10); c.drawLines(new float[]{8, 72, 6, 58, 20, 72, 22, 58, 80, 72, 78, 58, 92, 72, 94, 58}, line(K, 3.5f)); }
        if (x.contains("pray")) { Path p = new Path(); p.moveTo(50, 64); p.lineTo(40, 96); p.lineTo(60, 96); p.close(); c.drawPath(p, fill(Y2)); c.drawPath(p, line(K, 2.5f)); c.drawLine(50, 66, 50, 96, line(K, 1.5f)); }
        if (x.contains("peace")) { hand(c, 86, 80, 10); c.drawLines(new float[]{82, 72, 78, 54, 90, 72, 94, 54}, line(K, 4)); }
        if (x.contains("finger")) { c.drawLine(86, 90, 78, 60, line(Y2, 7)); c.drawLine(86, 90, 78, 60, line(K, 1.5f)); }
        if (x.contains("fist")) { hand(c, 14, 82, 11); hand(c, 86, 82, 11); }
        if (x.contains("dance")) { c.drawLines(new float[]{18, 50, 4, 20, 82, 50, 96, 20}, line(K, 3.5f)); hand(c, 4, 18, 6); hand(c, 96, 18, 6); }
        if (x.contains("hug")) { c.drawLines(new float[]{14, 60, 2, 76, 86, 60, 98, 76}, line(K, 4)); }
        if (x.contains("shrug")) { c.drawLines(new float[]{14, 70, 2, 58, 86, 70, 98, 58}, line(K, 4)); }
        if (x.contains("bow")) { hand(c, 16, 14, 8); hand(c, 84, 14, 8); }
        if (x.contains("cover")) { hand(c, 32, 40, 14); hand(c, 68, 40, 14); }
        if (x.contains("phone")) { RectF ph = new RectF(78, 40, 92, 76); c.drawRoundRect(ph, 4, 4, fill(0xFF424242)); c.drawRoundRect(ph, 4, 4, line(K, 2)); }
        if (x.contains("band")) { c.save(); c.rotate(35, 72, 26); c.drawRoundRect(new RectF(60, 21, 86, 31), 4, 4, fill(0xFFF5DEB3)); c.drawRoundRect(new RectF(60, 21, 86, 31), 4, 4, line(K, 1.5f)); c.restore(); }
        if (x.contains("steam")) { c.drawLines(new float[]{8, 20, 2, 8, 92, 20, 98, 8, 14, 14, 12, 2, 86, 14, 88, 2}, line(0xFF9E9E9E, 3)); }
        if (x.contains("puff")) { c.drawCircle(84, 78, 5, line(0xFF90CAF9, 2.5f)); c.drawCircle(94, 70, 3.5f, line(0xFF90CAF9, 2.5f)); }
        if (x.contains("drool")) { oval(c, 54, 76, 60, 94, fill(0xFF6EC6FF)); }
        if (x.contains("cloud")) { Paint cp = fill(W); c.drawCircle(84, 14, 9, cp); c.drawCircle(94, 18, 6, cp); c.drawCircle(76, 18, 6, cp); c.drawCircle(84, 14, 9, line(0xFF90A4AE, 1.5f)); }
        if (x.contains("watch")) { c.drawCircle(86, 80, 10, fill(W)); c.drawCircle(86, 80, 10, line(K, 2.5f)); c.drawLines(new float[]{86, 80, 86, 73, 86, 80, 91, 82}, line(K, 2)); }
    }

    static void obj(Canvas c, String o) {
        Paint kl = line(K, 3);
        switch (o) {
            case "heart": heart(c, 50, 52, 34, RED, false); break;
            case "bheart": heart(c, 50, 52, 34, RED, true); break;
            case "star": star(c, 50, 52, 44, 0xFFFFD600); break;
            case "rose": { c.drawLine(50, 50, 50, 98, line(0xFF2E7D32, 5)); Path lf = new Path(); lf.moveTo(50, 78); lf.quadTo(30, 62, 26, 80); lf.quadTo(40, 86, 50, 78); c.drawPath(lf, fill(0xFF43A047)); c.drawPath(lf, line(K, 2));
                c.drawCircle(50, 32, 22, fill(0xFFD50000)); c.drawCircle(50, 32, 22, line(K, 2.5f)); arc(c, 38, 20, 62, 44, 180, 270, line(0xFF8E0000, 2.5f)); arc(c, 44, 26, 56, 38, 0, 270, line(0xFF8E0000, 2.5f)); break; }
            case "clover": { Paint g = fill(0xFF2E9E3E); for (float[] p : new float[][]{{50, 26}, {30, 46}, {70, 46}, {50, 66}}) { c.drawCircle(p[0], p[1], 16, g); c.drawCircle(p[0], p[1], 16, line(K, 2.5f)); } c.drawLine(56, 60, 70, 96, line(0xFF1B5E20, 5)); break; }
            case "flag": { c.drawLine(14, 6, 14, 98, line(0xFF5D4037, 5)); float[] cols = {0, 1, 2, 3, 4, 5, 6}; for (int i = 0; i < 7; i++) c.drawRect(16, 10 + i * 6, 90, 16 + i * 6, fill(i % 2 == 0 ? 0xFFD32F2F : W)); c.drawRect(16, 10, 46, 34, fill(0xFF1A237E)); c.drawRect(16, 10, 90, 52, line(K, 2)); break; }
            case "pumpkin": { Paint p = fill(0xFFFF8F00); oval(c, 6, 24, 60, 92, p); oval(c, 40, 24, 94, 92, p); oval(c, 24, 20, 76, 94, fill(0xFFFFA726)); oval(c, 6, 24, 60, 92, line(K, 2)); oval(c, 40, 24, 94, 92, line(K, 2)); oval(c, 24, 20, 76, 94, line(K, 2.5f));
                c.drawRect(46, 6, 54, 22, fill(0xFF33691E)); Path e = new Path(); e.moveTo(32, 46); e.lineTo(42, 46); e.lineTo(37, 36); e.close(); e.moveTo(58, 46); e.lineTo(68, 46); e.lineTo(63, 36); e.close(); c.drawPath(e, fill(K));
                Path m = new Path(); m.moveTo(30, 62); m.lineTo(70, 62); m.lineTo(64, 76); m.lineTo(36, 76); m.close(); c.drawPath(m, fill(K)); break; }
            case "coffee": { RectF cup = new RectF(16, 40, 70, 92); c.drawRoundRect(cup, 8, 8, fill(W)); c.drawRoundRect(cup, 8, 8, line(K, 3)); oval(c, 16, 34, 70, 48, fill(0xFF5D4037)); oval(c, 16, 34, 70, 48, line(K, 2.5f)); arc(c, 60, 50, 88, 78, -90, 180, line(K, 5));
                c.drawLines(new float[]{30, 28, 34, 10, 44, 28, 48, 10, 58, 28, 62, 10}, line(0xFF9E9E9E, 3)); break; }
            case "idea": { c.drawCircle(50, 40, 30, fill(0xFFFFF176)); c.drawCircle(50, 40, 30, line(K, 3)); c.drawRect(38, 68, 62, 90, fill(0xFF9E9E9E)); c.drawRect(38, 68, 62, 90, line(K, 2.5f)); c.drawLines(new float[]{38, 76, 62, 76, 38, 83, 62, 83}, line(K, 1.5f));
                c.drawLines(new float[]{8, 20, 16, 26, 92, 20, 84, 26, 50, 0, 50, 6}, line(0xFFFFB300, 3.5f)); break; }
            case "skull": { c.drawCircle(50, 42, 34, fill(0xFFF5F5F5)); c.drawRect(34, 64, 66, 88, fill(0xFFF5F5F5)); c.drawCircle(50, 42, 34, line(K, 3)); c.drawRect(34, 70, 66, 88, line(K, 3)); c.drawCircle(37, 44, 9, fill(K)); c.drawCircle(63, 44, 9, fill(K));
                Path n = new Path(); n.moveTo(50, 54); n.lineTo(45, 64); n.lineTo(55, 64); n.close(); c.drawPath(n, fill(K)); for (int i = 40; i <= 60; i += 7) c.drawLine(i, 76, i, 88, line(K, 2)); break; }
            case "bug": { oval(c, 22, 36, 78, 92, fill(0xFF43A047)); oval(c, 22, 36, 78, 92, line(K, 3)); c.drawLine(50, 40, 50, 92, line(K, 2)); c.drawCircle(50, 30, 14, fill(0xFF1B5E20)); c.drawCircle(44, 28, 3.5f, fill(W)); c.drawCircle(56, 28, 3.5f, fill(W));
                c.drawLines(new float[]{44, 18, 36, 4, 56, 18, 64, 4, 22, 54, 6, 46, 22, 66, 6, 66, 24, 78, 8, 86, 78, 54, 94, 46, 78, 66, 94, 66, 76, 78, 92, 86}, line(K, 2.5f)); break; }
            case "alien": { Path h = new Path(); h.moveTo(50, 6); h.cubicTo(98, 6, 96, 56, 50, 96); h.cubicTo(4, 56, 2, 6, 50, 6); c.drawPath(h, fill(0xFF9CCC65)); c.drawPath(h, line(K, 3));
                c.save(); c.rotate(25, 32, 46); oval(c, 18, 38, 46, 54, fill(K)); c.restore(); c.save(); c.rotate(-25, 68, 46); oval(c, 54, 38, 82, 54, fill(K)); c.restore(); c.drawLine(44, 76, 56, 76, line(K, 2.5f)); break; }
            case "pig": { face(c, 50, 54, 40, 0xFFFFC1D0, 0xFFF48FB1); Path e = new Path(); e.moveTo(16, 26); e.lineTo(12, 4); e.lineTo(34, 16); e.moveTo(84, 26); e.lineTo(88, 4); e.lineTo(66, 16); c.drawPath(e, fill(0xFFF48FB1)); c.drawPath(e, line(K, 2.5f));
                oval(c, 34, 52, 66, 76, fill(0xFFF06292)); oval(c, 34, 52, 66, 76, line(K, 2.5f)); oval(c, 41, 59, 47, 69, fill(0xFF880E4F)); oval(c, 53, 59, 59, 69, fill(0xFF880E4F)); c.drawCircle(36, 38, 4, fill(K)); c.drawCircle(64, 38, 4, fill(K)); break; }
            case "cow": { c.drawLines(new float[]{24, 22, 12, 4, 76, 22, 88, 4}, line(0xFFBDBDBD, 6)); oval(c, 14, 14, 86, 90, fill(W)); oval(c, 14, 14, 86, 90, line(K, 3)); oval(c, 18, 22, 40, 44, fill(K)); oval(c, 62, 30, 80, 46, fill(K));
                oval(c, 24, 58, 76, 92, fill(0xFFF8BBD0)); oval(c, 24, 58, 76, 92, line(K, 2.5f)); c.drawCircle(40, 74, 4, fill(K)); c.drawCircle(60, 74, 4, fill(K)); c.drawCircle(36, 48, 4, fill(W)); c.drawCircle(36, 48, 3, fill(K)); c.drawCircle(64, 48, 3.5f, fill(K)); break; }
            case "monkey": { Paint br = fill(0xFF795548); c.drawCircle(12, 46, 12, br); c.drawCircle(88, 46, 12, br); c.drawCircle(50, 50, 40, br); c.drawCircle(50, 50, 40, line(K, 3)); c.drawCircle(12, 46, 12, line(K, 2.5f)); c.drawCircle(88, 46, 12, line(K, 2.5f));
                Paint sk = fill(0xFFFFCC80); oval(c, 22, 26, 50, 58, sk); oval(c, 50, 26, 78, 58, sk); oval(c, 22, 48, 78, 86, sk); c.drawCircle(38, 42, 4.5f, fill(K)); c.drawCircle(62, 42, 4.5f, fill(K)); arc(c, 36, 58, 64, 78, 20, 140, line(K, 3)); break; }
            case "chicken": { c.drawCircle(50, 56, 38, fill(W)); c.drawCircle(50, 56, 38, line(K, 3)); Path cm = new Path(); cm.moveTo(36, 20); cm.quadTo(40, 4, 46, 18); cm.quadTo(52, 2, 56, 18); cm.quadTo(64, 4, 64, 22); c.drawPath(cm, fill(RED)); c.drawPath(cm, line(K, 2));
                Path b = new Path(); b.moveTo(44, 56); b.lineTo(56, 56); b.lineTo(50, 68); b.close(); c.drawPath(b, fill(0xFFFFA000)); c.drawPath(b, line(K, 2)); c.drawCircle(38, 46, 4.5f, fill(K)); c.drawCircle(62, 46, 4.5f, fill(K)); oval(c, 46, 66, 54, 80, fill(RED)); break; }
            case "bee": { oval(c, 30, 8, 58, 40, fill(0xCCE3F2FD)); oval(c, 52, 8, 80, 40, fill(0xCCE3F2FD)); oval(c, 30, 8, 58, 40, line(K, 2)); oval(c, 52, 8, 80, 40, line(K, 2));
                RectF bd = new RectF(10, 34, 90, 82); c.drawOval(bd, fill(0xFFFFCA28)); c.save(); Path cp = new Path(); cp.addOval(bd, Path.Direction.CW); c.clipPath(cp); for (int i = 34; i < 90; i += 18) c.drawRect(i, 30, i + 9, 90, fill(K)); c.restore(); c.drawOval(bd, line(K, 3));
                c.drawCircle(22, 52, 4, fill(W)); c.drawCircle(22, 52, 2.5f, fill(K)); Path st = new Path(); st.moveTo(90, 58); st.lineTo(100, 58); st.lineTo(90, 64); c.drawPath(st, fill(K)); break; }
        }
    }
}
