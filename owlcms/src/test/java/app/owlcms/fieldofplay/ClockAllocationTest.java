/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/
package app.owlcms.fieldofplay;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import app.owlcms.data.competition.Competition;

/** The initial warning of each clock allocation, and the one forwarded to external displays. */
public class ClockAllocationTest {

    @Test
    public void normalClocksKeepTheWarningTimeUsedBeforeExtraTimeExisted() {
        // short or long, recorded or default: the same fixed time, so the countdown decides as it always did
        int warning = Competition.athleteTimerInitialWarning;
        assertEquals(warning, ClockAllocation.NORMAL.initialWarningMillis());
        assertEquals(warning, new ClockAllocation(false, false).initialWarningMillis());
        assertEquals(warning, new ClockAllocation(true, false).initialWarningMillis());
    }

    @Test
    public void normalClocksForwardTheWarningInferredFromTheTimeAllowedAsBefore() {
        int oneMinute = Competition.athleteTimerOneMinute;
        int twoMinutes = Competition.athleteTimerTwoMinutes;
        int warning = Competition.athleteTimerInitialWarning;
        ClockAllocation normalShort = new ClockAllocation(false, false);
        ClockAllocation normalLong = new ClockAllocation(true, false);

        assertEquals(Integer.valueOf(-1), ClockAllocation.initialWarningMillis(normalShort, oneMinute));
        assertEquals(Integer.valueOf(warning), ClockAllocation.initialWarningMillis(normalLong, twoMinutes));
        // a long clock displayed again with less than the warning time left
        assertEquals(Integer.valueOf(-1), ClockAllocation.initialWarningMillis(normalLong, warning - 10_000));
        assertNull(ClockAllocation.initialWarningMillis(normalLong, null));
    }

    @Test
    public void extraClocksForwardTheirOwnWarning() {
        int oneMinute = Competition.athleteTimerOneMinute;
        int twoMinutes = Competition.athleteTimerTwoMinutes;
        int warning = Competition.athleteTimerInitialWarning;
        ClockAllocation extraShort = new ClockAllocation(false, true);
        ClockAllocation extraLong = new ClockAllocation(true, true);

        // lasts as long as the normal long clock, but has no initial warning
        assertEquals(twoMinutes, extraShort.millis());
        assertEquals(Integer.valueOf(-1), ClockAllocation.initialWarningMillis(extraShort, twoMinutes));
        assertEquals(Integer.valueOf(warning + oneMinute),
                ClockAllocation.initialWarningMillis(extraLong, twoMinutes + oneMinute));
        // reset from a normal short clock: the forwarder still has one minute as the time allowed
        assertEquals(Integer.valueOf(warning + oneMinute), ClockAllocation.initialWarningMillis(extraLong, oneMinute));
    }
}
