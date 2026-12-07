package com.rcl.androidstreamcontrol.utils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Pure-Java 6-hour daily love quote rotation scheduler.
 * Shows 4 quotes per day (00-06, 06-12, 12-18, 18-24), stacking earlier quotes
 * from the same calendar day below the active one and resetting cleanly at midnight.
 */
public final class QuoteScheduleLogic {

    public static final class QuoteItem {
        public final int period;
        public final String windowLabel;
        public final String text;
        public final String authorTag;
        public final String source;

        public QuoteItem(int period, String windowLabel, String text, String authorTag, String source) {
            this.period = period;
            this.windowLabel = windowLabel;
            this.text = text;
            this.authorTag = authorTag;
            this.source = source;
        }
    }

    public static final class DailyQuoteSchedule {
        public final long epochDay;
        public final int currentPeriod;
        public final QuoteItem currentQuote;
        public final List<QuoteItem> earlierToday;

        public DailyQuoteSchedule(
                long epochDay,
                int currentPeriod,
                QuoteItem currentQuote,
                List<QuoteItem> earlierToday) {
            this.epochDay = epochDay;
            this.currentPeriod = currentPeriod;
            this.currentQuote = currentQuote;
            this.earlierToday = earlierToday;
        }
    }

    private static final String[] PERIOD_WINDOWS = {
            "12:00 AM – 6:00 AM",
            "6:00 AM – 12:00 PM",
            "12:00 PM – 6:00 PM",
            "6:00 PM – 12:00 AM"
    };

    private QuoteScheduleLogic() {}

    /**
     * Exact days since 1970-01-01 using Howard Hinnant's civil-from-days algorithm,
     * matching PostgreSQL (local_date - date '1970-01-01') and JS Date.UTC / 86400000.
     */
    public static long epochDay(int year, int month1To12, int dayOfMonth) {
        long y = year - (month1To12 <= 2 ? 1L : 0L);
        long era = (y >= 0 ? y : y - 399L) / 400L;
        long yoe = y - era * 400L;
        long doy = (153L * (month1To12 + (month1To12 > 2 ? -3L : 9L)) + 2L) / 5L + dayOfMonth - 1L;
        long doe = yoe * 365L + yoe / 4L - yoe / 100L + doy;
        return era * 146097L + doe - 719468L;
    }

    public static int periodForHour(int hourOfDay) {
        if (hourOfDay < 0) return 0;
        if (hourOfDay >= 24) return 3;
        return hourOfDay / 6;
    }

    public static String windowLabel(int period) {
        if (period < 0 || period >= PERIOD_WINDOWS.length) return PERIOD_WINDOWS[0];
        return PERIOD_WINDOWS[period];
    }

    public static int minutesUntilNextPeriod(int hourOfDay, int minuteOfHour) {
        int clampedHour = Math.max(0, Math.min(23, hourOfDay));
        int clampedMin = Math.max(0, Math.min(59, minuteOfHour));
        int period = periodForHour(clampedHour);
        int nextBoundaryHour = (period + 1) * 6;
        int nowMinutes = clampedHour * 60 + clampedMin;
        int boundaryMinutes = nextBoundaryHour * 60;
        return Math.max(1, boundaryMinutes - nowMinutes);
    }

    public static int catalogIndex(long epochDay, int period, int catalogSize) {
        if (catalogSize <= 0) return 0;
        long raw = epochDay * 4L + period;
        long mod = ((raw % catalogSize) + catalogSize) % catalogSize;
        return (int) mod;
    }

    public static DailyQuoteSchedule buildDailySchedule(
            List<QuoteItem> catalog,
            long epochDay,
            int currentPeriod) {
        if (catalog == null || catalog.isEmpty()) {
            return new DailyQuoteSchedule(epochDay, currentPeriod, null, Collections.emptyList());
        }
        int safePeriod = Math.max(0, Math.min(3, currentPeriod));
        int total = catalog.size();

        QuoteItem currentTemplate = catalog.get(catalogIndex(epochDay, safePeriod, total));
        QuoteItem current = new QuoteItem(
                safePeriod,
                windowLabel(safePeriod),
                currentTemplate.text,
                currentTemplate.authorTag,
                currentTemplate.source
        );

        List<QuoteItem> earlier = new ArrayList<>();
        for (int p = safePeriod - 1; p >= 0; p--) {
            QuoteItem tpl = catalog.get(catalogIndex(epochDay, p, total));
            earlier.add(new QuoteItem(
                    p,
                    windowLabel(p),
                    tpl.text,
                    tpl.authorTag,
                    tpl.source
            ));
        }

        return new DailyQuoteSchedule(epochDay, safePeriod, current, Collections.unmodifiableList(earlier));
    }
}
