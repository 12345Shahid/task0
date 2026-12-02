package com.rcl.androidstreamcontrol.utils;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;

import java.lang.reflect.Type;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Pure Java domain logic for mental health & mindfulness features.
 * Zero Android SDK dependencies so all behaviors are 100% unit-testable on the JVM.
 */
public class WellnessLogic {

    private static final Gson GSON = new GsonBuilder().create();

    public static final List<String> AFFIRMATIONS = Collections.unmodifiableList(Arrays.asList(
            "One gentle step today is already enough.",
            "You do not have to carry the whole week right now — just this breath.",
            "Low energy does not mean you failed. Rest is part of healing.",
            "Your thoughts are passing weather, not permanent truth.",
            "You deserve the same kindness you give to the people you love.",
            "Small wins count just as much on heavy days.",
            "You have survived 100% of your hardest days so far.",
            "Progress is quiet and nonlinear — keep going gently."
    ));

    public static final List<String> JOURNAL_PROMPTS = Collections.unmodifiableList(Arrays.asList(
            "✨ 3 Good Things: Name one tiny moment that didn't go wrong today.",
            "💛 Gratitude: Who or what brought you a bit of comfort recently?",
            "🌱 Kindness: If a close friend felt this way, what would you say to them?",
            "☁️ Release: What weight can you set down for the next hour?",
            "🕯️ Hope: What is one small thing you are looking forward to this week?"
    ));

    public static final List<String> ACTIVITY_TAGS = Collections.unmodifiableList(Arrays.asList(
            "Sleep", "Rest", "Walk", "Work", "Family", "Overthinking"
    ));

    public static final List<String> COGNITIVE_TRAPS = Collections.unmodifiableList(Arrays.asList(
            "All-or-Nothing", "Catastrophizing", "Mind Reading", "Self-Blame"
    ));

    public static final List<String> MICRO_WINS = Collections.unmodifiableList(Arrays.asList(
            "💧 Drink 1 glass of water",
            "🪥 Wash face & brush teeth",
            "🌿 2-min gentle stretch",
            "☀️ Step outside for 1 min",
            "🛏️ Make bed or clear 1 corner"
    ));

    public static class DayMoodEntry {
        public String date;
        public String emoji;
        public String label;
        public List<String> tags = new ArrayList<>();
    }

    public static class ThoughtEntry {
        public long id;
        public String text;
        public String date;
        public String type; // "thought" or "cbt"
        public String trap;
        public String reframe;
    }

    public static class WorryEntry {
        public long id;
        public String text;
        public String date;
    }

    public static String getAffirmation(int index) {
        if (AFFIRMATIONS.isEmpty()) return "";
        int safeIdx = ((index % AFFIRMATIONS.size()) + AFFIRMATIONS.size()) % AFFIRMATIONS.size();
        return AFFIRMATIONS.get(safeIdx);
    }

    public static String getPrompt(int index) {
        if (JOURNAL_PROMPTS.isEmpty()) return "";
        int safeIdx = ((index % JOURNAL_PROMPTS.size()) + JOURNAL_PROMPTS.size()) % JOURNAL_PROMPTS.size();
        return JOURNAL_PROMPTS.get(safeIdx);
    }

    public static String formatDateKey(Date date) {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(date);
    }

    public static String formatDisplayDate(Date date) {
        return new SimpleDateFormat("MMM dd, h:mm a", Locale.US).format(date);
    }

    public static Map<String, DayMoodEntry> parseMoodHistory(String json) {
        if (json == null || json.trim().isEmpty()) {
            return new LinkedHashMap<>();
        }
        try {
            Type type = new TypeToken<LinkedHashMap<String, DayMoodEntry>>() {}.getType();
            Map<String, DayMoodEntry> parsed = GSON.fromJson(json, type);
            return parsed != null ? parsed : new LinkedHashMap<>();
        } catch (Exception e) {
            return new LinkedHashMap<>();
        }
    }

    public static String upsertDayMood(String existingJson, String dateKey, String emoji, String label, List<String> tags) {
        Map<String, DayMoodEntry> map = parseMoodHistory(existingJson);
        DayMoodEntry entry = map.get(dateKey);
        if (entry == null) {
            entry = new DayMoodEntry();
            entry.date = dateKey;
        }
        if (emoji != null && !emoji.isEmpty()) {
            entry.emoji = emoji;
        }
        if (label != null && !label.isEmpty()) {
            entry.label = label;
        }
        if (tags != null) {
            entry.tags = new ArrayList<>(tags);
        }
        map.put(dateKey, entry);

        // Keep at most last 90 days to bound local storage
        if (map.size() > 90) {
            List<String> keys = new ArrayList<>(map.keySet());
            Collections.sort(keys);
            while (map.size() > 90 && !keys.isEmpty()) {
                map.remove(keys.remove(0));
            }
        }
        return GSON.toJson(map);
    }

    public static List<DayMoodEntry> getRecentDays(String existingJson, Date today, int numDays) {
        Map<String, DayMoodEntry> map = parseMoodHistory(existingJson);
        List<DayMoodEntry> result = new ArrayList<>();
        Calendar cal = Calendar.getInstance();
        cal.setTime(today);
        cal.add(Calendar.DAY_OF_YEAR, -(numDays - 1));

        for (int i = 0; i < numDays; i++) {
            String key = formatDateKey(cal.getTime());
            DayMoodEntry entry = map.get(key);
            if (entry == null) {
                entry = new DayMoodEntry();
                entry.date = key;
                entry.emoji = "·";
                entry.label = "Unlogged";
            }
            result.add(entry);
            cal.add(Calendar.DAY_OF_YEAR, 1);
        }
        return result;
    }

    public static List<ThoughtEntry> parseThoughts(String json) {
        if (json == null || json.trim().isEmpty()) {
            return new ArrayList<>();
        }
        try {
            Type type = new TypeToken<ArrayList<ThoughtEntry>>() {}.getType();
            List<ThoughtEntry> list = GSON.fromJson(json, type);
            return list != null ? list : new ArrayList<>();
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    public static String addThought(String existingJson, String rawThought, String trap, String reframe, long nowMs, String displayDate) {
        String cleanThought = rawThought != null ? rawThought.trim() : "";
        String cleanReframe = reframe != null ? reframe.trim() : "";
        if (cleanThought.isEmpty() && cleanReframe.isEmpty()) {
            return existingJson != null ? existingJson : "[]";
        }

        List<ThoughtEntry> list = parseThoughts(existingJson);
        ThoughtEntry item = new ThoughtEntry();
        item.id = nowMs;
        item.date = displayDate;
        if (!cleanReframe.isEmpty() || (trap != null && !trap.trim().isEmpty())) {
            item.type = "cbt";
            item.trap = trap != null ? trap.trim() : "";
            item.reframe = cleanReframe;
            StringBuilder formatted = new StringBuilder();
            if (!cleanThought.isEmpty()) formatted.append(cleanThought);
            if (!item.trap.isEmpty()) {
                if (formatted.length() > 0) formatted.append(" | ");
                formatted.append("[").append(item.trap).append("]");
            }
            if (!cleanReframe.isEmpty()) {
                if (formatted.length() > 0) formatted.append(" → ");
                formatted.append(cleanReframe);
            }
            item.text = formatted.toString();
        } else {
            item.type = "thought";
            item.text = cleanThought;
        }
        list.add(0, item);
        if (list.size() > 100) {
            list = new ArrayList<>(list.subList(0, 100));
        }
        return GSON.toJson(list);
    }

    public static List<WorryEntry> parseWorries(String json) {
        if (json == null || json.trim().isEmpty()) {
            return new ArrayList<>();
        }
        try {
            Type type = new TypeToken<ArrayList<WorryEntry>>() {}.getType();
            List<WorryEntry> list = GSON.fromJson(json, type);
            return list != null ? list : new ArrayList<>();
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    public static String addWorry(String existingJson, String text, long nowMs, String displayDate) {
        if (text == null || text.trim().isEmpty()) {
            return existingJson != null ? existingJson : "[]";
        }
        List<WorryEntry> list = parseWorries(existingJson);
        WorryEntry entry = new WorryEntry();
        entry.id = nowMs;
        entry.text = text.trim();
        entry.date = displayDate;
        list.add(0, entry);
        return GSON.toJson(list);
    }

    public static String removeWorry(String existingJson, long id) {
        List<WorryEntry> list = parseWorries(existingJson);
        List<WorryEntry> filtered = new ArrayList<>();
        for (WorryEntry w : list) {
            if (w.id != id) filtered.add(w);
        }
        return GSON.toJson(filtered);
    }
}
