package com.lukas.beatstudio;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;
import android.widget.Toast;
import java.util.Random;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.text.InputFilter;
import android.widget.EditText;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Scanner;
import java.util.UUID;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.ClipDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.os.Bundle;
import android.os.Handler;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.OvershootInterpolator;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

public class MainActivity extends Activity {
    static final String[] NAMES = {"Automat bicích", "Syntetizátor", "Sampler",
        "Štúdiové monitory", "Producent", "Vlastný label", "Svetové turné"};
    static final double[] COST = {15, 100, 1100, 12000, 130000, 1400000, 20000000};
    static final double[] BPS = {0.2, 1, 8, 47, 260, 1400, 7800};
    static final double ALBUM_AT = 1000000;

    static final String API = "https://mxkieqmzavzupimmkkzr.supabase.co/rest/v1/rpc/";
    static final String KEY = "sb_publishable_IpLR7S-5IBddHVnFRhviTw_JE_tqkoD";

    static final String[] FAN_NAMES = {"Fanúšikovská základňa", "Fanúšikovia na koncerte",
        "Zľava pre členov", "Štartovný balík", "Offline štúdio"};
    static final String[] FAN_DESC = {"+25 % pasívny príjem", "+25 % sila ťuknutia",
        "−5 % ceny vybavenia", "+5 automatov bicích po albume", "+10 % offline zárobku (základ 50 %)"};
    static final int[] FAN_BASE = {3, 3, 5, 4, 4};
    static final int[] FAN_MAX = {1000, 1000, 10, 1000, 5};

    static final String[] ACH_NAMES = {"Prvý beat", "Bubeník", "Rytmus v krvi", "Metronóm",
        "Prvý album", "Diskografia", "Platinová", "Lovec trendov", "Fanklub", "Celé štúdio",
        "Svetové turné", "Miliardár"};
    static final String[] ACH_DESC = {"ťukni 1×", "ťukni 1 000×", "kombo 10 v rytme", "kombo 20 v rytme",
        "vydaj 1 album", "vydaj 5 albumov", "vyrob spolu 10 mil. beatov", "chyť 10 udalostí",
        "získaj spolu 50 fanúšikov", "maj naraz každý kúsok vybavenia", "kúp svetové turné",
        "vyrob spolu 1 mld. beatov"};

    double beats, total, lifetime; // lifetime never resets, it is the ranked score
    int albums, tapLevel;
    long fans, fansEarned, taps;
    int ach, maxCombo, eventsCaught;
    final int[] fanLvl = new int[FAN_NAMES.length];

    // rhythm: 120 BPM, taps count on every eighth note (250 ms) within +-70 ms
    int combo;
    long lastTap;

    // random events
    final Random rnd = new Random();
    int eventType; // 0 none, 1 viral hit, 2 concert
    long eventEnd, nextEventAt;
    int bubbleType;
    TextView bubble, eventText, fanChip;
    FrameLayout overlay;
    View ring;
    ValueAnimator pulse;
    final Runnable hideBubble = new Runnable() {
        public void run() { bubble.setVisibility(View.GONE); }
    };
    final int[] owned = new int[NAMES.length];

    int surface, card, onSurface, muted, primary, onPrimary, container, onContainer;
    TextView beatsText, rateText, disc, albumButton;
    GradientDrawable albumFill;
    Drawable albumClip;
    boolean albumReady;
    final TextView[] titles = new TextView[NAMES.length + 1];
    final TextView[] subs = new TextView[NAMES.length + 1];
    final TextView[] buys = new TextView[NAMES.length + 1];
    final AudioTrack[] voices = new AudioTrack[4];
    int nextVoice;
    final Handler handler = new Handler();
    long last, lastSave;

    final Runnable loop = new Runnable() {
        public void run() {
            long now = SystemClock.elapsedRealtime();
            earn(perSecond() * Math.min((now - last) / 1000.0, 1.0));
            last = now;
            if (combo > 0 && now - lastTap > 1000) combo = 0;
            if (now >= nextEventAt) {
                spawnBubble();
                nextEventAt = now + 45000 + rnd.nextInt(60000);
            }
            checkAchievements();
            if (now - lastSave > 5000) {
                save();
                lastSave = now;
            }
            refresh();
            handler.postDelayed(this, 100);
        }
    };

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        load();
        colors();
        buildUi();
        buildSound();
        getWindow().setStatusBarColor(surface);
        getWindow().setNavigationBarColor(surface);
    }

    @Override
    protected void onStart() {
        super.onStart();
        SharedPreferences p = getSharedPreferences("save", MODE_PRIVATE);
        long now = System.currentTimeMillis();
        double away = Math.max(0, Math.min((now - p.getLong("time", now)) / 1000.0, 8 * 3600));
        earn(perSecond() * away * (0.5 + 0.1 * fanLvl[4]));
        last = lastSave = SystemClock.elapsedRealtime();
        nextEventAt = last + 20000 + rnd.nextInt(20000);
        pulse.start();
        handler.post(loop);
    }

    @Override
    protected void onStop() {
        handler.removeCallbacks(loop);
        handler.removeCallbacks(hideBubble);
        bubble.setVisibility(View.GONE);
        pulse.cancel();
        save();
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        for (AudioTrack v : voices) v.release();
        super.onDestroy();
    }

    // Material You palette from the wallpaper (Android 12+), with a fallback.
    int color(String system, int fallback) {
        int id = getResources().getIdentifier(system, "color", "android");
        return id != 0 ? getResources().getColor(id) : fallback;
    }

    void colors() {
        surface = color("system_neutral1_900", 0xFF1A1118);
        card = color("system_neutral1_800", 0xFF2B2029);
        onSurface = color("system_neutral1_50", 0xFFF2DDE6);
        muted = color("system_neutral2_200", 0xFFD5C2CB);
        primary = color("system_accent1_200", 0xFFFFB0CC);
        onPrimary = color("system_accent1_800", 0xFF5E1137);
        container = color("system_accent1_700", 0xFF7B294E);
        onContainer = color("system_accent1_100", 0xFFFFD9E4);
    }

    int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    RippleDrawable shape(int fill, int radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(radius));
        return new RippleDrawable(ColorStateList.valueOf(0x40FFFFFF), g, null);
    }

    TextView text(int sp, int color) {
        TextView t = new TextView(this);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER);
        return t;
    }

    TextView button(String label) {
        TextView b = text(14, onPrimary);
        b.setText(label);
        b.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        b.setPadding(dp(20), dp(12), dp(20), dp(12));
        b.setBackground(shape(primary, 100));
        b.setClickable(true);
        b.setFocusable(true);
        return b;
    }

    void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(surface);

        TextView title = text(22, onSurface);
        title.setText("Beat Studio");
        title.setPadding(0, dp(16), 0, dp(8));
        root.addView(title);
        beatsText = text(40, primary);
        root.addView(beatsText);
        rateText = text(15, muted);
        root.addView(rateText);
        eventText = text(14, primary);
        eventText.setVisibility(View.GONE);
        root.addView(eventText);

        LinearLayout chips = new LinearLayout(this);
        chips.setPadding(dp(12), dp(8), dp(12), 0);
        TextView board = chip("🏆 Top");
        board.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { openBoard(); }
        });
        TextView achChip = chip("🎖 Úspechy");
        achChip.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { showAchievements(); }
        });
        fanChip = chip("⭐ Fani");
        fanChip.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { showFans(); }
        });
        chips.addView(board, chipParams());
        chips.addView(achChip, chipParams());
        chips.addView(fanChip, chipParams());
        root.addView(chips);

        disc = text(21, onContainer);
        disc.setBackground(shape(container, 100));
        disc.setElevation(dp(6));
        disc.setClickable(true);
        disc.setOnTouchListener(new View.OnTouchListener() {
            public boolean onTouch(View v, MotionEvent e) {
                int a = e.getActionMasked();
                if (a == MotionEvent.ACTION_DOWN || a == MotionEvent.ACTION_POINTER_DOWN) hit();
                return true;
            }
        });
        disc.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { hit(); }
        });
        ring = new View(this);
        GradientDrawable ringShape = new GradientDrawable();
        ringShape.setShape(GradientDrawable.OVAL);
        ringShape.setColor(0);
        ringShape.setStroke(dp(4), primary);
        ring.setBackground(ringShape);
        FrameLayout frame = new FrameLayout(this);
        frame.addView(ring, new FrameLayout.LayoutParams(dp(190), dp(190), Gravity.CENTER));
        frame.addView(disc, new FrameLayout.LayoutParams(dp(190), dp(190), Gravity.CENTER));
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dp(250), dp(250));
        dlp.gravity = Gravity.CENTER_HORIZONTAL;
        root.addView(frame, dlp);

        // The ring pulses on every eighth note; the bigger pulse is the main beat.
        pulse = ValueAnimator.ofFloat(0f, 1f);
        pulse.setDuration(1000);
        pulse.setRepeatCount(ValueAnimator.INFINITE);
        pulse.setInterpolator(new LinearInterpolator());
        pulse.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            public void onAnimationUpdate(ValueAnimator a) {
                long t = SystemClock.elapsedRealtime();
                float g = (t % 250) / 250f;
                float amp = ((t / 250) % 2 == 0) ? 0.3f : 0.15f;
                float sc = 1f + amp * (1f - g);
                ring.setScaleX(sc);
                ring.setScaleY(sc);
                ring.setAlpha(0.9f * (1f - g));
            }
        });

        ScrollView scroll = new ScrollView(this);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(16), 0, dp(16), dp(16));
        scroll.addView(list);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        for (int i = 0; i <= NAMES.length; i++) {
            final int index = i - 1; // -1 is the tap upgrade
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(16), dp(12), dp(12), dp(12));
            row.setBackground(shape(card, 20));
            LinearLayout words = new LinearLayout(this);
            words.setOrientation(LinearLayout.VERTICAL);
            titles[i] = text(16, onSurface);
            titles[i].setGravity(Gravity.START);
            subs[i] = text(13, muted);
            subs[i].setGravity(Gravity.START);
            words.addView(titles[i]);
            words.addView(subs[i]);
            row.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
            buys[i] = button("");
            buys[i].setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { buy(index); }
            });
            row.addView(buys[i]);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.bottomMargin = dp(8);
            list.addView(row, lp);
        }
        albumButton = text(15, onSurface);
        albumButton.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        albumButton.setMinHeight(dp(72));
        albumButton.setPadding(dp(20), dp(12), dp(20), dp(12));
        GradientDrawable track = new GradientDrawable();
        track.setColor(card);
        track.setCornerRadius(dp(36));
        albumFill = new GradientDrawable();
        albumFill.setColor(container);
        albumFill.setCornerRadius(dp(36));
        ClipDrawable clip = new ClipDrawable(albumFill, Gravity.START, ClipDrawable.HORIZONTAL);
        LayerDrawable bar = new LayerDrawable(new Drawable[] {track, clip});
        albumClip = bar.getDrawable(1);
        albumButton.setBackground(bar);
        GradientDrawable mask = new GradientDrawable();
        mask.setColor(0xFFFFFFFF);
        mask.setCornerRadius(dp(36));
        albumButton.setForeground(new RippleDrawable(ColorStateList.valueOf(0x40FFFFFF), null, mask));
        albumButton.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { releaseAlbum(); }
        });
        list.addView(albumButton, new LinearLayout.LayoutParams(-1, -2));

        bubble = text(34, onPrimary);
        bubble.setBackground(shape(primary, 100));
        bubble.setElevation(dp(10));
        bubble.setClickable(true);
        bubble.setVisibility(View.GONE);
        bubble.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { catchBubble(); }
        });
        overlay = new FrameLayout(this);
        overlay.addView(root, new FrameLayout.LayoutParams(-1, -1));
        overlay.addView(bubble, new FrameLayout.LayoutParams(dp(80), dp(80)));
        setContentView(overlay);
    }

    TextView chip(String label) {
        TextView c = button(label);
        c.setTextSize(13);
        c.setPadding(dp(6), dp(10), dp(6), dp(10));
        return c;
    }

    LinearLayout.LayoutParams chipParams() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
        lp.setMargins(dp(4), 0, dp(4), 0);
        return lp;
    }

    // Kick drum generated in code.
    void buildSound() {
        int rate = 22050;
        short[] data = new short[(int) (rate * 0.18)];
        double phase = 0;
        for (int i = 0; i < data.length; i++) {
            double t = (double) i / rate;
            phase += 2 * Math.PI * (45 + 120 * Math.exp(-t * 35)) / rate;
            data[i] = (short) (Math.sin(phase) * Math.exp(-t * 18) * 26000);
        }
        for (int i = 0; i < voices.length; i++) {
            voices[i] = new AudioTrack(AudioManager.STREAM_MUSIC, rate, AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT, data.length * 2, AudioTrack.MODE_STATIC);
            voices[i].write(data, 0, data.length);
        }
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
    }

    void hit() {
        long now = SystemClock.elapsedRealtime();
        long d = now % 250;
        if (Math.min(d, 250 - d) <= 70) combo = Math.min(combo + 1, 30);
        else combo = 0;
        lastTap = now;
        taps++;
        if (combo > maxCombo) maxCombo = combo;
        earn(tapValue());
        AudioTrack v = voices[nextVoice];
        nextVoice = (nextVoice + 1) % voices.length;
        v.stop();
        v.reloadStaticData();
        v.play();
        disc.animate().cancel();
        disc.setScaleX(0.9f);
        disc.setScaleY(0.9f);
        disc.animate().scaleX(1).scaleY(1).setDuration(220).setInterpolator(new OvershootInterpolator(3));
        refresh();
    }

    // permanent bonus from albums and achievements
    double multiplier() { return (1 + 0.5 * albums) * (1 + 0.02 * Integer.bitCount(ach)); }

    boolean eventOn(int type) {
        return eventType == type && SystemClock.elapsedRealtime() < eventEnd;
    }

    double rhythm() { return 1 + 0.1 * Math.min(combo, 20); }

    double perSecond() {
        double s = 0;
        for (int i = 0; i < NAMES.length; i++) s += BPS[i] * owned[i];
        return s * multiplier() * (1 + 0.25 * fanLvl[0]) * (eventOn(1) ? 5 : 1);
    }

    double tapValue() {
        return (Math.pow(2, tapLevel) + perSecond() * 0.02) * multiplier()
            * (1 + 0.25 * fanLvl[1]) * rhythm() * (eventOn(2) ? 7 : 1);
    }

    double cost(int i) {
        double discount = Math.pow(0.95, fanLvl[2]);
        return i < 0 ? Math.ceil(50 * Math.pow(5, tapLevel) * discount)
                     : Math.ceil(COST[i] * Math.pow(1.15, owned[i]) * discount);
    }

    long fansFor(double run) { return (long) Math.floor(5 * Math.sqrt(run / ALBUM_AT)); }

    void earn(double n) {
        beats += n;
        total += n;
        lifetime += n;
    }

    void buy(int i) {
        double c = cost(i);
        if (beats < c) return;
        beats -= c;
        if (i < 0) tapLevel++;
        else owned[i]++;
        save();
        refresh();
    }

    void releaseAlbum() {
        if (total < ALBUM_AT) return;
        long gained = fansFor(total);
        fans += gained;
        fansEarned += gained;
        albums++;
        beats = total = 0;
        tapLevel = 0;
        combo = 0;
        for (int i = 0; i < owned.length; i++) owned[i] = 0;
        owned[0] = 5 * fanLvl[3];
        Toast.makeText(this, "Album vydané! +" + gained + " ⭐ fanúšikov", Toast.LENGTH_LONG).show();
        save();
        refresh();
    }

    static String format(double n) {
        String[] units = {"", " tis.", " mil.", " mld.", " bil."};
        int u = 0;
        while (n >= 1000 && u < units.length - 1) {
            n /= 1000;
            u++;
        }
        return u == 0 ? String.valueOf((long) n) : String.format("%.2f%s", n, units[u]);
    }

    void enable(TextView b, boolean on) {
        b.setEnabled(on);
        b.setAlpha(on ? 1f : 0.38f);
    }

    void refresh() {
        beatsText.setText(format(beats) + " beatov");
        rateText.setText(String.format("%.1f / s  •  albumy: %d  •  bonus ×%.2f", perSecond(), albums, multiplier()));
        disc.setText(String.format("Ťukni\n+%s\n🎵 ×%.1f", format(tapValue()), rhythm()));
        fanChip.setText("⭐ Fani (" + fans + ")");
        long left = (eventEnd - SystemClock.elapsedRealtime()) / 1000 + 1;
        if (eventOn(1) || eventOn(2)) {
            eventText.setText((eventType == 1 ? "🔥 Virálny hit: ×5 pasívny príjem" : "🎤 Koncert: ×7 sila ťuknutia") + " • " + left + " s");
            eventText.setVisibility(View.VISIBLE);
        } else {
            eventText.setVisibility(View.GONE);
        }
        for (int i = 0; i <= NAMES.length; i++) {
            int g = i - 1;
            titles[i].setText(g < 0 ? "Lepší controller (úr. " + tapLevel + ")" : NAMES[g] + " (" + owned[g] + ")");
            subs[i].setText(g < 0 ? "sila ťuknutia ×2" : String.format("+%.1f / s", BPS[g] * multiplier() * (1 + 0.25 * fanLvl[0])));
            buys[i].setText(format(cost(g)));
            enable(buys[i], beats >= cost(g));
        }
        double progress = Math.min(total / ALBUM_AT, 1.0);
        albumReady = progress >= 1.0;
        albumClip.setLevel((int) (progress * 10000));
        albumFill.setColor(albumReady ? primary : container);
        albumButton.setTextColor(albumReady ? onPrimary : onSurface);
        albumButton.setEnabled(albumReady);
        albumButton.setText(albumReady
            ? String.format("Vydať album\n+%d ⭐ fanúšikov a +50 %% bonus navždy", fansFor(total))
            : String.format("Album: %d %%\n%s / %s", (int) (progress * 100), format(total), format(ALBUM_AT)));
    }

    // ---- random events ----

    void spawnBubble() {
        int w = overlay.getWidth(), h = overlay.getHeight();
        if (w == 0 || bubble.getVisibility() == View.VISIBLE) return;
        bubbleType = rnd.nextInt(3);
        bubble.setText(new String[] {"🔥", "🎤", "💰"}[bubbleType]);
        bubble.setX(dp(16) + rnd.nextInt(Math.max(1, w - dp(112))));
        bubble.setY(h * 0.35f + rnd.nextInt(Math.max(1, (int) (h * 0.4f))));
        bubble.setScaleX(0f);
        bubble.setScaleY(0f);
        bubble.setVisibility(View.VISIBLE);
        bubble.animate().scaleX(1f).scaleY(1f).setDuration(250).setInterpolator(new OvershootInterpolator());
        handler.removeCallbacks(hideBubble);
        handler.postDelayed(hideBubble, 8000);
    }

    void catchBubble() {
        handler.removeCallbacks(hideBubble);
        bubble.setVisibility(View.GONE);
        eventsCaught++;
        long now = SystemClock.elapsedRealtime();
        String msg;
        if (bubbleType == 0) {
            eventType = 1;
            eventEnd = now + 30000;
            msg = "🔥 Virálny hit! ×5 pasívny príjem na 30 s";
        } else if (bubbleType == 1) {
            eventType = 2;
            eventEnd = now + 20000;
            msg = "🎤 Koncert! ×7 sila ťuknutia na 20 s";
        } else {
            double gain = Math.max(perSecond() * 120, tapValue() * 50);
            earn(gain);
            msg = "💰 Sponzor! +" + format(gain) + " beatov";
        }
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
        save();
        refresh();
    }

    // ---- achievements ----

    boolean achMet(int i) {
        switch (i) {
            case 0: return taps >= 1;
            case 1: return taps >= 1000;
            case 2: return maxCombo >= 10;
            case 3: return maxCombo >= 20;
            case 4: return albums >= 1;
            case 5: return albums >= 5;
            case 6: return lifetime >= 1e7;
            case 7: return eventsCaught >= 10;
            case 8: return fansEarned >= 50;
            case 9:
                for (int n : owned) if (n < 1) return false;
                return true;
            case 10: return owned[6] >= 1;
            default: return lifetime >= 1e9;
        }
    }

    void checkAchievements() {
        for (int i = 0; i < ACH_NAMES.length; i++) {
            if ((ach & (1 << i)) == 0 && achMet(i)) {
                ach |= 1 << i;
                Toast.makeText(this, "🎖 Úspech: " + ACH_NAMES[i] + " (+2 % príjem)", Toast.LENGTH_LONG).show();
                save();
            }
        }
    }

    void showAchievements() {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < ACH_NAMES.length; i++) {
            b.append((ach & (1 << i)) != 0 ? "✅ " : "🔒 ")
             .append(ACH_NAMES[i]).append(" — ").append(ACH_DESC[i]).append("\n");
        }
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle(String.format("Úspechy %d/%d  (+%d %% príjem)", Integer.bitCount(ach), ACH_NAMES.length, 2 * Integer.bitCount(ach)))
            .setMessage(b.toString())
            .setPositiveButton("Zavrieť", null)
            .show();
    }

    // ---- fans ----

    long fanCost(int i) { return (long) (FAN_BASE[i] * Math.pow(2, fanLvl[i])); }

    void showFans() {
        String[] items = new String[FAN_NAMES.length];
        for (int i = 0; i < items.length; i++) {
            boolean max = fanLvl[i] >= FAN_MAX[i];
            items[i] = FAN_NAMES[i] + " (úr. " + fanLvl[i] + ")\n" + FAN_DESC[i] + " • "
                + (max ? "maximum" : "cena " + fanCost(i) + " ⭐");
        }
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("⭐ Fanúšikovia: " + fans + "  (získaš ich vydaním albumu)")
            .setItems(items, new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int which) {
                    if (fanLvl[which] >= FAN_MAX[which]) {
                        Toast.makeText(MainActivity.this, "Už je na maxime", Toast.LENGTH_SHORT).show();
                    } else if (fans < fanCost(which)) {
                        Toast.makeText(MainActivity.this, "Málo fanúšikov", Toast.LENGTH_SHORT).show();
                    } else {
                        fans -= fanCost(which);
                        fanLvl[which]++;
                        save();
                        refresh();
                    }
                    showFans();
                }
            })
            .setNegativeButton("Zavrieť", null)
            .show();
    }

    // ---- online leaderboard ----

    void openBoard() {
        String name = getSharedPreferences("save", MODE_PRIVATE).getString("name", "");
        if (name.length() == 0) askName();
        else showBoard(name);
    }

    void askName() {
        final SharedPreferences p = getSharedPreferences("save", MODE_PRIVATE);
        final EditText input = new EditText(this);
        input.setSingleLine();
        input.setFilters(new InputFilter[] {new InputFilter.LengthFilter(16)});
        input.setText(p.getString("name", ""));
        input.setHint("Prezývka");
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Tvoja prezývka (uvidia ju všetci)")
            .setView(input)
            .setPositiveButton("Uložiť", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) {
                    String name = input.getText().toString().trim();
                    if (name.length() == 0) return;
                    p.edit().putString("name", name).apply();
                    showBoard(name);
                }
            })
            .setNegativeButton("Zrušiť", null)
            .show();
    }

    String playerId() {
        SharedPreferences p = getSharedPreferences("save", MODE_PRIVATE);
        String id = p.getString("id", null);
        if (id == null) {
            id = UUID.randomUUID().toString();
            p.edit().putString("id", id).apply();
        }
        return id;
    }

    void showBoard(final String name) {
        final AlertDialog dialog = new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Top 20")
            .setMessage("Načítavam…")
            .setPositiveButton("Zavrieť", null)
            .setNeutralButton("Zmeniť meno", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) { askName(); }
            })
            .show();
        final String id = playerId();
        final double score = Math.floor(lifetime);
        new Thread(new Runnable() {
            public void run() {
                String result;
                try {
                    post("submit_score", new JSONObject().put("p_id", id).put("p_name", name).put("p_score", score));
                    JSONArray rows = new JSONArray(post("top_scores", new JSONObject()));
                    StringBuilder b = new StringBuilder();
                    for (int i = 0; i < rows.length(); i++) {
                        JSONObject r = rows.getJSONObject(i);
                        b.append(i + 1).append(".  ").append(r.getString("name"))
                         .append("  —  ").append(format(r.getDouble("score"))).append('\n');
                    }
                    result = b.length() == 0 ? "Zatiaľ prázdne." : b.toString();
                } catch (Exception e) {
                    result = "Rebríček sa nepodarilo načítať.\n" + e.getMessage();
                }
                final String message = result;
                runOnUiThread(new Runnable() {
                    public void run() { dialog.setMessage(message); }
                });
            }
        }).start();
    }

    static String post(String function, JSONObject body) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(API + function).openConnection();
        try {
            c.setConnectTimeout(8000);
            c.setReadTimeout(8000);
            c.setRequestMethod("POST");
            c.setRequestProperty("apikey", KEY);
            c.setRequestProperty("Content-Type", "application/json");
            c.setDoOutput(true);
            OutputStream out = c.getOutputStream();
            out.write(body.toString().getBytes("UTF-8"));
            out.close();
            int code = c.getResponseCode();
            if (code >= 300) throw new Exception("HTTP " + code);
            if (code == 204) return "";
            InputStream in = c.getInputStream();
            Scanner s = new Scanner(in, "UTF-8").useDelimiter("\\A");
            String text = s.hasNext() ? s.next() : "";
            in.close();
            return text;
        } finally {
            c.disconnect();
        }
    }

    void load() {
        SharedPreferences p = getSharedPreferences("save", MODE_PRIVATE);
        beats = Double.parseDouble(p.getString("beats", "0"));
        total = Double.parseDouble(p.getString("total", "0"));
        lifetime = Double.parseDouble(p.getString("lifetime", String.valueOf(total)));
        albums = p.getInt("albums", 0);
        tapLevel = p.getInt("tap", 0);
        for (int i = 0; i < owned.length; i++) owned[i] = p.getInt("gear" + i, 0);
        for (int i = 0; i < fanLvl.length; i++) fanLvl[i] = p.getInt("fan" + i, 0);
        ach = p.getInt("ach", 0);
        taps = p.getLong("taps", 0);
        maxCombo = p.getInt("maxCombo", 0);
        eventsCaught = p.getInt("events", 0);
        if (p.contains("fans")) {
            fans = p.getLong("fans", 0);
            fansEarned = p.getLong("fansEarned", 0);
        } else { // older save: give fans for albums already released
            fans = fansEarned = 5L * albums;
        }
    }

    void save() {
        SharedPreferences.Editor e = getSharedPreferences("save", MODE_PRIVATE).edit()
            .putString("beats", String.valueOf(beats))
            .putString("total", String.valueOf(total))
            .putString("lifetime", String.valueOf(lifetime))
            .putInt("albums", albums)
            .putInt("tap", tapLevel)
            .putLong("time", System.currentTimeMillis());
        for (int i = 0; i < owned.length; i++) e.putInt("gear" + i, owned[i]);
        for (int i = 0; i < fanLvl.length; i++) e.putInt("fan" + i, fanLvl[i]);
        e.putInt("ach", ach).putLong("taps", taps).putInt("maxCombo", maxCombo)
         .putInt("events", eventsCaught).putLong("fans", fans).putLong("fansEarned", fansEarned);
        e.apply();
    }
}
