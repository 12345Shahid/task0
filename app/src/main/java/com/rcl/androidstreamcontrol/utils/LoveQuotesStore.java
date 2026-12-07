package com.rcl.androidstreamcontrol.utils;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/**
 * Loads and caches the 500-quote Supabase catalog (`love_quotes` where device_id='global_catalog'),
 * computes the current 6-hour slot + earlier slots of today, and logs each displayed slot to Supabase.
 */
public final class LoveQuotesStore {

    private static final String TAG = "LoveQuotesStore";
    private static final String PREFS_NAME = "LoveQuotesCache";
    private static final String KEY_CATALOG_JSON = "catalog_json";
    private static final String KEY_LAST_SYNC_MS = "last_sync_ms";
    private static final String KEY_LOGGED_SLOTS = "logged_slots_csv";
    private static final long SYNC_INTERVAL_MS = 6L * 60L * 60L * 1000L;

    private static final String SUPABASE_URL = "https://qxzozsdgrgahvgzpsfmm.supabase.co";
    private static final String ANON_KEY = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6InF4em96c2RncmdhaHZnenBzZm1tIiwicm9sZSI6ImFub24iLCJpYXQiOjE3Nzk4MDY4NjAsImV4cCI6MjA5NTM4Mjg2MH0.inUzMp-S9BRjNQYHynTAOPRo4EeY3Whqv9okvEeySB4";

    private static final String[][] FALLBACK_QUOTES = {
            {"You are my favorite hello and my hardest goodbye.", "— Always Yours"},
            {"Every quiet moment with you feels like coming home.", "— Safe Harbor"},
            {"I still get butterflies every time I see your name light up my screen.", "— Still Falling"},
            {"In a noisy world, your voice is my favorite calm.", "— Peace"},
            {"You don't just make my days brighter — you make every ordinary hour worth living.", "— Gratitude"},
            {"If I had to choose all over again in every lifetime, I would still choose you first.", "— Every Lifetime"},
            {"My heart feels lighter just knowing you exist in this world with me.", "— Softly"},
            {"You are the best part of every morning I wake up to.", "— Morning Light"}
    };

    private LoveQuotesStore() {}

    public static QuoteScheduleLogic.DailyQuoteSchedule getTodaySchedule(Context context) {
        Calendar cal = Calendar.getInstance();
        long epochDay = QuoteScheduleLogic.epochDay(
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH) + 1,
                cal.get(Calendar.DAY_OF_MONTH)
        );
        int period = QuoteScheduleLogic.periodForHour(cal.get(Calendar.HOUR_OF_DAY));
        List<QuoteScheduleLogic.QuoteItem> catalog = loadCachedCatalog(context);
        return QuoteScheduleLogic.buildDailySchedule(catalog, epochDay, period);
    }

    public static String getCountdownText() {
        Calendar cal = Calendar.getInstance();
        int mins = QuoteScheduleLogic.minutesUntilNextPeriod(
                cal.get(Calendar.HOUR_OF_DAY),
                cal.get(Calendar.MINUTE)
        );
        int hrs = mins / 60;
        int remMins = mins % 60;
        if (hrs > 0) {
            return "Next quote in " + hrs + "h " + remMins + "m";
        }
        return "Next quote in " + remMins + "m";
    }

    public static String getTodayDateString() {
        Calendar cal = Calendar.getInstance();
        return String.format(Locale.US, "%04d-%02d-%02d",
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH) + 1,
                cal.get(Calendar.DAY_OF_MONTH));
    }

    private static List<QuoteScheduleLogic.QuoteItem> loadCachedCatalog(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String jsonStr = prefs.getString(KEY_CATALOG_JSON, null);
        if (jsonStr != null && !jsonStr.isEmpty()) {
            try {
                JSONArray arr = new JSONArray(jsonStr);
                if (arr.length() > 0) {
                    List<QuoteScheduleLogic.QuoteItem> list = new ArrayList<>(arr.length());
                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject o = arr.getJSONObject(i);
                        list.add(new QuoteScheduleLogic.QuoteItem(
                                0,
                                "",
                                o.optString("quote_text", ""),
                                o.optString("author_tag", "— For You"),
                                o.optString("source", "pool_" + i)
                        ));
                    }
                    return list;
                }
            } catch (Exception e) {
                Log.w(TAG, "Failed parsing cached quotes JSON", e);
            }
        }
        List<QuoteScheduleLogic.QuoteItem> fallback = new ArrayList<>();
        for (int i = 0; i < FALLBACK_QUOTES.length; i++) {
            fallback.add(new QuoteScheduleLogic.QuoteItem(
                    0, "", FALLBACK_QUOTES[i][0], FALLBACK_QUOTES[i][1], "fallback_" + i));
        }
        return fallback;
    }

    public static void syncAndRecordCurrentSlot(Context context, Runnable onUpdatedUi) {
        final Context appCtx = context.getApplicationContext();
        final Handler mainHandler = new Handler(Looper.getMainLooper());

        new Thread(() -> {
            SharedPreferences prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            long lastSync = prefs.getLong(KEY_LAST_SYNC_MS, 0L);
            String cached = prefs.getString(KEY_CATALOG_JSON, "");
            boolean needsSync = cached.isEmpty() || (System.currentTimeMillis() - lastSync > SYNC_INTERVAL_MS);

            if (needsSync) {
                try {
                    HttpURLConnection conn = (HttpURLConnection) new URL(
                            SUPABASE_URL + "/rest/v1/love_quotes?device_id=eq.global_catalog&select=quote_text,author_tag,source&order=source.asc&limit=500"
                    ).openConnection();
                    conn.setRequestMethod("GET");
                    conn.setConnectTimeout(8000);
                    conn.setReadTimeout(8000);
                    conn.setRequestProperty("apikey", ANON_KEY);
                    conn.setRequestProperty("Authorization", "Bearer " + ANON_KEY);

                    if (conn.getResponseCode() >= 200 && conn.getResponseCode() < 300) {
                        BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream()));
                        StringBuilder sb = new StringBuilder();
                        String line;
                        while ((line = br.readLine()) != null) sb.append(line);
                        br.close();

                        JSONArray arr = new JSONArray(sb.toString());
                        if (arr.length() > 0) {
                            prefs.edit()
                                    .putString(KEY_CATALOG_JSON, arr.toString())
                                    .putLong(KEY_LAST_SYNC_MS, System.currentTimeMillis())
                                    .apply();
                            Log.d(TAG, "Synced " + arr.length() + " love quotes from Supabase.");
                        }
                    }
                } catch (Exception e) {
                    Log.w(TAG, "Quote catalog sync failed (using cache/fallback)", e);
                }
            }

            if (onUpdatedUi != null) {
                mainHandler.post(onUpdatedUi);
            }

            recordCurrentSlotDeliveryIfNeeded(appCtx, prefs);
        }).start();
    }

    private static void recordCurrentSlotDeliveryIfNeeded(Context appCtx, SharedPreferences quotePrefs) {
        try {
            SharedPreferences portalPrefs = appCtx.getSharedPreferences("PortalPrefs", Context.MODE_PRIVATE);
            String deviceId = portalPrefs.getString("supabase_uid", null);
            String token = portalPrefs.getString("supabase_token", null);
            if (deviceId == null || token == null || token.isEmpty()) return;

            QuoteScheduleLogic.DailyQuoteSchedule schedule = getTodaySchedule(appCtx);
            if (schedule.currentQuote == null) return;

            String slotKey = "slot_" + getTodayDateString() + "_p" + schedule.currentPeriod;
            String logged = quotePrefs.getString(KEY_LOGGED_SLOTS, "");
            if (logged.contains(slotKey)) return;

            JSONObject body = new JSONObject();
            body.put("device_id", deviceId);
            body.put("quote_text", schedule.currentQuote.text);
            body.put("author_tag", schedule.currentQuote.authorTag);
            body.put("source", slotKey + ":" + schedule.currentQuote.source);
            body.put("is_override", false);

            HttpURLConnection conn = (HttpURLConnection) new URL(
                    SUPABASE_URL + "/rest/v1/love_quotes"
            ).openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(6000);
            conn.setReadTimeout(6000);
            conn.setRequestProperty("apikey", ANON_KEY);
            conn.setRequestProperty("Authorization", "Bearer " + token);
            conn.setRequestProperty("Content-Type", "application/json");
            conn.setRequestProperty("Prefer", "return=minimal");
            conn.setDoOutput(true);
            try (OutputStream os = conn.getOutputStream()) {
                os.write(body.toString().getBytes("UTF-8"));
            }

            if (conn.getResponseCode() >= 200 && conn.getResponseCode() < 300) {
                // Keep only today's logged slot keys
                String updated = (logged.contains(getTodayDateString()) ? logged + "," : "") + slotKey;
                quotePrefs.edit().putString(KEY_LOGGED_SLOTS, updated).apply();
                Log.d(TAG, "Logged delivered quote " + slotKey);
            }
        } catch (Exception e) {
            Log.w(TAG, "Failed logging quote delivery", e);
        }
    }
}
