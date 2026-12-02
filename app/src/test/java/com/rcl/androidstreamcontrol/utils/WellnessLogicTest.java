package com.rcl.androidstreamcontrol.utils;

import org.junit.Test;

import java.util.Arrays;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public class WellnessLogicTest {

    @Test
    public void affirmationAndPromptWrapCleanly() {
        assertEquals(WellnessLogic.AFFIRMATIONS.get(0), WellnessLogic.getAffirmation(0));
        assertEquals(WellnessLogic.AFFIRMATIONS.get(0), WellnessLogic.getAffirmation(WellnessLogic.AFFIRMATIONS.size()));
        assertEquals(WellnessLogic.AFFIRMATIONS.get(WellnessLogic.AFFIRMATIONS.size() - 1), WellnessLogic.getAffirmation(-1));

        assertEquals(WellnessLogic.JOURNAL_PROMPTS.get(0), WellnessLogic.getPrompt(0));
        assertEquals(WellnessLogic.JOURNAL_PROMPTS.get(1), WellnessLogic.getPrompt(WellnessLogic.JOURNAL_PROMPTS.size() + 1));
    }

    @Test
    public void moodUpsertPreservesMoodWhenUpdatingTagsOnly() {
        String date = "2026-12-02";
        String json1 = WellnessLogic.upsertDayMood("{}", date, "😌", "Calm", Arrays.asList("Rest"));
        String json2 = WellnessLogic.upsertDayMood(json1, date, null, null, Arrays.asList("Rest", "Walk"));

        Map<String, WellnessLogic.DayMoodEntry> map = WellnessLogic.parseMoodHistory(json2);
        WellnessLogic.DayMoodEntry entry = map.get(date);
        assertNotNull(entry);
        assertEquals("😌", entry.emoji);
        assertEquals("Calm", entry.label);
        assertEquals(Arrays.asList("Rest", "Walk"), entry.tags);
    }

    @Test
    public void moodHistoryCapsAt90DaysAndBuildsRecentStrip() {
        Calendar cal = Calendar.getInstance();
        cal.set(2026, Calendar.DECEMBER, 2, 12, 0, 0);
        Date today = cal.getTime();

        String json = "{}";
        for (int i = 0; i < 100; i++) {
            Calendar c = Calendar.getInstance();
            c.setTime(today);
            c.add(Calendar.DAY_OF_YEAR, -i);
            json = WellnessLogic.upsertDayMood(json, WellnessLogic.formatDateKey(c.getTime()), "😊", "Happy", null);
        }
        Map<String, WellnessLogic.DayMoodEntry> parsed = WellnessLogic.parseMoodHistory(json);
        assertEquals(90, parsed.size());

        List<WellnessLogic.DayMoodEntry> recent = WellnessLogic.getRecentDays(json, today, 7);
        assertEquals(7, recent.size());
        assertEquals("2026-12-02", recent.get(6).date);
        assertEquals("😊", recent.get(6).emoji);
    }

    @Test
    public void recentDaysFillsMissingDaysWithPlaceholder() {
        Calendar cal = Calendar.getInstance();
        cal.set(2026, Calendar.DECEMBER, 2, 12, 0, 0);
        String json = WellnessLogic.upsertDayMood("{}", "2026-12-02", "😌", "Calm", null);

        List<WellnessLogic.DayMoodEntry> recent = WellnessLogic.getRecentDays(json, cal.getTime(), 7);
        assertEquals(7, recent.size());
        assertEquals("·", recent.get(0).emoji);
        assertEquals("😌", recent.get(6).emoji);
    }

    @Test
    public void thoughtAndCbtReframeFormatAndCapCorrectly() {
        String emptyIgnored = WellnessLogic.addThought("[]", "   ", "", "  ", 100L, "Dec 02");
        assertEquals(0, WellnessLogic.parseThoughts(emptyIgnored).size());

        String j1 = WellnessLogic.addThought("[]", "Grateful for tea", "", "", 101L, "Dec 02, 7:00 PM");
        String j2 = WellnessLogic.addThought(j1, "Everything is ruined", "Catastrophizing", "Today was hard, not permanent", 102L, "Dec 02, 7:05 PM");

        List<WellnessLogic.ThoughtEntry> list = WellnessLogic.parseThoughts(j2);
        assertEquals(2, list.size());
        assertEquals("cbt", list.get(0).type);
        assertTrue(list.get(0).text.contains("[Catastrophizing]"));
        assertTrue(list.get(0).text.contains("Today was hard, not permanent"));
        assertEquals("thought", list.get(1).type);
        assertEquals("Grateful for tea", list.get(1).text);
    }

    @Test
    public void worryBoxAddRemoveAndCorruptedJsonSafety() {
        String worries = WellnessLogic.addWorry("not valid json", "Exam tomorrow", 200L, "7:10 PM");
        worries = WellnessLogic.addWorry(worries, "   ", 201L, "7:11 PM");
        List<WellnessLogic.WorryEntry> list = WellnessLogic.parseWorries(worries);
        assertEquals(1, list.size());
        assertEquals("Exam tomorrow", list.get(0).text);

        String afterRemove = WellnessLogic.removeWorry(worries, 200L);
        assertEquals(0, WellnessLogic.parseWorries(afterRemove).size());
        assertEquals(0, WellnessLogic.parseMoodHistory("corrupt{[").size());
    }
}
