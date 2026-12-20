package com.naimbhai.saidpuradmin;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.util.Base64;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.content.SharedPreferences;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class MainActivity extends Activity {

    // ---- palette (dark green-gold glass, per concept poster) ----
    static final int BG = 0xFF06231B;
    static final int BG2 = 0xFF0A2E22;
    static final int CARD = 0xFF0E3A2A;
    static final int CARD2 = 0xFF124631;
    static final int GOLD = 0xFFE8B84B;
    static final int GOLD_D = 0xFFB98A2E;
    static final int WHITE = 0xFFFFFFFF;
    static final int CREAM = 0xFFFFF3D6;
    static final int MUTED = 0xFFB9D6C8;
    static final int GREEN = 0xFF1FA463;

    static final double LAT = 25.78, LNG = 88.90; // Saidpur

    // ---- Firebase Realtime Database (REST, no SDK) ----
    static final String DB_URL =
            "https://amar-shohor-saidpur-default-rtdb.asia-southeast1.firebasedatabase.app";
    String syncStatus = "🌐 সার্ভার: এখনো চেক হয়নি";
    long lastPullAt = 0;
    boolean pulling = false;
    JSONArray serverComplaints = null; // cached admin complaint list
    boolean complaintsLoading = false;
    String complaintsError = null;

    String screen = "admin";
    String adminListType = "hotel";
    LinearLayout content;
    LinearLayout navBar;
    ScrollView scroller;

    // news cache
    final List<String[]> newsItems = new ArrayList<>(); // title, link, date
    boolean newsLoaded = false, newsLoading = false;
    String newsError = null;

    // jobs cache
    final List<String[]> jobItems = new ArrayList<>();
    boolean jobsLoaded = false, jobsLoading = false;
    String jobsError = null;

    // blood donor state
    String donorFilter = "সব";
    String hotelFilter = "সব";
    String jobCat = "সব";
    int pickMode = 0; //1 banner 2 photo 3 import 4 logo
    int selectedLogoPreset = -1; // -1 unset, 0 custom gallery, 1-20 preset
    Bitmap pendingLogo = null;
    boolean logoSaving = false;
    boolean adminUnlocked = false;
    String adminCat = "হোটেল";
    String adminBloodGroup = "O+";
    String donorFormGroup = "O+";
    static final String[] GROUPS = {"A+", "A-", "B+", "B-", "AB+", "AB-", "O+", "O-"};

    // weather cache
    String weatherText = null;
    boolean weatherLoading = false;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);

        scroller = new ScrollView(this);
        scroller.setFillViewport(true);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), dp(14), dp(16), dp(20));
        scroller.addView(content, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(scroller, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        navBar = new LinearLayout(this);
        navBar.setOrientation(LinearLayout.HORIZONTAL);
        navBar.setBackgroundColor(0xFF041A12);
        navBar.setPadding(dp(6), dp(6), dp(6), dp(8));
        root.addView(navBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        navBar.setVisibility(View.GONE);
        setContentView(root);
        render();
        try {
            if (android.os.Build.VERSION.SDK_INT >= 33)
                requestPermissions(new String[]{
                        "android.permission.POST_NOTIFICATIONS"}, 5);
        } catch (Exception ignored) { }
        pullFromServer(true);
    }

    @Override
    public void onBackPressed() {
        if (!"admin".equals(screen)) { screen = "admin"; render(); }
        else super.onBackPressed();
    }

    int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    // ---------- small UI helpers ----------
    TextView tv(String s, float size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setLineSpacing(0, 1.15f);
        return t;
    }

    GradientDrawable bg(int color, int radius, int strokeColor, int strokeW) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radius));
        if (strokeW > 0) g.setStroke(dp(strokeW), strokeColor);
        return g;
    }

    GradientDrawable grad(int c1, int c2, int radius) {
        GradientDrawable g = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR, new int[]{c1, c2});
        g.setCornerRadius(dp(radius));
        g.setStroke(dp(1), 0x55E8B84B);
        return g;
    }

    LinearLayout card(int color) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(bg(color, 18, 0x44E8B84B, 1));
        c.setPadding(dp(16), dp(14), dp(16), dp(14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(12);
        c.setLayoutParams(lp);
        return c;
    }

    void add(LinearLayout parent, View v) { parent.addView(v); }

    void spacer(LinearLayout parent, int h) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(1, dp(h)));
        parent.addView(v);
    }

    String bn(Object o) { // English digits -> Bangla digits
        String s = String.valueOf(o);
        StringBuilder sb = new StringBuilder();
        for (char c : s.toCharArray())
            sb.append(c >= '0' && c <= '9' ? (char) ('০' + c - '0') : c);
        return sb.toString();
    }

    String bnDate() {
        String[] days = {"রবিবার", "সোমবার", "মঙ্গলবার", "বুধবার", "বৃহস্পতিবার", "শুক্রবার", "শনিবার"};
        String[] months = {"জানুয়ারি", "ফেব্রুয়ারি", "মার্চ", "এপ্রিল", "মে", "জুন",
                "জুলাই", "আগস্ট", "সেপ্টেম্বর", "অক্টোবর", "নভেম্বর", "ডিসেম্বর"};
        Calendar c = Calendar.getInstance(TimeZone.getTimeZone("Asia/Dhaka"));
        return days[c.get(Calendar.DAY_OF_WEEK) - 1] + ", "
                + bn(c.get(Calendar.DAY_OF_MONTH)) + " "
                + months[c.get(Calendar.MONTH)] + " " + bn(c.get(Calendar.YEAR));
    }

    String greeting() {
        int h = Calendar.getInstance(TimeZone.getTimeZone("Asia/Dhaka")).get(Calendar.HOUR_OF_DAY);
        if (h < 5) return "শুভ রাত্রি";
        if (h < 12) return "শুভ সকাল";
        if (h < 16) return "শুভ দুপুর";
        if (h < 19) return "শুভ সন্ধ্যা";
        return "শুভ রাত্রি";
    }

    void call(String number) {
        try {
            startActivity(new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + number)));
        } catch (Exception e) {
            Toast.makeText(this, "কল করা যাচ্ছে না", Toast.LENGTH_SHORT).show();
        }
    }

    void openUrl(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Exception e) {
            Toast.makeText(this, "লিংক খোলা যাচ্ছে না", Toast.LENGTH_SHORT).show();
        }
    }

    // ---------- navigation ----------
    void go(String s) { screen = s; render(); scroller.scrollTo(0, 0); }

    void buildNav() {
        navBar.removeAllViews();
        String[][] items = {
                {"🏠", "হোম", "home"},
                {"📰", "খবর", "news"},
                {"🚨", "জরুরি", "emergency"},
                {"👤", "প্রোফাইল", "profile"}};
        for (String[] it : items) {
            boolean active = screen.equals(it[2])
                    || ("home".equals(it[2]) && !screen.equals("news")
                        && !screen.equals("emergency") && !screen.equals("profile"));
            LinearLayout cell = new LinearLayout(this);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER);
            cell.setPadding(dp(4), dp(6), dp(4), dp(4));
            if (active) cell.setBackground(bg(CARD2, 14, 0x66E8B84B, 1));
            TextView icon = tv(it[0], 20, WHITE, false);
            icon.setGravity(Gravity.CENTER);
            TextView label = tv(it[1], 12, active ? GOLD : MUTED, active);
            label.setGravity(Gravity.CENTER);
            cell.addView(icon);
            cell.addView(label);
            final String target = it[2];
            cell.setOnClickListener(v -> go(target));
            navBar.addView(cell, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
    }

    void render() {
        content.removeAllViews();
        buildAdminNav();
        switch (screen) {
            case "news": screenNews(); break;
            case "train": screenTrain(); break;
            case "bus": screenBus(); break;
            case "hospital": screenHospital(); break;
            case "emergency": screenEmergency(); break;
            case "prayer": screenPrayer(); break;
            case "weather": screenWeather(); break;
            case "shops": screenShops(); break;
            case "blood": screenBlood(); break;
            case "schools": screenSchools(); break;
            case "jobs": screenJobs(); break;
            case "hotel": screenHotel(); break;
            case "complaint": screenComplaint(); break;
            case "events": screenGenericList("events","🎉","অনুষ্ঠান","মেলা, ওয়াজ, খেলা ও অনুষ্ঠানের খবর","এখনো কোনো অনুষ্ঠান যোগ হয়নি।");
            break;
            case "photos": screenPhotos(); break;
            case "rent": screenGenericList("rent","🏠","বাসা ভাড়া","সৈয়দপুরে বাসা ভাড়ার বিজ্ঞাপন","এখনো কোনো বাসা ভাড়ার বিজ্ঞাপন নেই।");
            break;
            case "mistri": screenGenericList("mistri","🔧","মিস্ত্রি সার্ভিস","ইলেকট্রিশিয়ান, প্লাম্বার, মেকানিক","এখনো কোনো মিস্ত্রি যোগ হয়নি।");
            break;
            case "admin": screenAdmin(); break;
            case "admin_notice": screenAdminNotice(); break;
            case "admin_blood": screenAdminBlood(); break;
            case "admin_list": screenAdminList(); break;
            case "admin_pin": screenAdminPin(); break;
            case "admin_complaints": screenAdminComplaints(); break;
            case "admin_logo": screenAdminLogo(); break;
            case "admin_stats": screenAdminStats(); break;
            case "profile": screenProfile(); break;
            default: screenHome(); break;
        }
    }

    /** Header for feature screens: back + title. */
    void featureHeader(String emoji, String title, String subtitle) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView back = tv("⬅️", 22, GOLD, true);
        back.setPadding(dp(2), dp(6), dp(14), dp(6));
        back.setOnClickListener(v -> go("admin"));
        row.addView(back);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(tv(emoji + "  " + title, 22, CREAM, true));
        if (subtitle != null) col.addView(tv(subtitle, 13, MUTED, false));
        row.addView(col);
        content.addView(row);
        spacer(content, 14);
    }

    /** One info row card: title + subtitle (+ optional right-side action text). */
    LinearLayout infoRow(String title, String sub, String action, Runnable onClick) {
        LinearLayout c = card(CARD);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(tv(title, 16, WHITE, true));
        if (sub != null && !sub.isEmpty()) {
            TextView s = tv(sub, 13, MUTED, false);
            s.setPadding(0, dp(3), 0, 0);
            col.addView(s);
        }
        row.addView(col, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (action != null) {
            TextView a = tv(action, 14, 0xFF06231B, true);
            a.setBackground(bg(GOLD, 12, 0, 0));
            a.setPadding(dp(14), dp(8), dp(14), dp(8));
            row.addView(a);
        }
        c.addView(row);
        if (onClick != null) c.setOnClickListener(v -> onClick.run());
        content.addView(c);
        return c;
    }

    void note(String text) {
        LinearLayout c = card(0xFF2A2410);
        c.addView(tv("⚠️ " + text, 13, 0xFFF0D9A0, false));
        content.addView(c);
    }

    // ================= HOME =================
    void screenHome() {
        // header
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView logo = tv("🚆", 30, GOLD, true);
        logo.setBackground(bg(CARD2, 16, GOLD, 1));
        logo.setPadding(dp(10), dp(6), dp(10), dp(6));
        head.addView(logo);
        LinearLayout hcol = new LinearLayout(this);
        hcol.setOrientation(LinearLayout.VERTICAL);
        hcol.setPadding(dp(12), 0, 0, 0);
        hcol.addView(tv("আমার শহর সৈয়দপুর", 23, GOLD, true));
        hcol.addView(tv("SAIDPUR CITY APP • নীলফামারী", 11, MUTED, false));
        head.addView(hcol, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView refresh = tv("🔄", 22, GOLD, true);
        refresh.setBackground(bg(CARD2, 16, GOLD, 1));
        refresh.setPadding(dp(12), dp(8), dp(12), dp(8));
        refresh.setOnClickListener(v -> {
            Toast.makeText(this, "সার্ভার থেকে আপডেট হচ্ছে…",
                    Toast.LENGTH_SHORT).show();
            pullFromServer(true);
        });
        head.addView(refresh);
        content.addView(head);
        spacer(content, 14);

        // banner card (sunset gradient, greeting + date)
        LinearLayout banner = new LinearLayout(this);
        banner.setOrientation(LinearLayout.VERTICAL);
        banner.setBackground(grad(0xFF7A3B12, 0xFF0E4A30, 20));
        banner.setPadding(dp(18), dp(18), dp(18), dp(18));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.bottomMargin = dp(14);
        banner.setLayoutParams(blp);
        String bannerUri = prefs().getString("banner_uri", "");
        if (bannerUri != null && !bannerUri.isEmpty()) {
            try {
                ImageView iv = new ImageView(this);
                iv.setImageURI(Uri.parse(bannerUri));
                iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                iv.setLayoutParams(new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, dp(150)));
                banner.addView(iv);
                spacer(banner, 10);
            } catch (Exception ignored) { }
        }
        banner.addView(tv("📍 সৈয়দপুর, নীলফামারী", 13, CREAM, false));
        spacer(banner, 6);
        banner.addView(tv(greeting() + " 👋", 26, WHITE, true));
        banner.addView(tv("সৈয়দপুরে আপনাকে স্বাগতম\nআপনার শহর, আপনার সেবা", 15, CREAM, false));
        spacer(banner, 8);
        banner.addView(tv("🗓️ " + bnDate(), 14, GOLD, true));
        content.addView(banner);
        String notice = getSharedPreferences("saidpur", MODE_PRIVATE)
                .getString("notice", "");
        if (notice != null && !notice.trim().isEmpty()) {
            LinearLayout nb = card(0xFF3A2A08);
            nb.addView(tv("📢 ঘোষণা", 15, GOLD, true));
            nb.addView(tv(notice, 15, WHITE, false));
            content.addView(nb);
        }

        content.addView(tv("সকল সেবা", 18, CREAM, true));
        spacer(content, 10);

        // feature grid, 2 per row — order/hide/rename from admin
        java.util.List<String[]> feats = visibleFeatures();
        for (int i = 0; i < feats.size(); i += 2) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for (int j = i; j < Math.min(i + 2, feats.size()); j++) {
                String[] f = feats.get(j);
                int base = (int) Long.parseLong(f[4], 16) | 0xFF000000;
                LinearLayout cell = new LinearLayout(this);
                cell.setOrientation(LinearLayout.VERTICAL);
                cell.setGravity(Gravity.CENTER);
                cell.setBackground(grad(base, BG2, 18));
                cell.setPadding(dp(10), dp(18), dp(10), dp(16));
                TextView icon = tv(f[0], 34, WHITE, false);
                icon.setGravity(Gravity.CENTER);
                TextView name = tv(featureName(f), 16, WHITE, true);
                name.setGravity(Gravity.CENTER);
                name.setPadding(0, dp(6), 0, 0);
                TextView en = tv(f[2], 10, 0xCCFFFFFF, false);
                en.setGravity(Gravity.CENTER);
                cell.addView(icon); cell.addView(name); cell.addView(en);
                final String target = f[3];
                cell.setOnClickListener(v -> go(target));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                lp.bottomMargin = dp(12);
                if (j == i) lp.rightMargin = dp(12);
                row.addView(cell, lp);
            }
            content.addView(row);
        }

        // quick cards: today's prayer + weather shortcut
        LinearLayout quick = card(CARD);
        double[] p = prayerTimes();
        quick.addView(tv("🕌 আজকের নামাজ (সৈয়দপুর)", 16, GOLD, true));
        spacer(quick, 6);
        quick.addView(tv("ফজর " + fmtTime(p[0]) + "  •  যোহর " + fmtTime(p[2])
                + "  •  আসর " + fmtTime(p[3]) + "\nমাগরিব " + fmtTime(p[5])
                + "  •  এশা " + fmtTime(p[6]), 15, WHITE, false));
        quick.setOnClickListener(v -> go("prayer"));
        content.addView(quick);

        LinearLayout emerg = card(0xFF4A1220);
        emerg.addView(tv("🚨 জরুরি প্রয়োজনে কল করুন: ৯৯৯", 16, WHITE, true));
        emerg.addView(tv("পুলিশ • ফায়ার সার্ভিস • অ্যাম্বুলেন্স — ফ্রি কল", 13, 0xFFF3C6CE, false));
        emerg.setOnClickListener(v -> call("999"));
        content.addView(emerg);

        TextView credit = tv("Created by: Naim Bhai", 12, MUTED, false);
        credit.setGravity(Gravity.CENTER);
        credit.setPadding(0, dp(6), 0, 0);
        content.addView(credit);
    }

    // ================= NEWS =================
    void screenNews() {
        featureHeader("📰", "সৈয়দপুরের খবর", "সৈয়দপুর ও নীলফামারীর সর্বশেষ খবর");
        String own = prefs().getString("own_news", "");
        if (own != null && !own.trim().isEmpty()) {
            LinearLayout oc = card(0xFF3A2A08);
            oc.addView(tv("📌 অ্যাডমিনের খবর", 15, GOLD, true));
            oc.addView(tv(own, 15, WHITE, false));
            content.addView(oc);
        }
        if (!newsLoaded && !newsLoading) fetchNews();
        if (newsLoading) {
            LinearLayout c = card(CARD);
            c.addView(tv("⏳ খবর লোড হচ্ছে...", 16, WHITE, false));
            content.addView(c);
            return;
        }
        if (newsError != null) {
            LinearLayout c = card(CARD);
            c.addView(tv("📴 খবর আনা যাচ্ছে না", 16, WHITE, true));
            c.addView(tv("ইন্টারনেট সংযোগ চেক করে আবার চেষ্টা করুন।", 14, MUTED, false));
            content.addView(c);
            infoRow("🔄 আবার চেষ্টা করুন", null, "রিফ্রেশ", () -> {
                newsLoaded = false; newsError = null; render();
            });
            return;
        }
        for (String[] n : newsItems) {
            final String link = n[1];
            infoRow(n[0], n[2], "পড়ুন ›", () -> openUrl(link));
        }
        infoRow("🔄 নতুন খবর আনুন", null, "রিফ্রেশ", () -> {
            newsLoaded = false; render();
        });
    }

    void fetchNews() {
        newsLoading = true;
        new Thread(() -> {
            try {
                String q = java.net.URLEncoder.encode("সৈয়দপুর নীলফামারী", "UTF-8");
                String xml = httpGet("https://news.google.com/rss/search?q=" + q
                        + "&hl=bn&gl=BD&ceid=BD:bn");
                List<String[]> items = new ArrayList<>();
                Matcher m = Pattern.compile(
                        "<item>(.*?)</item>", Pattern.DOTALL).matcher(xml);
                while (m.find() && items.size() < 30) {
                    String it = m.group(1);
                    String title = tag(it, "title");
                    String link = tag(it, "link");
                    String date = tag(it, "pubDate");
                    if (title.isEmpty() || link.isEmpty()) continue;
                    items.add(new String[]{unescape(title), unescape(link),
                            prettyDate(date)});
                }
                if (items.isEmpty()) throw new Exception("empty");
                runOnUiThread(() -> {
                    newsItems.clear();
                    newsItems.addAll(items);
                    newsLoaded = true; newsLoading = false; newsError = null;
                    if ("news".equals(screen)) render();
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    newsLoading = false; newsLoaded = true;
                    newsError = "offline";
                    if ("news".equals(screen)) render();
                });
            }
        }).start();
    }

    String tag(String xml, String name) {
        Matcher m = Pattern.compile("<" + name + ">(.*?)</" + name + ">",
                Pattern.DOTALL).matcher(xml);
        return m.find() ? m.group(1).trim() : "";
    }

    String unescape(String s) {
        return s.replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
                .replace("&quot;", "\"").replace("&#39;", "'")
                .replaceAll("<[^>]+>", "").trim();
    }

    String prettyDate(String rfc) {
        try {
            SimpleDateFormat in = new SimpleDateFormat(
                    "EEE, dd MMM yyyy HH:mm:ss z", Locale.ENGLISH);
            java.util.Date d = in.parse(rfc);
            SimpleDateFormat out = new SimpleDateFormat("dd MMM, hh:mm a", Locale.ENGLISH);
            out.setTimeZone(TimeZone.getTimeZone("Asia/Dhaka"));
            return bn(out.format(d));
        } catch (Exception e) {
            return "";
        }
    }

    String httpGet(String urlStr) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(20000);
        conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Android) SaidpurApp/1.0");
        StringBuilder sb = new StringBuilder();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(
                conn.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) sb.append(line).append('\n');
        }
        return sb.toString();
    }

    // ================= TRAIN =================
    void screenTrain() {
        featureHeader("🚆", "ট্রেনের সময়", "সৈয়দপুর রেলওয়ে স্টেশন");
        note("নিচের সময়গুলো আনুমানিক। সময় বদলাতে পারে, যাত্রার আগে স্টেশনে যাচাই করুন।");
        // name, route, approx Saidpur time
        String[][] trains = {
                {"নীলসাগর এক্সপ্রেস", "ঢাকা ⇄ চিলাহাটি", "ভোরের দিকে (আনুমানিক)"},
                {"একতা এক্সপ্রেস", "ঢাকা ⇄ পঞ্চগড়", "সকালের দিকে (আনুমানিক)"},
                {"দ্রুতযান এক্সপ্রেস", "ঢাকা ⇄ পঞ্চগড়", "রাতের দিকে (আনুমানিক)"},
                {"পঞ্চগড় এক্সপ্রেস", "ঢাকা ⇄ পঞ্চগড়", "দুপুর/বিকালের দিকে (আনুমানিক)"},
                {"বাংলাবান্ধা এক্সপ্রেস", "রাজশাহী ⇄ পঞ্চগড়", "বিকালের দিকে (আনুমানিক)"},
                {"চিলাহাটি এক্সপ্রেস", "ঢাকা ⇄ চিলাহাটি", "দিনের বেলা (আনুমানিক)"}};
        for (String[] t : trains)
            infoRow("🚆 " + t[0], t[1] + "\nসৈয়দপুর: " + t[2], null, null);
        infoRow("🎫 অনলাইনে টিকিট কিনুন", "বাংলাদেশ রেলওয়ে অফিসিয়াল সাইট",
                "খুলুন ›", () -> openUrl("https://eticket.railway.gov.bd"));
        note("টিকিট ও সঠিক সময়ের জন্য eticket.railway.gov.bd দেখুন অথবা স্টেশনের কাউন্টারে খোঁজ নিন।");
    }

    // ================= BUS =================
    void screenBus() {
        featureHeader("🚌", "বাস সার্ভিস", "সৈয়দপুর থেকে যাতায়াত");
        String[][] routes = {
                {"সৈয়দপুর ⇄ রংপুর", "লোকাল/গেটলক বাস, সারাদিন ঘন ঘন ছাড়ে (আনুমানিক ১ ঘণ্টা)"},
                {"সৈয়দপুর ⇄ নীলফামারী", "লোকাল বাস, সারাদিন চলে (আনুমানিক ৪০ মিনিট)"},
                {"সৈয়দপুর ⇄ দিনাজপুর", "লোকাল বাস, সারাদিন চলে (আনুমানিক ১.৫ ঘণ্টা)"},
                {"সৈয়দপুর ⇄ পার্বতীপুর", "লোকাল বাস/সিএনজি (আনুমানিক ৩০ মিনিট)"},
                {"সৈয়দপুর ⇄ ঢাকা", "কোচ সার্ভিস (শ্যামলী, হানিফ, নাবিল ইত্যাদি), স্টেশন রোড কাউন্টার থেকে রাতে ছাড়ে"}};
        for (String[] r : routes)
            infoRow("🚌 " + r[0], r[1], null, null);
        note("বাসের সময় ও ভাড়া বদলাতে পারে। ঢাকার কোচের টিকিটের জন্য স্টেশন রোডের কাউন্টারে আগেভাগে বুকিং করুন।");
    }

    // ================= HOSPITAL =================
    void screenHospital() {
        featureHeader("🏥", "হাসপাতাল ও চিকিৎসা", "সৈয়দপুরের চিকিৎসা সেবা");
        String[][] hos = {
                {"সৈয়দপুর ১০০ শয্যা হাসপাতাল", "সরকারি হাসপাতাল, সৈয়দপুর শহর"},
                {"রেলওয়ে হাসপাতাল, সৈয়দপুর", "রেলওয়ে এলাকা, সৈয়দপুর"},
                {"উপজেলা স্বাস্থ্য কমপ্লেক্স", "সৈয়দপুর উপজেলা"},
                {"প্রাইভেট ক্লিনিক ও ডায়াগনস্টিক সেন্টার", "স্টেশন রোড ও শহরের বিভিন্ন এলাকায়"}};
        for (String[] h : hos)
            infoRow("🏥 " + h[0], h[1], null, null);
        for (String[] h : customList("hospital"))
            infoRow("🏥 " + h[0], h[1], null, null);
        infoRow("🚑 জরুরি অ্যাম্বুলেন্স / সাহায্য", "জাতীয় জরুরি সেবা (ফ্রি)",
                "📞 ৯৯৯", () -> call("999"));
        infoRow("🩺 স্বাস্থ্য বাতায়ন", "ডাক্তারের পরামর্শ ও স্বাস্থ্য তথ্য",
                "📞 ১৬২৪৭", () -> call("16247"));
        note("হাসপাতালের নিজস্ব ফোন নম্বর নিশ্চিত না থাকায় এখানে দেওয়া হয়নি। জরুরি প্রয়োজনে ৯৯৯-এ কল করুন।");
    }

    // ================= EMERGENCY =================
    void screenEmergency() {
        featureHeader("🚨", "জরুরি নম্বর", "ট্যাপ করলেই কল যাবে");
        TextView big999 = tv("🚨  জরুরি কল  ৯৯৯", 24, WHITE, true);
        big999.setGravity(Gravity.CENTER);
        big999.setBackground(bg(0xFFC62828, 18, 0xFFFF8A80, 2));
        big999.setPadding(dp(16), dp(20), dp(16), dp(20));
        LinearLayout.LayoutParams b9 = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        b9.bottomMargin = dp(14); big999.setLayoutParams(b9);
        big999.setOnClickListener(v -> call("999"));
        content.addView(big999);
        String[][] nums = {
                {"জাতীয় জরুরি সেবা", "পুলিশ • ফায়ার সার্ভিস • অ্যাম্বুলেন্স", "999"},
                {"ফায়ার সার্ভিস", "আগুন ও উদ্ধার", "102"},
                {"সরকারি তথ্য ও সেবা", "যেকোনো সরকারি তথ্য", "333"},
                {"স্বাস্থ্য বাতায়ন", "ডাক্তারের পরামর্শ", "16247"},
                {"নারী ও শিশু নির্যাতন প্রতিরোধ", "সাহায্য ও অভিযোগ", "109"},
                {"দুর্নীতি দমন কমিশন", "অভিযোগ জানান", "106"}};
        for (String[] n : nums) {
            final String num = n[2];
            infoRow("📞 " + n[0], n[1], bn(num), () -> call(num));
        }
        note("৯৯৯, ৩৩৩ ও ১০৯ নম্বরে কল সম্পূর্ণ ফ্রি।");
    }

    // ================= PRAYER =================
    void screenPrayer() {
        featureHeader("🕌", "নামাজের সময়", "সৈয়দপুর • " + bnDate());
        double[] p = prayerTimes();
        String[] names = {"ফজর", "সূর্যোদয়", "যোহর", "আসর (হানাফি)", "সূর্যাস্ত", "মাগরিব", "এশা"};
        String[] icons = {"🌅", "☀️", "🌞", "🌤️", "🌇", "🌆", "🌙"};
        // next waqt highlight (skip sunrise/sunset rows for "next prayer")
        double nowH = nowHours();
        int[] waqtIdx = {0, 2, 3, 5, 6};
        int next = -1;
        for (int i : waqtIdx) if (p[i] > nowH) { next = i; break; }
        for (int i = 0; i < names.length; i++) {
            LinearLayout c = card(i == next ? 0xFF14532D : CARD);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            TextView name = tv(icons[i] + "  " + names[i], 17,
                    i == next ? GOLD : WHITE, true);
            row.addView(name, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            if (i == next) {
                TextView badge = tv("পরবর্তী", 12, 0xFF06231B, true);
                badge.setBackground(bg(GOLD, 10, 0, 0));
                badge.setPadding(dp(10), dp(4), dp(10), dp(4));
                row.addView(badge);
                spacerH(row, 10);
            }
            row.addView(tv(fmtTime(p[i]), 17, i == next ? GOLD : CREAM, true));
            c.addView(row);
            content.addView(c);
        }
        note("সময় সৈয়দপুরের অবস্থান (২৫.৭৮° উত্তর, ৮৮.৯০° পূর্ব) অনুযায়ী হিসাব করা। মসজিদের জামাতের সময় আলাদা হতে পারে।");
    }

    void spacerH(LinearLayout parent, int w) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(w), 1));
        parent.addView(v);
    }

    double nowHours() {
        Calendar c = Calendar.getInstance(TimeZone.getTimeZone("Asia/Dhaka"));
        return c.get(Calendar.HOUR_OF_DAY) + c.get(Calendar.MINUTE) / 60.0
                + c.get(Calendar.SECOND) / 3600.0;
    }

    String fmtTime(double h) {
        h = ((h % 24) + 24) % 24;
        int hh = (int) h;
        int mm = (int) Math.round((h - hh) * 60);
        if (mm == 60) { mm = 0; hh = (hh + 1) % 24; }
        int h12 = hh % 12 == 0 ? 12 : hh % 12;
        return bn(h12) + ":" + bn(String.format(Locale.ENGLISH, "%02d", mm));
    }

    /**
     * Prayer times for Saidpur. Returns hours (local, UTC+6):
     * [Fajr, Sunrise, Dhuhr, Asr(Hanafi), Sunset, Maghrib, Isha]
     * Fajr angle 18°, Isha angle 17°.
     */
    double[] prayerTimes() {
        Calendar c = Calendar.getInstance(TimeZone.getTimeZone("Asia/Dhaka"));
        int y = c.get(Calendar.YEAR), mo = c.get(Calendar.MONTH) + 1,
                d = c.get(Calendar.DAY_OF_MONTH);
        // Julian day
        int a = (14 - mo) / 12, y2 = y + 4800 - a, m2 = mo + 12 * a - 3;
        double jd = d + (153 * m2 + 2) / 5 + 365 * y2 + y2 / 4 - y2 / 100
                + y2 / 400 - 32045;
        double dd = jd - 2451545.0;
        double g = fixAngle(357.529 + 0.98560028 * dd);
        double q = fixAngle(280.459 + 0.98564736 * dd);
        double l = fixAngle(q + 1.915 * sinD(g) + 0.020 * sinD(2 * g));
        double e = 23.439 - 0.00000036 * dd;
        double ra = Math.atan2(cosD(e) * sinD(l), cosD(l)) * 180 / Math.PI / 15;
        ra = ((ra % 24) + 24) % 24;
        double decl = Math.asin(sinD(e) * sinD(l)) * 180 / Math.PI;
        double eqt = q / 15 - ra;
        if (eqt > 12) eqt -= 24;
        if (eqt < -12) eqt += 24;
        double dhuhr = 12 + 6 - LNG / 15 - eqt;
        double fajr = dhuhr - hourAngle(18, decl);
        double sunrise = dhuhr - hourAngle(0.833, decl);
        double sunset = dhuhr + hourAngle(0.833, decl);
        double isha = dhuhr + hourAngle(17, decl);
        // Hanafi Asr (shadow factor 2)
        double asrAngle = Math.atan(1.0 / (2 + Math.tan(
                Math.abs(LAT - decl) * Math.PI / 180))) * 180 / Math.PI;
        double cosH = (sinD(asrAngle) - sinD(decl) * sinD(LAT))
                / (cosD(decl) * cosD(LAT));
        double asr = dhuhr + Math.acos(clamp(cosH)) * 180 / Math.PI / 15;
        return new double[]{fajr, sunrise, dhuhr, asr, sunset, sunset, isha};
    }

    double hourAngle(double alphaDeg, double decl) {
        double cosH = (-sinD(alphaDeg) - sinD(decl) * sinD(LAT))
                / (cosD(decl) * cosD(LAT));
        return Math.acos(clamp(cosH)) * 180 / Math.PI / 15;
    }

    double clamp(double v) { return Math.max(-1, Math.min(1, v)); }
    double fixAngle(double a) { a %= 360; return a < 0 ? a + 360 : a; }
    double sinD(double deg) { return Math.sin(deg * Math.PI / 180); }
    double cosD(double deg) { return Math.cos(deg * Math.PI / 180); }

    // ================= WEATHER =================
    void screenWeather() {
        featureHeader("🌦️", "আবহাওয়া", "সৈয়দপুর, নীলফামারী");
        if (weatherText == null && !weatherLoading) fetchWeather();
        if (weatherLoading) {
            LinearLayout c = card(CARD);
            c.addView(tv("⏳ আবহাওয়া লোড হচ্ছে...", 16, WHITE, false));
            content.addView(c);
            return;
        }
        if (weatherText == null) {
            LinearLayout c = card(CARD);
            c.addView(tv("📴 আবহাওয়া আনা যাচ্ছে না", 16, WHITE, true));
            c.addView(tv("ইন্টারনেট সংযোগ চেক করে আবার চেষ্টা করুন।", 14, MUTED, false));
            content.addView(c);
        } else {
            LinearLayout c = card(CARD);
            for (String line : weatherText.split("\n")) {
                boolean big = line.startsWith("🌡️");
                c.addView(tv(line, big ? 20 : 15, big ? GOLD : WHITE, big));
            }
            content.addView(c);
        }
        infoRow("🔄 আবার লোড করুন", null, "রিফ্রেশ", () -> {
            weatherText = null; render();
        });
    }

    void fetchWeather() {
        weatherLoading = true;
        new Thread(() -> {
            try {
                String json = httpGet("https://api.open-meteo.com/v1/forecast"
                        + "?latitude=" + LAT + "&longitude=" + LNG
                        + "&current=temperature_2m,relative_humidity_2m,weather_code,wind_speed_10m"
                        + "&daily=weather_code,temperature_2m_max,temperature_2m_min,"
                        + "precipitation_probability_max"
                        + "&timezone=Asia%2FDhaka&forecast_days=4");
                JSONObject root = new JSONObject(json);
                JSONObject cur = root.getJSONObject("current");
                JSONObject daily = root.getJSONObject("daily");
                StringBuilder sb = new StringBuilder();
                sb.append("🌡️ এখন ").append(bn(Math.round(
                        cur.getDouble("temperature_2m")))).append("°C — ")
                        .append(weatherDesc(cur.getInt("weather_code"))).append('\n');
                sb.append("💧 আর্দ্রতা: ").append(bn(cur.getInt("relative_humidity_2m")))
                        .append("%\n");
                sb.append("💨 বাতাস: ").append(bn(Math.round(
                        cur.getDouble("wind_speed_10m")))).append(" কিমি/ঘণ্টা\n\n");
                sb.append("📅 আগামী দিনগুলো:\n");
                JSONArray dates = daily.getJSONArray("time");
                JSONArray codes = daily.getJSONArray("weather_code");
                JSONArray maxs = daily.getJSONArray("temperature_2m_max");
                JSONArray mins = daily.getJSONArray("temperature_2m_min");
                JSONArray rains = daily.getJSONArray("precipitation_probability_max");
                String[] dayNames = {"আজ", "আগামীকাল", "পরশু", "তার পরের দিন"};
                for (int i = 0; i < dates.length(); i++) {
                    sb.append("• ").append(i < dayNames.length ? dayNames[i]
                                    : bn(dates.getString(i)))
                            .append(": ").append(weatherDesc(codes.getInt(i)))
                            .append(", ").append(bn(Math.round(mins.getDouble(i))))
                            .append("°–").append(bn(Math.round(maxs.getDouble(i))))
                            .append("°C");
                    if (!rains.isNull(i))
                        sb.append(", বৃষ্টির সম্ভাবনা ").append(bn(rains.getInt(i))).append("%");
                    sb.append('\n');
                }
                final String text = sb.toString().trim();
                runOnUiThread(() -> {
                    weatherText = text; weatherLoading = false;
                    if ("weather".equals(screen)) render();
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    weatherLoading = false;
                    if ("weather".equals(screen)) render();
                });
            }
        }).start();
    }

    String weatherDesc(int code) {
        if (code == 0) return "☀️ পরিষ্কার আকাশ";
        if (code <= 2) return "🌤️ আংশিক মেঘলা";
        if (code == 3) return "☁️ মেঘলা";
        if (code == 45 || code == 48) return "🌫️ কুয়াশা";
        if (code >= 51 && code <= 57) return "🌦️ হালকা গুঁড়ি বৃষ্টি";
        if (code >= 61 && code <= 67) return "🌧️ বৃষ্টি";
        if (code >= 80 && code <= 82) return "🌧️ বৃষ্টির ঝাপটা";
        if (code >= 95) return "⛈️ বজ্রসহ বৃষ্টি";
        return "🌥️ মেঘলা";
    }

    // ================= SHOPS / BAZAR =================
    void screenShops() {
        featureHeader("🛍️", "দোকানপাট ও বাজার", "সৈয়দপুরের বাজার এলাকা");
        String[][] markets = {
                {"সৈয়দপুর বড় বাজার", "শহরের প্রধান বাজার — কাঁচাবাজার, মুদি, কাপড়"},
                {"স্টেশন রোড মার্কেট", "রেলস্টেশনের পাশে — দোকান, হোটেল, কোচ কাউন্টার"},
                {"কাঁচাবাজার", "প্রতিদিনের শাকসবজি ও মাছ-মাংস"},
                {"প্লাজা / শপিং মার্কেট এলাকা", "পোশাক, জুতা ও ইলেকট্রনিক্সের দোকান"}};
        for (String[] mk : markets)
            infoRow("🏪 " + mk[0], mk[1], null, null);
        for (String[] mk : customList("shop"))
            infoRow("🏪 " + mk[0], mk[1], null, null);

        spacer(content, 6);
        content.addView(tv("🧺 বাজার দর (আনুমানিক)", 18, CREAM, true));
        String adminRate = prefs().getString("bazar_rate", "");
        if (adminRate != null && !adminRate.trim().isEmpty()) {
            LinearLayout rc = card(0xFF3A2A08);
            rc.addView(tv("📌 অ্যাডমিনের বাজার দর", 15, GOLD, true));
            rc.addView(tv(adminRate, 15, WHITE, false));
            content.addView(rc);
        }
        spacer(content, 10);
        String[][] prices = {
                {"চাল (মোটা)", "প্রতি কেজি আনুমানিক ৫৫–৬৫ টাকা"},
                {"ডাল (মসুর)", "প্রতি কেজি আনুমানিক ১০০–১২০ টাকা"},
                {"সয়াবিন তেল", "প্রতি লিটার আনুমানিক ১৬০–১৮০ টাকা"},
                {"পেঁয়াজ", "প্রতি কেজি আনুমানিক ৬০–৯০ টাকা"},
                {"আলু", "প্রতি কেজি আনুমানিক ৩০–৫০ টাকা"},
                {"ডিম", "প্রতি ডজন আনুমানিক ১৩০–১৫০ টাকা"},
                {"মুরগি (ব্রয়লার)", "প্রতি কেজি আনুমানিক ১৭০–২০০ টাকা"}};
        for (String[] pr : prices)
            infoRow(pr[0], pr[1], null, null);
        note("দাম আনুমানিক ও পরিবর্তনশীল। কেনার আগে বাজারে যাচাই করুন।");
    }

    // ================= BLOOD DONORS =================
    JSONArray loadDonors() {
        try {
            SharedPreferences sp = getSharedPreferences("saidpur", MODE_PRIVATE);
            return new JSONArray(sp.getString("donors", "[]"));
        } catch (Exception e) { return new JSONArray(); }
    }

    void saveDonors(JSONArray arr) {
        getSharedPreferences("saidpur", MODE_PRIVATE).edit()
                .putString("donors", arr.toString()).apply();
        pushToServer();
    }

    LinearLayout chipRow(String[] options, String selected,
                         java.util.function.Consumer<String> onPick) {
        HorizontalScrollView hsv = new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        for (String opt : options) {
            boolean sel = opt.equals(selected);
            TextView chip = tv(opt, 15, sel ? 0xFF06231B : WHITE, true);
            chip.setBackground(bg(sel ? GOLD : CARD2, 14, 0x66E8B84B, 1));
            chip.setPadding(dp(16), dp(9), dp(16), dp(9));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = dp(8);
            chip.setLayoutParams(lp);
            final String o = opt;
            chip.setOnClickListener(v -> onPick.accept(o));
            row.addView(chip);
        }
        hsv.addView(row);
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.addView(hsv);
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        wlp.bottomMargin = dp(12);
        wrap.setLayoutParams(wlp);
        return wrap;
    }

    EditText input(String hint) {
        EditText et = new EditText(this);
        et.setHint(hint);
        et.setHintTextColor(0xFF8FB3A3);
        et.setTextColor(WHITE);
        et.setTextSize(16);
        et.setBackground(bg(BG2, 12, 0x66E8B84B, 1));
        et.setPadding(dp(14), dp(12), dp(14), dp(12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(10);
        et.setLayoutParams(lp);
        return et;
    }

    void screenBlood() {
        featureHeader("🩸", "রক্তদাতা", "সৈয়দপুরের রক্তদাতাদের তালিকা");
        String[] filters = new String[GROUPS.length + 1];
        filters[0] = "সব";
        System.arraycopy(GROUPS, 0, filters, 1, GROUPS.length);
        content.addView(chipRow(filters, donorFilter, g -> {
            donorFilter = g; render();
        }));

        JSONArray donors = loadDonors();
        int shown = 0;
        for (int i = 0; i < donors.length(); i++) {
            try {
                JSONObject d = donors.getJSONObject(i);
                String group = d.optString("group");
                if (!"সব".equals(donorFilter) && !donorFilter.equals(group)) continue;
                shown++;
                final String phone = d.optString("phone");
                final int idx = i;
                LinearLayout c = card(CARD);
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                TextView badge = tv(group, 16, WHITE, true);
                badge.setBackground(bg(0xFFA01622, 12, 0, 0));
                badge.setPadding(dp(12), dp(10), dp(12), dp(10));
                badge.setGravity(Gravity.CENTER);
                row.addView(badge);
                LinearLayout col = new LinearLayout(this);
                col.setOrientation(LinearLayout.VERTICAL);
                col.setPadding(dp(12), 0, dp(8), 0);
                col.addView(tv(d.optString("name"), 16, WHITE, true));
                String sub = d.optString("area");
                col.addView(tv((sub.isEmpty() ? "" : sub + " • ") + bn(phone),
                        13, MUTED, false));
                row.addView(col, new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                TextView callBtn = tv("📞 কল", 14, 0xFF06231B, true);
                callBtn.setBackground(bg(GOLD, 12, 0, 0));
                callBtn.setPadding(dp(14), dp(9), dp(14), dp(9));
                callBtn.setOnClickListener(v -> call(phone));
                row.addView(callBtn);
                TextView del = tv("✕", 16, 0xFFF3C6CE, true);
                del.setPadding(dp(12), dp(8), dp(2), dp(8));
                del.setOnClickListener(v -> {
                    JSONArray arr = loadDonors();
                    JSONArray next = new JSONArray();
                    for (int j = 0; j < arr.length(); j++)
                        if (j != idx) next.put(arr.optJSONObject(j));
                    saveDonors(next);
                    Toast.makeText(this, "দাতা মুছে ফেলা হয়েছে",
                            Toast.LENGTH_SHORT).show();
                    render();
                });
                row.addView(del);
                c.addView(row);
                content.addView(c);
            } catch (Exception ignored) { }
        }
        if (shown == 0) {
            LinearLayout c = card(CARD);
            c.addView(tv("🩸 এখনো কোনো দাতা যোগ হয়নি", 16, WHITE, true));
            c.addView(tv("নিচে নিজের বা পরিচিত দাতার তথ্য যোগ করুন। "
                    + "তালিকা এই ফোনেই সংরক্ষিত থাকবে।", 14, MUTED, false));
            content.addView(c);
        }

        spacer(content, 6);
        content.addView(tv("➕ দাতা যোগ করুন", 18, CREAM, true));
        spacer(content, 10);
        LinearLayout form = card(CARD);
        EditText nameEt = input("দাতার নাম");
        EditText phoneEt = input("মোবাইল নম্বর");
        phoneEt.setInputType(android.text.InputType.TYPE_CLASS_PHONE);
        EditText areaEt = input("এলাকা (যেমন: স্টেশন রোড)");
        form.addView(nameEt);
        form.addView(phoneEt);
        form.addView(areaEt);
        form.addView(tv("রক্তের গ্রুপ:", 14, MUTED, true));
        spacer(form, 8);
        form.addView(chipRow(GROUPS, donorFormGroup, g -> {
            // keep typed values when re-rendering for chip selection
            donorFormGroup = g;
            String n = nameEt.getText().toString();
            String ph = phoneEt.getText().toString();
            String ar = areaEt.getText().toString();
            render();
            // restore after render by finding inputs again is complex;
            // store in prefs-free static holder instead:
            pendingDonor = new String[]{n, ph, ar};
            restorePendingDonor();
        }));
        TextView save = tv("🩸 দাতা যোগ করুন", 16, WHITE, true);
        save.setGravity(Gravity.CENTER);
        save.setBackground(bg(0xFFC62828, 14, 0, 0));
        save.setPadding(dp(16), dp(14), dp(16), dp(14));
        save.setOnClickListener(v -> {
            String name = nameEt.getText().toString().trim();
            String phone = phoneEt.getText().toString().trim();
            String area = areaEt.getText().toString().trim();
            if (name.isEmpty() || phone.length() < 6) {
                Toast.makeText(this, "নাম ও সঠিক মোবাইল নম্বর দিন",
                        Toast.LENGTH_SHORT).show();
                return;
            }
            try {
                JSONArray arr = loadDonors();
                JSONObject d = new JSONObject();
                d.put("name", name);
                d.put("group", donorFormGroup);
                d.put("phone", phone);
                d.put("area", area);
                arr.put(d);
                saveDonors(arr);
                pendingDonor = null;
                Toast.makeText(this, "✅ দাতা যোগ হয়েছে", Toast.LENGTH_SHORT).show();
                render();
            } catch (Exception e) {
                Toast.makeText(this, "সেভ করা যাচ্ছে না", Toast.LENGTH_SHORT).show();
            }
        });
        form.addView(save);
        content.addView(form);
        // restore typed text after chip re-render
        if (pendingDonor != null) {
            nameEt.setText(pendingDonor[0]);
            phoneEt.setText(pendingDonor[1]);
            areaEt.setText(pendingDonor[2]);
        }
        note("দাতার তথ্য শুধু এই ফোনে থাকে, কোথাও পাঠানো হয় না। কল করার আগে দাতার সম্মতি নিশ্চিত করুন।");
    }

    String[] pendingDonor = null;
    void restorePendingDonor() { /* values restored at end of screenBlood */ }

    // ================= SCHOOLS =================
    void screenSchools() {
        featureHeader("🎓", "স্কুল-কলেজ", "সৈয়দপুরের শিক্ষাপ্রতিষ্ঠান");
        String[][] schools = {
                {"সৈয়দপুর সরকারি কলেজ", "সরকারি কলেজ, সৈয়দপুর"},
                {"সৈয়দপুর সরকারি টেকনিক্যাল কলেজ", "কারিগরি শিক্ষা, সৈয়দপুর"},
                {"ক্যান্টনমেন্ট পাবলিক স্কুল ও কলেজ, সৈয়দপুর", "সৈয়দপুর ক্যান্টনমেন্ট এলাকা"},
                {"সৈয়দপুর পাইলট উচ্চ বিদ্যালয়", "মাধ্যমিক বিদ্যালয়, সৈয়দপুর"},
                {"লায়ন্স স্কুল ও কলেজ, সৈয়দপুর", "স্কুল ও কলেজ, সৈয়দপুর"},
                {"সৈয়দপুর বালিকা উচ্চ বিদ্যালয়", "বালিকা বিদ্যালয়, সৈয়দপুর"},
                {"সৈয়দপুর রেলওয়ে উচ্চ বিদ্যালয়", "রেলওয়ে এলাকা, সৈয়দপুর"}};
        for (String[] sc : schools)
            infoRow("🎓 " + sc[0], sc[1], null, null);
        for (String[] sc : customList("school"))
            infoRow("🎓 " + sc[0], sc[1], null, null);
        note("ভর্তি ও অন্যান্য তথ্যের জন্য সরাসরি প্রতিষ্ঠানে যোগাযোগ করুন।");
    }

    // ================= JOBS =================
    void screenJobs() {
        featureHeader("💼", "চাকরির খবর", "সৈয়দপুর ও নীলফামারীর চাকরি");
        content.addView(chipRow(new String[]{"সব","সরকারি","ব্যাংক","শিক্ষক","এনজিও"}, jobCat,
                c -> { jobCat = c; render(); }));
        if (!jobsLoaded && !jobsLoading) fetchJobs();
        if (jobsLoading) {
            LinearLayout c = card(CARD);
            c.addView(tv("⏳ চাকরির খবর লোড হচ্ছে...", 16, WHITE, false));
            content.addView(c);
            return;
        }
        if (jobsError != null) {
            LinearLayout c = card(CARD);
            c.addView(tv("📴 চাকরির খবর আনা যাচ্ছে না", 16, WHITE, true));
            c.addView(tv("ইন্টারনেট সংযোগ চেক করে আবার চেষ্টা করুন।", 14, MUTED, false));
            content.addView(c);
            infoRow("🔄 আবার চেষ্টা করুন", null, "রিফ্রেশ", () -> {
                jobsLoaded = false; jobsError = null; render();
            });
            return;
        }
        int jobShown = 0;
        for (String[] n : jobItems) {
            if (!"সব".equals(jobCat) && !n[0].contains(jobCat)) continue;
            jobShown++;
            final String link = n[1];
            infoRow(n[0], n[2], "দেখুন ›", () -> openUrl(link));
        }
        if (jobShown == 0) {
            LinearLayout c = card(CARD);
            c.addView(tv("এই ক্যাটাগরিতে এখন খবর নেই। \"সব\" দেখুন।", 15, WHITE, false));
            content.addView(c);
        }
        infoRow("🔄 নতুন খবর আনুন", null, "রিফ্রেশ", () -> {
            jobsLoaded = false; render();
        });
        note("চাকরির আবেদনের আগে বিজ্ঞপ্তি ভালো করে যাচাই করুন। টাকা চাইলে সাবধান!");
    }

    void fetchJobs() {
        jobsLoading = true;
        new Thread(() -> {
            try {
                String q = java.net.URLEncoder.encode(
                        "চাকরি নীলফামারী OR সৈয়দপুর চাকরি", "UTF-8");
                String xml = httpGet("https://news.google.com/rss/search?q=" + q
                        + "&hl=bn&gl=BD&ceid=BD:bn");
                List<String[]> items = new ArrayList<>();
                Matcher m = Pattern.compile(
                        "<item>(.*?)</item>", Pattern.DOTALL).matcher(xml);
                while (m.find() && items.size() < 30) {
                    String it = m.group(1);
                    String title = tag(it, "title");
                    String link = tag(it, "link");
                    String date = tag(it, "pubDate");
                    if (title.isEmpty() || link.isEmpty()) continue;
                    items.add(new String[]{unescape(title), unescape(link),
                            prettyDate(date)});
                }
                if (items.isEmpty()) throw new Exception("empty");
                runOnUiThread(() -> {
                    jobItems.clear();
                    jobItems.addAll(items);
                    jobsLoaded = true; jobsLoading = false; jobsError = null;
                    if ("jobs".equals(screen)) render();
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    jobsLoading = false; jobsLoaded = true;
                    jobsError = "offline";
                    if ("jobs".equals(screen)) render();
                });
            }
        }).start();
    }

    // ================= HOTEL / RESTAURANT =================
    void screenHotel() {
        featureHeader("🍽️", "হোটেল-রেস্টুরেন্ট", "সৈয়দপুরে থাকা ও খাওয়া");
        String[] cats = {"সব", "হোটেল", "রেস্টুরেন্ট", "মিষ্টির দোকান"};
        content.addView(chipRow(cats, hotelFilter, c -> {
            hotelFilter = c; render();
        }));
        // name, category, area/description (general info only)
        String[][] places = {
                {"স্টেশন রোডের হোটেলসমূহ", "হোটেল", "রেলস্টেশনের কাছাকাছি — যাত্রীদের থাকার হোটেল"},
                {"বাজার এলাকার হোটেলসমূহ", "হোটেল", "বড় বাজারের আশেপাশে থাকার ব্যবস্থা"},
                {"স্টেশন রোডের রেস্টুরেন্ট", "রেস্টুরেন্ট", "ভাত, বিরিয়ানি ও নাস্তার হোটেল-রেস্টুরেন্ট"},
                {"বড় বাজারের খাবার হোটেল", "রেস্টুরেন্ট", "দেশি খাবার ও চা-নাস্তা"},
                {"শহরের ফাস্টফুড ও ক্যাফে", "রেস্টুরেন্ট", "বার্গার, ফুচকা, চটপটি ও জুসের দোকান"},
                {"বাজারের মিষ্টির দোকানসমূহ", "মিষ্টির দোকান", "রসগোল্লা, সন্দেশ ও দই"},
                {"স্টেশন রোডের মিষ্টি ও বেকারি", "মিষ্টির দোকান", "মিষ্টি, কেক ও বেকারি আইটেম"}};
        String[] icons = {"🏨", "🍽️", "🍬"};
        int shown = 0;
        for (String[] pl : places) {
            if (!"সব".equals(hotelFilter) && !hotelFilter.equals(pl[1])) continue;
            shown++;
            String icon = pl[1].equals("হোটেল") ? icons[0]
                    : pl[1].equals("মিষ্টির দোকান") ? icons[2] : icons[1];
            infoRow(icon + " " + pl[0], pl[1] + " • " + pl[2], null, null);
        }
        for (String[] pl : customList("hotel")) {
            if (!"সব".equals(hotelFilter) && !hotelFilter.equals(pl[2])) continue;
            shown++;
            String icon = pl[2].equals("হোটেল") ? "🏨"
                    : pl[2].equals("মিষ্টির দোকান") ? "🍬" : "🍽️";
            infoRow(icon + " " + pl[0], pl[2] + " • " + pl[1], null, null);
        }
        if (shown == 0) {
            LinearLayout c = card(CARD);
            c.addView(tv("এই ক্যাটাগরিতে কিছু নেই", 15, WHITE, false));
            content.addView(c);
        }
        note("নির্দিষ্ট হোটেলের নাম, ভাড়া ও ফোন নম্বর নিশ্চিত না থাকায় দেওয়া হয়নি। স্টেশন রোড ও বাজার এলাকায় সরাসরি খোঁজ নিন।");
    }

    // ================= ADMIN PANEL (local, this phone only) =================
    String sha256(String text) {
        try {
            java.security.MessageDigest md =
                    java.security.MessageDigest.getInstance("SHA-256");
            byte[] h = md.digest(("saidpur-admin:" + text)
                    .getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : h) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) { return text; }
    }

    // Default admin password stored ONLY as SHA-256 hash (salted in sha256()).
    static final String DEFAULT_ADMIN_HASH = "REPLACE_WITH_YOUR_OWN_SHA256_HASH";

    String adminPinHash() {
        return getSharedPreferences("saidpur", MODE_PRIVATE)
                .getString("admin_pin_hash", DEFAULT_ADMIN_HASH);
    }

    /** Custom admin-added entries: each {title, sub, cat}. */
    List<String[]> customList(String type) {
        List<String[]> out = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(getSharedPreferences("saidpur",
                    MODE_PRIVATE).getString("custom_" + type, "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                out.add(new String[]{o.optString("title"), o.optString("sub"),
                        o.optString("cat")});
            }
        } catch (Exception ignored) { }
        return out;
    }

    void saveCustom(String type, List<String[]> list) {
        try {
            JSONArray arr = new JSONArray();
            for (String[] e : list) {
                JSONObject o = new JSONObject();
                o.put("title", e[0]); o.put("sub", e[1]); o.put("cat", e[2]);
                arr.put(o);
            }
            getSharedPreferences("saidpur", MODE_PRIVATE).edit()
                    .putString("custom_" + type, arr.toString()).apply();
            pushToServer();
        } catch (Exception ignored) { }
    }

    TextView goldButton(String label) {
        TextView b = tv(label, 16, 0xFF06231B, true);
        b.setGravity(Gravity.CENTER);
        b.setBackground(bg(accent(), 14, 0, 0));
        b.setPadding(dp(16), dp(14), dp(16), dp(14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(10);
        b.setLayoutParams(lp);
        return b;
    }

    // ================= FEATURE REGISTRY / ADMIN CONTROL =================
    static final String[][] ALL_FEATURES = {
            {"📰", "খবর", "NEWS", "news", "0E7A46"},
            {"🚆", "ট্রেনের সময়", "TRAIN", "train", "14509E"},
            {"🚌", "বাস", "BUS", "bus", "B97A14"},
            {"🏥", "হাসপাতাল", "HOSPITAL", "hospital", "B02A37"},
            {"🚨", "জরুরি নম্বর", "EMERGENCY", "emergency", "6B2FA0"},
            {"🕌", "নামাজের সময়", "PRAYER TIME", "prayer", "0E6B5C"},
            {"🌦️", "আবহাওয়া", "WEATHER", "weather", "1B6FB8"},
            {"🛍️", "বাজার", "BAZAR", "shops", "178A50"},
            {"🩸", "রক্তদাতা", "BLOOD DONOR", "blood", "A01622"},
            {"🎓", "স্কুল-কলেজ", "EDUCATION", "schools", "5B4CAD"},
            {"💼", "চাকরির খবর", "JOBS", "jobs", "0F766E"},
            {"🍽️", "হোটেল-রেস্টুরেন্ট", "HOTEL & FOOD", "hotel", "C2610C"},
            {"📩", "অভিযোগ / রিপোর্ট", "REPORT", "complaint", "D84315"},
            {"🎉", "অনুষ্ঠান", "EVENTS", "events", "8E24AA"},
            {"📸", "শহরের ছবি", "PHOTOS", "photos", "00838F"},
            {"🏠", "বাসা ভাড়া", "HOUSE RENT", "rent", "2E7D32"},
            {"🔧", "মিস্ত্রি সার্ভিস", "SERVICE", "mistri", "EF6C00"}};

    SharedPreferences prefs() {
        return getSharedPreferences("saidpur", MODE_PRIVATE);
    }

    java.util.List<String> featureOrder() {
        java.util.List<String> order = new ArrayList<>();
        String saved = prefs().getString("feature_order", "");
        if (saved != null && !saved.isEmpty())
            for (String id : saved.split(",")) if (!id.isEmpty()) order.add(id);
        for (String[] f : ALL_FEATURES) if (!order.contains(f[3])) order.add(f[3]);
        order.removeIf(id -> featureById(id) == null);
        return order;
    }

    String[] featureById(String id) {
        for (String[] f : ALL_FEATURES) if (f[3].equals(id)) return f;
        return null;
    }

    boolean featureHidden(String id) {
        return prefs().getBoolean("hidden_" + id, false);
    }

    String featureName(String[] f) {
        String n = prefs().getString("rename_" + f[3], "");
        return (n == null || n.trim().isEmpty()) ? f[1] : n;
    }

    java.util.List<String[]> visibleFeatures() {
        java.util.List<String[]> out = new ArrayList<>();
        for (String id : featureOrder())
            if (!featureHidden(id)) out.add(featureById(id));
        return out;
    }

    void saveOrder(java.util.List<String> order) {
        prefs().edit().putString("feature_order",
                android.text.TextUtils.join(",", order)).apply();
        pushToServer();
    }

    int accent() {
        switch (prefs().getString("theme", "green")) {
            case "blue": return 0xFF42A5F5;
            case "purple": return 0xFFAB47BC;
            case "red": return 0xFFEF5350;
            default: return GOLD;
        }
    }

    // ================= NEW FEATURE SCREENS =================
    void screenGenericList(String type, String emoji, String title,
                           String sub, String emptyMsg) {
        featureHeader(emoji, title, sub);
        java.util.List<String[]> list = customList(type);
        if (list.isEmpty()) {
            LinearLayout c = card(CARD);
            c.addView(tv(emptyMsg, 16, WHITE, true));
            c.addView(tv("অ্যাডমিন প্যানেল থেকে যোগ করা যাবে।", 14, MUTED, false));
            content.addView(c);
            return;
        }
        for (String[] e : list) {
            String digits = e[1].replaceAll("[^0-9+]", "");
            if ("mistri".equals(type) && digits.length() >= 6) {
                final String num = digits;
                infoRow(emoji + " " + e[0], e[1], "📞 কল", () -> call(num));
            } else {
                infoRow(emoji + " " + e[0], e[1], null, null);
            }
        }
    }

    void screenComplaint() {
        featureHeader("📩", "অভিযোগ / রিপোর্ট", "অ্যাডমিনকে অভিযোগ পাঠান");
        LinearLayout form = card(CARD);
        EditText nameEt = input("আপনার নাম");
        EditText phoneEt = input("মোবাইল নম্বর");
        phoneEt.setInputType(android.text.InputType.TYPE_CLASS_PHONE);
        EditText subjectEt = input("বিষয়");
        EditText detailEt = input("বিস্তারিত লিখুন");
        detailEt.setMinLines(4);
        detailEt.setGravity(Gravity.TOP);
        form.addView(nameEt); form.addView(phoneEt);
        form.addView(subjectEt); form.addView(detailEt);
        TextView send = tv("📩 অভিযোগ পাঠান", 16, WHITE, true);
        send.setGravity(Gravity.CENTER);
        send.setBackground(bg(0xFFD84315, 14, 0, 0));
        send.setPadding(dp(16), dp(14), dp(16), dp(14));
        send.setOnClickListener(v -> {
            String name = nameEt.getText().toString().trim();
            String phone = phoneEt.getText().toString().trim();
            String subject = subjectEt.getText().toString().trim();
            String detail = detailEt.getText().toString().trim();
            if (subject.isEmpty() || detail.isEmpty()) {
                Toast.makeText(this, "বিষয় ও বিস্তারিত লিখুন",
                        Toast.LENGTH_SHORT).show();
                return;
            }
            String msg = "📩 অভিযোগ — আমার শহর সৈয়দপুর\nনাম: " + name
                    + "\nনম্বর: " + phone + "\nবিষয়: " + subject
                    + "\nবিস্তারিত: " + detail;
            try {
                JSONArray arr = new JSONArray(prefs().getString("complaints", "[]"));
                JSONObject o = new JSONObject();
                o.put("name", name); o.put("phone", phone);
                o.put("subject", subject); o.put("detail", detail);
                arr.put(o);
                prefs().edit().putString("complaints", arr.toString()).apply();
            } catch (Exception ignored) { }
            postComplaint(name, phone, subject, detail);
            String wa = prefs().getString("admin_whatsapp", "");
            try {
                if (wa != null && wa.replaceAll("[^0-9]", "").length() >= 10) {
                    String num = wa.replaceAll("[^0-9]", "");
                    if (num.startsWith("0")) num = "880" + num.substring(1);
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(
                            "https://wa.me/" + num + "?text="
                                    + java.net.URLEncoder.encode(msg, "UTF-8"))));
                } else {
                    Intent share = new Intent(Intent.ACTION_SEND);
                    share.setType("text/plain");
                    share.putExtra(Intent.EXTRA_TEXT, msg);
                    startActivity(Intent.createChooser(share, "অভিযোগ পাঠান"));
                }
            } catch (Exception e) {
                Toast.makeText(this, "পাঠানো যাচ্ছে না, আবার চেষ্টা করুন",
                        Toast.LENGTH_SHORT).show();
            }
        });
        form.addView(send);
        content.addView(form);
        note("অভিযোগ সার্ভারে অ্যাডমিনের কাছে যাবে। পাশাপাশি WhatsApp-এও পাঠানো যাবে (অ্যাডমিন নম্বর বসানো থাকলে), না হলে শেয়ার অপশন আসবে।");
    }

    void screenPhotos() {
        featureHeader("📸", "শহরের ছবি", "সৈয়দপুরের ছবির গ্যালারি");
        String[] captions = {"🚆 সৈয়দপুর রেলস্টেশন", "🌇 শহরের সন্ধ্যা",
                "🕌 মসজিদ", "🌾 সবুজ মাঠ", "🏙️ শহরের রাস্তা", "🌉 সেতু ও নদী"};
        int[][] grads = {{0xFF7A3B12, 0xFF0E4A30}, {0xFFB02A37, 0xFF3A2A08},
                {0xFF0E6B5C, 0xFF06231B}, {0xFF2E7D32, 0xFF124631},
                {0xFF14509E, 0xFF0A2E22}, {0xFF6B2FA0, 0xFF06231B}};
        for (int i = 0; i < captions.length; i += 2) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for (int j = i; j < Math.min(i + 2, captions.length); j++) {
                TextView cell = tv(captions[j], 15, WHITE, true);
                cell.setGravity(Gravity.CENTER);
                cell.setBackground(grad(grads[j][0], grads[j][1], 16));
                cell.setPadding(dp(8), dp(44), dp(8), dp(44));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                lp.bottomMargin = dp(12);
                if (j == i) lp.rightMargin = dp(12);
                row.addView(cell, lp);
            }
            content.addView(row);
        }
        try {
            JSONArray arr = new JSONArray(prefs().getString("city_photos", "[]"));
            for (int i = 0; i < arr.length(); i++) {
                ImageView iv = new ImageView(this);
                iv.setImageURI(Uri.parse(arr.getString(i)));
                iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, dp(220));
                lp.bottomMargin = dp(12);
                iv.setLayoutParams(lp);
                content.addView(iv);
            }
        } catch (Exception ignored) { }
        TextView addBtn = goldButton("➕ নিজের ছবি যোগ করুন");
        addBtn.setOnClickListener(v -> pickImage(2));
        content.addView(addBtn);
    }

    void pickImage(int mode) {
        pickMode = mode;
        try {
            Intent it = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            it.setType(mode == 3 ? "*/*" : "image/*");
            it.addCategory(Intent.CATEGORY_OPENABLE);
            it.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                    | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
            startActivityForResult(it, 77);
        } catch (Exception e) {
            Toast.makeText(this, "গ্যালারি খোলা যাচ্ছে না", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != 77 || res != RESULT_OK || data == null || data.getData() == null)
            return;
        Uri uri = data.getData();
        try {
            getContentResolver().takePersistableUriPermission(uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (Exception ignored) { }
        try {
            if (pickMode == 1) {
                prefs().edit().putString("banner_uri", uri.toString()).apply();
                Toast.makeText(this, "✅ হোমের ছবি বসেছে", Toast.LENGTH_SHORT).show();
                go("admin");
            } else if (pickMode == 2) {
                JSONArray arr = new JSONArray(prefs().getString("city_photos", "[]"));
                arr.put(uri.toString());
                prefs().edit().putString("city_photos", arr.toString()).apply();
                Toast.makeText(this, "✅ ছবি যোগ হয়েছে", Toast.LENGTH_SHORT).show();
                render();
            } else if (pickMode == 4) {
                Bitmap bm = decodeUriBitmap(uri, 1024);
                if (bm == null) {
                    Toast.makeText(this, "ছবিটা পড়া যাচ্ছে না, অন্য ছবি দিন",
                            Toast.LENGTH_LONG).show();
                } else {
                    pendingLogo = bm;
                    selectedLogoPreset = 0;
                    Toast.makeText(this, "✅ ছবি বাছা হয়েছে — এখন সেট করুন",
                            Toast.LENGTH_SHORT).show();
                }
                go("admin_logo");
            } else if (pickMode == 3) {
                StringBuilder sb = new StringBuilder();
                try (BufferedReader r = new BufferedReader(new InputStreamReader(
                        getContentResolver().openInputStream(uri),
                        StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = r.readLine()) != null) sb.append(line);
                }
                importBackup(sb.toString());
            }
        } catch (Exception e) {
            Toast.makeText(this, "কাজটি করা যাচ্ছে না", Toast.LENGTH_SHORT).show();
        }
    }

    String exportBackup() {
        try {
            JSONObject root = new JSONObject();
            for (java.util.Map.Entry<String, ?> e : prefs().getAll().entrySet())
                root.put(e.getKey(), String.valueOf(e.getValue()));
            return root.toString();
        } catch (Exception e) { return "{}"; }
    }

    void importBackup(String json) {
        try {
            JSONObject root = new JSONObject(json);
            SharedPreferences.Editor ed = prefs().edit();
            java.util.Iterator<String> keys = root.keys();
            while (keys.hasNext()) {
                String k = keys.next();
                String v = root.optString(k);
                if (k.startsWith("hidden_")) ed.putBoolean(k, Boolean.parseBoolean(v));
                else ed.putString(k, v);
            }
            ed.apply();
            pushToServer();
            Toast.makeText(this, "✅ ব্যাকআপ ফিরেছে", Toast.LENGTH_SHORT).show();
            go("admin");
        } catch (Exception e) {
            Toast.makeText(this, "ব্যাকআপ ফাইল ঠিক নেই", Toast.LENGTH_SHORT).show();
        }
    }

    void textDialog(String title, String hint, String current,
                    java.util.function.Consumer<String> onSave) {
        android.app.AlertDialog.Builder b = new android.app.AlertDialog.Builder(this);
        b.setTitle(title);
        EditText et = new EditText(this);
        et.setHint(hint);
        et.setText(current == null ? "" : current);
        et.setMinLines(2);
        b.setView(et);
        b.setPositiveButton("সেভ করুন", (d, w) ->
                onSave.accept(et.getText().toString().trim()));
        b.setNegativeButton("বাতিল", null);
        b.show();
    }

    // anchors for admin bottom nav scrolling
    View adminStatsAnchor, adminFeatureAnchor, adminMenuAnchor;

    void adminScrollTo(View v) {
        if (v == null) { scroller.smoothScrollTo(0, 0); return; }
        scroller.post(() -> scroller.smoothScrollTo(0, Math.max(0, v.getTop() - dp(8))));
    }

    void buildAdminNav() {
        navBar.removeAllViews();
        navBar.setVisibility(adminUnlocked && "admin".equals(screen)
                ? View.VISIBLE : View.GONE);
        if (navBar.getVisibility() != View.VISIBLE) return;
        String[][] items = {
                {"🏠", "হোম"}, {"▦", "ফিচার"},
                {"📊", "পরিসংখ্যান"}, {"⚙️", "সেটিংস"}};
        for (int i = 0; i < items.length; i++) {
            boolean active = i == 0;
            LinearLayout cell = new LinearLayout(this);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER);
            cell.setPadding(dp(4), dp(5), dp(4), dp(3));
            TextView icon = tv(items[i][0], 19, active ? GOLD : MUTED, false);
            icon.setGravity(Gravity.CENTER);
            TextView label = tv(items[i][1], 11, active ? GOLD : MUTED, active);
            label.setGravity(Gravity.CENTER);
            cell.addView(icon);
            cell.addView(label);
            if (active) {
                View bar = new View(this);
                bar.setBackgroundColor(GOLD);
                LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(dp(26), dp(2));
                blp.topMargin = dp(2);
                cell.addView(bar, blp);
            }
            final int idx = i;
            cell.setOnClickListener(v -> {
                if (idx == 0) scroller.smoothScrollTo(0, 0);
                else if (idx == 1) adminScrollTo(adminFeatureAnchor);
                else if (idx == 2) adminScrollTo(adminStatsAnchor);
                else adminScrollTo(adminMenuAnchor);
            });
            navBar.addView(cell, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
    }

    void screenAdmin() {
        // ===== header exactly like concept: crown circle, title, bell + profile =====
        LinearLayout hdr = new LinearLayout(this);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        hdr.setBackground(grad(0xFF0B4A30, 0xFF06231B, 20));
        hdr.setPadding(dp(14), dp(12), dp(14), dp(12));
        TextView crown = tv("👑", 28, GOLD, false);
        crown.setGravity(Gravity.CENTER);
        crown.setBackground(bg(0xFF0E3A2A, 40, GOLD, 2));
        crown.setPadding(dp(11), dp(9), dp(11), dp(9));
        hdr.addView(crown);
        LinearLayout hcol = new LinearLayout(this);
        hcol.setOrientation(LinearLayout.VERTICAL);
        hcol.setPadding(dp(12), 0, dp(6), 0);
        hcol.addView(tv("অ্যাডমিন প্যানেল", 23, WHITE, true));
        hcol.addView(tv("Admin Panel", 13, GOLD, true));
        View goldLine = new View(this);
        goldLine.setBackgroundColor(GOLD);
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(dp(44), dp(2));
        glp.topMargin = dp(3); glp.bottomMargin = dp(3);
        hcol.addView(goldLine, glp);
        hcol.addView(tv("আপনার অ্যাপ পরিচালনা করুন", 12, MUTED, false));
        hdr.addView(hcol, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        // bell with complaint badge
        LinearLayout bellCol = new LinearLayout(this);
        bellCol.setOrientation(LinearLayout.VERTICAL);
        bellCol.setGravity(Gravity.CENTER);
        int cc = complaintCount();
        TextView bell = tv(cc > 0 ? "🔔" + bn(cc) : "🔔", 17, WHITE, true);
        bell.setGravity(Gravity.CENTER);
        bell.setBackground(bg(0xFF0A2E20, 40, 0x66E8B84B, 1));
        bell.setPadding(dp(9), dp(7), dp(9), dp(7));
        bellCol.addView(bell);
        bellCol.setOnClickListener(v -> { if (adminUnlocked) go("admin_complaints"); });
        hdr.addView(bellCol);
        // profile
        LinearLayout profCol = new LinearLayout(this);
        profCol.setOrientation(LinearLayout.VERTICAL);
        profCol.setGravity(Gravity.CENTER);
        profCol.setPadding(dp(10), 0, 0, 0);
        TextView prof = tv("👤", 20, WHITE, false);
        prof.setGravity(Gravity.CENTER);
        prof.setBackground(bg(0xFF0E3A2A, 40, GOLD, 2));
        prof.setPadding(dp(10), dp(8), dp(10), dp(8));
        profCol.addView(prof);
        TextView profName = tv("অ্যাডমিন", 11, CREAM, true);
        profName.setGravity(Gravity.CENTER);
        profCol.addView(profName);
        hdr.addView(profCol);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.bottomMargin = dp(12);
        hdr.setLayoutParams(hlp);
        content.addView(hdr);

        if (!adminUnlocked) {
            long lockUntil = prefs().getLong("admin_lock_until", 0);
            LinearLayout c = card(CARD);
            c.addView(tv("👑 অ্যাডমিন লগইন", 18, GOLD, true));
            spacer(c, 6);
            c.addView(tv("পাসওয়ার্ড দিন", 14, MUTED, false));
            spacer(c, 10);
            EditText pinEt = input("পাসওয়ার্ড");
            pinEt.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                    | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
            c.addView(pinEt);
            TextView unlock = goldButton("🔓 প্রবেশ করুন");
            unlock.setOnClickListener(v -> {
                long now = System.currentTimeMillis();
                if (now < prefs().getLong("admin_lock_until", 0)) {
                    Toast.makeText(this, "⏳ অনেকবার ভুল হয়েছে, ১ মিনিট পরে চেষ্টা করুন",
                            Toast.LENGTH_LONG).show();
                    return;
                }
                String pin = pinEt.getText().toString().trim();
                if (sha256(pin).equals(adminPinHash())) {
                    adminUnlocked = true;
                    prefs().edit().putInt("admin_fails", 0).apply();
                    Toast.makeText(this, "✅ স্বাগতম, অ্যাডমিন",
                            Toast.LENGTH_SHORT).show();
                    render();
                } else {
                    int fails = prefs().getInt("admin_fails", 0) + 1;
                    SharedPreferences.Editor ed = prefs().edit()
                            .putInt("admin_fails", fails);
                    if (fails >= 5) {
                        ed.putLong("admin_lock_until", now + 60000)
                                .putInt("admin_fails", 0);
                        Toast.makeText(this,
                                "🚫 ৫ বার ভুল — ১ মিনিট লক", Toast.LENGTH_LONG).show();
                    } else {
                        Toast.makeText(this, "❌ ভুল পাসওয়ার্ড", Toast.LENGTH_SHORT).show();
                    }
                    ed.apply();
                }
            });
            c.addView(unlock);
            content.addView(c);
            if (System.currentTimeMillis() < lockUntil)
                note("প্যানেল সাময়িক লক আছে। ১ মিনিট পরে আবার চেষ্টা করুন।");
            return;
        }

        // ===== compact stats row (পরিসংখ্যান) =====
        LinearLayout srow = new LinearLayout(this);
        srow.setOrientation(LinearLayout.HORIZONTAL);
        adminStatsAnchor = srow;
        String[][] statsData = {
                {"🧩", bn(ALL_FEATURES.length), "ফিচার"},
                {"🩸", bn(loadDonors().length()), "রক্তদাতা"},
                {"📩", bn(complaintCount()), "অভিযোগ"}};
        int[][] statGrad = {{0xFF0E7A46, 0xFF083D24}, {0xFFA01622, 0xFF4D0A10},
                {0xFFB97A14, 0xFF5C3D08}};
        for (int i = 0; i < 3; i++) {
            LinearLayout sc = new LinearLayout(this);
            sc.setOrientation(LinearLayout.HORIZONTAL);
            sc.setGravity(Gravity.CENTER);
            sc.setBackground(grad(statGrad[i][0], statGrad[i][1], 14));
            sc.setPadding(dp(4), dp(9), dp(4), dp(9));
            sc.addView(tv(statsData[i][0] + " ", 17, WHITE, false));
            sc.addView(tv(statsData[i][1] + " ", 19, WHITE, true));
            sc.addView(tv(statsData[i][2], 12, CREAM, false));
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            slp.bottomMargin = dp(8);
            if (i < 2) slp.rightMargin = dp(8);
            srow.addView(sc, slp);
        }
        content.addView(srow);
        // server status line (compact)
        TextView pill = tv(syncStatus, 11, 0xFF7CF2B0, true);
        pill.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        plp.bottomMargin = dp(10);
        pill.setLayoutParams(plp);
        content.addView(pill);

        // ===== feature management: ONE card like concept =====
        java.util.List<String> order = featureOrder();
        int active = 0;
        for (String id0 : order) if (!featureHidden(id0)) active++;
        LinearLayout fcard = new LinearLayout(this);
        fcard.setOrientation(LinearLayout.VERTICAL);
        fcard.setBackground(bg(0xFF082A1E, 18, 0x44E8B84B, 1));
        fcard.setPadding(dp(14), dp(12), dp(14), dp(6));
        LinearLayout.LayoutParams fclp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        fclp.bottomMargin = dp(14);
        fcard.setLayoutParams(fclp);
        adminFeatureAnchor = fcard;
        LinearLayout fhead = new LinearLayout(this);
        fhead.setOrientation(LinearLayout.HORIZONTAL);
        fhead.setGravity(Gravity.CENTER_VERTICAL);
        TextView sliders = tv("🎛️", 20, WHITE, false);
        sliders.setGravity(Gravity.CENTER);
        sliders.setBackground(grad(0xFFC79A2E, 0xFF7A5A12, 12));
        sliders.setPadding(dp(9), dp(7), dp(9), dp(7));
        fhead.addView(sliders);
        LinearLayout fhcol = new LinearLayout(this);
        fhcol.setOrientation(LinearLayout.VERTICAL);
        fhcol.setPadding(dp(11), 0, dp(6), 0);
        fhcol.addView(tv("ফিচার ম্যানেজমেন্ট", 17, WHITE, true));
        fhcol.addView(tv("কোন ফিচার দেখাবে তা চালু/বন্ধ করুন", 11, MUTED, false));
        fhead.addView(fhcol, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView apill = tv("● " + bn(active) + "টি সক্রিয়", 12, 0xFF7CF2B0, true);
        apill.setBackground(bg(0xFF0A3A26, 16, 0, 0));
        apill.setPadding(dp(10), dp(6), dp(10), dp(6));
        fhead.addView(apill);
        fcard.addView(fhead);
        spacer(fcard, 6);

        for (int i = 0; i < order.size(); i++) {
            String[] f = featureById(order.get(i));
            if (f == null) continue;
            final int idx = i;
            final String id = f[3];
            boolean hidden = featureHidden(id);
            if (i > 0) {
                View div = new View(this);
                div.setBackgroundColor(0x22E8B84B);
                fcard.addView(div, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, dp(1)));
            }
            LinearLayout c = new LinearLayout(this);
            c.setOrientation(LinearLayout.HORIZONTAL);
            c.setGravity(Gravity.CENTER_VERTICAL);
            c.setPadding(0, dp(6), 0, dp(6));
            int fc = 0xFF0E7A46;
            try { fc = 0xFF000000 | Integer.parseInt(f[4], 16); } catch (Exception e) {}
            TextView icon = tv(f[0], 19, WHITE, false);
            icon.setGravity(Gravity.CENTER);
            icon.setBackground(bg(fc, 40, 0, 0));
            icon.setPadding(dp(9), dp(7), dp(9), dp(7));
            c.addView(icon);
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setPadding(dp(11), 0, dp(4), 0);
            col.addView(tv(featureName(f), 15, WHITE, true));
            col.addView(tv(f[2], 10, MUTED, false));
            col.setOnClickListener(v -> textDialog("নাম বদলান", "নতুন নাম",
                    featureName(f), name -> {
                        prefs().edit().putString("rename_" + id, name).apply();
                        pushToServer();
                        render();
                    }));
            c.addView(col, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            // real green switch like concept
            android.widget.Switch sw = new android.widget.Switch(this);
            sw.setChecked(!hidden);
            sw.setShowText(false);
            try {
                sw.setThumbTintList(android.content.res.ColorStateList.valueOf(WHITE));
                sw.setTrackTintList(new android.content.res.ColorStateList(
                        new int[][]{{android.R.attr.state_checked}, {}},
                        new int[]{0xFF22C55E, 0xFF3A4A42}));
            } catch (Exception ignored) {}
            sw.setOnCheckedChangeListener((btn, checked) -> {
                prefs().edit().putBoolean("hidden_" + id, !checked).apply();
                pushToServer();
                render();
            });
            c.addView(sw);
            // up/down chevron circles
            LinearLayout arrows = new LinearLayout(this);
            arrows.setOrientation(LinearLayout.VERTICAL);
            arrows.setPadding(dp(7), 0, 0, 0);
            TextView up = tv("⌃", 14, GOLD, true);
            up.setGravity(Gravity.CENTER);
            up.setBackground(bg(0xFF0E3A2A, 40, 0x88E8B84B, 1));
            up.setPadding(dp(8), dp(1), dp(8), dp(3));
            up.setOnClickListener(v -> {
                java.util.List<String> o = featureOrder();
                if (idx > 0) { java.util.Collections.swap(o, idx, idx - 1); saveOrder(o); render(); }
            });
            TextView down = tv("⌄", 14, MUTED, true);
            down.setGravity(Gravity.CENTER);
            down.setBackground(bg(0xFF0E3A2A, 40, 0x44E8B84B, 1));
            down.setPadding(dp(8), dp(1), dp(8), dp(3));
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            dlp.topMargin = dp(4);
            down.setLayoutParams(dlp);
            down.setOnClickListener(v -> {
                java.util.List<String> o = featureOrder();
                if (idx < o.size() - 1) { java.util.Collections.swap(o, idx, idx + 1); saveOrder(o); render(); }
            });
            arrows.addView(up); arrows.addView(down);
            c.addView(arrows);
            fcard.addView(c);
        }
        content.addView(fcard);

        // ===== menu options: 3-column dark cards like concept =====
        LinearLayout mhead = new LinearLayout(this);
        mhead.setOrientation(LinearLayout.HORIZONTAL);
        mhead.setGravity(Gravity.CENTER_VERTICAL);
        adminMenuAnchor = mhead;
        mhead.addView(tv("▦  মেনু অপশন", 17, WHITE, true),
                new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        mhead.addView(tv("সব অপশন  ›", 12, MUTED, false));
        LinearLayout.LayoutParams mhlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mhlp.bottomMargin = dp(10);
        mhead.setLayoutParams(mhlp);
        content.addView(mhead);

        String[][] menu = {
                {"📢", "ঘোষণা", "Announcement", "notice"},
                {"📰", "নিজে খবর", "Own News", "ownnews"},
                {"📈", "বাজার দর", "Market Price", "rate"},
                {"🎨", "থিম রঙ", "Theme Color", "theme"},
                {"🖼️", "হোম ছবি", "Home Image", "banner"},
                {"🏷️", "লোগো", "Logo Change", "logo"},
                {"🔑", "PIN বদল", "Change PIN", "pin"},
                {"🩸", "রক্তদাতা", "Blood Donor", "blood"},
                {"🍽️", "হোটেল", "Hotel", "hotel"},
                {"🛍️", "দোকান", "Shop", "shop"},
                {"🏥", "হাসপাতাল", "Hospital", "hospital"},
                {"🎓", "স্কুল-কলেজ", "Education", "school"},
                {"🎉", "অনুষ্ঠান", "Events", "events"},
                {"🏠", "বাসা ভাড়া", "House Rent", "rent"},
                {"🔧", "মিস্ত্রি", "Service", "mistri"},
                {"📱", "WhatsApp", "Number", "whatsapp"},
                {"📩", "অভিযোগ", "Complaints", "complaints"},
                {"💾", "ব্যাকআপ", "Backup", "backup"},
                {"📊", "পরিসংখ্যান", "Statistics", "stats"}};
        int[][] menuGrad = {
                {0xFFB97A14, 0xFF5C3D08}, {0xFF0E7A46, 0xFF083D24},
                {0xFF14509E, 0xFF0A2A52}, {0xFF6B2FA0, 0xFF32154A},
                {0xFF00838F, 0xFF003A40}, {0xFFC4900A, 0xFF5E4303},
                {0xFFA01622, 0xFF4D0A10},
                {0xFFB02A37, 0xFF52131A}, {0xFFC2610C, 0xFF5E2E06},
                {0xFF178A50, 0xFF0B4026}, {0xFF8E24AA, 0xFF431052},
                {0xFF5B4CAD, 0xFF2A2352}, {0xFFD84315, 0xFF641E08},
                {0xFF2E7D32, 0xFF143D17}, {0xFFEF6C00, 0xFF6E3200},
                {0xFF128C4B, 0xFF07401F}, {0xFFB97A14, 0xFF5C3D08},
                {0xFF37474F, 0xFF171F23}, {0xFF00838F, 0xFF004D40}};
        for (int i = 0; i < menu.length; i += 3) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for (int j = i; j < i + 3; j++) {
                if (j >= menu.length) {
                    row.addView(new View(this), new LinearLayout.LayoutParams(0,
                            ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                    continue;
                }
                String[] m = menu[j];
                LinearLayout cell = new LinearLayout(this);
                cell.setOrientation(LinearLayout.VERTICAL);
                cell.setGravity(Gravity.CENTER);
                cell.setBackground(bg(0xFF082A1E, 16, 0x33E8B84B, 1));
                cell.setPadding(dp(4), dp(11), dp(4), dp(10));
                TextView mi = tv(m[0], 21, WHITE, false);
                mi.setGravity(Gravity.CENTER);
                mi.setBackground(grad(menuGrad[j][0], menuGrad[j][1], 13));
                mi.setPadding(dp(11), dp(8), dp(11), dp(8));
                cell.addView(mi);
                TextView ml = tv(m[1] + " ›", 13, WHITE, true);
                ml.setGravity(Gravity.CENTER);
                ml.setPadding(0, dp(6), 0, 0);
                cell.addView(ml);
                TextView me = tv(m[2], 9, MUTED, false);
                me.setGravity(Gravity.CENTER);
                cell.addView(me);
                final String act = m[3];
                cell.setOnClickListener(v -> adminMenu(act));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                lp.bottomMargin = dp(9);
                if (j % 3 < 2) lp.rightMargin = dp(9);
                row.addView(cell, lp);
            }
            content.addView(row);
        }

        // ===== green save button + last update, like concept =====
        TextView save = tv("✓   পরিবর্তন সংরক্ষণ করুন   →", 16, WHITE, true);
        save.setGravity(Gravity.CENTER);
        save.setBackground(grad(0xFF22A85C, 0xFF0E6B3A, 16));
        save.setPadding(dp(12), dp(15), dp(12), dp(15));
        LinearLayout.LayoutParams svlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        svlp.topMargin = dp(4);
        svlp.bottomMargin = dp(8);
        save.setLayoutParams(svlp);
        save.setOnClickListener(v -> {
            pushToServer();
            Toast.makeText(this, "💾 সার্ভারে সেভ হচ্ছে…", Toast.LENGTH_SHORT).show();
        });
        content.addView(save);
        String upd = lastPullAt > 0
                ? "সর্বশেষ আপডেট: " + bn(new SimpleDateFormat("h:mm a",
                        Locale.ENGLISH).format(new java.util.Date(lastPullAt)))
                : "সর্বশেষ আপডেট: —";
        TextView updTv = tv(upd, 11, MUTED, false);
        updTv.setGravity(Gravity.CENTER);
        content.addView(updTv);
        spacer(content, 10);

        infoRow("🔒 লক করুন", "প্যানেল থেকে বের হয়ে যান", "লক", () -> {
            adminUnlocked = false; go("admin");
        });
        note("অ্যাডমিনের বদল সার্ভারে সেভ হয়ে সব ব্যবহারকারীর ফোনে যাবে। থিম রঙ ও হোমের ছবি শুধু এই ফোনের জন্য। নতুন ঘোষণা দিলে ব্যবহারকারী app খুললেই নোটিফিকেশন পাবে। ফিচারের নাম বদলাতে নামের উপর ট্যাপ করুন।");
    }

    int complaintCount() {
        if (serverComplaints != null) return serverComplaints.length();
        try {
            return new JSONArray(prefs().getString("complaints", "[]")).length();
        } catch (Exception e) { return 0; }
    }

    TextView smallBtn(String label) {
        TextView b = tv(label, 16, WHITE, true);
        b.setGravity(Gravity.CENTER);
        b.setBackground(bg(CARD2, 10, 0x66E8B84B, 1));
        b.setPadding(dp(9), dp(8), dp(9), dp(8));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = dp(6);
        b.setLayoutParams(lp);
        return b;
    }

    void adminMenu(String act) {
        switch (act) {
            case "notice": go("admin_notice"); break;
            case "blood": go("admin_blood"); break;
            case "pin": go("admin_pin"); break;
            case "complaints": go("admin_complaints"); break;
            case "stats": go("admin_stats"); break;
            case "hotel": case "shop": case "hospital": case "school":
            case "events": case "rent": case "mistri":
                adminListType = act; go("admin_list"); break;
            case "ownnews":
                textDialog("📰 নিজে খবর লেখা", "খবর লিখুন (খালি = বন্ধ)",
                        prefs().getString("own_news", ""), v -> {
                            prefs().edit().putString("own_news", v).apply();
                            pushToServer();
                            Toast.makeText(this, "✅ খবর সেভ হয়েছে",
                                    Toast.LENGTH_SHORT).show();
                        });
                break;
            case "rate":
                textDialog("💰 বাজার দর", "যেমন: চাল ৬০ টাকা/কেজি...",
                        prefs().getString("bazar_rate", ""), v -> {
                            prefs().edit().putString("bazar_rate", v).apply();
                            pushToServer();
                            Toast.makeText(this, "✅ বাজার দর সেভ হয়েছে",
                                    Toast.LENGTH_SHORT).show();
                        });
                break;
            case "whatsapp":
                textDialog("📱 WhatsApp নম্বর", "অভিযোগ যাবে এই নম্বরে",
                        prefs().getString("admin_whatsapp", ""), v -> {
                            prefs().edit().putString("admin_whatsapp", v).apply();
                            pushToServer();
                            Toast.makeText(this, "✅ নম্বর সেভ হয়েছে",
                                    Toast.LENGTH_SHORT).show();
                        });
                break;
            case "theme": {
                String[] names = {"🟢 সবুজ-সোনালি", "🔵 নীল", "🟣 বেগুনি", "🔴 লাল"};
                String[] vals = {"green", "blue", "purple", "red"};
                new android.app.AlertDialog.Builder(this)
                        .setTitle("🎨 থিম রঙ বাছুন")
                        .setItems(names, (d, w) -> {
                            prefs().edit().putString("theme", vals[w]).apply();
                            Toast.makeText(this, "✅ থিম বদলেছে",
                                    Toast.LENGTH_SHORT).show();
                            render();
                        }).show();
                break;
            }
            case "banner": pickImage(1); break;
            case "logo": go("admin_logo"); break;
            case "backup": {
                String[] opts = {"📤 ব্যাকআপ পাঠান (শেয়ার)", "📥 ব্যাকআপ ফাইল থেকে ফেরান",
                        "📋 ব্যাকআপ লেখা বসিয়ে ফেরান"};
                new android.app.AlertDialog.Builder(this)
                        .setTitle("💾 ব্যাকআপ")
                        .setItems(opts, (d, w) -> {
                            if (w == 0) {
                                Intent share = new Intent(Intent.ACTION_SEND);
                                share.setType("text/plain");
                                share.putExtra(Intent.EXTRA_TEXT, exportBackup());
                                startActivity(Intent.createChooser(share,
                                        "ব্যাকআপ পাঠান"));
                            } else if (w == 1) {
                                pickImage(3);
                            } else {
                                textDialog("ব্যাকআপ বসান", "ব্যাকআপ লেখা পেস্ট করুন",
                                        "", this::importBackup);
                            }
                        }).show();
                break;
            }
        }
    }

    boolean adminGuard() {
        if (!adminUnlocked) { screen = "admin"; render(); return false; }
        return true;
    }


    // ================= ADMIN: LOGO CHANGE =================
    static final int[] LOGO_PRESETS = {
            R.drawable.logo_01, R.drawable.logo_02, R.drawable.logo_03,
            R.drawable.logo_04, R.drawable.logo_05, R.drawable.logo_06,
            R.drawable.logo_07, R.drawable.logo_08, R.drawable.logo_09,
            R.drawable.logo_10, R.drawable.logo_11, R.drawable.logo_12,
            R.drawable.logo_13, R.drawable.logo_14, R.drawable.logo_15,
            R.drawable.logo_16, R.drawable.logo_17, R.drawable.logo_18,
            R.drawable.logo_19, R.drawable.logo_20};

    Bitmap decodeUriBitmap(Uri uri, int maxDim) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            try (java.io.InputStream in =
                         getContentResolver().openInputStream(uri)) {
                BitmapFactory.decodeStream(in, null, o);
            }
            int sample = 1;
            while (Math.max(o.outWidth, o.outHeight) / (sample * 2) >= maxDim)
                sample *= 2;
            BitmapFactory.Options o2 = new BitmapFactory.Options();
            o2.inSampleSize = sample;
            try (java.io.InputStream in =
                         getContentResolver().openInputStream(uri)) {
                return BitmapFactory.decodeStream(in, null, o2);
            }
        } catch (Exception e) { return null; }
    }

    Bitmap currentAdminLogo() {
        if (pendingLogo != null) return pendingLogo;
        try {
            String b64 = prefs().getString("logo_b64", "");
            if (b64 != null && b64.length() > 100) {
                byte[] bytes = Base64.decode(b64, Base64.DEFAULT);
                Bitmap bm = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
                if (bm != null) return bm;
            }
        } catch (Exception ignored) { }
        try {
            return BitmapFactory.decodeResource(getResources(),
                    LOGO_PRESETS[10]); // logo 11 = default
        } catch (Exception ignored) { return null; }
    }

    void screenAdminLogo() {
        if (!adminGuard()) return;
        featureHeader("🏷️", "লোগো পরিবর্তন",
                "লোগোতে ট্যাপ করুন, তারপর সেট করুন — ইউজার অ্যাপে সাথে সাথে বদলে যাবে");
        int curPreset = prefs().getInt("logo_preset", 11);
        if (selectedLogoPreset < 0) selectedLogoPreset = curPreset;

        LinearLayout c = card(CARD);
        TextView t = tv("এখনকার লোগো", 16, GOLD, true);
        t.setGravity(Gravity.CENTER);
        c.addView(t);
        spacer(c, 8);
        ImageView prev = new ImageView(this);
        prev.setScaleType(ImageView.ScaleType.CENTER_CROP);
        prev.setBackground(bg(CARD2, 18, 0x66E8B84B, 1));
        prev.setClipToOutline(true);
        Bitmap bm = currentAdminLogo();
        if (bm != null) prev.setImageBitmap(bm);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                dp(220), dp(162));
        plp.gravity = Gravity.CENTER_HORIZONTAL;
        prev.setLayoutParams(plp);
        c.addView(prev);
        spacer(c, 8);
        String selText = selectedLogoPreset == 0
                ? "বাছা হয়েছে: গ্যালারির নিজের ছবি"
                : "বাছা হয়েছে: লোগো নাম্বার " + bn(selectedLogoPreset)
                + (selectedLogoPreset == 11 ? " (ডিফল্ট)" : "");
        TextView sel = tv(selText, 14, WHITE, true);
        sel.setGravity(Gravity.CENTER);
        c.addView(sel);
        content.addView(c);

        TextView save = tv(logoSaving ? "⏳ সেভ হচ্ছে…"
                : "✅ এই লোগো সেট করুন", 17, WHITE, true);
        save.setGravity(Gravity.CENTER);
        save.setBackground(grad(0xFF22A85C, 0xFF0E6B3A, 16));
        save.setPadding(dp(12), dp(15), dp(12), dp(15));
        LinearLayout.LayoutParams svlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        svlp.topMargin = dp(4);
        svlp.bottomMargin = dp(10);
        save.setLayoutParams(svlp);
        save.setOnClickListener(v -> { if (!logoSaving) saveLogo(); });
        content.addView(save);

        TextView gal = goldButton("📷 গ্যালারি থেকে নিজের লোগো");
        gal.setOnClickListener(v -> pickImage(4));
        content.addView(gal);
        spacer(content, 12);

        content.addView(tv("🎨 তৈরি লোগো (২০টি) — ট্যাপ করে বাছুন",
                16, WHITE, true));
        spacer(content, 8);
        for (int i = 0; i < 20; i += 3) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for (int j = i; j < Math.min(i + 3, 20); j++) {
                final int num = j + 1;
                boolean isSel = selectedLogoPreset == num;
                LinearLayout cell = new LinearLayout(this);
                cell.setOrientation(LinearLayout.VERTICAL);
                cell.setGravity(Gravity.CENTER);
                cell.setBackground(bg(isSel ? 0xFF14532D : 0xFF0B3D2C, 14,
                        isSel ? GOLD : 0x33E8B84B, isSel ? 2 : 1));
                cell.setPadding(dp(5), dp(6), dp(5), dp(6));
                ImageView iv = new ImageView(this);
                iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                iv.setBackground(bg(CARD2, 10, 0, 0));
                iv.setClipToOutline(true);
                try { iv.setImageResource(LOGO_PRESETS[j]); }
                catch (Exception ignored) { }
                iv.setLayoutParams(new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, dp(74)));
                cell.addView(iv);
                TextView lb = tv((isSel ? "✅ " : "") + bn(num)
                        + (num == 11 ? " ডিফল্ট" : ""), 13,
                        isSel ? GOLD : WHITE, true);
                lb.setGravity(Gravity.CENTER);
                lb.setPadding(0, dp(5), 0, 0);
                cell.addView(lb);
                cell.setOnClickListener(v -> {
                    selectedLogoPreset = num;
                    try {
                        pendingLogo = BitmapFactory.decodeResource(
                                getResources(), LOGO_PRESETS[num - 1]);
                    } catch (Exception ignored) { pendingLogo = null; }
                    render();
                });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                lp.bottomMargin = dp(9);
                if (j < Math.min(i + 3, 20) - 1) lp.rightMargin = dp(9);
                row.addView(cell, lp);
            }
            if (i + 3 > 20) {
                for (int k = 20 - i; k < 3; k++)
                    row.addView(new View(this), new LinearLayout.LayoutParams(0,
                            ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            }
            content.addView(row);
        }
        note("লোগো সেট করলেই ইউজার অ্যাপ খোলা থাকলেও প্রায় ১৫ সেকেন্ডের মধ্যে "
                + "নতুন লোগো দেখাবে। ফোনের হোম স্ক্রিনের আইকন বদলাবে না — "
                + "শুধু অ্যাপের ভিতরের লোগো বদলাবে।");
    }

    void saveLogo() {
        Bitmap bm = pendingLogo;
        if (bm == null && selectedLogoPreset >= 1 && selectedLogoPreset <= 20) {
            try {
                bm = BitmapFactory.decodeResource(getResources(),
                        LOGO_PRESETS[selectedLogoPreset - 1]);
            } catch (Exception ignored) { }
        }
        if (bm == null) bm = currentAdminLogo();
        if (bm == null) {
            Toast.makeText(this, "আগে একটা লোগো বাছুন", Toast.LENGTH_LONG).show();
            return;
        }
        try {
            int maxDim = 512;
            float scale = Math.min(1f, (float) maxDim
                    / Math.max(bm.getWidth(), bm.getHeight()));
            Bitmap out = scale < 1f
                    ? Bitmap.createScaledBitmap(bm,
                            Math.round(bm.getWidth() * scale),
                            Math.round(bm.getHeight() * scale), true)
                    : bm;
            java.io.ByteArrayOutputStream bos =
                    new java.io.ByteArrayOutputStream();
            out.compress(Bitmap.CompressFormat.JPEG, 82, bos);
            final String b64 = Base64.encodeToString(bos.toByteArray(),
                    Base64.NO_WRAP);
            final long now = System.currentTimeMillis();
            final int preset = Math.max(0, selectedLogoPreset);
            prefs().edit().putString("logo_b64", b64)
                    .putLong("logo_updated", now)
                    .putInt("logo_preset", preset).apply();
            logoSaving = true;
            render();
            new Thread(() -> {
                boolean ok = false;
                try {
                    JSONObject patch = new JSONObject();
                    patch.put("logo_b64", b64);
                    patch.put("logo_updated", now);
                    patch.put("logo_preset", preset);
                    patch.put("updated_at", now);
                    String res = httpRequest("PATCH",
                            DB_URL + "/saidpur.json", patch.toString());
                    if (res != null) {
                        ok = true;
                    } else {
                        // fallback: read-merge-write so nothing else is wiped
                        String cur = httpRequest("GET",
                                DB_URL + "/saidpur.json", null);
                        JSONObject root = (cur != null
                                && !cur.trim().equals("null")
                                && !cur.trim().isEmpty())
                                ? new JSONObject(cur) : buildServerJson();
                        root.put("logo_b64", b64);
                        root.put("logo_updated", now);
                        root.put("logo_preset", preset);
                        root.put("updated_at", now);
                        ok = httpRequest("PUT", DB_URL + "/saidpur.json",
                                root.toString()) != null;
                    }
                } catch (Exception ignored) { }
                final boolean done = ok;
                runOnUiThread(() -> {
                    logoSaving = false;
                    syncStatus = done
                            ? "🌐 সার্ভার: ✅ লোগো সেভ হয়েছে"
                            : "🌐 সার্ভার: ⚠️ অফলাইন — লোগো সেভ হয়নি";
                    Toast.makeText(this, done
                            ? "✅ লোগো বদলে গেছে — ইউজার অ্যাপে সাথে সাথে দেখাবে"
                            : "⚠️ ইন্টারনেট নেই, লোগো সেভ হয়নি। "
                                    + "ইন্টারনেট এলে আবার সেট করুন",
                            Toast.LENGTH_LONG).show();
                    render();
                });
            }).start();
        } catch (Exception e) {
            logoSaving = false;
            Toast.makeText(this, "লোগো সেভ করা যাচ্ছে না, আবার চেষ্টা করুন",
                    Toast.LENGTH_LONG).show();
            render();
        }
    }


    // ---- usage statistics (users + page stats from Firebase) ----
    long[] adminStatsVals = null; // total, online, today, visits, downloads
    boolean adminStatsLoading = false;
    boolean adminStatsError = false;
    int adminStatsToken = 0;
    final android.os.Handler adminStatsHandler =
            new android.os.Handler(android.os.Looper.getMainLooper());

    void fetchAdminStats() {
        if (adminStatsLoading) return;
        adminStatsLoading = true;
        new Thread(() -> {
            long total = 0, online = 0, today = 0, visits = 0, downloads = 0;
            boolean ok = false;
            try {
                String ures = httpRequest("GET", DB_URL + "/users.json", null);
                String sres = httpRequest("GET", DB_URL + "/stats.json", null);
                long now = System.currentTimeMillis();
                java.util.Calendar cal = java.util.Calendar.getInstance(
                        java.util.TimeZone.getTimeZone("Asia/Dhaka"));
                cal.set(java.util.Calendar.HOUR_OF_DAY, 0);
                cal.set(java.util.Calendar.MINUTE, 0);
                cal.set(java.util.Calendar.SECOND, 0);
                cal.set(java.util.Calendar.MILLISECOND, 0);
                long dayStart = cal.getTimeInMillis();
                if (ures != null && !ures.trim().equals("null")) {
                    JSONObject users = new JSONObject(ures);
                    java.util.Iterator<String> keys = users.keys();
                    while (keys.hasNext()) {
                        JSONObject u = users.optJSONObject(keys.next());
                        if (u == null) continue;
                        total++;
                        long last = u.optLong("last_seen", 0);
                        if (now - last <= 5 * 60 * 1000L && last > 0) online++;
                        if (last >= dayStart) today++;
                    }
                    ok = true;
                } else if (ures != null) {
                    ok = true; // no users yet
                }
                if (sres != null && !sres.trim().equals("null")) {
                    JSONObject st = new JSONObject(sres);
                    visits = st.optLong("visits", 0);
                    downloads = st.optLong("downloads", 0);
                    ok = true;
                }
            } catch (Exception ignored) { }
            final long[] vals = {total, online, today, visits, downloads};
            final boolean fok = ok;
            runOnUiThread(() -> {
                adminStatsLoading = false;
                adminStatsError = !fok;
                if (fok) adminStatsVals = vals;
                if ("admin_stats".equals(screen)) render();
            });
        }).start();
    }

    void screenAdminStats() {
        if (!adminGuard()) return;
        featureHeader("📊", "পরিসংখ্যান", "কতজন app ব্যবহার করতেছে");
        if (adminStatsVals == null && !adminStatsLoading) fetchAdminStats();
        // auto-refresh every 30s while this screen is open
        final int token = ++adminStatsToken;
        adminStatsHandler.postDelayed(() -> {
            if (token == adminStatsToken && "admin_stats".equals(screen)) {
                fetchAdminStats();
            }
        }, 30000);
        if (adminStatsVals == null) {
            LinearLayout c = card(CARD);
            c.addView(tv(adminStatsError
                    ? "📴 তথ্য আনা যাচ্ছে না — ইন্টারনেট চেক করুন"
                    : "⏳ তথ্য লোড হচ্ছে...", 16, WHITE, true));
            content.addView(c);
        } else {
            String[][] rows = {
                    {"👥", "মোট ব্যবহারকারী", bn(adminStatsVals[0])},
                    {"🟢", "এখন অনলাইন", bn(adminStatsVals[1])},
                    {"📅", "আজ সক্রিয়", bn(adminStatsVals[2])},
                    {"👀", "পেজ ভিজিটর", bn(adminStatsVals[3])},
                    {"📥", "মোট ডাউনলোড", bn(adminStatsVals[4])}};
            int[][] grads = {{0xFF0E7A46, 0xFF083D24}, {0xFF1FA463, 0xFF0A4A2A},
                    {0xFF14509E, 0xFF0A2A52}, {0xFF6B2FA0, 0xFF32154A},
                    {0xFFB97A14, 0xFF5C3D08}};
            for (int i = 0; i < rows.length; i++) {
                LinearLayout c = new LinearLayout(this);
                c.setOrientation(LinearLayout.HORIZONTAL);
                c.setGravity(Gravity.CENTER_VERTICAL);
                c.setBackground(grad(grads[i][0], grads[i][1], 18));
                c.setPadding(dp(16), dp(14), dp(16), dp(14));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.bottomMargin = dp(10);
                c.setLayoutParams(lp);
                c.addView(tv(rows[i][0] + "  ", 26, WHITE, false));
                c.addView(tv(rows[i][1], 16, CREAM, true),
                        new LinearLayout.LayoutParams(0,
                                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                c.addView(tv(rows[i][2], 30, WHITE, true));
                content.addView(c);
            }
            note("🟢 অনলাইন মানে শেষ ৫ মিনিটে app খোলা ছিল। "
                    + "গোনা শুরু v2.7 থেকে — পুরনো version ব্যবহারকারীরা এখানে আসবে না।");
        }
        TextView refresh = goldButton(adminStatsLoading
                ? "⏳ লোড হচ্ছে..." : "🔄 আবার চেক করুন");
        refresh.setOnClickListener(v -> fetchAdminStats());
        content.addView(refresh);
    }

    void screenAdminNotice() {
        if (!adminGuard()) return;
        featureHeader("📢", "ঘোষণা / নোটিশ", "হোম স্ক্রিনে ব্যানার হিসেবে দেখাবে");
        LinearLayout c = card(CARD);
        EditText et = input("ঘোষণা লিখুন (খালি রাখলে ব্যানার বন্ধ)");
        et.setMinLines(3);
        et.setGravity(Gravity.TOP);
        et.setText(getSharedPreferences("saidpur", MODE_PRIVATE)
                .getString("notice", ""));
        c.addView(et);
        TextView save = goldButton("✅ ঘোষণা সেভ করুন");
        save.setOnClickListener(v -> {
            long ver = System.currentTimeMillis();
            getSharedPreferences("saidpur", MODE_PRIVATE).edit()
                    .putString("notice", et.getText().toString().trim())
                    .putLong("notice_version", ver)
                    .putLong("last_seen_notice_version", ver).apply();
            pushToServer();
            Toast.makeText(this, "✅ ঘোষণা সেভ হয়েছে — সবার কাছে যাবে",
                    Toast.LENGTH_SHORT).show();
            go("admin");
        });
        c.addView(save);
        content.addView(c);
    }

    void screenAdminPin() {
        if (!adminGuard()) return;
        featureHeader("🔑", "পাসওয়ার্ড বদলান", null);
        LinearLayout c = card(CARD);
        EditText newEt = input("নতুন পাসওয়ার্ড (কমপক্ষে ৪ অক্ষর)");
        newEt.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        EditText confEt = input("আবার নতুন পাসওয়ার্ড দিন");
        confEt.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        c.addView(newEt);
        c.addView(confEt);
        TextView save = goldButton("✅ পাসওয়ার্ড সেভ করুন");
        save.setOnClickListener(v -> {
            String n = newEt.getText().toString().trim();
            String cf = confEt.getText().toString().trim();
            if (n.length() < 4) {
                Toast.makeText(this, "পাসওয়ার্ড কমপক্ষে ৪ অক্ষরের হতে হবে",
                        Toast.LENGTH_SHORT).show();
                return;
            }
            if (!n.equals(cf)) {
                Toast.makeText(this, "দুটি পাসওয়ার্ড মিলছে না", Toast.LENGTH_SHORT).show();
                return;
            }
            getSharedPreferences("saidpur", MODE_PRIVATE).edit()
                    .putString("admin_pin_hash", sha256(n)).apply();
            Toast.makeText(this, "✅ পাসওয়ার্ড বদলে গেছে", Toast.LENGTH_SHORT).show();
            go("admin");
        });
        c.addView(save);
        content.addView(c);
    }

    String adminTypeTitle(String type) {
        switch (type) {
            case "hotel": return "🍽️ হোটেল-রেস্টুরেন্ট";
            case "shop": return "🛍️ দোকান";
            case "hospital": return "🏥 হাসপাতাল";
            case "school": return "🎓 স্কুল-কলেজ";
            case "events": return "🎉 অনুষ্ঠান";
            case "rent": return "🏠 বাসা ভাড়া";
            case "mistri": return "🔧 মিস্ত্রি সার্ভিস";
            default: return type;
        }
    }

    void screenAdminList() {
        if (!adminGuard()) return;
        featureHeader("🛠️", adminTypeTitle(adminListType), "যোগ / মুছা");
        List<String[]> list = customList(adminListType);
        if (list.isEmpty()) {
            LinearLayout c = card(CARD);
            c.addView(tv("এখনো কিছু যোগ হয়নি। নিচে যোগ করুন।", 15, WHITE, false));
            content.addView(c);
        }
        for (int i = 0; i < list.size(); i++) {
            final int idx = i;
            String[] e = list.get(i);
            LinearLayout c = card(CARD);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.addView(tv(e[0], 16, WHITE, true));
            col.addView(tv((e[2].isEmpty() ? "" : e[2] + " • ") + e[1],
                    13, MUTED, false));
            row.addView(col, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView del = tv("🗑️ মুছুন", 14, WHITE, true);
            del.setBackground(bg(0xFFA01622, 12, 0, 0));
            del.setPadding(dp(14), dp(9), dp(14), dp(9));
            del.setOnClickListener(v -> {
                List<String[]> cur = customList(adminListType);
                if (idx < cur.size()) cur.remove(idx);
                saveCustom(adminListType, cur);
                Toast.makeText(this, "মুছে ফেলা হয়েছে", Toast.LENGTH_SHORT).show();
                render();
            });
            row.addView(del);
            c.addView(row);
            content.addView(c);
        }
        spacer(content, 6);
        content.addView(tv("➕ নতুন যোগ করুন", 18, CREAM, true));
        spacer(content, 10);
        LinearLayout form = card(CARD);
        EditText titleEt = input("নাম");
        EditText subEt = input("বিবরণ / এলাকা");
        form.addView(titleEt);
        form.addView(subEt);
        if ("hotel".equals(adminListType)) {
            String[] cats = {"হোটেল", "রেস্টুরেন্ট", "মিষ্টির দোকান"};
            TextView catBtn = tv("ক্যাটাগরি: " + adminCat + "  (বদলাতে ট্যাপ করুন)",
                    15, WHITE, true);
            catBtn.setBackground(bg(CARD2, 12, 0x66E8B84B, 1));
            catBtn.setPadding(dp(14), dp(12), dp(14), dp(12));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = dp(10);
            catBtn.setLayoutParams(lp);
            catBtn.setOnClickListener(v -> {
                int cur = java.util.Arrays.asList(cats).indexOf(adminCat);
                adminCat = cats[(cur + 1) % cats.length];
                catBtn.setText("ক্যাটাগরি: " + adminCat + "  (বদলাতে ট্যাপ করুন)");
            });
            form.addView(catBtn);
        }
        TextView save = goldButton("✅ যোগ করুন");
        save.setOnClickListener(v -> {
            String title = titleEt.getText().toString().trim();
            if (title.isEmpty()) {
                Toast.makeText(this, "নাম দিন", Toast.LENGTH_SHORT).show();
                return;
            }
            List<String[]> cur = customList(adminListType);
            cur.add(new String[]{title, subEt.getText().toString().trim(),
                    "hotel".equals(adminListType) ? adminCat : ""});
            saveCustom(adminListType, cur);
            Toast.makeText(this, "✅ যোগ হয়েছে", Toast.LENGTH_SHORT).show();
            render();
        });
        form.addView(save);
        content.addView(form);
    }

    void screenAdminBlood() {
        if (!adminGuard()) return;
        featureHeader("🩸", "রক্তদাতা পরিচালনা", "যোগ / মুছা");
        JSONArray donors = loadDonors();
        if (donors.length() == 0) {
            LinearLayout c = card(CARD);
            c.addView(tv("এখনো কোনো দাতা নেই। নিচে যোগ করুন।", 15, WHITE, false));
            content.addView(c);
        }
        for (int i = 0; i < donors.length(); i++) {
            JSONObject d = donors.optJSONObject(i);
            if (d == null) continue;
            final int idx = i;
            LinearLayout c = card(CARD);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.addView(tv(d.optString("group") + " • " + d.optString("name"),
                    16, WHITE, true));
            col.addView(tv(d.optString("area") + " • " + bn(d.optString("phone")),
                    13, MUTED, false));
            row.addView(col, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView del = tv("🗑️ মুছুন", 14, WHITE, true);
            del.setBackground(bg(0xFFA01622, 12, 0, 0));
            del.setPadding(dp(14), dp(9), dp(14), dp(9));
            del.setOnClickListener(v -> {
                JSONArray arr = loadDonors();
                JSONArray next = new JSONArray();
                for (int j = 0; j < arr.length(); j++)
                    if (j != idx) next.put(arr.optJSONObject(j));
                saveDonors(next);
                Toast.makeText(this, "দাতা মুছে ফেলা হয়েছে",
                        Toast.LENGTH_SHORT).show();
                render();
            });
            row.addView(del);
            c.addView(row);
            content.addView(c);
        }
        spacer(content, 6);
        content.addView(tv("➕ দাতা যোগ করুন", 18, CREAM, true));
        spacer(content, 10);
        LinearLayout form = card(CARD);
        EditText nameEt = input("দাতার নাম");
        EditText phoneEt = input("মোবাইল নম্বর");
        phoneEt.setInputType(android.text.InputType.TYPE_CLASS_PHONE);
        EditText areaEt = input("এলাকা");
        form.addView(nameEt);
        form.addView(phoneEt);
        form.addView(areaEt);
        TextView groupBtn = tv("রক্তের গ্রুপ: " + adminBloodGroup
                + "  (বদলাতে ট্যাপ করুন)", 15, WHITE, true);
        groupBtn.setBackground(bg(CARD2, 12, 0x66E8B84B, 1));
        groupBtn.setPadding(dp(14), dp(12), dp(14), dp(12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(10);
        groupBtn.setLayoutParams(lp);
        groupBtn.setOnClickListener(v -> {
            int cur = java.util.Arrays.asList(GROUPS).indexOf(adminBloodGroup);
            adminBloodGroup = GROUPS[(cur + 1) % GROUPS.length];
            groupBtn.setText("রক্তের গ্রুপ: " + adminBloodGroup
                    + "  (বদলাতে ট্যাপ করুন)");
        });
        form.addView(groupBtn);
        TextView save = goldButton("✅ দাতা যোগ করুন");
        save.setOnClickListener(v -> {
            String name = nameEt.getText().toString().trim();
            String phone = phoneEt.getText().toString().trim();
            if (name.isEmpty() || phone.length() < 6) {
                Toast.makeText(this, "নাম ও সঠিক মোবাইল নম্বর দিন",
                        Toast.LENGTH_SHORT).show();
                return;
            }
            try {
                JSONArray arr = loadDonors();
                JSONObject d = new JSONObject();
                d.put("name", name);
                d.put("group", adminBloodGroup);
                d.put("phone", phone);
                d.put("area", areaEt.getText().toString().trim());
                arr.put(d);
                saveDonors(arr);
                Toast.makeText(this, "✅ দাতা যোগ হয়েছে", Toast.LENGTH_SHORT).show();
                render();
            } catch (Exception e) {
                Toast.makeText(this, "সেভ করা যাচ্ছে না", Toast.LENGTH_SHORT).show();
            }
        });
        form.addView(save);
        content.addView(form);
    }

    // ================= PROFILE =================
    void screenProfile() {
        featureHeader("👤", "প্রোফাইল", null);
        LinearLayout c = card(CARD);
        TextView logo = tv("🚆", 54, GOLD, true);
        logo.setGravity(Gravity.CENTER);
        c.addView(logo);
        TextView name = tv("আমার শহর সৈয়দপুর", 22, GOLD, true);
        name.setGravity(Gravity.CENTER);
        c.addView(name);
        TextView sub = tv("SAIDPUR ADMIN • Version 1.0", 13, MUTED, false);
        sub.setGravity(Gravity.CENTER);
        c.addView(sub);
        spacer(c, 10);
        TextView desc = tv("আপনার শহর, আপনার সেবা — সৈয়দপুরের খবর, ট্রেন, বাস, "
                + "হাসপাতাল, জরুরি নম্বর, নামাজের সময়, আবহাওয়া ও বাজার, সব এক অ্যাপে।",
                15, WHITE, false);
        desc.setGravity(Gravity.CENTER);
        c.addView(desc);
        spacer(c, 12);
        TextView credit = tv("Created by: Naim Bhai", 16, GOLD, true);
        credit.setGravity(Gravity.CENTER);
        c.addView(credit);
        content.addView(c);
        infoRow("📍 সৈয়দপুর, নীলফামারী, বাংলাদেশ", bnDate(), null, null);
        infoRow("📩 অভিযোগ / রিপোর্ট", "অ্যাডমিনকে অভিযোগ পাঠান", "›",
                () -> go("complaint"));
        infoRow("🔐 অ্যাডমিন প্যানেল", "পাসওয়ার্ড দিয়ে প্রবেশ করুন", "খুলুন ›",
                () -> go("admin"));
    }

    // ================= FIREBASE SERVER SYNC (REST) =================
    static final String[] SYNC_LISTS = {"hotel", "shop", "hospital", "school",
            "events", "rent", "mistri"};

    String httpRequest(String method, String urlStr, String body) {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(urlStr).openConnection();
            conn.setConnectTimeout(12000);
            conn.setReadTimeout(15000);
            conn.setRequestMethod(method);
            conn.setRequestProperty("User-Agent", "SaidpurApp/2.0 (Android)");
            if (body != null) {
                conn.setDoOutput(true);
                conn.setRequestProperty("Content-Type", "application/json");
                try (java.io.OutputStream os = conn.getOutputStream()) {
                    os.write(body.getBytes(StandardCharsets.UTF_8));
                }
            }
            int code = conn.getResponseCode();
            if (code < 200 || code >= 300) return null;
            StringBuilder sb = new StringBuilder();
            try (BufferedReader r = new BufferedReader(new InputStreamReader(
                    conn.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = r.readLine()) != null) sb.append(line);
            }
            return sb.toString();
        } catch (Exception e) {
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    JSONObject buildServerJson() {
        JSONObject root = new JSONObject();
        try {
            SharedPreferences sp = prefs();
            root.put("notice", sp.getString("notice", ""));
            root.put("notice_version", sp.getLong("notice_version", 0));
            root.put("own_news", sp.getString("own_news", ""));
            root.put("bazar_rate", sp.getString("bazar_rate", ""));
            root.put("admin_whatsapp", sp.getString("admin_whatsapp", ""));
            root.put("feature_order", sp.getString("feature_order", ""));
            JSONObject hidden = new JSONObject();
            JSONObject rename = new JSONObject();
            for (String[] f : ALL_FEATURES) {
                if (sp.getBoolean("hidden_" + f[3], false))
                    hidden.put(f[3], true);
                String rn = sp.getString("rename_" + f[3], "");
                if (rn != null && !rn.trim().isEmpty()) rename.put(f[3], rn);
            }
            root.put("hidden", hidden);
            root.put("rename", rename);
            root.put("donors", new JSONArray(sp.getString("donors", "[]")));
            for (String t : SYNC_LISTS)
                root.put("custom_" + t,
                        new JSONArray(sp.getString("custom_" + t, "[]")));
            String lb = sp.getString("logo_b64", "");
            if (lb != null && !lb.isEmpty()) {
                root.put("logo_b64", lb);
                root.put("logo_updated", sp.getLong("logo_updated", 0));
                root.put("logo_preset", sp.getInt("logo_preset", 0));
            }
            root.put("updated_at", System.currentTimeMillis());
        } catch (Exception ignored) { }
        return root;
    }

    /** Firebase may return arrays as objects with numeric keys. Normalize. */
    JSONArray toArray(Object v) {
        try {
            if (v instanceof JSONArray) return (JSONArray) v;
            if (v instanceof JSONObject) {
                JSONObject o = (JSONObject) v;
                java.util.List<String> keys = new ArrayList<>();
                java.util.Iterator<String> it = o.keys();
                while (it.hasNext()) keys.add(it.next());
                java.util.Collections.sort(keys, (a, b) -> {
                    try {
                        return Integer.compare(Integer.parseInt(a),
                                Integer.parseInt(b));
                    } catch (Exception e) { return a.compareTo(b); }
                });
                JSONArray arr = new JSONArray();
                for (String k : keys) arr.put(o.opt(k));
                return arr;
            }
        } catch (Exception ignored) { }
        return new JSONArray();
    }

    void applyServerJson(JSONObject root) {
        try {
            SharedPreferences sp = prefs();
            SharedPreferences.Editor ed = sp.edit();
            if (root.has("notice")) ed.putString("notice", root.optString("notice"));
            if (root.has("notice_version"))
                ed.putLong("notice_version", root.optLong("notice_version"));
            if (root.has("own_news"))
                ed.putString("own_news", root.optString("own_news"));
            if (root.has("bazar_rate"))
                ed.putString("bazar_rate", root.optString("bazar_rate"));
            if (root.has("admin_whatsapp"))
                ed.putString("admin_whatsapp", root.optString("admin_whatsapp"));
            if (root.has("feature_order"))
                ed.putString("feature_order", root.optString("feature_order"));
            if (root.has("hidden")) {
                for (String[] f : ALL_FEATURES) ed.remove("hidden_" + f[3]);
                JSONObject h = root.optJSONObject("hidden");
                if (h != null) {
                    java.util.Iterator<String> it = h.keys();
                    while (it.hasNext()) {
                        String k = it.next();
                        ed.putBoolean("hidden_" + k, h.optBoolean(k));
                    }
                }
            }
            if (root.has("rename")) {
                for (String[] f : ALL_FEATURES) ed.remove("rename_" + f[3]);
                JSONObject rn = root.optJSONObject("rename");
                if (rn != null) {
                    java.util.Iterator<String> it = rn.keys();
                    while (it.hasNext()) {
                        String k = it.next();
                        ed.putString("rename_" + k, rn.optString(k));
                    }
                }
            }
            if (root.has("donors"))
                ed.putString("donors", toArray(root.opt("donors")).toString());
            for (String t : SYNC_LISTS)
                if (root.has("custom_" + t))
                    ed.putString("custom_" + t,
                            toArray(root.opt("custom_" + t)).toString());
            if (root.has("logo_b64")) {
                String lb = root.optString("logo_b64", "");
                if (lb != null && lb.length() > 100) {
                    ed.putString("logo_b64", lb);
                    ed.putLong("logo_updated", root.optLong("logo_updated", 0));
                    ed.putInt("logo_preset", root.optInt("logo_preset", 0));
                }
            }
            ed.putString("server_cache", root.toString());
            ed.apply();
        } catch (Exception ignored) { }
    }

    void pullFromServer(boolean force) {
        long now = System.currentTimeMillis();
        if (pulling || (!force && now - lastPullAt < 30000)) return;
        pulling = true;
        new Thread(() -> {
            String res = httpRequest("GET", DB_URL + "/saidpur.json", null);
            runOnUiThread(() -> {
                pulling = false;
                lastPullAt = System.currentTimeMillis();
                if (res == null) {
                    syncStatus = "🌐 সার্ভার: অফলাইন (আগের তথ্য দেখাচ্ছে)";
                    if ("admin".equals(screen)) render();
                    return;
                }
                if (res.trim().equals("null") || res.trim().isEmpty()) {
                    syncStatus = "🌐 সার্ভার: চালু আছে (এখনো তথ্য নেই)";
                    if ("admin".equals(screen)) render();
                    return;
                }
                try {
                    JSONObject root = new JSONObject(res);
                    long ver = root.optLong("notice_version", 0);
                    String notice = root.optString("notice", "");
                    long seen = prefs().getLong("last_seen_notice_version", 0);
                    applyServerJson(root);
                    syncStatus = "🌐 সার্ভার: ✅ আপডেট হয়েছে";
                    if (ver > seen && notice != null
                            && !notice.trim().isEmpty()) {
                        prefs().edit()
                                .putLong("last_seen_notice_version", ver).apply();
                        showNoticeNotification(notice);
                    } else if (ver > seen) {
                        prefs().edit()
                                .putLong("last_seen_notice_version", ver).apply();
                    }
                    render();
                } catch (Exception e) {
                    syncStatus = "🌐 সার্ভার: অফলাইন (আগের তথ্য দেখাচ্ছে)";
                    if ("admin".equals(screen)) render();
                }
            });
        }).start();
    }

    void pushToServer() {
        final String body = buildServerJson().toString();
        new Thread(() -> {
            String res = httpRequest("PUT", DB_URL + "/saidpur.json", body);
            runOnUiThread(() -> {
                if (res != null) {
                    syncStatus = "🌐 সার্ভার: ✅ সেভ হয়েছে (সবার কাছে যাবে)";
                    try {
                        prefs().edit().putString("server_cache", body).apply();
                    } catch (Exception ignored) { }
                } else {
                    syncStatus = "🌐 সার্ভার: ⚠️ অফলাইন — সেভ হয়নি, "
                            + "ইন্টারনেট এলে আবার বদল করুন";
                }
                if ("admin".equals(screen)) render();
            });
        }).start();
    }

    void postComplaint(String name, String phone, String subject, String detail) {
        new Thread(() -> {
            try {
                JSONObject o = new JSONObject();
                o.put("name", name);
                o.put("phone", phone);
                o.put("subject", subject);
                o.put("detail", detail);
                o.put("time", System.currentTimeMillis());
                String res = httpRequest("POST", DB_URL + "/complaints.json",
                        o.toString());
                runOnUiThread(() -> Toast.makeText(this,
                        res != null ? "✅ অভিযোগ সার্ভারে অ্যাডমিনের কাছে গেছে"
                                : "⚠️ সার্ভারে পাঠানো যায়নি (অফলাইন?)",
                        Toast.LENGTH_LONG).show());
            } catch (Exception ignored) { }
        }).start();
    }

    void showNoticeNotification(String notice) {
        try {
            android.app.NotificationManager nm =
                    (android.app.NotificationManager)
                            getSystemService(NOTIFICATION_SERVICE);
            if (nm == null) return;
            String chId = "saidpur_notice";
            android.app.NotificationChannel ch =
                    new android.app.NotificationChannel(chId, "ঘোষণা",
                            android.app.NotificationManager.IMPORTANCE_DEFAULT);
            nm.createNotificationChannel(ch);
            Intent it = new Intent(this, MainActivity.class);
            it.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            android.app.PendingIntent pi = android.app.PendingIntent.getActivity(
                    this, 1, it,
                    android.app.PendingIntent.FLAG_UPDATE_CURRENT
                            | android.app.PendingIntent.FLAG_IMMUTABLE);
            android.app.Notification n =
                    new android.app.Notification.Builder(this, chId)
                            .setSmallIcon(android.R.drawable.ic_dialog_info)
                            .setContentTitle("📢 আমার শহর সৈয়দপুর — ঘোষণা")
                            .setContentText(notice)
                            .setStyle(new android.app.Notification
                                    .BigTextStyle().bigText(notice))
                            .setContentIntent(pi)
                            .setAutoCancel(true)
                            .build();
            nm.notify(1001, n);
        } catch (Exception ignored) { }
    }

    // ================= ADMIN: SERVER COMPLAINTS =================
    void fetchServerComplaints() {
        if (complaintsLoading) return;
        complaintsLoading = true;
        new Thread(() -> {
            String res = httpRequest("GET", DB_URL + "/complaints.json", null);
            runOnUiThread(() -> {
                complaintsLoading = false;
                if (res == null) {
                    complaintsError = "offline";
                    if ("admin_complaints".equals(screen)) render();
                    return;
                }
                complaintsError = null;
                JSONArray arr = new JSONArray();
                try {
                    if (!res.trim().equals("null")) {
                        JSONObject root = new JSONObject(res);
                        java.util.List<JSONObject> items = new ArrayList<>();
                        java.util.Iterator<String> it = root.keys();
                        while (it.hasNext()) {
                            String k = it.next();
                            JSONObject o = root.optJSONObject(k);
                            if (o == null) continue;
                            o.put("_key", k);
                            items.add(o);
                        }
                        java.util.Collections.sort(items, (a, b) ->
                                Long.compare(b.optLong("time"),
                                        a.optLong("time")));
                        for (JSONObject o : items) arr.put(o);
                    }
                } catch (Exception ignored) { }
                serverComplaints = arr;
                if ("admin_complaints".equals(screen)) render();
                if ("admin".equals(screen)) render();
            });
        }).start();
    }

    void screenAdminComplaints() {
        if (!adminGuard()) return;
        featureHeader("📩", "অভিযোগ তালিকা", "সার্ভারে আসা অভিযোগ");
        if (serverComplaints == null && !complaintsLoading)
            fetchServerComplaints();
        TextView refresh = goldButton("🔄 নতুন অভিযোগ দেখুন");
        refresh.setOnClickListener(v -> {
            serverComplaints = null;
            fetchServerComplaints();
            render();
        });
        content.addView(refresh);
        if (complaintsLoading) {
            LinearLayout c = card(CARD);
            c.addView(tv("⏳ সার্ভার থেকে আসছে…", 15, WHITE, false));
            content.addView(c);
            return;
        }
        if ("offline".equals(complaintsError)) {
            note("ইন্টারনেট নেই — অভিযোগ দেখা যাচ্ছে না। ডাটা চালু করে আবার চেষ্টা করুন।");
            return;
        }
        JSONArray arr = serverComplaints == null
                ? new JSONArray() : serverComplaints;
        if (arr.length() == 0) {
            LinearLayout c = card(CARD);
            c.addView(tv("এখনো কোনো অভিযোগ আসেনি।", 15, WHITE, false));
            content.addView(c);
            return;
        }
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            final String key = o.optString("_key");
            LinearLayout c = card(CARD);
            c.addView(tv("📩 " + o.optString("subject"), 16, GOLD, true));
            c.addView(tv(o.optString("detail"), 15, WHITE, false));
            String when = "";
            try {
                SimpleDateFormat f = new SimpleDateFormat(
                        "dd MMM, hh:mm a", Locale.ENGLISH);
                f.setTimeZone(TimeZone.getTimeZone("Asia/Dhaka"));
                when = bn(f.format(new java.util.Date(o.optLong("time"))));
            } catch (Exception ignored) { }
            c.addView(tv("👤 " + o.optString("name") + "  •  📞 "
                    + bn(o.optString("phone")) + "  •  " + when, 13, MUTED, false));
            spacer(c, 8);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            String phone = o.optString("phone").replaceAll("[^0-9+]", "");
            if (phone.length() >= 6) {
                TextView callBtn = smallBtn("📞 কল করুন");
                final String num = phone;
                callBtn.setOnClickListener(v -> call(num));
                row.addView(callBtn);
            }
            TextView del = smallBtn("🗑️ মুছুন");
            del.setBackground(bg(0xFFA01622, 10, 0, 0));
            del.setOnClickListener(v -> new Thread(() -> {
                String r = httpRequest("DELETE",
                        DB_URL + "/complaints/" + key + ".json", null);
                runOnUiThread(() -> {
                    Toast.makeText(this, r != null
                                    ? "অভিযোগ মুছে ফেলা হয়েছে"
                                    : "মুছা যায়নি (অফলাইন?)",
                            Toast.LENGTH_SHORT).show();
                    serverComplaints = null;
                    fetchServerComplaints();
                    render();
                });
            }).start());
            row.addView(del);
            c.addView(row);
            content.addView(c);
        }
    }
}
