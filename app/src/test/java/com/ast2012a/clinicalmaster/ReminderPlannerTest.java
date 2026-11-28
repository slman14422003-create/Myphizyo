package com.ast2012a.clinicalmaster;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

public class ReminderPlannerTest {

    private static long ms(int y, int mo, int d, int h, int mi) {
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(y, mo - 1, d, h, mi, 0);
        return c.getTimeInMillis();
    }

    private static ReminderPlanner.Config cfg() {
        ReminderPlanner.Config c = new ReminderPlanner.Config();
        c.enabled = true;
        return c;
    }

    private static final ReminderPlanner.AppointmentSource NONE = day -> new ArrayList<>();

    @Test
    public void disabledOrNoTypeGivesNothing() {
        ReminderPlanner.Config c = cfg();
        c.enabled = false;
        assertTrue(ReminderPlanner.plan(c, NONE, 0, ms(2026, 12, 1, 0, 0)).isEmpty());
        c.enabled = true;
        c.typeToday = false;
        assertTrue(ReminderPlanner.plan(c, NONE, ms(2026, 11, 1, 0, 0), ms(2026, 12, 1, 0, 0)).isEmpty());
    }

    @Test
    public void onceADayFiresAtChosenTime() {
        ReminderPlanner.Config c = cfg();
        c.slotMin[0] = 9 * 60 + 30;
        List<ReminderPlanner.Event> e = ReminderPlanner.plan(c, NONE, ms(2026, 11, 28, 0, 0), ms(2026, 11, 30, 23, 59));
        assertEquals(3, e.size());
        assertEquals(ms(2026, 11, 28, 9, 30), e.get(0).at);
        assertEquals(ms(2026, 11, 29, 9, 30), e.get(1).at);
    }

    @Test
    public void windowIsExclusiveAtStartInclusiveAtEnd() {
        ReminderPlanner.Config c = cfg();
        long t = ms(2026, 11, 28, 8, 0);
        assertEquals(0, ReminderPlanner.plan(c, NONE, t, t + 1000).size());
        assertEquals(1, ReminderPlanner.plan(c, NONE, t - 1, t).size());
    }

    @Test
    public void threeTimesADay() {
        ReminderPlanner.Config c = cfg();
        c.count = 3;
        List<ReminderPlanner.Event> e = ReminderPlanner.plan(c, NONE, ms(2026, 11, 28, 0, 0), ms(2026, 11, 28, 23, 59));
        assertEquals(3, e.size());
        assertEquals(0, e.get(0).slot);
        assertEquals(2, e.get(2).slot);
    }

    @Test
    public void weekdayFilterSkipsDisabledDays() {
        ReminderPlanner.Config c = cfg();
        // 2026-11-28 is a Saturday; allow only Sunday (bit 0)
        c.daysMask = 1;
        List<ReminderPlanner.Event> e = ReminderPlanner.plan(c, NONE, ms(2026, 11, 28, 0, 0), ms(2026, 12, 5, 23, 59));
        assertEquals(1, e.size());
        assertEquals(ms(2026, 11, 29, 8, 0), e.get(0).at);
    }

    @Test
    public void quietHoursOvernightSuppressAlerts() {
        ReminderPlanner.Config c = cfg();
        c.quietOn = true;
        c.quietStart = 22 * 60;
        c.quietEnd = 9 * 60;
        c.slotMin[0] = 8 * 60;
        assertTrue(ReminderPlanner.plan(c, NONE, ms(2026, 11, 28, 0, 0), ms(2026, 11, 28, 23, 59)).isEmpty());
        assertTrue(ReminderPlanner.isQuiet(c, 23 * 60));
        assertTrue(ReminderPlanner.isQuiet(c, 3 * 60));
        assertFalse(ReminderPlanner.isQuiet(c, 12 * 60));
    }

    @Test
    public void quietHoursSameDayRange() {
        ReminderPlanner.Config c = cfg();
        c.quietOn = true;
        c.quietStart = 13 * 60;
        c.quietEnd = 15 * 60;
        assertTrue(ReminderPlanner.isQuiet(c, 13 * 60));
        assertFalse(ReminderPlanner.isQuiet(c, 15 * 60));
        c.quietStart = c.quietEnd;
        assertFalse(ReminderPlanner.isQuiet(c, 14 * 60));
    }

    @Test
    public void beforeSessionAlertsUseOffset() {
        ReminderPlanner.Config c = cfg();
        c.beforeOn = true;
        c.beforeMin = 30;
        c.slotMin[0] = 6 * 60;
        ReminderPlanner.AppointmentSource src = day -> {
            List<ReminderPlanner.Appt> l = new ArrayList<>();
            if (day == ms(2026, 11, 28, 0, 0)) l.add(new ReminderPlanner.Appt("p1", "Sara", 15 * 60));
            return l;
        };
        List<ReminderPlanner.Event> e = ReminderPlanner.plan(c, src, ms(2026, 11, 28, 7, 0), ms(2026, 11, 28, 23, 59));
        assertEquals(1, e.size());
        assertEquals(ReminderPlanner.KIND_BEFORE, e.get(0).kind);
        assertEquals(ms(2026, 11, 28, 14, 30), e.get(0).at);
        assertEquals(ms(2026, 11, 28, 15, 0), e.get(0).sessionAt);
    }

    @Test
    public void beforeSessionAcrossMidnight() {
        ReminderPlanner.Config c = cfg();
        c.beforeOn = true;
        c.beforeMin = 60;
        c.slotMin[0] = 12 * 60;
        ReminderPlanner.AppointmentSource src = day -> {
            List<ReminderPlanner.Appt> l = new ArrayList<>();
            if (day == ms(2026, 11, 29, 0, 0)) l.add(new ReminderPlanner.Appt("p1", "Sara", 30));
            return l;
        };
        List<ReminderPlanner.Event> e = ReminderPlanner.plan(c, src, ms(2026, 11, 28, 20, 0), ms(2026, 11, 28, 23, 59));
        assertEquals(1, e.size());
        assertEquals(ms(2026, 11, 28, 23, 30), e.get(0).at);
    }

    @Test
    public void beforeSessionRespectsQuietHours() {
        ReminderPlanner.Config c = cfg();
        c.beforeOn = true;
        c.beforeMin = 30;
        c.quietOn = true;
        c.quietStart = 6 * 60;
        c.quietEnd = 9 * 60;
        c.slotMin[0] = 12 * 60;
        ReminderPlanner.AppointmentSource src = day -> {
            List<ReminderPlanner.Appt> l = new ArrayList<>();
            if (day == ms(2026, 11, 28, 0, 0)) l.add(new ReminderPlanner.Appt("p1", "Sara", 8 * 60));
            return l;
        };
        List<ReminderPlanner.Event> e = ReminderPlanner.plan(c, src, ms(2026, 11, 28, 0, 0), ms(2026, 11, 28, 11, 0));
        assertTrue(e.isEmpty());
    }

    @Test
    public void nextFindsFirstFutureEvent() {
        ReminderPlanner.Config c = cfg();
        ReminderPlanner.Event n = ReminderPlanner.next(c, NONE, ms(2026, 11, 28, 9, 0), 8);
        assertNotNull(n);
        assertEquals(ms(2026, 11, 29, 8, 0), n.at);
        c.daysMask = 0;
        assertNull(ReminderPlanner.next(c, NONE, ms(2026, 11, 28, 9, 0), 8));
    }
}
