package com.rcl.androidstreamcontrol.utils;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Date;
import java.util.List;
import java.util.Map;

/**
 * SharedPreferences-backed persistence helper for mental health & companion features.
 * Reads/writes the same "MindAnchorPrefs" shared with MindAnchorActivity.
 */
public class WellnessStore {

    public static final String PREFS_NAME = "MindAnchorPrefs";
    private static final String KEY_MOOD = "mood";
    private static final String KEY_MOOD_LABEL = "mood_label";
    private static final String KEY_MOOD_HISTORY = "mood_history_map";
    private static final String KEY_THOUGHTS = "saved_thoughts_list";
    private static final String KEY_AFFIRMATION_IDX = "affirmation_index";
    private static final String KEY_PROMPT_IDX = "journal_prompt_index";
    private static final String KEY_WORRIES = "worry_box_list";

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public static String getCurrentAffirmation(Context ctx) {
        int idx = prefs(ctx).getInt(KEY_AFFIRMATION_IDX, 0);
        return WellnessLogic.getAffirmation(idx);
    }

    public static String cycleAffirmation(Context ctx) {
        SharedPreferences p = prefs(ctx);
        int nextIdx = (p.getInt(KEY_AFFIRMATION_IDX, 0) + 1) % WellnessLogic.AFFIRMATIONS.size();
        p.edit().putInt(KEY_AFFIRMATION_IDX, nextIdx).apply();
        return WellnessLogic.getAffirmation(nextIdx);
    }

    public static String getCurrentPrompt(Context ctx) {
        int idx = prefs(ctx).getInt(KEY_PROMPT_IDX, 0);
        return WellnessLogic.getPrompt(idx);
    }

    public static String cyclePrompt(Context ctx) {
        SharedPreferences p = prefs(ctx);
        int nextIdx = (p.getInt(KEY_PROMPT_IDX, 0) + 1) % WellnessLogic.JOURNAL_PROMPTS.size();
        p.edit().putInt(KEY_PROMPT_IDX, nextIdx).apply();
        return WellnessLogic.getPrompt(nextIdx);
    }

    public static void logTodayMood(Context ctx, String emoji, String label, List<String> tags) {
        SharedPreferences p = prefs(ctx);
        String todayKey = WellnessLogic.formatDateKey(new Date());
        String existingHistory = p.getString(KEY_MOOD_HISTORY, "{}");
        String updatedHistory = WellnessLogic.upsertDayMood(existingHistory, todayKey, emoji, label, tags);

        SharedPreferences.Editor editor = p.edit().putString(KEY_MOOD_HISTORY, updatedHistory);
        if (emoji != null && !emoji.isEmpty()) editor.putString(KEY_MOOD, emoji);
        if (label != null && !label.isEmpty()) editor.putString(KEY_MOOD_LABEL, label);
        editor.apply();
    }

    public static WellnessLogic.DayMoodEntry getTodayMoodEntry(Context ctx) {
        String todayKey = WellnessLogic.formatDateKey(new Date());
        Map<String, WellnessLogic.DayMoodEntry> map = WellnessLogic.parseMoodHistory(
                prefs(ctx).getString(KEY_MOOD_HISTORY, "{}"));
        WellnessLogic.DayMoodEntry entry = map.get(todayKey);
        if (entry != null) return entry;

        // Fall back to legacy saved mood key for backward compatibility
        WellnessLogic.DayMoodEntry fallback = new WellnessLogic.DayMoodEntry();
        fallback.date = todayKey;
        fallback.emoji = prefs(ctx).getString(KEY_MOOD, "--");
        fallback.label = prefs(ctx).getString(KEY_MOOD_LABEL, "");
        return fallback;
    }

    public static List<WellnessLogic.DayMoodEntry> getRecentMoodDays(Context ctx, int numDays) {
        String historyJson = prefs(ctx).getString(KEY_MOOD_HISTORY, "{}");
        return WellnessLogic.getRecentDays(historyJson, new Date(), numDays);
    }

    public static void saveThoughtOrCbt(Context ctx, String rawThought, String trap, String reframe) {
        SharedPreferences p = prefs(ctx);
        String existing = p.getString(KEY_THOUGHTS, "[]");
        Date now = new Date();
        String updated = WellnessLogic.addThought(
                existing,
                rawThought,
                trap,
                reframe,
                now.getTime(),
                WellnessLogic.formatDisplayDate(now));
        p.edit().putString(KEY_THOUGHTS, updated).apply();
    }

    public static List<WellnessLogic.ThoughtEntry> getSavedThoughts(Context ctx) {
        return WellnessLogic.parseThoughts(prefs(ctx).getString(KEY_THOUGHTS, "[]"));
    }

    public static String getWorriesJson(Context ctx) {
        return prefs(ctx).getString(KEY_WORRIES, "[]");
    }

    public static void saveWorriesJson(Context ctx, String json) {
        prefs(ctx).edit().putString(KEY_WORRIES, json).apply();
    }
}
