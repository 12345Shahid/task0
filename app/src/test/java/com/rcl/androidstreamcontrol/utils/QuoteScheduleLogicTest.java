package com.rcl.androidstreamcontrol.utils;

import org.junit.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.Assert.*;

public class QuoteScheduleLogicTest {

    private List<QuoteScheduleLogic.QuoteItem> buildMock500() {
        List<QuoteScheduleLogic.QuoteItem> list = new ArrayList<>();
        for (int i = 0; i < 500; i++) {
            list.add(new QuoteScheduleLogic.QuoteItem(
                    0, "", "Love quote #" + i, "— Tag " + i, String.format("pool_%03d", i)
            ));
        }
        return list;
    }

    @Test
    public void epochDayMatchesStandardUnixDayAndTimezoneAlignment() {
        assertEquals(0L, QuoteScheduleLogic.epochDay(1970, 1, 1));
        assertEquals(20794L, QuoteScheduleLogic.epochDay(2026, 12, 7));
        assertEquals(20795L, QuoteScheduleLogic.epochDay(2026, 12, 8));
    }

    @Test
    public void sixHourPeriodsMapCleanlyAndComputeCountdown() {
        assertEquals(0, QuoteScheduleLogic.periodForHour(0));
        assertEquals(0, QuoteScheduleLogic.periodForHour(5));
        assertEquals(1, QuoteScheduleLogic.periodForHour(6));
        assertEquals(1, QuoteScheduleLogic.periodForHour(11));
        assertEquals(2, QuoteScheduleLogic.periodForHour(12));
        assertEquals(2, QuoteScheduleLogic.periodForHour(17));
        assertEquals(3, QuoteScheduleLogic.periodForHour(18));
        assertEquals(3, QuoteScheduleLogic.periodForHour(23));

        assertEquals(360, QuoteScheduleLogic.minutesUntilNextPeriod(0, 0));
        assertEquals(135, QuoteScheduleLogic.minutesUntilNextPeriod(9, 45));
        assertEquals(1, QuoteScheduleLogic.minutesUntilNextPeriod(23, 59));
    }

    @Test
    public void dailyScheduleStacksEarlierTodayAndResetsNextDay() {
        List<QuoteScheduleLogic.QuoteItem> catalog = buildMock500();
        long today = QuoteScheduleLogic.epochDay(2026, 12, 7);

        QuoteScheduleLogic.DailyQuoteSchedule s0 = QuoteScheduleLogic.buildDailySchedule(catalog, today, 0);
        assertEquals(0, s0.earlierToday.size());

        QuoteScheduleLogic.DailyQuoteSchedule s2 = QuoteScheduleLogic.buildDailySchedule(catalog, today, 2);
        assertEquals(2, s2.earlierToday.size());
        assertEquals(1, s2.earlierToday.get(0).period);
        assertEquals(0, s2.earlierToday.get(1).period);
        assertEquals(s0.currentQuote.text, s2.earlierToday.get(1).text);
        assertNotEquals(s2.currentQuote.text, s0.currentQuote.text);

        QuoteScheduleLogic.DailyQuoteSchedule s3 = QuoteScheduleLogic.buildDailySchedule(catalog, today, 3);
        assertEquals(3, s3.earlierToday.size());

        // Next day clears yesterday's 4 quotes cleanly and advances through catalog without repeats
        QuoteScheduleLogic.DailyQuoteSchedule nextDay = QuoteScheduleLogic.buildDailySchedule(catalog, today + 1, 0);
        assertEquals(0, nextDay.earlierToday.size());
        assertEquals((QuoteScheduleLogic.catalogIndex(today, 3, 500) + 1) % 500,
                QuoteScheduleLogic.catalogIndex(today + 1, 0, 500));
        assertNotEquals(s3.currentQuote.text, nextDay.currentQuote.text);
    }

    @Test
    public void full500CatalogHasZeroRepeatsAcross125Days() {
        List<QuoteScheduleLogic.QuoteItem> catalog = buildMock500();
        long startDay = QuoteScheduleLogic.epochDay(2026, 12, 7);
        Set<String> seen = new HashSet<>();
        for (int d = 0; d < 125; d++) {
            for (int p = 0; p < 4; p++) {
                QuoteScheduleLogic.DailyQuoteSchedule sched =
                        QuoteScheduleLogic.buildDailySchedule(catalog, startDay + d, p);
                seen.add(sched.currentQuote.text);
            }
        }
        assertEquals(500, seen.size());
    }
}
