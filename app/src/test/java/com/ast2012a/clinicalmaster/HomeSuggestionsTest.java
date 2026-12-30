package com.ast2012a.clinicalmaster;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

public class HomeSuggestionsTest {
    private static final long MIN = 60_000L;
    private static final long DAY = 86_400_000L;

    private static long at(int hour, int minute) {
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(2026, Calendar.MARCH, 10, hour, minute, 0);
        return c.getTimeInMillis();
    }

    private static HomeSuggestions.PatientInfo patient(String id) {
        HomeSuggestions.PatientInfo p = new HomeSuggestions.PatientInfo(id, "Patient " + id);
        p.createdAt = at(9, 0) - 2 * DAY;
        p.lastDoneSession = at(9, 0) - 2 * DAY;
        return p;
    }

    private static HomeSuggestions.Suggestion find(List<HomeSuggestions.Suggestion> list, HomeSuggestions.Type type) {
        for (HomeSuggestions.Suggestion s : list) if (s.type == type) return s;
        return null;
    }

    @Test
    public void emptyPatientsGiveNoChips() {
        assertTrue(HomeSuggestions.build(new ArrayList<>(), 0, at(21, 0)).isEmpty());
        assertTrue(HomeSuggestions.build(null, 0, at(21, 0)).isEmpty());
    }

    @Test
    public void sessionWithinAnHourIsSuggested() {
        long now = at(10, 0);
        HomeSuggestions.PatientInfo a = patient("a");
        a.nextSessionAt = now + 45 * MIN;
        List<HomeSuggestions.PatientInfo> list = new ArrayList<>();
        list.add(a);
        HomeSuggestions.Suggestion s = find(HomeSuggestions.build(list, 1, now), HomeSuggestions.Type.SESSION_SOON);
        assertNotNull(s);
        assertEquals("a", s.patientId);
        assertEquals(45, s.minutes);
    }

    @Test
    public void sessionOutsideWindowOrPastIsIgnored() {
        long now = at(10, 0);
        HomeSuggestions.PatientInfo late = patient("late");
        late.nextSessionAt = now + 61 * MIN;
        HomeSuggestions.PatientInfo past = patient("past");
        past.nextSessionAt = now - 5 * MIN;
        List<HomeSuggestions.PatientInfo> list = new ArrayList<>();
        list.add(late);
        list.add(past);
        assertNull(find(HomeSuggestions.build(list, 1, now), HomeSuggestions.Type.SESSION_SOON));
    }

    @Test
    public void undocumentedCountsOnlyRecentSessionsWithoutNotes() {
        long now = at(12, 0);
        HomeSuggestions.PatientInfo a = patient("a");
        a.doneSessions.add(new HomeSuggestions.DoneSession(now - DAY, false));
        a.doneSessions.add(new HomeSuggestions.DoneSession(now - 2 * DAY, false));
        a.doneSessions.add(new HomeSuggestions.DoneSession(now - 3 * DAY, true));
        a.doneSessions.add(new HomeSuggestions.DoneSession(now - 60 * DAY, false));
        List<HomeSuggestions.PatientInfo> list = new ArrayList<>();
        list.add(a);
        HomeSuggestions.Suggestion s = find(HomeSuggestions.build(list, 1, now), HomeSuggestions.Type.UNDOCUMENTED);
        assertNotNull(s);
        assertEquals(2, s.count);
        assertEquals("a", s.patientId);
    }

    @Test
    public void unpaidSumsPositiveBalancesAndPointsToLargest() {
        long now = at(12, 0);
        HomeSuggestions.PatientInfo a = patient("a");
        a.balance = 40;
        HomeSuggestions.PatientInfo b = patient("b");
        b.balance = 100;
        HomeSuggestions.PatientInfo c = patient("c");
        c.balance = -10;
        List<HomeSuggestions.PatientInfo> list = new ArrayList<>();
        list.add(a);
        list.add(b);
        list.add(c);
        HomeSuggestions.Suggestion s = find(HomeSuggestions.build(list, 1, now), HomeSuggestions.Type.UNPAID);
        assertNotNull(s);
        assertEquals(2, s.count);
        assertEquals(140.0, s.amount, 0.001);
        assertEquals("b", s.patientId);
    }

    @Test
    public void tomorrowRuleOnlyFiresAfterEightPm() {
        List<HomeSuggestions.PatientInfo> list = new ArrayList<>();
        list.add(patient("a"));
        assertNull(find(HomeSuggestions.build(list, 0, at(19, 59)), HomeSuggestions.Type.NO_SESSION_TOMORROW));
        assertNotNull(find(HomeSuggestions.build(list, 0, at(20, 0)), HomeSuggestions.Type.NO_SESSION_TOMORROW));
        assertNull(find(HomeSuggestions.build(list, 2, at(21, 30)), HomeSuggestions.Type.NO_SESSION_TOMORROW));
    }

    @Test
    public void inactivePatientsNeedFourteenDaysWithoutSession() {
        long now = at(12, 0);
        HomeSuggestions.PatientInfo fresh = patient("fresh");
        fresh.lastDoneSession = now - 13 * DAY;
        HomeSuggestions.PatientInfo idle = patient("idle");
        idle.lastDoneSession = now - 20 * DAY;
        HomeSuggestions.PatientInfo never = patient("never");
        never.lastDoneSession = 0;
        never.createdAt = now - 30 * DAY;
        List<HomeSuggestions.PatientInfo> list = new ArrayList<>();
        list.add(fresh);
        list.add(idle);
        list.add(never);
        HomeSuggestions.Suggestion s = find(HomeSuggestions.build(list, 1, now), HomeSuggestions.Type.INACTIVE);
        assertNotNull(s);
        assertEquals(2, s.count);
        assertEquals("never", s.patientId);
    }

    @Test
    public void resultIsCappedAtThreeInPriorityOrder() {
        long now = at(21, 0);
        HomeSuggestions.PatientInfo a = patient("a");
        a.nextSessionAt = now + 30 * MIN;
        a.balance = 50;
        a.lastDoneSession = now - 20 * DAY;
        a.doneSessions.add(new HomeSuggestions.DoneSession(now - DAY, false));
        List<HomeSuggestions.PatientInfo> list = new ArrayList<>();
        list.add(a);
        List<HomeSuggestions.Suggestion> chips = HomeSuggestions.build(list, 0, now);
        assertEquals(3, chips.size());
        assertEquals(HomeSuggestions.Type.SESSION_SOON, chips.get(0).type);
        assertEquals(HomeSuggestions.Type.UNDOCUMENTED, chips.get(1).type);
        assertEquals(HomeSuggestions.Type.UNPAID, chips.get(2).type);
    }

    @Test
    public void greetingSlotsFollowTheClock() {
        assertEquals(HomeSuggestions.GREET_NIGHT, HomeSuggestions.greetingSlot(0));
        assertEquals(HomeSuggestions.GREET_NIGHT, HomeSuggestions.greetingSlot(4));
        assertEquals(HomeSuggestions.GREET_MORNING, HomeSuggestions.greetingSlot(5));
        assertEquals(HomeSuggestions.GREET_DAY, HomeSuggestions.greetingSlot(12));
        assertEquals(HomeSuggestions.GREET_EVENING, HomeSuggestions.greetingSlot(17));
        assertEquals(HomeSuggestions.GREET_EVENING, HomeSuggestions.greetingSlot(23));
    }

    @Test
    public void documentationCheckIgnoresBlankText() {
        assertTrue(!HomeSuggestions.isDocumented("  ", null));
        assertTrue(HomeSuggestions.isDocumented("note", ""));
        assertTrue(HomeSuggestions.isDocumented(null, "protocol"));
    }
}
