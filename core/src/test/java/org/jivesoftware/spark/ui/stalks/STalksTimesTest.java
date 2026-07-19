package org.jivesoftware.spark.ui.stalks;

import org.junit.jupiter.api.Test;

import java.util.Calendar;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class STalksTimesTest {

    private static Date at(int year, int month, int day, int hour, int minute) {
        Calendar c = Calendar.getInstance();
        c.set(year, month - 1, day, hour, minute, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTime();
    }

    @Test
    public void relativeToday() {
        Date now = at(2026, 7, 18, 15, 0);
        assertEquals("Hoje às 14:32", STalksTimes.relative(at(2026, 7, 18, 14, 32), now));
    }

    @Test
    public void relativeYesterday() {
        Date now = at(2026, 7, 18, 15, 0);
        assertEquals("Ontem às 09:10", STalksTimes.relative(at(2026, 7, 17, 9, 10), now));
    }

    @Test
    public void relativeOlderShowsFullDate() {
        Date now = at(2026, 7, 18, 15, 0);
        assertEquals("01/06/2026 08:05", STalksTimes.relative(at(2026, 6, 1, 8, 5), now));
    }

    @Test
    public void dayLabels() {
        Date now = at(2026, 7, 18, 15, 0);
        assertEquals("Hoje", STalksTimes.dayLabel(at(2026, 7, 18, 1, 0), now));
        assertEquals("Ontem", STalksTimes.dayLabel(at(2026, 7, 17, 23, 59), now));
        assertEquals("1 de junho de 2026", STalksTimes.dayLabel(at(2026, 6, 1, 8, 5), now));
    }

    @Test
    public void sameDayAcrossYears() {
        assertFalse(STalksTimes.sameDay(at(2025, 7, 18, 12, 0), at(2026, 7, 18, 12, 0)));
        assertTrue(STalksTimes.sameDay(at(2026, 7, 18, 0, 0), at(2026, 7, 18, 23, 59)));
    }

    @Test
    public void groupableWithinGap() {
        Date first = at(2026, 7, 18, 14, 0);
        assertTrue(STalksTimes.groupable(first, at(2026, 7, 18, 14, 6)));
        assertFalse(STalksTimes.groupable(first, at(2026, 7, 18, 14, 8)), "gap above 7 minutes breaks the group");
        assertFalse(STalksTimes.groupable(first, at(2026, 7, 18, 13, 59)), "out-of-order messages never group");
        assertFalse(STalksTimes.groupable(null, first));
        assertFalse(STalksTimes.groupable(first, null));
    }

    @Test
    public void groupableNeverCrossesMidnight() {
        assertFalse(STalksTimes.groupable(at(2026, 7, 17, 23, 58), at(2026, 7, 18, 0, 2)));
    }
}
